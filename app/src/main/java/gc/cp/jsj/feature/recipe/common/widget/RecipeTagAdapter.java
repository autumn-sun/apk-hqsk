package gc.cp.jsj.feature.recipe.common.widget;

import android.view.*;
import android.widget.TextView;
import androidx.recyclerview.widget.*;
import gc.cp.jsj.R;
import java.util.*;
import java.util.function.IntConsumer;

/** Only visible horizontal filters create views; selection updates the old and new items. */
public final class RecipeTagAdapter extends RecyclerView.Adapter<RecipeTagAdapter.Holder> {
    private final List<String> labels;
    private final IntConsumer click;
    private int selected;
    public RecipeTagAdapter(RecyclerView view, List<String> labels, int selected, IntConsumer click) {
        this.labels = new ArrayList<>(labels); this.selected = selected; this.click = click; setHasStableIds(true);
        view.setLayoutManager(new LinearLayoutManager(view.getContext(), RecyclerView.HORIZONTAL, false));
        view.setItemAnimator(null); view.setHasFixedSize(true); view.setAdapter(this);
    }
    public void select(int index) {
        if (index == selected) return;
        int previous = selected; selected = index;
        if (previous >= 0) notifyItemChanged(previous); notifyItemChanged(selected);
    }
    @Override public long getItemId(int position) { return position; }
    @Override public int getItemCount() { return labels.size(); }
    @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
        return new Holder((TextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.recipe_item_chip, parent, false));
    }
    @Override public void onBindViewHolder(Holder holder, int position) {
        holder.text.setText(labels.get(position)); new RecipeUi(holder.text.getContext()).selectChip(holder.text, position == selected);
    }
    final class Holder extends RecyclerView.ViewHolder {
        final TextView text;
        Holder(TextView text) { super(text); this.text = text; text.setOnClickListener(v -> {
            int position = getBindingAdapterPosition(); if (position != RecyclerView.NO_POSITION) click.accept(position);
        }); }
    }
}
