package com.phoenix.core;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class NamedThreadFactory implements ThreadFactory {
    public String f42437a;
    public AtomicInteger f42438b;
    public ThreadGroup f42439c;
    public ThreadFactory f42440d;

    public NamedThreadFactory(String s) {
        this(null, s);
    }

    public NamedThreadFactory(ThreadFactory threadFactory0, String s) {
        this.f42438b = new AtomicInteger(1);
        this.f42440d = threadFactory0;
        this.f42437a = s;
        this.f42439c = Thread.currentThread().getThreadGroup();
    }

    public static ThreadFactory m2854b(ThreadFactory threadFactory0, String s) {
        return new NamedThreadFactory(threadFactory0, s);
    }

    public static ThreadFactory m2855a(String s) {
        return new NamedThreadFactory(s);
    }

    @Override
    public Thread newThread(Runnable runnable0) {
        ThreadFactory threadFactory0 = this.f42440d;
        if (threadFactory0 == null) {
            Thread thread0 = new Thread(this.f42439c, runnable0, this.f42437a + "#" + this.f42438b.getAndIncrement(), 0L);
            if (thread0.isDaemon()) {
                thread0.setDaemon(false);
            }
            if (thread0.getPriority() != 5) {
                thread0.setPriority(5);
            }
            return thread0;
        }
        return ShadowThread.m8772k(threadFactory0.newThread(runnable0), this.f42437a);
    }
}

