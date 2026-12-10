package gc.cp.jsj.ads.demo;

import android.app.*;
import android.content.Intent;
import android.view.View;
import android.widget.*;
import gc.cp.jsj.ads.demo.ui.AdDemoActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = gc.cp.jsj.JsjApplication.class)
public final class AdDemoEntryTest {
    private ActivityController<Activity> controller;
    private FrameLayout root;
    private AdDemoEntry entry;
    @Before public void setup() throws Exception {
        gc.cp.jsj.AppServices.from(RuntimeEnvironment.getApplication()).adConfig.update(new org.json.JSONObject("{\"config\": {\"adConfig\": {\"placements\": {\"launchSplash\": {\"codeId\": \"105007996\"}, \"homeInterstitial\": {\"codeId\": \"105011512\"}, \"rewardVideo\": {\"codeId\": \"105010461\"}, \"homeFeed\": {\"codeId\": \"105009592\"}}}}}"));
        controller = Robolectric.buildActivity(Activity.class).setup(); root = new FrameLayout(controller.get());
        controller.get().setContentView(root); root.layout(0, 0, 1080, 1800); entry = AdDemoEntry.attach(controller.get(), root);
    }
    @After public void close() { entry.close(); controller.pause().stop().destroy(); }
    @Test public void entryOnlyShowsOnHomeAndRespectsInsets() {
        entry.setHomeVisible(false); assertEquals(View.GONE, root.getChildAt(0).getVisibility());
        entry.setHomeVisible(true); entry.applyInsets(0, 100, 0, 80); View bubble = root.getChildAt(0);
        assertEquals(View.VISIBLE, bubble.getVisibility()); assertTrue(((FrameLayout.LayoutParams) bubble.getLayoutParams()).topMargin >= 100);
    }
    @Test public void pickerHasFourSlotsAndClickLaunchesOnlyChosenDemo() {
        root.getChildAt(0).performClick(); AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        ListView list = dialog.getListView(); assertEquals(4, list.getAdapter().getCount());
        assertTrue(list.getAdapter().getItem(0).toString().contains("105007996"));
        assertTrue(list.getAdapter().getItem(1).toString().contains("105011512"));
        assertTrue(list.getAdapter().getItem(2).toString().contains("105010461"));
        assertTrue(list.getAdapter().getItem(3).toString().contains("105009592"));
        list.performItemClick(null, 2, 2); Intent intent = shadowOf(controller.get()).getNextStartedActivity();
        assertEquals(AdDemoActivity.class.getName(), intent.getComponent().getClassName()); assertEquals("REWARD", intent.getStringExtra(AdDemoActivity.EXTRA_FORMAT));
    }
    @Test public void closingRemovesBubbleAndDismissesPicker() {
        root.getChildAt(0).performClick(); AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog(); entry.close();
        assertEquals(0, root.getChildCount()); assertFalse(dialog.isShowing());
    }
}
