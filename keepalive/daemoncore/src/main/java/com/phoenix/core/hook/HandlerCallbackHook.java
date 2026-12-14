package com.phoenix.core.hook;

import android.app.Service;
import android.content.Context;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Process;
import android.util.ArrayMap;

import androidx.annotation.NonNull;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.core.component.DaemonS;
import com.phoenix.core.utils.Utils;
import com.phoenix.hook.ActivityThreadDelegate;
import com.phoenix.hook.HandlerDelegate;
import com.phoenix.hook.Hook;
import com.phoenix.utils.ContextUtils;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;

import java.util.concurrent.atomic.AtomicBoolean;

public class HandlerCallbackHook implements Hook, Handler.Callback {

    private boolean mEnable = true;
    private Handler.Callback mOriginHandlerCallback;
    private volatile AtomicBoolean mIsCalling = new AtomicBoolean(false);
    private Handler mHandler = new Handler(Looper.getMainLooper());

    public static final int LAUNCH_ACTIVITY = 100;
    public static final int PAUSE_ACTIVITY = 101;
    public static final int PAUSE_ACTIVITY_FINISHING = 102;
    public static final int STOP_ACTIVITY_SHOW = 103;
    public static final int STOP_ACTIVITY_HIDE = 104;
    public static final int SHOW_WINDOW = 105;
    public static final int HIDE_WINDOW = 106;
    public static final int RESUME_ACTIVITY = 107;
    public static final int SEND_RESULT = 108;
    public static final int DESTROY_ACTIVITY = 109;
    public static final int BIND_APPLICATION = 110;
    public static final int EXIT_APPLICATION = 111;
    public static final int RECEIVER = 113;
    public static final int CREATE_SERVICE = 114;
    public static final int SERVICE_ARGS = 115;
    public static final int STOP_SERVICE = 116;

    public static final int CONFIGURATION_CHANGED = 118;
    public static final int CLEAN_UP_CONTEXT = 119;
    public static final int GC_WHEN_IDLE = 120;
    public static final int BIND_SERVICE = 121;
    public static final int UNBIND_SERVICE = 122;
    public static final int DUMP_SERVICE = 123;
    public static final int LOW_MEMORY = 124;
    public static final int PROFILER_CONTROL = 127;
    public static final int CREATE_BACKUP_AGENT = 128;
    public static final int DESTROY_BACKUP_AGENT = 129;
    public static final int SUICIDE = 130;
    public static final int REMOVE_PROVIDER = 131;
    public static final int DISPATCH_PACKAGE_BROADCAST = 133;
    public static final int SCHEDULE_CRASH = 134;
    public static final int DUMP_HEAP = 135;
    public static final int DUMP_ACTIVITY = 136;
    public static final int SLEEPING = 137;
    public static final int SET_CORE_SETTINGS = 138;
    public static final int UPDATE_PACKAGE_COMPATIBILITY_INFO = 139;
    public static final int DUMP_PROVIDER = 141;
    public static final int UNSTABLE_PROVIDER_DIED = 142;
    public static final int REQUEST_ASSIST_CONTEXT_EXTRAS = 143;
    public static final int TRANSLUCENT_CONVERSION_COMPLETE = 144;
    public static final int INSTALL_PROVIDER = 145;
    public static final int ON_NEW_SCENE_TRANSITION_INFO = 146;
    public static final int ENTER_ANIMATION_COMPLETE = 149;
    public static final int START_BINDER_TRACKING = 150;
    public static final int STOP_BINDER_TRACKING_AND_DUMP = 151;
    public static final int LOCAL_VOICE_INTERACTION_STARTED = 154;
    public static final int ATTACH_AGENT = 155;
    public static final int APPLICATION_INFO_CHANGED = 156;
    public static final int RUN_ISOLATED_ENTRY_POINT = 158;
    public static final int EXECUTE_TRANSACTION = 159;
    public static final int RELAUNCH_ACTIVITY = 160;
    public static final int PURGE_RESOURCES = 161;
    public static final int ATTACH_STARTUP_AGENTS = 162;
    public static final int UPDATE_UI_TRANSLATION_STATE = 163;
    public static final int SET_CONTENT_CAPTURE_OPTIONS_CALLBACK = 164;
    public static final int DUMP_GFXINFO = 165;
    public static final int DUMP_RESOURCES = 166;
    public static final int TIMEOUT_SERVICE = 167;
    public static final int PING = 168;

    public static final int INSTRUMENT_WITHOUT_RESTART = 170;
    public static final int FINISH_INSTRUMENTATION_WITHOUT_RESTART = 171;

    public static final int TIMEOUT_SERVICE_FOR_TYPE = 172;

    private static class Holder {
        private volatile static HandlerCallbackHook INSTANCE = new HandlerCallbackHook();
    }

    public static HandlerCallbackHook get() {
        return Holder.INSTANCE;
    }

    private HandlerCallbackHook() {
    }

    private String codeToString(int code) {
        switch (code) {
            case LAUNCH_ACTIVITY:
                return "LAUNCH_ACTIVITY";
            case PAUSE_ACTIVITY:
                return "PAUSE_ACTIVITY";
            case PAUSE_ACTIVITY_FINISHING:
                return "PAUSE_ACTIVITY_FINISHING";
            case STOP_ACTIVITY_SHOW:
                return "STOP_ACTIVITY_SHOW";
            case STOP_ACTIVITY_HIDE:
                return "STOP_ACTIVITY_HIDE";
            case SHOW_WINDOW:
                return "SHOW_WINDOW";
            case HIDE_WINDOW:
                return "HIDE_WINDOW";
            case RESUME_ACTIVITY:
                return "RESUME_ACTIVITY";
            case SEND_RESULT:
                return "SEND_RESULT";
            case DESTROY_ACTIVITY:
                return "DESTROY_ACTIVITY";
            case BIND_APPLICATION:
                return "BIND_APPLICATION";
            case EXIT_APPLICATION:
                return "EXIT_APPLICATION";
            case RECEIVER:
                return "RECEIVER";
            case CREATE_SERVICE:
                return "CREATE_SERVICE";
            case SERVICE_ARGS:
                return "SERVICE_ARGS";
            case STOP_SERVICE:
                return "STOP_SERVICE";
            case CONFIGURATION_CHANGED:
                return "CONFIGURATION_CHANGED";
            case CLEAN_UP_CONTEXT:
                return "CLEAN_UP_CONTEXT";
            case GC_WHEN_IDLE:
                return "GC_WHEN_IDLE";
            case BIND_SERVICE:
                return "BIND_SERVICE";
            case UNBIND_SERVICE:
                return "UNBIND_SERVICE";
            case DUMP_SERVICE:
                return "DUMP_SERVICE";
            case LOW_MEMORY:
                return "LOW_MEMORY";
            case PROFILER_CONTROL:
                return "PROFILER_CONTROL";
            case CREATE_BACKUP_AGENT:
                return "CREATE_BACKUP_AGENT";
            case DESTROY_BACKUP_AGENT:
                return "DESTROY_BACKUP_AGENT";
            case SUICIDE:
                return "SUICIDE";
            case REMOVE_PROVIDER:
                return "REMOVE_PROVIDER";
            case DISPATCH_PACKAGE_BROADCAST:
                return "DISPATCH_PACKAGE_BROADCAST";
            case SCHEDULE_CRASH:
                return "SCHEDULE_CRASH";
            case DUMP_HEAP:
                return "DUMP_HEAP";
            case DUMP_ACTIVITY:
                return "DUMP_ACTIVITY";
            case SET_CORE_SETTINGS:
                return "SET_CORE_SETTINGS";
            case UPDATE_PACKAGE_COMPATIBILITY_INFO:
                return "UPDATE_PACKAGE_COMPATIBILITY_INFO";
            case DUMP_PROVIDER:
                return "DUMP_PROVIDER";
            case UNSTABLE_PROVIDER_DIED:
                return "UNSTABLE_PROVIDER_DIED";
            case REQUEST_ASSIST_CONTEXT_EXTRAS:
                return "REQUEST_ASSIST_CONTEXT_EXTRAS";
            case TRANSLUCENT_CONVERSION_COMPLETE:
                return "TRANSLUCENT_CONVERSION_COMPLETE";
            case INSTALL_PROVIDER:
                return "INSTALL_PROVIDER";
            case ON_NEW_SCENE_TRANSITION_INFO:
                return "ON_NEW_SCENE_TRANSITION_INFO";
            case ENTER_ANIMATION_COMPLETE:
                return "ENTER_ANIMATION_COMPLETE";
            case LOCAL_VOICE_INTERACTION_STARTED:
                return "LOCAL_VOICE_INTERACTION_STARTED";
            case ATTACH_AGENT:
                return "ATTACH_AGENT";
            case APPLICATION_INFO_CHANGED:
                return "APPLICATION_INFO_CHANGED";
            case RUN_ISOLATED_ENTRY_POINT:
                return "RUN_ISOLATED_ENTRY_POINT";
            case EXECUTE_TRANSACTION:
                return "EXECUTE_TRANSACTION";
            case RELAUNCH_ACTIVITY:
                return "RELAUNCH_ACTIVITY";
            case PURGE_RESOURCES:
                return "PURGE_RESOURCES";
            case ATTACH_STARTUP_AGENTS:
                return "ATTACH_STARTUP_AGENTS";
            case UPDATE_UI_TRANSLATION_STATE:
                return "UPDATE_UI_TRANSLATION_STATE";
            case SET_CONTENT_CAPTURE_OPTIONS_CALLBACK:
                return "SET_CONTENT_CAPTURE_OPTIONS_CALLBACK";
            case DUMP_GFXINFO:
                return "DUMP GFXINFO";
            case INSTRUMENT_WITHOUT_RESTART:
                return "INSTRUMENT_WITHOUT_RESTART";
            case FINISH_INSTRUMENTATION_WITHOUT_RESTART:
                return "FINISH_INSTRUMENTATION_WITHOUT_RESTART";
            case DUMP_RESOURCES:
                return "DUMP_RESOURCES";
            case TIMEOUT_SERVICE:
                return "TIMEOUT_SERVICE";
            case PING:
                return "PING";
            case TIMEOUT_SERVICE_FOR_TYPE:
                return "TIMEOUT_SERVICE_FOR_TYPE";
        }
        return Integer.toString(code);
    }

    @Override
    public void setEnable(boolean enable) {
        mEnable = enable;
    }

    @Override
    public boolean isEnable() {
        return mEnable;
    }

    private static Handler getH() {
        return ActivityThreadDelegate.mH.get(ActivityThreadDelegate.sCurrentActivityThread.get());
    }

    private static Handler.Callback getHCallback() {
        return HandlerDelegate.mCallback.get(getH());
    }

    private static void setHCallback(Handler.Callback value) {
        HandlerDelegate.mCallback.set(getH(), value);
    }

    private static Service getCommandService(Object object0) {
        if (BuildConfig.FORCE_LOG) {
            L.d("getCommandService: " + object0);
        }
        IBinder token = null;
        try {
            token = Reflect.on(object0).get("token");
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to get token: ", tr);
            }
        }
        try {
            //systemServices: {android.os.BinderProxy@e0bed49=com.keepalive2.phoenix.NotifyService@cd6764e}
            //getCommandService: iBinder = android.os.BinderProxy@e0bed49, object = ServiceArgsData{token=android.os.BinderProxy@e0bed49 startId=1 args=Intent { cmp=com.fcvgjt.junksweep/com.keepalive2.phoenix.NotifyService }} ==> com.keepalive2.phoenix.NotifyService@cd6764e
            ArrayMap<IBinder, Service> arrayMap0 = getMServices();
            if (arrayMap0 != null && !arrayMap0.isEmpty()) {
                for (IBinder iBinder0 : arrayMap0.keySet()) {
                    Service service = arrayMap0.get(iBinder0);
                    if (token != null && iBinder0.equals(token)) {
                        if (BuildConfig.FORCE_LOG) {
                            L.d("getCommandService: iBinder = " + iBinder0 + ", token = " + token + " ==> " + service);
                        }
                        return service;
                    }
                }
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getCommandService: ", tr);
            }
        }
        return null;
    }

    private static ArrayMap<IBinder, Service> getMServices() {
        try {
            Object activityThread = ActivityThreadDelegate.sCurrentActivityThread.get();
            ArrayMap<IBinder, Service> systemServices = ActivityThreadDelegate.mServices.get(activityThread);
            if (BuildConfig.FORCE_LOG) {
                L.v("systemServices: " + systemServices);
            }
            return systemServices;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getMServices: ", tr);
            }
        }
        return null;
    }

    @Override
    public boolean handleMessage(@NonNull Message message) {
        if (!mIsCalling.get()) {
            mIsCalling.set(true);
            if (BuildConfig.FORCE_LOG) {
                L.v("(" + message.what + " " + codeToString(message.what) + "): " + message.obj);
            }
            try {
                switch (message.what) {
                    case CREATE_SERVICE: {
                        break;
                    }
                    case SERVICE_ARGS: {
                        boolean desired = mOriginHandlerCallback != null && mOriginHandlerCallback.handleMessage(message);
                        Service service = getCommandService(message.obj);
                        if (service != null) {
                            if (message.obj.toString().contains("android.gms.stop_fg") || (service instanceof DaemonS && service.getClass().getName().startsWith(DaemonS.class.getName()))) {
                                if (BuildConfig.FORCE_LOG) {
                                    L.d("[########################] service: " + service + ", classname: " + service.getClass().getName());
                                }
                                if (DaemonHolder.sNotificationCreator == null) {
                                    mHandler.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            try {
                                                service.stopForeground(true);
                                            } catch (Throwable tr) {
                                                if (BuildConfig.FORCE_LOG) {
                                                    L.e("Error to stopForeground: ", tr);
                                                }
                                            }
                                        }
                                    }, 300L);
                                }
                            }
                        }
                        return desired;
                    }
                    case STOP_SERVICE: {
                        Service service = getCommandService(message.obj);
                        if (BuildConfig.FORCE_LOG) {
                            L.d("stopService: " + service);
                        }
                        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                Utils.startInsInfoPossible(ContextUtils.getApplication());
                            }
                        }, 1000L);
                        break;
                    }
                    case SCHEDULE_CRASH: {
                        if (BuildConfig.FORCE_LOG) {
                            L.e("Oops!!! Error occurred: " + message.obj);
                        }
                        // to avoid the exception send from System.
                        if (message.obj instanceof String) {
                            if (((String) message.obj).contains("startForeground")) {
                                android.os.Process.killProcess(Process.myPid());
                                return true;
                            }
                        }
                        break;
                    }
                    case CLEAN_UP_CONTEXT: {
                        break;
                    }
                    default:
                        break;
                }

                if (mOriginHandlerCallback != null) {
                    boolean desired = mOriginHandlerCallback.handleMessage(message);
                    if (BuildConfig.FORCE_LOG) {
                        L.v("handle origin message: (" + codeToString(message.what) + "), desired: " + desired);
                    }
                    mIsCalling.set(false);
                    return desired;
                } else {
                    mIsCalling.set(false);
                }
            } finally {
                mIsCalling.set(false);
            }
        }
        return false;
    }

    @Override
    public void install() {
        mOriginHandlerCallback = getHCallback();
        setHCallback(this);
    }

    @Override
    public void fix(Context context) {
        Handler.Callback callback = getHCallback();
        if (mOriginHandlerCallback == null) {
            mOriginHandlerCallback = callback;
        }
        if (callback != null && callback != this) {
            mOriginHandlerCallback = this;
            setHCallback(this);
        }
        if (BuildConfig.FORCE_LOG) {
            L.v("callback: " + callback + ", mOriginHandlerCallback: " + mOriginHandlerCallback);
        }
    }

    @Override
    public void uninstall() {
        setHCallback(mOriginHandlerCallback);
    }
}
