package app.funkstille;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;

import java.io.FileDescriptor;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Lokales "Schwarzes Loch"-VPN: Nur die gesperrten Apps werden in den Tunnel geleitet.
 * Alle Pakete werden verworfen. Aus den ersten Paketen jeder Verbindung ermittelt der Dienst,
 * welche gesperrte App ins Netz wollte (Sperrlog). WLAN und Mobilfunk sind gleichzeitig gesperrt.
 */
public class BlockVpnService extends VpnService {
    private static final String CH = "funkstille";
    private ParcelFileDescriptor tunnel;
    private volatile int gen = 0;
    private static volatile BlockVpnService running;

    /**
     * Beendet die Sperre sofort. stopService() allein reicht nicht: Solange der Tunnel offen ist,
     * hält Android selbst eine Verbindung zum Dienst und beendet ihn nicht.
     */
    static void halt() {
        BlockVpnService s = running;
        if (s == null) return;
        s.stopTunnel();
        s.stopForeground(true);
        s.stopSelf();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Set<String> blocked = Store.blocked(this);
        try {
            startFg(blocked.size());
        } catch (RuntimeException e) {
            // Android erlaubt den Dienst nur mit gültiger VPN-Erlaubnis (z. B. inzwischen entzogen)
            stopTunnel();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Store.master(this) || blocked.isEmpty()) {
            stopTunnel();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        establish(blocked);
        return START_STICKY;
    }

    private void startFg(int n) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "FunkStille", NotificationManager.IMPORTANCE_MIN));
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification nf = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("FunkStille")
                .setContentText(n + (n == 1 ? " App ohne Internet" : " Apps ohne Internet"))
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, nf, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
        } else {
            startForeground(1, nf);
        }
    }

    private synchronized void establish(Set<String> blocked) {
        Builder b = new Builder()
                .setSession("FunkStille")
                .addAddress("10.77.0.2", 32)
                .addAddress("fd77:77::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setMtu(1400)
                .setBlocking(false);
        if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
        int added = 0;
        for (String pkg : blocked) {
            try {
                b.addAllowedApplication(pkg);
                added++;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        if (added == 0) {
            stopTunnel();
            stopForeground(true);
            stopSelf();
            return;
        }
        ParcelFileDescriptor neu = b.establish();
        stopTunnel();
        tunnel = neu;
        if (neu == null) {
            stopForeground(true);
            stopSelf();
        } else {
            startReader(neu, ++gen);
        }
    }

    private void startReader(final ParcelFileDescriptor pfd, final int myGen) {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                FileDescriptor fd = pfd.getFileDescriptor();
                byte[] buf = new byte[32767];
                ConnectivityManager cm = getSystemService(ConnectivityManager.class);
                Map<String, Long> seen = new HashMap<>();
                StructPollfd pf = new StructPollfd();
                pf.fd = fd;
                pf.events = (short) OsConstants.POLLIN;
                StructPollfd[] arr = new StructPollfd[]{pf};
                while (myGen == gen) {
                    try {
                        pf.revents = 0;
                        int r = Os.poll(arr, 1000);
                        if (myGen != gen) break;
                        if (r > 0 && (pf.revents & OsConstants.POLLIN) != 0) {
                            int n = Os.read(fd, buf, 0, buf.length);
                            if (n > 0) handle(buf, n, cm, seen);
                        } else if (r > 0) {
                            break;
                        }
                    } catch (ErrnoException e) {
                        if (e.errno != OsConstants.EAGAIN && e.errno != OsConstants.EINTR) break;
                    } catch (Exception e) {
                        // Paket nicht auswertbar – weiter
                    }
                }
            }
        }, "funk-reader");
        t.setDaemon(true);
        t.start();
    }

    private void handle(byte[] b, int n, ConnectivityManager cm, Map<String, Long> seen) throws Exception {
        if (n < 20) return;
        int v = (b[0] >> 4) & 0xF;
        int proto, ihl;
        byte[] src, dst;
        if (v == 4) {
            ihl = (b[0] & 0xF) * 4;
            proto = b[9] & 0xFF;
            src = Arrays.copyOfRange(b, 12, 16);
            dst = Arrays.copyOfRange(b, 16, 20);
        } else if (v == 6) {
            if (n < 44) return;
            ihl = 40;
            proto = b[6] & 0xFF;
            src = Arrays.copyOfRange(b, 8, 24);
            dst = Arrays.copyOfRange(b, 24, 40);
        } else {
            return;
        }
        if ((proto != 6 && proto != 17) || n < ihl + 14) return;
        int sp = ((b[ihl] & 0xFF) << 8) | (b[ihl + 1] & 0xFF);
        int dp = ((b[ihl + 2] & 0xFF) << 8) | (b[ihl + 3] & 0xFF);
        if (proto == 6) {
            int fl = b[ihl + 13];
            if ((fl & 0x02) == 0 || (fl & 0x10) != 0) return; // nur Verbindungsaufbau (SYN)
        }
        if (dp == 53) return; // DNS-Rauschen auslassen
        InetAddress s = InetAddress.getByAddress(src);
        InetAddress d = InetAddress.getByAddress(dst);
        String pkg = "?";
        try {
            int uid = Build.VERSION.SDK_INT < 29 ? -1
                    : cm.getConnectionOwnerUid(proto, new InetSocketAddress(s, sp), new InetSocketAddress(d, dp));
            if (uid >= 0) {
                String[] ps = getPackageManager().getPackagesForUid(uid);
                if (ps != null && ps.length > 0) pkg = ps[0];
            }
        } catch (Exception ignored) {
        }
        String target = d.getHostAddress() + ":" + dp;
        String key = pkg + target;
        long now = System.currentTimeMillis();
        Long last = seen.get(key);
        if (last != null && now - last < 10000) return;
        if (seen.size() > 500) seen.clear();
        seen.put(key, now);
        Store.addLog(this, pkg, target);
    }

    private synchronized void stopTunnel() {
        gen++;
        if (tunnel != null) {
            try { tunnel.close(); } catch (Exception ignored) {}
            tunnel = null;
        }
    }

    @Override
    public void onRevoke() {
        stopTunnel();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        stopTunnel();
        super.onDestroy();
    }
}
