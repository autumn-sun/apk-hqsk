package gc.cp.jsj.ads.gromore;

import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import gc.cp.jsj.ads.core.AdMetadata;
import java.util.function.Supplier;

/** Metadata is optional. SDK eCPM is in fen per 1,000 impressions; no currency conversion is applied. */
public final class GromoreAdMetadata {
    private GromoreAdMetadata() {}
    public static AdMetadata read(Supplier<MediationBaseManager> provider, boolean showing) {
        try {
            MediationBaseManager manager = provider.get();
            if (manager == null) return AdMetadata.EMPTY;
            var value = showing ? manager.getShowEcpm() : manager.getBestEcpm();
            if (value == null) return AdMetadata.EMPTY;
            String ecpm = null, sdkName = null;
            try { ecpm = value.getEcpm(); } catch (RuntimeException | LinkageError ignored) {}
            try { sdkName = value.getSdkName(); } catch (RuntimeException | LinkageError ignored) {}
            return new AdMetadata(ecpm, sdkName);
        } catch (RuntimeException | LinkageError ignored) { return AdMetadata.EMPTY; }
    }
}
