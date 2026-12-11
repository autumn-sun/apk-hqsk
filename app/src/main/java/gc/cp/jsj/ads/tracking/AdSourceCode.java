package gc.cp.jsj.ads.tracking;

import java.util.Locale;

/** Business advId codes, independent of GroMore's internal ADN IDs and the phone's brand. */
public final class AdSourceCode {
    private AdSourceCode() {}

    public static Integer fromSdkName(String sdkName) {
        if (sdkName == null) return null;
        return switch (sdkName.trim().toLowerCase(Locale.ROOT)) {
            // Reserved manufacturer mappings; these do not imply that their SDKs are integrated.
            case "huawei", "华为" -> 1;
            case "honor", "荣耀" -> 2;
            case "xiaomi", "小米" -> 3;
            case "oppo" -> 4;
            case "vivo" -> 5;
            case "ylh", "gdt", "优量汇", "广点通" -> 6;
            case "baidu", "百度" -> 7;
            case "pangle", "csj", "穿山甲" -> 9;
            case "ks", "kuaishou", "快手" -> 10;
            default -> null;
        };
    }
}
