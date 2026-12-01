package app.funkstille;

import android.app.AppOpsManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.os.Process;

final class UsageHelper {
    private UsageHelper() {}

    @SuppressWarnings("deprecation")
    static boolean allowed(Context c) {
        try {
            AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                    == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Bytes der letzten 30 Tage: [WLAN, Mobil] */
    static long[] last30Days(Context c, int uid) {
        long[] r = new long[2];
        try {
            NetworkStatsManager m = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
            long end = System.currentTimeMillis();
            long start = end - 30L * 24 * 3600 * 1000;
            r[0] = sum(m.queryDetailsForUid(ConnectivityManager.TYPE_WIFI, null, start, end, uid));
            r[1] = sum(m.queryDetailsForUid(ConnectivityManager.TYPE_MOBILE, null, start, end, uid));
        } catch (Exception ignored) {
        }
        return r;
    }

    /** Verbrauch der letzten 30 Tage für alle Apps auf einmal: uid -> [WLAN, Mobil]. */
    @SuppressWarnings("deprecation")
    static java.util.Map<Integer, long[]> summary(Context c) {
        java.util.Map<Integer, long[]> m = new java.util.HashMap<>();
        try {
            NetworkStatsManager nsm = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
            long end = System.currentTimeMillis();
            long start = end - 30L * 24 * 3600 * 1000;
            int[] types = {ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE};
            for (int t = 0; t < 2; t++) {
                try {
                    NetworkStats ns = nsm.querySummary(types[t], null, start, end);
                    NetworkStats.Bucket b = new NetworkStats.Bucket();
                    while (ns.hasNextBucket()) {
                        ns.getNextBucket(b);
                        long[] v = m.get(b.getUid());
                        if (v == null) { v = new long[2]; m.put(b.getUid(), v); }
                        v[t] += b.getRxBytes() + b.getTxBytes();
                    }
                    ns.close();
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    private static long sum(NetworkStats ns) {
        long t = 0;
        NetworkStats.Bucket b = new NetworkStats.Bucket();
        while (ns.hasNextBucket()) {
            ns.getNextBucket(b);
            t += b.getRxBytes() + b.getTxBytes();
        }
        ns.close();
        return t;
    }

    static String fmt(long b) {
        if (b < 1024 * 1024) return Math.max(0, b / 1024) + " KB";
        if (b < 1024L * 1024 * 1024) return String.format(java.util.Locale.GERMANY, "%.1f MB", b / 1048576.0);
        return String.format(java.util.Locale.GERMANY, "%.2f GB", b / 1073741824.0);
    }
}
