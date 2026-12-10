package gc.cp.jsj.oaid;

import android.content.Context;
import android.os.Build;
import android.os.Looper;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.logging.OperationTimer;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One process request; business completion and its timeout never wait for the UI looper. */
public final class HonorOaidClient {
    private static final long TIMEOUT_MS = 10000;
    public interface Callback { void onResult(OaidResult result); }
    interface Source { void fetch(Context context, Consumer<OaidResult> receiver); }

    private final Source source;
    private final long timeoutMillis;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "oaid-request"); thread.setDaemon(true); return thread;
    });
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "oaid-timeout"); thread.setDaemon(true); return thread;
    });
    private ScheduledFuture<?> timeout;
    private Callback callback;
    private boolean started, finished;
    private long startedAt;

    public HonorOaidClient() { this(new HonorOaidSource(), TIMEOUT_MS); }
    HonorOaidClient(Source source, long timeoutMillis) { this.source = source; this.timeoutMillis = timeoutMillis; }

    public synchronized void fetch(Context context, Callback callback) {
        if (started || finished) return;
        started = true; startedAt = OperationTimer.now(); this.callback = callback;
        AppLog.d(AppLog.Category.OAID, "startup.oaid.fetch.start", "thread=" + Thread.currentThread().getName());
        Context appContext = new OaidServiceContext(context);
        timeout = timer.schedule(() -> finish(OaidResult.failure("获取 OAID 超时（"
                + timeoutMillis / 1000 + " 秒），厂商服务未及时返回。请确认设备支持 OAID，且荣耀系统服务可用。")),
                timeoutMillis, TimeUnit.MILLISECONDS);
        worker.execute(() -> {
            OperationTimer.queue(AppLog.Category.OAID, "startup.oaid.worker.queue", startedAt);
            synchronized (this) { if (finished) return; }
            if (!"HONOR".equalsIgnoreCase(Build.BRAND) && !"HONOR".equalsIgnoreCase(Build.MANUFACTURER)) {
                deliver(OaidResult.failure("当前仅测试荣耀设备。当前品牌：" + Build.BRAND + "，厂商：" + Build.MANUFACTURER + "。"));
                return;
            }
            try { source.fetch(appContext, this::deliver); }
            catch (Exception | LinkageError error) { deliver(OaidResult.fromError(error)); }
        });
    }

    private void deliver(OaidResult result) {
        synchronized (this) { if (finished) return; }
        AppLog.d(AppLog.Category.OAID, "startup.oaid.provider.return",
                "elapsedMs=" + ((OperationTimer.now() - startedAt) / 1_000_000d) + " success=" + result.successful
                        + " thread=" + Thread.currentThread().getName());
        // A legacy provider may call us on UI; publish its result on the business worker instead.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try { worker.execute(() -> finish(result)); }
            catch (RejectedExecutionException ignored) { /* Already cancelled or completed. */ }
        } else finish(result);
    }

    private void finish(OaidResult result) {
        Callback receiver;
        synchronized (this) {
            if (finished) return;
            finished = true; receiver = callback; callback = null;
            if (timeout != null) timeout.cancel(false);
        }
        timer.shutdown(); worker.shutdown();
        AppLog.d(AppLog.Category.OAID, "startup.oaid.fetch.finish",
                "elapsedMs=" + ((OperationTimer.now() - startedAt) / 1_000_000d) + " success=" + result.successful
                        + " thread=" + Thread.currentThread().getName());
        if (receiver != null) receiver.onResult(result);
    }

    public synchronized void cancel() {
        finished = true; callback = null;
        if (timeout != null) timeout.cancel(false);
        timer.shutdownNow(); worker.shutdownNow();
    }
}
