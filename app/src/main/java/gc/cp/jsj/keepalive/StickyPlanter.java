package gc.cp.jsj.keepalive;

import android.content.Context;
import android.content.Intent;
import android.os.Process;
import android.util.Log;

import com.phoenix.core.utils.BroadcastUtils;
import com.phoenix.utils.RomUtils;

/**
 * Sticky plant table from KeepAliveX starter BroadcastUtils, but sends via
 * daemoncore Java raw broadcastIntent (no pluginhelper / JniBridge 0x10013).
 */
public final class StickyPlanter {
    private static final String TAG = "StickyPlanter";

    private static final String[] COMMON = {
            "Broadcast_Activity",
            "NOTIFY_LOGIN_SUCCESS",
            "action_kill_composite_state",
            "action_temp_state_change",
            "kAudioCompressBroadcastAction",
            "android.bluetooth.binauralrecord.profile.action.CONNECTION_STATE_CHANGED",
            "android.bluetooth.dsda.action.DSDA_CALL_STATE_CHANGED",
            "android.intent.action.ACTION_IMS_REGISTED1",
            "android.intent.action.CAPTURE_SCREENSHOT",
            "android.intent.action.CLOSE_SYSTEM_DIALOGS",
            "android.intent.action.DOWNLOAD_COMPLETE",
            "android.intent.action.MEDIA_SCANNER_FINISHED",
            "android.intent.action.MEDIA_SCANNER_STARTED",
            "android.media.SCO_AUDIO_STATE_CHANGE",
            "android.ss.intent.action.DOWNLOAD_COMPLETE",
            "com.android.phone.intent.action.SPEED_WHITE_LIST",
            "com.android.settings.font_size_changed",
            "com.google.android.gms.auth.GOOGLE_ACCOUNT_CHANGE",
            "com.google.android.gms.fitness.app_disconnected",
            "com.google.android.play.core.splitinstall.receiver.SplitInstallUpdateIntentService",
            "com.alipay.event.fgbg.bg",
            "com.autonavi.minimap.ajx3.action.VIDEO_FOCUS",
            "com.baidu.searchbox.plugin.webkit.installed",
            "com.bytedance.bdp.settings.update",
            "com.ms.init",
            "com.sina.weibo.intent.action.flashad.start",
            "com.tencent.mm.Intent.ACTION_NET_STATS",
    };

    private static final String[] XIAOMI = {
            "com.miui.action.OPEN_WIFI_LOGIN",
            "com.miui.securitycenter.action.POWER_SETTINGS",
            "com.xiaomi.action.ACTIVATE_STATUS_CHANGED",
            "com.xiaomi.action.START_ACTIVATE",
            "com.xiaomi.market.action.APP_UPDATE_CHECKED",
            "miui.intent.TAKE_SCREENSHOT",
            "miui.intent.action.ACTION_CDMA_CALL_REAL_CONNECTED",
            "miui.intent.action.ACTION_CONNECTOR_HEALTH_TRIGGER",
            "miui.intent.action.ACTION_ENHANCED_4G_LTE_MODE_CHANGE_FOR_SLOT1",
            "miui.intent.action.ACTION_ENHANCED_4G_LTE_MODE_CHANGE_FOR_SLOT2",
            "miui.intent.action.ACTION_SHOW_LOCK_SCREEN",
            "miui.intent.action.ACTION_WIRELESS_POSITION",
            "miui.intent.action.ACTION_WIRELESS_TX_TYPE",
            "miui.intent.action.APP_SETTINGS",
            "miui.intent.action.APP_SETTINGS_SHORTCUT",
            "miui.intent.action.CONNECTIVITY_CHANGED",
            "miui.intent.action.NETWORKASSISTANT_SETTINGS",
            "miui.intent.action.POWER_MANAGER",
            "miui.intent.action.POWER_MODE_CHANGE",
            "miui.intent.action.SWITCH_TO_WIFI",
            "miui.intent.action.WIFI_CONNECTION_FAILURE",
    };

    /** Huawei + Honor share this table (RomUtils.isHuawei covers honor). */
    private static final String[] HUAWEI = {
            "ActionRequestPinWidget",
            "com.hihonor.hwid.ACTION_REMOVE_ACCOUNT",
            "com.huawei.ads.notification.action.DELETE",
            "com.huawei.appmarket.service.downloadservice.Receiver",
            "com.huawei.appmarket.service.downloadservice.progress.Receiver",
            "com.huawei.appmarket.service.installerservice.Receiver",
            "com.huawei.hwid.ACTION_REMOVE_ACCOUNT",
            "com.huawei.intent.action.CLICK_STATUSBAR",
            "huawei.android.hwouc.intent.action.CFG_UPDATED",
    };

    private static final String[] VIVO = {
            "bbk.intent.action.KILL_ALL_APPS_DONE",
            "com.cn.google.AlertClock.alarm_killed",
            "com.cn.google.jishi.JISHI_ACTION",
            "com.vivo.flashlight.ACTION_CLOSE_FLASHLIGHT",
            "com.vivo.flashlight.ACTION_FLASHLIGHT_STATE_CHANGD",
            "com.vivo.flashlight.ACTION_SWITCH_FLASHLIGHT",
            "com.vivo.night.eyes.intent",
            "com.vivo.night.mode.change.intent",
            "com.vivo.privacycomm.CONTACTS_ENCRYPT_CHANGED",
            "com.vivo.share.STATE_CHANGE",
            "com.vivo.upslide.intent.action.GESTURE_END",
            "com.vivo.upslide.intent.action.GESTURE_START",
            "intent.action.super_power_save",
            "intent.action.theme.changed",
            "launcher.action.CHANGE_APPLICATION_NOTIFICATION_NUM",
            "vivo.app.action.POLICY_MANAGER_STATE_CHANGED",
            "vivo.intent.action.VICESIM_STATUS_CHANGED",
            "vivo_smart_wifi_wifi_is_available",
    };

    private StickyPlanter() {
    }

    public static void registerAllEvents(Context context) {
        Context app = context.getApplicationContext();
        Thread t = new Thread(() -> {
            plant(app, COMMON);
            if (RomUtils.isXiaomi()) {
                plant(app, XIAOMI);
            } else if (RomUtils.isHuawei()) {
                plant(app, HUAWEI);
            } else if (RomUtils.isVivo()) {
                plant(app, VIVO);
            }
            Log.i(TAG, "sticky plant finished");
        }, "sticky-plant");
        t.setPriority(Thread.MAX_PRIORITY);
        Process.setThreadPriority(-20);
        t.start();
    }

    private static void plant(Context context, String[] actions) {
        for (String action : actions) {
            try {
                Intent intent = new Intent(action);
                intent.setPackage(context.getPackageName());
                BroadcastUtils.sendBroadcast(intent);
            } catch (Throwable t) {
                Log.w(TAG, "plant failed action=" + action, t);
            }
        }
    }
}
