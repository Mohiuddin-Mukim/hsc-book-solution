package bd.hscsolution.student.cache;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface CatalogCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) void upsert(CatalogCacheEntity row);
    @Query("SELECT * FROM catalog_cache WHERE cacheKey=:key LIMIT 1") CatalogCacheEntity find(String key);
    @Query("DELETE FROM catalog_cache WHERE cacheKey=:key") int delete(String key);
    @Query("SELECT COUNT(*) FROM catalog_cache") int count();
}
