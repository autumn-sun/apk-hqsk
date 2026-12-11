package gc.cp.jsj.ads.gromore;

import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import java.util.function.Supplier;

/** Metadata is optional. SDK eCPM is in fen per 1,000 impressions; no currency conversion is applied. */
public final class GromoreAdMetadata {
    private GromoreAdMetadata() {}
    public static String price(Supplier<MediationBaseManager> provider, boolean showing) {
        try {
            MediationBaseManager manager = provider.get();
            if (manager == null) return null;
            var value = showing ? manager.getShowEcpm() : manager.getBestEcpm();
            return value == null ? null : value.getEcpm();
        } catch (RuntimeException | LinkageError ignored) { return null; }
    }
}
