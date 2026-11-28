package app.funkstille;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.util.Set;

/**
 * Lokales "Schwarzes Loch"-VPN: Nur die gesperrten Apps werden in den Tunnel geleitet.
 * Es wird nie aus dem Tunnel gelesen, alle Pakete verschwinden. Alle anderen Apps
 * laufen unverändert am VPN vorbei. WLAN und Mobilfunk sind dadurch gleichzeitig gesperrt.
 */
public class BlockVpnService extends VpnService {
    private static final String CH = "funkstille";
    private ParcelFileDescriptor tunnel;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Set<String> blocked = Store.blocked(this);
        startFg(blocked.size());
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
            startForeground(1, nf, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, nf);
        }
    }

    private void establish(Set<String> blocked) {
        Builder b = new Builder()
                .setSession("FunkStille")
                .addAddress("10.77.0.2", 32)
                .addAddress("fd77:77::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setMtu(1400)
                .setBlocking(true);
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
        }
    }

    private void stopTunnel() {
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
        stopTunnel();
        super.onDestroy();
    }
}
