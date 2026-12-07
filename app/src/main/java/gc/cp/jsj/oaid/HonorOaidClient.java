package gc.cp.jsj.oaid;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.github.gzuliyujiang.oaid.DeviceID;
import com.github.gzuliyujiang.oaid.IGetter;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One asynchronous manufacturer request; completion and cancellation run on the main thread. */
public final class HonorOaidClient {
    private static final long TIMEOUT_MS = 10000;

    public interface Callback {
        void onResult(OaidResult result);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable timeout = () -> finish(OaidResult.failure(
            "获取 OAID 超时（10 秒），厂商服务未及时返回。请确认设备支持 OAID，且荣耀系统服务可用。"));
    private Callback callback;
    private boolean started;
    private boolean finished;

    public void fetch(Context context, Callback callback) {
        if (started || finished) return;
        started = true;
        this.callback = callback;
        if (!"HONOR".equalsIgnoreCase(Build.BRAND)
                && !"HONOR".equalsIgnoreCase(Build.MANUFACTURER)) {
            deliver(OaidResult.failure("当前仅测试荣耀设备。当前品牌：" + Build.BRAND
                    + "，厂商：" + Build.MANUFACTURER + "。"));
            return;
        }
        Context appContext = context.getApplicationContext();
        main.postDelayed(timeout, TIMEOUT_MS);
        worker.execute(() -> {
            try {
                // No register()/getClientId(): do not collect fallback IDs or use GMS advertising IDs.
                // The library handles new Honor and older Honor devices backed by Huawei services.
                DeviceID.getByManufacturer(appContext, new IGetter() {
                    @Override
                    public void onOAIDGetComplete(String result) {
                        deliver(OaidResult.fromIdentifier(result));
                    }

                    @Override
                    public void onOAIDGetError(Exception error) {
                        deliver(OaidResult.fromError(error));
                    }
                });
            } catch (Exception | LinkageError error) {
                deliver(OaidResult.fromError(error));
            } finally {
                worker.shutdown();
            }
        });
    }

    private void deliver(OaidResult result) {
        main.post(() -> finish(result));
    }

    private void finish(OaidResult result) {
        if (finished) return;
        finished = true;
        main.removeCallbacks(timeout);
        worker.shutdown();
        Callback receiver = callback;
        callback = null;
        if (receiver != null) receiver.onResult(result);
    }

    public void cancel() {
        finished = true;
        callback = null;
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
    }
}
