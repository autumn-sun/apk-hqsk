package gc.cp.jsj.ads.preview;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.TextView;
import com.bytedance.mtesttools.api.TTMediationTestTool;
import com.bytedance.tools.util.ToolsUtil;
import gc.cp.jsj.AppServices;
import gc.cp.jsj.JsjApplication;
import gc.cp.jsj.ads.core.AdSdkClient;
import gc.cp.jsj.ads.gromore.GromoreSdkClient;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=JsjApplication.class,shadows={
        GromorePreviewEntryTest.InitShadow.class,GromorePreviewEntryTest.ToolsShadow.class,
        GromorePreviewEntryTest.MediationToolsShadow.class})
public class GromorePreviewEntryTest {
    @Implements(value=GromoreSdkClient.class,isInAndroidSdk=false)
    public static class InitShadow {
        @Implementation protected void start(AdSdkClient.Callback callback) { callback.success(); }
    }
    @Implements(value=ToolsUtil.class,isInAndroidSdk=false)
    public static class ToolsShadow {
        static int opens;
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static void start(Activity activity) { opens++; }
    }
    @Implements(value=TTMediationTestTool.class,isInAndroidSdk=false)
    public static class MediationToolsShadow {
        static int opens;
        static TTMediationTestTool.ImageCallBack images;
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static void launchTestTools(Context context,TTMediationTestTool.ImageCallBack callback) {
            opens++; images=callback;
        }
    }
    private ActivityController<Activity> controller;
    @Before public void setup() {
        ToolsShadow.opens=0; MediationToolsShadow.opens=0; MediationToolsShadow.images=null;
        controller=Robolectric.buildActivity(Activity.class).setup();
    }
    @After public void close() {
        AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog(); if(dialog!=null) dialog.dismiss();
        controller.pause().stop().destroy();
    }
    private String message() {
        TextView text=ShadowAlertDialog.getLatestAlertDialog().findViewById(android.R.id.message);
        return text.getText().toString();
    }
    private void ready() { AppServices.from(RuntimeEnvironment.getApplication()).adSdk.start(); }
    @Test public void disabledModeExplainsHowToEnableWithoutStartingSdkOrTools() {
        GromorePreviewEntry.open(controller.get(),false);
        assertTrue(message().contains("gromorePreview"));
        assertEquals(0,ToolsShadow.opens+MediationToolsShadow.opens);
        assertFalse(AppServices.from(RuntimeEnvironment.getApplication()).adSdk.isReady());
    }
    @Test public void toolCannotOpenBeforeSdkSuccess() {
        GromorePreviewEntry.open(controller.get(),true);
        assertTrue(message().contains("NOT_STARTED")); assertEquals(0,ToolsShadow.opens+MediationToolsShadow.opens);
    }
    @Test public void readySdkCanOpenOfficialPreviewWithoutLoadingOurOwnDemo() {
        ready(); GromorePreviewEntry.open(controller.get(),true);
        ShadowAlertDialog.getLatestAlertDialog().getListView().performItemClick(null,0,0);
        assertEquals(1,ToolsShadow.opens); assertEquals(0,MediationToolsShadow.opens);
    }
    @Test public void readySdkCanOpenMediationTestWithAnImageCallback() {
        ready(); GromorePreviewEntry.open(controller.get(),true);
        ShadowAlertDialog.getLatestAlertDialog().getListView().performItemClick(null,1,1);
        assertEquals(1,MediationToolsShadow.opens); assertEquals(0,ToolsShadow.opens);
        assertNotNull(MediationToolsShadow.images);
    }
    @Test public void closingActivityCannotOpenToolOrShowDialog() {
        controller.get().finish(); GromorePreviewEntry.open(controller.get(),true);
        assertEquals(0,ToolsShadow.opens+MediationToolsShadow.opens);
        assertNull(ShadowAlertDialog.getLatestAlertDialog());
    }
}
