// IClientApp.aidl
package com.kx.ipc;

import android.os.IBinder;

interface IClientApp {
    void holdFileLock(String filePath);

    boolean isEnabled();

    void attach(IBinder binder);

    void setEnable(boolean enabled);
}