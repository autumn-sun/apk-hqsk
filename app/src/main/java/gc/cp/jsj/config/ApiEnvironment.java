package gc.cp.jsj.config;

/** The backend environment controls hosts, routes and codecs together. */
public enum ApiEnvironment {
    TEST("http://agg.test.yuyongcompany.com/", "http://hap-api.test.yuyongcompany.com/"),
    PRODUCTION("http://agg.yuyongcompany.com/", "http://hap-api.yuyongcompany.com/");

    public final String aggHost;
    public final String trackingHost;

    ApiEnvironment(String aggHost, String trackingHost) {
        this.aggHost = aggHost;
        this.trackingHost = trackingHost;
    }

    public static ApiEnvironment fromBuildValue(String value) {
        if ("test".equals(value)) return TEST;
        if ("production".equals(value)) return PRODUCTION;
        throw new IllegalArgumentException("Unknown API environment: " + value);
    }
}
