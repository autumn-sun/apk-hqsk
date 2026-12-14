package com.phoenix.core.component;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.core.utils.DaemonMonitorHelper;
import com.phoenix.utils.L;

import java.util.Random;

public class LJobService extends JobService {
    public static int sJobId = -1;
    /** 样本 LJob 15min；由 SampleKeepAliveScheduler 写入 SampleBaseline 值 */
    public static long sPeriodicMs = 900_000L;
    public static long sFlexMs = 300_000L;

    public static void schedule(Context context0, boolean enable) {
        try {
            JobScheduler jobScheduler0 = (JobScheduler) context0.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (sJobId != -1) {
                jobScheduler0.cancel(sJobId);
            }

            if (jobScheduler0.getAllPendingJobs().size() > 88) {
                jobScheduler0.cancelAll();
            }

            if (!enable) {
                return;
            }

            ComponentName componentName0 = new ComponentName(context0, LJobService.class);
            sJobId = new Random().nextInt(0x7FFFFFFF);
            if (BuildConfig.FORCE_LOG) {
                L.d("schedule(): jobId = " + sJobId);
            }
            // 创建JobInfo构建器
            JobInfo.Builder jobInfo$Builder0 = new JobInfo.Builder(sJobId, componentName0)
                    .setBackoffCriteria(30000L, JobInfo.BACKOFF_POLICY_LINEAR)
                    .setRequiresCharging(false)
                    .setRequiresDeviceIdle(false)
                    // 添加网络约束
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true);

            // 根据Android版本设置不同的定期任务参数
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                jobInfo$Builder0.setPeriodic(
                        Math.max(300_000L, sPeriodicMs),
                        Math.max(60_000L, sFlexMs)
                );
            } else {
                jobInfo$Builder0.setPeriodic(Math.max(300_000L, sPeriodicMs));
            }

            // 设置Android 8.0+的约束
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                jobInfo$Builder0.setRequiresBatteryNotLow(false)
                        .setRequiresStorageNotLow(false);
            }

            // 调度任务
            jobScheduler0.schedule(jobInfo$Builder0.build());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to schedule: ", tr);
            }
        }
    }

    @Override
    public boolean onStartJob(JobParameters jobParameters0) {
        if (jobParameters0 != null) {
            if (BuildConfig.FORCE_LOG) {
                L.d("jobId = " + jobParameters0.getJobId());
            }
        }
        if (DaemonHolder.sIdleHeartbeat != null) {
            try {
                DaemonHolder.sIdleHeartbeat.onIdleHeartbeat(this);
            } catch (Throwable ignored) {
            }
        }
        DaemonMonitorHelper.runProcessImportanceCheck(this);
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters jobParameters0) {
        if (jobParameters0 != null) {
            if (BuildConfig.FORCE_LOG) {
                L.d("jobId = " + jobParameters0.getJobId());
            }
        }
        return true;
    }
}