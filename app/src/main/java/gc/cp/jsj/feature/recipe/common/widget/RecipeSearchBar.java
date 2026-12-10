package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import gc.cp.jsj.R;
import java.util.function.Consumer;

/** Fixed XML search component; the screen supplies only editing state and its search action. */
public final class RecipeSearchBar extends LinearLayout {
    private EditText input;
    public RecipeSearchBar(Context context) { this(context, (AttributeSet) null); }
    public RecipeSearchBar(Context context, AttributeSet attributes) {
        super(context, attributes, 0, R.style.RecipeSearchBar);
        LayoutInflater.from(context).inflate(R.layout.recipe_search_bar, this, true);
    }
    public RecipeSearchBar(Context context, boolean editable, String initial, Consumer<String> search) {
        this(context); bind(editable, initial, search);
    }
    public void bind(boolean editable, String initial, Consumer<String> search) {
        EditText editor = findViewById(R.id.recipe_search_input);
        // Remove the unused input so a home entry has no focusable/hidden editable field.
        if (editable) {
            input = editor; input.setVisibility(VISIBLE); findViewById(R.id.recipe_search_hint).setVisibility(GONE);
            input.setText(initial); input.setOnEditorActionListener((v, action, event) -> {
                if (action == EditorInfo.IME_ACTION_SEARCH) { search.accept(input.getText().toString()); return true; } return false;
            });
        } else {
            if (editor != null) removeView(editor);
            input = null; setFocusable(true); setOnClickListener(v -> search.accept(""));
        }
        findViewById(R.id.recipe_search_submit).setSelected(true);
        findViewById(R.id.recipe_search_submit).setOnClickListener(v -> search.accept(input == null ? "" : input.getText().toString()));
    }
    public EditText input() { return input; }
}
