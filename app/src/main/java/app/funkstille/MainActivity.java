package app.funkstille;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.app.PendingIntent;
import android.graphics.Color;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 11;
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean ready = false;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("file:")) return false;
                openUrlNow(u);
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                ready = true;
                pushInsets(v.getRootWindowInsets());
            }
        });
        web.addJavascriptInterface(new Bridge(), "N");
        web.setOnApplyWindowInsetsListener((v, ins) -> {
            pushInsets(ins);
            return ins;
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() {
                        @Override public void onBackInvoked() { handleBack(); }
                    });
        }
        new Thread(() -> Vpn.apply(getApplicationContext())).start();
        Umzug.schedule(this);
    }

    private void pushInsets(WindowInsets ins) {
        if (ins == null || !ready) return;
        float d = getResources().getDisplayMetrics().density;
        int top, bot;
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            android.graphics.Insets ime = ins.getInsets(WindowInsets.Type.ime());
            top = i.top;
            bot = Math.max(i.bottom, ime.bottom);
        } else {
            top = ins.getSystemWindowInsetTop();
            bot = ins.getSystemWindowInsetBottom();
        }
        js("document.documentElement.style.setProperty('--sat','" + Math.round(top / d) + "px');"
                + "document.documentElement.style.setProperty('--sab','" + Math.round(bot / d) + "px')");
    }

    private void js(final String code) {
        h.post(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    private static String q(String s) {
        return JSONObject.quote(s == null ? "" : s);
    }

    private void handleBack() {
        web.evaluateJavascript("window.onBack?onBack():false", v -> {
            if (!"true".equals(v)) finish();
        });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ready) js("window.onResume&&onResume()");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VPN) {
            if (res == RESULT_OK) Vpn.apply(this);
            FunkWidget.refresh(this);
            js("window.onVpn&&onVpn(" + (res == RESULT_OK) + ")");
        }
    }

    private void openUrlNow(String u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ Bridge
    private class Bridge {
        @JavascriptInterface public String version() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
        }

        @JavascriptInterface public String deviceInfo() {
            return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · " + Build.MANUFACTURER + " " + Build.MODEL;
        }

        @JavascriptInterface public String updatedTo() {
            String v = getSharedPreferences("funkstille", MODE_PRIVATE).getString("updatedTo", "");
            getSharedPreferences("funkstille", MODE_PRIVATE).edit().remove("updatedTo").apply();
            return v;
        }

        /** App-Liste im Hintergrund laden, Ergebnis kommt über onApps(). */
        @JavascriptInterface public void loadApps() {
            new Thread(() -> {
                JSONArray a = new JSONArray();
                PackageManager pm = getPackageManager();
                java.util.HashSet<String> launchable = new java.util.HashSet<>();
                Intent li = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(li, 0)) launchable.add(ri.activityInfo.packageName);
                for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                    if (ai.packageName.equals(getPackageName())) continue;
                    boolean launch = launchable.contains(ai.packageName);
                    boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                            && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                    try {
                        JSONObject o = new JSONObject();
                        o.put("l", String.valueOf(ai.loadLabel(pm)));
                        o.put("p", ai.packageName);
                        o.put("s", sys || !launch);
                        o.put("o", launch);
                        a.put(o);
                    } catch (Exception ignored) {
                    }
                }
                js("window.onApps&&onApps(" + a + ")");
            }, "fs-apps").start();
        }

        @JavascriptInterface public String blocked() {
            return new JSONArray(Store.blocked(MainActivity.this)).toString();
        }

        /** "ok" oder "vpn" (Android fragt nach der VPN-Erlaubnis, Antwort via onVpn). */
        @JavascriptInterface public String setBlocked(String pkg, boolean on) {
            Set<String> s = Store.blocked(MainActivity.this);
            if (on) s.add(pkg); else s.remove(pkg);
            Store.setBlocked(MainActivity.this, s);
            return applyOrAsk();
        }

        @JavascriptInterface public boolean master() { return Store.master(MainActivity.this); }

        @JavascriptInterface public String setMaster(boolean on) {
            Store.setMaster(MainActivity.this, on);
            return applyOrAsk();
        }

        private String applyOrAsk() {
            boolean want = Store.master(MainActivity.this) && !Store.blocked(MainActivity.this).isEmpty();
            final Intent prep = VpnService.prepare(MainActivity.this);
            if (want && prep != null) {
                h.post(() -> startActivityForResult(prep, REQ_VPN));
                return "vpn";
            }
            Vpn.apply(MainActivity.this);
            FunkWidget.refresh(MainActivity.this);
            return "ok";
        }

        @JavascriptInterface public String favs() {
            return new JSONArray(Store.favs(MainActivity.this)).toString();
        }

        @JavascriptInterface public void setFav(String pkg, boolean on) {
            Set<String> s = Store.favs(MainActivity.this);
            if (on) s.add(pkg); else s.remove(pkg);
            Store.setFavs(MainActivity.this, s);
            FunkWidget.refresh(MainActivity.this);
        }

        @JavascriptInterface public int widgetCount() {
            android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(MainActivity.this);
            int[] ids = m.getAppWidgetIds(new android.content.ComponentName(MainActivity.this, FunkWidget.class));
            return ids == null ? 0 : ids.length;
        }

        @JavascriptInterface public boolean pinWidget() {
            android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(MainActivity.this);
            if (!m.isRequestPinAppWidgetSupported()) return false;
            return m.requestPinAppWidget(new android.content.ComponentName(MainActivity.this, FunkWidget.class), null, null);
        }

        @JavascriptInterface public boolean openApp(String pkg) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        }

        @JavascriptInterface public String log() {
            JSONArray a = new JSONArray();
            List<String[]> l = Store.readLog(MainActivity.this);
            for (int i = l.size() - 1; i >= 0 && a.length() < 300; i--) {
                JSONArray e = new JSONArray();
                e.put(l.get(i)[0]).put(l.get(i)[1]).put(l.get(i)[2]);
                a.put(e);
            }
            return a.toString();
        }

        @JavascriptInterface public void clearLog() { Store.clearLog(MainActivity.this); }

        @JavascriptInterface public boolean usageAllowed() { return UsageHelper.allowed(MainActivity.this); }

        @JavascriptInterface public void openUsageAccess() {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); } catch (Exception ignored) {}
            }
        }

        @JavascriptInterface public void openAppInfo() {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }

        @JavascriptInterface public void loadUsage() {
            new Thread(() -> {
                java.util.Map<Integer, long[]> byUid = UsageHelper.summary(MainActivity.this);
                JSONObject o = new JSONObject();
                PackageManager pm = getPackageManager();
                for (java.util.Map.Entry<Integer, long[]> e : byUid.entrySet()) {
                    String[] pkgs = pm.getPackagesForUid(e.getKey());
                    if (pkgs == null) continue;
                    for (String p : pkgs) {
                        try { o.put(p, new JSONArray().put(e.getValue()[0]).put(e.getValue()[1])); } catch (Exception ignored) {}
                    }
                }
                js("window.onUsage&&onUsage(" + o + ")");
            }, "fs-usage").start();
        }

        @JavascriptInterface public boolean canOverlay() { return Settings.canDrawOverlays(MainActivity.this); }

        @JavascriptInterface public void allowOverlay() {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }

        @JavascriptInterface public boolean canInstall() { return getPackageManager().canRequestPackageInstalls(); }

        @JavascriptInterface public void allowInstall() {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }

        @JavascriptInterface public boolean notifAllowed() {
            return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface public void requestNotif() {
            if (Build.VERSION.SDK_INT >= 33) h.post(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12));
        }

        @JavascriptInterface public void vpnSettings() {
            try { startActivity(new Intent(Settings.ACTION_VPN_SETTINGS)); } catch (Exception ignored) {}
        }

        @JavascriptInterface public boolean moveSent() { return Umzug.sent(MainActivity.this); }

        @JavascriptInterface public void setMoveSent(boolean on) { Umzug.setSent(MainActivity.this, on); }

        @JavascriptInterface public boolean mail(String to, String subject, String body) {
            try {
                startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + to + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(body))));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface public void openUrl(String u) { openUrlNow(u); }

        @JavascriptInterface public void share(String title, String text) {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, title);
            i.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(i, title));
        }

        @JavascriptInterface public void installUpdate(final String url) {
            new Thread(() -> {
                try {
                    File f = new File(getCacheDir(), "update.apk");
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setInstanceFollowRedirects(true);
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(30000);
                    int code = c.getResponseCode();
                    if (code >= 300 && code < 400) {
                        c = (HttpURLConnection) new URL(c.getHeaderField("Location")).openConnection();
                    }
                    long total = c.getContentLengthLong();
                    long done = 0;
                    int last = -1;
                    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            done += n;
                            if (total > 0) {
                                int pc = (int) (done * 100 / total);
                                if (pc != last) { last = pc; js("window.onUpdProgress&&onUpdProgress(" + pc + ")"); }
                            }
                        }
                    }
                    PackageInstaller pi = getPackageManager().getPackageInstaller();
                    PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                    int id = pi.createSession(sp);
                    try (PackageInstaller.Session s = pi.openSession(id)) {
                        try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("funkstille.apk", 0, f.length())) {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                            s.fsync(out);
                        }
                        PendingIntent pend = PendingIntent.getBroadcast(MainActivity.this, id,
                                new Intent(MainActivity.this, InstallReceiver.class),
                                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                        js("window.onUpdProgress&&onUpdProgress(101)");
                        s.commit(pend.getIntentSender());
                    }
                } catch (Exception e) {
                    js("window.onUpdError&&onUpdError(" + q(String.valueOf(e.getMessage())) + ")");
                }
            }).start();
        }
    }
}
