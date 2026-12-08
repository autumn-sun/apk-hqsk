package gc.cp.jsj.risk;

import org.json.JSONObject;

import gc.cp.jsj.tracking.AttributionParameters;

/** Pure business rules. Device queries are lazy, ordered, and skipped for black/white lists. */
public final class RiskEngine {
    public interface DeviceChecks {
        SimObservation sim() throws Exception;
        boolean isPackageInstalled(String packageName) throws Exception;
    }

    private final DeviceChecks checks;
    private final RiskPolicy policy;

    public RiskEngine(DeviceChecks checks, RiskPolicy policy) {
        this.checks = checks;
        this.policy = policy;
    }

    public RiskDecision evaluate(JSONObject config) {
        String attribution = AttributionParameters.text(config, "attributionId");
        boolean black = "test-fail".equals(attribution);
        boolean white = isEnabled(config.opt("isDebugWhite"));
        if (black && (policy.blacklistFirst || !white)) {
            return RiskDecision.fail("BLACKLIST", "归因 attributionId=test-fail，命中黑名单");
        }
        if (white) return RiskDecision.pass("WHITELIST", "isDebugWhite 白名单，跳过四项检测");
        if (attribution.isEmpty()) {
            return RiskDecision.fail("ATTRIBUTION_MISSING", "没有归因：attributionId 无有效值");
        }
        Object ip = config.opt("ip");
        if (!(ip instanceof Number && ((Number) ip).doubleValue() == 1d) && !"1".equals(ip)) {
            return RiskDecision.fail("IP_REJECTED", "IP 风控未通过，接口 ip=" + String.valueOf(ip));
        }
        try {
            SimObservation sim = checks.sim();
            if (sim == null || sim.status == SimObservation.Status.UNKNOWN) {
                if (policy.failOnUnknownSim) return RiskDecision.fail("SIM_UNKNOWN",
                        "SIM 状态无法确认：" + (sim == null ? "未返回结果" : sim.detail));
            } else if (sim.status == SimObservation.Status.ABSENT) {
                return RiskDecision.fail("ROBOT_NO_SIM", "所有卡槽明确无 SIM 卡，判定机器人：" + sim.detail);
            }
        } catch (Exception error) {
            if (policy.failOnUnknownSim) return RiskDecision.fail("SIM_QUERY_ERROR", "SIM 检测异常：" + describe(error));
        }
        for (String packageName : RiskPackages.ALL) {
            try {
                if (checks.isPackageInstalled(packageName)) {
                    return RiskDecision.packageFailure(packageName, "安装了风险应用：" + packageName);
                }
            } catch (Exception error) {
                if (policy.failOnPackageQueryError) return RiskDecision.fail("PACKAGE_QUERY_ERROR",
                        "包名检测异常 [" + packageName + "]：" + describe(error));
            }
        }
        return RiskDecision.pass("PASSED", "归因、IP、SIM 及风险包检测全部通过");
    }

    private static boolean isEnabled(Object value) {
        return Boolean.TRUE.equals(value) || "true".equals(value) || "1".equals(value)
                || value instanceof Number && ((Number) value).doubleValue() == 1d;
    }

    public static String describe(Throwable error) {
        Throwable cause = error;
        for (int i = 0; i < 5 && cause.getCause() != null; i++) cause = cause.getCause();
        return cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage());
    }
}
