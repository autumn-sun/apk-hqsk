package com.phoenix.hook;

import java.lang.reflect.Method;

public class ReplaceFirstUidMethodProxy extends MethodProxy {
    public ReplaceFirstUidMethodProxy(String methodName) {
        super();
        setMethodName(methodName);
    }

    @Override
    public boolean beforeInvoke(Object who, Method method, Object... args) {
        replaceFirstUid(args);
        return super.beforeInvoke(who, method, args);
    }
}
