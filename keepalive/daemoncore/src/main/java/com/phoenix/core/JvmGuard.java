package com.phoenix.core;

import android.content.Context;
import android.net.Uri;

import com.phoenix.utils.L;
import com.kx.nh.NativeHelper;

/**
 * 带 JVM 的 guard 主体，跑在 fork 自服务进程的子进程里（COW 保留 JVM + 继承已登记 ApplicationThread）。
 * native n_spawn_jvm_guard fork 后 AttachCurrentThread 回调本类 guardMain。
 *
 * 复活原理：force-stop 杀主进程时内核回收其哨兵文件 fd → 本进程 inotify 收到 IN_CLOSE →
 * 在自己被清扫到之前的毫秒窗口内，用继承的合法 ApplicationThread 调 ContentResolver.query
 * （framework 内部走 getContentProvider code22）拉起 MMPluginProvider 宿主进程复活。
 */
public final class JvmGuard {

    private JvmGuard() {
    }

    /** native fork 子进程 attach JNIEnv 后回调。sentinel=哨兵文件路径，uri=复活 content uri。
     *  Method name kept by proguard -keepclassmembers (JNI GetStaticMethodID). */
    public static void guardMain(String sentinel, String uri) {
        try {
            // 痕迹文件（确定性验证，不依赖不可靠的 logcat）：跑进 guardMain 即落地此文件。
            try { new java.io.File(sentinel + ".guardMain_ran").createNewFile(); } catch (Throwable ignored) {}
            android.util.Log.e("KA_GUARD", "guardMain ENTER (Java runs in forked child!) sentinel=" + sentinel);
            Context ctx = currentAppContext();
            if (ctx == null) {
                try { new java.io.File(sentinel + ".guardMain_noctx").createNewFile(); } catch (Throwable ignored) {}
                android.util.Log.e("KA_GUARD", "guardMain no Context in forked child, abort");
                return;
            }
            try { new java.io.File(sentinel + ".guardMain_hasctx").createNewFile(); } catch (Throwable ignored) {}
            android.util.Log.e("KA_GUARD", "guardMain got Context=" + ctx);
            // 冷启动先拉一次（自愈）。
            wake(ctx, uri);
            // inotify 监控哨兵 IN_CLOSE：主进程被杀 → fd 关闭 → 事件触发 → 立即拉活。
            int ifd = NativeHelper.inotifyInit(sentinel);
            if (ifd < 0) {
                // inotify 不可用兜底：轮询哨兵存在性 + 定时拉活。
                while (true) {
                    Thread.sleep(3000);
                    wake(ctx, uri);
                }
            }
            while (true) {
                // 阻塞等哨兵事件（native read，IN_CLOSE 到达即返回）。
                NativeHelper.inotifyWait(ifd);
                L.d("[JvmGuard] sentinel event -> revive now");
                // 命中非原子窗口：连发抢在自己被清扫前拉活。
                for (int i = 0; i < 3; i++) {
                    wake(ctx, uri);
                    Thread.sleep(40);
                }
                Thread.sleep(1500);
            }
        } catch (Throwable t) {
            L.e("[JvmGuard] guardMain crash", t);
        }
    }

    private static void wake(Context ctx, String uri) {
        try {
            // fork 子进程 ART 继承父进程的 JIT ProfilingInfo inline cache，直接 virtual 调用
            // ContentResolver.query 会在 GetInlineCache 访问 stale 指针 SIGSEGV。
            // 反射路径（Method.invoke）走不同执行路径，不触发相同的 ProfilingInfo 结构，规避崩溃。
            // currentAppContext() 全程反射不崩即证明此路径可行。
            Object resolver = ctx.getClass().getMethod("getContentResolver").invoke(ctx);
            java.lang.reflect.Method query = resolver.getClass().getMethod(
                    "query", android.net.Uri.class, String[].class,
                    String.class, String[].class, String.class);
            query.invoke(resolver, Uri.parse(uri), null, null, null, null);
        } catch (Throwable ignored) {
        }
    }

    /** 从 ActivityThread 拿继承自父进程的 Application Context（COW fork 后仍在）。 */
    private static Context currentAppContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object cur = at.getMethod("currentActivityThread").invoke(null);
            if (cur == null) return null;
            Object app = at.getMethod("getApplication").invoke(cur);
            return (Context) app;
        } catch (Throwable t) {
            return null;
        }
    }
}
