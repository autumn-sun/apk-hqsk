package com.phoenix.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class MD5Utils {

    public static String getMD5(String s) throws Throwable {
        StringBuilder sb = new StringBuilder();
        byte[] arr_b = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8));
        for (byte b : arr_b) {
            String s1 = Integer.toHexString(b & 0xFF);
            if (s1.length() == 1) {
                sb.append("0");
            }
            sb.append(s1);
        }
        return sb.toString();
    }
}
