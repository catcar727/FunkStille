package app.funkstille;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.net.VpnService;
import android.widget.RemoteViews;
import android.widget.Toast;

import java.util.Set;

/** Homescreen-Widget: Favoriten mit einem Tipp sperren/freigeben, oben der Hauptschalter. */
public class FunkWidget extends AppWidgetProvider {
    static final String TOGGLE = "app.funkstille.W_TOGGLE";
    static final String MASTER = "app.funkstille.W_MASTER";
    static final String EXTRA_PKG = "pkg";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, id));
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (TOGGLE.equals(a)) {
            String pkg = i.getStringExtra(EXTRA_PKG);
            if (pkg == null) return;
            Set<String> s = Store.blocked(c);
            boolean on = !s.contains(pkg);
            if (on && Store.master(c) && VpnService.prepare(c) != null) {
                Toast.makeText(c, "Bitte FunkStille einmal öffnen und die VPN-Erlaubnis geben.", Toast.LENGTH_LONG).show();
                return;
            }
            if (on) s.add(pkg); else s.remove(pkg);
            Store.setBlocked(c, s);
            Vpn.apply(c);
            refresh(c);
        } else if (MASTER.equals(a)) {
            boolean on = !Store.master(c);
            if (on && !Store.blocked(c).isEmpty() && VpnService.prepare(c) != null) {
                Toast.makeText(c, "Bitte FunkStille einmal öffnen und die VPN-Erlaubnis geben.", Toast.LENGTH_LONG).show();
                return;
            }
            Store.setMaster(c, on);
            Vpn.apply(c);
            refresh(c);
        }
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, FunkWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) m.updateAppWidget(id, build(c, id));
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    @SuppressWarnings("deprecation")
    private static RemoteViews build(Context c, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_funk);
        boolean master = Store.master(c);
        Set<String> fav = Store.favs(c), bl = Store.blocked(c);
        int still = 0;
        for (String p : fav) if (bl.contains(p)) still++;
        int all = bl.size();
        v.setTextViewText(R.id.sub, !master ? "Pause – alle Apps frei"
                : all == 0 ? "Alles frei" : all + (all == 1 ? " App still" : " Apps still")
                + (fav.isEmpty() ? "" : " · " + still + " von " + fav.size() + " Favoriten"));
        v.setImageViewResource(R.id.master, master ? R.drawable.w_power : R.drawable.w_power_off);

        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.head, PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.empty, PendingIntent.getActivity(c, 1, open, PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.master, PendingIntent.getBroadcast(c, 2,
                new Intent(c, FunkWidget.class).setAction(MASTER), PendingIntent.FLAG_IMMUTABLE));

        Intent svc = new Intent(c, FunkWidgetService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        v.setRemoteAdapter(R.id.list, svc);
        v.setEmptyView(R.id.list, R.id.empty);
        Intent tpl = new Intent(c, FunkWidget.class).setAction(TOGGLE);
        v.setPendingIntentTemplate(R.id.list, PendingIntent.getBroadcast(c, 3, tpl,
                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }
}
