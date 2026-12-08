package gc.cp.jsj.attribution;

import android.content.SharedPreferences;
import org.json.JSONObject;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.support.MemoryAttributionStore;

import static org.junit.Assert.*;

public final class AttributionRepositoryTest {
    @Test
    public void validServerValuesPersistAcrossRepositoryRecreationAndReplaceOldId() throws Exception {
        MemoryAttributionStore store = new MemoryAttributionStore();
        AttributionRepository first = new AttributionRepository(store);
        AttributionSelection server = first.resolve(config("server-one"), true);
        assertEquals(AttributionSelection.Source.SERVER, server.source);
        assertTrue(server.cacheUpdated);
        AttributionRepository recreated = new AttributionRepository(store);
        AttributionSelection local = recreated.resolve(new JSONObject(), true);
        assertTrue(local.fromLocal());
        assertEquals("server-one", local.id);
        recreated.resolve(config("server-two"), true);
        assertEquals("server-two", first.resolve(new JSONObject(), true).id);
        assertEquals(2, store.writes);
    }

    @Test
    public void missingInvalidAndMacroValuesDoNotEraseStoredAttribution() throws Exception {
        MemoryAttributionStore store = new MemoryAttributionStore();
        store.value = "saved-id";
        AttributionRepository repository = new AttributionRepository(store);
        for (Object missing : new Object[]{JSONObject.NULL, "", "  ", "__ATTRIBUTION_ID__", false, new JSONObject()}) {
            AttributionSelection selected = repository.resolve(config(missing), true);
            assertEquals("saved-id", selected.id);
            assertTrue(selected.fromLocal());
        }
        assertEquals(0, store.writes);
        store.value = "";
        assertEquals(AttributionSelection.Source.NONE, repository.resolve(new JSONObject(), true).source);
    }

    @Test
    public void blacklistValueAlsoReplacesOldSuccessUntilAValidServerValueReplacesIt() throws Exception {
        MemoryAttributionStore store = new MemoryAttributionStore();
        store.value = "old-success";
        AttributionRepository repository = new AttributionRepository(store);
        assertEquals("test-fail", repository.resolve(config("test-fail"), true).id);
        assertEquals("test-fail", store.value);
        assertEquals("test-fail", repository.resolve(new JSONObject(), true).id);
        repository.resolve(config("recovered-id"), true);
        assertEquals("recovered-id", store.value);
    }

    @Test
    public void staleResponseUsesItsOwnAttributionWithoutRollingBackPersistentValue() throws Exception {
        MemoryAttributionStore store = new MemoryAttributionStore();
        store.value = "latest-id";
        AttributionSelection old = new AttributionRepository(store).resolve(config("old-response-id"), false);
        assertEquals("old-response-id", old.id);
        assertEquals(AttributionSelection.Source.SERVER, old.source);
        assertFalse(old.cacheUpdated);
        assertEquals("latest-id", store.value);
        assertEquals(0, store.writes);
    }

    @Test
    public void storageErrorsNeverReplaceServerBlacklistOrInventLocalAttribution() throws Exception {
        MemoryAttributionStore store = new MemoryAttributionStore();
        store.value = "old-success";
        store.writeError = new IllegalStateException("disk unavailable");
        AttributionRepository repository = new AttributionRepository(store);
        AttributionSelection server = repository.resolve(config("test-fail"), true);
        assertEquals("test-fail", server.id);
        assertFalse(server.cacheUpdated);
        assertTrue(server.storageError.contains("disk unavailable"));
        assertEquals("test-fail", repository.resolve(new JSONObject(), true).id);
        store.readError = new IllegalStateException("invalid preferences");
        AttributionSelection missing = new AttributionRepository(store).resolve(new JSONObject(), true);
        assertEquals("", missing.id);
        assertEquals(AttributionSelection.Source.NONE, missing.source);
        assertTrue(missing.storageError.contains("invalid preferences"));
    }

    @Test
    public void sharedPreferencesSeparateEnvironmentsAndAppIdsAndSurviveStoreRecreation() {
        Map<String, String> entries = new HashMap<>();
        SharedPreferences preferences = memoryPreferences(entries);
        SharedPreferencesAttributionStore test = new SharedPreferencesAttributionStore(preferences, ApiEnvironment.TEST, 6007);
        SharedPreferencesAttributionStore prod = new SharedPreferencesAttributionStore(preferences, ApiEnvironment.PRODUCTION, 6007);
        SharedPreferencesAttributionStore otherApp = new SharedPreferencesAttributionStore(preferences, ApiEnvironment.TEST, 6008);
        test.write("test-id");
        assertEquals("", prod.read());
        assertEquals("", otherApp.read());
        prod.write("prod-id");
        assertEquals("test-id", new SharedPreferencesAttributionStore(preferences, ApiEnvironment.TEST, 6007).read());
        assertEquals("prod-id", prod.read());
    }

    private static JSONObject config(Object id) throws Exception { return new JSONObject().put("attributionId", id); }

    private static SharedPreferences memoryPreferences(Map<String, String> entries) {
        SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(), new Class[]{SharedPreferences.Editor.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("putString")) { entries.put((String) args[0], (String) args[1]); return proxy; }
                    if (method.getName().equals("commit")) return true;
                    throw new UnsupportedOperationException(method.getName());
                });
        return (SharedPreferences) Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class[]{SharedPreferences.class}, (proxy, method, args) -> {
                    if (method.getName().equals("edit")) return editor;
                    if (method.getName().equals("getString")) return entries.getOrDefault(args[0], (String) args[1]);
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
