package com.phoenix.hook;

import android.os.IBinder;
import android.os.IInterface;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ServiceCache {
    private static volatile ReentrantReadWriteLock sRWLock = new ReentrantReadWriteLock();

    private static Map<String, IBinder> sOriginBinderCache = new HashMap<>(10);
    private static Map<String, IBinder> sProxyBinderCache = new HashMap<>(10);
    private static Map<String, IInterface> sProxyInterfaceCache = new HashMap<>(10);

    public static IBinder getOriginBinder(String serviceName) {
        sRWLock.readLock().lock();
        try {
            return sOriginBinderCache.get(serviceName);
        } finally {
            sRWLock.readLock().unlock();
        }
    }

    public static void addOriginBinder(String serviceName, IBinder origBinder) {
        sRWLock.writeLock().lock();
        try {
            sOriginBinderCache.put(serviceName, origBinder);
        } finally {
            sRWLock.writeLock().unlock();
        }
    }

    public static Object getProxyBinder(String serviceName) {
        sRWLock.readLock().lock();
        try {
            return sProxyBinderCache.get(serviceName);
        } finally {
            sRWLock.readLock().unlock();
        }
    }

    public static void addProxyBinder(String serviceName, IBinder proxyBinder) {
        sRWLock.writeLock().lock();
        try {
            sProxyBinderCache.put(serviceName, proxyBinder);
        } finally {
            sRWLock.writeLock().unlock();
        }
    }

    public static IInterface getProxyInterface(String serviceName) {
        sRWLock.readLock().lock();
        try {
            return sProxyInterfaceCache.get(serviceName);
        } finally {
            sRWLock.readLock().unlock();
        }
    }

    public static void addProxyInterface(String serviceName, IInterface proxyInterface) {
        sRWLock.writeLock().lock();
        try {
            sProxyInterfaceCache.put(serviceName, proxyInterface);
        } finally {
            sRWLock.writeLock().unlock();
        }
    }
}
