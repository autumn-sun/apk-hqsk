package com.phoenix.core;

import android.content.Context;

public class VirtualDisplayUtilsWrapper implements Runnable {
    public Context mContext;

    public VirtualDisplayUtilsWrapper(Context context0) {
        mContext = context0;
    }

    @Override
    public void run() {
        VirtualDisplayUtils.show(mContext);
    }
}