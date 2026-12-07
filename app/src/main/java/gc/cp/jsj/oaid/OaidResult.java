package gc.cp.jsj.oaid;

/** A successful OAID or a diagnostic message, never an alternative device identifier. */
public final class OaidResult {
    public final boolean successful;
    public final String detail;

    private OaidResult(boolean successful, String detail) {
        this.successful = successful;
        this.detail = detail;
    }

    public static OaidResult fromIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            return failure("厂商服务返回了空 OAID。");
        }
        String value = identifier.trim();
        if (value.replace("-", "").matches("0*")) {
            return failure("厂商服务返回了全零 OAID，设备可能已限制广告跟踪。");
        }
        return new OaidResult(true, value);
    }

    public static OaidResult failure(String reason) {
        return new OaidResult(false, reason);
    }

    public static OaidResult fromError(Throwable error) {
        StringBuilder detail = new StringBuilder();
        if (error != null && error.toString().contains("User has disabled advertising identifier")) {
            detail.append("系统已限制广告跟踪或关闭广告标识符。\n\n");
        }
        // Keep the SDK's original error and its causes for device diagnostics.
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < 5; depth++) {
            if (depth > 0) detail.append("\n原因：");
            detail.append(cause.getClass().getSimpleName());
            String message = cause.getMessage();
            if (message != null && !message.isEmpty()) detail.append(": ").append(message);
            cause = cause.getCause();
        }
        return failure(detail.length() == 0 ? "SDK 未提供错误详情。" : detail.toString());
    }
}
