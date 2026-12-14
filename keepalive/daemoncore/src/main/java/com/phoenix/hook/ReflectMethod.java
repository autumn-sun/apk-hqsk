package com.phoenix.hook;

import com.phoenix.utils.L;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

public class ReflectMethod<T> {
    private final ReflectClass mClass;
    private final Method mMethod;
    private final boolean mIsStatic;

    ReflectMethod(ReflectClass klass, Method method) {
        mClass = klass;
        mMethod = method;

        mIsStatic = Modifier.isStatic(mMethod.getModifiers());
    }

    public T invoke(Object... receiverOrArgs) {
        try {
            return invokeWithException(receiverOrArgs);
        } catch (Throwable th) {
            L.e("invoke " + Arrays.toString(receiverOrArgs) + " error: ", th);
        }
        return null;
    }

    public T invokeWithException(Object... receiverOrArgs) throws Exception {
        Object receiver = null;
        Object[] args = null;
        if (mIsStatic) {
            args = receiverOrArgs;
        } else {
            receiver = receiverOrArgs[0];
            if (receiverOrArgs.length > 1) {
                args = Arrays.copyOfRange(receiverOrArgs, 1, receiverOrArgs.length);
            }
        }
        return (T) mMethod.invoke(receiver, args);
    }

    public int argsNum() {
        return mMethod.getParameterTypes().length;
    }

    public boolean isStatic() {
        return mIsStatic;
    }
}
