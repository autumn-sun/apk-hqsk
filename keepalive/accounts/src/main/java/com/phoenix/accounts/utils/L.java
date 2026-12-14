package com.phoenix.accounts.utils;

import static android.util.Log.DEBUG;
import static android.util.Log.ERROR;
import static android.util.Log.INFO;
import static android.util.Log.VERBOSE;
import static android.util.Log.WARN;

import android.annotation.SuppressLint;
import android.os.Environment;
import android.text.TextUtils;
import android.util.Log;

import com.phoenix.accounts.BuildConfig;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;


public class L {

    // Use random DEFAULT_TAG — never ship literal "phoenix" in logcat tags.
    public static final String TAG = BuildConfig.DEFAULT_TAG;

    private static boolean isLoggable(int level) {
        return BuildConfig.FORCE_LOG && Log.isLoggable(TAG, level);
    }

    @SuppressLint("LogTagMismatch")
    public static void v(String message) {
        if (isLoggable(VERBOSE)) {
            String extraString = getMethodNameAndLineNumber();
            Log.v(TAG, extraString + message, null);
        }
    }

    @SuppressLint("LogTagMismatch")
    public static void d(String message) {
        if (isLoggable(DEBUG)) {
            String extraString = getMethodNameAndLineNumber();
            Log.d(TAG, extraString + message, null);
        }
    }

    @SuppressLint("LogTagMismatch")
    public static void i(String message) {
        if (isLoggable(INFO)) {
            String extraString = getMethodNameAndLineNumber();
            Log.i(TAG, extraString + message);
        }
    }

    @SuppressLint("LogTagMismatch")
    public static void w(String message) {
        if (isLoggable(WARN)) {
            String extraString = getMethodNameAndLineNumber();
            Log.w(TAG, extraString + message);
        }
    }

    @SuppressLint("LogTagMismatch")
    public static void e(String message) {
        if (isLoggable(ERROR)) {
            String extraString = getMethodNameAndLineNumber();
            Log.e(TAG, extraString + message);
        }
    }

    @SuppressLint("LogTagMismatch")
    public static void e(String message, Throwable e) {
        if (isLoggable(ERROR)) {
            String extraString = getMethodNameAndLineNumber();
            Log.e(TAG, extraString + message, e);
        }
    }

    @SuppressLint("LogTagMismatch")
    public static void logs(Object... source) {
        if (isLoggable(DEBUG)) {
            String extraString = getMethodNameAndLineNumber();
            Log.d(TAG, extraString + processBody(source), null);
        }
    }

    private static String processBody(Object... objArr) {
        String str = null;
        if (objArr != null) {
            if (objArr.length == 1 && objArr[0] != null) {
                str = objArr[0].toString();
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append(System.getProperty("line.separator"))
                        .append(getSplitter(87));
                for (int i = 0; i < objArr.length; i++) {
                    sb.append(System.getProperty("line.separator"))
                            .append("args")
                            .append("[")
                            .append(i)
                            .append("]")
                            .append(":= ")
                            .append(objArr[i]);
                }
                sb.append(System.getProperty("line.separator"))
                        .append(getSplitter(87));
                str = sb.toString();
            }
        }
        return TextUtils.isEmpty(str) ? "(no content)" : str;
    }

    private static String getSplitter(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append("-");
        }
        return sb.toString();
    }

    @SuppressLint("DefaultLocale")
    private static String getMethodNameAndLineNumber() {
        StackTraceElement[] stacks = Thread.currentThread().getStackTrace();
        int stackIndex = 4;
        if (stacks == null) {
            stacks = new Throwable().fillInStackTrace().getStackTrace();
            stackIndex = 2;
        }
        StackTraceElement element = stacks[stackIndex];
        if (element != null) {
            String className = element.getClassName();
            String methodName = element.getMethodName();
            int lineNumber = element.getLineNumber();
            return String.format("%s.%s : %d ---> ", className.substring(className.lastIndexOf(".") + 1), methodName, lineNumber);
        }
        return null;
    }

    public static void recordOperation(String operation) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINESE);
        String time = sdf.format(new Date(System.currentTimeMillis())) + " : ";
        try {
            File external = Environment.getExternalStorageDirectory();
            String dir = external.getAbsoluteFile() + File.separator + "phoenix/log";
            File dirFile = new File(dir);
            if (!dirFile.exists()) {
                dirFile.mkdirs();
            }
            if (external != null) {
                FileWriter fp = new FileWriter(dir + File.separator + "log.txt", true);
                fp.write(time + operation + "\n");
                fp.close();
            }
        } catch (Exception e) {
            e("error : " + e);
        }
    }
}