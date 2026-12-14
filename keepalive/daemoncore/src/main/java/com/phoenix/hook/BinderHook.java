package com.phoenix.hook;

import android.os.IBinder;
import android.os.IInterface;

import com.phoenix.core.BuildConfig;
import com.phoenix.utils.L;

public abstract class BinderHook extends ProxyHook<IInterface> {

    public abstract String getServiceName();

    @Override
    protected void bindMethodProxies() {
        // xiaomi device will call asBinder for the proxy interface
        addMethodProxy(new FixedResultMethodProxy("asBinder", ServiceCache.getProxyBinder(getServiceName())));
    }

    @Override
    public void install() {
        if (BuildConfig.FORCE_LOG) {
            L.d("[-] Service: [" + getServiceName() + "] start to install...");
        }
        IInterface oldObj = getOldObject();
        if (oldObj == null) {
            if (BuildConfig.FORCE_LOG) {
                L.w("[!] Service: [" + getServiceName() + "] install failed!");
            }
            return;
        }
        IInterface proxyInterface = newProxyInstance(oldObj);
        ServiceCache.addProxyInterface(getServiceName(), proxyInterface);

        new ServiceManagerCacheHook(getServiceName()).install();

        super.install();
        if (BuildConfig.FORCE_LOG) {
            L.d("[+] Service: [" + getServiceName() + "] install finished.");
        }
    }

    @Override
    public IInterface getOldObject() {
        IInterface inf = super.getOldObject();
        if (inf == null) {
            IBinder originBinder = ServiceManagerDelegate.getService.invoke(getServiceName());
            if (originBinder == null) {
                if (BuildConfig.FORCE_LOG) {
                    L.w("Oops!!! Not found service(" + getServiceName() + ")");
                }
                return null;
            }

            ServiceCache.addOriginBinder(getServiceName(), originBinder);

            if (getAsInterfaceMethod() == null) {
                if (BuildConfig.FORCE_LOG) {
                    L.w("Oops!!! getAsInterfaceMethod() return null");
                }
                return null;
            }

            inf = getAsInterfaceMethod().invoke(originBinder);
            setOldObject(inf);
        }
        return inf;
    }

    public abstract ReflectMethod<IInterface> getAsInterfaceMethod();
}
