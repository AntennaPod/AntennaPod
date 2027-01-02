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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class DBUpgraderTest {
    private final Context context = RuntimeEnvironment.getApplication();

    @Before
    public void setUp() {
        PodDBAdapter.init(context);
        context.deleteDatabase(PodDBAdapter.DATABASE_NAME);
        try (SQLiteDatabase db = openDatabase()) {
            db.execSQL("CREATE TABLE FeedItems (feed INTEGER, pubDate INTEGER, read INTEGER CHECK (read >= -1))");
            db.execSQL("CREATE TABLE FeedMedia (feeditem INTEGER, downloaded INTEGER)");
            db.execSQL("CREATE INDEX FeedItems_feed ON FeedItems (feed)");
            db.execSQL("CREATE INDEX FeedItems_read ON FeedItems (read)");
            db.execSQL("CREATE INDEX FeedMedia_feeditem ON FeedMedia (feeditem)");
            db.execSQL("INSERT INTO FeedItems VALUES (1, 123, -1)");
            db.execSQL("INSERT INTO FeedMedia VALUES (1, 0)");
            db.setVersion(3110000);
        }
    }

    @After
    public void tearDown() {
        context.deleteDatabase(PodDBAdapter.DATABASE_NAME);
        DatabaseIntegrityChecker.clearWarning(context);
    }

    @Test
    public void upgradeRebuildsIndexesAndKeepsRows() {
        PodDBAdapter.getInstance();
        PodDBAdapter.tearDownTests();

        try (SQLiteDatabase db = openDatabase()) {
            assertEquals(PodDBAdapter.VERSION, db.getVersion());
            assertEquals("feed,pubDate,read", columns(db, "FeedItems_feed"));
            assertEquals("read,pubDate,feed", columns(db, "FeedItems_read"));
            assertEquals("feeditem,downloaded", columns(db, "FeedMedia_feeditem"));
            assertEquals(1, DatabaseUtils.queryNumEntries(db, "FeedItems"));
            assertEquals(1, DatabaseUtils.queryNumEntries(db, "FeedMedia"));
        }
        assertFalse(warningPending());
    }

    @Test
    public void failedCheckKeepsOldIndexesAndWarnsUser() {
        try (SQLiteDatabase db = openDatabase()) {
            db.execSQL("PRAGMA ignore_check_constraints = ON");
            db.execSQL("UPDATE FeedItems SET read = -2");
        }
        PodDBAdapter.getInstance();
        PodDBAdapter.tearDownTests();

        try (SQLiteDatabase db = openDatabase()) {
            assertEquals("feed", columns(db, "FeedItems_feed"));
            assertEquals("read", columns(db, "FeedItems_read"));
            assertEquals("feeditem", columns(db, "FeedMedia_feeditem"));
            assertEquals(1, DatabaseUtils.queryNumEntries(db, "FeedItems"));
        }
        assertTrue(warningPending());
    }

    @Test
    public void acknowledgingDamageDoesNotAllowIndexMigration() {
        DatabaseIntegrityChecker.report(context, DatabaseIntegrityChecker.Result.CORRUPT);
        DatabaseIntegrityChecker.acknowledgeWarning(context, false);
        try (SQLiteDatabase db = openDatabase()) {
            db.execSQL("PRAGMA ignore_check_constraints = ON");
            db.execSQL("UPDATE FeedItems SET read = -2");
        }
        PodDBAdapter.getInstance();
        PodDBAdapter.tearDownTests();

        try (SQLiteDatabase db = openDatabase()) {
            assertEquals("feed", columns(db, "FeedItems_feed"));
            assertEquals("read", columns(db, "FeedItems_read"));
            assertEquals("feeditem", columns(db, "FeedMedia_feeditem"));
        }
        assertFalse(warningPending());
    }

    private SQLiteDatabase openDatabase() {
        return context.openOrCreateDatabase(PodDBAdapter.DATABASE_NAME, Context.MODE_PRIVATE, null);
    }

    private String columns(SQLiteDatabase db, String index) {
        return DatabaseUtils.stringForQuery(db, "SELECT group_concat(name) FROM pragma_index_info(?)",
                new String[]{index});
    }

    private boolean warningPending() {
        return DatabaseIntegrityChecker.getWarningState(DatabaseIntegrityChecker.getPreferences(context))
                == DatabaseIntegrityChecker.WarningState.PENDING;
    }
}
