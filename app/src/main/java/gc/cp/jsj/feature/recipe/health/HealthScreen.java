package gc.cp.jsj.feature.recipe.health;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.data.model.DailyWaterRecord;
import gc.cp.jsj.feature.recipe.navigation.RecipeNavigator;
import java.time.LocalDate;
import java.util.Locale;

/** Cache the selected section; unopened BMI and water tools do not inflate on the first tab switch. */
public final class HealthScreen extends RecipeScreen {
    private ScrollView scroll;
    private final LinearLayout sections;
    private final LinearLayout[] panels = new LinearLayout[3];
    private EditText height, weight;
    private TextView result, progressText;
    private ProgressBar progress;
    private final CheckBox[] cups = new CheckBox[8];
    private final Button[] sectionButtons = new Button[3];
    private int selected, waterMask;
    private String waterDate;
    public HealthScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); addView(ui.hero(R.string.recipe_health_title, R.string.recipe_health_subtitle));
        LinearLayout content = ui.column(); ui.padded(content);
        LinearLayout tabs = ui.row(); tabs.setBackgroundResource(R.drawable.recipe_card); tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4)); content.addView(tabs);
        int[] labels = {R.string.recipe_diet, R.string.recipe_bmi, R.string.recipe_water};
        selected = Math.max(0, Math.min(2, this.state.getInt("section"))); sections = ui.column();
        for (int i = 0; i < labels.length; i++) {
            final int index = i; sectionButtons[i] = ui.button(labels[i], () -> select(index));
            LayoutParams size = new LayoutParams(0, ui.dp(44), 1); size.leftMargin = ui.dp(2); size.rightMargin = ui.dp(2);
            sectionButtons[i].setTextSize(13); sectionButtons[i].setMinHeight(0); sectionButtons[i].setMinimumHeight(0); tabs.addView(sectionButtons[i], size);
        }
        ui.add(content, sections, 18); showSection(); scroll = ui.scroll(content); addView(scroll, new LayoutParams(-1, 0, 1)); restoreScroll(scroll);
    }
    private LinearLayout diet() {
        LinearLayout diet = ui.column();
        String[] titles = getResources().getStringArray(R.array.recipe_diet_titles), descriptions = getResources().getStringArray(R.array.recipe_diet_texts);
        for (int i = 0; i < titles.length; i++) {
            LinearLayout card = ui.card(); card.addView(ui.text(titles[i], 17, true)); ui.add(card, ui.text(descriptions[i], 14, false), 12);
            LayoutParams size = new LayoutParams(-1, -2); size.topMargin = i == 0 ? 0 : ui.dp(14); diet.addView(card, size);
        }
        return diet;
    }
    private LinearLayout bmi() {
        LinearLayout panel = ui.card(); panel.addView(ui.text(R.string.recipe_bmi, 20, true));
        ui.add(panel, ui.text(R.string.recipe_height, 14, true), 20); height = number(state.getString("height", data.preferences.height())); ui.add(panel, height, 10);
        ui.add(panel, ui.text(R.string.recipe_weight, 14, true), 20); weight = number(state.getString("weight", data.preferences.weight())); ui.add(panel, weight, 10);
        Button calculate = ui.button(R.string.recipe_calculate, () -> calculate(true)); ui.select(calculate, true); ui.add(panel, calculate, 24);
        result = ui.text("", 24, true); result.setGravity(android.view.Gravity.CENTER); result.setPadding(ui.dp(16), ui.dp(22), ui.dp(16), ui.dp(22));
        result.setBackground(ui.background(ui.color(R.color.recipe_accent_soft))); ui.add(panel, result, 20);
        ui.add(panel, ui.muted(getContext().getText(R.string.recipe_bmi_reference), 12), 16); calculate(false); return panel;
    }
    private LinearLayout water() {
        LinearLayout panel = ui.card(); panel.addView(ui.text(R.string.recipe_water_goal, 20, true));
        GridLayout grid = new GridLayout(getContext()); grid.setColumnCount(4); ui.add(panel, grid, 18);
        waterDate = LocalDate.now().toString(); waterMask = data.preferences.waterMask();
        for (int i = 0; i < cups.length; i++) {
            final int index = i; cups[i] = new CheckBox(getContext()); cups[i].setButtonDrawable((android.graphics.drawable.Drawable) null);
            cups[i].setText(getContext().getString(R.string.recipe_water_cup_tile, i + 1)); cups[i].setContentDescription(getContext().getString(R.string.recipe_water_cup, i + 1));
            cups[i].setGravity(android.view.Gravity.CENTER); cups[i].setTextSize(12); cups[i].setTextColor(0xff4596bd); cups[i].setBackgroundResource(R.drawable.recipe_water_cup);
            cups[i].setPadding(ui.dp(2), ui.dp(4), ui.dp(2), ui.dp(4)); cups[i].setOnClickListener(v -> {
                String today = LocalDate.now().toString(); waterMask = new DailyWaterRecord(waterDate, waterMask).maskOn(today); waterDate = today;
                waterMask ^= 1 << index; data.preferences.saveWater(waterMask); renderWater();
            });
            GridLayout.LayoutParams size = new GridLayout.LayoutParams(GridLayout.spec(i / 4), GridLayout.spec(i % 4, 1f));
            size.width = 0; size.height = ui.dp(82); size.setMargins(ui.dp(3), ui.dp(5), ui.dp(3), ui.dp(5)); grid.addView(cups[i], size);
        }
        progress = new ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal); progress.setMax(2000); ui.add(panel, progress, 20);
        progressText = ui.text("", 14, true); ui.add(panel, progressText, 10);
        ui.add(panel, ui.button(R.string.recipe_save, () -> { refreshDay(); data.preferences.saveWater(waterMask); ui.toast(R.string.recipe_saved); }), 20);
        renderWater(); return panel;
    }
    private EditText number(String value) {
        EditText input = new EditText(getContext()); input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setSingleLine(true); input.setText(value); input.setTextSize(16); input.setBackground(ui.background(ui.color(R.color.recipe_paper)));
        input.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14)); return input;
    }
    private void calculate(boolean notifyError) {
        try {
            double value = HealthCalculations.bmi(Double.parseDouble(height.getText().toString()), Double.parseDouble(weight.getText().toString()));
            int[] labels = {R.string.recipe_bmi_low, R.string.recipe_bmi_normal, R.string.recipe_bmi_high, R.string.recipe_bmi_obese};
            result.setText(getContext().getString(R.string.recipe_bmi_result, String.format(Locale.CHINA, "%.1f", value), getContext().getString(labels[HealthCalculations.category(value).ordinal()])));
            if (notifyError) data.preferences.saveBody(height.getText().toString(), weight.getText().toString());
        } catch (IllegalArgumentException error) { result.setText(""); if (notifyError) ui.toast(R.string.recipe_bmi_invalid); }
    }
    private void select(int index) {
        if (selected == index) return; selected = index; showSection(); scroll.scrollTo(0, 0);
    }
    private void showSection() {
        if (panels[selected] == null) panels[selected] = switch (selected) { case 1 -> bmi(); case 2 -> water(); default -> diet(); };
        if (panels[selected].getParent() != sections) { sections.removeAllViews(); sections.addView(panels[selected]); }
        for (int i = 0; i < sectionButtons.length; i++) ui.select(sectionButtons[i], i == selected);
        if (selected == 2) refreshDay();
    }
    @Override public void onShown() { refreshDay(); }
    public void refreshDay() {
        if (progress == null) return;
        waterDate = LocalDate.now().toString(); waterMask = data.preferences.waterMask(); renderWater();
    }
    private void renderWater() {
        for (int i = 0; i < cups.length; i++) cups[i].setChecked((waterMask & (1 << i)) != 0);
        int ml = HealthCalculations.waterMl(waterMask); progress.setProgress(ml); progressText.setText(getContext().getString(R.string.recipe_water_progress, ml));
    }
    @Override public Bundle saveState() {
        Bundle saved = super.saveState(); saved.putInt("section", selected); saved.putInt("scroll", scroll.getScrollY());
        if (height != null) { saved.putString("height", height.getText().toString()); saved.putString("weight", weight.getText().toString()); } return saved;
    }
}
