package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import gc.cp.jsj.R;
import java.util.function.Consumer;

/** Real search affordance shared by the home entry and editable secondary search page. */
public final class RecipeSearchBar extends LinearLayout {
    private final EditText input;
    public RecipeSearchBar(Context context, boolean editable, String initial, Consumer<String> search) {
        super(context); RecipeUi ui = new RecipeUi(context); setGravity(Gravity.CENTER_VERTICAL);
        setPadding(ui.dp(12), ui.dp(4), ui.dp(6), ui.dp(4)); setMinimumHeight(ui.dp(50));
        GradientDrawable shape = new GradientDrawable(); shape.setColor(Color.WHITE); shape.setCornerRadius(ui.dp(25));
        shape.setStroke(ui.dp(1), ui.color(R.color.recipe_border)); setBackground(shape);
        addView(ui.icon(R.drawable.ic_recipe_search, 0xff9a9f9a), new LayoutParams(ui.dp(20), ui.dp(20)));
        if (editable) {
            input = new EditText(context); input.setTextSize(14); input.setSingleLine(true); input.setIncludeFontPadding(false);
            input.setTextColor(ui.color(R.color.recipe_ink)); input.setHintTextColor(0xffa1a5a1); input.setBackgroundColor(Color.TRANSPARENT);
            input.setHint(R.string.recipe_search_short_hint); input.setText(initial); input.setPadding(ui.dp(9), 0, ui.dp(4), 0);
            input.setImeOptions(EditorInfo.IME_ACTION_SEARCH); addView(input, new LayoutParams(0, ui.dp(42), 1));
            input.setOnEditorActionListener((v, action, event) -> {
                if (action == EditorInfo.IME_ACTION_SEARCH) { search.accept(input.getText().toString()); return true; } return false;
            });
        } else {
            input = null; TextView hint = ui.muted(context.getText(R.string.recipe_search_short_hint), 14);
            hint.setPadding(ui.dp(9), 0, ui.dp(4), 0); addView(hint, new LayoutParams(0, -2, 1));
            setFocusable(true); setOnClickListener(v -> search.accept(""));
        }
        Button submit = ui.button(R.string.recipe_search, () -> search.accept(input == null ? "" : input.getText().toString()));
        ui.select(submit, true); submit.setMinHeight(0); submit.setMinimumHeight(0); submit.setMinWidth(0); submit.setPadding(0, 0, 0, 0);
        addView(submit, new LayoutParams(ui.dp(58), ui.dp(38)));
    }
    public EditText input() { return input; }
}
