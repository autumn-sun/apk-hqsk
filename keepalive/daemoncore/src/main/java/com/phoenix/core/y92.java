package com.phoenix.core;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

public class y92 {
    public class ThreadFactoryC11551a implements ThreadFactory {
        private y92 self;

        public ThreadFactoryC11551a(y92 y920) {
            self = y920;
        }

        @Override
        public Thread newThread(Runnable runnable0) {
            return new ShadowThread(runnable0, BuildConfig.THREAD_0);
        }
    }

    public static volatile y92 f43469b;
    public ScheduledExecutorService f43470a;

    public y92() {
        try {
            this.f43470a = ShadowExecutors.m12028k(9, new ThreadFactoryC11551a(this), BuildConfig.THREAD_1);
        } catch (Throwable unused_ex) {
        }
    }

    public void m955c(Runnable runnable0, long v) {
        this.f43470a.schedule(runnable0, v, TimeUnit.MILLISECONDS);
    }

    public void m956b(Runnable runnable0) {
        this.f43470a.submit(runnable0);
    }

    public static y92 m957a() {
        if (y92.f43469b == null) {
            synchronized (y92.class) {
                try {
                    if (y92.f43469b == null) {
                        y92.f43469b = new y92();
                    }
                } catch (Throwable throwable0) {
                    throw throwable0;
                }
                return y92.f43469b;
            }
        }
        return y92.f43469b;
    }
}

