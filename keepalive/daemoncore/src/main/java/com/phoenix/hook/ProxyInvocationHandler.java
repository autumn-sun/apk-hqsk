package com.phoenix.hook;

import android.text.TextUtils;

import com.phoenix.core.BuildConfig;
import com.phoenix.utils.L;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public abstract class ProxyInvocationHandler<T> implements InvocationHandler {

    private T mOldObject;
    private Map<String, MethodProxy> mMethodProxyMap = new HashMap<>();
    private int printLevel = 1; // 0~3
    private boolean isBacktraceEnabled = false;

    protected abstract void bindMethodProxies();

    protected boolean preProcess(Object... args) {
        return true;
    }

    public void setOldObject(T oldObject) {
        mOldObject = oldObject;
    }

    public T getOldObject() {
        return mOldObject;
    }

    public T newProxyInstance(T oldObj) {
        mOldObject = oldObj;

        Class clazz = oldObj.getClass();
        Class<?>[] interfaces = ClassUtil.getAllInterfaces(clazz);
//        L.d("interfaces: " + Arrays.toString(interfaces));

        return (T) Proxy.newProxyInstance(clazz.getClassLoader(), interfaces, this);
    }

    private MethodProxy getMethodProxy(String methodName) {
        if (mMethodProxyMap.containsKey(methodName)) {
            return mMethodProxyMap.get(methodName);
        }
        return null;
    }

    protected void dumpMethodProxies() {
        if (BuildConfig.FORCE_LOG) {
            StringBuilder sb = new StringBuilder();
            sb.append("\n*********************\n");
            for (MethodProxy proxy : mMethodProxyMap.values()) {
                sb.append(proxy.getMethodName());
                sb.append("\n");
            }
            sb.append("*********************");
            L.d(sb.toString());
        }
    }

    public void addMethodProxy(MethodProxy methodProxy) {
        if (methodProxy != null && !TextUtils.isEmpty(methodProxy.getMethodName())) {
            if (!mMethodProxyMap.containsKey(methodProxy.getMethodName())) {
                mMethodProxyMap.put(methodProxy.getMethodName(), methodProxy);
            }
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object... args) throws Throwable {
        if (!preProcess(args)) {
            Object ret = method.invoke(mOldObject, args);
            if (printLevel > 2) {
                print(3, "invoke", ret, method, args);
            }
            return ret;
        }

        MethodProxy methodProxy = getMethodProxy(method.getName());
        boolean useProxy = methodProxy != null && methodProxy.isEnable();

        try {
            if (!useProxy) {
                Object ret = method.invoke(mOldObject, args);
                if (printLevel > 1) {
                    print(2, "invoke", ret, method, args);
                }
                return ret;
            }

            Object ret = null;
            if (methodProxy.beforeInvoke(mOldObject, method, args)) {
                if (printLevel > 0) {
                    print(1, "before", "", method, args);
                }
                ret = methodProxy.invoke(mOldObject, method, args);
                if (printLevel > 0) {
                    print(1, "invoke", ret, method, args);
                }
            }
            ret = methodProxy.afterInvoke(mOldObject, method, args, ret);
            if (printLevel > 0) {
                print(1, "after", ret, method, args);
            }
            return ret;
        } catch (InvocationTargetException e) {
            Throwable cause = e.getTargetException();
            if (MethodUtil.isMethodDeclaredThrowable(method, cause)) {
                throw cause;
            } else if (cause != null) {
                RuntimeException runtimeException = !TextUtils.isEmpty(cause.getMessage())
                        ? new RuntimeException(cause.getMessage())
                        : new RuntimeException();
                runtimeException.initCause(cause);
                throw runtimeException;
            } else {
                RuntimeException runtimeException = !TextUtils.isEmpty(e.getMessage())
                        ? new RuntimeException(e.getMessage())
                        : new RuntimeException();
                runtimeException.initCause(e);
                throw runtimeException;
            }
        } catch (IllegalArgumentException e) {
            try {
                StringBuilder sb = new StringBuilder();
                sb.append("VirtualPhone{");
                sb.append("method[").append(method).append("]");

                if (args != null) {
                    sb.append(", args").append(Arrays.deepToString(args));
                } else {
                    sb.append(", args[NULL]");
                }
                sb.append("}");
                String message = e.getMessage() + sb;
                throw new IllegalArgumentException(message, e);
            } catch (Throwable tr) {
                throw tr;
            }
        } catch (Throwable tr) {
            if (MethodUtil.isMethodDeclaredThrowable(method, tr)) {
                throw tr;
            } else {
                RuntimeException runtimeException = !TextUtils.isEmpty(tr.getMessage())
                        ? new RuntimeException(tr.getMessage())
                        : new RuntimeException();
                runtimeException.initCause(tr);
                throw runtimeException;
            }
        }
    }

    private void print(int level, String when, Object ret, Method method, Object... args) {
        if (BuildConfig.FORCE_LOG) {
            StringBuilder sb = new StringBuilder();
            sb.append("[" + level + "] ").append("(" + when + ") :: ").append(method);

            if (args != null && args.length > 0) {
                try {
                    sb.append(" : ").append(Arrays.deepToString(args));
                } catch (Throwable th) {
                    L.e("Error to get [" + method.getName() + "] args:\r\n" + th);
                }
            }

            if (ret != null) {
                if (isBacktraceEnabled) {
                    sb.append(" -> [").append(ret).append("]\r\n----------------------------------------------------------------\r\n").append(Arrays.toString(Thread.currentThread().getStackTrace()).replaceAll(", ", "\r\n    at ")).append("\r\n----------------------------------------------------------------\r\n");
                } else {
                    sb.append(" -> [").append(ret).append("]");
                }
            }

            L.v(sb.toString());
        }
    }
}
