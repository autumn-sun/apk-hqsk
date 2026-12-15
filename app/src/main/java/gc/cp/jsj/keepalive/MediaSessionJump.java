package gc.cp.jsj.keepalive;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.app.Presentation;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import com.phoenix.core.VDisplay;
import com.phoenix.utils.AppUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * MediaSession media-button BAL path (starter {@code ShowAdHelper} parity).
 * No SpeechRecognizer / RecognitionService.
 */
final class MediaSessionJump {
    private static final String TAG = "MediaSessionJump";
    private static final String EXTRA_TARGET = "targetIntent";
    private static final String SESSION_TAG = "m";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private MediaSessionJump() {
    }

    static void start(Context context, Intent targetIntent) {
        if (context == null || targetIntent == null) {
            return;
        }
        Context app = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        Intent target = new Intent(targetIntent);
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            armMediaSession(app, target);
        } catch (Throwable t) {
            Log.e(TAG, "MediaSession arm failed → startActivity", t);
            startQuietly(app, target);
        }
    }

    @SuppressLint("WrongConstant")
    private static void armMediaSession(Context app, Intent target) {
        String action = app.getPackageName() + ".jump.intent";
        JumpReceiver receiver = new JumpReceiver();
        IntentFilter filter = new IntentFilter(action);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }

        MediaSession session = new MediaSession(app, SESSION_TAG);
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY
                        | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_STOP
                        | PlaybackState.ACTION_SKIP_TO_NEXT)
                .build());

        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            piFlags = PendingIntent.FLAG_IMMUTABLE
                    | PendingIntent.FLAG_UPDATE_CURRENT
                    | PendingIntent.FLAG_ONE_SHOT;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            piFlags = PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        }
        Intent mediaIntent = new Intent(action);
        mediaIntent.putExtra(EXTRA_TARGET, target);
        mediaIntent.setPackage(app.getPackageName());
        session.setMediaButtonReceiver(
                PendingIntent.getBroadcast(app, 99, mediaIntent, piFlags));
        if (!session.isActive()) {
            session.setActive(true);
        }
        session.release();

        // Virtual display is turned OFF while the screen is off and comes back after wake.
        // Retry the media-key inject before falling back to a start that BAL will block.
        final int[] tries = {0};
        Runnable inject = new Runnable() {
            @Override
            public void run() {
                tries[0]++;
                try {
                    VDisplay.INSTANCE.ensureShown(app);
                    injectMediaRecordKey(VDisplay.INSTANCE.getPresentation());
                } catch (Throwable t) {
                    if (tries[0] < 4) {
                        MAIN.postDelayed(this, 500L);
                        return;
                    }
                    Log.e(TAG, "media key inject failed → startActivity", t);
                    startQuietly(app, target);
                    try {
                        app.unregisterReceiver(receiver);
                    } catch (Throwable ignored) {
                    }
                }
            }
        };
        MAIN.postDelayed(inject, 1000L);
    }

    private static void injectMediaRecordKey(Presentation presentation) throws Exception {
        if (presentation == null || presentation.getWindow() == null) {
            throw new IllegalStateException("no presentation");
        }
        View decor = presentation.getWindow().getDecorView();
        Method getViewRootImpl = View.class.getDeclaredMethod("getViewRootImpl");
        getViewRootImpl.setAccessible(true);
        Object viewRootImpl = getViewRootImpl.invoke(decor);
        if (viewRootImpl == null) {
            throw new IllegalStateException("ViewRootImpl null");
        }
        Field field = viewRootImpl.getClass().getDeclaredField("mFallbackEventHandler");
        field.setAccessible(true);
        Object handler = field.get(viewRootImpl);
        if (handler == null) {
            throw new IllegalStateException("mFallbackEventHandler null");
        }
        Method onKeyDown = handler.getClass().getMethod(
                "onKeyDown", int.class, KeyEvent.class);
        Method onKeyUp = handler.getClass().getMethod(
                "onKeyUp", int.class, KeyEvent.class);
        onKeyDown.invoke(handler, KeyEvent.KEYCODE_MEDIA_RECORD,
                new KeyEvent(MotionEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_RECORD));
        onKeyUp.invoke(handler, KeyEvent.KEYCODE_MEDIA_RECORD,
                new KeyEvent(MotionEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_RECORD));
    }

    private static void startQuietly(Context context, Intent intent) {
        try {
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.e(TAG, "startActivity failed", t);
        }
    }

    private static final class JumpReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                if (Build.VERSION.SDK_INT <= 35) {
                    AppUtils.moveAppTaskToFront(context);
                }
                Intent target = intent.getParcelableExtra(EXTRA_TARGET);
                if (target == null) {
                    return;
                }
                target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ActivityOptions creator = ActivityOptions.makeBasic();
                    int mode = balAllowAlwaysMode();
                    try {
                        creator.setPendingIntentCreatorBackgroundActivityStartMode(mode);
                        creator.setLaunchDisplayId(0);
                    } catch (Throwable ignored) {
                        try {
                            creator.setPendingIntentCreatorBackgroundActivityStartMode(mode);
                        } catch (Throwable ignored2) {
                        }
                    }
                    PendingIntent pi = PendingIntent.getActivity(
                            context,
                            (int) System.currentTimeMillis(),
                            target,
                            flags,
                            creator.toBundle());
                    ActivityOptions sender = ActivityOptions.makeBasic();
                    try {
                        sender.setPendingIntentBackgroundActivityStartMode(mode);
                        sender.setLaunchDisplayId(0);
                    } catch (Throwable ignored) {
                        try {
                            sender.setPendingIntentBackgroundActivityStartMode(mode);
                        } catch (Throwable ignored2) {
                        }
                    }
                    Bundle senderBundle = sender.toBundle();
                    pi.send(context, 0, null, null, null, null, senderBundle);
                } else {
                    PendingIntent.getActivity(
                            context,
                            (int) System.currentTimeMillis(),
                            target,
                            flags).send();
                }
            } catch (Throwable t) {
                Log.e(TAG, "JumpReceiver failed", t);
            } finally {
                try {
                    context.getApplicationContext().unregisterReceiver(this);
                } catch (Throwable ignored) {
                }
            }
        }

        private static int balAllowAlwaysMode() {
            try {
                Field f = ActivityOptions.class.getField(
                        "MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS");
                return f.getInt(null);
            } catch (Throwable ignored) {
            }
            try {
                Field f = ActivityOptions.class.getField(
                        "MODE_BACKGROUND_ACTIVITY_START_ALLOWED");
                return f.getInt(null);
            } catch (Throwable ignored) {
            }
            return 1;
        }
    }
}
