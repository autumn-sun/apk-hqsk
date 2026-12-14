package com.phoenix.hook;

import android.content.Context;

public interface Hook {

    void setEnable(boolean enable);

    boolean isEnable();

    void install();

    void fix(Context context);

    void uninstall();
}
