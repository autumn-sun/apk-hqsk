package gc.cp.jsj.ads.demo;

import android.app.*;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.AppServices;
import gc.cp.jsj.ads.demo.ui.AdDemoActivity;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = gc.cp.jsj.JsjApplication.class)
public final class AdDemoEntryTest {
    private ActivityController<Activity> controller;
    private FrameLayout root;
    private AdDemoEntry entry;
    @Before public void setup() throws Exception {
        configure(new JSONObject("{\"launchSplash\":{\"codeId\":\"105007996\"},\"tabSwitch\":{\"type\":\"reward\",\"codeId\":\"105010461\"}}"));
        controller = Robolectric.buildActivity(Activity.class).setup(); root = new FrameLayout(controller.get());
        controller.get().setContentView(root); root.layout(0,0,1080,1800); entry = AdDemoEntry.attach(controller.get(), root);
    }
    private void configure(JSONObject placements) throws Exception {
        AppServices.from(RuntimeEnvironment.getApplication()).adConfig.update(new JSONObject().put("config",new JSONObject()
                .put("adConfig",new JSONObject().put("placements",placements))));
    }
    @After public void close() { entry.close(); controller.pause().stop().destroy(); }
    private Dialog open() { root.findViewById(R.id.ad_demo_bubble).performClick(); return ShadowDialog.getLatestDialog(); }
    private View row(Dialog dialog, String name) { return dialog.findViewById(R.id.ad_demo_placement_rows).findViewWithTag(name); }
    @Test public void entryAnchorsAboveActualTabHeightAndRespectsInsets() {
        View tabs = new View(controller.get()); tabs.setTag("ad_demo_bottom_bar");
        tabs.layout(0,0,1080,92); root.addView(tabs);
        entry.applyInsets(12,100,20,80);
        var size = (FrameLayout.LayoutParams)root.findViewById(R.id.ad_demo_bubble).getLayoutParams();
        assertEquals(Gravity.BOTTOM, size.gravity & Gravity.VERTICAL_GRAVITY_MASK);
        assertTrue(size.bottomMargin > 80+92); assertTrue(size.rightMargin > 20);
        entry.setHomeVisible(false); assertEquals(View.GONE,root.findViewById(R.id.ad_demo_bubble).getVisibility());
        entry.setHomeVisible(true); assertEquals(View.VISIBLE,root.findViewById(R.id.ad_demo_bubble).getVisibility());
    }
    @Test public void pickerUsesPlacementRowsWithTypeAndPassesSelectedScene() {
        Dialog dialog = open(); LinearLayout rows = dialog.findViewById(R.id.ad_demo_placement_rows);
        assertEquals(2,rows.getChildCount()); assertNotNull(dialog.findViewById(R.id.ad_demo_official_tools));
        var tab = row(dialog,"tabSwitch");
        assertEquals("激励视频",((TextView)tab.findViewById(R.id.ad_demo_placement_type)).getText().toString());
        assertTrue(((TextView)tab.findViewById(R.id.ad_demo_placement_code)).getText().toString().contains("105010461"));
        tab.performClick(); Intent intent = shadowOf(controller.get()).getNextStartedActivity();
        assertEquals(AdDemoActivity.class.getName(),intent.getComponent().getClassName());
        assertEquals("tabSwitch",intent.getStringExtra(AdDemoActivity.EXTRA_SCENE));
        assertEquals("REWARD",intent.getStringExtra(AdDemoActivity.EXTRA_FORMAT)); assertFalse(dialog.isShowing());
    }
    @Test public void arbitraryNamesAndMultipleSlotsOfSameTypeAreListedAndMenuRefreshes() throws Exception {
        JSONObject placements = new JSONObject().put("firstReward",new JSONObject().put("type","reward").put("codeId","111"))
                .put("secondReward",new JSONObject().put("type","reward").put("codeId","222"));
        configure(placements); Dialog dialog = open(); assertEquals(2,((LinearLayout)dialog.findViewById(R.id.ad_demo_placement_rows)).getChildCount());
        row(dialog,"secondReward").performClick();
        assertEquals("secondReward",shadowOf(controller.get()).getNextStartedActivity().getStringExtra(AdDemoActivity.EXTRA_SCENE));
        configure(new JSONObject().put("anotherSplash",new JSONObject().put("type","splash").put("codeId","333")));
        Dialog next = open(); assertNotNull(row(next,"anotherSplash")); assertNull(row(next,"firstReward"));
    }
    @Test public void disabledAndUnknownRowsExplainWhyWithoutStartingAnActivity() throws Exception {
        configure(new JSONObject().put("offSlot",new JSONObject().put("type","reward").put("codeId","111").put("enabled",false))
                .put("badSlot",new JSONObject().put("type","unsupported").put("codeId","222")));
        Dialog dialog = open(); row(dialog,"offSlot").performClick(); row(dialog,"badSlot").performClick();
        assertTrue(dialog.isShowing()); assertNull(shadowOf(controller.get()).getNextStartedActivity());
        assertTrue(((TextView)row(dialog,"offSlot").findViewById(R.id.ad_demo_placement_status)).getText().toString().contains("关闭"));
    }
    @Test public void emptyConfigStillOffersOfficialToolsAndCloseButtonWorks() throws Exception {
        configure(new JSONObject()); Dialog dialog = open();
        assertEquals(View.VISIBLE,dialog.findViewById(R.id.ad_demo_placements_empty).getVisibility());
        assertNotNull(dialog.findViewById(R.id.ad_demo_official_tools));
        dialog.findViewById(R.id.ad_demo_picker_close).performClick(); assertFalse(dialog.isShowing());
    }
    @Test public void closingRemovesBubbleAndDismissesPicker() {
        Dialog dialog = open(); entry.close(); assertEquals(0,root.getChildCount()); assertFalse(dialog.isShowing());
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w360dp-h760dp-xxhdpi")
    public void configuredMenuRendersAtPhoneSize() throws Exception {
        Dialog dialog = open(); View view = dialog.getWindow().getDecorView();
        int width = 984;
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2100,View.MeasureSpec.AT_MOST));
        view.layout(0,0,width,view.getMeasuredHeight());
        var bitmap = android.graphics.Bitmap.createBitmap(width,view.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        view.draw(new android.graphics.Canvas(bitmap));
        var out = new java.io.File("build/reports/ad-demo-menu.png"); out.getParentFile().mkdirs();
        try(var stream = new java.io.FileOutputStream(out)) { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream)); }
        bitmap.recycle();
    }
}
