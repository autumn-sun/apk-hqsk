package com.phoenix.utils;

import android.text.TextUtils;

import com.phoenix.core.BuildConfig;

import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public class CommandUtils {

    private static final String COMMAND_SU = "su";
    private static final String COMMAND_SH = "sh";

    public static CmdResult doCommands(String cmd) {
        return doCommands(cmd, false);
    }

    public static CmdResult doCommands(String cmd, boolean isRoot) {
        CmdResult cr = new CmdResult();
        Process proc = null;
        try {
            proc = Runtime.getRuntime().exec(isRoot ? COMMAND_SU : COMMAND_SH);
            DataOutputStream dos = new DataOutputStream(proc.getOutputStream());
            dos.writeBytes(cmd + "\n");
            dos.flush();
            dos.writeBytes("exit\n");
            dos.flush();
            dos.close();
            proc.waitFor();
            InputStream is = proc.getInputStream();
            cr.result = inputToString(is, "utf8").trim();
            is.close();
            InputStream err = proc.getErrorStream();
            cr.error = inputToString(err, "utf8").trim();
            err.close();
            cr.code = proc.exitValue();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Failed to exec commands: " + tr);
            }
        } finally {
            if (proc != null) {
                proc.destroy();
            }
        }
        return cr;
    }

    public static String doCommands2(String cmd) {
        String retval = doCommands2(cmd, false);
        if (BuildConfig.FORCE_LOG) {
            L.d("[+] execute shell: [" + cmd + "] ==> [\n" + retval + "\n]");
        }
        return retval;
    }

    public static String doCommands2(String cmd, boolean isRoot) {
        CmdResult cr = doCommands(cmd, isRoot);
        return TextUtils.isEmpty(cr.error) ? cr.result : cr.error;
    }

    private static String inputToString(InputStream is, String charset2) throws IOException {
        byte[] bytesResult = readFully(is, Integer.MAX_VALUE, false);
        if (charset2 == null) {
            return new String(bytesResult);
        }
        return new String(bytesResult, charset2);
    }

    private static byte[] readFully(InputStream is, int length, boolean readAll) throws IOException {
        byte[] output = {};
        if (length == -1) length = Integer.MAX_VALUE;
        int pos = 0;
        while (pos < length) {
            int bytesToRead;
            if (pos >= output.length) { // Only expand when there's no room
                bytesToRead = Math.min(length - pos, output.length + 1024);
                if (output.length < pos + bytesToRead) {
                    output = Arrays.copyOf(output, pos + bytesToRead);
                }
            } else {
                bytesToRead = output.length - pos;
            }
            int cc = is.read(output, pos, bytesToRead);
            if (cc < 0) {
                if (readAll && length != Integer.MAX_VALUE) {
                    throw new EOFException("Detect premature EOF");
                } else {
                    if (output.length != pos) {
                        output = Arrays.copyOf(output, pos);
                    }
                    break;
                }
            }
            pos += cc;
        }
        return output;
    }

    public static class CmdResult {
        public int code;
        public String result;
        public String error;

        @Override
        public String toString() {
            if (BuildConfig.FORCE_LOG) {
                return "CmdResult{code=" + code + ", result='" + result + '\'' + ", error='" + error + '\'' + '}';
            } else {
                return null;
            }
        }
    }
}
