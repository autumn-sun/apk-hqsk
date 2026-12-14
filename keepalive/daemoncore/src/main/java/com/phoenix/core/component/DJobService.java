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
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.utils.L;

import java.util.Random;

public class DJobService extends JobService {
    public static int sJobId = -1;
    public static long sMinimumLatency = 120_000L;
    public static long sOverrideDeadline = 180_000L;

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

            ComponentName componentName0 = new ComponentName(context0, DJobService.class);
            sJobId = new Random().nextInt(0x7FFFFFFF);
            if (BuildConfig.FORCE_LOG) {
                L.d("schedule(): jobId = " + sJobId);
            }
            JobInfo.Builder jobInfo$Builder0 = new JobInfo.Builder(sJobId, componentName0)
                    .setBackoffCriteria(30000L, JobInfo.BACKOFF_POLICY_LINEAR)
                    .setRequiresCharging(false)
                    .setRequiresDeviceIdle(false)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true);

            long minLatency = Math.max(60000, sMinimumLatency);
            long deadline = Math.max(minLatency * 5, 300000);

            // expedited job 不能带 time delay（setMinimumLatency/setOverrideDeadline），否则
            // JobInfo.enforceValidity 抛 IllegalArgumentException。二者互斥，按能力二选一：
            // 仅当 app target34+ 且运行在 A14+ 设备时才用 expedited（无延迟）；
            // 其余一切情况（含 target30 任何设备、A13- 设备）沿用延迟心跳，行为与改动前一致。
            boolean useExpedited = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    && context0.getApplicationInfo().targetSdkVersion >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE;

            if (useExpedited) {
                jobInfo$Builder0.setExpedited(true);
            } else {
                jobInfo$Builder0.setMinimumLatency(minLatency)
                        .setOverrideDeadline(deadline);
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                jobInfo$Builder0.setRequiresBatteryNotLow(false)
                        .setRequiresStorageNotLow(false);
            }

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
        ServiceUtils.fireService(this, 0L);
        schedule(this, true);
        if (jobParameters0 != null) {
            jobFinished(jobParameters0, true);
        }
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
