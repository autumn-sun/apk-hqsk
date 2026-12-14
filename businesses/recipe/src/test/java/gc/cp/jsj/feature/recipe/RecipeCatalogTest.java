package gc.cp.jsj.feature.recipe;

import gc.cp.jsj.feature.recipe.data.repository.RecipeCatalog;
import gc.cp.jsj.feature.recipe.data.model.Recipe;
import gc.cp.jsj.feature.recipe.data.remote.RecipeImageUrls;
import gc.cp.jsj.feature.recipe.common.util.RecipeIdentifiers;
import org.json.JSONObject;
import org.junit.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public final class RecipeCatalogTest {
    private final Path assets = Paths.get("../businesses/recipe/src/main/assets");
    private RecipeCatalog catalog() throws Exception { return new RecipeCatalog(Files.readString(assets.resolve("recipe/data.json"))); }

    @Test public void recipeTextStaysLocalButEveryImageUsesTheOriginalHttpsOrigin() throws Exception {
        String json = Files.readString(assets.resolve("recipe/data.json")); assertFalse(json.contains("https://")); assertFalse(json.contains("http://"));
        RecipeCatalog catalog = catalog(); assertEquals(99, catalog.all().size()); int stepImages = 0;
        for (Recipe recipe : catalog.all()) {
            assertFalse(recipe.title.isEmpty()); assertFalse(recipe.ingredients.isEmpty()); assertFalse(recipe.steps.isEmpty());
            assertEquals(RecipeImageUrls.BASE_URL + "images/" + recipe.id + ".webp", recipe.image);
            assertTrue(RecipeImageUrls.allowed(recipe.image));
            for (Recipe.Step step : recipe.steps) { if (!step.image().isEmpty()) { assertTrue(RecipeImageUrls.allowed(step.image())); stepImages++; } }
        }
        assertEquals(595, stepImages);
        assertFalse("Images must not be bundled", Files.exists(assets.resolve("recipe/images")));
    }
    @Test public void searchFindsIngredientsAndHandlesEmptyInput() throws Exception {
        RecipeCatalog catalog = catalog(); assertTrue(catalog.search("  意大利面  ").stream().anyMatch(recipe -> recipe.id.equals("pasta")));
        assertEquals(99, catalog.search("").size()); assertEquals(99, catalog.search(null).size()); assertTrue(catalog.search("no-such-food-6789").isEmpty());
    }
    @Test public void categoryDimensionsIncludeBothTargetSpellingsAndFilterExactly() throws Exception {
        RecipeCatalog catalog = catalog(); assertTrue(catalog.find("pasta").target.contains("成年人"));
        for (RecipeCatalog.Category category : RecipeCatalog.Category.values()) {
            List<String> tags = catalog.categories(category); assertEquals(tags.size(), new HashSet<>(tags).size());
            for (String tag : tags) assertFalse(catalog.filter(category, tag).isEmpty());
        }
        assertEquals(99, catalog.filter(RecipeCatalog.Category.TAG, "").size());
        assertTrue(catalog.filter(RecipeCatalog.Category.TAG, "家常").isEmpty());
    }
    @Test public void savedIdsKeepOrderAndIgnoreMissingRecipes() throws Exception {
        RecipeCatalog catalog = catalog(); var recipes = catalog.byIds(Arrays.asList("ramen", "missing", "pasta"));
        assertEquals("ramen", recipes.get(0).id); assertEquals("pasta", recipes.get(1).id); assertEquals(2, recipes.size());
    }
    @Test public void modelsCannotLoadUnrelatedImageOriginsOrExposeMutableLists() throws Exception {
        Recipe recipe = new Recipe(new JSONObject("{\"id\":\"demo\",\"image\":\"https://remote/pic\",\"target\":[\"A\"],\"Target\":[\"B\",\"A\"],\"steps\":[{\"instruction\":\"Test\",\"image\":\"https://remote/pic\"}]}"));
        assertEquals(Arrays.asList("A", "B"), recipe.target); assertEquals(RecipeImageUrls.BASE_URL + "images/demo.webp", recipe.image); assertEquals("", recipe.steps.get(0).image());
        assertThrows(UnsupportedOperationException.class, () -> recipe.target.add("C"));
        assertThrows(UnsupportedOperationException.class, () -> catalog().all().clear());
    }
    @Test public void invalidIdsAndDuplicatesCannotCreateAmbiguousAssetPaths() {
        assertThrows(IllegalArgumentException.class, () -> new Recipe(new JSONObject("{\"id\":\"../x\"}")));
        assertThrows(IllegalArgumentException.class, () -> new RecipeCatalog("{\"recipes\":[{\"id\":\"x\"},{\"id\":\"x\"}]}"));
    }
    @Test public void imageUrlsRejectTraversalHttpAndUnrelatedOrigins() {
        assertEquals("", RecipeImageUrls.resolve("images/../secret.webp"));
        assertEquals("", RecipeImageUrls.resolve("images/x.webp?redirect=1"));
        assertFalse(RecipeImageUrls.allowed("http://static.yuyongcompany.com/app/recipe/app-common-v10001/images/x.webp"));
        assertFalse(RecipeImageUrls.allowed("https://other.example/images/x.webp"));
        assertFalse(RecipeImageUrls.allowed(RecipeImageUrls.BASE_URL + "images/%2e%2e/secret.webp"));
    }
    @Test public void identifierOptimizationPreservesTheExactAsciiAllowlist() {
        Random random = new Random(6007);
        String alphabet = "aZ09_-/%. ?\\\n\r中é\u0000";
        List<String> values = new ArrayList<>(List.of("", "a", "a-b_C09", "../x", "x\n", "images/x", "x.webp"));
        for (int i = 0; i < 1000; i++) {
            StringBuilder value = new StringBuilder();
            for (int j = random.nextInt(18); j > 0; j--) value.append(alphabet.charAt(random.nextInt(alphabet.length())));
            values.add(value.toString());
        }
        assertFalse(RecipeIdentifiers.valid(null));
        for (String value : values) {
            assertEquals(value.matches("[a-zA-Z0-9_-]+"), RecipeIdentifiers.valid(value));
            String path = "images/" + value + ".webp";
            assertEquals(path.matches("images/[a-zA-Z0-9_-]+\\.webp"), !RecipeImageUrls.resolve(path).isEmpty());
        }
    }
}
