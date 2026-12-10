package gc.cp.jsj.risk;

import org.json.JSONObject;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import static org.junit.Assert.*;

public final class RiskEngineTest {
    @Test
    public void whitelistAndBlacklistSkipEveryDeviceCheckAndBlackWinsConflict() throws Exception {
        Checks checks = new Checks();
        RiskEngine engine = engine(checks);
        assertEquals("WHITELIST", engine.evaluate(config().put("isDebugWhite", true)).code);
        assertEquals("BLACKLIST", engine.evaluate(config().put("isDebugWhite", true)
                .put("attributionId", "test-fail")).code);
        assertEquals(0, checks.simCalls);
        assertTrue(checks.packages.isEmpty());
    }

    @Test
    public void serverAttributionThenIpAreRequiredBeforeAnyDeviceAccess() throws Exception {
        Checks checks = new Checks();
        for (Object missing : new Object[]{JSONObject.NULL, "", "  ", "__ATTRIBUTION_ID__"}) {
            assertEquals("ATTRIBUTION_MISSING", engine(checks).evaluate(config().put("attributionId", missing)).code);
        }
        assertEquals("IP_REJECTED", engine(checks).evaluate(config().put("ip", 0)).code);
        assertEquals("IP_REJECTED", engine(checks).evaluate(config().put("ip", true)).code);
        assertEquals(0, checks.simCalls);
        assertTrue(checks.packages.isEmpty());
        assertTrue(engine(checks).evaluate(config().put("ip", "1")).passed);
    }

    @Test
    public void noSimUnknownAndQueryExceptionsHaveSeparateFailureReasons() throws Exception {
        Checks checks = new Checks();
        checks.sim = new SimObservation(SimObservation.Status.ABSENT, "both absent");
        assertEquals("ROBOT_NO_SIM", engine(checks).evaluate(config()).code);
        checks.sim = new SimObservation(SimObservation.Status.UNKNOWN, "not ready");
        assertEquals("SIM_UNKNOWN", engine(checks).evaluate(config()).code);
        checks.simError = new SecurityException("device restricted");
        assertEquals("SIM_QUERY_ERROR", engine(checks).evaluate(config()).code);
        assertTrue(checks.packages.isEmpty());
    }

    @Test
    public void fixedPackageDetectionStopsAtFirstHitAndRetainsMatchedPackage() throws Exception {
        Checks checks = new Checks();
        checks.installed = "kim.kuaishou.com";
        RiskDecision result = engine(checks).evaluate(config());
        assertFalse(result.passed);
        assertEquals(checks.installed, result.matchedPackage);
        assertEquals(RiskPackages.ALL.subList(0, 3), checks.packages);
    }

    @Test
    public void packageQueryErrorDoesNotPretendPackageIsAbsent() throws Exception {
        Checks checks = new Checks();
        checks.packageError = new SecurityException("visibility denied");
        assertEquals("PACKAGE_QUERY_ERROR", engine(checks).evaluate(config()).code);
        assertEquals(1, checks.packages.size());
    }

    @Test
    public void passingUserChecksEveryCandidateAndPolicyCanExplicitlyAllowUnknownSim() throws Exception {
        Checks checks = new Checks();
        assertTrue(engine(checks).evaluate(config()).passed);
        assertEquals(RiskPackages.ALL, checks.packages);
        checks.sim = new SimObservation(SimObservation.Status.UNKNOWN, "unknown");
        assertTrue(new RiskEngine(checks, new RiskPolicy(true, false, true)).evaluate(config()).passed);
    }

    @Test
    public void allFifteenCandidatesAreDeclaredVisibleWithoutBroadPackagePermission() throws Exception {
        Path path = Path.of("src/main/AndroidManifest.xml");
        if (!Files.exists(path)) path = Path.of("app/src/main/AndroidManifest.xml");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Element manifest = factory.newDocumentBuilder().parse(path.toFile()).getDocumentElement();
        Element queries = (Element) manifest.getElementsByTagName("queries").item(0);
        Set<String> names = new HashSet<>();
        NodeList packages = queries.getElementsByTagName("package");
        for (int i = 0; i < packages.getLength(); i++) {
            names.add(((Element) packages.item(i)).getAttributeNS("http://schemas.android.com/apk/res/android", "name"));
        }
        assertEquals(15, RiskPackages.ALL.size());
        assertTrue(names.containsAll(RiskPackages.ALL));
        NodeList permissions = manifest.getElementsByTagName("uses-permission");
        for (int i = 0; i < permissions.getLength(); i++) {
            Element permission = (Element) permissions.item(i);
            if ("android.permission.QUERY_ALL_PACKAGES".equals(permission.getAttributeNS(
                    "http://schemas.android.com/apk/res/android", "name"))) {
                // A library removal marker prevents this permission from entering the merged app.
                assertEquals("remove", permission.getAttributeNS("http://schemas.android.com/tools", "node"));
            }
        }
    }

    private static JSONObject config() throws Exception {
        return new JSONObject().put("attributionId", "server-attribution").put("ip", 1);
    }

    private static RiskEngine engine(Checks checks) { return new RiskEngine(checks, RiskPolicy.defaults()); }

    static final class Checks implements RiskEngine.DeviceChecks {
        int simCalls;
        final List<String> packages = new ArrayList<>();
        SimObservation sim = new SimObservation(SimObservation.Status.PRESENT, "ready");
        String installed = "";
        RuntimeException simError;
        RuntimeException packageError;

        @Override public SimObservation sim() {
            simCalls++;
            if (simError != null) throw simError;
            return sim;
        }

        @Override public boolean isPackageInstalled(String name) {
            packages.add(name);
            if (packageError != null) throw packageError;
            return installed.equals(name);
        }
    }
}
