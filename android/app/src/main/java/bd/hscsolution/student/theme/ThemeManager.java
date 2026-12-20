package bd.hscsolution.student.theme;

import android.content.Context;
import android.content.res.Configuration;
import androidx.appcompat.app.AppCompatDelegate;

/** Persists and applies the user's theme choice: "system" (default), "light" or "dark". */
public final class ThemeManager {
    public static final String SYSTEM = "system", LIGHT = "light", DARK = "dark";
    private static final String PREFS = "ui", KEY = "theme";

    private ThemeManager() {}

    public static String get(Context c) {
        Context app = c.getApplicationContext();
        String x = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM);
        return LIGHT.equals(x) || DARK.equals(x) ? x : SYSTEM;
    }

    public static void apply(Context c) {
        String x = get(c);
        int target = DARK.equals(x) ? AppCompatDelegate.MODE_NIGHT_YES
                : LIGHT.equals(x) ? AppCompatDelegate.MODE_NIGHT_NO
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (AppCompatDelegate.getDefaultNightMode() != target) {
            AppCompatDelegate.setDefaultNightMode(target);
        }
    }

    /** Persist synchronously before AppCompat recreates the activity for the new resources. */
    public static void set(Context c, String x) {
        String safe = LIGHT.equals(x) || DARK.equals(x) ? x : SYSTEM;
        c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, safe).commit();
        apply(c);
    }

    /** Home's quick toggle always switches the effective theme, including when mode is System. */
    public static void toggle(Context c) {
        String current = get(c);
        if (SYSTEM.equals(current)) current = isNight(c) ? DARK : LIGHT;
        set(c, DARK.equals(current) ? LIGHT : DARK);
    }

    public static boolean isNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }
}
