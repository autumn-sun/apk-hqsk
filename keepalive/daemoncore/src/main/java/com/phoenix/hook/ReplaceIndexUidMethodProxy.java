package com.phoenix.hook;

import java.lang.reflect.Method;

public class ReplaceIndexUidMethodProxy extends MethodProxy {
    private final int mIndex;

    public ReplaceIndexUidMethodProxy(String methodName, int index) {
        super();
        mIndex = index;
        setMethodName(methodName);
    }

    @Override
    public boolean beforeInvoke(Object who, Method method, Object... args) {
        replaceIndexUid(mIndex, args);
        return super.beforeInvoke(who, method, args);
    }
}
