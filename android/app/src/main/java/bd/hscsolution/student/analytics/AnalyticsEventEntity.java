package bd.hscsolution.student.analytics;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "analytics_event_queue")
public class AnalyticsEventEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    public String eventName;

    @NonNull
    public String eventTime;

    @NonNull
    public String propertiesJson;

    public long createdAtEpochMs;
}