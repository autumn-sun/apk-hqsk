package gc.cp.jsj.ads.demo.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.ads.demo.config.DemoAdPlacement;
import java.util.List;
import java.util.function.Consumer;

/** Bottom card menu; its fixed layout and row spacing live in Debug-only XML resources. */
public final class AdDemoPicker {
    private AdDemoPicker() {}
    public static Dialog show(Activity activity, List<DemoAdPlacement> placements,
                              Consumer<DemoAdPlacement> selected, Runnable officialTools) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.ad_demo_picker);
        dialog.setCanceledOnTouchOutside(true);
        LinearLayout rows = dialog.findViewById(R.id.ad_demo_placement_rows);
        dialog.findViewById(R.id.ad_demo_placements_empty).setVisibility(placements.isEmpty() ? View.VISIBLE : View.GONE);
        for (var placement : placements) {
            View row = activity.getLayoutInflater().inflate(R.layout.ad_demo_placement_row, rows, false);
            row.setTag(placement.scene());
            ((TextView) row.findViewById(R.id.ad_demo_placement_name)).setText(placement.scene());
            ((TextView) row.findViewById(R.id.ad_demo_placement_type)).setText(placement.typeLabel());
            ((TextView) row.findViewById(R.id.ad_demo_placement_code)).setText("代码位  "
                    + (placement.codeId().isEmpty() ? "未配置" : placement.codeId()));
            ((TextView) row.findViewById(R.id.ad_demo_placement_status)).setText(placement.available()
                    ? "点击加载并展示  ›" : placement.unavailableReason());
            row.setAlpha(placement.available() ? 1f : .55f);
            row.setContentDescription(placement.scene() + "，" + placement.typeLabel() + "，"
                    + (placement.available() ? "点击测试" : placement.unavailableReason()));
            row.setOnClickListener(view -> {
                if (!placement.available()) {
                    Toast.makeText(activity, placement.unavailableReason(), Toast.LENGTH_SHORT).show(); return;
                }
                dialog.dismiss(); selected.accept(placement);
            });
            rows.addView(row);
        }
        dialog.findViewById(R.id.ad_demo_picker_close).setOnClickListener(view -> dialog.dismiss());
        dialog.findViewById(R.id.ad_demo_official_tools).setOnClickListener(view -> { dialog.dismiss(); officialTools.run(); });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            var params = window.getAttributes(); params.dimAmount = .35f;
            params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            params.y = Math.round(16 * activity.getResources().getDisplayMetrics().density);
            window.setAttributes(params);
        }
        dialog.show();
        if (window != null) {
            var metrics = activity.getResources().getDisplayMetrics();
            int width = Math.min(metrics.widthPixels - Math.round(32 * metrics.density), Math.round(520 * metrics.density));
            window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }
}
