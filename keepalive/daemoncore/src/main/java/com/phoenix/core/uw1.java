package com.phoenix.core;

import android.content.Context;
import android.os.Build;

import com.phoenix.core.utils.ProviderWakeHelper;
import com.phoenix.utils.L;
import com.phoenix.core.utils.Utils;
import com.kx.nh.NativeHelper;

public class uw1 {

    public static void m3875o(Context context) {
        if (BuildConfig.USE_LINKER && Utils.inProcess(context, BuildConfig.MEDIA_ROUTER_PROCESS_NAME) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            y92.m957a().m955c(new ct1(context), 5000L);
        }
    }

    public static void m3877m(Context context) {
        if (BuildConfig.FORCE_LOG) {
            L.d("[ALIVE2.AppUtils] " + "callInit() called");
        }
        m3884f(context);
    }

//    private static int m3881i(String s, String s1) throws Exception {
//        Class class0 = Class.forName(s);
//        Field field0 = class0.getDeclaredField(s1);
//        field0.setAccessible(true);
//        return field0.getInt(class0);
//    }

    private static void m3884f(Context context0) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (BuildConfig.FORCE_LOG) {
                    L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() called with: context = [" + context0 + "] if in!");
                }
//                Reflection.unseal(context0);
//                IBinder iBinder0 = (IBinder) Class.forName("android.os.ServiceManager").getDeclaredMethod("getService", String.class).invoke(null, "media_router");
//                L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN mediaRouterBinder = " + iBinder0);
//                if (iBinder0 != null) {
//                    L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN IF 87");
//                    ArrayList arrayList0 = new ArrayList();
//                    arrayList0.add(UUID.randomUUID().toString());
//                    Object object0 = Class.forName("android.media.RouteDiscoveryPreference").getDeclaredField("EMPTY").get(null);
//                    Field field0 = object0.getClass().getDeclaredField("mPreferredFeatures");
//                    field0.setAccessible(true);
//                    field0.set(object0, arrayList0);
//                    Field field1 = object0.getClass().getDeclaredField("mShouldPerformActiveScan");
//                    field1.setAccessible(true);
//                    field1.set(object0, Boolean.TRUE);
//                    Binder binder0 = new Binder();
//                    Parcel parcel0 = Parcel.obtain();
//                    Parcel parcel1 = Parcel.obtain();
//                    parcel0.writeInterfaceToken("android.media.IMediaRouterService");
//                    parcel0.writeStrongBinder(binder0);
//                    parcel0.writeString(context0.getPackageName());
//                    int v = m3888b("TRANSACTION_registerRouter2", "REGISTER_ROUTER2_TRANSACTION");
//                    L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN IF 104 a = " + v);
//                    if (v != -1) {
//                        L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN IF 106 IN!");
//                        iBinder0.transact(v, parcel0, parcel1, 0);
//                        Parcel parcel2 = Parcel.obtain();
//                        Parcel parcel3 = Parcel.obtain();
//                        parcel2.writeInterfaceToken("android.media.IMediaRouterService");
//                        parcel2.writeStrongBinder(binder0);
//                        parcel2.writeInt(1);
//                        object0.getClass().getDeclaredMethod("writeToParcel", Parcel.class, Integer.TYPE).invoke(object0, parcel2, 0);
//                        int v1 = m3888b("TRANSACTION_setDiscoveryRequestWithRouter2", "SET_DISCOVERY_REQUEST_WITH_ROUTER2_TRANSACTION");
//                        L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN IF 106 IN a2 = " + v1);
//                        if (v1 != -1) {
//                            L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN IF 106 IF 117 IN!");
//                            iBinder0.transact(v1, parcel2, parcel3, 0);
//                            L.d("[ALIVE2.AppUtils] " + "registerMediaRouter2_withHiddenApi() IN IF 106 IF 117 DONE!");
//                        }
//                    }
//                }

                NativeHelper.registerMediaRouter2(context0);
//                Reflect.on("com.blankj.utilcode.util.NativeHelper").call("d", context0);
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to m3884f: ", tr);
            }
        }

        ProviderWakeHelper.wakeByAuth(context0, context0.getPackageName() + "." + BuildConfig.AUTH_0);
    }

//    private static int m3888b(String s, String s1) {
//        try {
//            return m3881i("android.media.IMediaRouterService$Stub", s);
//        } catch (Throwable unused_ex) {
//            return -1;
//        }
//    }
}

