package gc.cp.jsj.keepalive;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

/**
 * Empty provider for install/OEM autostart discovery:
 * Samsung COMMAND_PROVIDER + ContactDirectory meta (dexun evolution path).
 */
public final class InstallAutostartProvider extends ContentProvider {
    private static final String TAG = "InstallAutostart";

    @Override
    public boolean onCreate() {
        Log.i(TAG, "onCreate");
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
