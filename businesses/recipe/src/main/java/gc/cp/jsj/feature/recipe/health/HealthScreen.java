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
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_health);
        ui.bindHero(this, R.string.recipe_health_title, R.string.recipe_health_subtitle);
        selected = Math.max(0, Math.min(2, this.state.getInt("section"))); sections = findViewById(R.id.recipe_health_sections);
        int[] ids = {R.id.recipe_section_diet, R.id.recipe_section_bmi, R.id.recipe_section_water};
        for (int i = 0; i < ids.length; i++) { final int index = i; sectionButtons[i] = findViewById(ids[i]); sectionButtons[i].setOnClickListener(v -> select(index)); }
        scroll = findViewById(R.id.recipe_scroll); showSection(); restoreScroll(scroll);
    }
    private LinearLayout panel(int layout) { return (LinearLayout) android.view.LayoutInflater.from(getContext()).inflate(layout, sections, false); }
    private LinearLayout diet() {
        LinearLayout diet = panel(R.layout.recipe_health_diet);
        String[] titles = getResources().getStringArray(R.array.recipe_diet_titles), descriptions = getResources().getStringArray(R.array.recipe_diet_texts);
        for (int i = 0; i < titles.length; i++) {
            android.view.View card = android.view.LayoutInflater.from(getContext()).inflate(R.layout.recipe_item_diet, diet, false);
            ((TextView) card.findViewById(R.id.recipe_diet_title)).setText(titles[i]);
            ((TextView) card.findViewById(R.id.recipe_diet_description)).setText(descriptions[i]); diet.addView(card);
        } return diet;
    }
    private LinearLayout bmi() {
        LinearLayout panel = panel(R.layout.recipe_health_bmi);
        height = panel.findViewById(R.id.recipe_bmi_height); weight = panel.findViewById(R.id.recipe_bmi_weight);
        height.setText(state.getString("height", data.preferences.height())); weight.setText(state.getString("weight", data.preferences.weight()));
        result = panel.findViewById(R.id.recipe_bmi_result);
        panel.findViewById(R.id.recipe_bmi_calculate).setSelected(true);
        panel.findViewById(R.id.recipe_bmi_calculate).setOnClickListener(v -> calculate(true)); calculate(false); return panel;
    }
    private LinearLayout water() {
        LinearLayout panel = panel(R.layout.recipe_health_water);
        int[] ids = {R.id.recipe_cup_0, R.id.recipe_cup_1, R.id.recipe_cup_2, R.id.recipe_cup_3,
                R.id.recipe_cup_4, R.id.recipe_cup_5, R.id.recipe_cup_6, R.id.recipe_cup_7};
        waterDate = LocalDate.now().toString(); waterMask = data.preferences.waterMask();
        for (int i = 0; i < cups.length; i++) {
            final int index = i; cups[i] = panel.findViewById(ids[i]);
            cups[i].setText(getContext().getString(R.string.recipe_water_cup_tile, i + 1));
            cups[i].setContentDescription(getContext().getString(R.string.recipe_water_cup, i + 1));
            cups[i].setOnClickListener(v -> {
                String today = LocalDate.now().toString(); waterMask = new DailyWaterRecord(waterDate, waterMask).maskOn(today); waterDate = today;
                waterMask ^= 1 << index; data.preferences.saveWater(waterMask); renderWater();
            });
        }
        progress = panel.findViewById(R.id.recipe_water_progress); progressText = panel.findViewById(R.id.recipe_water_text);
        panel.findViewById(R.id.recipe_water_save).setOnClickListener(v -> { refreshDay(); data.preferences.saveWater(waterMask); ui.toast(R.string.recipe_saved); });
        renderWater(); return panel;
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
