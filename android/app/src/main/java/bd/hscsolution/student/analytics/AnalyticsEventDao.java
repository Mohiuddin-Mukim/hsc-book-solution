package bd.hscsolution.student.analytics;

import androidx.room.*;
import java.util.List;

@Dao
public interface AnalyticsEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) void insert(AnalyticsEventEntity event);
    @Query("SELECT * FROM analytics_event_queue WHERE ownerUserId=:userId ORDER BY createdAtEpochMs ASC LIMIT :limit") List<AnalyticsEventEntity> pendingForUser(String userId, int limit);
    @Query("DELETE FROM analytics_event_queue WHERE id IN (:ids)") int deleteByIds(List<String> ids);
    @Query("SELECT COUNT(*) FROM analytics_event_queue") int count();
}
