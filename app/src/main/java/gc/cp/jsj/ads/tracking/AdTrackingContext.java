package gc.cp.jsj.ads.tracking;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.json.JSONObject;

/** One load and its callbacks. The first response, exposure, click and error are reported once. */
public final class AdTrackingContext implements AutoCloseable {
    private final String codeId, positionName, exposureId, sessionId;
    private final boolean demo, preview, detailed;
    private final LongSupplier elapsed;
    private final Consumer<JSONObject> send;
    private boolean requested, responded, shown, clicked, failed, closed;
    private long requestedAt, shownAt;
    private BigDecimal price;
    private Integer advId;

    AdTrackingContext(String codeId, String positionName, boolean demo, boolean preview, boolean detailed,
                      LongSupplier elapsed, Consumer<JSONObject> send) {
        this.codeId = codeId; this.positionName = positionName; this.demo = demo; this.preview = preview; this.detailed = detailed;
        this.elapsed = elapsed; this.send = send;
        exposureId = codeId + "-" + UUID.randomUUID();
        sessionId = positionName + "-" + UUID.randomUUID();
    }

    public static AdTrackingContext none() {
        return new AdTrackingContext("", "", false, false, false, () -> 0, ignored -> {});
    }

    public synchronized void requested() {
        if (requested || closed || failed) return;
        requested = true; requestedAt = elapsed.getAsLong();
        report(AdEventType.REQUEST, 1, "", 0);
    }

    public synchronized void loaded(String ecpm) {
        loaded(ecpm, null);
    }

    public synchronized void loaded(String ecpm, String sdkName) {
        if (!active() || shown) return;
        updatePrice(ecpm);
        source(sdkName);
        if (responded) return;
        responded = true;
        report(AdEventType.RESPONSE, 1, "", since(requestedAt));
    }

    public synchronized void shown(String ecpm) {
        shown(ecpm, null);
    }

    public synchronized void shown(String ecpm, String sdkName) {
        if (!active() || shown) return;
        loaded(ecpm, sdkName);
        // Exposure is authoritative; an unavailable source must not inherit a different candidate.
        advId = AdSourceCode.fromSdkName(sdkName);
        shown = true; shownAt = elapsed.getAsLong();
        report(AdEventType.SHOW, 1, "", since(requestedAt));
    }

    /** A render failure can provide a selected ad before its load callback arrives. */
    public synchronized void source(String sdkName) {
        if (!active() || shown) return;
        Integer code = AdSourceCode.fromSdkName(sdkName);
        if (code != null) advId = code;
    }

    public synchronized void clicked() {
        if (!active() || clicked) return;
        clicked = true;
        report(AdEventType.CLICK, 1, "", shown ? since(shownAt) : 0);
    }

    public synchronized void failed(String stage, int code, String message, boolean duringPresentation) {
        if (!active()) return;
        failed = true;
        String reason = "阶段：" + stage + "；code=" + code + "；" + (message == null ? "" : message);
        if (duringPresentation) {
            report(AdEventType.ERROR, 0, reason, since(requestedAt));
        } else if (!responded) {
            responded = true;
            report(AdEventType.RESPONSE, 0, reason, since(requestedAt));
        }
    }

    private boolean active() { return requested && !closed && !failed; }
    private long since(long start) { return Math.max(0, elapsed.getAsLong() - start); }
    private void updatePrice(String ecpm) {
        if (ecpm == null || ecpm.isBlank()) return;
        try { price = new BigDecimal(ecpm); } catch (NumberFormatException ignored) { /* Unknown prices stay absent. */ }
    }

    private void report(int type, int result, String reason, long duration) {
        if (!detailed && (type == AdEventType.REQUEST || type == AdEventType.RESPONSE)) return;
        try {
            JSONObject event = new JSONObject().put("eventType", type).put("eventResult", result)
                    .put("adnCode", codeId).put("adPosName", positionName)
                    .put("exposureId", exposureId).put("sessionId", sessionId)
                    .put("eventReason", reason).put("adResponseTime", duration).put("isCache", 0);
            if (price != null) event.put("price", price);
            if (advId != null) event.put("advId", advId);
            if (demo || preview) {
                JSONObject extra = new JSONObject();
                if (demo) extra.put("adDemo", true);
                if (preview) extra.put("adPreview", true);
                event.put("extra", extra.toString());
            }
            send.accept(event);
        } catch (org.json.JSONException ignored) { /* Reporting must not change an ad's lifecycle. */ }
    }

    @Override public synchronized void close() { closed = true; }
}
