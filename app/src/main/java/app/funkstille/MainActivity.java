package app.funkstille;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BG = 0xFF000000, FG = 0xFFFFFFFF, DIM = 0xFF8A8A8A, LINE = 0xFF262626;
    private static final int REQ_VPN = 11, REQ_NOTIF = 12;

    static class AppItem {
        String label, pkg;
        boolean hidden;
        int uid;
    }

    private final List<AppItem> all = new ArrayList<>();
    private final List<AppItem> shown = new ArrayList<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();

    private ListAdapter adapter;
    private BuddyView buddy;
    private TextView bubble, banner, chipFilter, chipSys, chipOpen, chipUsage, chipLog, chipFeedback;
    private final Map<String, Integer> attempts = new HashMap<>();
    private final Map<String, long[]> usage = new HashMap<>();
    private int todayAttempts = 0;
    private LinearLayout infoBox;
    private Switch master;
    private String query = "";
    private boolean onlyBlocked = false;
    private String pendingPkg;
    private boolean pendingMaster;
    private String updateUrl, updateVersion;
    private String version = "";

    private static final String[] TIPS = {
            "Tipp auf einen App-Namen, dann öffne ich sie für dich.",
            "Gesperrte Apps haben weder WLAN noch Mobilfunk.",
            "Systemapps sind versteckt. Mit „System“ holst du sie zurück.",
            "Die Kachel in den Schnelleinstellungen schaltet alles aus und an.",
            "Nach einem Neustart sperre ich von selbst weiter.",
            "Weniger Netz, mehr Ruhe."
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        buildUi();
        loadApps();
        updateBuddy(null);
        checkUpdate();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
        Vpn.apply(this);
        askOverlay();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLog();
        applyFilter();
        updateBuddy(null);
        loadUsage();
    }

    private void askOverlay() {
        if (Settings.canDrawOverlays(this) || Store.overlayAsked(this)) return;
        Store.setOverlayAsked(this);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Nach Updates automatisch öffnen?")
                .setMessage("Damit sich FunkStille nach einem Update von selbst wieder öffnen kann, braucht die App die Erlaubnis „Über anderen Apps einblenden“.")
                .setPositiveButton("Erlauben", (d, w) -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Später", null)
                .show();
    }

    private void refreshLog() {
        attempts.clear();
        todayAttempts = 0;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long midnight = c.getTimeInMillis();
        for (String[] e : Store.readLog(this)) {
            Integer n = attempts.get(e[1]);
            attempts.put(e[1], n == null ? 1 : n + 1);
            try { if (Long.parseLong(e[0]) >= midnight) todayAttempts++; } catch (Exception ignored) {}
        }
    }

    private void loadUsage() {
        if (!Store.usageOn(this) || !UsageHelper.allowed(this) || all.isEmpty()) return;
        new Thread(new Runnable() {
            @Override public void run() {
                final Map<String, long[]> m = new HashMap<>();
                for (AppItem a : new ArrayList<>(all)) m.put(a.pkg, UsageHelper.last30Days(MainActivity.this, a.uid));
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        usage.clear();
                        usage.putAll(m);
                        adapter.notifyDataSetChanged();
                    }
                });
            }
        }).start();
    }

    // ---------------------------------------------------------------- UI

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView chip(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(FG);
        t.setTextSize(12);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        g.setStroke(dp(1), 0xFF3A3A3A);
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        t.setLayoutParams(lp);
        return t;
    }

    private void tint(Switch s) {
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new android.content.res.ColorStateList(st, new int[]{FG, 0xFF777777}));
        s.setTrackTintList(new android.content.res.ColorStateList(st, new int[]{0xFF5A5A5A, 0xFF262626}));
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);
        root.setPadding(dp(20), dp(8), dp(20), 0);

        // Kopfzeile: Name + Version klein auf derselben Zeile, rechts Hauptschalter
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        SpannableStringBuilder sb = new SpannableStringBuilder("FunkStille");
        int s = sb.length();
        sb.append(" v").append(version);
        sb.setSpan(new RelativeSizeSpan(0.38f), s, sb.length(), 0);
        sb.setSpan(new ForegroundColorSpan(DIM), s, sb.length(), 0);
        title.setText(sb);
        title.setTextColor(FG);
        title.setTextSize(30);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        master = new Switch(this);
        tint(master);
        master.setChecked(Store.master(this));
        master.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) { setMaster(on); }
        });
        head.addView(master);
        root.addView(head);

        // Buddy
        buddy = new BuddyView(this);
        root.addView(buddy, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
        buddy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                buddy.pulse();
                bubble.setText(TIPS[rnd.nextInt(TIPS.length)]);
            }
        });
        bubble = new TextView(this);
        bubble.setTextColor(DIM);
        bubble.setTextSize(14);
        bubble.setGravity(Gravity.CENTER);
        bubble.setPadding(0, 0, 0, dp(10));
        root.addView(bubble, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildInfo(root);

        // Update-Hinweis
        banner = new TextView(this);
        banner.setTextColor(BG);
        banner.setTextSize(14);
        banner.setGravity(Gravity.CENTER);
        banner.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(FG);
        bg.setCornerRadius(dp(10));
        banner.setBackground(bg);
        banner.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(10);
        root.addView(banner, blp);
        banner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startUpdate(); }
        });

        // Suche
        EditText search = new EditText(this);
        search.setHint("Suchen");
        search.setHintTextColor(0xFF555555);
        search.setTextColor(FG);
        search.setTextSize(16);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(0, dp(8), 0, dp(8));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) {
                query = e.toString().trim().toLowerCase(Locale.ROOT);
                applyFilter();
            }
        });
        root.addView(search);
        View line = new View(this);
        line.setBackgroundColor(LINE);
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        // Chips (scrollbar)
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(0, dp(12), 0, dp(6));
        chipFilter = chip("");
        chipSys = chip("");
        chipOpen = chip("");
        chipUsage = chip("");
        chipLog = chip("Sperrlog");
        chipFeedback = chip("Feedback");
        chips.addView(chipFilter);
        chips.addView(chipSys);
        chips.addView(chipOpen);
        chips.addView(chipUsage);
        chips.addView(chipLog);
        chips.addView(chipFeedback);
        hs.addView(chips);
        root.addView(hs);
        chipFilter.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onlyBlocked = !onlyBlocked; updateChips(); applyFilter(); }
        });
        chipSys.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Store.setShowSystem(MainActivity.this, !Store.showSystem(MainActivity.this));
                updateChips();
                applyFilter();
            }
        });
        chipOpen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Store.setOpenAfter(MainActivity.this, !Store.openAfter(MainActivity.this));
                updateChips();
            }
        });
        chipUsage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !Store.usageOn(MainActivity.this);
                Store.setUsageOn(MainActivity.this, on);
                if (on && !UsageHelper.allowed(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "Bitte „Nutzungszugriff“ für FunkStille erlauben.", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                }
                updateChips();
                if (on) loadUsage(); else adapter.notifyDataSetChanged();
            }
        });
        chipLog.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showLog(); }
        });
        chipFeedback.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showFeedback(); }
        });
        updateChips();

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        adapter = new ListAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private void updateChips() {
        chipFilter.setText(onlyBlocked ? "Nur gesperrte" : "Alle");
        chipSys.setText(Store.showSystem(this) ? "System: an" : "System: aus");
        chipOpen.setText(Store.openAfter(this) ? "Öffnen: an" : "Öffnen: aus");
        chipFilter.setTextColor(onlyBlocked ? FG : DIM);
        chipSys.setTextColor(Store.showSystem(this) ? FG : DIM);
        chipOpen.setTextColor(Store.openAfter(this) ? FG : DIM);
        chipUsage.setText(Store.usageOn(this) ? "Verbrauch: an" : "Verbrauch: aus");
        chipUsage.setTextColor(Store.usageOn(this) ? FG : DIM);
        chipLog.setTextColor(FG);
        chipFeedback.setTextColor(FG);
    }

    private void updateBuddy(String override) {
        int n = Store.blocked(this).size();
        if (!Store.master(this)) {
            buddy.setMood(BuddyView.SLEEPY);
            bubble.setText("Pause. Alle Apps dürfen ins Netz.");
        } else if (n == 0) {
            buddy.setMood(BuddyView.IDLE);
            bubble.setText("Noch nichts gesperrt. Schalte rechts eine App aus.");
        } else {
            buddy.setMood(BuddyView.HAPPY);
            bubble.setText(n + (n == 1 ? " App ist" : " Apps sind") + " in Funkstille."
                    + (todayAttempts > 0 ? " Heute " + todayAttempts + " Versuche abgefangen." : " Ruhe."));
        }
        if (override != null) bubble.setText(override);
    }

    // ---------------------------------------------------------------- Apps

    private void loadApps() {
        new Thread(new Runnable() {
            @Override public void run() {
                PackageManager pm = getPackageManager();
                final List<AppItem> l = new ArrayList<>();
                for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                    if (ai.packageName.equals(getPackageName())) continue;
                    boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                            && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                    boolean launch = pm.getLaunchIntentForPackage(ai.packageName) != null;
                    AppItem a = new AppItem();
                    a.label = String.valueOf(pm.getApplicationLabel(ai));
                    a.pkg = ai.packageName;
                    a.uid = ai.uid;
                    a.hidden = sys || !launch;
                    l.add(a);
                }
                Collections.sort(l, (x, y) -> x.label.compareToIgnoreCase(y.label));
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        all.clear();
                        all.addAll(l);
                        applyFilter();
                        loadUsage();
                    }
                });
            }
        }).start();
    }

    private void applyFilter() {
        Set<String> blocked = Store.blocked(this);
        boolean sys = Store.showSystem(this);
        shown.clear();
        for (AppItem a : all) {
            boolean isBlocked = blocked.contains(a.pkg);
            if (onlyBlocked && !isBlocked) continue;
            if (a.hidden && !sys && !isBlocked) continue;
            if (!query.isEmpty() && !a.label.toLowerCase(Locale.ROOT).contains(query)
                    && !a.pkg.toLowerCase(Locale.ROOT).contains(query)) continue;
            shown.add(a);
        }
        adapter.notifyDataSetChanged();
    }

    private void openApp(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, "Diese App lässt sich nicht öffnen.", Toast.LENGTH_SHORT).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    // ---------------------------------------------------------------- Sperren

    private void setBlock(AppItem a, boolean on) {
        Set<String> s = Store.blocked(this);
        if (on) s.add(a.pkg); else s.remove(a.pkg);
        Store.setBlocked(this, s);
        if (on && Store.master(this) && VpnService.prepare(this) != null) {
            pendingPkg = a.pkg;
            startActivityForResult(VpnService.prepare(this), REQ_VPN);
            return;
        }
        afterChange(on ? a : null);
    }

    private void afterChange(final AppItem opened) {
        Vpn.apply(this);
        buddy.pulse();
        updateBuddy(opened != null ? opened.label + " hat jetzt kein Netz." : null);
        if (opened != null && Store.openAfter(this)) {
            h.postDelayed(new Runnable() {
                @Override public void run() { openApp(opened.pkg); }
            }, 700);
        }
    }

    private void setMaster(boolean on) {
        Store.setMaster(this, on);
        if (on && !Store.blocked(this).isEmpty() && VpnService.prepare(this) != null) {
            pendingMaster = true;
            startActivityForResult(VpnService.prepare(this), REQ_VPN);
            return;
        }
        Vpn.apply(this);
        updateBuddy(null);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_VPN) return;
        if (res == RESULT_OK) {
            AppItem opened = null;
            if (pendingPkg != null) {
                for (AppItem a : all) if (a.pkg.equals(pendingPkg)) opened = a;
            }
            afterChange(opened);
        } else {
            if (pendingPkg != null) {
                Set<String> s = Store.blocked(this);
                s.remove(pendingPkg);
                Store.setBlocked(this, s);
            }
            if (pendingMaster) {
                Store.setMaster(this, false);
                master.setChecked(false);
            }
            updateBuddy("Ohne die VPN-Erlaubnis kann ich nichts sperren.");
            applyFilter();
        }
        pendingPkg = null;
        pendingMaster = false;
    }

    // ---------------------------------------------------------------- Updates

    private void checkUpdate() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final Updater.Info info = Updater.check(version);
                    if (info == null) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            updateUrl = info.url;
                            updateVersion = info.version;
                            banner.setText("Update " + info.version + " verfügbar – tippen zum Installieren");
                            banner.setVisibility(View.VISIBLE);
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        }).start();
    }

    private void startUpdate() {
        if (updateUrl == null) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Bitte „Installation erlauben“ aktivieren und dann erneut tippen.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        banner.setText("Lade " + updateVersion + " …");
        banner.setEnabled(false);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Updater.downloadAndInstall(MainActivity.this, updateUrl);
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            banner.setEnabled(true);
                            banner.setText("Update fehlgeschlagen – tippen für neuen Versuch");
                        }
                    });
                }
            }
        }).start();
    }

    // ---------------------------------------------------------------- Info-Karten

    private void buildInfo(LinearLayout root) {
        infoBox = new LinearLayout(this);
        infoBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText("Info");
        t.setTextColor(DIM);
        t.setTextSize(12);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = new TextView(this);
        x.setText("ausblenden");
        x.setTextColor(DIM);
        x.setTextSize(12);
        x.setPadding(dp(8), dp(4), 0, dp(4));
        x.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { infoBox.setVisibility(View.GONE); }
        });
        head.addView(x);
        infoBox.addView(head);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.72f);
        row.addView(card(w, "Neu in " + version, "Sperrlog zeigt, welche gesperrte App ins Netz wollte. Verbrauch pro App (WLAN/Mobil, 30 Tage). Nach Updates öffnet sich FunkStille von selbst. Feedback-Bereich mit Vorauswahl."));
        row.addView(card(w, "Was kann FunkStille?", "Sperrt einzelnen Apps WLAN und Mobilfunk gleichzeitig. Alle anderen Apps laufen normal weiter. Es werden keine Daten ausgeleitet."));
        row.addView(card(w, "So geht’s", "Schalter rechts = gesperrt. Tipp auf den App-Namen öffnet die App. Systemapps sind versteckt – der Chip „System“ blendet sie ein."));
        row.addView(card(w, "Funki & Kachel", "Funki zeigt, wie ruhig dein Handy ist. Die Kachel in den Schnelleinstellungen pausiert und aktiviert alle Sperren mit einem Tipp."));
        hs.addView(row);
        infoBox.addView(hs);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        root.addView(infoBox, lp);
    }

    private View card(int width, String title, String text) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setStroke(dp(1), 0xFF2E2E2E);
        c.setBackground(g);
        TextView a = new TextView(this);
        a.setText(title);
        a.setTextColor(FG);
        a.setTextSize(15);
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextColor(DIM);
        b.setTextSize(13);
        b.setPadding(0, dp(4), 0, 0);
        c.addView(a);
        c.addView(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(10));
        c.setLayoutParams(lp);
        return c;
    }

    // ---------------------------------------------------------------- Dialoge

    private Dialog sheet(View content) {
        Dialog d = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF0E0E0E);
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), 0xFF2A2A2A);
        content.setBackground(g);
        d.setContentView(content);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    private TextView heading(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(FG);
        v.setTextSize(20);
        v.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        v.setPadding(0, 0, 0, dp(10));
        return v;
    }

    private String labelOf(String pkg) {
        for (AppItem a : all) if (a.pkg.equals(pkg)) return a.label;
        return pkg.equals("?") ? "Unbekannte App" : pkg;
    }

    private void showLog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(14));
        box.addView(heading("Sperrlog"));
        List<String[]> log = Store.readLog(this);
        StringBuilder sb = new StringBuilder();
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY);
        for (int i = log.size() - 1; i >= 0 && i > log.size() - 101; i--) {
            String[] e = log.get(i);
            try {
                sb.append(f.format(new java.util.Date(Long.parseLong(e[0])))).append("  ")
                        .append(labelOf(e[1])).append("\n      → ").append(e[2]).append("\n");
            } catch (Exception ignored) {}
        }
        TextView t = new TextView(this);
        t.setTextColor(sb.length() == 0 ? DIM : FG);
        t.setTextSize(12);
        t.setTypeface(Typeface.MONOSPACE);
        t.setText(sb.length() == 0 ? "Noch nichts abgefangen. Sobald eine gesperrte App ins Netz will, steht es hier." : sb.toString());
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));
        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, dp(12), 0, 0);
        TextView clear = chip("Leeren");
        TextView close = chip("Schließen");
        btns.addView(clear);
        btns.addView(close);
        box.addView(btns);
        final Dialog d = sheet(box);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Store.clearLog(MainActivity.this);
                refreshLog();
                applyFilter();
                updateBuddy(null);
                d.dismiss();
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        d.show();
    }

    private static final String[][] FEEDBACK = {
            {"Sperre wirkt nicht", "Fehler", "Welche App? Was passiert genau (WLAN, Mobilfunk, beides)?"},
            {"App hängt / stürzt ab", "Fehler", "Was hast du gerade getan? Passiert es immer?"},
            {"Update / Installation", "Fehler", "Was ist beim Update passiert?"},
            {"Akku / Benachrichtigung", "Frage", "Was stört dich daran?"},
            {"Neue Funktion wünschen", "Wunsch", "Was soll FunkStille zusätzlich können?"},
            {"Design / Funki", "Wunsch", "Was soll anders aussehen oder sich anders verhalten?"},
            {"Lob / Sonstiges", "Sonstiges", "Was möchtest du loswerden?"}
    };
    private int fbChoice = 0;

    private void showFeedback() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(14));
        box.addView(heading("Feedback"));
        TextView hint = new TextView(this);
        hint.setTextColor(DIM);
        hint.setTextSize(13);
        hint.setPadding(0, 0, 0, dp(8));
        hint.setText("Worum geht es?");
        box.addView(hint);

        final EditText msg = new EditText(this);
        final TextView[] opts = new TextView[FEEDBACK.length];
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < FEEDBACK.length; i++) {
            final int idx = i;
            TextView o = new TextView(this);
            o.setText(FEEDBACK[i][0]);
            o.setTextSize(15);
            o.setPadding(dp(12), dp(9), dp(12), dp(9));
            o.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    fbChoice = idx;
                    for (int k = 0; k < opts.length; k++) {
                        opts[k].setTextColor(k == idx ? FG : DIM);
                        opts[k].setText((k == idx ? "●  " : "○  ") + FEEDBACK[k][0]);
                    }
                    msg.setHint(FEEDBACK[idx][2]);
                }
            });
            opts[i] = o;
            wrap.addView(o);
        }
        box.addView(wrap);

        msg.setTextColor(FG);
        msg.setHintTextColor(0xFF555555);
        msg.setTextSize(15);
        msg.setMinLines(3);
        msg.setGravity(Gravity.TOP);
        GradientDrawable mg = new GradientDrawable();
        mg.setCornerRadius(dp(10));
        mg.setStroke(dp(1), 0xFF2E2E2E);
        msg.setBackground(mg);
        msg.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(8);
        box.addView(msg, mlp);

        final TextView info = new TextView(this);
        info.setTextSize(13);
        info.setTag(Boolean.TRUE);
        info.setPadding(0, dp(10), 0, dp(4));
        info.setTextColor(FG);
        info.setText("☑  Geräteinfo anhängen (Version, Android, Gerät)");
        info.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !Boolean.TRUE.equals(info.getTag());
                info.setTag(on);
                info.setText((on ? "☑" : "☐") + "  Geräteinfo anhängen (Version, Android, Gerät)");
                info.setTextColor(on ? FG : DIM);
            }
        });
        box.addView(info);

        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, dp(10), 0, 0);
        TextView send = chip("Als Issue senden");
        TextView share = chip("Teilen");
        TextView close = chip("Schließen");
        btns.addView(send);
        btns.addView(share);
        btns.addView(close);
        box.addView(btns);

        final Dialog d = sheet(box);
        fbChoice = 0;
        opts[0].performClick();
        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String text = feedbackText(msg.getText().toString(), Boolean.TRUE.equals(info.getTag()));
                String title = "[" + FEEDBACK[fbChoice][1] + "] " + FEEDBACK[fbChoice][0];
                Uri u = Uri.parse("https://github.com/catcar727/FunkStille/issues/new?title=" + Uri.encode(title) + "&body=" + Uri.encode(text));
                startActivity(new Intent(Intent.ACTION_VIEW, u));
                d.dismiss();
            }
        });
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "FunkStille Feedback: " + FEEDBACK[fbChoice][0]);
                i.putExtra(Intent.EXTRA_TEXT, feedbackText(msg.getText().toString(), Boolean.TRUE.equals(info.getTag())));
                startActivity(Intent.createChooser(i, "Feedback teilen"));
                d.dismiss();
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        d.show();
    }

    private String feedbackText(String msg, boolean withInfo) {
        StringBuilder sb = new StringBuilder();
        sb.append("Kategorie: ").append(FEEDBACK[fbChoice][0]).append("\n\n");
        sb.append(msg.trim().isEmpty() ? "(keine Beschreibung)" : msg.trim()).append("\n");
        if (withInfo) {
            sb.append("\n---\nFunkStille ").append(version)
                    .append("\nAndroid ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")")
                    .append("\nGerät: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                    .append("\nGesperrte Apps: ").append(Store.blocked(this).size())
                    .append(", Sperre ").append(Store.master(this) ? "aktiv" : "pausiert");
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- Liste

    private class ListAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View v, ViewGroup parent) {
            Holder hd;
            if (v == null) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(12), 0, dp(12));
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                hd = new Holder();
                hd.name = new TextView(MainActivity.this);
                hd.name.setTextColor(FG);
                hd.name.setTextSize(17);
                hd.name.setSingleLine(true);
                hd.name.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
                hd.pkg = new TextView(MainActivity.this);
                hd.pkg.setTextColor(0xFF5E5E5E);
                hd.pkg.setTextSize(11);
                hd.pkg.setSingleLine(true);
                col.addView(hd.name);
                col.addView(hd.pkg);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                hd.sw = new Switch(MainActivity.this);
                tint(hd.sw);
                row.addView(hd.sw);
                row.setTag(hd);
                v = row;
            } else {
                hd = (Holder) v.getTag();
            }
            final AppItem a = shown.get(pos);
            hd.name.setText(a.label);
            StringBuilder sub = new StringBuilder();
            long[] u = usage.get(a.pkg);
            if (Store.usageOn(MainActivity.this) && u != null) {
                sub.append("WLAN ").append(UsageHelper.fmt(u[0])).append(" · Mobil ").append(UsageHelper.fmt(u[1]));
            }
            Integer at = attempts.get(a.pkg);
            if (at != null && Store.blocked(MainActivity.this).contains(a.pkg)) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(at).append(at == 1 ? " Versuch abgefangen" : " Versuche abgefangen");
            }
            hd.pkg.setText(sub.length() > 0 ? sub.toString() : a.pkg);
            hd.sw.setOnCheckedChangeListener(null);
            hd.sw.setChecked(Store.blocked(MainActivity.this).contains(a.pkg));
            hd.sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) { setBlock(a, on); }
            });
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { openApp(a.pkg); }
            });
            return v;
        }
    }

    private static class Holder {
        TextView name, pkg;
        Switch sw;
    }
}
