package com.phoenix.accounts.sync1;

import android.app.Service;
import android.content.ISyncAdapter;
import android.content.Intent;
import android.os.IBinder;


public class SyncService extends Service {

    public ISyncAdapter.Stub mSync1AdapterImpl;

    @Override
    public IBinder onBind(Intent intent0) {
        return mSync1AdapterImpl == null ? null : mSync1AdapterImpl.asBinder();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mSync1AdapterImpl = new AdapterImpl(getApplicationContext());
    }
}