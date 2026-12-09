package gc.cp.jsj.feature.recipe;

import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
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
    RecipeMainView(Context context, Bundle restored, Runnable ready, java.util.function.Consumer<String> pageChanged,
                   RecipeImageLoader imageLoader) {
        super(context); ui = new RecipeUi(context); this.ready = ready; this.pageChanged = pageChanged; pendingState = restored;
        setBackgroundColor(0xffffffff);
        tabStates = restored != null && restored.getBundle("tabs") != null ? new Bundle(restored.getBundle("tabs")) : new Bundle();
        selectedTab = restored == null ? 0 : Math.max(0, Math.min(3, restored.getInt("selected_tab")));
        data = new RecipeRepository(context); images = imageLoader;
        LayoutInflater.from(context).inflate(R.layout.recipe_main, this, true);
        content = findViewById(R.id.recipe_content); tabs = findViewById(R.id.recipe_tabs);
        tabDivider = findViewById(R.id.recipe_tab_divider); createTabs(); load();
    }
    private void load() {
        content.removeAllViews(); ProgressBar progress = new ProgressBar(getContext());
        FrameLayout.LayoutParams size = new FrameLayout.LayoutParams(ui.dp(32), ui.dp(32), Gravity.CENTER); content.addView(progress, size);
        data.load(() -> {
            loaded = true; restoreRoutes(); showCurrent(); ready.run();
        }, error -> {
            content.removeAllViews(); LinearLayout failure = ui.column(); ui.padded(failure);
            failure.addView(ui.text(R.string.recipe_load_error, 17, false)); failure.addView(ui.button(R.string.reload, this::load));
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
            final int index = i; LinearLayout button = ui.column(); button.setGravity(Gravity.CENTER); button.setMinimumHeight(ui.dp(62));
            button.setPadding(0, ui.dp(8), 0, ui.dp(6));
            button.setContentDescription(getContext().getString(TITLES[i])); button.setFocusable(true); button.setBackground(ui.background(0xffffffff));
            ImageView image = new ImageView(getContext()); image.setImageResource(ICONS[i]); image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            button.addView(image, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
            TextView caption = ui.text(TITLES[i], 12, false); caption.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams captionSize = new LinearLayout.LayoutParams(-1, -2); captionSize.topMargin = ui.dp(5);
            button.addView(caption, captionSize); button.setOnClickListener(v -> selectTab(index));
            tabs.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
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
        capture(); if (!routes.isEmpty()) tabStates.putBundle(TABS[selectedTab].name(), pageStates.get(0));
        selectedTab = tab; routes.clear(); pageStates.clear(); routes.add(new RecipeRoute(TABS[tab])); pageStates.add(tabStates.getBundle(TABS[tab].name()));
        showCurrent(); updateTabs();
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
