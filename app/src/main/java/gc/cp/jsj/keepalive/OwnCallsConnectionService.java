package gc.cp.jsj.keepalive;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Connection;
import android.telecom.ConnectionRequest;
import android.telecom.ConnectionService;
import android.telecom.DisconnectCause;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.util.Log;

import androidx.annotation.RequiresApi;

import java.util.concurrent.atomic.AtomicBoolean;

@RequiresApi(api = Build.VERSION_CODES.O)
public class OwnCallsConnectionService extends ConnectionService {
    private static final String TAG = "CallCS";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long HANGUP_MS = 600L;
    /**
     * setActive() returns before Telecom commits ACTIVE. Honor policy-control
     * aborts startActivity while the call is still RINGING, so wait past that commit.
     */
    private static final long LAUNCH_AFTER_ACTIVE_MS = 250L;

    @Override
    public Connection onCreateIncomingConnection(PhoneAccountHandle connectionManagerPhoneAccount,
                                                 ConnectionRequest request) {
        Log.i(TAG, "onCreateIncomingConnection");
        final AtomicBoolean notified = new AtomicBoolean(false);
        final Connection connection = new Connection() {
            @Override
            public void onShowIncomingCallUi() {
                activateOnce(this, notified);
            }

            @Override
            public void onAnswer() {
                activateOnce(this, notified);
            }

            @Override
            public void onReject() {
                setDisconnected(new DisconnectCause(DisconnectCause.REJECTED));
                destroy();
            }

            @Override
            public void onDisconnect() {
                setDisconnected(new DisconnectCause(DisconnectCause.LOCAL));
                destroy();
            }
        };
        connection.setConnectionProperties(Connection.PROPERTY_SELF_MANAGED);
        connection.setCallerDisplayName("HQSK", TelecomManager.PRESENTATION_ALLOWED);
        connection.setRinging();
        MAIN.post(() -> {
            try {
                if (connection.getState() == Connection.STATE_RINGING) {
                    activateOnce(connection, notified);
                }
            } catch (Throwable t) {
                Log.e(TAG, "force ACTIVE failed", t);
            }
        });
        return connection;
    }

    @Override
    public Connection onCreateOutgoingConnection(PhoneAccountHandle connectionManagerPhoneAccount,
                                                 ConnectionRequest request) {
        final AtomicBoolean notified = new AtomicBoolean(false);
        final Connection connection = new Connection() {
            @Override
            public void onDisconnect() {
                setDisconnected(new DisconnectCause(DisconnectCause.LOCAL));
                destroy();
            }
        };
        connection.setConnectionProperties(Connection.PROPERTY_SELF_MANAGED);
        connection.setDialing();
        activateOnce(connection, notified);
        return connection;
    }

    private void activateOnce(Connection connection, AtomicBoolean notified) {
        if (!notified.compareAndSet(false, true)) {
            return;
        }
        try {
            connection.setActive();
        } catch (Throwable t) {
            Log.e(TAG, "setActive failed", t);
        }
        MAIN.postDelayed(() -> OwnCallsBridge.notifyCallActive(this), LAUNCH_AFTER_ACTIVE_MS);
        hangupLater(connection);
    }

    private static void hangupLater(Connection connection) {
        MAIN.postDelayed(() -> {
            try {
                connection.setDisconnected(new DisconnectCause(DisconnectCause.LOCAL));
                connection.destroy();
            } catch (Throwable ignored) {
            }
        }, HANGUP_MS);
    }
}
