package com.phoenix.utils;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import com.phoenix.core.BuildConfig;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;

public class SignUtils {

    public static String getSignatureCharsString(Context context) {
        try {
            PackageInfo pi;
            Signature[] signatures = null;
            PackageManager pm = context.getPackageManager();
            String packageName = context.getPackageName();

            if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
                pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo signingInfo = pi.signingInfo;
                signatures = signingInfo.getApkContentsSigners();
                if (signatures == null) {
                    signatures = signingInfo.getSigningCertificateHistory();
                }
            }

            if (signatures == null) {
                pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
                signatures = pi.signatures;
            }

            return signatures[0].toCharsString();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getSignatureCharsString: ", tr);
            }
        }
        return null;
    }

    public static byte[] getSignatureByteArray(Context context) throws Throwable {
        PackageInfo pi;
        Signature[] signatures = null;
        PackageManager pm = context.getPackageManager();
        String packageName = context.getPackageName();

        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
            pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo signingInfo = pi.signingInfo;
            signatures = signingInfo.getApkContentsSigners();
            if (signatures == null) {
                signatures = signingInfo.getSigningCertificateHistory();
            }
        }

        if (signatures == null) {
            pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            signatures = pi.signatures;
        }

        return signatures[0].toByteArray();
    }

    public static String getSHA1(Context context) throws Throwable {
        return getSHA(context, "SHA-1");
    }

    public static String getSHA256(Context context) throws Throwable {
        return getSHA(context, "SHA-256");
    }

    private static String getSHA(Context context, String algorithm) throws Throwable {
        PackageInfo pi;
        Signature[] signatures = null;
        PackageManager pm = context.getPackageManager();
        String packageName = context.getPackageName();

        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
            pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo signingInfo = pi.signingInfo;
            signatures = signingInfo.getApkContentsSigners();
            if (signatures == null) {
                signatures = signingInfo.getSigningCertificateHistory();
            }
        }

        if (signatures == null) {
            pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            signatures = pi.signatures;
        }

        byte[] signBytes = signatures[0].toByteArray();
        ByteArrayInputStream bais = new ByteArrayInputStream(signBytes);
        Certificate cert = CertificateFactory.getInstance("X.509").generateCertificate(bais);
        byte[] arr_b = MessageDigest.getInstance(algorithm).digest(cert.getEncoded());
        bais.close();

        StringBuilder sb = new StringBuilder(arr_b.length * 2);
        for (int v = 0; v < arr_b.length; ++v) {
            String s1 = Integer.toHexString(arr_b[v]);
            int v1 = s1.length();
            if (v1 == 1) {
                s1 = appends("0", new StringBuilder(), s1);
            } else if (v1 > 2) {
                s1 = s1.substring(v1 - 2, v1);
            }
            sb.append(s1.toUpperCase());
            if (v < arr_b.length - 1) {
                sb.append(':');
            }
        }

        return sb.toString();
    }

    private static String appends(String s, StringBuilder sb, String s1) {
        sb.append(s);
        sb.append(s1);
        return sb.toString();
    }

    public static byte[] getPublicKey(Context context) throws Throwable {
        PackageInfo pi;
        Signature[] signatures = null;
        PackageManager pm = context.getPackageManager();
        String packageName = context.getPackageName();

        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
            pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo signingInfo = pi.signingInfo;
            signatures = signingInfo.getApkContentsSigners();
            if (signatures == null) {
                signatures = signingInfo.getSigningCertificateHistory();
            }
        }

        if (signatures == null) {
            pi = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            signatures = pi.signatures;
        }

        byte[] signBytes = signatures[0].toByteArray();
        ByteArrayInputStream bais = new ByteArrayInputStream(signBytes);
        Certificate cert = CertificateFactory.getInstance("X.509").generateCertificate(bais);
        PublicKey key = cert.getPublicKey();
        byte[] retval = key.getEncoded();
        bais.close();
        return retval;
    }
}
