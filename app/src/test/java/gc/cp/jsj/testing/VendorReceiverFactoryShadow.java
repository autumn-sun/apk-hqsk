package gc.cp.jsj.testing;

import android.app.AppComponentFactory;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/**
 * JVM-only isolation: the SDK's obfuscated receiver has no JVM StackMapTable.
 * D8 accepts it for Android, but Robolectric eagerly instantiates manifest receivers.
 * Local UI tests must not run vendor components or advertising/network collection.
 * The production manifest and Android receiver behavior are untouched.
 */
@Implements(value = AppComponentFactory.class, minSdk = 28)
public final class VendorReceiverFactoryShadow {
    @Implementation protected BroadcastReceiver instantiateReceiver(ClassLoader loader, String name, Intent intent)
            throws ReflectiveOperationException {
        if (name.startsWith("com.byazt.") || name.startsWith("com.bytedance.")
                || name.startsWith("com.qq.e.") || name.startsWith("com.kwad.")
                || name.startsWith("com.baidu.mobads.")) {
            return new BroadcastReceiver() {
                @Override public void onReceive(Context context, Intent value) {}
            };
        }
        return loader.loadClass(name).asSubclass(BroadcastReceiver.class).getDeclaredConstructor().newInstance();
    }
}
