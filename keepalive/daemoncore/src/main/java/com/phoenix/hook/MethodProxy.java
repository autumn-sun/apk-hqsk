package com.phoenix.hook;

import java.lang.reflect.Method;

public abstract class MethodProxy {
    private boolean mEnable = true;
    private String mMethodName;

    public MethodProxy() {
    }

    protected void setMethodName(String methodName) {
        mMethodName = methodName;
    }

    public String getMethodName() {
        return mMethodName;
    }

    public boolean beforeInvoke(Object who, Method method, Object... args) {
        return true;
    }

    public Object invoke(Object who, Method method, Object... args) throws Throwable {
        return method.invoke(who, args);
    }

    public boolean isEnable() {
        return mEnable;
    }

    public Object afterInvoke(Object who, Method method, Object[] args, Object result) {
        return result;
    }

    public void setEnable(boolean enable) {
        mEnable = enable;
    }

    protected void replaceIndexUid(int index, Object... args) {
        if (index < 0 || index >= args.length || !(args[index] instanceof Integer)) {
            return;
        }

        int callingUid = (int) args[index];
        int realUid = android.os.Process.myUid();
        if (callingUid != realUid) {
            args[index] = realUid;
        }
    }

    protected void replaceFirstUid(Object... args) {
        int uidIdx = MethodUtil.indexOfFirstArgType(args, Integer.class);
        replaceIndexUid(uidIdx, args);
    }

    protected void replaceLastUid(Object... args) {
        int uidIdx = MethodUtil.indexOfLastArgType(args, Integer.class);
        replaceIndexUid(uidIdx, args);
    }

    protected void replaceIndexUserId(int index, Object... args) {
        if (index < 0 || index >= args.length || !(args[index] instanceof Integer)) {
            return;
        }

        int callingUserId = (int) args[index];
        int realUserId = UserHandleDelegate.getUserId.invoke(android.os.Process.myUid());
        if (callingUserId != realUserId) {
            args[index] = realUserId;
        }
    }

    protected void replaceFirstUserId(Object... args) {
        int userIdIdx = MethodUtil.indexOfFirstArgType(args, Integer.class);
        replaceIndexUserId(userIdIdx, args);
    }

    protected void replaceLastUserId(Object... args) {
        int userIdIdx = MethodUtil.indexOfLastArgType(args, Integer.class);
        replaceIndexUserId(userIdIdx, args);
    }
}
