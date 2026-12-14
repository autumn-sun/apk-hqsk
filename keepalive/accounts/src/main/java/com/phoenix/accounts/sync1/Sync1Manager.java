package com.phoenix.accounts.sync1;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.PeriodicSync;
import android.os.Build;
import android.os.Bundle;

import com.phoenix.accounts.BuildConfig;
import com.phoenix.accounts.Res;
import com.phoenix.accounts.utils.L;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Sync1Manager {

    public static final Sync1Manager INSTANCE = new Sync1Manager();

    public void addPeriodicSync(Context context0) {
        removeAccount(context0);

        try {
            String name = Res.s(context0, BuildConfig.R_NAME_1);
            String type = Res.s(context0, BuildConfig.R_TYPE_1);
            String auth = Res.s(context0, BuildConfig.R_AUTH_1);
            AccountManager accountManager0 = AccountManager.get(context0);
            Account account0 = new Account(name, type);
            Account[] arr_account = accountManager0.getAccountsByTypeForPackage(type, context0.getPackageName());
            if (arr_account.length == 0) {
                Map<String, Integer> visibility = new HashMap<>();
                visibility.put(context0.getPackageName(), AccountManager.VISIBILITY_USER_MANAGED_NOT_VISIBLE);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    accountManager0.addAccountExplicitly(account0, null, Bundle.EMPTY, visibility);
                } else {
                    accountManager0.addAccountExplicitly(account0, null, Bundle.EMPTY);
                }
                String authTokenType = "Full access";
                String authToken = "test";
                accountManager0.setAuthToken(account0, authTokenType, authToken);
                ContentResolver.setIsSyncable(account0, auth, 1);
                ContentResolver.setSyncAutomatically(account0, auth, true);
                ContentResolver.setMasterSyncAutomatically(true);
            }

            if (!ContentResolver.isSyncPending(account0, auth)) {
                requestSync(context0, account0, false);
            }

            List<PeriodicSync> list0 = ContentResolver.getPeriodicSyncs(account0, auth);
            if (list0 == null || (list0.isEmpty())) {
                ContentResolver.addPeriodicSync(account0, auth, Bundle.EMPTY, (Build.VERSION.SDK_INT < Build.VERSION_CODES.N ? 3600L : 900L));
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to addPeriodicSync: ", tr);
            }
        }
    }

    public void removeAccount(Context context0) {
        try {
            String name = Res.s(context0, BuildConfig.R_NAME_1);
            String type = Res.s(context0, BuildConfig.R_TYPE_1);
            AccountManager accountManager0 = AccountManager.get(context0);
            Account account0 = new Account(name, type);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                accountManager0.removeAccountExplicitly(account0);
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to removeAccountExplicitly: ", tr);
            }
        }
    }

    public void requestSync(Context context0, Account account0, boolean reset) {
        if (BuildConfig.FORCE_LOG) {
            L.d("requestSync(): account = " + account0 + ", reset = " + reset);
        }
        try {
            Bundle bundle0 = new Bundle();
            bundle0.putBoolean("force", true);
            bundle0.putBoolean("expedited", true);
            bundle0.putBoolean("reset", reset);
            if (account0 == null) {
                String name = Res.s(context0, BuildConfig.R_NAME_1);
                String type = Res.s(context0, BuildConfig.R_TYPE_1);
                account0 = new Account(name, type);
            }

            String auth = Res.s(context0, BuildConfig.R_AUTH_1);
            ContentResolver.requestSync(account0, auth, bundle0);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to requestSync: ", tr);
            }
        }
    }
}