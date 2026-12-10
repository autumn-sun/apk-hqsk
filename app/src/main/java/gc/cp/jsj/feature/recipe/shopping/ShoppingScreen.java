package gc.cp.jsj.feature.recipe.shopping;

import gc.cp.jsj.feature.recipe.common.util.ImmutableLists;
import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.model.LibraryState.ShoppingItem;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.RecipeNavigator;
import java.util.*;

public final class ShoppingScreen extends RecipeScreen {
    private final EditText input;
    private final Spinner category;
    private final TextView count;
    private final ListView list;
    private final RecipeTagAdapter filters;
    private final ItemsAdapter adapter = new ItemsAdapter();
    private List<ShoppingItem> visible = Collections.emptyList();
    private final String[] categories;
    private int selectedFilter;
    public ShoppingScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_shopping); header(R.string.recipe_shopping, true);
        categories = getResources().getStringArray(R.array.recipe_shopping_categories);
        selectedFilter = Math.max(0, Math.min(categories.length, this.state.getInt("filter")));
        input = findViewById(R.id.recipe_shopping_input); input.setText(this.state.getString("draft", ""));
        category = findViewById(R.id.recipe_shopping_category);
        category.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, categories));
        category.setSelection(Math.max(0, Math.min(categories.length - 1, this.state.getInt("category"))));
        findViewById(R.id.recipe_shopping_add).setSelected(true);
        findViewById(R.id.recipe_shopping_add).setOnClickListener(v -> {
            if (input.getText().toString().trim().isEmpty()) { ui.toast(R.string.recipe_shopping_invalid); return; }
            data.library.addShopping(input.getText().toString(), categories[category.getSelectedItemPosition()]); input.setText(""); saveLibrary(); refresh();
        });
        List<String> labels = new ArrayList<>(); labels.add(context.getString(R.string.recipe_all)); Collections.addAll(labels, categories);
        androidx.recyclerview.widget.RecyclerView filterList = findViewById(R.id.recipe_shopping_filters);
        filters = new RecipeTagAdapter(filterList, labels, selectedFilter, this::selectFilter); filterList.scrollToPosition(selectedFilter);
        findViewById(R.id.recipe_shopping_save).setSelected(true);
        count = findViewById(R.id.recipe_shopping_count); list = findViewById(R.id.recipe_list); list.setAdapter(adapter);
        TextView empty = findViewById(R.id.recipe_list_empty); empty.setText(R.string.recipe_shopping_empty); list.setEmptyView(empty);
        findViewById(R.id.recipe_shopping_completed).setOnClickListener(v -> { data.library.clearCompleted(); saveLibrary(); refresh(); });
        findViewById(R.id.recipe_shopping_save).setOnClickListener(v -> data.save(() -> ui.toast(R.string.recipe_saved), error -> ui.toast(R.string.recipe_save_error)));
        refresh(); list.post(() -> list.setSelectionFromTop(this.state.getInt("list_position"), this.state.getInt("list_offset")));
    }
    private void selectFilter(int index) { selectedFilter = index; filters.select(index); refresh(); list.setSelection(0); }
    private void refresh() {
        List<ShoppingItem> all = data.library.shopping(); int completed = 0; List<ShoppingItem> filtered = new ArrayList<>();
        for (ShoppingItem item : all) {
            if (item.completed()) completed++;
            if (selectedFilter == 0 || item.category().equals(categories[selectedFilter - 1])) filtered.add(item);
        }
        visible = ImmutableLists.copyOf(filtered); count.setText(getContext().getString(R.string.recipe_shopping_count, all.size(), completed)); adapter.notifyDataSetChanged();
    }
    private final class ItemsAdapter extends BaseAdapter {
        @Override public int getCount() { return visible.size(); }
        @Override public ShoppingItem getItem(int position) { return visible.get(position); }
        @Override public long getItemId(int position) { return position; }
        private final class Holder {
            final View row;
            final CheckBox box;
            final TextView name, categoryLabel;
            String id;
            Holder(ViewGroup parent) {
                row = LayoutInflater.from(getContext()).inflate(R.layout.recipe_item_shopping, parent, false);
                box = row.findViewById(R.id.recipe_shopping_check); name = row.findViewById(R.id.recipe_shopping_name); categoryLabel = row.findViewById(R.id.recipe_shopping_label);
                box.setOnClickListener(v -> { data.library.toggleShopping(id); saveLibrary(); refresh(); });
                row.findViewById(R.id.recipe_shopping_delete).setOnClickListener(v -> { data.library.removeShopping(id); saveLibrary(); refresh(); }); row.setTag(this);
            }
        }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            ShoppingItem item = getItem(position); Holder holder = recycled != null && recycled.getTag() instanceof Holder
                    ? (Holder) recycled.getTag() : new Holder(parent);
            holder.id = item.id(); holder.box.setChecked(item.completed()); holder.box.setContentDescription(item.text()); holder.name.setText(item.text());
            holder.categoryLabel.setText(item.category()); holder.name.setTextColor(ui.color(item.completed() ? R.color.recipe_muted : R.color.recipe_ink));
            int flags = holder.name.getPaintFlags(); holder.name.setPaintFlags(item.completed()
                    ? flags | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG : flags & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            return holder.row;
        }
    }
    @Override public Bundle saveState() {
        Bundle saved = super.saveState(); saved.putString("draft", input.getText().toString()); saved.putInt("category", category.getSelectedItemPosition());
        saved.putInt("filter", selectedFilter); saved.putInt("list_position", list.getFirstVisiblePosition());
        saved.putInt("list_offset", list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop()); return saved;
    }
}
