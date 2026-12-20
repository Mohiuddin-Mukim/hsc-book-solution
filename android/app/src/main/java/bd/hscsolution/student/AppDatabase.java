package bd.hscsolution.student;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.*;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import bd.hscsolution.student.offline.*;
import bd.hscsolution.student.analytics.AnalyticsEventEntity;
import bd.hscsolution.student.analytics.AnalyticsEventDao;
import bd.hscsolution.student.cache.CatalogCacheEntity;
import bd.hscsolution.student.cache.CatalogCacheDao;

@Database(entities = {
        OfflineManifestEntity.class,
        OfflineResourceEntity.class,
        OfflineContentEntity.class,
        AnalyticsEventEntity.class,
        CatalogCacheEntity.class
}, version = 10, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {
    public abstract OfflineManifestDao offlineManifestDao();
    public abstract OfflineResourceDao offlineResourceDao();
    public abstract OfflineContentDao offlineContentDao();
    public abstract AnalyticsEventDao analyticsEventDao();
    public abstract CatalogCacheDao catalogCacheDao();

    private static volatile AppDatabase INSTANCE;

    public static AppDatabase get(Context context) {
        if (INSTANCE == null) synchronized (AppDatabase.class) {
            if (INSTANCE == null) INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(), AppDatabase.class, "hsc_academic.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                    .build();
        }
        return INSTANCE;
    }

    static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS catalog_cache (cacheKey TEXT NOT NULL PRIMARY KEY, json TEXT NOT NULL, fetchedAtEpochMs INTEGER NOT NULL, serverVersion TEXT)");
            db.execSQL("ALTER TABLE analytics_event_queue ADD COLUMN ownerUserId TEXT");
        }
    };

    static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            // Existing offline packages are conservatively treated as paid until refreshed.
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN entitlementRequired INTEGER NOT NULL DEFAULT 1");
        }
    };

    static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN ownerUserId TEXT");
        }
    };

    static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            // Previously cached manifests were not tied to a specific student's entitlement.
            // Require a one-time online refresh before allowing those packages to open.
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN userScoped INTEGER NOT NULL DEFAULT 0");
        }
    };

    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS analytics_event_queue (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "eventName TEXT NOT NULL, " +
                    "eventTime TEXT NOT NULL, " +
                    "propertiesJson TEXT NOT NULL, " +
                    "createdAtEpochMs INTEGER NOT NULL)");
        }
    };

    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE offline_content ADD COLUMN sourceChecksumSha256 TEXT");
        }
    };

    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE offline_content RENAME TO offline_content_old");
            db.execSQL("CREATE TABLE IF NOT EXISTS offline_content (" +
                    "questionId TEXT NOT NULL, languageCode TEXT NOT NULL, versionId TEXT NOT NULL," +
                    "json TEXT, byteSize INTEGER NOT NULL DEFAULT 0, checksumSha256 TEXT," +
                    "savedAtEpochMs INTEGER NOT NULL DEFAULT 0," +
                    "PRIMARY KEY(questionId, languageCode, versionId))");
            db.execSQL("INSERT OR REPLACE INTO offline_content " +
                    "(questionId, languageCode, versionId, json, byteSize, checksumSha256, savedAtEpochMs) " +
                    "SELECT questionId, languageCode, COALESCE(versionId, ''), json, byteSize, checksumSha256, savedAtEpochMs " +
                    "FROM offline_content_old");
            db.execSQL("DROP TABLE offline_content_old");
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN scopeTitle TEXT");
            db.execSQL("DELETE FROM offline_manifest WHERE id NOT IN (SELECT MAX(id) FROM offline_manifest GROUP BY manifestId)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_offline_manifest_manifestId ON offline_manifest(manifestId)");
        }
    };

    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN scopeType TEXT");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN scopeId TEXT");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN languageCode TEXT NOT NULL DEFAULT 'bn'");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN versionNo INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN checksumSha256 TEXT");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN totalBytes INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN downloadedBytes INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE offline_manifest ADD COLUMN accessUntil TEXT");
            db.execSQL("CREATE TABLE IF NOT EXISTS offline_resource (" +
                    "manifestId TEXT NOT NULL, resourceType TEXT NOT NULL, resourceId TEXT NOT NULL," +
                    "resourceVersion TEXT, downloadUrl TEXT, byteSize INTEGER NOT NULL DEFAULT 0," +
                    "checksumSha256 TEXT, mimeType TEXT, relativePath TEXT, required INTEGER NOT NULL DEFAULT 1," +
                    "attachmentRole TEXT, displayOrder INTEGER, caption TEXT, altText TEXT," +
                    "complete INTEGER NOT NULL DEFAULT 0, localPath TEXT," +
                    "PRIMARY KEY(manifestId, resourceType, resourceId))");
            db.execSQL("CREATE TABLE IF NOT EXISTS offline_content (" +
                    "questionId TEXT NOT NULL, languageCode TEXT NOT NULL, versionId TEXT, json TEXT," +
                    "byteSize INTEGER NOT NULL DEFAULT 0, checksumSha256 TEXT, savedAtEpochMs INTEGER NOT NULL DEFAULT 0," +
                    "PRIMARY KEY(questionId, languageCode))");
        }
    };
}