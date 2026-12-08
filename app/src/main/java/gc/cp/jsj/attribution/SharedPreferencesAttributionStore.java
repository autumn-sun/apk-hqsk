package gc.cp.jsj.attribution;

import android.content.SharedPreferences;

import gc.cp.jsj.config.ApiEnvironment;

/** App-private persistent storage, partitioned by backend environment and business app ID. */
public final class SharedPreferencesAttributionStore implements AttributionRepository.Store {
    private final SharedPreferences preferences;
    private final String key;

    public SharedPreferencesAttributionStore(SharedPreferences preferences, ApiEnvironment environment, int appId) {
        this.preferences = preferences;
        key = environment.name() + ":" + appId + ":attributionId";
    }

    @Override public String read() { return preferences.getString(key, ""); }

    @Override public void write(String value) {
        // RiskController calls this on its worker executor, never on the UI thread.
        if (!preferences.edit().putString(key, value).commit()) {
            throw new IllegalStateException("归因缓存写入失败");
        }
    }
}
