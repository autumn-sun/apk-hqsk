package com.kx.pc;

import android.content.Intent;
import android.os.Parcel;
import android.os.Parcelable;
import android.util.Base64;

import com.phoenix.core.BuildConfig;
import com.phoenix.utils.L;

public class ClientParcel implements Parcelable {

    public String niceName;
    public String packageName;
    public String authString;
    public Intent serviceIntent;
    public boolean isForegroundService;
    public Intent instrumentIntent;

    public static final Creator<ClientParcel> CREATOR = new Creator<ClientParcel>() {
        @Override
        public ClientParcel createFromParcel(Parcel parcel) {
            return new ClientParcel(parcel);
        }

        @Override
        public ClientParcel[] newArray(int i) {
            return new ClientParcel[i];
        }
    };

    public ClientParcel() {
    }

    public ClientParcel(Parcel parcel) {
        niceName = parcel.readString();
        packageName = parcel.readString();
        authString = parcel.readString();
        serviceIntent = parcel.readParcelable(Intent.class.getClassLoader());
        isForegroundService = parcel.readInt() != 0;
        instrumentIntent = parcel.readParcelable(Intent.class.getClassLoader());
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public String toString() {
        Parcel parcel = Parcel.obtain();
        try {
            writeToParcel(parcel, 0);
            return Base64.encodeToString(parcel.marshall(), 2);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to encodeToString: ", tr);
            }
        } finally {
            parcel.recycle();
        }
        return null;
    }

    @Override
    public void writeToParcel(Parcel parcel, int flags) {
        parcel.writeString(niceName);
        parcel.writeString(packageName);
        parcel.writeString(authString);
        parcel.writeParcelable(serviceIntent, flags);
        parcel.writeInt(isForegroundService ? 1 : 0);
        parcel.writeParcelable(instrumentIntent, flags);
    }

    public String string() {
        if (BuildConfig.FORCE_LOG) {
            return "ClientParcel{" +
                    "niceName='" + niceName + '\'' +
                    ", packageName='" + packageName + '\'' +
                    ", authString='" + authString + '\'' +
                    ", serviceIntent=" + serviceIntent +
                    ", isForegroundService=" + isForegroundService +
                    ", instrumentIntent=" + instrumentIntent +
                    '}';
        } else {
            return null;
        }
    }
}