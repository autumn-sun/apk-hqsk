package gc.cp.jsj.ads.preview;

import android.app.Activity;
import android.app.AlertDialog;
import com.bytedance.mtesttools.api.TTMediationTestTool;
import com.bytedance.tools.util.ToolsUtil;
import gc.cp.jsj.AppServices;
import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.ads.demo.ui.DemoImageLoader;
import gc.cp.jsj.logging.AppLog;

/** Debug source set only: the Release classpath never references the official tool's classes. */
public final class GromorePreviewEntry {
    private GromorePreviewEntry() {}

    public static void open(Activity activity) {
        open(activity, BuildConfig.GROMORE_PREVIEW_ENABLED);
    }

    static void open(Activity activity, boolean enabled) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!enabled) {
            new AlertDialog.Builder(activity).setTitle("官方预览工具尚未启用")
                    .setMessage("请把项目根目录 gradle.properties 中的 gromorePreview 改为 true，"
                            + "同步 Gradle 后重新运行 Debug 包。\n\n正式 Release 包不会引入工具。")
                    .setPositiveButton("知道了", null).show();
            return;
        }
        var sdk = AppServices.from(activity).adSdk.state();
        if (!sdk.ready()) {
            new AlertDialog.Builder(activity).setTitle("广告 SDK 尚未就绪")
                    .setMessage("当前状态：" + sdk.status() + "\n" + sdk.message())
                    .setPositiveButton("知道了", null).show();
            return;
        }
        new AlertDialog.Builder(activity).setTitle("GroMore 官方工具")
                .setItems(new String[]{"广告预览与接入检查", "GroMore 逐代码位测试"},
                        (dialog, which) -> launch(activity, which))
                .setNegativeButton("取消", null).show();
    }

    private static void launch(Activity activity, int option) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        try {
            if (option == 0) ToolsUtil.start(activity);
            else TTMediationTestTool.launchTestTools(activity, (image, url) -> Images.loader.load(image, url,
                    error -> AppLog.w(AppLog.Category.ADS_DEMO, "preview.image.failure", error)));
            AppLog.d(AppLog.Category.ADS_DEMO, "preview.open", "tool=" + option);
        } catch (RuntimeException | LinkageError error) {
            AppLog.e(AppLog.Category.ADS_DEMO, "preview.failure", error.toString());
            new AlertDialog.Builder(activity).setTitle("官方预览工具打开失败")
                    .setMessage(error.toString()).setPositiveButton("知道了", null).show();
        }
    }

    /** The vendor stores this callback statically. Do not capture an Activity in it. */
    private static final class Images {
        static final DemoImageLoader loader = new DemoImageLoader();
    }
}
