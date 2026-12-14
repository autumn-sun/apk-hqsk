// ICoreManager.aidl
package com.kx.ipc;

import android.os.IBinder;

interface ICoreManager {
    boolean isEnabled();

    String getFilePath();

    String getName();
}