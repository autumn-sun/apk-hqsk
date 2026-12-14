package com.phoenix.core.utils;

import android.content.Intent;
import android.os.IBinder;
import android.os.Parcel;

import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;
import com.phoenix.utils.UriHelper;

public class StarterRawActivityUtils {

    private static int invoke(String s, String s1) {
        try {
            return Reflect.on("android.app.IActivityManager$Stub").get(s);
        } catch (Throwable tr) {
            try {
                return Reflect.on("android.app.IActivityManager").get(s1);
            } catch (Throwable tr1) {
                L.e("Error to invoke: ", tr1);
            }
        }
        return -1;
    }

    public static int startActivity(Intent intent0, String callingPackage) {
        L.d("intent: " + UriHelper.decodeIntentUri(intent0) + ", callingPackage: " + callingPackage);
        Parcel _data = Parcel.obtain();
        Parcel _reply = Parcel.obtain();
        try {
            _data.writeInterfaceToken("android.app.IActivityManager");
            _data.writeStrongBinder(null);
            _data.writeString(callingPackage);
            if (intent0 != null) {
                _data.writeInt(1);
                intent0.writeToParcel(_data, 0);
            } else {
                _data.writeInt(0);
            }
            _data.writeString(null); // resolvedType
            _data.writeStrongBinder(null); // resultTo
            _data.writeString(null); // resultWho
            _data.writeInt(0); // requestCode
            _data.writeInt(0); // flags
            _data.writeInt(0); // profilerInfo
            _data.writeInt(0); // options

            IBinder mRemote = Reflect.on("android.os.ServiceManager").call("getService", "activity").get();
            boolean ret1 = mRemote.transact(invoke("TRANSACTION_startActivity", "START_ACTIVITY_TRANSACTION"), _data, null, 0);
            int ret2 = -1;
            if (ret1) {
                _reply.readException();
                ret2 = _reply.readInt();
            }

            L.d("startActivity(), ret1 = " + ret1 + ", ret2 = " + ret2);
            return ret2;
        } catch (Throwable tr) {
            L.e("Error to startActivity: ", tr);
        } finally {
            _data.recycle();
            _reply.recycle();
        }

        return -1;
    }
}