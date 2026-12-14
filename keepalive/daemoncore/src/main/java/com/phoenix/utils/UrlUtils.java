package com.phoenix.utils;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;

public class UrlUtils {

    private static final String ENCODING = "UTF-8";

    /**
     * URLEncoder编码
     */
    public static String toURLEncoded(String paramString) {
        if (StringUtils.isEmpty(paramString)) {
            return null;
        }
        try {
            return URLEncoder.encode(paramString, ENCODING);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * URLDecoder解码
     */
    public static String toURLDecoded(String paramString) {
        if (StringUtils.isEmpty(paramString)) {
            return null;
        }
        try {
            return URLDecoder.decode(paramString, ENCODING);
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }
        return null;
    }
}