package com.phoenix.core;

public class ShadowThread extends Thread {
    public static String f23681a;

    static {
        ShadowThread.f23681a = "";
    }

    public ShadowThread(Runnable runnable0, String s) {
        super(runnable0, ShadowThread.m8782a(s));
    }

    public ShadowThread(String s) {
        super(ShadowThread.m8782a(s));
    }

    public static Thread m8772k(Thread thread0, String s) {
        thread0.setName(ShadowThread.m8781b(thread0.getName(), s));
        return thread0;
    }

    public static String m8781b(String s, String s1) {
        if(s == null) {
            return s1;
        }
        return !s.startsWith(ShadowThread.f23681a) ? s1 + "#" + s : s;
    }

    public static String m8782a(String s) {
        if(s == null) {
            return "";
        }
        return !s.startsWith(ShadowThread.f23681a) ? ShadowThread.f23681a + s : s;
    }
}

