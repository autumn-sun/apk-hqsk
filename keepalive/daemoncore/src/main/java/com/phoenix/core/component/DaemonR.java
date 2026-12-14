package com.phoenix.core.component;

import static com.phoenix.core.Constants.ACT_SEND_MSG;
import static com.phoenix.core.DaemonHolder.sHandler;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Message;

import java.util.ArrayList;
import java.util.List;

public class DaemonR extends BroadcastReceiver {

    public interface ReceiverListener {
        void onCloseSystemDialogs();

        void onScreenOff();

        void onScreenOn();

        void onUserPresent();

        void onVolumeChanged();

        void onOtherAction(String action);
    }

    private List<ReceiverListener> list;

    private DaemonR() {
        list = new ArrayList();
    }

    private static class Holder {
        private static volatile DaemonR INSTANCE = new DaemonR();
    }

    public static DaemonR get() {
        return Holder.INSTANCE;
    }

    public void addListener(ReceiverListener listener) {
        synchronized (this) {
            list.add(listener);
        }
    }

    public void removeListener(ReceiverListener listener) {
        synchronized (this) {
            list.remove(listener);
        }
    }

    @Override
    public void onReceive(Context context0, Intent intent) {
        String action = intent == null ? null : intent.getAction();

        synchronized (this) {
            dispatchMessage(action);

            int i = 0;
            if ("android.intent.action.SCREEN_ON".equals(action)) {
                while (i < list.size()) {
                    list.get(i).onScreenOn();
                    ++i;
                }
            } else if ("android.intent.action.SCREEN_OFF".equals(action)) {
                while (i < list.size()) {
                    list.get(i).onScreenOff();
                    ++i;
                }
            } else if ("android.intent.action.USER_PRESENT".equals(action)) {
                while (i < list.size()) {
                    list.get(i).onUserPresent();
                    ++i;
                }
            } else if ("android.media.VOLUME_CHANGED_ACTION".equals(action)) {
                while (i < list.size()) {
                    list.get(i).onVolumeChanged();
                    ++i;
                }
            } else if ("android.intent.action.CLOSE_SYSTEM_DIALOGS".equals(action)) {
                while (i < list.size()) {
                    list.get(i).onCloseSystemDialogs();
                    ++i;
                }
            } else {
                while (i < list.size()) {
                    list.get(i).onOtherAction(action);
                    ++i;
                }
            }
        }
    }

    private void dispatchMessage(String message) {
        if (sHandler != null) {
            Message.obtain(sHandler, ACT_SEND_MSG, message).sendToTarget();
        }
    }
}