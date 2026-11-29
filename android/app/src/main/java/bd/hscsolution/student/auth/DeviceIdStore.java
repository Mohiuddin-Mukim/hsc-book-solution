package bd.hscsolution.student.auth;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

/** A random, app-generated installation identifier. It is not a hardware fingerprint. */
public final class DeviceIdStore {
    private static final String PREF = "device_identity";
    private static final String KEY = "installation_id";
    private final SharedPreferences prefs;

    public DeviceIdStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public synchronized String getOrCreate() {
        String existing = prefs.getString(KEY, null);
        if (existing != null && !existing.isBlank()) return existing;
        String id = UUID.randomUUID().toString() + UUID.randomUUID().toString().replace("-", "");
        prefs.edit().putString(KEY, id).apply();
        return id;
    }
}
