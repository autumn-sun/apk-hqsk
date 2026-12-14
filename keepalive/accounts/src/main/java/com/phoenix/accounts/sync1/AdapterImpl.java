package com.phoenix.accounts.sync1;

import android.accounts.Account;
import android.content.Context;
import android.content.ISyncAdapter;
import android.content.ISyncAdapterUnsyncableAccountCallback;
import android.content.ISyncContext;
import android.content.SyncResult;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.phoenix.accounts.BuildConfig;
import com.phoenix.accounts.utils.L;

/**
 * One adapter, three former wake behaviors:
 * soft error is returned to SyncManager (sync2/sync3),
 * a 15s follow-up sync carries reset (sync2),
 * cancel schedules another sync without waiting for charge (sync1/sync3).
 */
public class AdapterImpl extends ISyncAdapter.Stub {

    private static final long FOLLOW_UP_MS = 15_000L;

    public final Context mContext;
    private final Handler mMain = new Handler(Looper.getMainLooper());

    public AdapterImpl(Context context0) {
        mContext = context0;
    }

    @Override
    public void cancelSync(ISyncContext iSyncContext0) {
        if (BuildConfig.FORCE_LOG) {
            L.d("cancelSync()");
        }
        Sync1Manager.INSTANCE.requestSync(mContext, null, false);
    }

    @Override
    public void onUnsyncableAccount(ISyncAdapterUnsyncableAccountCallback callback) {
        if (BuildConfig.FORCE_LOG) {
            L.d("onUnsyncableAccount()");
        }
        if (callback == null) {
            return;
        }
        try {
            callback.onUnsyncableAccountDone(true);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to onUnsyncableAccountDone: ", tr);
            }
        }
    }

    @Override
    public void startSync(ISyncContext iSyncContext0, String s, Account account0, Bundle bundle0) {
        if (BuildConfig.FORCE_LOG) {
            L.d("startSync(): account = " + account0);
        }
        boolean reset = bundle0 != null && bundle0.getBoolean("reset", false);
        boolean ignoreBackoff = bundle0 != null && bundle0.getBoolean("ignore_backoff", false);
        if (ignoreBackoff) {
            finish(iSyncContext0, SyncResult.ALREADY_IN_PROGRESS);
            return;
        }
        SyncResult result = new SyncResult();
        if (reset) {
            result.stats.numIoExceptions = 0L;
            finish(iSyncContext0, result);
            Sync1Manager.INSTANCE.requestSync(mContext, null, false);
            return;
        }
        result.stats.numIoExceptions = 1L;
        finish(iSyncContext0, result);
        mMain.removeCallbacksAndMessages(null);
        mMain.postDelayed(() -> Sync1Manager.INSTANCE.requestSync(mContext, null, true), FOLLOW_UP_MS);
    }

    private static void finish(ISyncContext syncContext, SyncResult result) {
        if (syncContext == null) {
            return;
        }
        try {
            syncContext.onFinished(result);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to onFinished: ", tr);
            }
        }
    }
}
