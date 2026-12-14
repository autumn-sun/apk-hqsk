package com.phoenix.core;

import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.view.Display;

import com.phoenix.utils.L;

public class VirtualDisplayUtils {

    private static Presentation sPresentation;

    public static void show(Context context0) {
        if (sPresentation == null || !sPresentation.isShowing()) {
            try {
//                WindowManager wm = (WindowManager) context0.getSystemService(Context.WINDOW_SERVICE);
//                Reflect.on(wm).call("setShouldShowWithInsecureKeyguard", 0, true);
                DisplayManager dm = (DisplayManager) context0.getSystemService(Context.DISPLAY_SERVICE);
                if (dm != null) {
                    int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY;
                    Display display0 = dm.createVirtualDisplay("virtual_display_other", 10, 10, DisplayMetrics.DENSITY_DEFAULT, null, flags).getDisplay();
                    sPresentation = new Presentation(context0, display0);
                    sPresentation.show();
                }
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to show: ", tr);
                }
            }
        }
    }

    public static void release() {
        if (sPresentation != null && sPresentation.isShowing()) {
            sPresentation.dismiss();
            sPresentation = null;
        }
    }
}