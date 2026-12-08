package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import gc.cp.jsj.R;

/** Shared visual rules: 16dp page edges, 12/16dp card gaps and 48dp action targets. */
public final class RecipeUi {
    public static final int MATCH = -1, WRAP = -2;
    public final Context context;
    public RecipeUi(Context context) { this.context = context; }
    public int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    public int color(int resource) { return context.getColor(resource); }
    public LinearLayout column() { LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); return view; }
    public LinearLayout row() { LinearLayout view = new LinearLayout(context); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    public TextView text(CharSequence text, int size, boolean bold) {
        TextView view = new TextView(context); view.setText(text); view.setTextSize(size); view.setIncludeFontPadding(false);
        view.setTextColor(color(R.color.recipe_ink)); view.setLineSpacing(dp(3), 1);
        if (bold) view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD)); return view;
    }
    public TextView text(int text, int size, boolean bold) { return text(context.getText(text), size, bold); }
    public TextView muted(CharSequence value, int size) { TextView text = text(value, size, false); text.setTextColor(color(R.color.recipe_muted)); return text; }
    public Button button(int title, Runnable action) { return button(context.getString(title), action); }
    public Button button(String title, Runnable action) {
        Button button = new Button(context); button.setText(title); button.setAllCaps(false); button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); button.setMinHeight(dp(48)); button.setMinimumHeight(dp(48));
        button.setMinWidth(dp(64)); button.setBackgroundTintList(null); button.setStateListAnimator(null);
        select(button, false); button.setOnClickListener(v -> action.run()); return button;
    }
    public void select(Button button, boolean selected) {
        button.setSelected(selected); button.setTextColor(color(selected ? android.R.color.white : R.color.recipe_accent));
        button.setBackground(background(color(selected ? R.color.recipe_accent : R.color.recipe_accent_soft)));
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
    }
    public TextView chip(String title, boolean selected, Runnable action) {
        TextView chip = text(title, 14, selected); chip.setGravity(Gravity.CENTER); chip.setPadding(dp(15), dp(10), dp(15), dp(10));
        chip.setMinHeight(dp(42)); selectChip(chip, selected);
        chip.setFocusable(true); chip.setOnClickListener(v -> action.run()); return chip;
    }
    public void selectChip(TextView chip, boolean selected) {
        chip.setSelected(selected); chip.setTextColor(color(selected ? R.color.recipe_accent : R.color.recipe_muted));
        chip.setTypeface(Typeface.create("sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
        chip.setBackground(background(color(selected ? R.color.recipe_accent_soft : R.color.recipe_paper)));
    }
    public ImageView icon(int drawable, int tint) {
        ImageView icon = new ImageView(context); icon.setImageResource(drawable); icon.setColorFilter(tint);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); return icon;
    }
    public ImageButton iconButton(int drawable, int description, Runnable action) {
        ImageButton button = new ImageButton(context); button.setImageResource(drawable); button.setColorFilter(color(R.color.recipe_ink));
        button.setContentDescription(context.getText(description)); button.setBackground(background(0x00ffffff));
        button.setPadding(dp(12), dp(12), dp(12), dp(12)); button.setOnClickListener(v -> action.run()); return button;
    }
    public FrameLayout toolbar(int title, Runnable back) {
        FrameLayout bar = new FrameLayout(context); bar.setBackgroundColor(0xffffffff);
        bar.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(56)));
        TextView caption = text(title, 18, true); caption.setGravity(Gravity.CENTER); caption.setSingleLine(true);
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END); caption.setPadding(dp(58), 0, dp(58), 0);
        bar.addView(caption, new FrameLayout.LayoutParams(-1, -1));
        if (back != null) {
            FrameLayout.LayoutParams size = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START | Gravity.CENTER_VERTICAL); size.leftMargin = dp(6);
            bar.addView(iconButton(R.drawable.ic_recipe_back, R.string.recipe_back, back), size);
        }
        return bar;
    }
    public void toolbarAction(FrameLayout bar, int icon, int description, Runnable action) {
        FrameLayout.LayoutParams size = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.CENTER_VERTICAL); size.rightMargin = dp(8);
        bar.addView(iconButton(icon, description, action), size);
    }
    public LinearLayout hero(int title, int subtitle) {
        LinearLayout hero = column(); hero.setBackground(gradient()); hero.setPadding(dp(20), dp(24), dp(20), dp(24));
        TextView name = text(title, 24, true); name.setTextColor(0xffffffff); hero.addView(name);
        TextView description = text(subtitle, 13, false); description.setTextColor(0xf2ffffff); add(hero, description, 8);
        return hero;
    }
    public GradientDrawable gradient() {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{color(R.color.recipe_header_top), color(R.color.recipe_header_bottom)});
        drawable.setCornerRadii(new float[]{0,0,0,0,dp(24),dp(24),dp(24),dp(24)}); return drawable;
    }
    public LinearLayout card() {
        LinearLayout card = column(); card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackgroundResource(R.drawable.recipe_card); card.setElevation(dp(1)); return card;
    }
    public View menu(int title, int iconResource, Runnable action) {
        LinearLayout row = row(); row.setPadding(dp(14), dp(12), dp(14), dp(12)); row.setMinimumHeight(dp(64));
        row.setBackground(background(0xffffffff)); row.setFocusable(true); row.setOnClickListener(v -> action.run());
        row.setContentDescription(context.getText(title));
        FrameLayout tile = new FrameLayout(context); tile.setBackground(background(color(R.color.recipe_accent_soft)));
        tile.addView(icon(iconResource, color(R.color.recipe_accent)), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        row.addView(tile, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView label = text(title, 16, false); LinearLayout.LayoutParams labelSize = new LinearLayout.LayoutParams(0, -2, 1); labelSize.leftMargin = dp(14);
        row.addView(label, labelSize); row.addView(icon(R.drawable.ic_recipe_chevron, 0xffb5b9b5), new LinearLayout.LayoutParams(dp(18), dp(18)));
        return row;
    }
    public void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2); size.topMargin = dp(top); parent.addView(child, size);
    }
    public void space(LinearLayout parent, int height) { parent.addView(new View(context), new LinearLayout.LayoutParams(-1, dp(height))); }
    public HorizontalScrollView chips(LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-2, -2); size.rightMargin = dp(8); row.getChildAt(i).setLayoutParams(size);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(context); scroll.setHorizontalScrollBarEnabled(false); scroll.setFillViewport(false);
        scroll.addView(row); return scroll;
    }
    public void padded(LinearLayout column) { column.setPadding(dp(16), dp(16), dp(16), dp(24)); }
    public ScrollView scroll(View child) {
        ScrollView scroll = new ScrollView(context); scroll.setFillViewport(true); scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false); scroll.addView(child); return scroll;
    }
    public void confirm(int title, Runnable action) {
        new android.app.AlertDialog.Builder(context).setTitle(title).setMessage(R.string.recipe_confirm_clear)
                .setNegativeButton(R.string.recipe_cancel, null).setPositiveButton(R.string.recipe_clear, (d, which) -> action.run()).show();
    }
    public void toast(int message) { Toast.makeText(context, message, Toast.LENGTH_SHORT).show(); }
    public RippleDrawable background(int color) {
        GradientDrawable shape = new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(14));
        return new RippleDrawable(ColorStateList.valueOf(0x18e9843e), shape, null);
    }
}
