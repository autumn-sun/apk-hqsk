package gc.cp.jsj.feature.recipe;

import gc.cp.jsj.feature.recipe.data.model.LibraryState;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public final class LibraryStateTest {
    @Test public void workerSnapshotIsIsolatedFromLaterUiChanges() {
        LibraryState state = new LibraryState(); state.toggleFavorite("pasta"); state.search("面"); state.addShopping("番茄", "蔬菜");
        LibraryState snapshot = state.copy(); state.clearFavorites(); state.clearSearches(); state.toggleShopping(state.shopping().get(0).id());
        assertTrue(snapshot.isFavorite("pasta")); assertEquals(1, snapshot.searches().size()); assertFalse(snapshot.shopping().get(0).completed());
        assertTrue(state.favorites().isEmpty()); assertTrue(state.shopping().get(0).completed());
    }
    @Test public void favoriteHistorySearchAndShoppingSurvivePersistenceRoundTrip() throws Exception {
        LibraryState state = new LibraryState(); state.toggleFavorite("pasta"); state.toggleFavorite("ramen");
        state.visit("pasta"); state.visit("ramen"); state.visit("pasta"); state.search(" 鸡肉 ");
        state.addShopping(" 番茄 3 个 ", "蔬菜"); String id = state.shopping().get(0).id(); state.toggleShopping(id);
        LibraryState restored = LibraryState.fromJson(state.toJson());
        assertEquals(Arrays.asList("ramen", "pasta"), restored.favorites()); assertEquals(Arrays.asList("pasta", "ramen"), restored.history());
        assertEquals(Collections.singletonList("鸡肉"), restored.searches()); assertEquals("番茄 3 个", restored.shopping().get(0).text());
        assertTrue(restored.shopping().get(0).completed()); assertEquals(id, restored.shopping().get(0).id());
    }
    @Test public void historyAndSearchAreDeduplicatedRecentFirstAndBounded() {
        LibraryState state = new LibraryState();
        for (int i = 0; i < 150; i++) { state.visit("id" + i); state.search("key" + i); }
        state.visit("id80"); state.search("key140"); state.search("  "); state.search(null);
        assertEquals(100, state.history().size()); assertEquals("id80", state.history().get(0));
        assertEquals(20, state.searches().size()); assertEquals("key140", state.searches().get(0));
        assertEquals(100, new HashSet<>(state.history()).size());
    }
    @Test public void togglesAndClearingAffectOnlyTheRequestedCollection() throws Exception {
        LibraryState state = new LibraryState(); assertTrue(state.toggleFavorite("pasta")); assertFalse(state.toggleFavorite("pasta"));
        state.visit("pasta"); state.search("面"); state.toggleFavorite("ramen"); state.clearHistory();
        assertTrue(state.history().isEmpty()); assertTrue(state.isFavorite("ramen")); assertFalse(state.searches().isEmpty());
        state.clearFavorites(); state.clearSearches(); LibraryState restored = LibraryState.fromJson(state.toJson());
        assertTrue(restored.favorites().isEmpty()); assertTrue(restored.searches().isEmpty());
    }
    @Test public void shoppingIdsDoNotCollideAndCompletedCleanupKeepsPendingItems() {
        LibraryState state = new LibraryState(); state.addShopping("番茄", "蔬菜"); state.addShopping("番茄", "蔬菜"); state.addShopping("", "其他");
        String first = state.shopping().get(0).id(), second = state.shopping().get(1).id(); assertNotEquals(first, second);
        state.toggleShopping(first); state.clearCompleted(); assertEquals(1, state.shopping().size()); assertEquals(second, state.shopping().get(0).id());
        state.removeShopping(second); assertTrue(state.shopping().isEmpty());
    }
    @Test public void savedSnapshotIsNotMutatedByLaterChanges() throws Exception {
        LibraryState state = new LibraryState(); state.toggleFavorite("pasta"); String snapshot = state.toJson(); state.toggleFavorite("pasta");
        assertTrue(LibraryState.fromJson(snapshot).isFavorite("pasta")); assertFalse(state.isFavorite("pasta"));
    }
}
