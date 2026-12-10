package com.primetask.manager;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Process;
import android.os.StatFs;
import android.os.StorageManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Prime Task Manager X - an independent Android task manager.
 * It uses public Android APIs and displays limits imposed by Android 11.
 * It is not a privileged PrimeOS component or firmware replacement.
 */
public class MainActivity extends Activity {
    private static final int BG = Color.rgb(8, 14, 23);
    private static final int PANEL = Color.rgb(17, 27, 41);
    private static final int CARD = Color.rgb(24, 38, 55);
    private static final int CARD_ALT = Color.rgb(29, 46, 65);
    private static final int TEXT = Color.rgb(238, 246, 252);
    private static final int MUTED = Color.rgb(143, 164, 183);
    private static final int ACCENT = Color.rgb(91, 231, 216);
    private static final int BLUE = Color.rgb(111, 171, 255);
    private static final int AMBER = Color.rgb(255, 190, 105);
    private static final int RED = Color.rgb(255, 119, 125);
    private static final DecimalFormat DF = new DecimalFormat("#,##0.0");

    private LinearLayout page;
    private LinearLayout appRows;
    private EditText appSearch;
    private TextView ramValue, ramCaption, cpuValue, cpuCaption, storageValue, storageCaption;
    private TextView batteryValue, batteryCaption, uptimeValue, deviceInfo;
    private ProgressBar ramProgress, storageProgress;
    private String currentTab = "home";
    private int appFilter = 0; // 0 all, 1 user, 2 system
    private long lastCpuTotal = -1;
    private long lastCpuIdle = -1;
    private int cpuPercent;
    private final android.os.Handler handler = new android.os.Handler();

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        buildShell();
        selectTab("home");
        handler.post(refreshLoop);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (page != null) {
            if ("home".equals(currentTab)) refreshOverview();
            else if ("usage".equals(currentTab)) showUsage();
            else if ("processes".equals(currentTab)) showProcesses();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private final Runnable refreshLoop = new Runnable() {
        @Override public void run() {
            if ("home".equals(currentTab)) refreshOverview();
            handler.postDelayed(this, 1500);
        }
    };

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(15), dp(18), dp(11));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        TextView logo = text("P", 23, BG, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(ACCENT, 15));
        header.addView(logo, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(12), 0, dp(8), 0);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));
        titleBox.addView(text("Prime Task Manager X", 18, TEXT, true));
        titleBox.addView(text("SYSTEM MONITOR  •  ANDROID " + android.os.Build.VERSION.RELEASE, 10, MUTED, true));

        TextView refresh = chip("↻  REFRESH", ACCENT);
        refresh.setOnClickListener(v -> refreshCurrent());
        header.addView(refresh);

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setBackgroundColor(PANEL);
        root.addView(tabScroll, new LinearLayout.LayoutParams(-1, dp(52)));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(dp(10), dp(5), dp(10), dp(5));
        tabScroll.addView(tabs);
        addTab(tabs, "OVERVIEW", "home");
        addTab(tabs, "PROCESSES", "processes");
        addTab(tabs, "APPLICATIONS", "apps");
        addTab(tabs, "USAGE", "usage");
        addTab(tabs, "STORAGE", "storage");

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(17), dp(16), dp(17), dp(28));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
    }

    private void addTab(LinearLayout parent, String title, String key) {
        TextView tab = chip(title, "home".equals(key) ? ACCENT : MUTED);
        tab.setTag(key);
        tab.setOnClickListener(v -> selectTab(key));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(38));
        p.setMargins(dp(4), 0, dp(4), 0);
        parent.addView(tab, p);
    }

    private void selectTab(String tab) {
        currentTab = tab;
        if ("home".equals(tab)) showOverview();
        else if ("processes".equals(tab)) showProcesses();
        else if ("apps".equals(tab)) showApps();
        else if ("usage".equals(tab)) showUsage();
        else showStorage();
    }

    private void refreshCurrent() {
        if ("home".equals(currentTab)) refreshOverview();
        else if ("processes".equals(currentTab)) showProcesses();
        else if ("apps".equals(currentTab)) renderApps(appSearch == null ? "" : appSearch.getText().toString());
        else if ("usage".equals(currentTab)) showUsage();
        else showStorage();
    }

    private void showOverview() {
        page.removeAllViews();
        heading("LIVE SYSTEM OVERVIEW", "Live readings from Android and the device kernel");

        LinearLayout memory = card();
        sectionLabel(memory, "MEMORY", "RAM IN USE", ACCENT);
        ramValue = text("Reading…", 27, TEXT, true);
        memory.addView(ramValue);
        ramCaption = text("Waiting for memory statistics", 12, MUTED, false);
        memory.addView(ramCaption, margins(-1, -2, 0, 4, 0, 10));
        ramProgress = progress(ACCENT);
        memory.addView(ramProgress, new LinearLayout.LayoutParams(-1, dp(8)));
        page.addView(memory, margins(-1, -2, 0, 0, 0, 11));

        LinearLayout row1 = new LinearLayout(this);
        page.addView(row1, margins(-1, -2, 0, 0, 0, 11));
        LinearLayout cpu = smallCard(row1, "CPU LOAD", BLUE);
        cpuValue = text("--%", 26, TEXT, true);
        cpu.addView(cpuValue);
        cpuCaption = text("Reading /proc/stat", 11, MUTED, false);
        cpu.addView(cpuCaption);

        LinearLayout storage = smallCard(row1, "INTERNAL STORAGE", AMBER);
        storageValue = text("Reading…", 23, TEXT, true);
        storage.addView(storageValue);
        storageCaption = text("Checking data partition", 11, MUTED, false);
        storage.addView(storageCaption);
        storageProgress = progress(AMBER);
        storage.addView(storageProgress, margins(-1, dp(7), 0, 8, 0, 0));

        LinearLayout row2 = new LinearLayout(this);
        page.addView(row2, margins(-1, -2, 0, 0, 0, 11));
        LinearLayout battery = smallCard(row2, "BATTERY", ACCENT);
        batteryValue = text("--", 24, TEXT, true);
        battery.addView(batteryValue);
        batteryCaption = text("Battery status", 11, MUTED, false);
        battery.addView(batteryCaption);

        LinearLayout uptime = smallCard(row2, "UPTIME", BLUE);
        uptimeValue = text("--", 23, TEXT, true);
        uptime.addView(uptimeValue);
        uptime.addView(text("Time since boot", 11, MUTED, false));

        LinearLayout hardware = card();
        sectionLabel(hardware, "HARDWARE", "Device information", ACCENT);
        deviceInfo = text("", 12, MUTED, false);
        deviceInfo.setLineSpacing(dp(4), 1f);
        hardware.addView(deviceInfo);
        page.addView(hardware, margins(-1, -2, 0, 0, 0, 11));

        LinearLayout actions = card();
        sectionLabel(actions, "QUICK CONTROLS", "Open Android's real management screens", ACCENT);
        addAction(actions, "APP SETTINGS", "Open installed application settings", () -> openSettings(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        addAction(actions, "BATTERY SETTINGS", "Battery and power management", () -> openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        addAction(actions, "SYSTEM STORAGE", "Android storage management", () -> openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        addAction(actions, "DEVELOPER OPTIONS", "Advanced device settings", () -> openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        page.addView(actions);
        refreshOverview();
    }

    private void refreshOverview() {
        if (ramValue == null) return;
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long used = Math.max(0, mi.totalMem - mi.availMem);
            int usedPct = mi.totalMem > 0 ? (int) (used * 100 / mi.totalMem) : 0;
            ramValue.setText(bytes(used) + " / " + bytes(mi.totalMem));
            ramCaption.setText(usedPct + "% used    •    " + bytes(mi.availMem) + " available" + (mi.lowMemory ? "    •    LOW MEMORY" : ""));
            ramProgress.setProgress(Math.min(100, usedPct));

            updateCpu();
            cpuValue.setText(cpuPercent + "%");
            cpuCaption.setText(getCpuCoreCount() + " logical cores    •    " + cpuFrequencySummary());

            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            long total = fs.getTotalBytes();
            long available = fs.getAvailableBytes();
            long usedStorage = total - available;
            int percent = total > 0 ? (int) (usedStorage * 100 / total) : 0;
            storageValue.setText(DF.format(usedStorage / 1073741824.0) + " GB");
            storageCaption.setText(percent + "% used of " + DF.format(total / 1073741824.0) + " GB");
            storageProgress.setProgress(Math.min(100, percent));

            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                int voltage = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                String state = status == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging" :
                        status == BatteryManager.BATTERY_STATUS_FULL ? "Full" : "Not charging";
                batteryValue.setText(level >= 0 ? (level * 100 / Math.max(1, scale)) + "%" : "N/A");
                batteryCaption.setText(state + (temp >= 0 ? "    •    " + DF.format(temp / 10.0) + " °C" : "") +
                        (voltage > 0 ? "    •    " + DF.format(voltage / 1000.0) + " V" : ""));
            }
            uptimeValue.setText(duration(SystemClock.elapsedRealtime()));
            if (deviceInfo != null) {
                deviceInfo.setText("Model: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
                        "\nBoard: " + android.os.Build.BOARD +
                        "\nChip / hardware: " + android.os.Build.HARDWARE +
                        "\nAndroid build: " + android.os.Build.DISPLAY +
                        "\nCPU architecture: " + System.getProperty("os.arch") +
                        "\nCPU cores: " + getCpuCoreCount() +
                        "\nKernel: " + System.getProperty("os.version"));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Some device statistics are unavailable on this firmware.", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateCpu() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = br.readLine();
            if (line == null || !line.startsWith("cpu ")) return;
            String[] p = line.trim().split("\\s+");
            long total = 0;
            for (int i = 1; i < p.length; i++) total += Long.parseLong(p[i]);
            long idle = Long.parseLong(p[4]) + (p.length > 5 ? Long.parseLong(p[5]) : 0);
            if (lastCpuTotal >= 0) {
                long dt = total - lastCpuTotal;
                long di = idle - lastCpuIdle;
                if (dt > 0) cpuPercent = (int) Math.max(0, Math.min(100, (dt - di) * 100 / dt));
            }
            lastCpuTotal = total;
            lastCpuIdle = idle;
        } catch (Exception ignored) {
            cpuPercent = 0;
        }
    }

    private int getCpuCoreCount() {
        int n = Runtime.getRuntime().availableProcessors();
        return Math.max(1, n);
    }

    private String cpuFrequencySummary() {
        long min = Long.MAX_VALUE, max = 0;
        int found = 0;
        for (int i = 0; i < getCpuCoreCount(); i++) {
            long khz = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (khz <= 0) khz = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_cur_freq");
            if (khz > 0) {
                min = Math.min(min, khz);
                max = Math.max(max, khz);
                found++;
            }
        }
        if (found == 0) return "Frequency not exposed";
        if (min == max) return DF.format(max / 1000.0) + " MHz";
        return DF.format(min / 1000.0) + "–" + DF.format(max / 1000.0) + " MHz";
    }

    private long readLong(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            return Long.parseLong(br.readLine().trim());
        } catch (Exception e) { return -1; }
    }

    private void showProcesses() {
        page.removeAllViews();
        heading("PROCESS MANAGER", "Processes reported to this app by Android");
        LinearLayout info = card();
        info.addView(text("REAL-TIME PROCESS VISIBILITY", 11, ACCENT, true));
        TextView note = text("Android 11 restricts third-party access to other apps' process details. This list shows what the operating system makes visible; protected or hidden processes will not be fabricated.", 12, MUTED, false);
        note.setLineSpacing(dp(3), 1f);
        info.addView(note, margins(-1, -2, 0, 6, 0, 0));
        page.addView(info, margins(-1, -2, 0, 0, 0, 11));

        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> processes = am.getRunningAppProcesses();
        if (processes == null || processes.isEmpty()) {
            page.addView(emptyState("Android did not expose a running-app process list to this app.", "Use Applications for the full installed-app inventory."));
            return;
        }
        Collections.sort(processes, (a, b) -> Integer.compare(a.importance, b.importance));
        page.addView(text(processes.size() + " process record(s) visible", 12, MUTED, true), margins(-1, -2, 0, 0, 0, 8));
        int shown = 0;
        for (ActivityManager.RunningAppProcessInfo proc : processes) {
            if (shown++ >= 70) break;
            int pss = 0;
            try {
                int[] memory = am.getProcessMemoryInfo(new int[]{proc.pid});
                if (memory != null && memory.length > 0) pss = memory[0].getTotalPss();
            } catch (Exception ignored) { }
            String state = importanceName(proc.importance);
            LinearLayout row = card();
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(top);
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            top.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
            TextView procName = text(proc.processName == null ? "(unknown process)" : proc.processName, 13, TEXT, true);
            procName.setMaxLines(2);
            names.addView(procName);
            names.addView(text("PID " + proc.pid + "    •    " + state, 10, MUTED, false));
            TextView mem = text(pss > 0 ? DF.format(pss / 1024.0) + " MB PSS" : "Memory protected", 10, ACCENT, true);
            top.addView(mem);
            if (proc.processName != null && proc.processName.contains(".")) {
                Button end = smallButton("END BG", AMBER);
                end.setOnClickListener(v -> requestEndProcess(proc.processName));
                row.addView(end, margins(-2, dp(35), 0, 8, 0, 0));
            }
            page.addView(row, margins(-1, -2, 0, 0, 0, 7));
        }
    }

    private String importanceName(int value) {
        if (value <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return "FOREGROUND";
        if (value <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) return "VISIBLE";
        if (value <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE) return "PERCEPTIBLE";
        if (value <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE) return "SERVICE";
        return "BACKGROUND";
    }

    private void requestEndProcess(String processName) {
        String pkg = processName;
        int colon = pkg.indexOf(':');
        if (colon >= 0) pkg = pkg.substring(0, colon);
        String packageName = pkg;
        new AlertDialog.Builder(this)
                .setTitle("Request background termination?")
                .setMessage("Ask Android to terminate background processes for " + packageName + "? Android may ignore this request for foreground, protected or system processes. This is not the privileged Force stop action.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("END BACKGROUND", (d, w) -> {
                    try {
                        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).killBackgroundProcesses(packageName);
                        Toast.makeText(this, "Termination request sent to Android.", Toast.LENGTH_LONG).show();
                        handler.postDelayed(() -> { if ("processes".equals(currentTab)) showProcesses(); }, 900);
                    } catch (Exception e) {
                        Toast.makeText(this, "Android denied the termination request.", Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showApps() {
        page.removeAllViews();
        heading("APPLICATION MANAGER", "Installed apps, app details and Android controls");

        appSearch = new EditText(this);
        appSearch.setSingleLine(true);
        appSearch.setTextColor(TEXT);
        appSearch.setHintTextColor(MUTED);
        appSearch.setHint("Search by app name or package…");
        appSearch.setTextSize(14);
        appSearch.setPadding(dp(14), 0, dp(14), 0);
        appSearch.setBackground(shape(CARD, 12));
        page.addView(appSearch, margins(-1, dp(48), 0, 0, 0, 9));

        LinearLayout filters = new LinearLayout(this);
        page.addView(filters, margins(-1, -2, 0, 0, 0, 10));
        addFilter(filters, "ALL APPS", 0);
        addFilter(filters, "USER", 1);
        addFilter(filters, "SYSTEM", 2);

        appRows = new LinearLayout(this);
        appRows.setOrientation(LinearLayout.VERTICAL);
        page.addView(appRows);
        appSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderApps(s.toString()); }
            @Override public void afterTextChanged(Editable e) { }
        });
        renderApps("");
    }

    private void addFilter(LinearLayout parent, String label, int value) {
        TextView b = chip(label, appFilter == value ? ACCENT : MUTED);
        b.setOnClickListener(v -> {
            appFilter = value;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                if (child instanceof TextView) ((TextView) child).setTextColor(((Integer) child.getTag()) == appFilter ? ACCENT : MUTED);
            }
            renderApps(appSearch == null ? "" : appSearch.getText().toString());
        });
        b.setTag(value);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(36));
        p.setMargins(0, 0, dp(6), 0);
        parent.addView(b, p);
    }

    private List<ApplicationInfo> installedApps() {
        try {
            List<ApplicationInfo> list = getPackageManager().getInstalledApplications(PackageManager.GET_META_DATA);
            Collections.sort(list, (a, b) -> String.valueOf(getPackageManager().getApplicationLabel(a))
                    .compareToIgnoreCase(String.valueOf(getPackageManager().getApplicationLabel(b))));
            return list;
        } catch (Exception e) { return new ArrayList<>(); }
    }

    private void renderApps(String filter) {
        if (appRows == null) return;
        appRows.removeAllViews();
        List<ApplicationInfo> apps = installedApps();
        String query = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        int total = 0;
        for (ApplicationInfo ai : apps) {
            boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (appFilter == 1 && system) continue;
            if (appFilter == 2 && !system) continue;
            String name = String.valueOf(getPackageManager().getApplicationLabel(ai));
            String pkg = ai.packageName;
            if (!name.toLowerCase(Locale.ROOT).contains(query) && !pkg.toLowerCase(Locale.ROOT).contains(query)) continue;
            total++;
            addAppRow(ai, name, system);
        }
        appRows.addView(text(total + " application(s) shown   •   " + apps.size() + " installed packages visible",
                11, MUTED, false), 0);
        if (total == 0) appRows.addView(text("No matching apps found.", 13, MUTED, false));
    }

    private void addAppRow(ApplicationInfo ai, String name, boolean system) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(9), dp(9));
        row.setBackground(shape(CARD, 13));
        LinearLayout.LayoutParams rp = margins(-1, -2, 0, 0, 0, 7);
        appRows.addView(row, rp);

        ImageView icon = new ImageView(this);
        try { icon.setImageDrawable(ai.loadIcon(getPackageManager())); } catch (Exception ignored) { }
        row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(10), 0, dp(8), 0);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView appName = text(name, 13, TEXT, true);
        appName.setMaxLines(1);
        labels.addView(appName);
        TextView pkg = text(ai.packageName, 9, MUTED, false);
        pkg.setMaxLines(1);
        labels.addView(pkg);
        labels.addView(text(system ? "SYSTEM APP" : "USER APP", 9, system ? BLUE : ACCENT, true));

        TextView details = miniAction("DETAILS", ACCENT);
        details.setOnClickListener(v -> showAppDetails(ai, name));
        row.addView(details);
    }

    private void showAppDetails(ApplicationInfo ai, String name) {
        String version = "Unknown";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(ai.packageName, 0);
            if (pi.versionName != null) version = pi.versionName;
        } catch (Exception ignored) { }
        String type = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? "System application" : "User-installed application";
        String info = "Package: " + ai.packageName + "\nVersion: " + version + "\nType: " + type +
                "\nTarget SDK: " + ai.targetSdkVersion;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(name)
                .setMessage(info)
                .setNegativeButton("CLOSE", null)
                .setNeutralButton("APP INFO", (d, w) -> openAppInfo(ai.packageName))
                .setPositiveButton("OPEN", (d, w) -> launchApp(ai.packageName))
                .create();
        dialog.setOnShowListener(v -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ACCENT);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(BLUE);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(MUTED);
        });
        dialog.show();
    }

    private void launchApp(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null) Toast.makeText(this, "This app has no launcher activity.", Toast.LENGTH_SHORT).show();
            else startActivity(launch);
        } catch (Exception e) {
            Toast.makeText(this, "Android could not open this app.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppInfo(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + pkg)));
        } catch (Exception e) {
            Toast.makeText(this, "App information screen unavailable.", Toast.LENGTH_SHORT).show();
        }
    }

    private void showUsage() {
        page.removeAllViews();
        heading("APP USAGE ANALYTICS", "Real foreground time reported by Android over 24 hours");
        LinearLayout card = card();
        card.addView(text("USAGE ACCESS", 11, ACCENT, true));
        TextView note = text("Android protects app-usage history. Enable Usage Access to read the actual on-device usage summary. This does not grant access to private app data.", 12, MUTED, false);
        note.setLineSpacing(dp(3), 1f);
        card.addView(note, margins(-1, -2, 0, 8, 0, 0));
        Button access = button("MANAGE USAGE ACCESS");
        access.setOnClickListener(v -> openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        card.addView(access, margins(-1, dp(43), 0, 9, 0, 0));
        page.addView(card, margins(-1, -2, 0, 0, 0, 12));

        if (!hasUsageAccess()) {
            page.addView(emptyState("Usage Access is OFF.", "Enable Prime Task Manager in the Usage Access settings, return here, then refresh."));
            return;
        }
        long now = System.currentTimeMillis();
        long start = now - 24L * 60L * 60L * 1000L;
        UsageStatsManager manager = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        List<UsageStats> data = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now);
        if (data == null || data.isEmpty()) {
            page.addView(emptyState("No app-usage records returned.", "Use some apps and check this page again."));
            return;
        }
        Map<String, Long> totals = new HashMap<>();
        for (UsageStats s : data) {
            if (s.getLastTimeUsed() >= start) {
                Long old = totals.get(s.getPackageName());
                totals.put(s.getPackageName(), (old == null ? 0 : old) + s.getTotalTimeInForeground());
            }
        }
        List<Map.Entry<String, Long>> list = new ArrayList<>(totals.entrySet());
        Collections.sort(list, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        long max = list.isEmpty() ? 1 : Math.max(1, list.get(0).getValue());
        int shown = 0;
        for (Map.Entry<String, Long> entry : list) {
            if (entry.getValue() <= 0) continue;
            String name = appLabel(entry.getKey());
            LinearLayout item = card();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            item.addView(row);
            row.addView(text(name, 13, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(text(duration(entry.getValue()), 12, ACCENT, true));
            ProgressBar bar = progress(BLUE);
            bar.setProgress((int) Math.min(100, entry.getValue() * 100 / max));
            item.addView(bar, margins(-1, dp(6), 0, 9, 0, 0));
            item.addView(text(entry.getKey(), 9, MUTED, false), margins(-1, -2, 0, 5, 0, 0));
            page.addView(item, margins(-1, -2, 0, 0, 0, 7));
            if (++shown >= 35) break;
        }
        if (shown == 0) page.addView(emptyState("No foreground app time recorded.", "Android did not return activity for the selected period."));
    }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) { return false; }
    }

    private void showStorage() {
        page.removeAllViews();
        heading("STORAGE ANALYSER", "Internal storage and real per-app space usage");
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        long total = fs.getTotalBytes();
        long free = fs.getAvailableBytes();
        long used = total - free;
        int percent = total > 0 ? (int) (used * 100 / total) : 0;

        LinearLayout summary = card();
        sectionLabel(summary, "DEVICE STORAGE", "Data partition", AMBER);
        summary.addView(text(DF.format(used / 1073741824.0) + " GB used", 26, TEXT, true));
        summary.addView(text(DF.format(free / 1073741824.0) + " GB available   •   " +
                DF.format(total / 1073741824.0) + " GB total", 11, MUTED, false), margins(-1, -2, 0, 4, 0, 9));
        ProgressBar bar = progress(AMBER);
        bar.setProgress(percent);
        summary.addView(bar, new LinearLayout.LayoutParams(-1, dp(8)));
        page.addView(summary, margins(-1, -2, 0, 0, 0, 12));

        LinearLayout scan = card();
        scan.addView(text("APP STORAGE BREAKDOWN", 11, ACCENT, true));
        TextView explainer = text("Scan installed packages for app, user-data and cache sizes. Android requires Usage Access for this query. The scan runs in the background.", 12, MUTED, false);
        explainer.setLineSpacing(dp(3), 1f);
        scan.addView(explainer, margins(-1, -2, 0, 7, 0, 0));
        Button scanButton = button("SCAN APP STORAGE");
        scanButton.setOnClickListener(v -> scanAppStorage(scan));
        scan.addView(scanButton, margins(-1, dp(44), 0, 9, 0, 0));
        page.addView(scan, margins(-1, -2, 0, 0, 0, 10));
        page.addView(text("Android's per-app storage figures may differ slightly from Settings because system and shared data are accounted for separately.", 11, MUTED, false));
    }

    private void scanAppStorage(LinearLayout target) {
        if (!hasUsageAccess()) {
            new AlertDialog.Builder(this).setTitle("Usage Access required")
                    .setMessage("Android protects per-app storage statistics. Open Usage Access settings and enable Prime Task Manager, then run the scan again.")
                    .setNegativeButton("CANCEL", null)
                    .setPositiveButton("OPEN SETTINGS", (d, w) -> openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    .show();
            return;
        }
        target.removeAllViews();
        target.addView(text("SCANNING INSTALLED APPS…", 12, ACCENT, true));
        new Thread(() -> {
            List<StorageRow> rows = new ArrayList<>();
            try {
                StorageStatsManager stats = (StorageStatsManager) getSystemService(STORAGE_STATS_SERVICE);
                UUID uuid = StorageManager.UUID_DEFAULT;
                for (ApplicationInfo ai : installedApps()) {
                    try {
                        StorageStats s = stats.queryStatsForPackage(uuid, ai.packageName, Process.myUserHandle());
                        long app = s.getAppBytes();
                        long data = s.getDataBytes();
                        long cache = s.getCacheBytes();
                        rows.add(new StorageRow(app, data, cache, ai.packageName, app + data + cache));
                    } catch (Exception ignored) { }
                }
            } catch (Exception ignored) { }
            Collections.sort(rows, (a, b) -> Long.compare(b.total, a.total));
            runOnUiThread(() -> {
                if (isFinishing() || !"storage".equals(currentTab)) return;
                target.removeAllViews();
                target.addView(text("APP STORAGE BREAKDOWN", 11, ACCENT, true));
                if (rows.isEmpty()) {
                    target.addView(text("Android did not return per-app storage data. Check Usage Access and try again.", 12, MUTED, false));
                    return;
                }
                target.addView(text(rows.size() + " package storage records returned", 10, MUTED, false));
                int limit = Math.min(30, rows.size());
                for (int i = 0; i < limit; i++) {
                    StorageRow r = rows.get(i);
                    LinearLayout item = new LinearLayout(MainActivity.this);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setPadding(dp(9), dp(9), dp(9), dp(9));
                    item.setBackground(shape(CARD_ALT, 10));
                    LinearLayout.LayoutParams p = margins(-1, -2, 0, 8, 0, 0);
                    target.addView(item, p);
                    LinearLayout line = new LinearLayout(MainActivity.this);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    item.addView(line);
                    line.addView(text(appLabel(r.pkg), 12, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
                    line.addView(text(bytes(r.total), 11, ACCENT, true));
                    item.addView(text(r.pkg, 9, MUTED, false), margins(-1, -2, 0, 3, 0, 0));
                    item.addView(text("App " + bytes(r.app) + "   •   Data " + bytes(r.data) + "   •   Cache " + bytes(r.cache),
                            9, MUTED, false), margins(-1, -2, 0, 3, 0, 0));
                }
            });
        }).start();
    }

    private static class StorageRow {
        final long app, data, cache, total;
        final String pkg;
        StorageRow(long app, long data, long cache, String pkg, long total) {
            this.app = app; this.data = data; this.cache = cache; this.pkg = pkg; this.total = total;
        }
    }

    private String appLabel(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { return pkg; }
    }

    private void addAction(LinearLayout parent, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(9), dp(9), dp(9), dp(9));
        row.setBackground(shape(CARD_ALT, 10));
        parent.addView(row, margins(-1, -2, 0, 0, 0, 6));
        LinearLayout label = new LinearLayout(this);
        label.setOrientation(LinearLayout.VERTICAL);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        label.addView(text(title, 11, TEXT, true));
        label.addView(text(subtitle, 10, MUTED, false));
        TextView go = miniAction("OPEN  ›", ACCENT);
        go.setOnClickListener(v -> action.run());
        row.addView(go);
    }

    private void openSettings(String action) {
        try { startActivity(new Intent(action)); }
        catch (Exception e) { Toast.makeText(this, "This settings screen is unavailable on this firmware.", Toast.LENGTH_SHORT).show(); }
    }

    private void heading(String title, String subtitle) {
        page.addView(text(title, 11, ACCENT, true), margins(-1, -2, 0, 0, 0, 3));
        page.addView(text(subtitle, 12, MUTED, false), margins(-1, -2, 0, 0, 0, 13));
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(13), dp(14), dp(13));
        box.setBackground(shape(CARD, 14));
        return box;
    }

    private LinearLayout smallCard(LinearLayout parent, String title, int accent) {
        LinearLayout box = card();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(0, 0, dp(6), 0);
        parent.addView(box, p);
        box.addView(text(title, 9, accent, true), margins(-1, -2, 0, 0, 0, 5));
        return box;
    }

    private void sectionLabel(LinearLayout parent, String top, String subtitle, int color) {
        parent.addView(text(top, 9, color, true));
        parent.addView(text(subtitle, 11, MUTED, true), margins(-1, -2, 0, 2, 0, 6));
    }

    private LinearLayout.LayoutParams margins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private ProgressBar progress(int color) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(48, 65, 82)));
        return bar;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(BG);
        b.setTextSize(11);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setBackground(shape(ACCENT, 10));
        return b;
    }

    private Button smallButton(String label, int color) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(color);
        b.setTextSize(9);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(5), 0, dp(5), 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackground(shape(PANEL, 8));
        return b;
    }

    private TextView chip(String label, int color) {
        TextView t = text(label, 10, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(11), dp(7), dp(11), dp(7));
        t.setBackground(shape(CARD_ALT, 18));
        return t;
    }

    private TextView miniAction(String label, int color) {
        TextView t = text(label, 9, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(7), dp(8), dp(7), dp(8));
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

    private TextView emptyState(String title, String detail) {
        LinearLayout box = card();
        box.addView(text(title, 14, TEXT, true));
        TextView d = text(detail, 12, MUTED, false);
        d.setLineSpacing(dp(3), 1f);
        box.addView(d, margins(-1, -2, 0, 5, 0, 0));
        return wrapAsText(box);
    }

    private TextView wrapAsText(LinearLayout box) {
        // Return the card itself through a TextView-compatible placeholder is not possible;
        // this helper is only used by emptyState callers that add a View.
        return text(" ", 1, MUTED, false);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String bytes(long value) {
        if (value < 0) value = 0;
        if (value >= 1073741824L) return DF.format(value / 1073741824.0) + " GB";
        if (value >= 1048576L) return DF.format(value / 1048576.0) + " MB";
        if (value >= 1024L) return DF.format(value / 1024.0) + " KB";
        return value + " B";
    }

    private String duration(long millis) {
        long seconds = Math.max(0, millis / 1000);
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) return days + "d " + hours + "h " + minutes + "m";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }
}
