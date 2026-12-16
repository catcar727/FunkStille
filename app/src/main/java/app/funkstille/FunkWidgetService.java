package app.funkstille;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class FunkWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    private static class Factory implements RemoteViewsFactory {
        private final Context c;
        private final List<String[]> items = new ArrayList<>(); // pkg, label
        private Set<String> blocked;
        private boolean master;

        Factory(Context c) { this.c = c; }

        @Override public void onCreate() {}

        @Override
        public void onDataSetChanged() {
            items.clear();
            blocked = Store.blocked(c);
            master = Store.master(c);
            PackageManager pm = c.getPackageManager();
            for (String p : Store.favs(c)) {
                try {
                    items.add(new String[]{p, String.valueOf(pm.getApplicationInfo(p, 0).loadLabel(pm))});
                } catch (Exception ignored) { /* deinstalliert */ }
            }
            final Collator col = Collator.getInstance(Locale.GERMAN);
            items.sort((a, b) -> col.compare(a[1], b[1]));
        }

        @Override public void onDestroy() { items.clear(); }
        @Override public int getCount() { return items.size(); }

        @Override
        public RemoteViews getViewAt(int pos) {
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_row);
            if (pos >= items.size()) return r;
            String[] it = items.get(pos);
            boolean b = blocked.contains(it[0]);
            r.setTextViewText(R.id.name, it[1]);
            r.setTextViewText(R.id.state, b ? (master ? "still – kein Internet" : "gesperrt · Pause aktiv") : "frei");
            r.setTextColor(R.id.state, b && master ? 0xFFE8B04B : 0xFF7D7D7D);
            r.setImageViewResource(R.id.sw, b ? R.drawable.w_sw_on : R.drawable.w_sw_off);
            Intent fill = new Intent().putExtra(FunkWidget.EXTRA_PKG, it[0]);
            r.setOnClickFillInIntent(R.id.row, fill);
            return r;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
