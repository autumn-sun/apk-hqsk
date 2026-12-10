package gc.cp.jsj.oaid;

import android.app.Application;
import android.content.*;
import android.os.*;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Real Honor 1.0.2.301 SDK, with only the remote service replaced. Main looper stays paused. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class OaidServiceContextTest {
    private ExecutorService requestWorker;
    private gc.cp.jsj.testing.HonorServiceContext base;

    @Before public void setup() {
        Context app = RuntimeEnvironment.getApplication(); base = new gc.cp.jsj.testing.HonorServiceContext(app); requestWorker = Executors.newSingleThreadExecutor();
    }
    @After public void close() { requestWorker.shutdownNow(); }
    private Object getInfo(Context context) throws Exception {
        return Class.forName("com.hihonor.ads.identifier.AdvertisingIdClient")
                .getMethod("getAdvertisingIdInfo", Context.class).invoke(null, context);
    }
    @Test public void originalSdkReturnsNullWhenMainCannotDispatchServiceConnectionWithinTwoSeconds() throws Exception {
        Object result = requestWorker.submit(() -> getInfo(base)).get(3, TimeUnit.SECONDS);
        assertNull(result); assertEquals(1, base.legacyBindings); assertEquals(1, base.unbinds);
    }
    @Test public void executorBindingLetsRealSdkFinishEvenWhileMainThreadIsUnavailable() throws Exception {
        OaidServiceContext context = new OaidServiceContext(base);
        Object result = requestWorker.submit(() -> getInfo(context)).get(1, TimeUnit.SECONDS);
        assertNotNull(result); assertEquals("test-oaid", result.getClass().getField("id").get(result));
        assertEquals(1, base.modernBindings); assertEquals(0, base.legacyBindings); assertEquals(1, base.unbinds);
        assertSame(context, context.getApplicationContext());
    }
    @Test @Config(sdk = 28) public void oldAndroidUsesTheSupportedLegacyApi() {
        new OaidServiceContext(base).bindService(new Intent("test"), new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {}
            @Override public void onServiceDisconnected(ComponentName name) {}
        }, Context.BIND_AUTO_CREATE);
        assertEquals(1, base.legacyBindings); assertEquals(0, base.modernBindings);
    }
    @Test public void officialResultIsDeliveredToBusinessWithoutDispatchingMain() throws Exception {
        org.robolectric.shadows.ShadowBuild.setBrand("HONOR");
        org.robolectric.shadows.ShadowBuild.setManufacturer("HONOR");
        CompletableFuture<OaidResult> result = new CompletableFuture<>();
        HonorOaidClient client = new HonorOaidClient();
        try {
            client.fetch(base, result::complete);
            assertTrue(result.get(1, TimeUnit.SECONDS).successful);
            assertEquals("test-oaid", result.get().detail);
            assertEquals(1, base.modernBindings); assertEquals(0, base.legacyBindings);
        } finally { client.cancel(); }
    }
    @Test public void oldOpenSourceAdapterStillQueuesTheResultOnMainDespiteExecutorBinding() throws Exception {
        org.robolectric.shadows.ShadowBuild.setBrand("HONOR");
        org.robolectric.shadows.ShadowBuild.setManufacturer("HONOR");
        CompletableFuture<String> result = new CompletableFuture<>();
        com.github.gzuliyujiang.oaid.DeviceID.getByManufacturer(new OaidServiceContext(base), new com.github.gzuliyujiang.oaid.IGetter() {
            @Override public void onOAIDGetComplete(String value) { result.complete(value); }
            @Override public void onOAIDGetError(Exception error) { result.completeExceptionally(error); }
        });
        assertTrue(base.released.await(1, TimeUnit.SECONDS)); assertFalse(result.isDone());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        while (!result.isDone() && System.nanoTime() < deadline) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(1); }
        assertEquals("test-oaid", result.get(1, TimeUnit.SECONDS));
    }
    @Test public void limitedAdvertisingIdentifierIsRejectedWithoutWaitingForMain() throws Exception {
        org.robolectric.shadows.ShadowBuild.setBrand("HONOR"); base.limited = true;
        CompletableFuture<OaidResult> result = new CompletableFuture<>(); HonorOaidClient client = new HonorOaidClient();
        try {
            client.fetch(base, result::complete); OaidResult value = result.get(1, TimeUnit.SECONDS);
            assertFalse(value.successful); assertTrue(value.detail.contains("系统已限制广告跟踪"));
        } finally { client.cancel(); }
    }
}
