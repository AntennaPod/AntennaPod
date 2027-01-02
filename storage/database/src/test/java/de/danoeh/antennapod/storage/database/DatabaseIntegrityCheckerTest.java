package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class DatabaseIntegrityCheckerTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final File file = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);

    @Before
    @After
    public void reset() {
        context.deleteDatabase(PodDBAdapter.DATABASE_NAME);
        DatabaseIntegrityChecker.clearWarning(context);
    }

    @Test
    public void missingDatabaseDoesNotCreateFileOrDismissWarning() {
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        assertEquals(DatabaseIntegrityChecker.Result.UNKNOWN, DatabaseIntegrityChecker.check(context));
        assertFalse(file.exists());
        assertTrue(warningPending());
    }

    @Test
    public void healthyDatabaseClearsWarning() {
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        try (SQLiteDatabase db = context.openOrCreateDatabase(PodDBAdapter.DATABASE_NAME, Context.MODE_PRIVATE, null)) {
            db.execSQL("CREATE TABLE FeedItems (read INTEGER)");
        }
        assertEquals(DatabaseIntegrityChecker.Result.OK, DatabaseIntegrityChecker.check(context));
        assertFalse(warningPending());
    }

    @Test
    public void acknowledgedWarningStaysSilentUntilNewIncident() {
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        DatabaseIntegrityChecker.acknowledgeWarning(context, false);
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.UNKNOWN);
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT,
                System.currentTimeMillis() + TimeUnit.DAYS.toMillis(90));
        assertEquals(DatabaseIntegrityChecker.WarningState.ACKNOWLEDGED, warningState());

        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.OK);
        assertEquals(DatabaseIntegrityChecker.WarningState.HEALTHY, warningState());
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        assertTrue(warningPending());
    }

    @Test
    public void reminderNeedsAnotherFailedCheckAfterThirtyDays() {
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        long start = System.currentTimeMillis();
        DatabaseIntegrityChecker.acknowledgeWarning(context, true);
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT,
                start + TimeUnit.DAYS.toMillis(30) - 1);
        assertFalse(warningPending());

        long due = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30);
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.UNKNOWN, due);
        assertFalse(warningPending());
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT, due);
        assertTrue(warningPending());

        DatabaseIntegrityChecker.acknowledgeWarning(context, false);
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT,
                due + TimeUnit.DAYS.toMillis(30));
        assertFalse(warningPending());
    }

    @Test
    public void healthyCheckCancelsReminder() {
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        DatabaseIntegrityChecker.acknowledgeWarning(context, true);
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.OK);
        assertEquals(DatabaseIntegrityChecker.WarningState.HEALTHY, warningState());
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        assertTrue(warningPending());
    }

    @Test
    public void damagedIndexTriggersWarningWithoutDeletingDatabase() throws IOException {
        long offset;
        try (SQLiteDatabase db = context.openOrCreateDatabase(PodDBAdapter.DATABASE_NAME, Context.MODE_PRIVATE, null)) {
            db.execSQL("CREATE TABLE FeedItems (read INTEGER)");
            db.execSQL("INSERT INTO FeedItems VALUES (-1)");
            db.execSQL("CREATE INDEX FeedItems_read ON FeedItems (read)");
            long page = DatabaseUtils.longForQuery(db,
                    "SELECT rootpage FROM sqlite_master WHERE name = 'FeedItems_read'", null);
            offset = (page - 1) * DatabaseUtils.longForQuery(db, "PRAGMA page_size", null);
        }
        long size = file.length();
        try (RandomAccessFile database = new RandomAccessFile(file, "rw")) {
            database.seek(offset);
            database.writeByte(0);
        }

        assertEquals(DatabaseIntegrityChecker.Result.CORRUPT, DatabaseIntegrityChecker.check(context));
        assertEquals(size, file.length());
        assertTrue(warningPending());
        DatabaseIntegrityChecker.clearWarning(context);
        assertFalse(warningPending());
    }

    private boolean warningPending() {
        return warningState() == DatabaseIntegrityChecker.WarningState.PENDING;
    }

    private DatabaseIntegrityChecker.WarningState warningState() {
        return DatabaseIntegrityChecker.getWarningState(DatabaseIntegrityChecker.getPreferences(context));
    }
}
