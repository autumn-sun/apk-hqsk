package gc.cp.jsj.testing;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** JVM only: do not launch the vendor's delayed logger/network thread during local tests. */
@Implements(className = "com.bytedance.tools.ToolsProvider", isInAndroidSdk = false)
public final class PreviewToolsProviderShadow {
    @Implementation protected boolean onCreate() { return false; }
}
