package com.phoenix.utils;

import java.nio.charset.StandardCharsets;
import java.security.spec.AlgorithmParameterSpec;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class AESUtils {

    public static byte[] encrypt(byte[] bytes, byte[] key, byte[] iv) throws Throwable {
        SecretKeySpec sks = new SecretKeySpec(key, "AES");
        AlgorithmParameterSpec ips = new IvParameterSpec(iv);
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, sks, ips);
        return c.doFinal(bytes);
    }

    public static String encryptToString(byte[] bytes, byte[] key, byte[] iv) throws Throwable {
        return parseByte2HexStr(encrypt(bytes, key, iv));
    }

    public static byte[] encrypt(String plainText, byte[] key, byte[] iv) throws Throwable {
        return encrypt(plainText.getBytes(StandardCharsets.UTF_8), key, iv);
    }

    public static String encryptToString(String plainText, byte[] key, byte[] iv) throws Throwable {
        return encryptToString(plainText.getBytes(StandardCharsets.UTF_8), key, iv);
    }

    public static byte[] decrypt(byte[] bytes, byte[] key, byte[] iv) throws Throwable {
        SecretKeySpec sks = new SecretKeySpec(key, "AES");
        AlgorithmParameterSpec ips = new IvParameterSpec(iv);
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.DECRYPT_MODE, sks, ips);
        return c.doFinal(bytes);
    }

    public static String decryptToString(byte[] bytes, byte[] key, byte[] iv) throws Throwable {
        return new String(decrypt(bytes, key, iv), StandardCharsets.UTF_8);
    }

    public static byte[] decrypt(String cipherText, byte[] key, byte[] iv) throws Throwable {
        return decrypt(parseHexStr2Byte(cipherText), key, iv);
    }

    public static String decryptToString(String cipherText, byte[] key, byte[] iv) throws Throwable {
        return new String(decrypt(cipherText, key, iv), StandardCharsets.UTF_8);
    }

    public static String parseByte2HexStr(byte buf[]) {
        if (buf == null || buf.length <= 0) {
            return null;
        }
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < buf.length; i++) {
            String hex = Integer.toHexString(buf[i] & 0xFF);
            if (hex.length() == 1) {
                hex = '0' + hex;
            }
            sb.append(hex.toUpperCase());
        }
        return sb.toString();
    }

    public static byte[] parseHexStr2Byte(String hexString) {
        char[] hex = hexString.toCharArray();
        int length = hex.length / 2;
        byte[] rawData = new byte[length];
        for (int i = 0; i < length; i++) {
            int high = Character.digit(hex[i * 2], 16);
            int low = Character.digit(hex[i * 2 + 1], 16);
            int value = (high << 4) | low;
            if (value > 127) {
                value -= 256;
            }
            rawData[i] = (byte) value;
        }
        return rawData;
    }
}