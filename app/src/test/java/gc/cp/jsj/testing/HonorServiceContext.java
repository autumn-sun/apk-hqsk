package gc.cp.jsj.testing;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.lang.reflect.Proxy;
import java.util.concurrent.*;
import static org.robolectric.Shadows.shadowOf;

/** Only the remote Honor service is replaced; tests still execute the real vendor SDK. */
public final class HonorServiceContext extends ContextWrapper {
    public int modernBindings, legacyBindings, unbinds;
    public boolean limited;
    Executor callbackExecutor;
    public final CountDownLatch released = new CountDownLatch(1);
    public HonorServiceContext(Context context) {
        super(context);
        PackageInfo info = new PackageInfo(); info.packageName = "com.hihonor.id"; shadowOf(context.getPackageManager()).installPackage(info);
        ResolveInfo resolve = new ResolveInfo(); resolve.serviceInfo = new ServiceInfo();
        resolve.serviceInfo.packageName = "com.hihonor.id"; resolve.serviceInfo.name = "FakeOaidService";
        shadowOf(context.getPackageManager()).addResolveInfoForIntent(
                new Intent("com.hihonor.id.HnOaIdService").setPackage("com.hihonor.id"), resolve);
    }
    @Override public Context getApplicationContext() { return this; }
    private void connect(ServiceConnection connection) {
        connection.onServiceConnected(new ComponentName("com.hihonor.id", "FakeOaidService"), new Binder() {
            @Override public IInterface queryLocalInterface(String descriptor) {
                try {
                    Class<?> service = Class.forName("com.hihonor.cloudservice.oaid.b");
                    return (IInterface) Proxy.newProxyInstance(service.getClassLoader(), new Class<?>[]{service}, (p, method, args) -> {
                        if (method.getName().equals("asBinder")) return this;
                        if (args != null && args.length == 1) {
                            Bundle result = new Bundle(); result.putString("oa_id_flag", "test-oaid"); result.putBoolean("oa_id_limit_state", limited);
                            args[0].getClass().getMethod("a", int.class, Bundle.class).invoke(args[0], 0, result);
                        }
                        return null;
                    });
                } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            }
        });
    }
    @Override public boolean bindService(Intent service, ServiceConnection connection, int flags) {
        legacyBindings++; new Handler(Looper.getMainLooper()).post(() -> connect(connection)); return true;
    }
    @Override public boolean bindService(Intent service, int flags, Executor executor, ServiceConnection connection) {
        modernBindings++; callbackExecutor = executor; executor.execute(() -> connect(connection)); return true;
    }
    @Override public void unbindService(ServiceConnection connection) { unbinds++; released.countDown(); }
}
