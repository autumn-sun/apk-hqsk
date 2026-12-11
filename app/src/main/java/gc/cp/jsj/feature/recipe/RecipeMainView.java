package gc.cp.jsj.feature.recipe;

import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.logging.OperationTimer;
import gc.cp.jsj.feature.recipe.agreement.AgreementScreen;
import gc.cp.jsj.feature.recipe.category.CategoryScreen;
import gc.cp.jsj.feature.recipe.collection.CollectionScreen;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.detail.DetailScreen;
import gc.cp.jsj.feature.recipe.health.HealthScreen;
import gc.cp.jsj.feature.recipe.history.HistoryScreen;
import gc.cp.jsj.feature.recipe.home.HomeScreen;
import gc.cp.jsj.feature.recipe.navigation.*;
import gc.cp.jsj.feature.recipe.profile.ProfileScreen;
import gc.cp.jsj.feature.recipe.search.SearchScreen;
import gc.cp.jsj.feature.recipe.shopping.ShoppingScreen;
import java.util.*;

/** Owns native page navigation and saved view state, not feature business rules. */
public final class RecipeMainView extends FrameLayout implements RecipeNavigator, AutoCloseable {
    private static final RecipeRoute.Page[] TABS = {RecipeRoute.Page.HOME, RecipeRoute.Page.CATEGORY, RecipeRoute.Page.HEALTH, RecipeRoute.Page.PROFILE};
    private static final int[] TITLES = {R.string.home, R.string.categories, R.string.health, R.string.profile};
    private static final int[] ICONS = {R.drawable.ic_home, R.drawable.ic_categories, R.drawable.ic_health, R.drawable.ic_profile};
    private final RecipeRepository data;
    private final RecipeImageLoader images;
    private final RecipeUi ui;
    private final Runnable ready;
    private final java.util.function.Consumer<String> pageChanged;
    private final java.util.function.IntConsumer tabChanged;
    private final FrameLayout content;
    private final LinearLayout tabs;
    private final View tabDivider;
    private final List<RecipeRoute> routes = new ArrayList<>();
    private final List<Bundle> pageStates = new ArrayList<>();
    private final Bundle tabStates;
    private final EnumMap<RecipeRoute.Page, RecipeScreen> rootScreens = new EnumMap<>(RecipeRoute.Page.class);
    private Bundle pendingState;
    private RecipeScreen screen;
    private int selectedTab;
    private boolean closed, loaded;
    private boolean rootPage = true;
    private final android.graphics.Paint insetPaint = new android.graphics.Paint();

    public RecipeMainView(Context context, Bundle restored, Runnable ready, java.util.function.Consumer<String> pageChanged) {
        this(context, restored, ready, pageChanged, new RecipeImageLoader(context));
    }
    public RecipeMainView(Context context, Bundle restored, Runnable ready, java.util.function.Consumer<String> pageChanged,
                          java.util.function.IntConsumer tabChanged) {
        this(context, restored, ready, pageChanged, new RecipeImageLoader(context), tabChanged);
    }
    RecipeMainView(Context context, Bundle restored, Runnable ready, java.util.function.Consumer<String> pageChanged,
                   RecipeImageLoader imageLoader) {
        this(context, restored, ready, pageChanged, imageLoader, ignored -> {});
    }
    RecipeMainView(Context context, Bundle restored, Runnable ready, java.util.function.Consumer<String> pageChanged,
                   RecipeImageLoader imageLoader, java.util.function.IntConsumer tabChanged) {
        super(context); ui = new RecipeUi(context); this.ready = ready; this.pageChanged = pageChanged; pendingState = restored;
        this.tabChanged = tabChanged;
        setBackgroundColor(0xffffffff);
        tabStates = restored != null && restored.getBundle("tabs") != null ? new Bundle(restored.getBundle("tabs")) : new Bundle();
        selectedTab = restored == null ? 0 : Math.max(0, Math.min(3, restored.getInt("selected_tab")));
        data = new RecipeRepository(context); images = imageLoader;
        LayoutInflater.from(context).inflate(R.layout.recipe_main, this, true);
        content = findViewById(R.id.recipe_content); tabs = findViewById(R.id.recipe_tabs);
        tabDivider = findViewById(R.id.recipe_tab_divider); createTabs();
        // Build the fixed home layout before JSON decoding finishes, then bind its data onShown().
        if (restored == null) {
            HomeScreen home = new HomeScreen(context, data, this, images, null); rootScreens.put(RecipeRoute.Page.HOME, home);
            screen = home; content.addView(home, new FrameLayout.LayoutParams(-1, -1));
        }
        load();
    }
    private void load() {
        if (content.getChildCount() == 0) {
            LayoutInflater.from(getContext()).inflate(R.layout.recipe_loading, content, true);
        }
        data.load(() -> {
            OperationTimer binding = OperationTimer.start(AppLog.Category.RECIPE, "content.bind");
            loaded = true; restoreRoutes(); binding.mark("routes.restored");
            showCurrent(); binding.mark("page.created");
            ready.run(); binding.mark("ready.notified");
        }, error -> {
            content.removeAllViews(); View failure = LayoutInflater.from(getContext()).inflate(R.layout.recipe_load_error, content, false);
            failure.findViewById(R.id.recipe_load_retry).setOnClickListener(v -> load());
            content.addView(failure); ready.run();
        });
    }
    @SuppressWarnings("deprecation")
    private void restoreRoutes() {
        ArrayList<Bundle> saved = pendingState == null ? null : pendingState.getParcelableArrayList("routes");
        if (saved != null) for (Bundle entry : saved) {
            if (routes.size() >= 24) break;
            routes.add(RecipeRoute.restore(entry)); pageStates.add(entry.getBundle("view"));
        }
        if (routes.isEmpty()) { routes.add(new RecipeRoute(TABS[selectedTab])); pageStates.add(tabStates.getBundle(TABS[selectedTab].name())); }
        pendingState = null;
    }
    private void createTabs() {
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            View button = LayoutInflater.from(getContext()).inflate(R.layout.recipe_tab_item, tabs, false);
            button.setContentDescription(getContext().getString(TITLES[i]));
            ((ImageView) button.findViewById(R.id.recipe_tab_icon)).setImageResource(ICONS[i]);
            ((TextView) button.findViewById(R.id.recipe_tab_caption)).setText(TITLES[i]);
            button.setOnClickListener(v -> selectTab(index)); tabs.addView(button);
        } updateTabs();
    }
    private void updateTabs() {
        for (int i = 0; i < tabs.getChildCount(); i++) {
            LinearLayout tab = (LinearLayout) tabs.getChildAt(i); boolean selected = i == selectedTab; tab.setSelected(selected);
            int color = ui.color(selected ? R.color.recipe_accent : R.color.recipe_muted);
            ((ImageView) tab.getChildAt(0)).setColorFilter(color); ((TextView) tab.getChildAt(1)).setTextColor(color);
        }
    }
    private void capture() {
        if (screen != null && !pageStates.isEmpty()) pageStates.set(pageStates.size() - 1, screen.saveState());
    }
    private void selectTab(int tab) {
        if (!loaded || closed) return;
        if (tab == selectedTab && routes.size() == 1) return;
        boolean changed = tab != selectedTab;
        capture(); if (!routes.isEmpty()) tabStates.putBundle(TABS[selectedTab].name(), pageStates.get(0));
        selectedTab = tab; routes.clear(); pageStates.clear(); routes.add(new RecipeRoute(TABS[tab])); pageStates.add(tabStates.getBundle(TABS[tab].name()));
        showCurrent(); updateTabs();
        if (changed) tabChanged.accept(tab);
    }
    @Override public void open(RecipeRoute route) {
        if (!loaded || closed || routes.size() >= 24) return;
        capture(); routes.add(route); pageStates.add(null); showCurrent(1);
    }
    @Override public boolean back() {
        if (!loaded) return false;
        if (screen != null && screen.handleBack()) return true;
        if (routes.size() > 1) { routes.remove(routes.size() - 1); pageStates.remove(pageStates.size() - 1); showCurrent(-1); return true; }
        if (selectedTab != 0) { selectTab(0); return true; } return false;
    }
    private void showCurrent() {
        showCurrent(0);
    }
    private void showCurrent(int direction) {
        long started = android.os.SystemClock.elapsedRealtimeNanos();
        if (screen != null) {
            screen.animate().cancel();
            if (!rootScreens.containsValue(screen)) screen.close();
        }
        content.removeAllViews();
        boolean root = routes.size() == 1;
        rootPage = root; invalidate();
        tabs.setVisibility(root ? VISIBLE : GONE); tabDivider.setVisibility(root ? VISIBLE : GONE);
        RecipeRoute route = routes.get(routes.size() - 1); Bundle saved = pageStates.get(pageStates.size() - 1); Context context = getContext();
        RecipeScreen cached = root ? rootScreens.get(route.page()) : null;
        screen = cached != null ? cached : switch (route.page()) {
            case HOME -> new HomeScreen(context, data, this, images, saved);
            case CATEGORY -> new CategoryScreen(context, data, this, images, saved);
            case HEALTH -> new HealthScreen(context, data, this, images, saved);
            case PROFILE -> new ProfileScreen(context, data, this, images, saved);
            case SEARCH -> new SearchScreen(context, data, this, images, saved, route.argument());
            case DETAIL -> new DetailScreen(context, data, this, images, saved, route.argument());
            case COLLECTION -> new CollectionScreen(context, data, this, images, saved);
            case HISTORY -> new HistoryScreen(context, data, this, images, saved);
            case SHOPPING -> new ShoppingScreen(context, data, this, images, saved);
            case AGREEMENT -> new AgreementScreen(context, data, this, images, saved, "privacy".equals(route.argument()));
        };
        if (root && cached == null) rootScreens.put(route.page(), screen);
        screen.setAlpha(1); screen.setTranslationX(0); screen.onShown();
        content.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        if (direction != 0 && isLaidOut()) {
            screen.setTranslationX(direction * ui.dp(24)); screen.setAlpha(.7f);
            screen.animate().translationX(0).alpha(1).setDuration(180)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        pageChanged.accept("/recipe/" + route.page().name().toLowerCase(Locale.ROOT));
        gc.cp.jsj.logging.AppLog.d(gc.cp.jsj.logging.AppLog.Category.RECIPE, "page.show",
                "page=" + route.page() + " reused=" + (cached != null) + " createAndAttachMs="
                        + ((android.os.SystemClock.elapsedRealtimeNanos() - started) / 1_000_000d));
    }
    public Bundle saveState() {
        if (!loaded) return pendingState;
        capture(); Bundle saved = new Bundle(); saved.putInt("selected_tab", selectedTab); saved.putBundle("tabs", tabStates);
        for (var root : rootScreens.entrySet()) tabStates.putBundle(root.getKey().name(), root.getValue().saveState());
        ArrayList<Bundle> entries = new ArrayList<>();
        for (int i = 0; i < routes.size(); i++) { Bundle entry = routes.get(i).save(); entry.putBundle("view", pageStates.get(i)); entries.add(entry); }
        saved.putParcelableArrayList("routes", entries); return saved;
    }
    public void onForeground() { if (screen instanceof HealthScreen health) health.refreshDay(); }
    @Override protected void onDraw(android.graphics.Canvas canvas) {
        super.onDraw(canvas); insetPaint.setColor(rootPage ? ui.color(R.color.recipe_header_top) : 0xffffffff);
        canvas.drawRect(0, 0, getWidth(), getPaddingTop(), insetPaint);
    }
    @Override public void close() {
        if (closed) return; closed = true;
        if (screen != null) { screen.animate().cancel(); if (!rootScreens.containsValue(screen)) screen.close(); }
        for (RecipeScreen root : rootScreens.values()) { root.animate().cancel(); root.close(); }
        rootScreens.clear(); images.close(); data.close();
    }
}
