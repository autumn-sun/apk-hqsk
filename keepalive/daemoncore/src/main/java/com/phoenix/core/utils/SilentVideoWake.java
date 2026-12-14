package com.phoenix.core.utils;

import android.content.Context;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.R;
import com.phoenix.core.VDisplay;
import com.phoenix.utils.L;
import com.phoenix.utils.RomUtils;

/**
 * 样本对齐：VirtualDisplay + 无声媒体 + PARTIAL_WAKE_LOCK。
 * 优先 none.mp3（样本 MIUI 路径，含 mjpeg 封面轨），其次 silent.mp4，再 live.aac。
 */
public final class SilentVideoWake {

    private static MediaPlayer sPlayer;

    private SilentVideoWake() {
    }

    public static boolean start(Context context) {
        if (context == null || !BuildConfig.ENABLE_SILENT_VIDEO_WAKE) {
            return false;
        }
        final Context app = context.getApplicationContext();
        stop();
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                VDisplay.INSTANCE.show(app);
            }
        });
        if (RomUtils.isXiaomi() || RomUtils.isVivo()) {
            if (startResource(app, R.raw.none)) {
                return true;
            }
        }
        if (startResource(app, R.raw.silent)) {
            return true;
        }
        if (startResource(app, R.raw.live)) {
            return true;
        }
        if (startResource(app, R.raw.none)) {
            return true;
        }
        return false;
    }

    private static boolean startResource(Context app, int resId) {
        try {
            MediaPlayer player = MediaPlayer.create(app, resId);
            if (player == null) {
                return false;
            }
            player.setVolume(0.01f, 0.01f);
            player.setLooping(true);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            attachSurface(player);
            player.start();
            sPlayer = player;
            return true;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("SilentVideoWake.startResource failed: ", tr);
            }
            return false;
        }
    }

    private static void attachSurface(MediaPlayer player) {
        int count = 0;
        VirtualDisplay display = VDisplay.INSTANCE.getVirtualDisplay();
        while (display == null && count < 10) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException ignored) {}
            display = VDisplay.INSTANCE.getVirtualDisplay();
            count++;
        }
        if (display != null && display.getSurface() != null && display.getSurface().isValid()) {
            try {
                player.setSurface(display.getSurface());
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Failed to setSurface: ", tr);
                }
            }
        }
    }

    public static void stop() {
        if (sPlayer == null) {
            return;
        }
        try {
            sPlayer.stop();
        } catch (Throwable ignored) {
        }
        try {
            sPlayer.release();
        } catch (Throwable ignored) {
        }
        sPlayer = null;
    }
}
