package gc.cp.jsj.oaid;

import android.content.Context;
import com.github.gzuliyujiang.oaid.DeviceID;
import com.github.gzuliyujiang.oaid.IGetter;
import com.hihonor.ads.identifier.AdvertisingIdClient;
import java.util.function.Consumer;

/** Use the same official Honor SDK as Android_CN_OAID, without its UI callback adapter. */
final class HonorOaidSource implements HonorOaidClient.Source {
    @Override public void fetch(Context context, Consumer<OaidResult> receiver) {
        if (AdvertisingIdClient.isAdvertisingIdAvailable(context)) {
            AdvertisingIdClient.Info info = AdvertisingIdClient.getAdvertisingIdInfo(context);
            if (info == null) receiver.accept(OaidResult.failure("Advertising identifier info is null"));
            else if (info.isLimit) receiver.accept(OaidResult.fromError(
                    new IllegalStateException("User has disabled advertising identifier")));
            else receiver.accept(OaidResult.fromIdentifier(info.id));
            return;
        }
        // Older Honor phones may use Huawei's service. Preserve manufacturer routing there.
        DeviceID.getByManufacturer(context, new IGetter() {
            @Override public void onOAIDGetComplete(String value) { receiver.accept(OaidResult.fromIdentifier(value)); }
            @Override public void onOAIDGetError(Exception error) { receiver.accept(OaidResult.fromError(error)); }
        });
    }
}
