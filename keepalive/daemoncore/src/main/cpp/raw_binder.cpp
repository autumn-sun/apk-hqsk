#include "raw_binder.h"
#include "logger.h"
#include "ollvm_config.h"

#include <fcntl.h>
#include <unistd.h>
#include <sys/mman.h>
#include <sys/ioctl.h>
#include <string.h>
#include <stdlib.h>
#include <errno.h>
#include <android/api-level.h>  // android_get_device_api_level()

// Binder driver constants (from linux/android/binder.h)
#define BINDER_WRITE_READ       _IOWR('b', 1, struct binder_write_read)
#define BINDER_SET_MAX_THREADS  _IOW('b', 5, uint32_t)
#define BINDER_VERSION          _IOWR('b', 9, struct binder_version)

#define BC_TRANSACTION          _IOW('c', 0, struct binder_transaction_data)
#define BC_FREE_BUFFER          _IOW('c', 3, binder_uintptr_t)  // 全版本恒定(Android 8~16 binder.h 核实)
#define BC_ENTER_LOOPER         _IO('c', 12)
#define BR_REPLY                _IOR('r', 3, struct binder_transaction_data)
#define BR_DEAD_REPLY           _IO('r', 5)
#define BR_TRANSACTION_COMPLETE _IO('r', 6)
#define BR_FAILED_REPLY         _IO('r', 17)
#define BR_NOOP                 _IO('r', 12)

#define TF_ACCEPT_FDS   0x10
#define TF_ONE_WAY      0x01
#define TF_STATUS_CODE  0x08   // reply 携带 status int 而非对象(legacy binder_send_reply 错误分支)

#define BINDER_VM_SIZE  (128 * 1024)

typedef uintptr_t binder_size_t;
typedef uintptr_t binder_uintptr_t;

struct binder_version {
    int32_t protocol_version;
};

struct binder_write_read {
    binder_size_t write_size;
    binder_size_t write_consumed;
    binder_uintptr_t write_buffer;
    binder_size_t read_size;
    binder_size_t read_consumed;
    binder_uintptr_t read_buffer;
};

struct binder_transaction_data {
    union {
        uint32_t handle;
        binder_uintptr_t ptr;
    } target;
    binder_uintptr_t cookie;
    uint32_t code;
    uint32_t flags;
    int32_t sender_pid;
    uint32_t sender_euid;
    binder_size_t data_size;
    binder_size_t offsets_size;
    union {
        struct {
            binder_uintptr_t buffer;
            binder_uintptr_t offsets;
        } ptr;
        uint8_t buf[8];
    } data;
};

// IServiceManager checkService: Android 11+ AIDL uses code 1, legacy uses code 2
#define SVC_MGR_CHECK_SERVICE_AIDL 1
#define SVC_MGR_CHECK_SERVICE_LEGACY 2
// IActivityManager interface token
static const char16_t IACTIVITY_MANAGER[] = u"android.app.IActivityManager";
static const char16_t ISERVICE_MANAGER[] = u"android.os.IServiceManager";

// Write a UTF-8 string as Parcel String16 into buffer, return bytes written
static int parcel_write_string16_from_utf8(uint8_t *buf, const char *str) {
    int len = (int)strlen(str);
    int pos = 0;
    // string length (int32)
    *((int32_t *)(buf + pos)) = len;
    pos += 4;
    // UTF-16LE chars
    for (int i = 0; i < len; i++) {
        *((uint16_t *)(buf + pos)) = (uint16_t)(unsigned char)str[i];
        pos += 2;
    }
    // null terminator (uint16)
    *((uint16_t *)(buf + pos)) = 0;
    pos += 2;
    // pad to 4-byte alignment
    while (pos % 4 != 0) { buf[pos++] = 0; }
    return pos;
}

static int parcel_write_string16(uint8_t *buf, const char16_t *str, int len) {
    int pos = 0;
    *((int32_t *)(buf + pos)) = len;
    pos += 4;
    memcpy(buf + pos, str, len * 2);
    pos += len * 2;
    *((uint16_t *)(buf + pos)) = 0;
    pos += 2;
    while (pos % 4 != 0) { buf[pos++] = 0; }
    return pos;
}

// writeInterfaceToken parcel 头布局随 Android 版本演进（AOSP frameworks/native Parcel.cpp 逐版本实证）：
//   SDK 26/27/28 (Android 8.0/8.1/9)：strictMode + String16                     —— 2 段
//   SDK 29       (Android 10)        ：strictMode + workSource + String16        —— 3 段
//   SDK >= 30    (Android 11~16+)    ：strictMode + workSource + SYST + String16 —— 4 段（至 main 稳定）
// 两个引入边界：workSource @ SDK29（Android 10），kHeader'SYST'=0x53595354 @ SDK30（Android 11）。
// 写多一段会被对端 enforceInterface 当成 String16 长度 → 越界 → status=-1（Android 8/9 多 workSource、
// SDK29 多 SYST 均如此）。故 workSource/SYST 必须各自按 api level 守卫。
static int parcel_write_interface_token(uint8_t *buf, const char16_t *descriptor, int len) {
    int pos = 0;
    int api = android_get_device_api_level();
    *((int32_t *)(buf + pos)) = (int32_t)0x80000000; pos += 4;     // strictMode: PENALTY_GATHER（全版本都有）
    if (api >= 29) {                                               // workSource: Android 10 起
        *((int32_t *)(buf + pos)) = -1;              pos += 4;     // kUnsetWorkSource
    }
    if (api >= 30) {                                               // kHeader 'SYST': Android 11 起
        *((int32_t *)(buf + pos)) = (int32_t)0x53595354; pos += 4; // 落地字节 54 53 59 53
    }
    pos += parcel_write_string16(buf + pos, descriptor, len);
    return pos;
}

// 方案A 支持：out_offsets/out_offsets_count 回传 reply 的 offsets 数组(flat_binder_object 在
// data buffer 内的字节偏移，legacy=0 / AIDL=4 由内核侧写入，读它即版本无关)；out_reply_flags 回传
// reply txn flags 供 TF_STATUS_CODE 判定。默认参数使旧调用点无需改动。
static int do_binder_transaction(int fd, uint32_t handle, uint32_t code,
                                  const uint8_t *data, uint32_t data_size,
                                  uint8_t *reply_buf, uint32_t reply_buf_size,
                                  binder_size_t *out_offsets = nullptr,
                                  uint32_t out_offsets_cap = 0,
                                  uint32_t *out_offsets_count = nullptr,
                                  uint32_t *out_reply_flags = nullptr,
                                  const binder_size_t *in_offsets = nullptr,
                                  uint32_t in_offsets_count = 0) {
    struct binder_transaction_data txn;
    memset(&txn, 0, sizeof(txn));
    txn.target.handle = handle;
    txn.code = code;
    txn.flags = TF_ACCEPT_FDS;
    txn.data_size = data_size;
    // SDK33 caller=null 需写 28B flat_binder_object 并登记 offsets(过 enforceNoDataAvail)；
    // in_offsets 为空时 offsets_size=0(SDK<33 的 4B caller 原行为不变)。
    txn.offsets_size = (in_offsets && in_offsets_count) ? in_offsets_count * sizeof(binder_size_t) : 0;
    txn.data.ptr.buffer = (binder_uintptr_t)data;
    txn.data.ptr.offsets = (in_offsets && in_offsets_count) ? (binder_uintptr_t)in_offsets : 0;

    uint8_t write_buf[sizeof(uint32_t) + sizeof(txn)];
    *((uint32_t *)write_buf) = BC_TRANSACTION;
    memcpy(write_buf + sizeof(uint32_t), &txn, sizeof(txn));

    uint8_t read_buf[1024];
    struct binder_write_read bwr;
    memset(&bwr, 0, sizeof(bwr));
    bwr.write_size = sizeof(write_buf);
    bwr.write_buffer = (binder_uintptr_t)write_buf;
    bwr.read_size = sizeof(read_buf);
    bwr.read_buffer = (binder_uintptr_t)read_buf;

    // 第一次 WRITE_READ 通常只回 BR_NOOP + BR_TRANSACTION_COMPLETE；BR_REPLY 往往要后续 read 才到。
    // 必须循环 read 直到收到 BR_REPLY / BR_DEAD_REPLY / BR_FAILED_REPLY，否则 reply_buf 永远读不到（假成功）。
    if (ioctl(fd, BINDER_WRITE_READ, &bwr) < 0) {
        LOGE("[raw_binder] ioctl BINDER_WRITE_READ(write) failed: %s", strerror(errno));
        return -1;
    }

    for (int spin = 0; spin < 50; spin++) {
        uint8_t *ptr = read_buf;
        uint8_t *end = read_buf + bwr.read_consumed;
        bool got_reply = false;
        while (ptr + 4 <= end) {
            uint32_t cmd = *((uint32_t *)ptr);
            ptr += 4;
            if (cmd == BR_TRANSACTION_COMPLETE || cmd == BR_NOOP) {
                continue;
            } else if (cmd == BR_REPLY) {
                struct binder_transaction_data *reply = (struct binder_transaction_data *)ptr;
                if (reply_buf && reply->data_size > 0 && reply->data_size <= reply_buf_size) {
                    memcpy(reply_buf, (void *)(uintptr_t)reply->data.ptr.buffer, reply->data_size);
                }
                if (out_reply_flags) *out_reply_flags = reply->flags;
                // 方案A：拷出 offsets 数组(元素为 binder_size_t，指向对象在 data buffer 内的字节偏移)。
                // 必须在 BC_FREE_BUFFER 之前读——free 后内核回收该缓冲区，offsets 指针失效。
                if (out_offsets && out_offsets_count) {
                    uint32_t n = (uint32_t)(reply->offsets_size / sizeof(binder_size_t));
                    if (n > out_offsets_cap) n = out_offsets_cap;
                    if (n > 0 && reply->data.ptr.offsets) {
                        memcpy(out_offsets, (void *)(uintptr_t)reply->data.ptr.offsets,
                               n * sizeof(binder_size_t));
                    }
                    *out_offsets_count = n;
                }
                // ★极简正解(agent实证+一次性fd架构)★ reply 携带 BINDER_TYPE_HANDLE 时,内核建的
                // strong=1 临时 ref 归属该 reply buffer。前 5 次尝试(独立acquire/合并acquire+free/
                // INCREFS+ACQUIRE)全失败:acquire 后 free 掉临时 strong,或 read 返回后临时窗口已过。
                // 关键洞察:KA 是【一次性 fd】(gcp内 open→用→close),close(fd) 时内核回收整个 binder_proc
                // 的所有 buffer+ref。故【根本不 free 带 handle 的 reply buffer】→ 临时 strong=1 自然
                // 存活到 close → 同 fd 后续投递命中 → 无需 acquire。agent明说此法可行,泄漏仅在长驻fd才是
                // 问题,一次性fd无泄漏。判断:reply 含 BINDER_TYPE_HANDLE 则跳过 free,否则正常 free 防泄漏。
                bool has_handle_obj = false;
                if (reply->data.ptr.buffer && reply->data.ptr.offsets && reply->offsets_size > 0) {
                    uint32_t on = (uint32_t)(reply->offsets_size / sizeof(binder_size_t));
                    binder_size_t *offs = (binder_size_t *)(uintptr_t)reply->data.ptr.offsets;
                    uint8_t *dbuf = (uint8_t *)(uintptr_t)reply->data.ptr.buffer;
                    for (uint32_t i = 0; i < on; i++) {
                        binder_size_t o = offs[i];
                        if (o + 12 > reply->data_size) continue;
                        if (*((uint32_t *)(dbuf + o)) == 0x73682a85) { has_handle_obj = true; break; }
                    }
                }
                if (reply->data.ptr.buffer && !has_handle_obj) {
                    // 无 handle 对象的 reply:正常 free 防泄漏(原逻辑)。
                    uint8_t wbuf[16]; int wlen = 0;
                    uint32_t fb_cmd = BC_FREE_BUFFER;
                    memcpy(wbuf + wlen, &fb_cmd, 4); wlen += 4;
                    binder_uintptr_t fb_buf = reply->data.ptr.buffer;
                    memcpy(wbuf + wlen, &fb_buf, sizeof(fb_buf)); wlen += sizeof(fb_buf);
                    {
                        struct binder_write_read wbwr;
                        memset(&wbwr, 0, sizeof(wbwr));
                        wbwr.write_size = wlen;
                        wbwr.write_buffer = (binder_uintptr_t)wbuf;
                        ioctl(fd, BINDER_WRITE_READ, &wbwr);
                    }
                }
                got_reply = true;
                break;
            } else if (cmd == BR_DEAD_REPLY || cmd == BR_FAILED_REPLY) {
                LOGE("[raw_binder] transaction got BR_DEAD/FAILED_REPLY cmd=0x%x handle=%u code=%u", cmd, handle, code);
                return -1;
            } else {
                // 其它 BR_* 命令带参数，跳过其数据体保守处理：直接重新 read。
            }
        }
        if (got_reply) return 0;
        // 未拿到 REPLY，再 read 一次（不再 write）。
        memset(&bwr, 0, sizeof(bwr));
        bwr.read_size = sizeof(read_buf);
        bwr.read_buffer = (binder_uintptr_t)read_buf;
        if (ioctl(fd, BINDER_WRITE_READ, &bwr) < 0) {
            LOGE("[raw_binder] ioctl BINDER_WRITE_READ(read spin=%d) failed: %s", spin, strerror(errno));
            return -1;
        }
    }
    LOGE("[raw_binder] transaction: no BR_REPLY after 50 spins handle=%u code=%u", handle, code);
    return -1;
}

// Query servicemanager (handle 0) for "activity" service → get AMS handle
static uint32_t OLLVM_MEDIUM_PROTECT get_ams_handle(int fd) {
    LOGE("[raw_binder] get_ams_handle: START");
    // checkService 的 transaction code 全版本恒为 2（CHECK_SERVICE_TRANSACTION =
    // FIRST_CALL_TRANSACTION(1) + 1，AOSP IServiceManager.h 核实，Android 8~17 未变）。
    // token 布局由 parcel_write_interface_token 按 SDK 版本自适应（SDK<30 无 SYST）。
    // 旧代码的 code=1(getService)/裸 String16 两条 attempt 均为错误路径，已删除。
    const uint32_t CHECK_SERVICE = 2u;
    {
        uint8_t data[512];
        int pos = 0;
        pos += parcel_write_interface_token(data + pos, ISERVICE_MANAGER,
                                            sizeof(ISERVICE_MANAGER)/sizeof(char16_t) - 1);
        pos += parcel_write_string16_from_utf8(data + pos, "activity");

        uint8_t reply[512];
        memset(reply, 0, sizeof(reply));
        binder_size_t roff[4];
        uint32_t roff_n = 0, rflags = 0;
        if (do_binder_transaction(fd, 0, CHECK_SERVICE, data, pos, reply, sizeof(reply),
                                  roff, 4, &roff_n, &rflags) < 0) {
            LOGE("[raw_binder] get_ams_handle: checkService transaction failed");
            return 0;
        }

        // 打印前 32 字节诊断
        LOGE("[raw_binder] reply[00..]: %08x %08x %08x %08x  offs_n=%u flags=0x%x",
             *((uint32_t*)(reply)),   *((uint32_t*)(reply+4)),
             *((uint32_t*)(reply+8)), *((uint32_t*)(reply+12)), roff_n, rflags);

        // 方案A：读 reply 的 offsets[0] 定位 flat_binder_object，版本无关(零 API 分支)。
        //   offsets[i] 由 servicemanager 侧写入，指向对象在 data buffer 内的字节偏移：
        //     SDK<=29 legacy C++ servicemanager (bio_alloc_obj)        → offsets[0]=0
        //     SDK>=30 AIDL servicemanager (Parcel::writeObject,前置 int32 exception) → offsets[0]=4
        //   reply[] 是 data buffer 的原样拷贝(从 +0 起)，故 offsets[0] 直接索引进 reply[]。
        //   证据：frameworks/native binder.c(legacy) + Parcel.cpp(AIDL) + binder.h(结构/常量)。
        // TF_STATUS_CODE 置位说明 reply 携带的是 status int 而非对象(legacy 错误分支)，视为失败。
        if (rflags & TF_STATUS_CODE) {
            LOGE("[raw_binder] get_ams_handle: reply has TF_STATUS_CODE (error status, no object)");
            return 0;
        }
        if (roff_n >= 1) {
            binder_size_t obj_off = roff[0];
            // flat_binder_object: hdr.type(+0,u32) flags(+4) handle/binder(+8,union) cookie(+16)
            // 布局 Android 8~16 恒定(binder.h 核实，oreo 内联 type 与 a10+ hdr.type 同偏移)。
            if (obj_off + 12 <= sizeof(reply)) {
                uint32_t type = *((uint32_t *)(reply + obj_off));
                if (type == 0x73682a85) { // BINDER_TYPE_HANDLE = B_PACK_CHARS('s','h','*',0x85)，全版本恒定
                    uint32_t handle = *((uint32_t *)(reply + obj_off + 8));
                    LOGE("[raw_binder] offsets[0]=%zu type=BINDER_TYPE_HANDLE handle=%u",
                         (size_t)obj_off, handle);
                    if (handle >= 1 && handle < 0x10000) {
                        LOGE("[raw_binder] AMS handle = %u (servicemanager authoritative, 方案A)", handle);
                        return handle;
                    }
                } else {
                    LOGE("[raw_binder] offsets[0]=%zu but type=0x%08x != BINDER_TYPE_HANDLE",
                         (size_t)obj_off, type);
                }
            }
        }
        // 兜底(方案B)：offsets 缺失/异常时回退 marker 全扫，保证不比旧代码更差。
        LOGE("[raw_binder] get_ams_handle: offsets path miss, fallback marker-scan");
        for (int off = 0; off + 12 <= 128 && off + 12 <= (int)sizeof(reply); off += 4) {
            uint32_t v = *((uint32_t *)(reply + off));
            if (v == 0x73682a85) {
                uint32_t handle = *((uint32_t *)(reply + off + 8));
                LOGE("[raw_binder] marker@+%d: handle(+8)=%u", off, handle);
                if (handle >= 1 && handle < 0x10000) {
                    LOGE("[raw_binder] AMS handle = %u (marker-scan fallback)", handle);
                    return handle;
                }
            }
        }
        LOGE("[raw_binder] get_ams_handle: BINDER_TYPE_HANDLE not found (both paths)");
    }
    LOGE("[raw_binder] get_ams_handle: FAILED, returning 0");
    return 0;
}

int OLLVM_MEDIUM_PROTECT raw_binder_open_content_uri(const char *uri) {
    // Open fresh binder fd (independent of Java ProcessState)
    int fd = open("/dev/binder", O_RDWR | O_CLOEXEC);
    if (fd < 0) {
        LOGE("[raw_binder] open /dev/binder failed: %s", strerror(errno));
        return -1;
    }

    // mmap binder buffer
    void *vm = mmap(NULL, BINDER_VM_SIZE, PROT_READ, MAP_PRIVATE | MAP_NORESERVE, fd, 0);
    if (vm == MAP_FAILED) {
        LOGE("[raw_binder] mmap failed: %s", strerror(errno));
        close(fd);
        return -1;
    }

    // Set max threads
    uint32_t max_threads = 0;
    ioctl(fd, BINDER_SET_MAX_THREADS, &max_threads);

    // Enter looper so binder driver accepts our transactions
    uint32_t enter_cmd = BC_ENTER_LOOPER;
    struct binder_write_read enter_bwr;
    memset(&enter_bwr, 0, sizeof(enter_bwr));
    enter_bwr.write_size = sizeof(enter_cmd);
    enter_bwr.write_buffer = (binder_uintptr_t)&enter_cmd;
    ioctl(fd, BINDER_WRITE_READ, &enter_bwr);

    // Get AMS handle: 每次都查询 ServiceManager（不使用 g_ams_handle 缓存）
    // 原因：brute-force 在 OPPO 上总是撞到 handle=1(PackageManager) → 缓存错误值 → 所有复活失效
    uint32_t ams_handle = 0;
    uint32_t txn_code = g_open_content_uri_code;
    if (txn_code == 0) txn_code = 1; // Android 13: openContentUri = FIRST_CALL_TRANSACTION + 0

    // 强制每次都查询 ServiceManager，不依赖可能错误的缓存
    LOGE("[raw_binder] Querying ServiceManager for AMS handle (ignore g_ams_handle=%u)", g_ams_handle);
    ams_handle = get_ams_handle(fd);
    LOGE("[raw_binder] get_ams_handle() returned: %u", ams_handle);

    if (ams_handle > 0) {
        g_ams_handle = ams_handle;
        LOGE("[raw_binder] AMS handle via ServiceManager: %u (saved to g_ams_handle)", ams_handle);
    } else {
        LOGE("[raw_binder] ServiceManager query failed, will try brute-force");
    }

    if (ams_handle == 0) {
        // 兜底：ServiceManager 查询失败才 brute-force。注意这只在正规查询失效时用。
        LOGE("[raw_binder] Starting brute-force probe (h=2..30, skip handle=1/PMS)");
        for (uint32_t h = 2; h <= 30; h++) {
            uint8_t probe_data[512];
            int ppos = 0;
            ppos += parcel_write_interface_token(probe_data + ppos, IACTIVITY_MANAGER,
                                                 sizeof(IACTIVITY_MANAGER)/sizeof(char16_t) - 1);
            ppos += parcel_write_string16_from_utf8(probe_data + ppos, uri);

            uint8_t probe_reply[256];
            memset(probe_reply, 0, sizeof(probe_reply));
            int r = do_binder_transaction(fd, h, txn_code, probe_data, ppos, probe_reply, sizeof(probe_reply));
            if (r == 0) {
                int32_t ex = *((int32_t *)probe_reply);
                LOGE("[raw_binder] Probe h=%u: exception=%d", h, ex);
                if (ex == 0) {
                    LOGE("[raw_binder] AMS handle found by probe(fallback): %u", h);
                    ams_handle = h;
                    g_ams_handle = h;
                    break;
                }
            } else {
                LOGE("[raw_binder] Probe h=%u: transaction failed", h);
            }
        }
    }

    if (ams_handle == 0) {
        LOGE("[raw_binder] AMS handle not found after probe");
        munmap(vm, BINDER_VM_SIZE);
        close(fd);
        return -1;
    }

    LOGD("[raw_binder] binder fd=%d, ams_handle=%u, txn_code=%u, uri=%s", fd, ams_handle, txn_code, uri);

    // Build openContentUri parcel
    uint8_t parcel_data[1024];
    int pos = 0;

    // writeInterfaceToken("android.app.IActivityManager") 四段
    pos += parcel_write_interface_token(parcel_data + pos, IACTIVITY_MANAGER,
                                        sizeof(IACTIVITY_MANAGER)/sizeof(char16_t) - 1);
    // URI string
    pos += parcel_write_string16_from_utf8(parcel_data + pos, uri);

    int ret = do_binder_transaction(fd, ams_handle, txn_code, parcel_data, pos, NULL, 0);

    munmap(vm, BINDER_VM_SIZE);
    close(fd);

    if (ret == 0) {
        LOGD("[raw_binder] openContentUri sent successfully (caller should be null)");
    } else {
        LOGE("[raw_binder] openContentUri transaction failed");
    }
    return ret;
}

// getContentProvider(IApplicationThread caller, String callingPackage, String name, int userId, boolean stable)
// 这是真正能拉起未启动 provider 宿主进程的事务（openContentUri code1 只开 fd 不拉进程）。
// caller=null 对齐样本 caller=null；name=authority(不带 content://)。code 由 Java 反射 g_get_content_provider_code 注入。
int OLLVM_MEDIUM_PROTECT raw_binder_get_content_provider(const char *authority) {
    int fd = open("/dev/binder", O_RDWR | O_CLOEXEC);
    if (fd < 0) { LOGE("[raw_binder] gcp: open /dev/binder failed: %s", strerror(errno)); return -1; }
    void *vm = mmap(NULL, BINDER_VM_SIZE, PROT_READ, MAP_PRIVATE | MAP_NORESERVE, fd, 0);
    if (vm == MAP_FAILED) { LOGE("[raw_binder] gcp: mmap failed"); close(fd); return -1; }
    uint32_t max_threads = 0;
    ioctl(fd, BINDER_SET_MAX_THREADS, &max_threads);
    uint32_t enter_cmd = BC_ENTER_LOOPER;
    struct binder_write_read enter_bwr;
    memset(&enter_bwr, 0, sizeof(enter_bwr));
    enter_bwr.write_size = sizeof(enter_cmd);
    enter_bwr.write_buffer = (binder_uintptr_t)&enter_cmd;
    ioctl(fd, BINDER_WRITE_READ, &enter_bwr);

    uint32_t gcp_code = g_get_content_provider_code;
    if (gcp_code == 0) { LOGE("[raw_binder] gcp: g_get_content_provider_code=0, not injected yet"); munmap(vm, BINDER_VM_SIZE); close(fd); return -1; }

    // ★根因修复★ handle 是 per-binder_proc(per-fd)引用，不是全局地址。每次 gcp 都新 open fd
    // (全新 binder_proc,引用表为空)，跨 fd 复用 g_ams_handle 的数值 → 新 fd 引用表里该 handle
    // 不存在 → "got transaction to invalid handle" + "weak ref as strong" → BR_FAILED(OPPO实证)。
    // 修复：本 fd 内必须走 get_ams_handle(内核收 checkService reply 时为【本fd】建 handle ref)，
    // 拿到的才是本 fd 有效 handle。g_ams_handle 仅作诊断记录，不再跨 fd 复用其数值投递。
    uint32_t ams_handle = get_ams_handle(fd);   // 每 fd 必查,拿本 fd 有效 handle
    if (ams_handle > 0) g_ams_handle = ams_handle;
    LOGE("[raw_binder] gcp: ams_handle=%u(this-fd), gcp_code=%u, authority=%s", ams_handle, gcp_code, authority);

    // callingPackage 不能为 null（AMS enforceNotIsolatedCaller/权限检查读它，null → "Reading a NULL string not supported"）。
    // 用 authority 去掉 .otvgwpssh 得到包名作 callingPackage。
    char callingPkg[256] = {0};
    {
        const char *dot = strstr(authority, ".otvgwpssh");
        size_t n = dot ? (size_t)(dot - authority) : strlen(authority);
        if (n >= sizeof(callingPkg)) n = sizeof(callingPkg) - 1;
        memcpy(callingPkg, authority, n);
        callingPkg[n] = 0;
    }

    // 构造 getContentProvider parcel：caller=null + callingPackage(实包名) + name + userId(0) + stable(1)
    // caller=null 的 flat_binder_object 偏移(仅 SDK33+ 28B 路径使用；-1=用 4B 旧写法不登记 offsets)。
    int caller_off = -1;
    int api_level = android_get_device_api_level();
    auto build_parcel = [&](uint8_t *buf) -> int {
        int p = 0;
        p += parcel_write_interface_token(buf + p, IACTIVITY_MANAGER,
                                          sizeof(IACTIVITY_MANAGER)/sizeof(char16_t) - 1);
        // caller = null(IApplicationThread)。SDK<33: 4B int32=0(OPPO SDK30 实测通)。
        // SDK>=33: enforceNoDataAvail 更严，null 也须写完整 28B flat_binder_object(binder=cookie=0)
        //          + offsets 登记(frida dump 标准 parcel 实证)，否则 reply=fffffffe "Parcel data not full"。
        //          全 0 = 纯 null 表示，不填任何真 node(非路线A)。
        if (api_level >= 33) {
            caller_off = p;
            *((uint32_t *)(buf + p)) = 0x73622a85; p += 4;            // hdr.type = BINDER_TYPE_BINDER
            *((uint32_t *)(buf + p)) = 0x7f;       p += 4;            // flags
            *((uint64_t *)(buf + p)) = 0;          p += 8;            // binder = 0 (null)
            *((uint64_t *)(buf + p)) = 0;          p += 8;            // cookie = 0 (null)
            *((uint32_t *)(buf + p)) = 0x0000000c; p += 4;            // stability (Android12+)
        } else {
            *((int32_t *)(buf + p)) = 0; p += 4;                      // 4B int32=0 (SDK<33 caller=null)
        }
        p += parcel_write_string16_from_utf8(buf + p, callingPkg);    // String callingPackage = 包名（非 null）
        p += parcel_write_string16_from_utf8(buf + p, authority);     // String name = authority
        *((int32_t *)(buf + p)) = 0; p += 4;                          // int userId = 0
        *((int32_t *)(buf + p)) = 1; p += 4;                          // boolean stable = 1
        return p;
    };


    if (ams_handle == 0) {
        // brute-force：servicemanager 查询失败时的兜底（token 已按 SDK 自适应，正常不应走到这）。
        // 从h=1起扫：实测OPPO/MIUI servicemanager权威返回handle=1为AMS,SDK29未知可能也是1。
        // probe用getContentProvider本身(code自适应),ex==0即命中。
        LOGE("[raw_binder] gcp: brute-force probe h=1..30");
        for (uint32_t h = 1; h <= 30; h++) {
            uint8_t pd[1024];
            int pp = build_parcel(pd);
            binder_size_t poff[1]; uint32_t pofn = 0;
            if (caller_off >= 0) { poff[0] = (binder_size_t)caller_off; pofn = 1; }  // SDK33 登记 caller flat_binder_object
            uint8_t rep[256]; memset(rep, 0, sizeof(rep));
            int r = do_binder_transaction(fd, h, gcp_code, pd, pp, rep, sizeof(rep),
                                          nullptr, 0, nullptr, nullptr,
                                          pofn ? poff : nullptr, pofn);
            if (r == 0) {
                int32_t ex = *((int32_t *)rep);
                LOGE("[raw_binder] gcp probe h=%u: ex=%d", h, ex);
                if (ex == 0) { ams_handle = h; g_ams_handle = h; break; }
            }
        }
    }
    if (ams_handle == 0) { LOGE("[raw_binder] gcp: AMS handle not found"); munmap(vm, BINDER_VM_SIZE); close(fd); return -1; }

    uint8_t parcel_data[1024];
    int pos = build_parcel(parcel_data);
    binder_size_t coff[1]; uint32_t cofn = 0;
    if (caller_off >= 0) { coff[0] = (binder_size_t)caller_off; cofn = 1; }  // SDK33: 登记 caller=null 的 28B flat_binder_object
    LOGE("[raw_binder] gcp: sending getContentProvider handle=%u code=%u name=%s callingPkg=%s api=%d caller_off=%d", ams_handle, gcp_code, authority, callingPkg, api_level, caller_off);
    uint8_t gcp_reply[512];
    memset(gcp_reply, 0, sizeof(gcp_reply));
    int ret = do_binder_transaction(fd, ams_handle, gcp_code, parcel_data, pos, gcp_reply, sizeof(gcp_reply),
                                    nullptr, 0, nullptr, nullptr, cofn ? coff : nullptr, cofn);
    // dump reply 前 48 字节：AMS 成功返回 ContentProviderHolder(非空)；异常返回 exception header。
    for (int r = 0; r + 16 <= 48; r += 16) {
        LOGE("[raw_binder] gcp reply[%02d..]: %08x %08x %08x %08x", r,
             *((uint32_t *)(gcp_reply + r)),      *((uint32_t *)(gcp_reply + r + 4)),
             *((uint32_t *)(gcp_reply + r + 8)),  *((uint32_t *)(gcp_reply + r + 12)));
    }
    munmap(vm, BINDER_VM_SIZE);
    close(fd);
    if (ret == 0) LOGE("[raw_binder] gcp: getContentProvider sent (should start provider host proc, caller=null)");
    else LOGE("[raw_binder] gcp: getContentProvider transaction failed");
    return ret;
}

// Globals set from Java at init time
uint32_t g_ams_handle = 0;
uint32_t g_open_content_uri_code = 0;
uint32_t g_get_content_provider_code = 0;
const char *g_open_content_uri_str = nullptr;
uint32_t g_set_enabled_code = 0;

// IPackageManager interface token
static const char16_t IPACKAGE_MANAGER[] = u"android.content.pm.IPackageManager";
// setApplicationEnabledSetting ordinal：设备反射实测 SDK33=82（旧硬编码 81 错）。
// 由 Java 反射 TRANSACTION_setApplicationEnabledSetting 注入 g_set_enabled_code，自适应 ROM。
#define PKG_MGR_SET_APP_ENABLED_DEFAULT 82

int OLLVM_MEDIUM_PROTECT raw_binder_set_enabled(const char *packageName) {
    int fd = open("/dev/binder", O_RDWR | O_CLOEXEC);
    if (fd < 0) {
        LOGE("[raw_binder] set_enabled: open /dev/binder failed");
        return -1;
    }
    void *vm = mmap(NULL, BINDER_VM_SIZE, PROT_READ, MAP_PRIVATE | MAP_NORESERVE, fd, 0);
    if (vm == MAP_FAILED) { close(fd); return -1; }
    uint32_t max_threads = 0;
    ioctl(fd, BINDER_SET_MAX_THREADS, &max_threads);
    uint32_t enter_cmd = BC_ENTER_LOOPER;
    struct binder_write_read enter_bwr;
    memset(&enter_bwr, 0, sizeof(enter_bwr));
    enter_bwr.write_size = sizeof(enter_cmd);
    enter_bwr.write_buffer = (binder_uintptr_t)&enter_cmd;
    ioctl(fd, BINDER_WRITE_READ, &enter_bwr);

    // Find PackageManager handle by probing (similar to AMS, usually handle 2-5)
    uint32_t set_enabled_code = g_set_enabled_code;
    if (set_enabled_code == 0) set_enabled_code = PKG_MGR_SET_APP_ENABLED_DEFAULT;
    uint32_t pkg_handle = 0;
    for (uint32_t h = 1; h <= 20; h++) {
        uint8_t probe[512];
        int pos = 0;
        pos += parcel_write_interface_token(probe + pos, IPACKAGE_MANAGER,
                                            sizeof(IPACKAGE_MANAGER)/sizeof(char16_t) - 1);
        // setApplicationEnabledSetting(packageName, newState=1, flags=0, userId=0, callingPackage=null)
        pos += parcel_write_string16_from_utf8(probe + pos, packageName);
        *((int32_t *)(probe + pos)) = 1; pos += 4; // COMPONENT_ENABLED_STATE_ENABLED
        *((int32_t *)(probe + pos)) = 0; pos += 4; // flags
        *((int32_t *)(probe + pos)) = 0; pos += 4; // userId
        // callingPackage = null (string length -1)
        *((int32_t *)(probe + pos)) = -1; pos += 4;

        uint8_t reply[256];
        memset(reply, 0, sizeof(reply));
        int r = do_binder_transaction(fd, h, set_enabled_code, probe, pos, reply, sizeof(reply));
        if (r == 0) {
            int32_t ex = *((int32_t *)reply);
            if (ex == 0) {
                pkg_handle = h;
                LOGD("[raw_binder] set_enabled: PackageManager handle=%u, success!", h);
                break;
            }
        }
    }

    munmap(vm, BINDER_VM_SIZE);
    close(fd);

    if (pkg_handle == 0) {
        LOGE("[raw_binder] set_enabled: failed to find PackageManager handle");
        return -1;
    }
    return 0;
}
