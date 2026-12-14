package com.phoenix.utils;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.lang.ref.WeakReference;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 优雅的异步任务执行器，替代AsyncTask
 * 支持生命周期管理、错误处理、进度回调
 */
public class TaskExecutor {
    private final ScheduledExecutorService executor;
    private final Handler mainHandler;
    private final WeakReference<Context> contextRef;

    public TaskExecutor(Context context) {
        this.contextRef = new WeakReference<>(context);
        this.executor = Executors.newScheduledThreadPool(10);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    /**
     * 任务接口定义
     */
    public interface Task<T> {
        void onPreExecute();

        T doInBackground();

        void onProgressUpdate(Object... progress);

        void onPostExecute(T result);

        void onError(Exception e);
    }

    /**
     * 简化的任务接口
     */
    public interface SimpleTask<T> {
        T doInBackground() throws Exception;

        void onSuccess(T result);

        default void onError(Exception e) {
            L.e("Task failed", e);
        }
    }

    /**
     * 执行完整任务
     */
    public <T> TaskExecutor execute(Task<T> task) {
        if (!isContextValid()) return this;

        // 主线程执行预处理
        mainHandler.post(task::onPreExecute);

        // 后台执行任务
        executor.execute(() -> {
            try {
                T result = task.doInBackground();

                // 回到主线程执行结果处理
                if (isContextValid()) {
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            task.onPostExecute(result);
                        }
                    });
                }
            } catch (Exception e) {
                if (isContextValid()) {
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            task.onError(e);
                        }
                    });
                }
            }
        });

        return this;
    }

    /**
     * 执行简化任务
     */
    public <T> TaskExecutor execute(SimpleTask<T> task, long delayMs) {
        if (!isContextValid()) return this;

        executor.schedule(() -> {
            try {
                T result = task.doInBackground();

                if (isContextValid()) {
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            task.onSuccess(result);
                        }
                    });
                }
            } catch (Exception e) {
                if (isContextValid()) {
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            task.onError(e);
                        }
                    });
                }
            }
        }, delayMs, TimeUnit.MILLISECONDS);

        return this;
    }

    /**
     * 带进度更新的任务执行
     */
    public <T> TaskExecutor executeWithProgress(ProgressTask<T> task) {
        if (!isContextValid()) return this;

        mainHandler.post(task::onPreExecute);

        executor.execute(() -> {
            try {
                T result = task.doInBackground(progress -> {
                    if (isContextValid()) {
                        mainHandler.post(() -> {
                            if (isContextValid()) {
                                task.onProgressUpdate(progress);
                            }
                        });
                    }
                });

                if (isContextValid()) {
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            task.onPostExecute(result);
                        }
                    });
                }
            } catch (Exception e) {
                if (isContextValid()) {
                    mainHandler.post(() -> {
                        if (isContextValid()) {
                            task.onError(e);
                        }
                    });
                }
            }
        });

        return this;
    }

    /**
     * 进度任务接口
     */
    public interface ProgressTask<T> {
        void onPreExecute();

        T doInBackground(ProgressCallback callback) throws Exception;

        void onProgressUpdate(Object progress);

        void onPostExecute(T result);

        void onError(Exception e);
    }

    /**
     * 进度回调接口
     */
    public interface ProgressCallback {
        void updateProgress(Object progress);
    }

    /**
     * 检查Context是否有效
     */
    private boolean isContextValid() {
        Context context = contextRef.get();
        if (context == null) return false;

        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            return !activity.isFinishing() && !activity.isDestroyed();
        }

        return true;
    }

    /**
     * 延迟执行任务
     */
    public TaskExecutor delay(long delayMillis, Runnable task) {
        if (!isContextValid()) return this;

        mainHandler.postDelayed(() -> {
            if (isContextValid()) {
                task.run();
            }
        }, delayMillis);

        return this;
    }

    /**
     * 取消所有任务
     */
    public void shutdown() {
        if (!executor.isShutdown()) {
            executor.shutdown();
        }
        mainHandler.removeCallbacksAndMessages(null);
    }

    /**
     * 立即关闭
     */
    public void shutdownNow() {
        executor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);
    }

    /**
     * 创建单例实例的工厂方法
     */
    public static TaskExecutor with(Context context) {
        return new TaskExecutor(context);
    }
}
