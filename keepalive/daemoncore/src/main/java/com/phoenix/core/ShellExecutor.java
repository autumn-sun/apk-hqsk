package com.phoenix.core;

import com.phoenix.utils.L;

import java.io.File;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Map;

public class ShellExecutor {

    public static void execute(File envFile, Map<String, String> map, String[] argv) {
        if (BuildConfig.FORCE_LOG) {
            L.v("[$] : " + Arrays.toString(argv));
        }
        try {
            ProcessBuilder builder = new ProcessBuilder(new String[0]);
            String envPath = System.getenv("PATH");
            if (envPath != null) {
                String[] split = envPath.split(":");
                int length = split.length;
                int i = 0;
                while (true) {
                    if (i >= length) {
                        break;
                    }
                    File f = new File(split[i], "sh");
                    if (f != null && f.exists()) {
                        builder.command(new String[]{f.getPath()}).redirectErrorStream(true);
                        break;
                    }
                    ++i;
                }
            }
            builder.directory(envFile);
            Map<String, String> env = builder.environment();
            Map<String, String> sysEnv = System.getenv();
            env.putAll(sysEnv);
            if (map != null) {
                env.putAll(map);
            }

            Process proc = builder.start();
            OutputStream os = proc.getOutputStream();
            try {
                for (String cmd : argv) {
                    byte[] arr_b;

                    if (cmd.endsWith("\n")) {
                        arr_b = cmd.getBytes("utf-8");
                    } else {
                        arr_b = (cmd + "\n").getBytes("utf-8");
                    }

                    os.write(arr_b);
                    os.flush();
                }

                byte[] arr_b = "exit 156\n".getBytes("utf-8");
                os.write(arr_b);
                os.flush();
                proc.waitFor();
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to write: ", tr);
                } else {
                    tr.printStackTrace();
                }
            } finally {
                if (os != null) {
                    os.close();
                }
                if (proc != null) {
                    proc.destroy();
                }
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to execute: ", tr);
            } else {
                tr.printStackTrace();
            }
        }
    }
}
