package com.phoenix.hook;

import java.lang.reflect.Method;

public class ReplaceLastUidMethodProxy extends MethodProxy {
    public ReplaceLastUidMethodProxy(String methodName) {
        setMethodName(methodName);
    }

    @Override
    public boolean beforeInvoke(Object who, Method method, Object... args) {
        replaceLastUid(args);
        return super.beforeInvoke(who, method, args);
    }
}
