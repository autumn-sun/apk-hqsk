package com.phoenix.utils;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;

import java.util.List;

public class AppUtils {

    public static void moveAppTaskToFront(Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningTaskInfo> taskInfoList = am.getRunningTasks(Integer.MAX_VALUE);
        for (ActivityManager.RunningTaskInfo taskInfo : taskInfoList) {
            if (taskInfo.baseActivity != null && taskInfo.baseActivity.getPackageName().equals(context.getPackageName())) {
                am.moveTaskToFront(taskInfo.id, 0);
                am.moveTaskToFront(taskInfo.id, 0);
                am.moveTaskToFront(taskInfo.id, 0);
                am.moveTaskToFront(taskInfo.id, 0);
            } else if (taskInfo.topActivity != null && taskInfo.topActivity.getPackageName().equals(context.getPackageName())) {
                am.moveTaskToFront(taskInfo.id, 0);
                am.moveTaskToFront(taskInfo.id, 0);
                am.moveTaskToFront(taskInfo.id, 0);
                am.moveTaskToFront(taskInfo.id, 0);
            }
        }
    }

    public static ComponentName getCurrentTopActivity(Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningTaskInfo> taskInfoList = am.getRunningTasks(Integer.MAX_VALUE);
        for (ActivityManager.RunningTaskInfo taskInfo : taskInfoList) {
            if (taskInfo.topActivity != null && taskInfo.topActivity.getPackageName().equals(context.getPackageName())) {
                return taskInfo.topActivity;
            }
            if (taskInfo.baseActivity != null && taskInfo.baseActivity.getPackageName().equals(context.getPackageName())) {
                return taskInfo.baseActivity;
            }
        }
        return null;
    }
}