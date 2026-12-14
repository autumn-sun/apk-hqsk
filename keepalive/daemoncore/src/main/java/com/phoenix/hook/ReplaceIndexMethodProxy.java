package com.phoenix.hook;

import java.lang.reflect.Method;

public class ReplaceIndexMethodProxy<T> extends MethodProxy {
    private final int mIndex;
    private final T mValue;

    public ReplaceIndexMethodProxy(String name, int index, T value) {
        setMethodName(name);
        mIndex = index;
        mValue = value;
    }

    @Override
    public boolean beforeInvoke(Object who, Method method, Object... args) {
        if ((mIndex >= 0) && (mIndex < args.length)) {
            args[mIndex] = mValue;
        }
        return super.beforeInvoke(who, method, args);
    }
}
