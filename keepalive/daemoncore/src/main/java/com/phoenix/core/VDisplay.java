package com.phoenix.core;

import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Build;
import android.view.Display;

import androidx.annotation.Nullable;

import com.phoenix.core.utils.SmartPowerEnv;
import com.phoenix.utils.L;
import com.phoenix.utils.RomUtils;

import java.util.UUID;

public class VDisplay {
    @Nullable
    private static Presentation sPresentation;
    public static final VDisplay INSTANCE = new VDisplay();
    @Nullable
    private static Display sDisplay;
    @Nullable
    private static VirtualDisplay sVirtualDisplay;

    @Nullable
    public VirtualDisplay getVirtualDisplay() {
        return sVirtualDisplay;
    }

    public void release() {
        if (sPresentation != null && sPresentation.isShowing()) {
            sPresentation.dismiss();
            sPresentation = null;
        }

        if (sVirtualDisplay != null) {
            sVirtualDisplay.release();
            sVirtualDisplay = null;
        }
    }

    public void setPresentation(@Nullable Presentation presentation0) {
        sPresentation = presentation0;
    }

    public void setVirtualDisplay(@Nullable VirtualDisplay virtualDisplay0) {
        sVirtualDisplay = virtualDisplay0;
    }

    @Nullable
    public Presentation getPresentation() {
        return sPresentation;
    }

    public void setDisplay(@Nullable Display display0) {
        sDisplay = display0;
    }

    /** 进程创建后尽早调用，Presentation 使进程具备 UI 面，便于后续 startService 绕过后台限制。 */
    public synchronized void ensureShown(Context context0) {
        if (context0 == null) {
            return;
        }
        if (!DaemonHolder.inMainProcess(context0)) {
            return;
        }
        if (sVirtualDisplay != null && sPresentation != null && sPresentation.isShowing()) {
            return;
        }
        show(context0);
    }

    public void show(Context context0) {
        try {
            if (Build.VERSION.SDK_INT <= 26) {
                return;
            }

            // SmartPower 机型不挂虚拟显示/Presentation：会让主进程 perceptible，阻断下沉与 whitelist。
            if (SmartPowerEnv.isMiuiSmartPower(context0)) {
                return;
            }

            if (RomUtils.isHarmonyOs() && RomUtils.getRomInfo().getVersion().startsWith("14.0")) {
                return;
            }

            if (sVirtualDisplay != null && sPresentation != null && sPresentation.isShowing()) {
                return;
            }

            DisplayManager dm = (DisplayManager) context0.getSystemService(Context.DISPLAY_SERVICE);

            release();

            int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY;
            sVirtualDisplay = dm.createVirtualDisplay("vd", 10, 10, 10, null, flags);
            sDisplay = sVirtualDisplay == null ? null : sVirtualDisplay.getDisplay();
            sPresentation = new MagicPresentation(context0, sDisplay);
            sPresentation.show();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to show: ", tr);
            }
        }
    }

    @Nullable
    public Display getDisplay() {
        return sDisplay;
    }
}