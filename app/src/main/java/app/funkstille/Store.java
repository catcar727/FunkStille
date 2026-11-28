package app.funkstille;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class Store {
    private Store() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("funkstille", Context.MODE_PRIVATE);
    }

    static Set<String> blocked(Context c) {
        return new HashSet<>(p(c).getStringSet("blocked", new HashSet<String>()));
    }

    static void setBlocked(Context c, Set<String> s) {
        p(c).edit().putStringSet("blocked", new HashSet<>(s)).apply();
    }

    static boolean master(Context c) { return p(c).getBoolean("master", true); }
    static void setMaster(Context c, boolean v) { p(c).edit().putBoolean("master", v).apply(); }

    static boolean openAfter(Context c) { return p(c).getBoolean("openAfter", true); }
    static void setOpenAfter(Context c, boolean v) { p(c).edit().putBoolean("openAfter", v).apply(); }

    static boolean showSystem(Context c) { return p(c).getBoolean("showSystem", false); }
    static void setShowSystem(Context c, boolean v) { p(c).edit().putBoolean("showSystem", v).apply(); }
}
