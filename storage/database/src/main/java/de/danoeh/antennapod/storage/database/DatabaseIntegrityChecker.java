package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteDatabaseCorruptException;
import android.database.sqlite.SQLiteException;
import android.util.Log;

import java.io.File;
import java.util.concurrent.TimeUnit;

public final class DatabaseIntegrityChecker {
    private static final String TAG = "DatabaseIntegrity";
    private static final String WARNING_PENDING = "warningPending";
    private static final String REMINDER_AT = "reminderAt";

    public enum WarningState {
        HEALTHY, PENDING, ACKNOWLEDGED
    }

    public enum Result {
        OK, CORRUPT, UNKNOWN
    }

    private DatabaseIntegrityChecker() {
    }

    public static SharedPreferences getPreferences(Context context) {
        return context.getSharedPreferences(TAG, Context.MODE_PRIVATE);
    }

    public static WarningState getWarningState(SharedPreferences preferences) {
        if (!preferences.contains(WARNING_PENDING)) {
            return WarningState.HEALTHY;
        }
        return preferences.getBoolean(WARNING_PENDING, false) ? WarningState.PENDING : WarningState.ACKNOWLEDGED;
    }

    public static synchronized void acknowledgeWarning(Context context, boolean remind) {
        SharedPreferences preferences = getPreferences(context);
        if (getWarningState(preferences) != WarningState.PENDING) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit().putBoolean(WARNING_PENDING, false);
        if (remind) {
            editor.putLong(REMINDER_AT, System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30));
        } else {
            editor.remove(REMINDER_AT);
        }
        editor.apply();
    }

    public static synchronized void clearWarning(Context context) {
        getPreferences(context).edit().remove(WARNING_PENDING).remove(REMINDER_AT).apply();
    }

    static void report(Context context, Result result) {
        report(context, result, System.currentTimeMillis());
    }

    static synchronized void report(Context context, Result result, long now) {
        if (result == Result.OK) {
            clearWarning(context);
        } else if (result == Result.CORRUPT) {
            SharedPreferences preferences = getPreferences(context);
            if (getWarningState(preferences) == WarningState.HEALTHY
                    || now >= preferences.getLong(REMINDER_AT, Long.MAX_VALUE)) {
                preferences.edit().putBoolean(WARNING_PENDING, true).remove(REMINDER_AT).apply();
            }
        }
    }

    public static Result check(Context context) {
        Result result = checkFile(context);
        report(context, result);
        return result;
    }

    private static Result checkFile(Context context) {
        File file = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);
        if (!file.exists()) {
            return Result.UNKNOWN;
        }
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY,
                database -> Log.e(TAG, "Database corruption detected"))) {
            return check(db);
        } catch (SQLiteDatabaseCorruptException e) {
            Log.e(TAG, "Database corruption detected while opening database", e);
            return Result.CORRUPT;
        } catch (SQLiteException e) {
            Log.w(TAG, "Could not open database for integrity check", e);
            return Result.UNKNOWN;
        }
    }

    static Result check(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("PRAGMA quick_check(1)", null)) {
            if (!cursor.moveToFirst()) {
                return Result.UNKNOWN;
            }
            return "ok".equals(cursor.getString(0)) && !cursor.moveToNext() ? Result.OK : Result.CORRUPT;
        } catch (SQLiteDatabaseCorruptException e) {
            Log.e(TAG, "Database corruption detected", e);
            return Result.CORRUPT;
        } catch (SQLiteException e) {
            Log.w(TAG, "Could not check database integrity", e);
            return Result.UNKNOWN;
        }
    }
}
