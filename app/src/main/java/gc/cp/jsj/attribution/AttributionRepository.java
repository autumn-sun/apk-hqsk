package gc.cp.jsj.attribution;

import org.json.JSONObject;

import gc.cp.jsj.tracking.AttributionParameters;

/** Valid server values replace storage, including blacklist values; missing values read local storage. */
public final class AttributionRepository {
    public interface Store {
        String read();
        void write(String value);
    }

    private final Store store;
    private String unpersistedId;
    private String persistenceError = "";

    public AttributionRepository(Store store) { this.store = store; }

    /** Stale entry rounds can use their own response but must not overwrite the latest persisted ID. */
    public synchronized AttributionSelection resolve(JSONObject config, boolean updateCache) {
        String serverId = AttributionParameters.text(config, "attributionId");
        if (!serverId.isEmpty()) {
            boolean updated = false;
            String error = "";
            if (updateCache) {
                // Even a failed disk write must not resurrect an earlier successful ID after a blacklist response.
                unpersistedId = serverId;
                try {
                    store.write(serverId);
                    updated = true;
                    unpersistedId = null;
                    persistenceError = "";
                } catch (RuntimeException failure) {
                    error = describe(failure);
                    persistenceError = error;
                }
            }
            return new AttributionSelection(serverId, AttributionSelection.Source.SERVER, updated, error);
        }
        if (unpersistedId != null) {
            return new AttributionSelection(unpersistedId, AttributionSelection.Source.LOCAL, false, persistenceError);
        }
        try {
            String localId = AttributionParameters.normalize(store.read());
            return new AttributionSelection(localId, localId.isEmpty()
                    ? AttributionSelection.Source.NONE : AttributionSelection.Source.LOCAL, false, "");
        } catch (RuntimeException failure) {
            return new AttributionSelection("", AttributionSelection.Source.NONE, false, describe(failure));
        }
    }

    private static String describe(RuntimeException failure) {
        return failure.getClass().getSimpleName() + ": " + String.valueOf(failure.getMessage());
    }
}
