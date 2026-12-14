package com.phoenix.hook;

import android.os.IBinder;

import java.lang.reflect.Proxy;
import java.util.Map;

public class ServiceManagerCacheHook extends ProxyHook<IBinder> {
    private String mServiceName;

    public ServiceManagerCacheHook(String serviceName) {
        mServiceName = serviceName;
    }

    @Override
    protected void bindMethodProxies() {
        addMethodProxy(new FixedResultMethodProxy("queryLocalInterface",
                ServiceCache.getProxyInterface(mServiceName)));
    }

    @Override
    public void install() {
        Map<String, IBinder> sCacheMap = ServiceManagerDelegate.sCache.get();
        if (sCacheMap != null) {
            IBinder oldObj = sCacheMap.get(mServiceName);
            sCacheMap.remove(mServiceName);

            IBinder originBinder = ServiceCache.getOriginBinder(mServiceName);
            if (originBinder == null) {
                if (oldObj == null) {
                    return;
                }

                if (!Proxy.isProxyClass(oldObj.getClass())) {
                    originBinder = oldObj;
                    ServiceCache.addOriginBinder(mServiceName, originBinder);
                }
            }

            setOldObject(originBinder);

            IBinder proxyBinder = newProxyInstance(originBinder);
            sCacheMap.put(mServiceName, proxyBinder);

            ServiceCache.addProxyBinder(mServiceName, proxyBinder);
        }

        super.install();
    }
}
