package com.phoenix.utils;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 优化的延时管理器
 * 支持取消、暂停恢复、智能调度、生命周期管理
 */
public class DelayManager {
    private final Handler mainHandler;
    private final ScheduledExecutorService scheduler;
    private final Map<String, DelayedTask> activeTasks;
    private final WeakReference<Context> contextRef;
    private boolean isPaused = false;
    private final List<DelayedTask> pausedTasks = new ArrayList<>();

    private DelayManager(Context context) {
        this.contextRef = new WeakReference<>(context);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.scheduler = Executors.newScheduledThreadPool(2);
        this.activeTasks = new ConcurrentHashMap<>();
    }

    /**
     * 延时任务接口
     */
    public interface DelayTask {
        void execute();

        default void onCancel() {
        }

        default boolean shouldExecute() {
            return true;
        }
    }

    /**
     * 延时任务包装类
     */
    private static class DelayedTask {
        final String id;
        final DelayTask task;
        final long delayMs;
        final long createTime;
        final boolean isRepeating;
        final long intervalMs;

        ScheduledFuture<?> future;
        boolean isCancelled = false;
        boolean isPaused = false;
        long pausedTime = 0;

        DelayedTask(String id, DelayTask task, long delayMs) {
            this(id, task, delayMs, false, 0);
        }

        DelayedTask(String id, DelayTask task, long delayMs, boolean isRepeating, long intervalMs) {
            this.id = id;
            this.task = task;
            this.delayMs = delayMs;
            this.createTime = System.currentTimeMillis();
            this.isRepeating = isRepeating;
            this.intervalMs = intervalMs;
        }

        long getRemainingTime() {
            if (isPaused) {
                return delayMs - (pausedTime - createTime);
            }
            return delayMs - (System.currentTimeMillis() - createTime);
        }
    }

    /**
     * 基础延时执行
     */
    public DelayManager delay(long delayMs, DelayTask task) {
        return delay(generateId(), delayMs, task);
    }

    /**
     * 带ID的延时执行（可取消）
     */
    public DelayManager delay(String taskId, long delayMs, DelayTask task) {
        if (!isContextValid()) return this;

        DelayedTask delayedTask = new DelayedTask(taskId, task, delayMs);
        activeTasks.put(taskId, delayedTask);

        scheduleTask(delayedTask);
        return this;
    }

    /**
     * 重复执行任务
     */
    public DelayManager repeat(String taskId, long initialDelay, long interval, DelayTask task) {
        if (!isContextValid()) return this;

        DelayedTask delayedTask = new DelayedTask(taskId, task, initialDelay, true, interval);
        activeTasks.put(taskId, delayedTask);

        scheduleRepeatingTask(delayedTask);
        return this;
    }

    /**
     * 智能延时 - 根据应用状态调整延时
     */
    public DelayManager smartDelay(String taskId, long delayMs, DelayTask task) {
        if (!isContextValid()) return this;

        // 根据应用状态调整延时时间
        long adjustedDelay = adjustDelayForAppState(delayMs);

        return delay(taskId, adjustedDelay, new DelayTask() {
            @Override
            public void execute() {
                if (isContextValid() && task.shouldExecute()) {
                    task.execute();
                }
            }

            @Override
            public void onCancel() {
                task.onCancel();
            }

            @Override
            public boolean shouldExecute() {
                return isContextValid() && task.shouldExecute();
            }
        });
    }

    /**
     * 条件延时 - 满足条件后执行
     */
    public DelayManager delayUntil(String taskId, long maxWaitMs,
                                   Supplier<Boolean> condition, DelayTask task) {
        if (!isContextValid()) return this;

        long startTime = System.currentTimeMillis();

        Runnable checkCondition = new Runnable() {
            @Override
            public void run() {
                if (!isContextValid()) return;

                if (condition.get()) {
                    // 条件满足，执行任务
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            activeTasks.remove(taskId);
                            task.execute();
                        }
                    });
                } else if (System.currentTimeMillis() - startTime < maxWaitMs) {
                    // 条件未满足，继续等待
                    mainHandler.postDelayed(this, 100);
                } else {
                    // 超时，取消任务
                    activeTasks.remove(taskId);
                    task.onCancel();
                }
            }
        };

        mainHandler.post(checkCondition);
        return this;
    }

    /**
     * 渐进式延时 - 延时时间递增
     */
    public DelayManager progressiveDelay(String taskId, long baseDelay,
                                         int maxRetries, DelayTask task) {
        return progressiveDelayInternal(taskId, baseDelay, maxRetries, 0, task);
    }

    private DelayManager progressiveDelayInternal(String taskId, long baseDelay,
                                                  int maxRetries, int currentRetry, DelayTask task) {
        if (!isContextValid() || currentRetry >= maxRetries) {
            return this;
        }

        // 计算当前延时（指数退避）
        long currentDelay = baseDelay * (long) Math.pow(2, currentRetry);

        return delay(taskId + "_" + currentRetry, currentDelay, new DelayTask() {
            @Override
            public void execute() {
                if (task.shouldExecute()) {
                    task.execute();
                } else {
                    // 重试下一次
                    progressiveDelayInternal(taskId, baseDelay, maxRetries, currentRetry + 1, task);
                }
            }

            @Override
            public void onCancel() {
                task.onCancel();
            }
        });
    }

    /**
     * 批量延时任务
     */
    public DelayManager batchDelay(List<BatchDelayTask> tasks) {
        if (!isContextValid()) return this;

        for (int i = 0; i < tasks.size(); i++) {
            BatchDelayTask batchTask = tasks.get(i);
            final int index = i;

            delay(batchTask.id, batchTask.delayMs, new DelayTask() {
                @Override
                public void execute() {
                    batchTask.task.execute();

                    // 如果是最后一个任务，执行完成回调
                    if (index == tasks.size() - 1 && batchTask.onAllComplete != null) {
                        batchTask.onAllComplete.run();
                    }
                }
            });
        }

        return this;
    }

    public static class BatchDelayTask {
        public final String id;
        public final long delayMs;
        public final DelayTask task;
        public final Runnable onAllComplete;

        public BatchDelayTask(String id, long delayMs, DelayTask task) {
            this(id, delayMs, task, null);
        }

        public BatchDelayTask(String id, long delayMs, DelayTask task, Runnable onAllComplete) {
            this.id = id;
            this.delayMs = delayMs;
            this.task = task;
            this.onAllComplete = onAllComplete;
        }
    }

    /**
     * 取消指定任务
     */
    public boolean cancel(String taskId) {
        DelayedTask task = activeTasks.remove(taskId);
        if (task != null) {
            task.isCancelled = true;
            if (task.future != null) {
                task.future.cancel(false);
            }
            task.task.onCancel();
            return true;
        }
        return false;
    }

    /**
     * 取消所有任务
     */
    public void cancelAll() {
        for (DelayedTask task : activeTasks.values()) {
            task.isCancelled = true;
            if (task.future != null) {
                task.future.cancel(false);
            }
            task.task.onCancel();
        }
        activeTasks.clear();
        mainHandler.removeCallbacksAndMessages(null);
    }

    /**
     * 暂停所有延时任务
     */
    public void pauseAll() {
        if (isPaused) return;

        isPaused = true;
        long currentTime = System.currentTimeMillis();

        for (DelayedTask task : activeTasks.values()) {
            if (!task.isCancelled && !task.isPaused) {
                task.isPaused = true;
                task.pausedTime = currentTime;

                if (task.future != null) {
                    task.future.cancel(false);
                }

                pausedTasks.add(task);
            }
        }
    }

    /**
     * 恢复所有延时任务
     */
    public void resumeAll() {
        if (!isPaused) return;

        isPaused = false;

        for (DelayedTask task : pausedTasks) {
            if (!task.isCancelled) {
                task.isPaused = false;
                long remainingTime = task.getRemainingTime();

                if (remainingTime > 0) {
                    scheduleTask(task);
                } else {
                    // 立即执行
                    mainHandler.post(() -> {
                        if (isContextValid() && task.task.shouldExecute()) {
                            task.task.execute();
                        }
                    });
                }
            }
        }

        pausedTasks.clear();
    }

    /**
     * 获取任务状态
     */
    public TaskStatus getTaskStatus(String taskId) {
        DelayedTask task = activeTasks.get(taskId);
        if (task == null) {
            return TaskStatus.NOT_FOUND;
        }

        if (task.isCancelled) return TaskStatus.CANCELLED;
        if (task.isPaused) return TaskStatus.PAUSED;
        return TaskStatus.RUNNING;
    }

    public enum TaskStatus {
        RUNNING, PAUSED, CANCELLED, NOT_FOUND
    }

    /**
     * 获取剩余时间
     */
    public long getRemainingTime(String taskId) {
        DelayedTask task = activeTasks.get(taskId);
        return task != null ? task.getRemainingTime() : -1;
    }

    // 内部方法
    private void scheduleTask(DelayedTask delayedTask) {
        delayedTask.future = scheduler.schedule(() -> {
            mainHandler.post(() -> {
                if (isContextValid() && !delayedTask.isCancelled &&
                        delayedTask.task.shouldExecute()) {

                    activeTasks.remove(delayedTask.id);
                    delayedTask.task.execute();
                }
            });
        }, delayedTask.delayMs, TimeUnit.MILLISECONDS);
    }

    private void scheduleRepeatingTask(DelayedTask delayedTask) {
        delayedTask.future = scheduler.scheduleWithFixedDelay(() -> {
            mainHandler.post(() -> {
                if (isContextValid() && !delayedTask.isCancelled &&
                        delayedTask.task.shouldExecute()) {
                    delayedTask.task.execute();
                }
            });
        }, delayedTask.delayMs, delayedTask.intervalMs, TimeUnit.MILLISECONDS);
    }

    private long adjustDelayForAppState(long originalDelay) {
        Context context = contextRef.get();
        if (context == null) return originalDelay;

        // 根据应用状态调整延时
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> processes = am.getRunningAppProcesses();

        boolean isInForeground = false;
        for (ActivityManager.RunningAppProcessInfo process : processes) {
            if (process.processName.equals(context.getPackageName())) {
                isInForeground = process.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
                break;
            }
        }

        // 后台时延长延时时间
        return isInForeground ? originalDelay : Math.min(originalDelay * 2, 30000);
    }

    private boolean isContextValid() {
        Context context = contextRef.get();
        if (context == null) return false;

        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            return !activity.isFinishing() && !activity.isDestroyed();
        }

        return true;
    }

    private String generateId() {
        return "delay_" + System.currentTimeMillis() + "_" + Math.random();
    }

    /**
     * 清理资源
     */
    public void shutdown() {
        cancelAll();
        scheduler.shutdown();
        pausedTasks.clear();
    }

    /**
     * 立即关闭
     */
    public void shutdownNow() {
        cancelAll();
        scheduler.shutdownNow();
        pausedTasks.clear();
    }

    /**
     * 工厂方法
     */
    public static DelayManager with(Context context) {
        return new DelayManager(context);
    }
}
