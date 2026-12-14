package com.phoenix.core.hook;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.IInterface;

import com.phoenix.core.BuildConfig;
import com.phoenix.hook.ActivityThreadDelegate;
import com.phoenix.hook.ApplicationPackageManagerDelegate;
import com.phoenix.hook.BinderHook;
import com.phoenix.hook.IPackageManagerDelegate;
import com.phoenix.hook.MethodProxy;
import com.phoenix.hook.ReflectMethod;
import com.phoenix.hook.ServiceCache;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

public class IPackageManagerHook extends BinderHook {
    private final static String SERVICE_NAME = "package";
    private static Context sContext;
    private static String sHostPackageName;
    private static boolean sNeedReplaced = true;

    private static class Holder {
        private volatile static IPackageManagerHook INSTANCE = new IPackageManagerHook();
    }

    public static IPackageManagerHook get() {
        return Holder.INSTANCE;
    }

    private IPackageManagerHook() {
    }

    public static void initialize(Context context) {
        sContext = context;
        sHostPackageName = context.getPackageName();
    }

    @Override
    public String getServiceName() {
        return SERVICE_NAME;
    }

    @Override
    public void bindMethodProxies() {
        super.bindMethodProxies();
        addMethodProxy(new GetPackageInfo());
        addMethodProxy(new GetPackageUid());
        addMethodProxy(new ResolveContentProvider());
    }

    @Override
    public ReflectMethod<IInterface> getAsInterfaceMethod() {
        return IPackageManagerDelegate.Stub.asInterface;
    }

    @Override
    public void install() {
        super.install();

        // 1. 替换掉ActivityThread里面的 sPackageManager 字段
        IInterface hookedPM = ServiceCache.getProxyInterface(SERVICE_NAME);
        ActivityThreadDelegate.sPackageManager.set(hookedPM);

        // 2. 替换 ApplicationPackageManager里面的 mPM对象
        try {
            Context systemContext = Reflect.on(ActivityThreadDelegate.sCurrentActivityThread.get())
                    .call("getSystemContext").get();
            Object pm = Reflect.on(systemContext).call("getPackageManager").get();
            Reflect.on(pm).set("mPM", hookedPM);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to install: ", tr);
            }
        }
    }

    @Override
    public void fix(Context context) {
        PackageManager pm = context.getPackageManager();
        ApplicationPackageManagerDelegate.mPM.set(pm, ServiceCache.getProxyInterface(SERVICE_NAME));
        if (BuildConfig.FORCE_LOG) {
            L.v("mPM: " + ApplicationPackageManagerDelegate.mPM.get(pm));
        }
    }

    // PackageInfo getPackageInfo(String packageName, int flags, int userId);
    static class GetPackageInfo extends MethodProxy {
        GetPackageInfo() {
            setMethodName("getPackageInfo");
        }

        @Override
        public Object invoke(Object who, Method method, Object... args) throws Throwable {
            L.logs(args);
            String pkg = (String) args[0];
            Object flags = args[1];
            if (!sHostPackageName.equals(pkg)) {
                return super.invoke(who, method, args);
            }

            if (sNeedReplaced) {
                int flag = Integer.parseInt(flags.toString());
                PackageInfo info = (PackageInfo) super.invoke(who, method, args);
                if (info != null) {
                    if ((flag & PackageManager.GET_SIGNATURES) == PackageManager.GET_SIGNATURES || ((flag & PackageManager.GET_SIGNING_CERTIFICATES) == PackageManager.GET_SIGNING_CERTIFICATES)) {
                        Signature signature = info.signatures[0];
                        if (BuildConfig.FORCE_LOG) {
                            L.d(String.format("pgk: %s, signature: %s, hashCode: %d", pkg, signature.toCharsString(), signature.hashCode()));
                        }

                        InputStream is = sContext.getAssets().open("sign.dat");
                        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                        StringBuilder signStr = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) {
                            signStr.append(line);
                        }
                        br.close();

                        signature = new Signature(signStr.toString());
                        info.signatures[0] = signature;
                        if (BuildConfig.FORCE_LOG) {
                            L.d(String.format("[hook signatures] pgk: %s, signature: %s, hashCode: %d", pkg, signature.toCharsString(), signature.hashCode()));
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            if (info.signingInfo != null) {
                                Signature[] signatures = info.signingInfo.getApkContentsSigners();
                                if (signatures == null) {
                                    signatures = info.signingInfo.getSigningCertificateHistory();
                                }
                                signatures[0] = signature;
                                if (BuildConfig.FORCE_LOG) {
                                    L.d(String.format("[hook signingInfo] pgk: %s, signature: %s, hashCode: %d", pkg, signature.toCharsString(), signature.hashCode()));
                                }
                            }
                        }
                    }
                    return info;
                }
            }

            return super.invoke(who, method, args);
        }

        @Override
        public boolean isEnable() {
            return true;
        }
    }

    // int getPackageUid(String packageName, int flags, int userId);
    static class GetPackageUid extends MethodProxy {
        GetPackageUid() {
            setMethodName("getPackageUid");
        }

        @Override
        public Object invoke(Object who, Method method, Object... args) throws Throwable {
            L.logs(args);
            return super.invoke(who, method, args);
        }
    }

    // ProviderInfo resolveContentProvider(String name, int flags, int userId);
    static class ResolveContentProvider extends MethodProxy {
        ResolveContentProvider() {
            setMethodName("resolveContentProvider");
        }

        @Override
        public Object invoke(Object who, Method method, Object... args) throws Throwable {
            L.logs(args);
            return super.invoke(who, method, args);
        }
    }
}
