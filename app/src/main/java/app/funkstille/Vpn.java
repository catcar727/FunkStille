package app.funkstille;

import android.content.Context;
import android.content.Intent;
import android.net.VpnService;

import java.util.Set;

final class Vpn {
    private Vpn() {}

    /** Startet/aktualisiert/stoppt die lokale Sperre passend zum gespeicherten Zustand. */
    static void apply(Context c) {
        Context app = c.getApplicationContext();
        Set<String> b = Store.blocked(app);
        boolean want = Store.master(app) && !b.isEmpty();
        Intent i = new Intent(app, BlockVpnService.class);
        try {
            if (want && VpnService.prepare(app) == null) {
                app.startForegroundService(i);
            } else {
                BlockVpnService.halt();
                app.stopService(i);
            }
        } catch (Exception ignored) {
        }
    }
}
