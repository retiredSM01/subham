package com.primetask.manager;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.FileReader;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Standalone PrimeOS-inspired task manager for Android 11.
 * Uses public Android APIs; it is not a privileged system Task Manager.
 */
public class MainActivity extends Activity {
    private static final int BG = Color.rgb(10, 17, 27);
    private static final int SURFACE = Color.rgb(18, 29, 43);
    private static final int CARD = Color.rgb(24, 39, 56);
    private static final int TEXT = Color.rgb(237, 245, 250);
    private static final int MUTED = Color.rgb(145, 165, 181);
    private static final int ACCENT = Color.rgb(98, 229, 221);
    private static final int BLUE = Color.rgb(105, 167, 255);
    private static final int ORANGE = Color.rgb(255, 190, 108);

    private LinearLayout root;
    private LinearLayout page;
    private TextView overviewTab, appsTab, usageTab;
    private String selectedTab = "overview";
    private TextView ramValue, ramSub, cpuValue, storageValue, storageSub;
    private TextView batteryValue, uptimeValue;
    private ProgressBar ramProgress, storageProgress;
    private EditText appSearch;
    private LinearLayout appRows;
    private final android.os.Handler handler = new android.os.Handler();
    private long oldCpuTotal = -1;
    private long oldCpuIdle = -1;
    private int cpuPercent = 0;
    private final DecimalFormat number = new DecimalFormat("#,##0.0");

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        buildShell();
        selectTab("overview");
        handler.post(refreshLoop);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (page != null) {
            if ("overview".equals(selectedTab)) refreshMetrics();
            if ("usage".equals(selectedTab)) showUsage();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private final Runnable refreshLoop = new Runnable() {
        @Override public void run() {
            if ("overview".equals(selectedTab)) refreshMetrics();
            handler.postDelayed(this, 1800);
        }
    };

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(12));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        TextView mark = text("P", 21, BG, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(shape(ACCENT, 14));
        header.addView(mark, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(12), 0, 0, 0);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));
        titleBox.addView(text("Prime Task Manager", 19, TEXT, true));
        TextView subtitle = text("DEVICE CONTROL CENTRE  •  ANDROID " + android.os.Build.VERSION.RELEASE, 10, MUTED, true);
        subtitle.setLetterSpacing(0.06f);
        titleBox.addView(subtitle);

        TextView live = text("● LIVE", 10, ACCENT, true);
        live.setPadding(dp(10), dp(7), dp(10), dp(7));
        live.setBackground(shape(Color.rgb(20, 65, 66), 18));
        header.addView(live);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(14), dp(4), dp(14), dp(10));
        root.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        overviewTab = makeTab("OVERVIEW", "overview");
        appsTab = makeTab("APPS", "apps");
        usageTab = makeTab("USAGE", "usage");
        tabs.addView(overviewTab, new LinearLayout.LayoutParams(0, dp(42), 1));
        tabs.addView(appsTab, new LinearLayout.LayoutParams(0, dp(42), 1));
        tabs.addView(usageTab, new LinearLayout.LayoutParams(0, dp(42), 1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(8), dp(18), dp(28));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
    }

    private TextView makeTab(String label, String key) {
        TextView t = text(label, 12, MUTED, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(shape(SURFACE, 11));
        t.setOnClickListener(v -> selectTab(key));
        return t;
    }

    private void selectTab(String key) {
        selectedTab = key;
        setTabStyle(overviewTab, "overview".equals(key));
        setTabStyle(appsTab, "apps".equals(key));
        setTabStyle(usageTab, "usage".equals(key));
        if ("overview".equals(key)) showOverview();
        else if ("apps".equals(key)) showApps();
        else showUsage();
    }

    private void setTabStyle(TextView tab, boolean selected) {
        tab.setTextColor(selected ? ACCENT : MUTED);
        tab.setBackground(shape(selected ? CARD : SURFACE, 11));
    }

    private void showOverview() {
        page.removeAllViews();
        heading("SYSTEM OVERVIEW", "Live hardware and system statistics");

        LinearLayout ram = card();
        label(ram, "MEMORY", "RAM", ACCENT);
        ramValue = text("Reading…", 29, TEXT, true);
        ram.addView(ramValue);
        ramSub = text("Checking available memory", 12, MUTED, false);
        ram.addView(ramSub, margins(-1, -2, 0, 5, 0, 10));
        ramProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ramProgress.setMax(100);
        ramProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        ram.addView(ramProgress, new LinearLayout.LayoutParams(-1, dp(8)));
        page.addView(ram, margins(-1, -2, 0, 0, 0, 12));

        LinearLayout firstRow = new LinearLayout(this);
        page.addView(firstRow, margins(-1, -2, 0, 0, 0, 12));
        LinearLayout cpu = smallCard(firstRow, "PROCESSOR", BLUE);
        cpuValue = text("--%", 25, TEXT, true);
        cpu.addView(cpuValue);
        cpu.addView(text("Device CPU load", 11, MUTED, false));

        LinearLayout storage = smallCard(firstRow, "STORAGE", ORANGE);
        storageValue = text("Reading…", 21, TEXT, true);
        storage.addView(storageValue);
        storageSub = text("Internal storage", 11, MUTED, false);
        storage.addView(storageSub);
        storageProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        storageProgress.setMax(100);
        storageProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ORANGE));
        storage.addView(storageProgress, margins(-1, dp(6), 0, 9, 0, 0));

        LinearLayout secondRow = new LinearLayout(this);
        page.addView(secondRow, margins(-1, -2, 0, 0, 0, 12));
        LinearLayout battery = smallCard(secondRow, "BATTERY", ACCENT);
        batteryValue = text("--", 24, TEXT, true);
        battery.addView(batteryValue);
        battery.addView(text("Battery level", 11, MUTED, false));

        LinearLayout uptime = smallCard(secondRow, "UPTIME", BLUE);
        uptimeValue = text("--", 22, TEXT, true);
        uptime.addView(uptimeValue);
        uptime.addView(text("Since last boot", 11, MUTED, false));

        LinearLayout quick = card();
        label(quick, "QUICK ACCESS", "Tools", ACCENT);
        Button appButton = button("OPEN APP MANAGER");
        appButton.setOnClickListener(v -> selectTab("apps"));
        quick.addView(appButton, margins(-1, dp(44), 0, 9, 0, 0));
        Button usageButton = button("VIEW APP USAGE");
        usageButton.setOnClickListener(v -> selectTab("usage"));
        quick.addView(usageButton, margins(-1, dp(44), 0, 8, 0, 0));
        page.addView(quick, margins(-1, -2, 0, 0, 0, 12));

        LinearLayout note = card();
        note.addView(text("ANDROID ACCESS LIMITS", 11, ORANGE, true));
        TextView noteText = text("This is a standalone app, not a privileged PrimeOS component. Android 11 allows device RAM and storage readings, launcher-app listing and requests to end background processes. The system still controls foreground tasks and protected processes.", 12, MUTED, false);
        noteText.setLineSpacing(dp(3), 1f);
        note.addView(noteText, margins(-1, -2, 0, 8, 0, 0));
        page.addView(note);
        refreshMetrics();
    }

    private void refreshMetrics() {
        if (ramValue == null) return;
        try {
            ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(memory);
            long total = memory.totalMem;
            long available = memory.availMem;
            long used = Math.max(0, total - available);
            int ramPct = total > 0 ? (int) (used * 100 / total) : 0;
            ramValue.setText(formatBytes(used) + " / " + formatBytes(total));
            ramSub.setText(ramPct + "% used  •  " + formatBytes(available) + " available");
            ramProgress.setProgress(ramPct);

            readCpu();
            cpuValue.setText(cpuPercent + "%");

            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            long totalStorage = fs.getTotalBytes();
            long freeStorage = fs.getAvailableBytes();
            long usedStorage = totalStorage - freeStorage;
            int storagePct = totalStorage > 0 ? (int) (usedStorage * 100 / totalStorage) : 0;
            storageValue.setText(number.format(usedStorage / 1073741824.0) + " GB");
            storageSub.setText(storagePct + "% of " + number.format(totalStorage / 1073741824.0) + " GB used");
            storageProgress.setProgress(storagePct);

            Intent batteryIntent = registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent != null) {
                int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                batteryValue.setText(level >= 0 ? (level * 100 / Math.max(1, scale)) + "%" : "N/A");
            }
            uptimeValue.setText(formatDuration(SystemClock.elapsedRealtime()));
        } catch (Exception e) {
            Toast.makeText(this, "Some system statistics are unavailable on this firmware.", Toast.LENGTH_SHORT).show();
        }
    }

    private void readCpu() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = reader.readLine();
            if (line == null || !line.startsWith("cpu ")) return;
            String[] parts = line.trim().split("\\s+");
            long total = 0;
            for (int i = 1; i < parts.length; i++) total += Long.parseLong(parts[i]);
            long idle = Long.parseLong(parts[4]) + (parts.length > 5 ? Long.parseLong(parts[5]) : 0);
            if (oldCpuTotal >= 0) {
                long totalDelta = total - oldCpuTotal;
                long idleDelta = idle - oldCpuIdle;
                if (totalDelta > 0) cpuPercent = (int) Math.max(0, Math.min(100, (totalDelta - idleDelta) * 100 / totalDelta));
            }
            oldCpuTotal = total;
            oldCpuIdle = idle;
        } catch (Exception ignored) {
            cpuPercent = 0;
        }
    }

    private void showApps() {
        page.removeAllViews();
        heading("APPLICATION MANAGER", "Launch, inspect or request to end background tasks");

        appSearch = new EditText(this);
        appSearch.setSingleLine(true);
        appSearch.setTextColor(TEXT);
        appSearch.setHintTextColor(MUTED);
        appSearch.setHint("Search installed apps…");
        appSearch.setPadding(dp(14), 0, dp(14), 0);
        appSearch.setBackground(shape(CARD, 12));
        page.addView(appSearch, margins(-1, dp(48), 0, 0, 0, 12));

        appRows = new LinearLayout(this);
        appRows.setOrientation(LinearLayout.VERTICAL);
        page.addView(appRows, new LinearLayout.LayoutParams(-1, -2));
        appSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderApps(s.toString()); }
            @Override public void afterTextChanged(Editable e) { }
        });
        renderApps("");
    }

    private void renderApps(String filter) {
        if (appRows == null) return;
        appRows.removeAllViews();
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, (a, b) -> String.valueOf(a.loadLabel(getPackageManager()))
                .compareToIgnoreCase(String.valueOf(b.loadLabel(getPackageManager()))));
        String query = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (ResolveInfo info : apps) {
            String name = String.valueOf(info.loadLabel(getPackageManager()));
            String pkg = info.activityInfo.packageName;
            if (!name.toLowerCase(Locale.ROOT).contains(query) && !pkg.toLowerCase(Locale.ROOT).contains(query)) continue;
            addAppRow(name, pkg, info);
            shown++;
        }
        if (shown == 0) appRows.addView(text("No matching applications found.", 13, MUTED, false));
        else {
            TextView count = text(shown + " launchable applications", 11, MUTED, false);
            count.setPadding(dp(3), dp(3), dp(3), dp(10));
            appRows.addView(count, 0);
        }
    }

    private void addAppRow(String name, String pkg, ResolveInfo info) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(10), dp(9), dp(10));
        row.setBackground(shape(CARD, 13));
        LinearLayout.LayoutParams rowParams = margins(-1, -2, 0, 0, 0, 8);
        appRows.addView(row, rowParams);

        ImageView icon = new ImageView(this);
        try { icon.setImageDrawable(info.loadIcon(getPackageManager())); } catch (Exception ignored) { }
        row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(10), 0, dp(7), 0);
        row.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
        details.addView(text(name, 14, TEXT, true));
        TextView packageText = text(pkg, 10, MUTED, false);
        packageText.setMaxLines(1);
        details.addView(packageText);

        TextView open = miniAction("OPEN", ACCENT);
        open.setOnClickListener(v -> {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) startActivity(launch);
            else Toast.makeText(this, "No launch activity available.", Toast.LENGTH_SHORT).show();
        });
        row.addView(open);

        TextView infoButton = miniAction("INFO", BLUE);
        infoButton.setOnClickListener(v -> openAppInfo(pkg));
        row.addView(infoButton);

        TextView end = miniAction("END", ORANGE);
        end.setOnClickListener(v -> confirmEndTask(name, pkg));
        row.addView(end);
    }

    private void confirmEndTask(String name, String pkg) {
        new AlertDialog.Builder(this)
                .setTitle("End background task?")
                .setMessage("Ask Android to terminate background processes belonging to " + name + "? This is not the privileged system Force stop action.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("END TASK", (dialog, which) -> {
                    try {
                        ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                        manager.killBackgroundProcesses(pkg);
                        Toast.makeText(this, "Background-process termination requested.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Android did not allow this operation. Open App Info for available controls.", Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void openAppInfo(String pkg) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + pkg));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "App details are unavailable.", Toast.LENGTH_SHORT).show();
        }
    }

    private void showUsage() {
        page.removeAllViews();
        heading("APP USAGE", "Application activity over the last 24 hours");
        LinearLayout intro = card();
        TextView body = text("Usage history is protected by Android. Enable Usage Access below to let this app read the on-device usage summary. Data stays on your device.", 12, MUTED, false);
        body.setLineSpacing(dp(3), 1f);
        intro.addView(body);
        Button grant = button("OPEN USAGE ACCESS SETTINGS");
        grant.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
            catch (Exception e) { Toast.makeText(this, "Usage Access settings are unavailable.", Toast.LENGTH_SHORT).show(); }
        });
        intro.addView(grant, margins(-1, dp(44), 0, 12, 0, 0));
        page.addView(intro, margins(-1, -2, 0, 0, 0, 12));

        if (!hasUsageAccess()) {
            page.addView(text("Usage Access is not enabled yet. Turn it on for Prime Task Manager, return here, and reopen this tab.", 13, ORANGE, false));
            return;
        }

        long end = System.currentTimeMillis();
        long start = end - 24L * 60L * 60L * 1000L;
        UsageStatsManager manager = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        List<UsageStats> stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end);
        if (stats == null || stats.isEmpty()) {
            page.addView(text("No usage data is available yet. Use a few apps and check again.", 13, MUTED, false));
            return;
        }
        Collections.sort(stats, (a, b) -> Long.compare(b.getTotalTimeInForeground(), a.getTotalTimeInForeground()));
        int shown = 0;
        for (UsageStats stat : stats) {
            if (stat.getTotalTimeInForeground() <= 0) continue;
            String pkg = stat.getPackageName();
            String name;
            try { name = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
            catch (Exception e) { continue; }
            LinearLayout item = card();
            TextView title = text(name, 14, TEXT, true);
            item.addView(title);
            item.addView(text(formatDuration(stat.getTotalTimeInForeground()) + " in foreground", 12, ACCENT, false));
            item.addView(text(pkg, 10, MUTED, false));
            page.addView(item, margins(-1, -2, 0, 0, 0, 7));
            shown++;
            if (shown >= 35) break;
        }
        if (shown == 0) page.addView(text("No app usage recorded in this period.", 13, MUTED, false));
    }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    private void heading(String title, String subtitle) {
        page.addView(text(title, 11, ACCENT, true), margins(-1, -2, 0, 3, 0, 2));
        page.addView(text(subtitle, 13, MUTED, false), margins(-1, -2, 0, 0, 0, 13));
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(15), dp(14), dp(15), dp(14));
        l.setBackground(shape(CARD, 15));
        return l;
    }

    private LinearLayout smallCard(LinearLayout parent, String title, int accent) {
        LinearLayout l = card();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(0, 0, dp(6), 0);
        parent.addView(l, p);
        l.addView(text(title, 10, accent, true));
        return l;
    }

    private void label(LinearLayout box, String top, String bottom, int accent) {
        box.addView(text(top, 10, accent, true));
        box.addView(text(bottom, 12, MUTED, true), margins(-1, -2, 0, 2, 0, 5));
    }

    private Button button(String title) {
        Button b = new Button(this);
        b.setText(title);
        b.setTextColor(BG);
        b.setTextSize(11);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setBackground(shape(ACCENT, 10));
        return b;
    }

    private TextView miniAction(String title, int color) {
        TextView t = text(title, 9, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(8), dp(6), dp(8));
        return t;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout.LayoutParams margins(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return p;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String formatBytes(long bytes) {
        return number.format(bytes / 1073741824.0) + " GB";
    }

    private String formatDuration(long millis) {
        long totalSeconds = Math.max(0, millis / 1000);
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        if (hours > 0) return String.format(Locale.getDefault(), "%dh %02dm", hours, minutes);
        return String.format(Locale.getDefault(), "%dm", minutes);
    }
}
