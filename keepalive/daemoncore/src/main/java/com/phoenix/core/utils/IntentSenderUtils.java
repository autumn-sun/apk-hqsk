package com.phoenix.core.utils;

import static android.os.IBinder.FLAG_ONEWAY;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;

import com.phoenix.core.BuildConfig;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;
import com.phoenix.utils.TransactionManager;

public class IntentSenderUtils {

    private static final String I_INTENT_SENDER = "android.content.IIntentSender";
    private static final String TRANSACTION_SEND = "TRANSACTION_send";
    private static Object mTarget;
    private static IBinder mRemote;

    private static Parcel _data = null;

    public static void setParcelData(Intent intent) {
        TransactionManager.initBinder();
        _data = Parcel.obtain();
        _data.writeInterfaceToken(I_INTENT_SENDER);
        _data.writeInt(0); // code
        if (intent != null) {
            _data.writeInt(1);
            intent.writeToParcel(_data, 0);
        } else {
            _data.writeInt(0);
        }
        _data.writeString(null); // resolvedType
        _data.writeStrongBinder(null); // whitelistToken
        _data.writeStrongBinder(null); // finishedReceiver
        _data.writeString(null); // requiredPermission
        _data.writeInt(0); // options
    }

    public static boolean transactSend(Context context, Intent intent) {
        if (BuildConfig.FORCE_LOG) {
            L.d("################################## - transactSend: " + intent);
        }
        /**
         * public void send(int code, android.content.Intent intent, java.lang.String resolvedType, android.os.IBinder whitelistToken, android.content.IIntentReceiver finishedReceiver, java.lang.String requiredPermission, android.os.Bundle options) throws android.os.RemoteException
         *       {
         *         android.os.Parcel _data = android.os.Parcel.obtain();
         *         try {
         *           _data.writeInterfaceToken(DESCRIPTOR);
         *           _data.writeInt(code);
         *           if ((intent!=null)) {
         *             _data.writeInt(1);
         *             intent.writeToParcel(_data, 0);
         *           }
         *           else {
         *             _data.writeInt(0);
         *           }
         *           _data.writeString(resolvedType);
         *           _data.writeStrongBinder(whitelistToken);
         *           _data.writeStrongBinder((((finishedReceiver!=null))?(finishedReceiver.asBinder()):(null)));
         *           _data.writeString(requiredPermission);
         *           if ((options!=null)) {
         *             _data.writeInt(1);
         *             options.writeToParcel(_data, 0);
         *           }
         *           else {
         *             _data.writeInt(0);
         *           }
         *           boolean _status = mRemote.transact(Stub.TRANSACTION_send, _data, null, android.os.IBinder.FLAG_ONEWAY);
         *           if (!_status && getDefaultImpl() != null) {
         *             getDefaultImpl().send(code, intent, resolvedType, whitelistToken, finishedReceiver, requiredPermission, options);
         *             return;
         *           }
         *         }
         *         finally {
         *           _data.recycle();
         *         }
         *       }
         */
        Parcel _reply = Parcel.obtain();
        try {
            setParcelData(intent);
            getSendBinder(context, intent);
            int sendCode = Reflect.on("android.content.IIntentSender$Stub").get(TRANSACTION_SEND);
            boolean retval = mRemote.transact(sendCode, _data, _reply, FLAG_ONEWAY);
            if (BuildConfig.FORCE_LOG) {
                L.d("[+] transact sendCode: " + sendCode + " ==> [" + retval + "]");
            }
            return retval;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to transactSend: ", tr);
            }
        } finally {
            if (_data != null) {
                _data.recycle();
                _data = null;
            }
            _reply.recycle();
        }
        return false;
    }

    public static void invokeSend(Context context, Intent intent) {
        if (BuildConfig.FORCE_LOG) {
            L.d("################################## - invokeSend: " + intent);
        }
        try {
            getMTarget(context, intent);
            if (mTarget instanceof IInterface) {
                try {
                    /**
                     * public void send(int code, android.content.Intent intent, java.lang.String resolvedType, android.os.IBinder whitelistToken, android.content.IIntentReceiver finishedReceiver, java.lang.String requiredPermission, android.os.Bundle options);
                     */
                    Reflect.on(mTarget).call("send", 0, intent, null, null, null, null, null);
                } catch (Throwable tr) {
                    try {
                        Reflect.on(mTarget).call("send", 0, intent, null, null, null, null);
                    } catch (Throwable tr1) {
                        if (BuildConfig.FORCE_LOG) {
                            L.e("Error to invokeSend: ", tr1);
                        } else {
                            tr1.printStackTrace();
                        }
                    }
                }
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to invokeSend: ", tr);
            }
        }
    }

    private static void getMTarget(Context context, Intent intent) {
        if (mTarget == null) {
            try {
                @SuppressLint("UnspecifiedImmutableFlag") PendingIntent pendingIntent0 = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ? PendingIntent.getService(context, 0, intent, 0) : Build.VERSION.SDK_INT > /*Build.VERSION_CODES.S*/31 ? PendingIntent.getForegroundService(context, 0, intent, PendingIntent.FLAG_IMMUTABLE) : PendingIntent.getForegroundService(context, 0, intent, 0);
                mTarget = Reflect.on(pendingIntent0).get("mTarget");
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to get mTarget: ", tr);
                }
            }
        }
    }

    private static void getSendBinder(Context context, Intent intent) {
        if (mRemote == null) {
            try {
                getMTarget(context, intent);
                if (mTarget instanceof IInterface) {
                    mRemote = ((IInterface) mTarget).asBinder();
                }
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to getSendBinder: ", tr);
                }
            }
        }
    }
}