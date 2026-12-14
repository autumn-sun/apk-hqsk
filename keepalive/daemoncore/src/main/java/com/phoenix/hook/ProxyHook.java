package com.phoenix.hook;

import android.content.Context;

public abstract class ProxyHook<T> extends ProxyInvocationHandler<T> implements Hook {

    private boolean mEnable = true;

    @Override
    public void setEnable(boolean enable) {
        this.mEnable = enable;
    }

    @Override
    public boolean isEnable() {
        return mEnable;
    }

    @Override
    public void install() {
        bindMethodProxies();
//        dumpMethodProxies();
    }

    @Override
    public void fix(Context context) {
    }

    @Override
    public void uninstall() {
    }
}
