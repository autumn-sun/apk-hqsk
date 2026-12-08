package gc.cp.jsj.risk;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** User-supplied installed-package checks; independent from the launcher's package name. */
public final class RiskPackages {
    private RiskPackages() {}

    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            "com.heytap.ocsp.client", "com.teamtalk.im", "kim.kuaishou.com",
            "com.ss.android.lark.kami", "com.huawei.welink", "com.bytedance.ad.deliver",
            "com.baidu.fengchao.ui", "com.bytedance.ad.videotool", "com.ss.android.lark",
            "com.baidu.hi", "com.hihonor.adreview", "com.yiqixie.kem", "com.iknow.client",
            "com.vivojsft.vmail", "cn.jb321.android.jbzs"));
}
