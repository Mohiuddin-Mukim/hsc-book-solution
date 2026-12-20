package bd.hscsolution.student.cache;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Cached navigation/list metadata only; never stores question detail payloads. */
@Entity(tableName = "catalog_cache")
public final class CatalogCacheEntity {
    @PrimaryKey @NonNull public String cacheKey = "";
    @NonNull public String json = "";
    public long fetchedAtEpochMs;
    public String serverVersion;
}
