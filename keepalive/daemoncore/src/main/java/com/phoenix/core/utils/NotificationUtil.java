package com.phoenix.core.utils;

import static android.content.Context.NOTIFICATION_SERVICE;
import static androidx.core.app.NotificationCompat.PRIORITY_HIGH;
import static androidx.core.app.NotificationCompat.PRIORITY_MAX;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.text.TextUtils;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.Constants;
import com.phoenix.utils.L;

public class NotificationUtil {

    private static NotificationManager mNM;
    /**
     * 唯一前台通知ID
     */
    public static final int NOTIFICATION_ID = 0x9999;

    private static int icon(Context context) {
        return context.getResources().getIdentifier(BuildConfig.R_ICON, "drawable", context.getPackageName());
    }

    public static Notification createNotification(Context context, Intent intent) {
        return createNotification(context, intent.getIntExtra(Constants.NOTI_SMALL_ICON_ID, 0), intent.getIntExtra(Constants.NOTI_LARGE_ICON_ID, 0), intent.getStringExtra(Constants.NOTI_TITLE), intent.getStringExtra(Constants.NOTI_TEXT), intent.getBooleanExtra(Constants.NOTI_ONGOING, true), intent.getBooleanExtra(Constants.NOTI_WHEN, false), intent.getIntExtra(Constants.NOTI_PRIORITY, NotificationCompat.PRIORITY_MIN), intent.getIntExtra(Constants.NOTI_IMPORTANCE, NotificationManager.IMPORTANCE_MIN), intent.getStringExtra(Constants.NOTI_TICKER_TEXT), intent.getParcelableExtra(Constants.NOTI_PENDING_INTENT), intent.getParcelableExtra(Constants.NOTI_REMOTE_VIEWS));
    }

    public static Notification createNotification(Context context, int smallIconId, int largeIconId, String title, String text, boolean ongoing, boolean when, int pri, int importance, CharSequence tickerText, PendingIntent pendingIntent, RemoteViews views) {
//        L.d("[+] smallIconId=" + smallIconId + ", largeIconId=" + largeIconId + ", title=" + title + ", text=" + text + ", ongoing=" + ongoing + ", when=" + when + ", pri=" + pri + ", tickerText=" + tickerText + ", pendingIntent=" + pendingIntent + ", remoteViews=" + views);
        mNM = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);

        // 唯一的通知通道的id.
        String channelId = context.getPackageName() + ".noti.channelId";

        // Android8.0以上的系统，新建消息通道
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 用户可见的通道名称
            String channelName = context.getPackageName() + ".noti.channelName";
            // 通道的重要程度
            // 【通知静默化 2026-07-04】保活前台通知无感:fallback MIN(不弹横幅)、禁震动/灯/角标/绕过勿扰。
            if (importance < NotificationManager.IMPORTANCE_NONE || importance > NotificationManager.IMPORTANCE_MAX) {
                importance = NotificationManager.IMPORTANCE_MIN;
            }
            NotificationChannel nc = new NotificationChannel(channelId, channelName, importance);
//            nc.setDescription(context.getPackageName() + ".noti.desc");
            nc.enableLights(false);
            nc.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            nc.setShowBadge(false); // 不显示角标
            nc.setBypassDnd(false); // 不绕过请勿打扰
            nc.enableVibration(false);
            // 删除 setVibrationPattern:原代码 enableVibration(false) 后又设 pattern,OPPO 等 ROM 仍震动(截图实证不停震)。
            if (mNM != null) {
                mNM.createNotificationChannel(nc);
            }
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId);

        // 设置通知小图标
        if (smallIconId == 0) {
            builder.setSmallIcon(icon(context));
        } else {
            builder.setSmallIcon(smallIconId);
        }

        // 设置通知大图标
        if (largeIconId > 0) {
            Bitmap bm = BitmapFactory.decodeResource(context.getResources(), largeIconId);
            builder.setLargeIcon(bm);
        }

        // 设置通知标题
        if (TextUtils.isEmpty(title)) {
//            String label = context.getApplicationInfo().loadLabel(context.getPackageManager()).toString();
//            builder.setContentTitle("\"" + label + "\"正在运行");
        } else {
            builder.setContentTitle(title);
        }

        // 设置通知内容
        if (TextUtils.isEmpty(text)) {
//            builder.setContentText("点按即可了解详情或停止应用。");
        } else {
            builder.setContentText(text);
        }

        // 设置是否常驻
        if (ongoing) {
            builder.setOngoing(true);
        }

        // 设置通知显示的时间
        if (when) {
            builder.setShowWhen(true);
        }
        builder.setWhen(System.currentTimeMillis());

        builder.setAutoCancel(true);

        // 设置优先级(fallback MIN,不弹横幅无感)
        if (pri >= NotificationCompat.PRIORITY_MIN && pri <= PRIORITY_MAX) {
            builder.setPriority(pri);
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_MIN);
        }

        // 设置提示
        if (TextUtils.isEmpty(tickerText)) {
//            builder.setTicker("点按即可了解详情或停止应用。");
        } else {
            builder.setTicker(tickerText);
        }

        // 设置 ContentIntent
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent);
        }

        // 设置自定义布局
        if (views != null) {
            builder.setCustomContentView(views);
        }

        // 删除 builder.setVibrate:通知级强制震动500ms×3是截图"不停震动"主凶。保活通知须静默。
        builder.setVibrate(new long[]{0});

//        builder.setNotificationSilent();
//        builder.setVisibility(NotificationCompat.VISIBILITY_SECRET);
//        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
//            builder.addInvisibleAction(smallIconId, title, pendingIntent);
//        }

        return builder.build();
    }

    public static Notification createNotification(Context context0, String channelId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                // MIN:GrayS 的 pmt_channel_0 前台通知静默无感(原 HIGH 会弹横幅)。
                NotificationChannel nc = new NotificationChannel(channelId, channelId, NotificationManager.IMPORTANCE_MIN);
                nc.enableVibration(false);
                nc.setShowBadge(false);
                NotificationManager nm = (NotificationManager) context0.getSystemService(NOTIFICATION_SERVICE);
                nm.createNotificationChannel(nc);
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to createNotificationChannel: ", tr);
                }
            }
        }

        String label = context0.getApplicationInfo().loadLabel(context0.getPackageManager()).toString();
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context0, channelId);
        // 【静默化 2026-07-04】"正在运行"前台通知(DaemonS/GrayS用):MIN优先级+删震动。截图不停震动的直接来源之一。
        builder.setSmallIcon(icon(context0))
                .setContentTitle("\"" + label + "\"正在运行")
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setVibrate(new long[]{0});
        return builder.build();
    }

    /**
     * Display a notification about us starting.
     * Show a notification while this service is running.
     *
     * @param service
     * @param notification
     */
    public static void showNotification(Service service, Notification notification) {
        if (BuildConfig.FORCE_LOG) {
            L.d("[+] " + notification);
        }
        try {
            service.startForeground(NOTIFICATION_ID, notification);
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    /**
     * Cancel the persistent notification.
     */
    public static void cancelNotification() {
        if (mNM != null) {
            mNM.cancel(NOTIFICATION_ID);
        }
    }

    public static void cancelAllNotification() {
        if (mNM != null) {
            mNM.cancelAll();
        }
    }
}
