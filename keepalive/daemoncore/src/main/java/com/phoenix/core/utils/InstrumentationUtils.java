package com.phoenix.core.utils;

import static com.phoenix.utils.TransactionManager.TRANSACTION_startInstrumentation;
import static com.phoenix.utils.TransactionManager.initBinder;
import static com.phoenix.utils.TransactionManager.mRemote;

import android.content.ComponentName;
import android.os.Parcel;
import android.os.UserHandle;

import com.phoenix.core.BuildConfig;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;
import com.phoenix.utils.TransactionManager;

public class InstrumentationUtils {

    private static Parcel _data = null;

    public static void setParcelData(ComponentName className) {
        initBinder();
        _data = Parcel.obtain();
        _data.writeInterfaceToken(TransactionManager.IACTIVITY_MANAGER);
        if (className != null) {
            _data.writeInt(1);
            className.writeToParcel(_data, 0);
        } else {
            _data.writeInt(0); /* className == null */
        }
        _data.writeString(null); /* profileFile */
        _data.writeInt(0); /* flags */
        _data.writeInt(0); /* arguments == null */
        _data.writeStrongBinder(null); /* watcher */
        _data.writeStrongBinder(null); /* connection */
        int userId = Reflect.on(UserHandle.class).call("getCallingUserId").get();
        _data.writeInt(userId); /* userId */
        _data.writeString(null); /* abiOverride */
    }

    public static boolean startInstrumentation(ComponentName className) {
        if (BuildConfig.FORCE_LOG) {
            L.d("################################## - startInstrumentation: " + className);
        }
        /**
         * public boolean startInstrumentation(android.content.ComponentName className, java.lang.String profileFile, int flags, android.os.Bundle arguments, android.app.IInstrumentationWatcher watcher, android.app.IUiAutomationConnection connection, int userId, java.lang.String abiOverride) throws android.os.RemoteException
         *       {
         *         android.os.Parcel _data = android.os.Parcel.obtain();
         *         android.os.Parcel _reply = android.os.Parcel.obtain();
         *         boolean _result;
         *         try {
         *           _data.writeInterfaceToken(DESCRIPTOR);
         *           if ((className!=null)) {
         *             _data.writeInt(1);
         *             className.writeToParcel(_data, 0);
         *           }
         *           else {
         *             _data.writeInt(0);
         *           }
         *           _data.writeString(profileFile);
         *           _data.writeInt(flags);
         *           if ((arguments!=null)) {
         *             _data.writeInt(1);
         *             arguments.writeToParcel(_data, 0);
         *           }
         *           else {
         *             _data.writeInt(0);
         *           }
         *           _data.writeStrongBinder((((watcher!=null))?(watcher.asBinder()):(null)));
         *           _data.writeStrongBinder((((connection!=null))?(connection.asBinder()):(null)));
         *           _data.writeInt(userId);
         *           _data.writeString(abiOverride);
         *           boolean _status = mRemote.transact(Stub.TRANSACTION_startInstrumentation, _data, _reply, 0);
         *           if (!_status && getDefaultImpl() != null) {
         *             return getDefaultImpl().startInstrumentation(className, profileFile, flags, arguments, watcher, connection, userId, abiOverride);
         *           }
         *           _reply.readException();
         *           _result = (0!=_reply.readInt());
         *         }
         *         finally {
         *           _reply.recycle();
         *           _data.recycle();
         *         }
         *         return _result;
         *       }
         */
        Parcel _reply = Parcel.obtain();
        try {
            setParcelData(className);
            boolean retval = mRemote.transact(TRANSACTION_startInstrumentation, _data, _reply, 0);
            L.d("[+] transact startInstrumentation: " + className + " ==> [" + retval + "]");
            return retval;
        } catch (Throwable tr) {
            L.e("Error to transact startInstrumentation: ", tr);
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
