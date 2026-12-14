package com.phoenix.core.component;

import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;

import com.phoenix.core.client.CoreManagerServer;
import com.phoenix.utils.L;
import com.phoenix.core.utils.ServiceUtils;

public class ScheduledService extends Service {
    static class MyHandler extends Handler {

        private ScheduledService scheduledService0;

        public MyHandler(ScheduledService scheduledService0, Looper looper0) {
            super(looper0);
            this.scheduledService0 = scheduledService0;
        }

        @Override
        public void handleMessage(Message message0) {
            if (message0.what == 345) {
                ServiceUtils.fireService(scheduledService0, new Intent(scheduledService0, DaemonS.S4.class)); // listen
                ServiceUtils.fireService(scheduledService0, new Intent(scheduledService0, DaemonS.S5.class)); // loop
                sendEmptyMessageDelayed(message0.what, delay.longValue());
            }
        }
    }

    public static final Integer what = 345;
    public static final Long delay = 10000L;
    public Handler handler;

    public ScheduledService() {
        handler = new MyHandler(this, Looper.getMainLooper());
    }

    @Override
    public IBinder onBind(Intent intent0) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent0, int v, int v1) {
        if (CoreManagerServer.INSTANCE.isEnabled()) {
            handler.sendEmptyMessageDelayed(what.intValue(), delay.longValue());
        }
        return super.onStartCommand(intent0, v, v1);
    }
}