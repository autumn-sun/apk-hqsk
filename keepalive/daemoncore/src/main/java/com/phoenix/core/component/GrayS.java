package com.phoenix.core.component;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;

import com.phoenix.core.utils.NotificationUtil;
import com.phoenix.core.utils.SmartPowerQuietPrefs;

public class GrayS extends DaemonS {

    public final StopReceiver receiver;

    public final class StopReceiver extends BroadcastReceiver {
        public GrayS mGrayService;

        public StopReceiver(GrayS grayService0) {
            mGrayService = grayService0;
        }

        @Override
        public void onReceive(Context context0, Intent intent0) {
            mGrayService.stopForeground(true);
        }
    }

    public GrayS() {
        receiver = new StopReceiver(this);
    }

    @Override
    public IBinder onBind(Intent intent0) {
        return null;
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    public void onCreate() {
        super.onCreate();
        IntentFilter intentFilter0 = new IntentFilter("android.intent.action_stop_service_001");
        registerReceiver(receiver, intentFilter0);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(receiver);
        } catch (Throwable tr) {
            tr.printStackTrace();
        }
    }

    @Override
    public int onStartCommand(Intent intent0, int v, int v1) {
        if (SmartPowerQuietPrefs.isQuietActive(getApplicationContext())) {
            return START_STICKY;
        }
        try {
            Context context0 = getBaseContext();
            startForeground(getNotificationId(), NotificationUtil.createNotification(context0, "pmt_channel_0"));
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        } catch (Throwable tr) {
            tr.printStackTrace();
        }
        return START_STICKY;
    }
}
