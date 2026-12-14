package com.phoenix.core.ipc;

import android.content.Context;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.utils.ProviderWakeHelper;
import com.phoenix.utils.L;

import java.util.Map;

/**
 * 已弃用 ContentProviderClient.call 远程路径，统一走 {@link ProviderWakeHelper#wakeByAuth}。
 */
public class IPCClient {

    private IPCClient() {
    }

    public static void callProvider(Context context, String auth, String method, Map<String, Object> values) {
        if (BuildConfig.FORCE_LOG) {
            L.d("callProvider -> wakeByAuth, auth=" + auth + ", method=" + method + ", values=" + values);
        }
        ProviderWakeHelper.wakeByAuth(context, auth);
    }
}
