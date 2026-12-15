package gc.cp.jsj.ads.demo.ui;

import android.app.Activity;
import android.app.Application;
import android.graphics.Insets;
import android.graphics.Rect;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class SplashDemoLayoutTest {
    private ActivityController<Activity> controller;
    private FrameLayout ad;
    private LinearLayout panel;
    private SplashDemoLayout root;
    @Before public void setup() {
        controller = Robolectric.buildActivity(Activity.class).setup(); Activity activity = controller.get();
        ad = new FrameLayout(activity); panel = new LinearLayout(activity); panel.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity); title.setText("开屏调试说明和按钮"); panel.addView(title);
        root = new SplashDemoLayout(activity, ad, panel); activity.setContentView(root);
    }
    @After public void close() { controller.pause().stop().destroy(); }
    private void layout() {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)); root.layout(0, 0, 1080, 2400);
    }
    @Test public void barsAndCutoutOnlyInsetDebugPanelAndNeverReduceAdBounds() {
        WindowInsets insets = new WindowInsets.Builder().setInsets(WindowInsets.Type.systemBars(), Insets.of(0, 84, 0, 120))
                .setInsets(WindowInsets.Type.displayCutout(), Insets.of(0, 100, 0, 0)).build();
        root.dispatchApplyWindowInsets(insets); layout();
        assertEquals(1080, ad.getWidth()); assertEquals(2400, ad.getHeight());
        assertEquals(0, ad.getLeft()); assertEquals(0, ad.getTop()); assertEquals(0, ad.getPaddingTop());
        assertEquals(100, ((FrameLayout.LayoutParams) panel.getLayoutParams()).topMargin);
        root.showDiagnostics(false); layout(); assertEquals(2400, ad.getHeight());
        assertEquals(View.GONE, panel.getVisibility()); root.showDiagnostics(true); layout(); assertEquals(2400, ad.getHeight());
    }
    @Test @Config(sdk = 26) public void minimumAndroidAlsoKeepsFullAdSurfaceAndUsesImmersiveWindow() {
        WindowInsets legacy = ReflectionHelpers.callConstructor(WindowInsets.class,
                ReflectionHelpers.ClassParameter.from(Rect.class, new Rect(0, 84, 0, 120)));
        root.dispatchApplyWindowInsets(legacy); layout();
        assertEquals(1080, ad.getWidth()); assertEquals(2400, ad.getHeight()); assertEquals(0, ad.getTop());
        assertEquals(84, ((FrameLayout.LayoutParams) panel.getLayoutParams()).topMargin);
        Window window = controller.get().getWindow();
        assertTrue((window.getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0);
        assertTrue((window.getDecorView().getSystemUiVisibility() & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) != 0);
    }
}
