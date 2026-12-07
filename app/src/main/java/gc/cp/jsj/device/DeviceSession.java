package gc.cp.jsj.device;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import gc.cp.jsj.oaid.OaidResult;

/** Process-scoped device state. No disk cache, fallback identifier or repeated OAID query. */
public final class DeviceSession {
    public final String brand;
    public final String model;
    private final CompletableFuture<OaidResult> result = new CompletableFuture<>();

    public DeviceSession(String brand, String model) {
        this.brand = brand == null ? "" : brand.toLowerCase(Locale.ROOT);
        this.model = model == null ? "" : model;
    }

    public void complete(OaidResult value) {
        result.complete(value);
    }

    public CompletableFuture<OaidResult> oaidResult() {
        return result.thenApply(value -> value);
    }

    public CompletableFuture<String> deviceId() {
        return result.thenApply(value -> value.successful ? value.detail : "");
    }
}
