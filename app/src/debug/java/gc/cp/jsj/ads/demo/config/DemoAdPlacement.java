package gc.cp.jsj.ads.demo.config;

import gc.cp.jsj.ads.config.RemoteAdConfig;
import java.util.*;

/** Menu rows correspond to configured placement keys, never to a fixed list of ad formats. */
public record DemoAdPlacement(String scene, String codeId, String type, DemoAdFormat format, String unavailableReason) {
    public boolean available() { return unavailableReason.isEmpty(); }
    public String typeLabel() { return format == null ? "未知类型" + (type.isEmpty() ? "" : " · " + type) : format.label; }

    public static List<DemoAdPlacement> from(RemoteAdConfig config) {
        List<DemoAdPlacement> rows = new ArrayList<>();
        for (var entry : config.placements().entrySet()) {
            var value = entry.getValue();
            var format = DemoAdFormat.fromType(entry.getKey(), value.type);
            String reason = !config.enabled ? "广告总开关已关闭" : !value.enabled ? "该广告位已关闭"
                    : format == null ? "广告类型未配置或暂不支持"
                    : !value.codeId.matches("[0-9]+") ? "代码位未配置或格式不正确" : "";
            rows.add(new DemoAdPlacement(entry.getKey(), value.codeId, value.type, format, reason));
        }
        return Collections.unmodifiableList(rows);
    }
}
