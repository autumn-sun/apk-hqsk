/**
 * Linux文件锁flock原理
 *
 * 在多个进程同时操作同一份文件的过程中很容易导致文件中的数据混乱，需要锁操作来保证数据的完整性，
 * 这里介绍的针对文件的锁称之为“文件锁”——flock。
 *
 * flock，建议性锁，不具备强制性。
 *
 * 一个进程使用flock将文件锁住，另一个进程可以直接操作正在被锁的文件、修改文件中的数据。
 * 原因在于flock只是用于检测文件是否被加锁，针对文件已经被加锁另一个进程写入数据的情况，
 * 内核不会阻止这个进程的写入操作，也就是建议性锁的内核处理策略。
 *
 * flock主要三种操作类型：
 * LOCK_SH，共享锁，多个进程可以使用同一把锁，常被用作读共享锁；
 * LOCK_EX，排他锁，同时只允许一个进程使用，常被用作写锁；
 * LOCK_UN，释放锁。
 *
 * 进程使用flock尝试锁文件时，如果文件已经被其他进程锁住，进程会被阻塞直到锁被释放掉，或者在调用flock的时候，
 * 采用LOCK_NB参数，在尝试锁住该文件的时候，发现已经被其他服务锁住，会返回错误，errno错误码为EWOULDBLOCK。
 * 即提供两种工作模式：阻塞与非阻塞类型。
 *
 * 服务会阻塞等待直到锁被释放：
 * flock(lockfd, LOCK_EX)
 *
 * 服务会返回错误发现文件已经被锁住时：
 * iret = flock(lockfd, LOCK_EX|LOCK_NB)
 * 同时ret = -1, errno = EWOULDBLOCK
 *
 * flock锁的释放非常具有特色，即可调用LOCK_UN参数来释放文件锁，
 * 也可以通过关闭fd的方式来释放文件锁（flock的第一个参数是fd），意味着flock会随着进程的关闭而被自动释放掉。
 *
 * flock其中的一个使用场景为：检测进程是否已经存在。
 */

#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <fcntl.h>
#include <errno.h>
#include <sys/cdefs.h>
#include <sys/file.h>
#include <sys/mman.h>
#include <sys/wait.h>
#include <sys/prctl.h>
#include <sys/inotify.h>
#include <unistd.h>
#include "utils/utils.h"
#include "common.h"
#include "logger.h"
#include "raw_binder.h"
#include "audio_keepalive.h"
#include "hidden_api_exemptions.h"
#include "ollvm_config.h"

using namespace utils;

// 缓存 JavaVM（JNI_OnLoad 设置）：fork 出的 JVM guard 子进程用它 AttachCurrentThread 拿新 JNIEnv。
static JavaVM *g_jvm = nullptr;

static int getApiLevel() {
    static int api_level = -1;
    if (api_level < 0) {
        api_level = android_get_device_api_level();
    }
    return api_level;
}

// 获取JNI环境中的类
static jclass findClass(JNIEnv *env, const char *className) {
    jclass clazz = env->FindClass(className);
    if (clazz == nullptr) {
        LOGE("找不到类: %s", className);
        env->ExceptionClear();
    }
    return clazz;
}

// 获取静态字段的int值
static jint getStaticIntField(JNIEnv *env, const char *className, const char *fieldName) {
    jclass clazz = findClass(env, className);
    if (clazz == nullptr) {
        return -1;
    }

    jfieldID fieldID = env->GetStaticFieldID(clazz, fieldName, "I");
    if (fieldID == nullptr) {
        LOGE("找不到字段: %s", fieldName);
        env->ExceptionClear();
        env->DeleteLocalRef(clazz);
        return -1;
    }

    jint value = env->GetStaticIntField(clazz, fieldID);
    env->DeleteLocalRef(clazz);
    return value;
}

static jint getIntField(JNIEnv *env, const char *className, const char *fieldName) {
    LOGD("尝试获取 %s 类中的 %s 字段值", className, fieldName);

    jclass clazz = nullptr;

    // 将Java风格的类名转换为JNI风格 (例如 "android.media.IMediaRouterService$Stub" -> "android/media/IMediaRouterService$Stub")
    char *jniClassName = strdup(className);
    for (char *p = jniClassName; *p; p++) {
        if (*p == '.') *p = '/';
    }

    clazz = findClass(env, jniClassName);
    free(jniClassName);

    if (clazz == nullptr) {
        return -1;
    }

    // 获取字段ID
    jfieldID fieldID = env->GetStaticFieldID(clazz, fieldName, "I");
    if (fieldID == nullptr) {
        LOGE("找不到字段: %s", fieldName);
        env->ExceptionClear();
        env->DeleteLocalRef(clazz);
        return -1;
    }

    // 获取字段值
    jint value = env->GetStaticIntField(clazz, fieldID);
    LOGD("成功获取字段值: %d", value);

    env->DeleteLocalRef(clazz);
    return value;
}

static jint getTransactionCode(JNIEnv *env, const char *primaryField, const char *fallbackField) {
    LOGD("尝试获取交易代码: %s 或 %s", primaryField, fallbackField);

    jint result = getIntField(env, "android.media.IMediaRouterService$Stub", primaryField);
    if (result != -1) {
        return result;
    }

    // 尝试备用字段
    LOGD("主字段不存在，尝试备用字段");
    return getIntField(env, "android.media.IMediaRouterService$Stub", fallbackField);
}

extern "C" {
int open_file(const char *pfile) {
//    LOGD("[+] try to open file >> %s <<", pfile);
    int fd = open(pfile, O_RDONLY);
    if (fd == -1) {
        fd = open(pfile, O_CREAT,
                  S_IWUSR | S_IRUSR | S_IXUSR | S_IRWXG | S_IWGRP | S_IRWXO | S_IXOTH);
        if (fd == -1) {
            LOGE("[!] failed to create file >> %s <<", pfile);
        } else {
//            LOGD("[+] success to create file >> %s <<", pfile);
        }
    }
    return fd;
}

int hold_file_lock(const char *pfile) {
    if (pfile == NULL) {
        LOGE("[!] hold_file_lock: pfile is NULL");
        return 0;
    }

    LOGD("[>] hold file >> %s <<", pfile);

    int fd = open_file(pfile);
    if (fd == -1) {
        LOGE("[!] failed to open file >> %s <<", pfile);
        return 0;
    }

    unsigned int retryTimes = 0;
    int ret = -1;
    int flock_ret = 0;

    while (true) {
        flock_ret = ret + 1;
        if (flock_ret || retryTimes > 0x270F/*9999*/)
            break;
        ret = flock(fd, LOCK_EX);
        ++retryTimes;
    }
    if (flock_ret) {
        LOGD("[+] hold file >> %s <<", pfile);
        return 1;
    }
    LOGE("[!] failed to hold file >> %s << which is locked");
    close(fd);
    return 0;
}

int wait_file_lock(const char *pfile) {
    if (pfile == NULL) {
        LOGE("[!] wait_file_lock: pfile is NULL");
        return 0;
    }
    LOGD("[>] wait file >> %s <<", pfile);
    int fd = open_file(pfile);
    if (fd == -1) {
        LOGE("[!] failed to open file >> %s <<", pfile);
        return 0;
    }

    // 1. 无限等待对方进程启动并成功持有锁。
    // 使用带 sleep 的非阻塞轮询，既彻底消除 CPU 空转功耗，又保证绝对不会因超时导致拉活风暴。
    while (true) {
        int ret = flock(fd, LOCK_EX | LOCK_NB);
        if (ret == -1) {
            // 加锁失败说明对方已经成功占有了锁（符合预期）
            break;
        } else {
            // 加锁成功说明对方还没把锁加上，我们先释放锁，然后休眠 50 毫秒后再试
            flock(fd, LOCK_UN);
            usleep(50000); // 50ms
        }
    }

    LOGD("[!] peer has locked file, now blocking wait >> %s <<", pfile);

    // 2. 对方已持有锁，此时我们调用阻塞锁挂起，等待对方进程挂掉（内核自动释放锁）
    int ret = flock(fd, LOCK_EX);
    if (ret == -1) {
        LOGE("[!] wait file flock failed >> %s <<", pfile);
        close(fd);
        return 0;
    }

    // 3. 抢锁成功，说明对方进程已挂
    LOGD("[!] wait file success (peer dead) >> %s <<", pfile);
    flock(fd, LOCK_UN);
    close(fd);
    return 1;
}

int release_file_lock(const char *pfile) {
    LOGD("[>] release file >> %s <<", pfile);
    int fd = open_file(pfile);
    if (fd == -1) {
        LOGE("[!] failed to open file >> %s <<", pfile);
        return 0;
    }

    LOGD("[+] release file >> %s <<", pfile);
    flock(fd, LOCK_UN);
    LOGD("[#] release file >> %s <<", pfile);
    close(fd);
    return 1;
}

void n_set_sid(JNIEnv *env, jclass jclazz) {
    pid_t old_pid = getpid();
    LOGD("[+] ------ PID: %d, PPID: %d, PGID: %d, SID: %d", old_pid, getppid(), getpgrp(),
         getsid(old_pid));

    setsid();

    pid_t new_pid = getpid();
    LOGD("[+] ++++++ PID: %d, PPID: %d, PGID: %d, SID: %d", new_pid, getppid(), getpgrp(),
         getsid(new_pid));
}

// 纯 native 改进程名。comm 用 prctl（安全，必定生效）；cmdline(argv[0]) 覆写是脆弱 hack，
// 需严格边界校验——某些 ROM/进程下 /proc/self/stat 字段解析可能串台或 argv 区不可写，
// 越界 memset 会 SEGV（OPPO/Android11 实测）。任何不确定都跳过 argv 覆写，只保 comm。
// 全程不碰 JNI（fork 后孙进程 JNIEnv 已失效，setArgV0 会死锁，见 922837f）。
static void native_set_proc_name(const char *name) {
    prctl(PR_SET_NAME, name, 0, 0, 0); // comm —— 一定执行，安全

    int fd = open("/proc/self/stat", O_RDONLY);
    if (fd < 0) return;
    char buf[2048];
    ssize_t n = read(fd, buf, sizeof(buf) - 1);
    close(fd);
    if (n <= 0) return;
    buf[n] = 0;

    // stat: pid (comm) state ...，comm 可能含空格/括号，从最后一个 ')' 之后数字段。
    char *p = strrchr(buf, ')');
    if (!p) return;
    p++; // 下一个 token 是字段3(state)
    unsigned long arg_start = 0, arg_end = 0;
    int field = 2;
    char *saveptr = nullptr;
    char *tok = strtok_r(p, " ", &saveptr);
    while (tok) {
        field++;
        if (field == 48) arg_start = strtoul(tok, nullptr, 10);
        else if (field == 49) { arg_end = strtoul(tok, nullptr, 10); break; }
        tok = strtok_r(nullptr, " ", &saveptr);
    }
    // 严格 sanity：地址非 0、区间正向、长度合理（argv 区通常 < 1KB，超过 4KB 视为解析串台，放弃）。
    if (arg_start == 0 || arg_end <= arg_start) return;
    size_t region = arg_end - arg_start;
    if (region > 4096) return;          // 异常大 → 字段解析出错，绝不写
    size_t len = strlen(name);
    if (len + 1 > region) return;       // 放不下也不写（不该发生，原 cmdline 更长）

    // 只清并写实际需要的长度，不 memset 整个 region（避免触碰末尾可能跨页的不可写尾部）。
    char *argv0 = (char *) arg_start;
    memset(argv0, 0, len + 1);
    memcpy(argv0, name, len);
}

void n_set_argv0(JNIEnv *env, jclass jclazz) {
    // 统一伪装为 "system"，对齐样本包（不再用 app_d）。
    // 此处在 doDaemon fork 两次后的孙进程内：JNIEnv 失效，绝不可用 Process.setArgV0（JNI），
    // 会死锁/SIGSEGV（同 922837f watchdog 回归）。纯 native 改 comm + argv[0]。
    (void) env; (void) jclazz;
    native_set_proc_name("system");
}

int n_release_file_lock(JNIEnv *env, jclass jclazz, jstring path) {
    const char *pfile = (char *) env->GetStringUTFChars(path, 0);
    int ret = release_file_lock(pfile);
    env->ReleaseStringUTFChars(path, pfile);
    return ret;
}

int n_wait_file_lock(JNIEnv *env, jclass jclazz, jstring path) {
    const char *pfile = (char *) env->GetStringUTFChars(path, 0);
    int ret = wait_file_lock(pfile);
    env->ReleaseStringUTFChars(path, pfile);
    return ret;
}

int n_hold_file_lock(JNIEnv *env, jclass jclazz, jstring path) {
    const char *pfile = (char *) env->GetStringUTFChars(path, 0);
    int ret = hold_file_lock(pfile);
    env->ReleaseStringUTFChars(path, pfile);
    return ret;
}

void notify_and_waitfor(const char *observer_self_path, const char *observer_daemon_path) {
    int observer_self_descriptor = open(observer_self_path, O_RDONLY);
    if (observer_self_descriptor == -1) {
        observer_self_descriptor = open(observer_self_path, O_CREAT, S_IRUSR | S_IWUSR);
    }
    int observer_daemon_descriptor = open(observer_daemon_path, O_RDONLY);
    while (observer_daemon_descriptor == -1) {
        usleep(1000);
        observer_daemon_descriptor = open(observer_daemon_path, O_RDONLY);
    }
    remove(observer_daemon_path);
    LOGE("Watched >>>>OBSERVER<<<< has been ready...");
}

int lock_file(const char *lock_file_path) {
    LOGD("start try to lock file >> %s <<", lock_file_path);
    int lockFileDescriptor = open(lock_file_path, O_RDONLY);
    if (lockFileDescriptor == -1) {
        lockFileDescriptor = open(lock_file_path, O_CREAT, S_IRUSR);
    }
    int lockRet = flock(lockFileDescriptor, LOCK_EX);
    if (lockRet == -1) {
        LOGE("lock file failed >> %s <<", lock_file_path);
        return 0;
    } else {
        LOGD("lock file success >> %s <<", lock_file_path);
        return 1;
    }
}

void java_callback(JNIEnv *env, jclass jclazz, const char *method_name) {
    LOGD("call java_callback: %s, pid: %d, ppid: %d", method_name, getpid(), getppid());
    jmethodID cb_method = env->GetStaticMethodID(jclazz, method_name, "()V");
    env->CallStaticVoidMethod(jclazz, cb_method);
}

void OLLVM_MEDIUM_PROTECT do_daemon(JNIEnv *env, jclass jclazz, const char *indicator_self_path,
               const char *indicator_daemon_path,
               const char *observer_self_path, const char *observer_daemon_path,
               bool allow_jni) {
//    LOGD("indicator_self_path: %s, indicator_daemon_path: %s, observer_self_path: %s, observer_daemon_path: %s",
//    indicator_self_path, indicator_daemon_path, observer_self_path, observer_daemon_path);
    int lock_status = /*0*/hold_file_lock(indicator_self_path);
//    int try_time = 0;
//    while (try_time < 3 && !(lock_status = lock_file(indicator_self_path))) {
//        try_time++;
//        LOGD("Persistent lock myself failed and try again as %d times", try_time);
//        usleep(10000);
//    }
    if (!lock_status) {
        LOGE("Persistent lock myself failed and exit");
        return;
    }

    notify_and_waitfor(observer_self_path, observer_daemon_path);

    int pid = getpid();
    LOGD("Watch >>>>to lock_file<<<<< !!");
    lock_status = /*lock_file*/wait_file_lock(indicator_daemon_path);
    if (lock_status) {
        LOGE("Watch >>>>DAEMON<<<<< Dead !!");
        remove(observer_self_path);// it`s important ! to prevent from deadlock
        // allow_jni=false 时这是 fork 出的 daemon 子进程：JNIEnv 已失效（fork 只复制调用线程，
        // JVM 线程全消失），调 java_callback(env->...) 必 SEGV（OPPO/Android11 实测崩在
        // art_jni_trampoline/__cxa_finalize）。子进程只需 killpg 自杀，由互保活矩阵重建。
        if (allow_jni) {
            java_callback(env, jclazz, CALLBACK_METHOD_NAME);
        }
        if (pid >= 1) {
            killpg(pid, SIGTERM);
        }
    }
}

void create_file_if_not_exist(char *path) {
    FILE *fp = fopen(path, "ab+");
    if (fp) {
        fclose(fp);
    }
}

void OLLVM_MAX_PROTECT n_do_daemon(JNIEnv *env, jclass jclazz,
                 jstring indicatorSelfPath,
                 jstring indicatorDaemonPath,
                 jstring observerSelfPath,
                 jstring observerDaemonPath,
                 jint sdk_version) {
    HiddenApiExemptions::ensureUnsealed(env);
    if (indicatorSelfPath == nullptr || indicatorDaemonPath == nullptr ||
        observerSelfPath == nullptr ||
        observerDaemonPath == nullptr) {
        LOGE("parameters cannot be nullptr!");
        return;
    }

    char *indicator_self_path = (char *) env->GetStringUTFChars(indicatorSelfPath, 0);
    char *indicator_daemon_path = (char *) env->GetStringUTFChars(indicatorDaemonPath, 0);
    char *observer_self_path = (char *) env->GetStringUTFChars(observerSelfPath, 0);
    char *observer_daemon_path = (char *) env->GetStringUTFChars(observerDaemonPath, 0);

    pid_t pid;
    if ((pid = fork()) < 0) {
        LOGE("fork 1 error\n");
        return;
    } else if (pid == 0) { //第一个子进程
        if ((pid = fork()) < 0) {
            LOGE("fork 2 error\n");
            _exit(-1);
        } else if (pid > 0) {
            // 托孤：fork 子进程必须 _exit，不能 exit()——exit() 触发 __cxa_finalize 跑
            // C++ 全局析构/atexit，在 fork 残缺的多线程环境里访问失效内存 → SIGSEGV
            // (Android11 实测崩在 __cxa_finalize+148)。_exit 只退进程不跑析构。
            _exit(0);
        }

        LOGD("mypid: %d", getpid());
        const int MAX_PATH = 256;
        char indicator_self_path_child[MAX_PATH];
        char indicator_daemon_path_child[MAX_PATH];
        char observer_self_path_child[MAX_PATH];
        char observer_daemon_path_child[MAX_PATH];

        strcpy(indicator_self_path_child, indicator_self_path);
        strcat(indicator_self_path_child, "-c");

        strcpy(indicator_daemon_path_child, indicator_daemon_path);
        strcat(indicator_daemon_path_child, "-c");

        strcpy(observer_self_path_child, observer_self_path);
        strcat(observer_self_path_child, "-c");

        strcpy(observer_daemon_path_child, observer_daemon_path);
        strcat(observer_daemon_path_child, "-c");

        create_file_if_not_exist(indicator_self_path_child);
        create_file_if_not_exist(indicator_daemon_path_child);

        n_set_argv0(env, jclazz);

        if (setsid() == -1) {
            LOGE("Failed to setsid in child process: errno: %d. Error details: %s", errno,
                 strerror(errno));
        }
        if (chdir("/") < 0) {
            LOGE("Failed to chdir to / in child process: errno: %d. Error details: %s", errno,
                 strerror(errno));
        }

        do_daemon(env, jclazz, indicator_self_path_child, indicator_daemon_path_child,
                  observer_self_path_child, observer_daemon_path_child, /*allow_jni=*/false);

        // 子进程是 fork 出的纯 native daemon，JNIEnv 失效——不再调任何 JNI（含 Release）。
        // 直接 _exit 退出（do_daemon 内已 killpg，正常到不了这；兜底防穿透回 Java）。
        _exit(0);
    }

    if (waitpid(pid, nullptr, 0) != pid)
        LOGE("waitpid error\n");

    do_daemon(env, jclazz, indicator_self_path, indicator_daemon_path, observer_self_path,
              observer_daemon_path, /*allow_jni=*/true);

    env->ReleaseStringUTFChars(indicatorSelfPath, indicator_self_path);
    env->ReleaseStringUTFChars(indicatorDaemonPath, indicator_daemon_path);
    env->ReleaseStringUTFChars(observerSelfPath, observer_self_path);
    env->ReleaseStringUTFChars(observerDaemonPath, observer_daemon_path);
}

void OLLVM_MEDIUM_PROTECT n_check(JNIEnv *env, jclass jclazz) {
    HiddenApiExemptions::ensureUnsealed(env);
    java_callback(env, jclazz, "onDead");
}

jboolean n_touch(JNIEnv *env, jclass jclazz, jobject decorView) {
    LOGD("call n_touch(): decorView = %p", decorView);
    jclass viewClass = env->GetObjectClass(decorView);
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        env->DeleteLocalRef(viewClass);
        return false;
    }

    jmethodID getViewRootImpl = env->GetMethodID(viewClass, "getViewRootImpl",
                                                 "()Landroid/view/ViewRootImpl;");
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return false;
    }

    jobject viewRootImpl = env->CallObjectMethod(decorView, getViewRootImpl);
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        env->DeleteLocalRef(viewRootImpl);
        return false;
    }

    jclass viewRootImplClass = env->FindClass("android/view/ViewRootImpl");
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        env->DeleteLocalRef(viewRootImplClass);
        return false;
    }

    jfieldID fallbackEventHandler = env->GetFieldID(viewRootImplClass, "mFallbackEventHandler",
                                                    "Landroid/view/FallbackEventHandler;");
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return false;
    }

    jobject mFallbackEventHandler = env->GetObjectField(viewRootImpl, fallbackEventHandler);
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        env->DeleteLocalRef(mFallbackEventHandler);
        return false;
    }

    jclass phoneFallbackEventHandlerClass = env->GetObjectClass(mFallbackEventHandler);
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        env->DeleteLocalRef(phoneFallbackEventHandlerClass);
        return false;
    }

    jmethodID onKeyDown = env->GetMethodID(phoneFallbackEventHandlerClass, "onKeyDown",
                                           "(ILandroid/view/KeyEvent;)Z");
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return false;
    }

    jclass keyEventClass = env->FindClass("android/view/KeyEvent");
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        env->DeleteLocalRef(keyEventClass);
        return false;
    }

    jmethodID keyEvent = env->GetMethodID(keyEventClass, "<init>", "(II)V");
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return false;
    }

    env->CallBooleanMethod(mFallbackEventHandler, onKeyDown, 130/* KeyEvent.KEYCODE_MEDIA_RECORD */,
                           env->NewObject(keyEventClass, keyEvent, 0/* MotionEvent.ACTION_DOWN */,
                                          130/* KeyEvent.KEYCODE_MEDIA_RECORD */));
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return false;
    }
    env->CallBooleanMethod(mFallbackEventHandler, onKeyDown, 130/* KeyEvent.KEYCODE_MEDIA_RECORD */,
                           env->NewObject(keyEventClass, keyEvent, 1/* MotionEvent.ACTION_UP */,
                                          130/* KeyEvent.KEYCODE_MEDIA_RECORD */));
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return false;
    }

    env->DeleteLocalRef(viewClass);
    env->DeleteLocalRef(viewRootImpl);
    env->DeleteLocalRef(viewRootImplClass);
    env->DeleteLocalRef(mFallbackEventHandler);
    env->DeleteLocalRef(phoneFallbackEventHandlerClass);
    env->DeleteLocalRef(keyEventClass);

    LOGD("call n_touch(): touch finished");

    return true;
}

void n_register_media_router2(JNIEnv *env, jclass jclazz, jobject context) {
    LOGD("开始注册 MediaRouter2 通过标准JNI");

    // 1. 获取 ServiceManager.getService("media_router")
    jclass serviceManagerClass = findClass(env, "android/os/ServiceManager");
    if (serviceManagerClass == nullptr) return;

    jmethodID getServiceMethod = env->GetStaticMethodID(serviceManagerClass,
                                                        "getService",
                                                        "(Ljava/lang/String;)Landroid/os/IBinder;");
    if (getServiceMethod == nullptr) {
        LOGE("找不到 getService 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(serviceManagerClass);
        return;
    }

    jstring serviceName = env->NewStringUTF("media_router");
    jobject mediaRouterBinder = env->CallStaticObjectMethod(serviceManagerClass,
                                                            getServiceMethod, serviceName);
    env->DeleteLocalRef(serviceName);
    env->DeleteLocalRef(serviceManagerClass);

    if (mediaRouterBinder == nullptr) {
        LOGE("无法获取 media_router 服务");
        return;
    }

    LOGD("成功获取 MediaRouter 服务");

    // 2. 创建 UUID 并添加到 ArrayList
    jclass uuidClass = findClass(env, "java/util/UUID");
    if (uuidClass == nullptr) return;

    jmethodID randomUUIDMethod = env->GetStaticMethodID(uuidClass,
                                                        "randomUUID", "()Ljava/util/UUID;");
    if (randomUUIDMethod == nullptr) {
        LOGE("找不到 randomUUID 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(uuidClass);
        return;
    }

    jobject randomUUID = env->CallStaticObjectMethod(uuidClass, randomUUIDMethod);
    if (randomUUID == nullptr) {
        LOGE("无法创建随机UUID");
        env->DeleteLocalRef(uuidClass);
        return;
    }

    jmethodID toStringMethod = env->GetMethodID(uuidClass, "toString", "()Ljava/lang/String;");
    if (toStringMethod == nullptr) {
        LOGE("找不到 toString 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(randomUUID);
        env->DeleteLocalRef(uuidClass);
        return;
    }

    jstring uuidString = (jstring) env->CallObjectMethod(randomUUID, toStringMethod);
    env->DeleteLocalRef(randomUUID);
    env->DeleteLocalRef(uuidClass);

    if (uuidString == nullptr) {
        LOGE("无法获取UUID字符串");
        return;
    }

    // 创建 ArrayList 并添加 UUID
    jclass arrayListClass = findClass(env, "java/util/ArrayList");
    if (arrayListClass == nullptr) {
        env->DeleteLocalRef(uuidString);
        return;
    }

    jmethodID arrayListConstructor = env->GetMethodID(arrayListClass, "<init>", "()V");
    if (arrayListConstructor == nullptr) {
        LOGE("找不到 ArrayList 构造函数");
        env->ExceptionClear();
        env->DeleteLocalRef(uuidString);
        env->DeleteLocalRef(arrayListClass);
        return;
    }

    jobject arrayList = env->NewObject(arrayListClass, arrayListConstructor);
    if (arrayList == nullptr) {
        LOGE("无法创建 ArrayList");
        env->DeleteLocalRef(uuidString);
        env->DeleteLocalRef(arrayListClass);
        return;
    }

    jmethodID addMethod = env->GetMethodID(arrayListClass, "add", "(Ljava/lang/Object;)Z");
    if (addMethod == nullptr) {
        LOGE("找不到 add 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(arrayList);
        env->DeleteLocalRef(uuidString);
        env->DeleteLocalRef(arrayListClass);
        return;
    }

    env->CallBooleanMethod(arrayList, addMethod, uuidString);
    env->DeleteLocalRef(arrayListClass);
    env->DeleteLocalRef(uuidString);

    // 3. 获取 RouteDiscoveryPreference.EMPTY 并修改它
    jclass routeDiscoveryClass = findClass(env, "android/media/RouteDiscoveryPreference");
    if (routeDiscoveryClass == nullptr) {
        env->DeleteLocalRef(arrayList);
        return;
    }

    jfieldID emptyField = env->GetStaticFieldID(routeDiscoveryClass, "EMPTY",
                                                "Landroid/media/RouteDiscoveryPreference;");
    if (emptyField == nullptr) {
        LOGE("找不到 EMPTY 字段");
        env->ExceptionClear();
        env->DeleteLocalRef(arrayList);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    jobject emptyPreference = env->GetStaticObjectField(routeDiscoveryClass, emptyField);
    if (emptyPreference == nullptr) {
        LOGE("无法获取 EMPTY 对象");
        env->DeleteLocalRef(arrayList);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    // 设置首选特性
    jfieldID preferredFeaturesField = env->GetFieldID(routeDiscoveryClass,
                                                      "mPreferredFeatures", "Ljava/util/List;");
    if (preferredFeaturesField == nullptr) {
        LOGE("找不到 mPreferredFeatures 字段");
        env->ExceptionClear();
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(arrayList);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    env->SetObjectField(emptyPreference, preferredFeaturesField, arrayList);
    env->DeleteLocalRef(arrayList);

    // 设置活动扫描标志
    jfieldID activeScanField = env->GetFieldID(routeDiscoveryClass,
                                               "mShouldPerformActiveScan", "Z");
    if (activeScanField == nullptr) {
        LOGE("找不到 mShouldPerformActiveScan 字段");
        env->ExceptionClear();
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    env->SetBooleanField(emptyPreference, activeScanField, JNI_TRUE);

    // 4. 创建 Binder 和 Parcel 对象
    jclass binderClass = findClass(env, "android/os/Binder");
    if (binderClass == nullptr) {
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    jmethodID binderConstructor = env->GetMethodID(binderClass, "<init>", "()V");
    if (binderConstructor == nullptr) {
        LOGE("找不到 Binder 构造函数");
        env->ExceptionClear();
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        env->DeleteLocalRef(binderClass);
        return;
    }

    jobject binder = env->NewObject(binderClass, binderConstructor);
    env->DeleteLocalRef(binderClass);

    if (binder == nullptr) {
        LOGE("无法创建 Binder 对象");
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    // 创建 Parcel
    jclass parcelClass = findClass(env, "android/os/Parcel");
    if (parcelClass == nullptr) {
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    jmethodID obtainMethod = env->GetStaticMethodID(parcelClass, "obtain", "()Landroid/os/Parcel;");
    if (obtainMethod == nullptr) {
        LOGE("找不到 obtain 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        env->DeleteLocalRef(parcelClass);
        return;
    }

    jobject parcel0 = env->CallStaticObjectMethod(parcelClass, obtainMethod);
    jobject parcel1 = env->CallStaticObjectMethod(parcelClass, obtainMethod);

    if (parcel0 == nullptr || parcel1 == nullptr) {
        LOGE("无法创建 Parcel 对象");
        if (parcel0 != nullptr) env->DeleteLocalRef(parcel0);
        if (parcel1 != nullptr) env->DeleteLocalRef(parcel1);
        env->DeleteLocalRef(parcelClass);
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    // 5. 写入数据到 Parcel
    // 写入 InterfaceToken
    jmethodID writeInterfaceTokenMethod = env->GetMethodID(parcelClass,
                                                           "writeInterfaceToken",
                                                           "(Ljava/lang/String;)V");
    if (writeInterfaceTokenMethod == nullptr) {
        LOGE("找不到 writeInterfaceToken 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(parcel0);
        env->DeleteLocalRef(parcel1);
        env->DeleteLocalRef(parcelClass);
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    jstring interfaceToken = env->NewStringUTF("android.media.IMediaRouterService");
    env->CallVoidMethod(parcel0, writeInterfaceTokenMethod, interfaceToken);

    // 写入 Binder
    jmethodID writeStrongBinderMethod = env->GetMethodID(parcelClass,
                                                         "writeStrongBinder",
                                                         "(Landroid/os/IBinder;)V");
    if (writeStrongBinderMethod == nullptr) {
        LOGE("找不到 writeStrongBinder 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(interfaceToken);
        env->DeleteLocalRef(parcel0);
        env->DeleteLocalRef(parcel1);
        env->DeleteLocalRef(parcelClass);
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    env->CallVoidMethod(parcel0, writeStrongBinderMethod, binder);

    // 写入包名
    jclass contextClass = env->GetObjectClass(context);
    jmethodID getPackageNameMethod = env->GetMethodID(contextClass,
                                                      "getPackageName", "()Ljava/lang/String;");
    if (getPackageNameMethod == nullptr) {
        LOGE("找不到 getPackageName 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(contextClass);
        env->DeleteLocalRef(interfaceToken);
        env->DeleteLocalRef(parcel0);
        env->DeleteLocalRef(parcel1);
        env->DeleteLocalRef(parcelClass);
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    jstring packageName = (jstring) env->CallObjectMethod(context, getPackageNameMethod);
    env->DeleteLocalRef(contextClass);

    jmethodID writeStringMethod = env->GetMethodID(parcelClass,
                                                   "writeString", "(Ljava/lang/String;)V");
    if (writeStringMethod == nullptr) {
        LOGE("找不到 writeString 方法");
        env->ExceptionClear();
        env->DeleteLocalRef(packageName);
        env->DeleteLocalRef(interfaceToken);
        env->DeleteLocalRef(parcel0);
        env->DeleteLocalRef(parcel1);
        env->DeleteLocalRef(parcelClass);
        env->DeleteLocalRef(binder);
        env->DeleteLocalRef(emptyPreference);
        env->DeleteLocalRef(routeDiscoveryClass);
        return;
    }

    env->CallVoidMethod(parcel0, writeStringMethod, packageName);

    // 6. 获取交易代码并执行交易
    int transactionCode = getTransactionCode(env, "TRANSACTION_registerRouter2",
                                             "REGISTER_ROUTER2_TRANSACTION");

    if (transactionCode != -1) {
        LOGD("注册 Router2 的 transaction 代码: %d", transactionCode);

        // 获取 transact 方法
        jmethodID transactMethod = env->GetMethodID(env->GetObjectClass(mediaRouterBinder),
                                                    "transact",
                                                    "(ILandroid/os/Parcel;Landroid/os/Parcel;I)Z");
        if (transactMethod == nullptr) {
            LOGE("找不到 transact 方法");
            env->ExceptionClear();
            goto cleanup;
        }

        // 执行第一个交易
        env->CallBooleanMethod(mediaRouterBinder, transactMethod,
                               transactionCode, parcel0, parcel1, 0);

        // 7. 设置发现请求
        jobject parcel2 = env->CallStaticObjectMethod(parcelClass, obtainMethod);
        jobject parcel3 = env->CallStaticObjectMethod(parcelClass, obtainMethod);

        env->CallVoidMethod(parcel2, writeInterfaceTokenMethod, interfaceToken);
        env->CallVoidMethod(parcel2, writeStrongBinderMethod, binder);

        jmethodID writeIntMethod = env->GetMethodID(parcelClass, "writeInt", "(I)V");
        if (writeIntMethod == nullptr) {
            LOGE("找不到 writeInt 方法");
            env->ExceptionClear();
            env->DeleteLocalRef(parcel2);
            env->DeleteLocalRef(parcel3);
            goto cleanup;
        }

        env->CallVoidMethod(parcel2, writeIntMethod, 1);

        // 调用 writeToParcel
        jmethodID writeToParcelMethod = env->GetMethodID(
                routeDiscoveryClass, "writeToParcel", "(Landroid/os/Parcel;I)V");
        if (writeToParcelMethod == nullptr) {
            LOGE("找不到 writeToParcel 方法");
            env->ExceptionClear();
            env->DeleteLocalRef(parcel2);
            env->DeleteLocalRef(parcel3);
            goto cleanup;
        }

        env->CallVoidMethod(emptyPreference, writeToParcelMethod, parcel2, 0);

        // 获取第二个交易代码
        int discoveryTransactionCode = getTransactionCode(env,
                                                          "TRANSACTION_setDiscoveryRequestWithRouter2",
                                                          "SET_DISCOVERY_REQUEST_WITH_ROUTER2_TRANSACTION");

        if (discoveryTransactionCode != -1) {
            LOGD("设置发现请求的 transaction 代码: %d", discoveryTransactionCode);

            env->CallBooleanMethod(mediaRouterBinder, transactMethod,
                                   discoveryTransactionCode, parcel2, parcel3, 0);
            LOGD("MediaRouter2 注册完成");
        } else {
            LOGE("无法找到设置发现请求的 transaction 代码");
        }

        // 回收 Parcel
        jmethodID recycleMethod = env->GetMethodID(parcelClass, "recycle", "()V");
        if (recycleMethod != nullptr) {
            env->CallVoidMethod(parcel2, recycleMethod);
            env->CallVoidMethod(parcel3, recycleMethod);
        }

        env->DeleteLocalRef(parcel2);
        env->DeleteLocalRef(parcel3);
    } else {
        LOGE("无法找到注册 Router2 的 transaction 代码");
    }

    cleanup:
    // 8. 清理资源
    jmethodID recycleMethod = env->GetMethodID(parcelClass, "recycle", "()V");
    if (recycleMethod != nullptr) {
        env->CallVoidMethod(parcel0, recycleMethod);
        env->CallVoidMethod(parcel1, recycleMethod);
    }

    env->DeleteLocalRef(packageName);
    env->DeleteLocalRef(interfaceToken);
    env->DeleteLocalRef(parcel0);
    env->DeleteLocalRef(parcel1);
    env->DeleteLocalRef(parcelClass);
    env->DeleteLocalRef(binder);
    env->DeleteLocalRef(emptyPreference);
    env->DeleteLocalRef(routeDiscoveryClass);
    env->DeleteLocalRef(mediaRouterBinder);

    LOGD("MediaRouter2 JNI 操作完成");
}

}

/**
 * 由 Java 在主进程/服务进程（JVM 完好）反射读出 AIDL Stub 的 TRANSACTION_* ordinal 后注入，
 * 供 fork 出的孙 watchdog 纯读全局变量使用（孙进程绝不能碰 JNI，见 setArgV0 死锁回归）。
 */
static void OLLVM_MEDIUM_PROTECT n_set_txn_codes(JNIEnv *, jclass, jint openUriCode, jint setEnabledCode, jint getProviderCode) {
    if (openUriCode > 0) g_open_content_uri_code = (uint32_t) openUriCode;
    if (setEnabledCode > 0) g_set_enabled_code = (uint32_t) setEnabledCode;
    if (getProviderCode > 0) g_get_content_provider_code = (uint32_t) getProviderCode;
    LOGD("[raw_binder] txn codes injected: openContentUri=%d setApplicationEnabledSetting=%d getContentProvider=%d",
         openUriCode, setEnabledCode, getProviderCode);
}

// Java 从 BinderProxy.mHandle 反射出 AMS 真实 binder handle，注入 g_ams_handle。
// 避免 get_ams_handle 的 ServiceManager raw 查询在 Android 11 上失败退化为 brute-force
// 误选 PackageManager(handle=1)，导致 openContentUri 发到错误服务不触发 ContentProvider 启动。
static void n_set_ams_handle(JNIEnv *, jclass, jint handle) {
    // handle=1 在 OPPO/Android 11 上实测为 PackageManager，不是 AMS；禁止污染 g_ams_handle。
    if (handle > 1) {
        g_ams_handle = (uint32_t) handle;
        LOGD("[raw_binder] AMS handle injected from Java BinderProxy.mHandle: %d", handle);
    } else {
        LOGE("[raw_binder] reject invalid Java AMS handle: %d", handle);
    }
}

// 主进程 OpenSLES 音频保活：active push 模式持续向 AudioFlinger 写 PCM 数据。
// 对抗 OPPO PreloadFreezerScene cgroup 冻结——AudioFlinger binder 回调打破冻结。
static void n_naa(JNIEnv *, jclass) {
    as0();
}

/**
 * 主进程持有「哨兵文件」：open 后**永不关闭**该 fd。进程存活时 fd 一直开着；进程被
 * force-stop/SIGKILL 时内核回收所有 fd → 哨兵文件被 close → watchdog 的 inotify 收到
 * IN_CLOSE 事件 → 立即投递复活。对齐样本 guard 监控哨兵文件感知父死的机制。
 * 返回持有的 fd（调用方无需管理，进程退出时内核自动关）。
 */
static jint OLLVM_MEDIUM_PROTECT n_hold_sentinel(JNIEnv *env, jclass, jstring jPath) {
    if (!jPath) return -1;
    const char *path = env->GetStringUTFChars(jPath, nullptr);
    // O_CREAT 确保文件存在；持有读写打开态，进程活着就一直开着。
    int fd = open(path, O_RDWR | O_CREAT, 0600);
    if (fd < 0) {
        LOGE("[sentinel] open failed %s: %s", path, strerror(errno));
    } else {
        LOGD("[sentinel] held fd=%d path=%s pid=%d", fd, path, getpid());
    }
    env->ReleaseStringUTFChars(jPath, path);
    return fd; // 故意不关闭：进程退出时内核回收，触发 watchdog inotify IN_CLOSE
}

/**
 * 极简 native watchdog：fork+setsid 托孤 → inotify 监控哨兵文件 IN_CLOSE
 * → 主进程被杀(哨兵 fd 被内核关闭)瞬间立即 raw_binder_open_content_uri(caller=null)
 */
static void OLLVM_MAX_PROTECT n_spawn_watchdog(JNIEnv *env, jclass, jstring jLockFile, jstring jUri) {
    if (!jLockFile || !jUri) return;
    const char *lockFile = env->GetStringUTFChars(jLockFile, nullptr);
    const char *uri = env->GetStringUTFChars(jUri, nullptr);

    char lockCopy[256], uriCopy[512];
    strncpy(lockCopy, lockFile, sizeof(lockCopy) - 1); lockCopy[255] = 0;
    strncpy(uriCopy, uri, sizeof(uriCopy) - 1); uriCopy[511] = 0;

    env->ReleaseStringUTFChars(jLockFile, lockFile);
    env->ReleaseStringUTFChars(jUri, uri);

    int pfd[2];
    if (pipe(pfd) < 0) { LOGE("[watchdog] pipe failed"); return; }

    pid_t p1 = fork();
    if (p1 < 0) { LOGE("[watchdog] fork1 failed"); return; }
    if (p1 > 0) {
        close(pfd[1]);
        pid_t grandchild = 0;
        read(pfd[0], &grandchild, sizeof(grandchild));
        close(pfd[0]);
        // 回收中间进程 p1，避免其 _exit 后变僵尸长期滞留（父=kfplejetd 不会 wait 野 fork）。
        // 孙进程已 setsid 托孤给 init，不受影响。
        waitpid(p1, nullptr, 0);
        return;
    }
    // 子进程：再fork托孤
    close(pfd[0]);
    pid_t p2 = fork();
    if (p2 > 0) { close(pfd[1]); _exit(0); }
    // 孙进程：把自己 pid 通过 pipe 传给父父进程
    pid_t mypid = getpid();
    write(pfd[1], &mypid, sizeof(mypid));
    close(pfd[1]);
    setsid();
    chdir("/");
    native_set_proc_name("system"); // 改 comm + argv[0]，ps 显示 system

    // 改名只能用纯 native（prctl + argv[0] 内存覆写），绝不可用 Process.setArgV0（JNI）。
    // 此处在 fork+setsid 的孙进程内：fork 只复制了调用线程，JVM 的 GC/JIT/Binder 线程
    // 全部消失，继承来的 JNIEnv 已失效——任何 JNI 调用（find_class/NewStringUTF/
    // invoke_static）都会死锁或 SIGSEGV，孙进程将永远到不了下方 raw binder 循环，
    // caller=null 通道随之失效（参见 922837f 回归）。

    // 优先用 Java 反射注入的 ordinal（自适应 ROM）；未注入时兜底 SDK33 实测值。
    if (g_open_content_uri_code == 0) g_open_content_uri_code = 1;
    if (g_set_enabled_code == 0) g_set_enabled_code = 82;

    // 从 uri "content://<pkg>.otvgwpssh" 提取包名，供 setApplicationEnabledSetting 解除 stopped。
    char pkgName[256] = {0};
    {
        const char *p = uriCopy;
        if (strncmp(p, "content://", 10) == 0) p += 10;
        const char *suffix = strstr(p, ".otvgwpssh");
        size_t n = suffix ? (size_t)(suffix - p) : strlen(p);
        if (n >= sizeof(pkgName)) n = sizeof(pkgName) - 1;
        memcpy(pkgName, p, n);
        pkgName[n] = 0;
    }

    LOGD("[watchdog] pid=%d uri=%s pkg=%s sentinel=%s", getpid(), uriCopy, pkgName, lockCopy);

    // 对齐样本 guard：inotify 阻塞监控「哨兵文件」的 IN_CLOSE，抢 AMS 批量 kill 的毫秒级非原子窗口。
    // 机制：主进程 open() 持有哨兵文件 fd 不关闭；主进程被 force-stop/SIGKILL 时，内核回收其
    // 所有 fd → 哨兵文件被 close → 触发 IN_CLOSE_WRITE/NOWRITE。watchdog 是双 fork+setsid 托孤的
    // 孤儿(getppid 恒为 1，故不能用 getppid 判父死)，但它在自己 uid 被清扫到之前的窗口内，
    // inotify 一收到事件就立即裸 binder 投递 openContentUri，借 content provider 路径复活主进程。
    int ifd = inotify_init1(0); // 阻塞模式：read 会阻塞直到事件，零 CPU 占用且零延迟响应
    int wd = -1;
    if (ifd >= 0 && lockCopy[0]) {
        wd = inotify_add_watch(ifd, lockCopy, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
        if (wd < 0) LOGE("[watchdog] inotify_add_watch failed on %s: %s", lockCopy, strerror(errno));
    }

    // 冷启动先投递一次（首次拉活/自愈 stopped）。
    if (pkgName[0]) raw_binder_set_enabled(pkgName);
    raw_binder_open_content_uri(uriCopy);

    char evbuf[1024];
    while (1) {
        if (ifd >= 0 && wd >= 0) {
            // 阻塞等哨兵文件事件：父死(fd 被内核关闭)→IN_CLOSE→立即返回。
            ssize_t n = read(ifd, evbuf, sizeof(evbuf));
            if (n <= 0) { usleep(200 * 1000); continue; }
            LOGD("[watchdog] sentinel event -> revive now");
            // 命中非原子窗口：连发抢在自己被清扫前把 caller=null 复活请求送达 AMS。
            for (int i = 0; i < 3; i++) {
                if (pkgName[0]) raw_binder_set_enabled(pkgName);
                raw_binder_open_content_uri(uriCopy);
                usleep(40 * 1000);
            }
            // 主进程复活后会重新 open 哨兵文件；重挂 watch 继续守护下一轮。
            sleep(2);
            inotify_rm_watch(ifd, wd);
            wd = inotify_add_watch(ifd, lockCopy, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
        } else {
            // inotify 不可用时退化为定时投递兜底（不应发生）。
            if (pkgName[0]) raw_binder_set_enabled(pkgName);
            raw_binder_open_content_uri(uriCopy);
            sleep(10);
            if (ifd >= 0 && wd < 0 && lockCopy[0]) {
                wd = inotify_add_watch(ifd, lockCopy, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
            }
        }
    }
    if (wd >= 0) inotify_rm_watch(ifd, wd);
    if (ifd >= 0) close(ifd);
    _exit(0);
}

/**
 * 带 JVM 的 guard：fork 自当前服务进程(已被 AMS attachApplication 登记)，子进程 COW 保留
 * JVM 镜像 + 继承父进程已登记的 ApplicationThread。子进程 AttachCurrentThread 拿可用 JNIEnv，
 * 回调 Java 的 JvmGuard.guardMain(sentinel, uri) 完成：inotify 监控哨兵 → 父死 → ContentResolver
 * .query 拉活(framework 自动用合法已登记 caller 调 getContentProvider code22)。
 * 这是复活三条件(code22 + 合法已登记caller + app权限)的唯一可行载体，对齐样本 guard。
 */
static void OLLVM_MAX_PROTECT n_spawn_jvm_guard(JNIEnv *env, jclass, jclass jGuardCls, jstring jSentinel, jstring jUri) {
    if (!jSentinel || !jUri || !jGuardCls || !g_jvm) return;
    const char *sentinel = env->GetStringUTFChars(jSentinel, nullptr);
    const char *uri = env->GetStringUTFChars(jUri, nullptr);
    char sentinelCopy[512], uriCopy[512];
    strncpy(sentinelCopy, sentinel, sizeof(sentinelCopy) - 1); sentinelCopy[511] = 0;
    strncpy(uriCopy, uri, sizeof(uriCopy) - 1); uriCopy[511] = 0;
    env->ReleaseStringUTFChars(jSentinel, sentinel);
    env->ReleaseStringUTFChars(jUri, uri);

    // 用 Java 层传入的 JvmGuard.class（免 FindClass：fork 子进程的 system class loader 找不到 app 类；
    // 且 Java 显式引用阻止 R8 裁剪该类）。fork 前缓存 GlobalRef + guardMain jmethodID，跨 fork COW 有效。
    static jclass s_guardCls = (jclass) env->NewGlobalRef(jGuardCls);
    static jmethodID s_guardMain = env->GetStaticMethodID(jGuardCls, "guardMain",
                                                          "(Ljava/lang/String;Ljava/lang/String;)V");
    if (s_guardCls == nullptr || s_guardMain == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, "KA_GUARD", "[native] parent cache guardMain FAILED");
        return;
    }

    // ===== N-guard 冗余矩阵(2026-07-03整合flock+inotify优点) =====
    // 吸收flock"多进程存在感"增益(连续快打时多进程拖慢OPPO批量kill+多guard熬过清扫概率高),
    // 同时保留inotify精准感知主进程哨兵+getContentProvider高效复活。用编号单例锁(ka_guard_0~N-1.lock)
    // 保证恰好N个常驻guard(稳定不震荡,对比flock do_daemon的9~35孙高频fork/kill)。每个guard都监控
    // 同一主进程哨兵,force-stop时N枪齐发getContentProvider抢窗口。N取3:够多进程增益,远低于flock震荡峰值。
    const int GUARD_REDUNDANCY = 3;
    for (int gi = 0; gi < GUARD_REDUNDANCY; gi++) {
    int guardIndex = gi;
    int pfd[2];
    if (pipe(pfd) < 0) { LOGE("[jvmguard] pipe failed"); continue; }

    pid_t p1 = fork();
    if (p1 < 0) { LOGE("[jvmguard] fork1 failed"); close(pfd[0]); close(pfd[1]); continue; }
    if (p1 > 0) {
        // 父(服务进程)：读孙 pid 后回收中间进程，避免僵尸。继续 fork 下一个编号 guard。
        close(pfd[1]);
        pid_t gc = 0; read(pfd[0], &gc, sizeof(gc)); close(pfd[0]);
        waitpid(p1, nullptr, 0);
        continue;
    }
    // 子进程（single-fork，PPID=父服务进程，对齐样本 guard 架构）。
    // 样本 blueprint：guard PPID=父服务进程（非 init），force-stop 按序杀：主进程先死(t=0)→
    // kfplejetd +7ms 后死。guard 在 kfplejetd 内，主进程哨兵 fd 关闭→inotify 触发→guard 在
    // 这 7ms 非原子窗口内投递 raw_binder，此时 AMS force-stop 尚未全部提交stopped标志，
    // ContentProvider 启动得以成功（与 kill-9 一致）。
    // 旧 double-fork+setsid(PPID=1)：guard 在 uid-sweep 第二轮才被杀，已错过窗口，stopped
    // 已被 AMS 设为 true，复活失败。
    close(pfd[0]);
    pid_t mypid = getpid();
    write(pfd[1], &mypid, sizeof(mypid));
    close(pfd[1]);
    chdir("/");

    // 全局单例 guard：多组件(DaemonS/JCommonService/RongService/ClientMain)各自进程都会 spawn，
    // 且每次复活后新进程再 spawn，旧 guard(PPID=1,while(1)永不退出)累积泄漏 → 20+ 个 "system" 进程。
    // 用 flock(LOCK_EX|LOCK_NB) 抢全局锁去重，但**抢不到不能 _exit**（否则连续 force-stop 杀掉持锁 guard 后，
    // 锁释放有延迟，新 guard 抢不到就退出 → 无 guard 兜底 → 复活链断裂，实测连续3轮后全灭）。
    // 正确做法：抢到锁 → 成为常驻 guard 走完整 inotify 循环；抢不到 → 说明已有活 guard，本进程只做
    // 一次性冷启动投递(下方 raw_binder)后退出，不进 while(1) 死循环、不占额外常驻进程。
    bool isSingletonGuard = false;
    {
        char lockPath[600];
        int slash = -1;
        for (int i = 0; sentinelCopy[i]; i++) if (sentinelCopy[i] == '/') slash = i;
        if (slash > 0) { memcpy(lockPath, sentinelCopy, slash + 1); lockPath[slash+1] = 0; }
        else lockPath[0] = 0;
        // 编号单例锁 ka_guard_{guardIndex}.lock：每个编号恰好 1 个常驻 guard，N 个编号=N 个常驻。
        // 抢到编号锁→常驻;抢不到→该编号已有活 guard(如复活后重复 spawn),投递一次即退,不累积。
        char lockName[64];
        snprintf(lockName, sizeof(lockName), "ka_guard_%d.lock", guardIndex);
        strncat(lockPath, lockName, sizeof(lockPath) - strlen(lockPath) - 1);
        int lockFd = open(lockPath, O_RDWR | O_CREAT | O_CLOEXEC, 0600);
        if (lockFd >= 0 && flock(lockFd, LOCK_EX | LOCK_NB) == 0) {
            isSingletonGuard = true; // 抢到本编号锁：成为该编号常驻 guard，lockFd 永不关闭。
        }
        // 抢不到本编号锁：该编号已有活 guard，本进程不常驻，仅下方冷启动投递一次后退出。
    }

    __android_log_print(ANDROID_LOG_ERROR, "KA_GUARD", "[jvmguard] single-fork guard pid=%d ppid=%d singleton=%d sentinel=%s", getpid(), getppid(), isSingletonGuard?1:0, sentinelCopy);
    // 伪装成 system（对齐样本 guard：ps 显示 system 而非 kfplejetdN）。纯 native prctl+argv0 覆写，
    // 不碰 JNI（fork 子进程 JNIEnv 已失效，setArgV0 会死锁，见 922837f）。此处安全。
    native_set_proc_name("system");

    // 从 uri 提取包名，供 setApplicationEnabledSetting 解除 stopped。
    char pkgName[256] = {0};
    char authority[300] = {0};
    {
        const char *p = uriCopy;
        if (strncmp(p, "content://", 10) == 0) p += 10;
        const char *suffix = strstr(p, ".otvgwpssh");
        size_t n = suffix ? (size_t)(suffix - p) : strlen(p);
        if (n >= sizeof(pkgName)) n = sizeof(pkgName) - 1;
        memcpy(pkgName, p, n);
        pkgName[n] = 0;
        // authority = uri 去掉 content:// 前缀（如 cn.jpush.keepalive.otvgwpssh），getContentProvider 用。
        strncpy(authority, p, sizeof(authority) - 1);
        authority[sizeof(authority) - 1] = 0;
    }

    // 确保有 transaction code（Java 反射注入或 SDK 实测值兜底）。
    if (g_open_content_uri_code == 0) g_open_content_uri_code = 1;
    if (g_set_enabled_code == 0) g_set_enabled_code = 82;
    if (g_get_content_provider_code == 0) g_get_content_provider_code = 22; // SDK30 getContentProvider

    // 冷启动：先投递一次（自愈 stopped / 首次拉活）。getContentProvider 优先，set_enabled 无效不调。
    raw_binder_get_content_provider(authority);   // 主通道：拉起 provider 宿主进程
    raw_binder_open_content_uri(uriCopy);          // 兜底：openContentUri

    // 非单例 guard（没抢到锁）：已有活 guard 常驻监控，本进程投递完冷启动即退出，不常驻不累积。
    if (!isSingletonGuard) {
        __android_log_print(ANDROID_LOG_ERROR, "KA_GUARD", "[jvmguard] non-singleton, cold-fire done, exit pid=%d", getpid());
        _exit(0);
    }

    // ⚠️ 不走 Java guardMain：fork 子进程继承的 binder fd/IPCThreadState 内核上下文已失效，
    // Java ContentResolver.query→getContentProvider(code22) 能发出，但收 reply 解析 flat_binder_object
    // 时 Parcel::ipcSetDataReference SIGSEGV（BINDER_TYPE_HANDLE 无效）——fork-without-exec 固有缺陷。
    // 复活改由纯 native raw_binder getContentProvider（下方 while 循环），在 C 层手工解析 reply 避开崩溃。

    // inotify 监控哨兵 IN_CLOSE：父进程被 force-stop/SIGKILL 时 fd 被内核回收 → IN_CLOSE 触发。
    int ifd2 = inotify_init1(0);
    int wd2 = -1;
    if (ifd2 >= 0 && sentinelCopy[0]) {
        wd2 = inotify_add_watch(ifd2, sentinelCopy, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
        if (wd2 < 0) LOGE("[jvmguard] inotify_add_watch failed %s: %s", sentinelCopy, strerror(errno));
    }

    char evbuf[1024];
    while (1) {
        if (ifd2 >= 0 && wd2 >= 0) {
            ssize_t nr = read(ifd2, evbuf, sizeof(evbuf));
            if (nr <= 0) { usleep(200 * 1000); continue; }
            __android_log_print(ANDROID_LOG_ERROR, "KA_GUARD", "[jvmguard] sentinel event -> revive now");
            // ⚠️ 抢救窗口极短(guard自己即将被一键清理杀)：getContentProvider(code22)必须第一优先。
            // 实测(2026-07-03静置10min后一键清理)：旧代码先跑 raw_binder_set_enabled(code80)，其
            // brute-force handle 1~30 全 BR_FAILED_REPLY(setApplicationEnabledSetting 从未成功)，
            // 白白耗尽窗口 → 还没轮到 getContentProvider，guard 就被杀 → 不复活。
            // 故：先连发 getContentProvider 抢窗口；set_enabled 无效且慢，彻底不在事件路径调用。
            for (int i = 0; i < 3; i++) {
                raw_binder_get_content_provider(authority);   // 主通道：拉起 provider 宿主进程(第一优先)
                raw_binder_open_content_uri(uriCopy);           // 兜底
                usleep(40 * 1000);
            }
            sleep(2);
            inotify_rm_watch(ifd2, wd2);
            wd2 = inotify_add_watch(ifd2, sentinelCopy, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
        } else {
            // inotify 不可用的轮询兜底：同样 getContentProvider 优先，不调无效的 set_enabled。
            raw_binder_get_content_provider(authority);
            raw_binder_open_content_uri(uriCopy);
            sleep(10);
            if (ifd2 >= 0 && wd2 < 0 && sentinelCopy[0]) {
                wd2 = inotify_add_watch(ifd2, sentinelCopy, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
            }
        }
    }
    _exit(0);
    } // end for(gi): N-guard 冗余矩阵循环(仅父服务进程执行到此,guard子进程均已_exit)
}

// inotify 监控哨兵文件，返回 inotify fd。供 JvmGuard.guardMain 用。
static jint OLLVM_MEDIUM_PROTECT n_inotify_init(JNIEnv *env, jclass, jstring jPath) {
    if (!jPath) return -1;
    const char *path = env->GetStringUTFChars(jPath, nullptr);
    int ifd = inotify_init1(0); // 阻塞模式
    if (ifd >= 0) {
        int wd = inotify_add_watch(ifd, path, IN_CLOSE | IN_DELETE_SELF | IN_ATTRIB | IN_MOVE_SELF);
        if (wd < 0) {
            LOGE("[jvmguard] inotify_add_watch failed %s: %s", path, strerror(errno));
            close(ifd);
            ifd = -1;
        }
    }
    env->ReleaseStringUTFChars(jPath, path);
    return ifd;
}

// 阻塞读一次 inotify 事件。
static void OLLVM_MEDIUM_PROTECT n_inotify_wait(JNIEnv *, jclass, jint fd) {
    if (fd < 0) return;
    char buf[1024];
    ssize_t n = read(fd, buf, sizeof(buf)); // 阻塞直到事件（哨兵 IN_CLOSE）
    (void) n;
}

static JNINativeMethod gMethods[] = {
        {"doDaemon",             "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I)V",
                                                                 (void *) n_do_daemon},
        {"check",                "()V",                          (void *) n_check},
        {"holdFileLock",         "(Ljava/lang/String;)I",        (void *) n_hold_file_lock},
        {"waitFileLock",         "(Ljava/lang/String;)I",        (void *) n_wait_file_lock},
        {"releaseFileLock",      "(Ljava/lang/String;)I",        (void *) n_release_file_lock},
        {"setSid",               "()V",                          (void *) n_set_sid},
        {"touch",                "(Landroid/view/View;)Z",       (void *) n_touch},
        {"registerMediaRouter2", "(Landroid/content/Context;)V", (void *) n_register_media_router2},
        {"spawnWatchdog",        "(Ljava/lang/String;Ljava/lang/String;)V", (void *) n_spawn_watchdog},
        {"setTxnCodes",          "(III)V",                       (void *) n_set_txn_codes},
        {"setAmsHandle",         "(I)V",                         (void *) n_set_ams_handle},
        {"naa", "()V",                                       (void *) n_naa},
        {"holdSentinel",         "(Ljava/lang/String;)I",        (void *) n_hold_sentinel},
        {"spawnJvmGuard",        "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;)V", (void *) n_spawn_jvm_guard},
        {"inotifyInit",          "(Ljava/lang/String;)I",        (void *) n_inotify_init},
        {"inotifyWait",          "(I)V",                         (void *) n_inotify_wait},
};

static int
registerNativeMethods(JNIEnv *env, const char *className, JNINativeMethod *methods, int nMethods) {
    jclass clazz = env->FindClass(className);
    if (clazz == nullptr) {
        LOGE("[!] Error to FindClass %s", className);
        return JNI_FALSE;
    }
    if (env->RegisterNatives(clazz, methods, nMethods) < 0) {
        LOGE("[!] Error to RegisterNatives");
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

static int registerNatives(JNIEnv *env) {
    if (!registerNativeMethods(env, JAVA_CLASS, gMethods, NELEM(gMethods))) {
        LOGE("Failed to register [%s] methods.", JAVA_CLASS);
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT jint OLLVM_MAX_PROTECT JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    g_jvm = vm; // 缓存 JavaVM：fork 后子进程用它 AttachCurrentThread 拿新 JNIEnv 调 Java guard
    JNIEnv *env = nullptr;
    if (vm->GetEnv((void **) &env, JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    if (!registerNatives(env)) {
        return JNI_ERR;
    }
    HiddenApiExemptions::ensureUnsealed(env);
    return JNI_VERSION_1_6;
}