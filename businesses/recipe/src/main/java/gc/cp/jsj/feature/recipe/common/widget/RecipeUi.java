package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.*;
import gc.cp.jsj.R;

/** Bind data and interaction state to XML components; fixed layout rules live in resources. */
public final class RecipeUi {
    public static final int MATCH = -1, WRAP = -2;
    public final Context context;
    public RecipeUi(Context context) { this.context = context; }
    public int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    public int color(int resource) { return context.getColor(resource); }

    public void select(Button button, boolean selected) { button.setSelected(selected); }
    public TextView chip(String title, boolean selected, Runnable action) {
        TextView chip = (TextView) LayoutInflater.from(context).inflate(R.layout.recipe_item_chip, null, false);
        chip.setText(title); selectChip(chip, selected); chip.setOnClickListener(v -> action.run()); return chip;
    }
    public void selectChip(TextView chip, boolean selected) {
        chip.setSelected(selected); chip.setTextColor(color(selected ? R.color.recipe_accent : R.color.recipe_muted));
        chip.setTypeface(Typeface.create("sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
    }

    public void bindToolbar(View bar, int title, Runnable back) {
        ((TextView) bar.findViewById(R.id.recipe_toolbar_title)).setText(title);
        View button = bar.findViewById(R.id.recipe_toolbar_back); button.setVisibility(back == null ? View.GONE : View.VISIBLE);
        button.setOnClickListener(v -> { if (back != null) back.run(); });
    }
    public void bindHero(View root, int title, int subtitle) {
        ((TextView) root.findViewById(R.id.recipe_hero_title)).setText(title);
        ((TextView) root.findViewById(R.id.recipe_hero_subtitle)).setText(subtitle);
    }
    public void bindMenu(View row, int title, int icon, Runnable action) {
        ((TextView) row.findViewById(R.id.recipe_menu_label)).setText(title);
        ((ImageView) row.findViewById(R.id.recipe_menu_icon)).setImageResource(icon);
        row.setContentDescription(context.getText(title)); row.setOnClickListener(v -> action.run());
    }
    public void toolbarAction(FrameLayout bar, int icon, int description, Runnable action) {
        ImageButton button = bar.findViewById(R.id.recipe_toolbar_action);
        button.setImageResource(icon); button.setContentDescription(context.getText(description));
        button.setVisibility(View.VISIBLE); button.setOnClickListener(v -> action.run());
    }

    public void confirm(int title, Runnable action) {
        new android.app.AlertDialog.Builder(context).setTitle(title).setMessage(R.string.recipe_confirm_clear)
                .setNegativeButton(R.string.recipe_cancel, null).setPositiveButton(R.string.recipe_clear, (d, which) -> action.run()).show();
    }
    public void toast(int message) { Toast.makeText(context, message, Toast.LENGTH_SHORT).show(); }

}
