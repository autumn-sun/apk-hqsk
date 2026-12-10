package gc.cp.jsj.ads.config;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RemoteAdConfigTest {
    private JSONObject payload() throws Exception {
        return new JSONObject("{\"config\":{\"1\":\"10000\",\"adConfig\":{\"placements\":{\"launchSplash\":{\"type\":\"splash\",\"codeId\":\"105007996\"}}}}}");
    }
    @Test public void readsOnlyConfigAndDoesNotAcceptTopLevelAdConfig() throws Exception {
        JSONObject response = payload();
        assertEquals("105007996", RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash").codeId);
        response.put("adConfig", response.getJSONObject("config").getJSONObject("adConfig"));
        response.remove("config");
        assertNull(RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash"));
    }
    @Test public void supportsJsonStringConfigWithoutMutatingBusinessConfig() throws Exception {
        JSONObject response = payload(); String config = response.getJSONObject("config").toString();
        response.put("config", config);
        assertNotNull(RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash"));
        assertEquals(config, response.getString("config"));
    }
    @Test public void missingInvalidAndDisabledPlacementsSkipAdvertisements() throws Exception {
        assertNull(RemoteAdConfig.fromResponse(new JSONObject("{\"config\":{\"1\":\"10000\"}}" )).placement("launchSplash", "splash"));
        assertNull(RemoteAdConfig.fromResponse(new JSONObject("{\"config\":\"invalid\"}")).placement("launchSplash", "splash"));
        JSONObject response = payload(); JSONObject ads = response.getJSONObject("config").getJSONObject("adConfig");
        ads.put("enabled", false);
        assertNull(RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash"));
        ads.put("enabled", true).getJSONObject("placements").getJSONObject("launchSplash").put("enabled", false);
        assertNull(RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash"));
    }
    @Test public void wrongTypeAndEmptyIdAreNotRequested() throws Exception {
        JSONObject response = payload(); JSONObject slot = response.getJSONObject("config").getJSONObject("adConfig").getJSONObject("placements").getJSONObject("launchSplash");
        slot.put("type", "reward"); assertNull(RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash"));
        slot.put("type", "splash").put("codeId", " "); assertNull(RemoteAdConfig.fromResponse(response).placement("launchSplash", "splash"));
    }
    @Test public void newSnapshotDoesNotKeepAnOldSlotAndCannotMutateAnExistingAttempt() throws Exception {
        AdConfigStore store = new AdConfigStore(); JSONObject response = payload(); store.update(response);
        RemoteAdConfig.Placement previous = store.current().placement("launchSplash", "splash");
        response.getJSONObject("config").remove("adConfig"); store.update(response);
        assertNull(store.current().placement("launchSplash", "splash"));
        assertEquals("105007996", previous.codeId);
    }
}
