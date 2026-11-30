package bd.hscsolution.student.analytics;

import android.content.Context;
import com.google.gson.Gson;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.Executors;
import bd.hscsolution.student.AppDatabase;

public final class AnalyticsTracker {
    private static volatile AnalyticsTracker INSTANCE;
    private final Context context;
    private final AppDatabase db;
    private final Gson gson = new Gson();
    private final java.util.concurrent.ExecutorService executor = Executors.newSingleThreadExecutor();

    private AnalyticsTracker(Context context) {
        this.context = context.getApplicationContext();
        this.db = AppDatabase.get(this.context);
    }
    public static AnalyticsTracker get(Context context) {
        if (INSTANCE == null) synchronized (AnalyticsTracker.class) {
            if (INSTANCE == null) INSTANCE = new AnalyticsTracker(context);
        }
        return INSTANCE;
    }

    public void track(String eventName, Map<String,Object> properties) {
        if (eventName == null || eventName.isBlank()) return;
        executor.execute(() -> {
            try {
                AnalyticsEventEntity e = new AnalyticsEventEntity();
                e.id = UUID.randomUUID().toString();
                e.eventName = eventName;
                e.eventTime = OffsetDateTime.now().toString();
                e.propertiesJson = gson.toJson(properties == null ? Map.of() : properties);
                e.createdAtEpochMs = System.currentTimeMillis();
                db.analyticsEventDao().insert(e);
            } catch (Exception ignored) { }
        });
    }
}
