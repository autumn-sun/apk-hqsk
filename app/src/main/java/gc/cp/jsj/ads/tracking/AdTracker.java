package gc.cp.jsj.ads.tracking;

import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.tracking.EventTracker;
import gc.cp.jsj.BuildConfig;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** Creates independent ad attempts; reporting never waits for the HTTP acknowledgement. */
public final class AdTracker {
    private final EventTracker events;
    private final LongSupplier elapsed;
    private final Consumer<String> diagnostics;
    private final boolean preview;

    public AdTracker(EventTracker events) {
        this(events, () -> System.nanoTime() / 1_000_000L,
                message -> AppLog.w(AppLog.Category.AD_TRACKING, "adTracking.failure", message),
                BuildConfig.DEBUG && BuildConfig.GROMORE_PREVIEW_ENABLED);
    }

    public AdTracker(EventTracker events, LongSupplier elapsed, Consumer<String> diagnostics) {
        this(events, elapsed, diagnostics, false);
    }

    public AdTracker(EventTracker events, LongSupplier elapsed, Consumer<String> diagnostics, boolean preview) {
        this.events = events; this.elapsed = elapsed; this.diagnostics = diagnostics;
        this.preview = preview;
    }

    public AdTrackingContext newRequest(String codeId, String positionName, boolean demo) {
        try {
            EventTracker.Session session = events.captureSession();
            if (session == null) {
                diagnostics.accept("Tracking has not been initialized; skipping advertisement reports");
                return AdTrackingContext.none();
            }
            return new AdTrackingContext(codeId, positionName, demo, preview, truthy(session.eventSwitch), elapsed, payload -> {
                try {
                    events.adTrack(session, payload).whenComplete((result, error) -> {
                        if (error != null) diagnostics.accept("type=" + payload.optInt("eventType")
                                + " exposureId=" + payload.optString("exposureId") + " " + error);
                    });
                } catch (RuntimeException error) { diagnostics.accept(error.toString()); }
            });
        } catch (org.json.JSONException error) {
            diagnostics.accept(error.toString());
            return AdTrackingContext.none();
        }
    }

    /** Match tracker.js's !event_switch test, including its JavaScript string truthiness. */
    private static boolean truthy(Object value) {
        if (value == null || value == org.json.JSONObject.NULL || Boolean.FALSE.equals(value)) return false;
        if (value instanceof Number number) return number.doubleValue() != 0 && !Double.isNaN(number.doubleValue());
        return !(value instanceof String text) || !text.isEmpty();
    }
}
