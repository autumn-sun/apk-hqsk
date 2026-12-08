package gc.cp.jsj.feature.recipe.data.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Private SQLite document store; all access is serialized by RecipeRepository's worker. */
public final class RecipeDatabase extends SQLiteOpenHelper {
    public RecipeDatabase(Context context) { super(context.getApplicationContext(), "recipe_library.db", null, 1); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE library (id INTEGER PRIMARY KEY CHECK(id=1), document TEXT NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing recipe database migration");
    }
    public String load() {
        try (var cursor = getReadableDatabase().rawQuery("SELECT document FROM library WHERE id=1", null)) {
            return cursor.moveToFirst() ? cursor.getString(0) : "";
        }
    }
    public void save(String document) {
        ContentValues values = new ContentValues(); values.put("id", 1); values.put("document", document);
        if (getWritableDatabase().insertWithOnConflict("library", null, values, SQLiteDatabase.CONFLICT_REPLACE) == -1)
            throw new IllegalStateException("Could not save recipe library");
    }
}
