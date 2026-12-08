package gc.cp.jsj.feature.recipe.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.LocalDate;
import gc.cp.jsj.feature.recipe.data.model.DailyWaterRecord;

public final class RecipePreferences {
    private final SharedPreferences preferences;
    public RecipePreferences(Context context) {
        preferences = context.getSharedPreferences("recipe_preferences", Context.MODE_PRIVATE);
    }
    public int waterMask() {
        return new DailyWaterRecord(preferences.getString("water_date", ""), preferences.getInt("water_mask", 0)).maskOn(LocalDate.now().toString());
    }
    public void saveWater(int mask) {
        preferences.edit().putString("water_date", LocalDate.now().toString()).putInt("water_mask", mask & 255).apply();
    }
    public String height() { return preferences.getString("height", "175"); }
    public String weight() { return preferences.getString("weight", "65"); }
    public void saveBody(String height, String weight) {
        preferences.edit().putString("height", height).putString("weight", weight).apply();
    }
}
