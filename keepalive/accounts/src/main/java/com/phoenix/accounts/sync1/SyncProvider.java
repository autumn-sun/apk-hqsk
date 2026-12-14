package com.phoenix.accounts.sync1;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;


public class SyncProvider extends ContentProvider {

    @Override
    public Bundle call(String method, String s1, Bundle bundle0) {
        return super.call(method, s1, bundle0);
    }

    @Override
    public int delete(Uri uri0, String s, String[] arr_s) {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public String getType(Uri uri0) {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public Uri insert(Uri uri0, ContentValues contentValues0) {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public boolean onCreate() {
        Sync1Manager.INSTANCE.removeAccount(getContext());
        Sync1Manager.INSTANCE.addPeriodicSync(getContext());
        return false;
    }

    @Override
    public Cursor query(Uri uri0, String[] arr_s, String s, String[] arr_s1, String s1) {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public int update(Uri uri0, ContentValues contentValues0, String s, String[] arr_s) {
        throw new UnsupportedOperationException("Not implemented");
    }
}