package gc.cp.jsj.feature.recipe;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Looper;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.MainActivity;
import gc.cp.jsj.feature.recipe.agreement.*;
import gc.cp.jsj.feature.recipe.common.widget.RecipeScreen;
import gc.cp.jsj.feature.recipe.data.local.*;
import gc.cp.jsj.feature.recipe.data.model.LibraryState;
import gc.cp.jsj.feature.recipe.navigation.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Host-side Android integration tests: no OAID SDK, network calls, APK or phone is involved. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class NativeRecipeTest {
    private ActivityController<Activity> controller;
    private Activity activity;
    private RecipeMainView main;
    private final List<String> pages = new ArrayList<>();
    private final List<Integer> tabChanges = new ArrayList<>();

    @Before public void setup() throws Exception {
        controller = Robolectric.buildActivity(Activity.class).setup(); activity = controller.get(); activity.setTheme(R.style.AppTheme);
        activity.deleteDatabase("recipe_library.db"); activity.getSharedPreferences("recipe_preferences", 0).edit().clear().commit();
        create(null);
    }
    private void create(Bundle state) throws Exception {
        AtomicBoolean ready = new AtomicBoolean();
        var images = new gc.cp.jsj.feature.recipe.common.widget.RecipeImageLoader(
                java.util.concurrent.Executors.newSingleThreadExecutor(), (url, size) -> null);
        main = new RecipeMainView(activity, state, () -> ready.set(true), pages::add, images, tabChanges::add);
        activity.setContentView(main);
        long deadline = System.nanoTime() + 15_000_000_000L;
        while (!ready.get() && System.nanoTime() < deadline) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10); }
        shadowOf(Looper.getMainLooper()).idle(); assertTrue("Local content should load", ready.get());
        assertNotNull(find(main, view -> view instanceof RecipeScreen));
    }
    @After public void teardown() throws Exception {
        if (main != null) main.close(); if (controller != null) controller.pause().stop().destroy();
        gc.cp.jsj.testing.RecipeStorageIdle.await();
    }
    @Test public void allFourTabsAreNativeAndBackReturnsToHome() {
        assertNull(find(main, v -> v instanceof WebView));
        LinearLayout tabs = main.findViewById(R.id.recipe_tabs);
        for (int i = 0; i < 4; i++) {
            tabs.getChildAt(i).performClick(); shadowOf(Looper.getMainLooper()).idle(); assertNull(find(main, v -> v instanceof WebView));
        }
        assertEquals("/recipe/profile", lastPage()); assertTrue(main.back()); assertEquals("/recipe/home", lastPage()); assertFalse(main.back());
    }
    @Test public void tabNotificationOnlyFiresForActualSwitchesNotDetailOrRepeatedSelection() {
        LinearLayout tabs = main.findViewById(R.id.recipe_tabs);
        assertTrue(tabChanges.isEmpty()); tabs.getChildAt(0).performClick(); assertTrue(tabChanges.isEmpty());
        tabs.getChildAt(1).performClick(); tabs.getChildAt(1).performClick();
        assertEquals(java.util.List.of(1),tabChanges);
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL,"pasta")); main.back();
        assertEquals(java.util.List.of(1),tabChanges);
        tabs.getChildAt(2).performClick(); assertEquals(java.util.List.of(1,2),tabChanges);
    }
    @Test public void rootTabsReuseTheirExistingViewsAndKeepHomeFilters() {
        RecipeScreen home = (RecipeScreen) find(main, view -> view instanceof RecipeScreen);
        View tag = homeTag("家常菜"); tag.performClick();
        LinearLayout tabs = main.findViewById(R.id.recipe_tabs);
        RecipeScreen[] roots = new RecipeScreen[4]; roots[0] = home;
        for (int i = 1; i < roots.length; i++) { tabs.getChildAt(i).performClick(); roots[i] = (RecipeScreen) find(main, view -> view instanceof RecipeScreen); }
        for (int pass = 0; pass < 3; pass++) for (int i = 0; i < roots.length; i++) {
            tabs.getChildAt(i).performClick(); assertSame(roots[i], find(main, view -> view instanceof RecipeScreen));
        }
        tabs.getChildAt(0).performClick(); assertSame(home, find(main, view -> view instanceof RecipeScreen));
        assertTrue(homeTag("家常菜").isSelected());
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta")); assertTrue(main.back());
        assertSame(home, find(main, view -> view instanceof RecipeScreen));
    }
    @Test public void categoryShowsOnlyOneGroupWithExplicitExpandAndPersistsGroupState() throws Exception {
        LinearLayout tabs = main.findViewById(R.id.recipe_tabs); tabs.getChildAt(1).performClick(); layoutPage();
        var tags = (gc.cp.jsj.feature.recipe.common.widget.FlowLayout) find(main, view -> view instanceof gc.cp.jsj.feature.recipe.common.widget.FlowLayout);
        assertEquals(8, tags.getChildCount()); assertNull(find(main, view -> view instanceof TextView && "成年人".contentEquals(((TextView) view).getText())));
        clickText(R.string.recipe_category_expand); assertTrue(tags.getChildCount() > 8); int allTags = tags.getChildCount();
        click(R.string.recipe_category_target); assertTrue(tags.getChildCount() <= 8);
        assertNotNull(find(main, view -> view instanceof TextView && "成年人".contentEquals(((TextView) view).getText())));
        click(R.string.recipe_category_tag); assertEquals(allTags, tags.getChildCount()); clickText(R.string.recipe_category_collapse); assertEquals(8, tags.getChildCount());
        click(R.string.recipe_category_target); tabs.getChildAt(0).performClick(); Bundle saved = main.saveState(); main.close(); create(saved);
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(1).performClick(); layoutPage();
        assertTrue(text(R.string.recipe_category_target).isSelected());
    }
    @Test public void unopenedHealthAndDetailSectionsDoNotCreateTheirHiddenControlsOrPhotos() {
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(2).performClick();
        assertNull(find(main, view -> view instanceof EditText)); assertNull(find(main, view -> view instanceof CheckBox));
        click(R.string.recipe_bmi); EditText height = (EditText) find(main, view -> view instanceof EditText); height.setText("181");
        click(R.string.recipe_water); assertNull(find(main, view -> view instanceof EditText)); click(R.string.recipe_bmi);
        assertSame(height, find(main, view -> view instanceof EditText)); assertEquals("181", height.getText().toString());
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta")); java.util.List<ImageView> photos = new java.util.ArrayList<>();
        collect(main, view -> view instanceof gc.cp.jsj.feature.recipe.common.widget.RoundedImageView, photos); assertEquals(1, photos.size());
        click(R.string.recipe_start_cook); photos.clear(); collect(main, view -> view instanceof gc.cp.jsj.feature.recipe.common.widget.RoundedImageView, photos); assertTrue(photos.size() > 1);
    }
    @Test public void categorySelectionAndSearchDraftSurviveDetailNavigationAndRecreation() throws Exception {
        LinearLayout tabs = main.findViewById(R.id.recipe_tabs); tabs.getChildAt(1).performClick();
        click(R.string.recipe_category_target); layoutPage();
        View tag = find(main, view -> view instanceof TextView && ((TextView) view).getText().toString().equals("成年人"));
        assertNotNull(tag); tag.performClick(); assertEquals("/recipe/search", lastPage());
        assertEquals("成年人", ((EditText) find(main, view -> view instanceof EditText)).getText().toString());
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta")); assertTrue(main.back());
        assertEquals("成年人", ((EditText) find(main, view -> view instanceof EditText)).getText().toString());
        assertTrue(main.back()); assertEquals("/recipe/category", lastPage());
        main.open(new RecipeRoute(RecipeRoute.Page.SEARCH));
        EditText input = (EditText) find(main, v -> v instanceof EditText); input.setText("意大利面"); click(R.string.recipe_search);
        input.setText("未提交的草稿"); Bundle saved = main.saveState(); main.close(); create(saved);
        input = (EditText) find(main, v -> v instanceof EditText); assertEquals("未提交的草稿", input.getText().toString());
        ListView list = (ListView) find(main, v -> v instanceof ListView); assertTrue(list.getAdapter().getCount() > 0); assertTrue(list.getAdapter().getCount() < 99);
    }
    @Test public void favoriteAndHistoryPersistAcrossImmediateViewRecreation() throws Exception {
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta")); click(R.string.recipe_favorite);
        Bundle saved = main.saveState(); main.close(); create(saved); assertNotNull(text(R.string.recipe_favorited));
        main.open(new RecipeRoute(RecipeRoute.Page.COLLECTION)); assertEquals(1, listCount());
        main.open(new RecipeRoute(RecipeRoute.Page.HISTORY)); assertEquals(1, listCount());
    }
    @Test public void ingredientChecksAndSelectedStepTabSurviveRecreation() throws Exception {
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta"));
        CheckBox ingredient = (CheckBox) find(main, v -> v instanceof CheckBox); ingredient.performClick(); click(R.string.recipe_start_cook);
        Bundle saved = main.saveState(); main.close(); create(saved);
        CheckBox restored = (CheckBox) find(main, v -> v instanceof CheckBox); assertTrue(restored.isChecked());
        assertFalse(restored.isShown());
    }
    @Test public void shoppingCanAddToggleAndDeleteLocally() throws Exception {
        main.open(new RecipeRoute(RecipeRoute.Page.SHOPPING));
        EditText input = (EditText) find(main, v -> v instanceof EditText); input.setText("西红柿"); click(R.string.recipe_shopping_add); assertEquals(1, listCount());
        Bundle saved = main.saveState(); main.close(); create(saved); assertEquals(1, listCount());
        ListView list = (ListView) find(main, v -> v instanceof ListView);
        View row = list.getAdapter().getView(0, null, list); CheckBox box = (CheckBox) find(row, v -> v instanceof CheckBox); box.performClick();
        click(R.string.recipe_shopping_completed); assertEquals(0, listCount());
    }
    @Test public void healthInputsAndWaterPersistLocallyAndResetOnFullDate() throws Exception {
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(2).performClick(); click(R.string.recipe_bmi);
        List<EditText> inputs = new ArrayList<>(); collect(main, v -> v instanceof EditText, inputs);
        inputs.get(0).setText("180"); inputs.get(1).setText("72"); click(R.string.recipe_calculate); click(R.string.recipe_water);
        CheckBox cup = (CheckBox) find(main, v -> v instanceof CheckBox); cup.performClick(); assertEquals(1, new RecipePreferences(activity).waterMask());
        Bundle saved = main.saveState(); main.close(); create(saved);
        assertTrue(((CheckBox) find(main, v -> v instanceof CheckBox)).isChecked());
        activity.getSharedPreferences("recipe_preferences", 0).edit().putString("water_date", "2025-01-01").commit();
        main.onForeground(); assertFalse(((CheckBox) find(main, v -> v instanceof CheckBox)).isChecked());
        assertEquals("180", new RecipePreferences(activity).height());
    }
    @Test public void onlyAgreementPagesCreateAWebViewWithFixedUrls() {
        main.open(new RecipeRoute(RecipeRoute.Page.AGREEMENT, "privacy"));
        WebView web = (WebView) find(main, v -> v instanceof WebView); assertNotNull(web);
        assertEquals(AgreementLinks.url(activity, true), web.getUrl()); assertFalse(web.getSettings().getAllowFileAccess());
        android.net.Uri privacy = android.net.Uri.parse(web.getUrl());
        assertEquals("/apk/agreement/hngc/PrivacyAgreement.html", privacy.getPath());
        assertEquals("简食记", privacy.getQueryParameter("appName")); assertTrue(AgreementLinks.allowed(privacy));
        assertEquals("https://static.yuyongcompany.com/apk/agreement/hngc/UserAgreement.html", AgreementLinks.url(activity, false));
        assertTrue(web.getSettings().getJavaScriptEnabled()); assertTrue(main.back()); assertNull(find(main, v -> v instanceof WebView));
        assertFalse(AgreementLinks.allowed(android.net.Uri.parse("https://static.yuyongcompany.com/other")));
        assertFalse(AgreementLinks.allowed(android.net.Uri.parse("http://static.yuyongcompany.com/apk/agreement/hngc/UserAgreement.html")));
        assertFalse(AgreementLinks.allowed(android.net.Uri.parse("https://static.yuyongcompany.com/app/public/html/hngc/PrivacyAgreement.html")));
    }
    @Test @Config(sdk = 26) public void nativeCatalogAndNavigationAlsoRunOnMinimumAndroidVersion() {
        assertEquals("/recipe/home", lastPage()); main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta")); assertEquals("/recipe/detail", lastPage()); assertTrue(main.back());
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(3).performClick();
        assertTrue(main.findViewById(R.id.recipe_profile_icon).getClipToOutline());
        assertTrue(main.findViewById(R.id.recipe_profile_records_group).getClipToOutline());
        assertTrue(main.findViewById(R.id.recipe_profile_about_group).getClipToOutline());
    }
    @Test public void sqliteDocumentSurvivesDatabaseReopen() throws Exception {
        RecipeDatabase database = new RecipeDatabase(activity); LibraryState library = new LibraryState(); library.toggleFavorite("ramen");
        database.save(library.toJson()); database.close(); database = new RecipeDatabase(activity);
        assertTrue(LibraryState.fromJson(database.load()).isFavorite("ramen")); database.close();
    }
    @Test public void consentStillBlocksStartupAndItsLinksUseTheInternalAgreementViewer() {
        ActivityController<MainActivity> entry = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dialog); assertTrue(dialog.isShowing());
            assertNull(find(entry.get().getWindow().getDecorView(), view -> view instanceof RecipeMainView));
            TextView message = dialog.findViewById(android.R.id.message);
            android.text.Spanned spans = (android.text.Spanned) message.getText();
            var links = spans.getSpans(0, spans.length(), android.text.style.ClickableSpan.class); assertEquals(2, links.length);
            links[1].onClick(message);
            android.content.Intent intent = shadowOf(entry.get()).getNextStartedActivity();
            assertEquals(AgreementActivity.class.getName(), intent.getComponent().getClassName());
            ActivityController<AgreementActivity> agreement = Robolectric.buildActivity(AgreementActivity.class, intent).setup();
            try {
                WebView web = (WebView) find(agreement.get().getWindow().getDecorView(), view -> view instanceof WebView);
                assertEquals(AgreementLinks.url(activity, true), web.getUrl());
            } finally { agreement.pause().stop().destroy(); }
            assertTrue(dialog.isShowing());
        } finally { entry.pause().stop().destroy(); }
    }
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h760dp-xxhdpi")
    public void nativePagesRenderAtPhoneSize() throws Exception {
        capture("home");
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(1).performClick(); capture("category");
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(2).performClick(); capture("health");
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(3).performClick(); capture("profile");
        main.open(new RecipeRoute(RecipeRoute.Page.SEARCH)); capture("search"); main.back();
        main.open(new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta")); capture("detail"); main.back();
        main.open(new RecipeRoute(RecipeRoute.Page.SHOPPING)); capture("shopping"); main.back();
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(2).performClick();
        click(R.string.recipe_bmi); capture("bmi"); click(R.string.recipe_water); capture("water");
    }
    @Test public void secondaryPagesHideBothTabsAndDividerAndRestoreTheOriginalRoot() throws Exception {
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(3).performClick();
        RecipeRoute[] routes = {new RecipeRoute(RecipeRoute.Page.SEARCH), new RecipeRoute(RecipeRoute.Page.DETAIL, "pasta"),
                new RecipeRoute(RecipeRoute.Page.COLLECTION), new RecipeRoute(RecipeRoute.Page.HISTORY),
                new RecipeRoute(RecipeRoute.Page.SHOPPING), new RecipeRoute(RecipeRoute.Page.AGREEMENT, "privacy")};
        for (RecipeRoute route : routes) {
            main.open(route); assertEquals(View.GONE, main.findViewById(R.id.recipe_tabs).getVisibility());
            assertEquals(View.GONE, main.findViewById(R.id.recipe_tab_divider).getVisibility());
            assertNotNull(find(main, view -> activity.getText(R.string.recipe_back).equals(view.getContentDescription())));
            assertTrue(main.back()); assertEquals(View.VISIBLE, main.findViewById(R.id.recipe_tabs).getVisibility()); assertEquals("/recipe/profile", lastPage());
        }
        main.open(new RecipeRoute(RecipeRoute.Page.SEARCH)); Bundle saved = main.saveState(); main.close(); create(saved);
        assertEquals(View.GONE, main.findViewById(R.id.recipe_tabs).getVisibility()); assertTrue(main.back()); assertEquals("/recipe/profile", lastPage());
    }
    @Test public void profileMenuRowsAreClickableAndHaveSeparateTrailingIcons() {
        ((LinearLayout) main.findViewById(R.id.recipe_tabs)).getChildAt(3).performClick();
        View row = find(main, view -> activity.getText(R.string.recipe_collection).equals(view.getContentDescription()));
        assertTrue(row instanceof LinearLayout); assertTrue(row.hasOnClickListeners());
        assertEquals(3, ((LinearLayout) row).getChildCount()); row.performClick();
        assertEquals("/recipe/collection", lastPage()); assertEquals(View.GONE, main.findViewById(R.id.recipe_tabs).getVisibility());
    }
    @Test public void homeGridCardsOpenTheCorrectRecipeAndReturnToTheSameTag() {
        View tag = homeTag("家常菜");
        assertNotNull(tag); tag.performClick();
        ListView list = (ListView) find(main, view -> view instanceof ListView);
        int first = list.getHeaderViewsCount(); View row = list.getAdapter().getView(first, null, list);
        View card = ((LinearLayout) row).getChildAt(0); assertNotNull(card.getContentDescription()); card.performClick();
        assertEquals("/recipe/detail", lastPage()); assertTrue(main.back());
        tag = homeTag("家常菜"); assertTrue(tag.isSelected());
    }
    @Test @Config(qualifiers = "w360dp-h760dp-xxhdpi")
    public void aRealTouchOnTheGridCardReachesItsRecipeClickTarget() {
        layoutPage();
        TextView title = (TextView) find(main, view -> view instanceof TextView && ((TextView) view).getText().toString().equals("经典番茄意面"));
        assertNotNull(title); int[] target = new int[2], origin = new int[2]; title.getLocationOnScreen(target); main.getLocationOnScreen(origin);
        float x = target[0] - origin[0] + title.getWidth() / 2f, y = target[1] - origin[1] + title.getHeight() / 2f;
        long time = android.os.SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(time, time + 80, MotionEvent.ACTION_UP, x, y, 0);
        try { main.dispatchTouchEvent(down); main.dispatchTouchEvent(up); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(220)); }
        finally { down.recycle(); up.recycle(); }
        assertEquals("/recipe/detail", lastPage()); assertEquals(View.GONE, main.findViewById(R.id.recipe_tabs).getVisibility());
    }
    private void capture(String name) throws Exception {
        layoutPage();
        long deadline = System.nanoTime() + 3_000_000_000L;
        while (System.nanoTime() < deadline) {
            ImageView pending = (ImageView) find(main, view -> view instanceof ImageView && view.isShown() && ((ImageView) view).getDrawable() == null);
            if (pending == null) break;
            Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle();
        }
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(1080, 2280, android.graphics.Bitmap.Config.ARGB_8888);
        main.draw(new android.graphics.Canvas(bitmap));
        java.io.File directory = new java.io.File("build/reports/recipe-screens"); assertTrue(directory.isDirectory() || directory.mkdirs());
        try (var output = new java.io.FileOutputStream(new java.io.File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
        } bitmap.recycle();
    }
    private void layoutPage() {
        main.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        main.layout(0, 0, 1080, 2280); shadowOf(Looper.getMainLooper()).idle();
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(220));
    }
    @Test public void preparedHomeBindsTheCatalogAndShowsItsListAfterLoading() {
        layoutPage();
        ListView list = main.findViewById(R.id.recipe_list);
        assertEquals(51, list.getAdapter().getCount());
        assertEquals("list visibility, adapter count=" + list.getAdapter().getCount(), View.VISIBLE, list.getVisibility());
        assertEquals(View.GONE, main.findViewById(R.id.recipe_list_empty).getVisibility());
    }
    @Test public void homeTagListRecyclesViewsAndKeepsAllTagsReachable() {
        layoutPage(); androidx.recyclerview.widget.RecyclerView tags = main.findViewById(R.id.recipe_home_tags);
        assertTrue(tags.getAdapter().getItemCount() > 40);
        assertTrue(tags.getChildCount() > 0); assertTrue(tags.getChildCount() < tags.getAdapter().getItemCount());
        int last = tags.getAdapter().getItemCount() - 1;
        tags.scrollToPosition(last); layoutPage(); layoutPage();
        assertNotNull(tags.findViewHolderForAdapterPosition(last));
        tags.findViewHolderForAdapterPosition(last).itemView.performClick(); layoutPage();
        tags.scrollBy(100000, 0); layoutPage();
        assertNotNull(tags.findViewHolderForAdapterPosition(last));
        assertTrue(tags.findViewHolderForAdapterPosition(last).itemView.isSelected());
    }
    private View homeTag(String label) {
        var data = (gc.cp.jsj.feature.recipe.data.repository.RecipeRepository) org.robolectric.util.ReflectionHelpers.getField(main, "data");
        int index = data.catalog.categories(gc.cp.jsj.feature.recipe.data.repository.RecipeCatalog.Category.TAG).indexOf(label) + 1;
        assertTrue(index > 0);
        androidx.recyclerview.widget.RecyclerView tags = main.findViewById(R.id.recipe_home_tags); tags.scrollToPosition(index); layoutPage();
        View result = find(tags, view -> view instanceof TextView && label.contentEquals(((TextView) view).getText()));
        assertNotNull(label, result); return result;
    }
    private String lastPage() { return pages.get(pages.size() - 1); }
    private int listCount() { return ((ListView) find(main, v -> v instanceof ListView)).getAdapter().getCount(); }
    private View text(int resource) { return find(main, v -> v instanceof Button && ((Button) v).getText().toString().equals(activity.getString(resource))); }
    private void click(int resource) { View button = text(resource); assertNotNull(activity.getString(resource), button); button.performClick(); shadowOf(Looper.getMainLooper()).idle(); }
    private void clickText(int resource) {
        View view = find(main, candidate -> candidate instanceof TextView && activity.getString(resource).contentEquals(((TextView) candidate).getText()));
        assertNotNull(activity.getString(resource), view); view.performClick(); shadowOf(Looper.getMainLooper()).idle();
    }
    private static View find(View root, Predicate<View> condition) {
        if (condition.test(root)) return root;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { View result = find(group.getChildAt(i), condition); if (result != null) return result; }
        return null;
    }
    @SuppressWarnings("unchecked") private static <T extends View> void collect(View root, Predicate<View> condition, List<T> result) {
        if (condition.test(root)) result.add((T) root);
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), condition, result);
    }
}
