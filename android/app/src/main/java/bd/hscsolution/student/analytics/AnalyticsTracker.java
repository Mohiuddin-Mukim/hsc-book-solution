package bd.hscsolution.student.analytics;

import android.content.Context;
import com.google.gson.Gson;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.Executors;
import bd.hscsolution.student.AppDatabase;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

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
                e.ownerUserId = new bd.hscsolution.student.auth.AuthManager(context).currentUserId();
                if (e.ownerUserId == null || e.ownerUserId.isBlank()) return;
                e.id = UUID.randomUUID().toString();
                e.eventName = eventName;
                e.eventTime = OffsetDateTime.now().toString();
                Map<String,Object> payload = new HashMap<>(properties == null ? Map.of() : properties);
                payload.putIfAbsent("captureMode", isOnline() ? "ONLINE" : "OFFLINE");
                payload.putIfAbsent("clientPlatform", "ANDROID");
                payload.putIfAbsent("appVersion", bd.hscsolution.student.BuildConfig.VERSION_NAME);
                e.propertiesJson = gson.toJson(payload);
                e.createdAtEpochMs = System.currentTimeMillis();
                db.analyticsEventDao().insert(e);
                bd.hscsolution.student.offline.WorkScheduler.scheduleAnalyticsUploadNow(context);
            } catch (Exception ignored) { }
        });
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;

            Network activeNetwork = cm.getActiveNetwork();
            if (activeNetwork == null) return false;

            NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
            if (caps == null) return false;

            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception ignored) {
            return false;
        }
    }
}
