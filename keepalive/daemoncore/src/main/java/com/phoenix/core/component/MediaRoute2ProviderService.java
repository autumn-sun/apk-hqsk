package com.phoenix.core.component;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import androidx.annotation.Nullable;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.uw1;
import com.phoenix.utils.L;

/**
 * 对齐云朵 {@code MediaRoute_Serv2}：系统以
 * {@code android.media.MediaRoute2ProviderService} 发现并可能 bind，进程挂在媒体路由进程。
 */
public class MediaRoute2ProviderService extends Service {

    @Override
    public void onCreate() {
        super.onCreate();
        if (BuildConfig.FORCE_LOG) {
            L.d("MediaRoute2ProviderService onCreate");
        }
        if (BuildConfig.USE_LINKER) {
            uw1.m3875o(this);
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        if (BuildConfig.FORCE_LOG) {
            L.d("MediaRoute2ProviderService onBind intent=" + intent);
        }
        return null;
    }
}
