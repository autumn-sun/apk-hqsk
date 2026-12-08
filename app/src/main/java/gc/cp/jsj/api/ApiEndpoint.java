package gc.cp.jsj.api;

import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.BodyEncoding;

/** Complete per-environment contract, including the independent response codec. */
public enum ApiEndpoint {
    ADN_CONFIG("agg/apiApp/adnConfig", "GET", "agg/apiCompress/adnConfig", BodyEncoding.GZIP_CUSTOM, BodyEncoding.GZIP_CUSTOM, false),
    COMMON_CONFIG("agg/apiAppTest/config", "GET", "agg/api/commonConfig", BodyEncoding.AES, BodyEncoding.AES, false),
    AD_INFO_LIST("agg/adPosTest/adInfoList", "POST", "agg/adPos/adList", BodyEncoding.AES, BodyEncoding.AES, false),
    AD_TRACKING("api/log/adTracking", "POST", "api/log/adCompressTracking", BodyEncoding.GZIP_CUSTOM, BodyEncoding.PLAIN, true),
    EVENT_TRACKING("api/log/eventTracking", "POST", "api/log/eventCompressTracking", BodyEncoding.GZIP_CUSTOM, BodyEncoding.PLAIN, true);

    private final String testPath;
    private final String testMethod;
    private final String prodPath;
    private final BodyEncoding prodRequest;
    private final BodyEncoding prodResponse;
    private final boolean tracking;

    ApiEndpoint(String testPath, String testMethod, String prodPath, BodyEncoding prodRequest,
                BodyEncoding prodResponse, boolean tracking) {
        this.testPath = testPath;
        this.testMethod = testMethod;
        this.prodPath = prodPath;
        this.prodRequest = prodRequest;
        this.prodResponse = prodResponse;
        this.tracking = tracking;
    }

    public String url(ApiEnvironment env) {
        return (tracking ? env.trackingHost : env.aggHost)
                + (env == ApiEnvironment.TEST ? testPath : prodPath);
    }

    public String method(ApiEnvironment env) {
        return env == ApiEnvironment.TEST ? testMethod : "POST";
    }

    public BodyEncoding requestEncoding(ApiEnvironment env) {
        return env == ApiEnvironment.TEST ? BodyEncoding.PLAIN : prodRequest;
    }

    public BodyEncoding responseEncoding(ApiEnvironment env) {
        return env == ApiEnvironment.TEST ? BodyEncoding.PLAIN : prodResponse;
    }

    /** Tracking collectors can acknowledge a batch with the literal text "ok". */
    public boolean acceptsPlainOk() { return tracking; }
}
