package com.phoenix.core.utils;

import static com.phoenix.utils.TransactionManager.IACTIVITY_MANAGER;
import static com.phoenix.utils.TransactionManager.TRANSACTION_broadcastIntent;
import static com.phoenix.utils.TransactionManager.initBinder;
import static com.phoenix.utils.TransactionManager.mRemote;

import android.content.Intent;
import android.os.Build;
import android.os.Parcel;
import android.os.UserHandle;

import com.phoenix.core.BuildConfig;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;
import com.phoenix.utils.UriHelper;

public class BroadcastUtils {

    private static Parcel _data = null;

    public static void setParcelData(Intent intent) {
        initBinder();
        /**
         * @Override public int broadcastIntent(android.app.IApplicationThread caller, android.content.Intent intent, java.lang.String resolvedType, android.content.IIntentReceiver resultTo, int resultCode, java.lang.String resultData, android.os.Bundle map, java.lang.String[] requiredPermissions, int appOp, android.os.Bundle options, boolean serialized, boolean sticky, int userId) throws android.os.RemoteException
         *     {
         *         android.os.Parcel _data = android.os.Parcel.obtain();
         *         android.os.Parcel _reply = android.os.Parcel.obtain();
         *         int _result;
         *         try {
         *             _data.writeInterfaceToken(DESCRIPTOR);
         *             _data.writeStrongBinder((((caller!=null))?(caller.asBinder()):(null)));
         *             if ((intent!=null)) {
         *                 _data.writeInt(1);
         *                 intent.writeToParcel(_data, 0);
         *             }
         *             else {
         *                 _data.writeInt(0);
         *             }
         *             _data.writeString(resolvedType);
         *             _data.writeStrongBinder((((resultTo!=null))?(resultTo.asBinder()):(null)));
         *             _data.writeInt(resultCode);
         *             _data.writeString(resultData);
         *             if ((map!=null)) {
         *                 _data.writeInt(1);
         *                 map.writeToParcel(_data, 0);
         *             }
         *             else {
         *                 _data.writeInt(0);
         *             }
         *             _data.writeStringArray(requiredPermissions);
         *             _data.writeInt(appOp);
         *             if ((options!=null)) {
         *                 _data.writeInt(1);
         *                 options.writeToParcel(_data, 0);
         *             }
         *             else {
         *                 _data.writeInt(0);
         *             }
         *             _data.writeInt(((serialized)?(1):(0)));
         *             _data.writeInt(((sticky)?(1):(0)));
         *             _data.writeInt(userId);
         *             boolean _status = mRemote.transact(Stub.TRANSACTION_broadcastIntent, _data, _reply, 0);
         *             if (!_status) {
         *                 if (getDefaultImpl() != null) {
         *                     return getDefaultImpl().broadcastIntent(caller, intent, resolvedType, resultTo, resultCode, resultData, map, requiredPermissions, appOp, options, serialized, sticky, userId);
         *                 }
         *             }
         *             _reply.readException();
         *             _result = _reply.readInt();
         *         }
         *         finally {
         *             _reply.recycle();
         *             _data.recycle();
         *         }
         *         return _result;
         *     }
         */
        _data = Parcel.obtain();
        _data.writeInterfaceToken(IACTIVITY_MANAGER);
        _data.writeStrongBinder(null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (intent != null) {
                _data.writeInt(1);
                intent.writeToParcel(_data, 0);
            } else {
                _data.writeInt(0);
            }
            _data.writeString(null); // resolvedType
            _data.writeStrongBinder(null); // resultTo
            _data.writeInt(0); // resultCode
            _data.writeString(null); // resultData
            _data.writeInt(0); // map
            _data.writeStringArray(null); // requiredPermissions
            _data.writeInt(0); // appOp
            _data.writeInt(0); // options
            _data.writeInt(0); // serialized
            _data.writeInt(1); // sticky
        } else {
            intent.writeToParcel(_data, 0);
            _data.writeString(null);
            _data.writeStrongBinder(null);
            _data.writeInt(0);
            _data.writeString(null);
            _data.writeBundle(null);
            _data.writeStringArray(null);
            _data.writeInt(0);
            _data.writeInt(0);
            _data.writeInt(0);
            _data.writeInt(1); // sticky
        }
        int userId = Reflect.on(UserHandle.class).call("getCallingUserId").get();
        _data.writeInt(userId); // userId
    }

    public static boolean sendBroadcast(Intent intent) {
        if (BuildConfig.FORCE_LOG) {
            L.d("################################## - sendBroadcast: " + intent);
        }
        Parcel _reply = Parcel.obtain();
        try {
            setParcelData(intent);
            boolean retval = mRemote.transact(TRANSACTION_broadcastIntent, _data, _reply, 0);
            if (BuildConfig.FORCE_LOG) {
                L.d("[+] transact sendBroadcast: " + UriHelper.decodeIntentUri(intent) + " ==> [" + retval + "]");
            }
            return retval;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to transact sendBroadcast: ", tr);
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
}
