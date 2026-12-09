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
    private final LinearLayout filters;
    private final ItemsAdapter adapter = new ItemsAdapter();
    private List<ShoppingItem> visible = Collections.emptyList();
    private final String[] categories;
    private int selectedFilter;
    public ShoppingScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); header(R.string.recipe_shopping, true);
        categories = getResources().getStringArray(R.array.recipe_shopping_categories);
        selectedFilter = Math.max(0, Math.min(categories.length, this.state.getInt("filter")));
        LinearLayout top = ui.column(); top.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), 0);
        LinearLayout form = ui.card();
        input = new EditText(context); input.setSingleLine(true); input.setTextSize(15); input.setHint(R.string.recipe_shopping_hint);
        input.setBackground(ui.background(ui.color(R.color.recipe_paper))); input.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        input.setText(this.state.getString("draft", "")); form.addView(input);
        LinearLayout controls = ui.row(); category = new Spinner(context);
        ArrayAdapter<String> choices = new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, categories) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView value = recycled instanceof TextView ? (TextView) recycled : ui.text("", 14, false);
                value.setText(getItem(position)); value.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); return value;
            }
        };
        category.setAdapter(choices); category.setBackground(ui.background(ui.color(R.color.recipe_paper)));
        category.setSelection(Math.max(0, Math.min(categories.length - 1, this.state.getInt("category"))));
        controls.addView(category, new LayoutParams(0, ui.dp(48), 1));
        Button add = ui.button(R.string.recipe_shopping_add, () -> {
            if (input.getText().toString().trim().isEmpty()) { ui.toast(R.string.recipe_shopping_invalid); return; }
            data.library.addShopping(input.getText().toString(), categories[category.getSelectedItemPosition()]); input.setText(""); saveLibrary(); refresh();
        }); ui.select(add, true); LayoutParams addSize = new LayoutParams(ui.dp(88), ui.dp(48)); addSize.leftMargin = ui.dp(12); controls.addView(add, addSize);
        ui.add(form, controls, 12); top.addView(form); filters = ui.column(); ui.add(top, filters, 18);
        count = ui.muted("", 12); ui.add(top, count, 14); addView(top);
        FrameLayout frame = new FrameLayout(context); list = new ListView(context); list.setAdapter(adapter);
        list.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(24)); list.setClipToPadding(false); list.setVerticalScrollBarEnabled(false);
        list.setDivider(new android.graphics.drawable.ColorDrawable(ui.color(R.color.recipe_paper))); list.setDividerHeight(ui.dp(12));
        TextView empty = ui.muted(context.getText(R.string.recipe_shopping_empty), 14); empty.setGravity(Gravity.CENTER); empty.setPadding(ui.dp(24), 0, ui.dp(24), 0);
        frame.addView(list, new FrameLayout.LayoutParams(-1, -1)); frame.addView(empty, new FrameLayout.LayoutParams(-1, -1)); list.setEmptyView(empty);
        addView(frame, new LayoutParams(-1, 0, 1));
        LinearLayout actions = ui.row(); actions.setBackgroundColor(0xffffffff); actions.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        actions.addView(ui.button(R.string.recipe_shopping_completed, () -> { data.library.clearCompleted(); saveLibrary(); refresh(); }), new LayoutParams(0, ui.dp(48), 1));
        Button save = ui.button(R.string.recipe_shopping_save, () -> data.save(() -> ui.toast(R.string.recipe_saved), error -> ui.toast(R.string.recipe_save_error))); ui.select(save, true);
        LayoutParams saveSize = new LayoutParams(0, ui.dp(48), 1); saveSize.leftMargin = ui.dp(12); actions.addView(save, saveSize); addView(actions);
        renderFilters(); refresh(); list.post(() -> list.setSelectionFromTop(this.state.getInt("list_position"), this.state.getInt("list_offset")));
    }
    private void renderFilters() {
        filters.removeAllViews(); LinearLayout row = ui.row();
        for (int i = 0; i <= categories.length; i++) {
            final int index = i; String label = i == 0 ? getContext().getString(R.string.recipe_all) : categories[i - 1];
            row.addView(ui.chip(label, selectedFilter == i, () -> { selectedFilter = index; renderFilters(); refresh(); }));
        }
        filters.addView(ui.chips(row));
    }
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
            final LinearLayout row = ui.row(), description = ui.column();
            final CheckBox box = new CheckBox(getContext());
            final TextView name = ui.text("", 15, false), categoryLabel = ui.muted("", 12);
            String id;
            Holder() {
                row.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12)); row.setBackgroundResource(R.drawable.recipe_card);
                box.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.recipe_accent)));
                box.setOnClickListener(v -> { data.library.toggleShopping(id); saveLibrary(); refresh(); }); row.addView(box, new LayoutParams(ui.dp(44), ui.dp(48)));
                description.addView(name); ui.add(description, categoryLabel, 6); row.addView(description, new LayoutParams(0, -2, 1));
                row.addView(ui.iconButton(R.drawable.ic_recipe_delete, R.string.recipe_delete, () -> {
                    data.library.removeShopping(id); saveLibrary(); refresh();
                }), new LayoutParams(ui.dp(44), ui.dp(44))); row.setTag(this);
            }
        }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            ShoppingItem item = getItem(position); Holder holder = recycled != null && recycled.getTag() instanceof Holder
                    ? (Holder) recycled.getTag() : new Holder();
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
