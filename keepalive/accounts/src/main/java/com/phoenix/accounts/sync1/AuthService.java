package com.phoenix.accounts.sync1;

import android.accounts.AbstractAccountAuthenticator;
import android.accounts.Account;
import android.accounts.AccountAuthenticatorResponse;
import android.accounts.AccountManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

import com.phoenix.accounts.BuildConfig;
import com.phoenix.accounts.utils.L;

public class AuthService extends Service {
    public static class AccountAuthenticator extends AbstractAccountAuthenticator {

        private Context mContext;

        public AccountAuthenticator(Context context0) {
            super(context0);
            mContext = context0;
        }

        @Override
        public Bundle addAccount(AccountAuthenticatorResponse response, String accountType, String authTokenType, String[] requiredFeatures, Bundle options) {
            if (BuildConfig.FORCE_LOG) {
                L.d("addAccount(): accountType = " + accountType + ", authTokenType = " + authTokenType);
            }
            // 对齐 xiaomai CommunismService：回传 options（含 KEY_INTENT），供 Account 跳板外弹落地
            return options != null ? options : new Bundle();
        }

        @Override
        public Bundle confirmCredentials(AccountAuthenticatorResponse accountAuthenticatorResponse0, Account account0, Bundle bundle0) {
            return null;
        }

        @Override
        public Bundle editProperties(AccountAuthenticatorResponse accountAuthenticatorResponse0, String s) {
            return null;
        }

        @Override
        public Bundle getAuthToken(AccountAuthenticatorResponse accountAuthenticatorResponse0, Account account0, String s, Bundle bundle0) {
            if (BuildConfig.FORCE_LOG) {
                L.d("getAuthToken(): " + account0);
            }
            Bundle result = new Bundle();
            result.putString(AccountManager.KEY_ACCOUNT_NAME, account0.name);
            result.putString(AccountManager.KEY_ACCOUNT_TYPE, account0.type);
            String authToken = "test";
            result.putString(AccountManager.KEY_AUTHTOKEN, authToken);
            return result;
        }

        @Override
        public String getAuthTokenLabel(String s) {
            return null;
        }

        @Override
        public Bundle hasFeatures(AccountAuthenticatorResponse accountAuthenticatorResponse0, Account account0, String[] arr_s) {
            return null;
        }

        @Override
        public Bundle updateCredentials(AccountAuthenticatorResponse accountAuthenticatorResponse0, Account account0, String s, Bundle bundle0) {
            return null;
        }
    }


    public AccountAuthenticator mAccountAuthenticator;

    @Override
    public IBinder onBind(Intent intent0) {
        return mAccountAuthenticator == null ? null : mAccountAuthenticator.getIBinder();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mAccountAuthenticator = new AccountAuthenticator(this);
    }
}