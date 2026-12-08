package gc.cp.jsj.feature.recipe.data.model;

import gc.cp.jsj.feature.recipe.common.util.ImmutableLists;

import org.json.*;
import java.util.*;

/** Main-thread state. Persistence receives a JSON snapshot, never mutable UI collections. */
public final class LibraryState {
    public record ShoppingItem(String id, String text, String category, boolean completed) {}
    private final LinkedHashSet<String> favorites = new LinkedHashSet<>();
    private final List<String> history = new ArrayList<>(), searches = new ArrayList<>();
    private final List<ShoppingItem> shopping = new ArrayList<>();

    /** Cheap call-time snapshot; JSON encoding can then run on the storage worker. */
    public LibraryState copy() {
        LibraryState snapshot = new LibraryState(); snapshot.favorites.addAll(favorites); snapshot.history.addAll(history);
        snapshot.searches.addAll(searches); snapshot.shopping.addAll(shopping); return snapshot;
    }

    public boolean isFavorite(String id) { return favorites.contains(id); }
    public boolean toggleFavorite(String id) {
        if (favorites.remove(id)) return false;
        favorites.add(id); return true;
    }
    public List<String> favorites() { var result = new ArrayList<>(favorites); Collections.reverse(result); return result; }
    public List<String> history() { return ImmutableLists.copyOf(history); }
    public List<String> searches() { return ImmutableLists.copyOf(searches); }
    public List<ShoppingItem> shopping() { return ImmutableLists.copyOf(shopping); }
    public void visit(String id) { moveFirst(history, id, 100); }
    public void search(String keyword) { moveFirst(searches, keyword, 20); }
    public void clearHistory() { history.clear(); }
    public void clearSearches() { searches.clear(); }
    public void clearFavorites() { favorites.clear(); }
    private static void moveFirst(List<String> list, String value, int limit) {
        value = value == null ? "" : value.trim();
        if (value.isEmpty()) return;
        list.remove(value); list.add(0, value);
        while (list.size() > limit) list.remove(list.size() - 1);
    }
    public void addShopping(String text, String category) {
        if (text == null || text.trim().isEmpty()) return;
        shopping.add(new ShoppingItem(UUID.randomUUID().toString(), text.trim(), category, false));
    }
    public void toggleShopping(String id) {
        for (int i = 0; i < shopping.size(); i++) {
            ShoppingItem item = shopping.get(i);
            if (item.id.equals(id)) shopping.set(i, new ShoppingItem(id, item.text, item.category, !item.completed));
        }
    }
    public void removeShopping(String id) { shopping.removeIf(item -> item.id.equals(id)); }
    public void clearCompleted() { shopping.removeIf(ShoppingItem::completed); }

    public String toJson() {
        try {
            JSONArray items = new JSONArray();
            for (ShoppingItem item : shopping) items.put(new JSONObject().put("id", item.id)
                    .put("text", item.text).put("category", item.category).put("completed", item.completed));
            return new JSONObject().put("favorites", new JSONArray(favorites)).put("history", new JSONArray(history))
                    .put("searches", new JSONArray(searches)).put("shopping", items).toString();
        } catch (JSONException error) { throw new IllegalStateException(error); }
    }
    public static LibraryState fromJson(String json) throws JSONException {
        LibraryState state = new LibraryState();
        if (json == null || json.isEmpty()) return state;
        JSONObject data = new JSONObject(json);
        read(data.optJSONArray("favorites"), state.favorites);
        read(data.optJSONArray("history"), state.history);
        read(data.optJSONArray("searches"), state.searches);
        JSONArray items = data.optJSONArray("shopping");
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || item.optString("id").isEmpty() || item.optString("text").isEmpty()) continue;
            state.shopping.add(new ShoppingItem(item.getString("id"), item.getString("text"),
                    item.optString("category", "其他"), item.optBoolean("completed")));
        }
        return state;
    }
    private static void read(JSONArray array, Collection<String> target) {
        if (array != null) for (int i = 0; i < array.length(); i++) {
            String value = array.optString(i, "").trim();
            if (!value.isEmpty() && !target.contains(value)) target.add(value);
        }
    }
}
