package com.phoenix.hook;

import java.lang.reflect.Method;

public class FixedResultMethodProxy extends MethodProxy {
    private Object mResult;

    public FixedResultMethodProxy(String methodName, Object result) {
        super();
        setMethodName(methodName);
        mResult = result;
    }

    public Object getResult() {
        return mResult;
    }

    @Override
    public Object invoke(Object who, Method method, Object... args) throws Throwable {
        return mResult;
    }
}
