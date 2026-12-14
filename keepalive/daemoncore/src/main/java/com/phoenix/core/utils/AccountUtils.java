//package com.phoenix.core.utils;
//
//import android.accounts.IAccountManagerResponse.Stub;
//import android.content.Context;
//import android.os.Bundle;
//import android.os.IBinder;
//import android.os.Parcel;
//
//import com.phoenix.core.BuildConfig;
//import com.phoenix.utils.L;
//import com.phoenix.utils.Reflect;
//
//public class AccountUtils {
//
//    public static final AccountUtils INSTANCE;
//    public static final String TAG;
//    private IBinder mRemote;
//    public int TRANSACTION_addAccount;
//
//    static {
//        TAG = "ACCOUNT_UTILS";
//        INSTANCE = new AccountUtils();
//    }
//
//    private class AccountManagerResponseStub extends Stub {
//        @Override
//        public void onError(int v, String s) {
//            if (BuildConfig.FORCE_LOG) {
//                L.d("onError(), code = " + v);
//            }
//        }
//
//        @Override
//        public void onResult(Bundle bundle0) {
//            if (BuildConfig.FORCE_LOG) {
//                L.d("onResult(), bundle = " + bundle0);
//            }
//        }
//    }
//
//    private int invokeTransaction(String className, String method) {
//        try {
//            return Reflect.on(className + "$Stub").get("TRANSACTION_" + method);
//        } catch (Throwable tr) {
//            tr.printStackTrace();
//            return -1;
//        }
//    }
//
//    public void addAccount(Context context, String accountType, String authTokenType) {
//        if (mRemote == null) {
//            try {
//                mRemote = Reflect.on("android.os.ServiceManager").call("getService", "account").get();
//            } catch (Throwable tr) {
//                tr.printStackTrace();
//            }
//        }
//
//        if (BuildConfig.FORCE_LOG) {
//            L.d("addAccount(), mRemote = " + mRemote);
//        }
//
//        if (mRemote != null) {
//            Parcel _data = Parcel.obtain();
//            Parcel _reply = Parcel.obtain();
//            try {
//                _data.writeInterfaceToken("android.accounts.IAccountManager");
//                _data.writeStrongBinder(new AccountManagerResponseStub().asBinder());
//                _data.writeString(accountType); // accountType
//                _data.writeString(authTokenType); // authTokenType
//                _data.writeStringArray(null); // requiredFeatures
//                _data.writeInt(1); // expectActivityLaunch ? 1 : 0
//                Bundle options = new Bundle();
//                if (options != null) {
//                    _data.writeInt(1);
//                    options.putString("androidPackageName", context.getPackageName());
//                    options.writeToParcel(_data, 0);
//                } else {
//                    _data.writeInt(0);
//                }
//
//                TRANSACTION_addAccount = invokeTransaction("android.accounts.IAccountManager", "addAccount");
//                if (BuildConfig.FORCE_LOG) {
//                    L.d("addAccount(), TRANSACTION_addAccount = " + TRANSACTION_addAccount);
//                }
//                mRemote.transact(TRANSACTION_addAccount, _data, _reply, 0);
//            } catch (Throwable tr) {
//                tr.printStackTrace();
//            } finally {
//                _data.recycle();
//                _reply.recycle();
//            }
//        }
//    }
//}
