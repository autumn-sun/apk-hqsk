package com.phoenix.core;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

public class ShadowExecutors {
    public static int f20953b;
    public static int f20954c;

    static {
        int v = Runtime.getRuntime().availableProcessors();
        ShadowExecutors.f20953b = v;
        ShadowExecutors.f20954c = (v << 1) + 1;
    }

    public static ScheduledExecutorService m12028k(int v, ThreadFactory threadFactory0, String s) {
        ScheduledExecutorService scheduledExecutorService0 = new ScheduledThreadPoolExecutor(Math.min(Math.max(1, v), ShadowExecutors.f20954c), new NamedThreadFactory(threadFactory0, s));
        ((ScheduledThreadPoolExecutor) scheduledExecutorService0).setKeepAliveTime(30000L, TimeUnit.MILLISECONDS);
        ((ScheduledThreadPoolExecutor) scheduledExecutorService0).allowCoreThreadTimeOut(true);
        return scheduledExecutorService0;
    }
}

