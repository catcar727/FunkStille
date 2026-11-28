package app.funkstille;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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

    static boolean usageOn(Context c) { return p(c).getBoolean("usageOn", false); }
    static void setUsageOn(Context c, boolean v) { p(c).edit().putBoolean("usageOn", v).apply(); }

    static boolean overlayAsked(Context c) { return p(c).getBoolean("overlayAsked", false); }
    static void setOverlayAsked(Context c) { p(c).edit().putBoolean("overlayAsked", true).apply(); }

    // ---- Sperrlog: Zeit|Paket|Ziel
    private static File logFile(Context c) { return new File(c.getFilesDir(), "sperrlog.txt"); }

    static synchronized void addLog(Context c, String pkg, String dst) {
        File f = logFile(c);
        try {
            try (FileWriter w = new FileWriter(f, true)) {
                w.write(System.currentTimeMillis() + "|" + pkg + "|" + dst + "\n");
            }
            if (f.length() > 60000) {
                List<String> l = Files.readAllLines(f.toPath());
                int from = Math.max(0, l.size() - 400);
                Files.write(f.toPath(), l.subList(from, l.size()));
            }
        } catch (Exception ignored) {
        }
    }

    static synchronized List<String[]> readLog(Context c) {
        List<String[]> out = new ArrayList<>();
        try {
            File f = logFile(c);
            if (!f.exists()) return out;
            for (String line : Files.readAllLines(f.toPath())) {
                String[] a = line.split("\\|", 3);
                if (a.length == 3) out.add(a);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static synchronized void clearLog(Context c) {
        logFile(c).delete();
    }
}
