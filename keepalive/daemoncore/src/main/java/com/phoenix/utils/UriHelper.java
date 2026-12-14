package com.phoenix.utils;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.ArraySet;

import com.phoenix.core.BuildConfig;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class UriHelper {

    /**
     * 解析 Intent URI
     *
     * @param intent Android Intent 对象
     * @return 解码后的 URI 字符串
     */
    public static String decodeIntentUri(Intent intent) {
        try {
            // 将 Intent 转换为 URI 字符串
            String uriString = intent.toUri(Intent.URI_INTENT_SCHEME);

            // 解码 URI 字符串
            String retval = decodeURIComponent(uriString);
            StringBuilder frag = new StringBuilder(128);
            toUriInner(intent, frag, null, Intent.ACTION_VIEW, null, 0);
            return retval + "\n\t|---- " + decodeURIComponent(frag.toString()) + "\n";
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to decodeIntentUri: " + intent, tr);
            }
            return null;
        }
    }

    private static void toUriInner(Intent intent, StringBuilder uri, String scheme, String defAction,
                                   String defPackage, int flags) {
        if (scheme != null) {
            uri.append("scheme=").append(scheme).append(';');
        }
        String mAction = intent.getAction();
        if (mAction != null && !mAction.equals(defAction)) {
            uri.append("action=").append(Uri.encode(mAction)).append(';');
        }
        ArraySet<String> mCategories = (ArraySet<String>) intent.getCategories();
        if (mCategories != null) {
            for (int i = 0; i < mCategories.size(); i++) {
                uri.append("category=").append(Uri.encode(mCategories.valueAt(i))).append(';');
            }
        }
        String mType = intent.getType();
        if (mType != null) {
            uri.append("type=").append(Uri.encode(mType, "/")).append(';');
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                String mIdentifier = intent.getIdentifier();
                if (mIdentifier != null) {
                    uri.append("identifier=").append(Uri.encode(mIdentifier, "/")).append(';');
                }
            }
        } catch (Throwable tr) {
        }
        int mFlags = intent.getFlags();
        if (mFlags != 0) {
            uri.append("launchFlags=0x").append(Integer.toHexString(mFlags)).append(';');
        }
        String mPackage = intent.getPackage();
        if (mPackage != null && !mPackage.equals(defPackage)) {
            uri.append("package=").append(Uri.encode(mPackage)).append(';');
        }
        ComponentName mComponent = intent.getComponent();
        if (mComponent != null) {
            uri.append("component=").append(Uri.encode(
                    mComponent.flattenToShortString(), "/")).append(';');
        }
        Rect mSourceBounds = intent.getSourceBounds();
        if (mSourceBounds != null) {
            uri.append("sourceBounds=")
                    .append(Uri.encode(mSourceBounds.flattenToString()))
                    .append(';');
        }
        Bundle mExtras = intent.getExtras();
        if (mExtras != null) {
            for (String key : mExtras.keySet()) {
                final Object value = mExtras.get(key);
                uri.append(Uri.encode(key));
                uri.append('=');
                if (value instanceof Object[]) {
                    uri.append(Uri.encode(Arrays.toString((Object[]) value)));
                } else {
                    uri.append(Uri.encode(value.toString()));
                }
                uri.append(';');
            }
        }
    }

    /**
     * 实现类似 JavaScript decodeURIComponent 的功能
     *
     * @param encodedURI 编码过的 URI 字符串
     * @return 解码后的字符串
     */
    public static String decodeURIComponent(String encodedURI) {
        try {
            return URLDecoder.decode(encodedURI, StandardCharsets.UTF_8.name());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to decodeURIComponent " + encodedURI, tr);
            }
            return encodedURI;
        }
    }
}
