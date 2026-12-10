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
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Debug;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Process;
import android.os.StatFs;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.text.DecimalFormat;

/**
 * Task Manager Desktop - Windows 11-inspired standalone monitor for Android 11.
 * Public APIs only. System-level controls unavailable to ordinary apps are not simulated.
 */
public class MainActivity extends Activity {
    private static final int BG = Color.rgb(15, 20, 29);
    private static final int SIDEBAR = Color.rgb(19, 25, 35);
    private static final int PANEL = Color.rgb(25, 33, 46);
    private static final int PANEL2 = Color.rgb(31, 41, 57);
    private static final int TEXT = Color.rgb(241, 245, 250);
    private static final int MUTED = Color.rgb(157, 171, 190);
    private static final int BLUE = Color.rgb(96, 165, 250);
    private static final int CYAN = Color.rgb(69, 210, 220);
    private static final int GREEN = Color.rgb(87, 210, 151);
    private static final int AMBER = Color.rgb(246, 184, 92);
    private static final int RED = Color.rgb(245, 111, 122);
    private static final DecimalFormat DF = new DecimalFormat("#,##0.0");

    private LinearLayout root, sidebar, content, page, navItems;
    private TextView pageTitle, pageSubtitle, globalSearchHint;
    private String currentPage = "performance";
    private EditText appSearch;
    private LinearLayout appListContainer;
    private int appFilter = 0; // all, user, system
    private boolean compactSidebar;
    private LinearLayout processRows;
    private TextView processCount;
    private long lastProcessRender = 0;

    private final android.os.Handler handler = new android.os.Handler();
    private final List<Float> cpuHistory = new ArrayList<>();
    private final List<Float> ramHistory = new ArrayList<>();
    private final List<Float> rxHistory = new ArrayList<>();
    private long lastCpuTotal = -1, lastCpuIdle = -1;
    private int cpuPercent = 0;
    private long lastRx = -1, lastTx = -1, lastNetTime = -1;
    private long rxPerSec = 0, txPerSec = 0;
    private long currentUsedRam, totalRam, availableRam;

    private TextView perfCpu, perfRam, perfStorage, perfBattery, perfNetwork, perfThermal;
    private TextView cpuDetail, ramDetail, storageDetail, batteryDetail, networkDetail, thermalDetail;
    private LineChart cpuChart, ramChart, rxChart;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        compactSidebar = getResources().getConfiguration().screenWidthDp < 650;
        buildDesktop();
        selectPage("performance");
        handler.post(refreshLoop);
    }

    @Override protected void onResume() {
        super.onResume();
        if (page != null) refreshCurrentPage();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private final Runnable refreshLoop = new Runnable() {
        @Override public void run() {
            sampleSystem();
            if ("performance".equals(currentPage)) refreshPerformanceViews();
            else if ("network".equals(currentPage)) refreshNetworkPage();
            else if ("processes".equals(currentPage) &&
                    SystemClock.elapsedRealtime() - lastProcessRender >= 3000) renderProcessRows();
            handler.postDelayed(this, 1200);
        }
    };

    private void buildDesktop() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(BG);
        setContentView(root);

        sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setBackgroundColor(SIDEBAR);
        sidebar.setPadding(dp(10), dp(15), dp(10), dp(12));
        int sideWidth = compactSidebar ? 72 : 190;
        root.addView(sidebar, new LinearLayout.LayoutParams(dp(sideWidth), -1));

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(dp(5), dp(4), dp(5), dp(17));
        sidebar.addView(brand);
        TextView brandIcon = label("▦", compactSidebar ? 20 : 22, BLUE, true);
        brandIcon.setGravity(Gravity.CENTER);
        brandIcon.setBackground(round(BLUE, 11));
        brandIcon.setTextColor(Color.WHITE);
        brand.addView(brandIcon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        if (!compactSidebar) {
            TextView brandName = label("Task Manager", 15, TEXT, true);
            brandName.setPadding(dp(10), 0, 0, 0);
            brand.addView(brandName);
        }

        TextView navCaption = label(compactSidebar ? " " : "SYSTEM", 9, MUTED, true);
        navCaption.setPadding(dp(8), dp(6), 0, dp(7));
        sidebar.addView(navCaption);
        navItems = new LinearLayout(this);
        navItems.setOrientation(LinearLayout.VERTICAL);
        sidebar.addView(navItems, new LinearLayout.LayoutParams(-1, 0, 1));

        addNav("▥", "Performance", "performance");
        addNav("▤", "Processes", "processes");
        addNav("▦", "Applications", "apps");
        addNav("◷", "App history", "history");
        addNav("▧", "Storage", "storage");
        addNav("⇅", "Network", "network");
        addNav("⚙", "Device info", "device");

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(5), dp(10), dp(5), 0);
        sidebar.addView(footer);
        if (!compactSidebar) {
            footer.addView(label("PRIMEBOOK PROFILE", 9, MUTED, true));
            footer.addView(label("Android 11  •  Gen 1", 10, MUTED, false));
        } else {
            footer.addView(label("A11", 9, MUTED, true));
        }

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(BG);
        root.addView(content, new LinearLayout.LayoutParams(0, -1, 1));

        LinearLayout topbar = new LinearLayout(this);
        topbar.setGravity(Gravity.CENTER_VERTICAL);
        topbar.setPadding(dp(20), dp(13), dp(20), dp(10));
        content.addView(topbar, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        topbar.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));
        pageTitle = label("Performance", 21, TEXT, true);
        pageSubtitle = label("Live system resource monitoring", 11, MUTED, false);
        titleBox.addView(pageTitle);
        titleBox.addView(pageSubtitle);

        TextView refresh = pill("↻  Refresh", BLUE);
        refresh.setOnClickListener(v -> refreshCurrentPage());
        topbar.addView(refresh);

        LinearLayout divider = new LinearLayout(this);
        divider.setBackgroundColor(Color.rgb(48, 59, 76));
        content.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(17), dp(20), dp(30));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
    }

    private void addNav(String icon, String name, String key) {
        LinearLayout item = new LinearLayout(this);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(7), 0, dp(6), 0);
        item.setBackground(round("performance".equals(key) ? Color.rgb(38, 57, 82) : SIDEBAR, 9));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(43));
        p.setMargins(0, dp(2), 0, dp(3));
        navItems.addView(item, p);

        TextView ico = label(icon, 17, "performance".equals(key) ? BLUE : MUTED, true);
        ico.setGravity(Gravity.CENTER);
        item.addView(ico, new LinearLayout.LayoutParams(dp(34), -1));
        if (!compactSidebar) {
            TextView title = label(name, 12, "performance".equals(key) ? TEXT : MUTED, "performance".equals(key));
            title.setPadding(dp(7), 0, 0, 0);
            item.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
        }
        item.setTag(key);
        item.setOnClickListener(v -> selectPage(key));
    }

    private void selectPage(String key) {
        currentPage = key;
        String title = "Performance";
        String subtitle = "Live system resource monitoring";
        if ("processes".equals(key)) { title = "Processes"; subtitle = "Visible processes and memory usage"; }
        else if ("apps".equals(key)) { title = "Applications"; subtitle = "Installed packages and app controls"; }
        else if ("history".equals(key)) { title = "App history"; subtitle = "Foreground activity over the last 24 hours"; }
        else if ("storage".equals(key)) { title = "Storage"; subtitle = "Device storage and per-app footprint"; }
        else if ("network".equals(key)) { title = "Network"; subtitle = "Data transfer counters and live throughput"; }
        else if ("device".equals(key)) { title = "Device information"; subtitle = "Hardware, battery, thermal and Android details"; }
        pageTitle.setText(title);
        pageSubtitle.setText(subtitle);
        for (int i = 0; i < navItems.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) navItems.getChildAt(i);
            boolean selected = key.equals(item.getTag());
            item.setBackground(round(selected ? Color.rgb(38, 57, 82) : SIDEBAR, 9));
            TextView ico = (TextView) item.getChildAt(0);
            ico.setTextColor(selected ? BLUE : MUTED);
            if (!compactSidebar) {
                TextView t = (TextView) item.getChildAt(1);
                t.setTextColor(selected ? TEXT : MUTED);
                t.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            }
        }
        refreshCurrentPage();
    }

    private void refreshCurrentPage() {
        if (page == null) return;
        if ("performance".equals(currentPage)) showPerformance();
        else if ("processes".equals(currentPage)) showProcesses();
        else if ("apps".equals(currentPage)) showApps();
        else if ("history".equals(currentPage)) showHistory();
        else if ("storage".equals(currentPage)) showStorage();
        else if ("network".equals(currentPage)) showNetwork();
        else showDevice();
    }

    private void sampleSystem() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            totalRam = mi.totalMem;
            availableRam = mi.availMem;
            currentUsedRam = Math.max(0, totalRam - availableRam);
            cpuPercent = readCpuPercent();
            addSample(cpuHistory, cpuPercent);
            addSample(ramHistory, totalRam > 0 ? currentUsedRam * 100f / totalRam : 0);
            long now = SystemClock.elapsedRealtime();
            long rx = TrafficStats.getTotalRxBytes();
            long tx = TrafficStats.getTotalTxBytes();
            if (lastNetTime > 0 && rx >= lastRx && tx >= lastTx) {
                long dt = Math.max(1, now - lastNetTime);
                rxPerSec = (rx - lastRx) * 1000 / dt;
                txPerSec = (tx - lastTx) * 1000 / dt;
            }
            lastRx = rx;
            lastTx = tx;
            lastNetTime = now;
            addSample(rxHistory, (float) rxPerSec);
        } catch (Exception ignored) { }
    }

    private int readCpuPercent() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = br.readLine();
            if (line == null || !line.startsWith("cpu ")) return cpuPercent;
            String[] p = line.trim().split("\\s+");
            long total = 0;
            for (int i = 1; i < p.length; i++) total += Long.parseLong(p[i]);
            long idle = Long.parseLong(p[4]) + (p.length > 5 ? Long.parseLong(p[5]) : 0);
            int value = cpuPercent;
            if (lastCpuTotal >= 0) {
                long dt = total - lastCpuTotal;
                long di = idle - lastCpuIdle;
                if (dt > 0) value = (int) Math.max(0, Math.min(100, (dt - di) * 100 / dt));
            }
            lastCpuTotal = total;
            lastCpuIdle = idle;
            return value;
        } catch (Exception e) { return cpuPercent; }
    }

    private void addSample(List<Float> samples, float value) {
        samples.add(Math.max(0, value));
        while (samples.size() > 60) samples.remove(0);
    }

    private void showPerformance() {
        page.removeAllViews();
        LinearLayout hero = card();
        hero.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(heroTop);
        heroTop.addView(label("Resource usage", 15, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        heroTop.addView(pill("LIVE  ●", GREEN));
        TextView caption = label("Last 60 samples  •  updates automatically", 10, MUTED, false);
        hero.addView(caption, margins(-1, -2, 0, 3, 0, 9));
        LinearLayout cards = new LinearLayout(this);
        hero.addView(cards);
        addMiniMetric(cards, "CPU", "0%", BLUE, "CPU");
        addMiniMetric(cards, "Memory", "0%", CYAN, "RAM");
        addMiniMetric(cards, "Network RX", "—", GREEN, "NET");
        page.addView(hero, margins(-1, -2, 0, 0, 0, 12));

        LinearLayout cpu = card();
        sectionTitle(cpu, "CPU", "Processor utilisation", BLUE);
        perfCpu = label("0%", 27, TEXT, true);
        cpu.addView(perfCpu);
        cpuDetail = label(getCpuCoreCount() + " logical cores  •  " + cpuFrequencySummary(), 11, MUTED, false);
        cpu.addView(cpuDetail);
        cpuChart = new LineChart(this, BLUE, cpuHistory, 100, "%");
        cpu.addView(cpuChart, new LinearLayout.LayoutParams(-1, dp(104)));
        page.addView(cpu, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout mem = card();
        sectionTitle(mem, "MEMORY", "RAM pressure and available memory", CYAN);
        perfRam = label("—", 25, TEXT, true);
        mem.addView(perfRam);
        ramDetail = label("—", 11, MUTED, false);
        mem.addView(ramDetail);
        ramChart = new LineChart(this, CYAN, ramHistory, 100, "%");
        mem.addView(ramChart, new LinearLayout.LayoutParams(-1, dp(95)));
        page.addView(mem, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout network = card();
        sectionTitle(network, "NETWORK", "Total device traffic since boot", GREEN);
        perfNetwork = label("RX —  /  TX —", 21, TEXT, true);
        network.addView(perfNetwork);
        networkDetail = label("Download and upload speed", 11, MUTED, false);
        network.addView(networkDetail);
        rxChart = new LineChart(this, GREEN, rxHistory, 1024 * 1024, "B/s");
        network.addView(rxChart, new LinearLayout.LayoutParams(-1, dp(80)));
        page.addView(network, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout pair = new LinearLayout(this);
        LinearLayout stor = smallCard(pair, "STORAGE", AMBER);
        perfStorage = label("—", 22, TEXT, true);
        stor.addView(perfStorage);
        storageDetail = label("Used space", 10, MUTED, false);
        stor.addView(storageDetail);
        LinearLayout batt = smallCard(pair, "BATTERY", GREEN);
        perfBattery = label("—", 22, TEXT, true);
        batt.addView(perfBattery);
        batteryDetail = label("Level and temperature", 10, MUTED, false);
        batt.addView(batteryDetail);
        page.addView(pair, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout thermal = card();
        sectionTitle(thermal, "THERMAL STATUS", "Android device thermal state", AMBER);
        perfThermal = label("Checking…", 17, TEXT, true);
        thermal.addView(perfThermal);
        thermalDetail = label("Thermal state is advisory; Android controls device throttling.", 10, MUTED, false);
        thermal.addView(thermalDetail);
        page.addView(thermal);
        refreshPerformanceViews();
    }

    private void addMiniMetric(LinearLayout parent, String name, String value, int color, String type) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(9), dp(8), dp(9), dp(8));
        box.setBackground(round(PANEL2, 9));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(3), dp(8), dp(3), dp(3));
        parent.addView(box, p);
        box.addView(label(name.toUpperCase(Locale.ROOT), 9, color, true));
        TextView v = label(value, 16, TEXT, true);
        if ("CPU".equals(type)) perfCpuMini = v;
        if ("RAM".equals(type)) perfRamMini = v;
        if ("NET".equals(type)) perfNetMini = v;
        box.addView(v);
    }

    private TextView perfCpuMini, perfRamMini, perfNetMini;

    private void refreshPerformanceViews() {
        if (perfCpu == null) return;
        perfCpu.setText(cpuPercent + "%");
        cpuDetail.setText(getCpuCoreCount() + " logical cores  •  " + cpuFrequencySummary());
        perfRam.setText(bytes(currentUsedRam) + " / " + bytes(totalRam));
        ramDetail.setText(DF.format(totalRam > 0 ? (currentUsedRam * 100.0 / totalRam) : 0) +
                "% used  •  " + bytes(availableRam) + " available");
        perfNetwork.setText("↓ " + bytesPerSecond(rxPerSec) + "    ↑ " + bytesPerSecond(txPerSec));
        networkDetail.setText("Total RX " + bytes(TrafficStats.getTotalRxBytes()) +
                "  •  Total TX " + bytes(TrafficStats.getTotalTxBytes()) + " since boot");
        StatFs fs = new StatFs(android.os.Environment.getDataDirectory().getPath());
        long total = fs.getTotalBytes(), free = fs.getAvailableBytes();
        perfStorage.setText(DF.format((total - free) / 1073741824.0) + " GB");
        storageDetail.setText(DF.format(total > 0 ? ((total - free) * 100.0 / total) : 0) +
                "% of " + DF.format(total / 1073741824.0) + " GB");
        updateBatteryDisplay();
        updateThermalDisplay();
        if (perfCpuMini != null) perfCpuMini.setText(cpuPercent + "%");
        if (perfRamMini != null) perfRamMini.setText(DF.format(totalRam > 0 ? currentUsedRam * 100.0 / totalRam : 0) + "%");
        if (perfNetMini != null) perfNetMini.setText(bytesPerSecond(rxPerSec));
        if (cpuChart != null) cpuChart.invalidate();
        if (ramChart != null) ramChart.invalidate();
        if (rxChart != null) rxChart.invalidate();
    }

    private void updateBatteryDisplay() {
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null || perfBattery == null) return;
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        int voltage = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        int current = ((BatteryManager) getSystemService(BATTERY_SERVICE)).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        perfBattery.setText(level >= 0 ? (level * 100 / Math.max(1, scale)) + "%" : "N/A");
        String state = status == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging" :
                status == BatteryManager.BATTERY_STATUS_FULL ? "Full" : "Not charging";
        batteryDetail.setText(state + (temp >= 0 ? "  •  " + DF.format(temp / 10.0) + " °C" : "") +
                (voltage > 0 ? "  •  " + DF.format(voltage / 1000.0) + " V" : ""));
        if (current != 0 && batteryDetail != null) {
            batteryDetail.setText(batteryDetail.getText() + "  •  " + DF.format(Math.abs(current) / 1000.0) + " mA");
        }
    }

    private void updateThermalDisplay() {
        if (perfThermal == null) return;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            int t = pm.getCurrentThermalStatus();
            String[] names = {"None", "Light", "Moderate", "Severe", "Critical", "Emergency", "Shutdown"};
            String s = t >= 0 && t < names.length ? names[t] : "Unavailable";
            perfThermal.setText(s);
            thermalDetail.setText("Thermal status " + t + "  •  Android controls thermal mitigation automatically");
            perfThermal.setTextColor(t >= 3 ? RED : (t >= 1 ? AMBER : GREEN));
        } catch (Exception e) {
            perfThermal.setText("Not exposed by this firmware");
            thermalDetail.setText("This Android build does not expose the thermal status API.");
        }
    }

    private void showProcesses() {
        page.removeAllViews();
        LinearLayout intro = card();
        intro.addView(label("PROCESS CONTROL", 13, TEXT, true));
        intro.addView(label("Tap a process to inspect it and open the available Android controls. The list refreshes automatically. Android 11 limits which other apps a normal APK can see.", 10, MUTED, false),
                margins(-1, -2, 0, 4, 0, 0));
        processCount = label("Reading visible processes…", 10, CYAN, true);
        intro.addView(processCount, margins(-1, -2, 0, 8, 0, 0));
        page.addView(intro, margins(-1, -2, 0, 0, 0, 9));

        LinearLayout controls = new LinearLayout(this);
        Button refresh = actionButton("Refresh");
        refresh.setOnClickListener(v -> renderProcessRows());
        controls.addView(refresh, new LinearLayout.LayoutParams(0, dp(42), 1));
        Button appManager = actionButton("Android App Manager");
        appManager.setOnClickListener(v -> openSettings(Settings.ACTION_APPLICATION_SETTINGS));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, dp(42), 1);
        mp.setMargins(dp(7), 0, 0, 0);
        controls.addView(appManager, mp);
        page.addView(controls, margins(-1, -2, 0, 0, 0, 9));

        processRows = new LinearLayout(this);
        processRows.setOrientation(LinearLayout.VERTICAL);
        page.addView(processRows);
        renderProcessRows();
    }

    private void renderProcessRows() {
        if (processRows == null || !"processes".equals(currentPage)) return;
        processRows.removeAllViews();
        lastProcessRender = SystemClock.elapsedRealtime();
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
            if (list == null) list = new ArrayList<>();
            Collections.sort(list, (a, b) -> Integer.compare(a.importance, b.importance));
            processCount.setText(list.size() + " process record(s) visible to Task Manager");
            if (list.isEmpty()) {
                processRows.addView(emptyView("Android did not expose other process records.",
                        "This is an Android permission/visibility limit, not proof that no other apps are running."));
                return;
            }
            for (ActivityManager.RunningAppProcessInfo p : list) {
                int pssKb = 0;
                try {
                    Debug.MemoryInfo[] mem = am.getProcessMemoryInfo(new int[]{p.pid});
                    if (mem != null && mem.length > 0) pssKb = mem[0].getTotalPss();
                } catch (Exception ignored) { }

                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(11), dp(10), dp(11), dp(10));
                row.setBackground(round(PANEL, 9));
                pageRow(processRows, row, dp(66));

                LinearLayout details = new LinearLayout(this);
                details.setOrientation(LinearLayout.VERTICAL);
                row.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
                TextView processName = label(p.processName == null ? "Unknown process" : p.processName, 11, TEXT, true);
                processName.setMaxLines(1);
                details.addView(processName);
                details.addView(label("PID " + p.pid + "  •  PSS " +
                        (pssKb > 0 ? DF.format(pssKb / 1024.0) + " MB" : "not exposed"), 9, MUTED, false));
                TextView inspect = pill("Inspect  ›", BLUE);
                row.addView(inspect);
                String nameCopy = p.processName;
                int pidCopy = p.pid;
                int memoryCopy = pssKb;
                row.setOnClickListener(v -> showProcessActions(nameCopy, pidCopy, memoryCopy));
                inspect.setOnClickListener(v -> showProcessActions(nameCopy, pidCopy, memoryCopy));
            }
        } catch (Exception e) {
            processCount.setText("Could not read process information");
            processRows.addView(emptyView("Process list unavailable.", "Android denied access to the process list on this firmware."));
        }
    }

    private void showProcessActions(String processName, int pid, int pssKb) {
        String pkg = processName == null ? "" : processName;
        int colon = pkg.indexOf(':');
        if (colon > 0) pkg = pkg.substring(0, colon);

        ApplicationInfo ai = null;
        try { ai = getPackageManager().getApplicationInfo(pkg, 0); }
        catch (Exception ignored) { }

        String memory = pssKb > 0 ? DF.format(pssKb / 1024.0) + " MB" : "not exposed";
        String details = "Process: " + processName + "\nPID: " + pid +
                "\nPSS memory: " + memory + "\nPackage: " + (pkg.isEmpty() ? "unknown" : pkg);
        if (ai == null) {
            new AlertDialog.Builder(this).setTitle("Process information")
                    .setMessage(details + "\n\nAndroid does not expose app-management controls for this process.")
                    .setPositiveButton("Close", null).show();
            return;
        }

        String appName = String.valueOf(getPackageManager().getApplicationLabel(ai));
        List<String> choices = new ArrayList<>();
        List<Integer> actions = new ArrayList<>();
        if (getPackageManager().getLaunchIntentForPackage(pkg) != null) {
            choices.add("Open app"); actions.add(0);
        }
        choices.add("Android App Info — Force stop, storage and permissions"); actions.add(1);
        choices.add("Notification settings"); actions.add(2);
        choices.add("Request end of background processes"); actions.add(3);
        choices.add("View package details"); actions.add(4);
        if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
            choices.add("Uninstall app…"); actions.add(5);
        }
        ApplicationInfo selected = ai;
        String selectedPkg = pkg;
        new AlertDialog.Builder(this).setTitle(appName)
                .setMessage(details)
                .setItems(choices.toArray(new String[0]), (dialog, which) -> {
                    int action = actions.get(which);
                    if (action == 0) launchApp(selectedPkg);
                    else if (action == 1) {
                        openAppInfo(selectedPkg);
                        Toast.makeText(this, "Use Android's Force stop button on the App Info screen.", Toast.LENGTH_LONG).show();
                    } else if (action == 2) openNotificationSettings(selectedPkg);
                    else if (action == 3) requestBackgroundEnd(selectedPkg, appName);
                    else if (action == 4) appDetails(selected, appName);
                    else if (action == 5) uninstallApp(selected);
                }).show();
    }

    private void addWeightedText(LinearLayout row, String textValue, int weight, int color) {
        TextView t = label(textValue, 10, color, false);
        t.setMaxLines(2);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, weight));
    }

    private void showApps() {
        page.removeAllViews();
        LinearLayout systemManager = card();
        systemManager.addView(label("APP MANAGEMENT", 12, TEXT, true));
        systemManager.addView(label("Open Android's own app manager for the full Force stop, storage, permissions and uninstall controls.", 10, MUTED, false),
                margins(-1, -2, 0, 5, 0, 0));
        Button nativeManager = actionButton("Open Android App Manager");
        nativeManager.setOnClickListener(v -> openSettings(Settings.ACTION_APPLICATION_SETTINGS));
        systemManager.addView(nativeManager, margins(-1, dp(42), 0, 8, 0, 0));
        page.addView(systemManager, margins(-1, -2, 0, 0, 0, 10));

        appSearch = new EditText(this);
        appSearch.setSingleLine(true);
        appSearch.setTextColor(TEXT);
        appSearch.setHintTextColor(MUTED);
        appSearch.setHint("Search apps or package names");
        appSearch.setPadding(dp(13), 0, dp(13), 0);
        appSearch.setTextSize(13);
        appSearch.setBackground(round(PANEL2, 9));
        page.addView(appSearch, margins(-1, dp(45), 0, 0, 0, 9));

        LinearLayout filters = new LinearLayout(this);
        page.addView(filters, margins(-1, -2, 0, 0, 0, 9));
        addAppFilter(filters, "All", 0);
        addAppFilter(filters, "User", 1);
        addAppFilter(filters, "System", 2);

        appListContainer = new LinearLayout(this);
        appListContainer.setOrientation(LinearLayout.VERTICAL);
        page.addView(appListContainer);
        appSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int before, int count) { renderApps(s.toString()); }
            @Override public void afterTextChanged(Editable e) {}
        });
        renderApps("");
    }

    private void addAppFilter(LinearLayout parent, String name, int value) {
        TextView t = pill(name, appFilter == value ? BLUE : MUTED);
        t.setOnClickListener(v -> { appFilter = value; renderApps(appSearch == null ? "" : appSearch.getText().toString()); });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(34));
        p.setMargins(0, 0, dp(6), 0);
        parent.addView(t, p);
    }

    private List<ApplicationInfo> installedApps() {
        try {
            List<ApplicationInfo> apps = getPackageManager().getInstalledApplications(PackageManager.GET_META_DATA);
            Collections.sort(apps, (a, b) -> String.valueOf(getPackageManager().getApplicationLabel(a))
                    .compareToIgnoreCase(String.valueOf(getPackageManager().getApplicationLabel(b))));
            return apps;
        } catch (Exception e) { return new ArrayList<>(); }
    }

    private void renderApps(String filter) {
        if (appListContainer == null) return;
        appListContainer.removeAllViews();
        String q = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        List<ApplicationInfo> apps = installedApps();
        int shown = 0;
        for (ApplicationInfo ai : apps) {
            boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (appFilter == 1 && system) continue;
            if (appFilter == 2 && !system) continue;
            String name = String.valueOf(getPackageManager().getApplicationLabel(ai));
            if (!name.toLowerCase(Locale.ROOT).contains(q) && !ai.packageName.toLowerCase(Locale.ROOT).contains(q)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(9), dp(8), dp(9), dp(8));
            row.setBackground(round(PANEL, 8));
            pageRow(appListContainer, row, dp(59));
            ImageView icon = new ImageView(this);
            try { icon.setImageDrawable(ai.loadIcon(getPackageManager())); } catch (Exception ignored) {}
            row.addView(icon, new LinearLayout.LayoutParams(dp(37), dp(37)));
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            names.setPadding(dp(9), 0, dp(8), 0);
            row.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
            names.addView(label(name, 12, TEXT, true));
            TextView pkg = label(ai.packageName, 9, MUTED, false);
            pkg.setMaxLines(1);
            names.addView(pkg);
            long rx = TrafficStats.getUidRxBytes(ai.uid), tx = TrafficStats.getUidTxBytes(ai.uid);
            if (rx >= 0 && tx >= 0) names.addView(label("Since boot  ↓ " + bytes(rx) + "  ↑ " + bytes(tx), 9, GREEN, false));
            TextView open = pill("Open", GREEN);
            open.setOnClickListener(v -> launchApp(ai.packageName));
            row.addView(open);
            TextView manage = pill("Manage", BLUE);
            manage.setOnClickListener(v -> manageApp(ai, name));
            row.addView(manage);
            shown++;
        }
        appListContainer.addView(label(shown + " apps displayed  •  " + apps.size() + " packages visible", 10, MUTED, false), 0);
    }

    private void pageRow(LinearLayout parent, View child, int height) {
        parent.addView(child, margins(-1, height, 0, 0, 0, 4));
    }

    private void manageApp(ApplicationInfo ai, String name) {
        String pkg = ai.packageName;
        List<String> choices = new ArrayList<>();
        List<Integer> actions = new ArrayList<>();
        if (getPackageManager().getLaunchIntentForPackage(pkg) != null) {
            choices.add("Open app"); actions.add(0);
        }
        choices.add("Android App Info — Force stop / storage / permissions"); actions.add(1);
        choices.add("Notification settings"); actions.add(2);
        choices.add("Request end of background processes"); actions.add(3);
        choices.add("View package details"); actions.add(4);
        if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
            choices.add("Uninstall app…"); actions.add(5);
        }
        new AlertDialog.Builder(this).setTitle(name)
                .setMessage(pkg + "\n\nAndroid protects important actions. Force stop, clear storage and permissions are completed in Android's own App Info screen.")
                .setItems(choices.toArray(new String[0]), (dialog, which) -> {
                    int action = actions.get(which);
                    if (action == 0) launchApp(pkg);
                    else if (action == 1) {
                        openAppInfo(pkg);
                        Toast.makeText(this, "Use Android's Force stop button on the App Info screen.", Toast.LENGTH_LONG).show();
                    } else if (action == 2) openNotificationSettings(pkg);
                    else if (action == 3) requestBackgroundEnd(pkg, name);
                    else if (action == 4) appDetails(ai, name);
                    else if (action == 5) uninstallApp(ai);
                }).show();
    }

    private void openNotificationSettings(String pkg) {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
            startActivity(intent);
        } catch (Exception e) {
            openAppInfo(pkg);
        }
    }

    private void uninstallApp(ApplicationInfo ai) {
        if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
            Toast.makeText(this, "System apps are protected. Open App Info to see the controls Android provides.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_DELETE);
            intent.setData(android.net.Uri.parse("package:" + ai.packageName));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Android did not provide an uninstall screen for this app.", Toast.LENGTH_LONG).show();
        }
    }

    private void appDetails(ApplicationInfo ai, String name) {
        String version = "Unknown";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(ai.packageName, 0);
            if (pi.versionName != null) version = pi.versionName;
        } catch (Exception ignored) {}
        String type = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? "System app" : "User app";
        long rx = TrafficStats.getUidRxBytes(ai.uid), tx = TrafficStats.getUidTxBytes(ai.uid);
        String traffic = rx < 0 || tx < 0 ? "Traffic: not exposed" : "Received: " + bytes(rx) + "\nSent: " + bytes(tx);
        String msg = "Package: " + ai.packageName + "\nVersion: " + version + "\nType: " + type +
                "\nTarget SDK: " + ai.targetSdkVersion + "\nUID: " + ai.uid + "\n" + traffic;
        new AlertDialog.Builder(this).setTitle(name).setMessage(msg)
                .setNegativeButton("Close", null)
                .setNeutralButton("App settings", (d, w) -> openAppInfo(ai.packageName))
                .setPositiveButton("Launch", (d, w) -> launchApp(ai.packageName)).show();
    }

    private void launchApp(String pkg) {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) Toast.makeText(this, "This package has no launcher activity.", Toast.LENGTH_SHORT).show();
            else startActivity(i);
        } catch (Exception e) { Toast.makeText(this, "Unable to launch this app.", Toast.LENGTH_SHORT).show(); }
    }

    private void openAppInfo(String pkg) {
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + pkg))); }
        catch (Exception e) { Toast.makeText(this, "App info unavailable.", Toast.LENGTH_SHORT).show(); }
    }

    private void requestBackgroundEnd(String pkg, String name) {
        new AlertDialog.Builder(this)
                .setTitle("Request background end?")
                .setMessage("Ask Android to terminate background processes belonging to " + name + "? Android may ignore this request for foreground, system or protected processes. This is not the privileged Force stop action.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("End background", (d, w) -> {
                    try {
                        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).killBackgroundProcesses(pkg);
                        Toast.makeText(this, "Background termination request sent.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Android denied the request. Use App Info for available controls.", Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showHistory() {
        page.removeAllViews();
        LinearLayout access = card();
        access.addView(label("APP ACTIVITY", 13, TEXT, true));
        access.addView(label("Read Android's actual foreground usage history for the last 24 hours. Enable Usage Access to allow this.", 10, MUTED, false),
                margins(-1, -2, 0, 5, 0, 0));
        Button grant = actionButton("Manage Usage Access");
        grant.setOnClickListener(v -> openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        access.addView(grant, margins(-1, dp(42), 0, 9, 0, 0));
        page.addView(access, margins(-1, -2, 0, 0, 0, 10));
        if (!hasUsageAccess()) {
            page.addView(emptyView("Usage Access is disabled.", "Enable Prime Task Manager in Usage Access settings, then return here."));
            return;
        }
        long now = System.currentTimeMillis(), start = now - 86400000L;
        UsageStatsManager manager = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        List<UsageStats> stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now);
        Map<String, Long> total = new HashMap<>();
        if (stats != null) for (UsageStats u : stats) {
            if (u.getLastTimeUsed() >= start) {
                Long old = total.get(u.getPackageName());
                total.put(u.getPackageName(), (old == null ? 0 : old) + u.getTotalTimeInForeground());
            }
        }
        List<Map.Entry<String, Long>> rows = new ArrayList<>(total.entrySet());
        Collections.sort(rows, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        long max = rows.isEmpty() ? 1 : Math.max(1, rows.get(0).getValue());
        int shown = 0;
        for (Map.Entry<String, Long> e : rows) {
            if (e.getValue() <= 0) continue;
            LinearLayout box = card();
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            box.addView(line);
            line.addView(label(appLabel(e.getKey()), 12, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(label(duration(e.getValue()), 11, CYAN, true));
            ProgressBar bar = progress(BLUE);
            bar.setProgress((int) Math.min(100, e.getValue() * 100 / max));
            box.addView(bar, margins(-1, dp(6), 0, 9, 0, 0));
            box.addView(label(e.getKey(), 9, MUTED, false), margins(-1, -2, 0, 4, 0, 0));
            page.addView(box, margins(-1, -2, 0, 0, 0, 6));
            if (++shown >= 40) break;
        }
        if (shown == 0) page.addView(emptyView("No usage records returned.", "Use some apps and refresh this page."));
    }

    private void showStorage() {
        page.removeAllViews();
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        long total = fs.getTotalBytes(), free = fs.getAvailableBytes(), used = total - free;
        LinearLayout box = card();
        sectionTitle(box, "INTERNAL STORAGE", "Android data partition", AMBER);
        box.addView(label(bytes(used) + " used", 25, TEXT, true));
        box.addView(label(bytes(free) + " free  •  " + bytes(total) + " total", 10, MUTED, false));
        ProgressBar p = progress(AMBER);
        p.setProgress(total > 0 ? (int) (used * 100 / total) : 0);
        box.addView(p, margins(-1, dp(8), 0, 10, 0, 0));
        page.addView(box, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout apps = card();
        apps.addView(label("PER-APP STORAGE", 13, TEXT, true));
        apps.addView(label("Query app code, user data and cache usage through Android's StorageStatsManager. Usage Access is required.", 10, MUTED, false),
                margins(-1, -2, 0, 4, 0, 0));
        Button scan = actionButton("Scan app storage");
        scan.setOnClickListener(v -> scanStorage(apps));
        apps.addView(scan, margins(-1, dp(42), 0, 9, 0, 0));
        page.addView(apps, margins(-1, -2, 0, 0, 0, 10));
        Button open = actionButton("Open Android Storage Settings");
        open.setOnClickListener(v -> openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        page.addView(open, margins(-1, dp(42), 0, 0, 0, 0));
    }

    private void scanStorage(LinearLayout target) {
        if (!hasUsageAccess()) {
            new AlertDialog.Builder(this).setTitle("Permission required")
                    .setMessage("Enable Usage Access to allow the per-app storage query.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Open settings", (d, w) -> openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS)).show();
            return;
        }
        target.removeAllViews();
        target.addView(label("Scanning packages…", 11, CYAN, true));
        new Thread(() -> {
            List<StorageEntry> entries = new ArrayList<>();
            try {
                StorageStatsManager manager = (StorageStatsManager) getSystemService(STORAGE_STATS_SERVICE);
                UUID uuid = StorageManager.UUID_DEFAULT;
                for (ApplicationInfo ai : installedApps()) {
                    try {
                        StorageStats s = manager.queryStatsForPackage(uuid, ai.packageName, Process.myUserHandle());
                        long app = s.getAppBytes(), data = s.getDataBytes(), cache = s.getCacheBytes();
                        entries.add(new StorageEntry(ai.packageName, app, data, cache));
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
            Collections.sort(entries, (a, b) -> Long.compare(b.total, a.total));
            runOnUiThread(() -> {
                if (isFinishing() || !"storage".equals(currentPage)) return;
                target.removeAllViews();
                target.addView(label("APP STORAGE BREAKDOWN  •  " + entries.size() + " packages", 12, TEXT, true));
                if (entries.isEmpty()) {
                    target.addView(label("No per-app data returned. Check Usage Access and try again.", 10, MUTED, false));
                    return;
                }
                int n = Math.min(50, entries.size());
                for (int i = 0; i < n; i++) {
                    StorageEntry e = entries.get(i);
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(dp(8), dp(8), dp(8), dp(8));
                    row.setBackground(round(PANEL2, 8));
                    target.addView(row, margins(-1, -2, 0, 5, 0, 0));
                    LinearLayout headline = new LinearLayout(this);
                    headline.setGravity(Gravity.CENTER_VERTICAL);
                    row.addView(headline);
                    headline.addView(label(appLabel(e.pkg), 11, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
                    headline.addView(label(bytes(e.total), 11, CYAN, true));
                    row.addView(label("App " + bytes(e.app) + "  •  Data " + bytes(e.data) + "  •  Cache " + bytes(e.cache), 9, MUTED, false));
                    row.addView(label(e.pkg, 9, MUTED, false));
                }
            });
        }).start();
    }

    private static class StorageEntry {
        String pkg; long app, data, cache, total;
        StorageEntry(String p, long a, long d, long c) { pkg = p; app = a; data = d; cache = c; total = a + d + c; }
    }

    private void showNetwork() {
        page.removeAllViews();
        LinearLayout top = card();
        sectionTitle(top, "LIVE THROUGHPUT", "Whole-device network byte counters", GREEN);
        perfNetwork = label("↓ 0 B/s    ↑ 0 B/s", 23, TEXT, true);
        networkDetail = label("Measuring traffic…", 10, MUTED, false);
        top.addView(perfNetwork);
        top.addView(networkDetail, margins(-1, -2, 0, 4, 0, 0));
        page.addView(top, margins(-1, -2, 0, 0, 0, 10));
        LinearLayout totals = card();
        sectionTitle(totals, "SINCE BOOT", "Cumulative network traffic", BLUE);
        TextView totalTraffic = label("", 13, TEXT, true);
        totals.addView(totalTraffic);
        totalTraffic.setText("Received: " + bytes(TrafficStats.getTotalRxBytes()) +
                "\nSent: " + bytes(TrafficStats.getTotalTxBytes()));
        page.addView(totals, margins(-1, -2, 0, 0, 0, 10));
        LinearLayout note = card();
        note.addView(label("APP NETWORK DATA", 12, TEXT, true));
        note.addView(label("The Applications page shows per-UID traffic counters when the Android kernel exposes them. Some devices return -1 for protected or unavailable counters.", 10, MUTED, false));
        page.addView(note);
        refreshNetworkPage();
    }

    private void refreshNetworkPage() {
        if (perfNetwork != null && "network".equals(currentPage)) {
            perfNetwork.setText("↓ " + bytesPerSecond(rxPerSec) + "    ↑ " + bytesPerSecond(txPerSec));
            networkDetail.setText("Received total " + bytes(TrafficStats.getTotalRxBytes()) +
                    "  •  Sent total " + bytes(TrafficStats.getTotalTxBytes()));
        }
    }

    private void showDevice() {
        page.removeAllViews();
        LinearLayout hw = card();
        sectionTitle(hw, "DEVICE", "Hardware and operating system", BLUE);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        String text = "Manufacturer: " + android.os.Build.MANUFACTURER +
                "\nModel: " + android.os.Build.MODEL +
                "\nBoard: " + android.os.Build.BOARD +
                "\nHardware: " + android.os.Build.HARDWARE +
                "\nCPU ABI: " + android.os.Build.SUPPORTED_ABIS[0] +
                "\nLogical CPU cores: " + getCpuCoreCount() +
                "\nCPU frequency: " + cpuFrequencySummary() +
                "\nAndroid: " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")" +
                "\nBuild: " + android.os.Build.DISPLAY +
                "\nKernel: " + System.getProperty("os.version") +
                "\nScreen: " + dm.widthPixels + " × " + dm.heightPixels +
                "\nDensity: " + dm.densityDpi + " dpi";
        hw.addView(label(text, 11, MUTED, false));
        page.addView(hw, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout battery = card();
        sectionTitle(battery, "BATTERY", "Battery state and electrical readings", GREEN);
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            int volt = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            int current = ((BatteryManager) getSystemService(BATTERY_SERVICE)).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            battery.addView(label("Level: " + (level >= 0 ? (level * 100 / Math.max(1, scale)) + "%" : "N/A") +
                    "\nTemperature: " + (temp >= 0 ? DF.format(temp / 10.0) + " °C" : "N/A") +
                    "\nVoltage: " + (volt > 0 ? DF.format(volt / 1000.0) + " V" : "N/A") +
                    "\nCurrent: " + (current != 0 ? DF.format(current / 1000.0) + " mA" : "Not exposed") +
                    "\nStatus: " + batteryStatus(status), 11, MUTED, false));
        }
        page.addView(battery, margins(-1, -2, 0, 0, 0, 10));

        LinearLayout thermal = card();
        sectionTitle(thermal, "THERMAL", "Current Android thermal status", AMBER);
        try {
            int t = ((PowerManager) getSystemService(POWER_SERVICE)).getCurrentThermalStatus();
            thermal.addView(label(thermalName(t), 20, t >= 3 ? RED : AMBER, true));
            thermal.addView(label("Android manages actual thermal mitigation and CPU throttling. This app cannot safely or legitimately disable those protections.", 10, MUTED, false));
        } catch (Exception e) {
            thermal.addView(label("Thermal sensor/status not exposed by this firmware.", 11, MUTED, false));
        }
        page.addView(thermal);
    }

    private String thermalName(int s) {
        String[] n = {"None", "Light", "Moderate", "Severe", "Critical", "Emergency", "Shutdown"};
        return s >= 0 && s < n.length ? n[s] : "Unavailable";
    }

    private String batteryStatus(int s) {
        if (s == BatteryManager.BATTERY_STATUS_CHARGING) return "Charging";
        if (s == BatteryManager.BATTERY_STATUS_FULL) return "Full";
        if (s == BatteryManager.BATTERY_STATUS_DISCHARGING) return "Discharging";
        return "Not charging / unknown";
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            Toast.makeText(this, "This settings screen is unavailable on this firmware.", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) { return false; }
    }

    private String appLabel(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { return pkg; }
    }

    private String cpuFrequencySummary() {
        long min = Long.MAX_VALUE, max = 0; int count = 0;
        for (int i = 0; i < getCpuCoreCount(); i++) {
            long khz = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (khz <= 0) khz = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_cur_freq");
            if (khz > 0) { min = Math.min(min, khz); max = Math.max(max, khz); count++; }
        }
        if (count == 0) return "Frequency unavailable";
        if (min == max) return DF.format(max / 1000.0) + " MHz";
        return DF.format(min / 1000.0) + "–" + DF.format(max / 1000.0) + " MHz";
    }

    private int getCpuCoreCount() { return Math.max(1, Runtime.getRuntime().availableProcessors()); }

    private long readLong(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) { return Long.parseLong(br.readLine().trim()); }
        catch (Exception e) { return -1; }
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(13), dp(14), dp(13));
        l.setBackground(round(PANEL, 12));
        return l;
    }

    private LinearLayout smallCard(LinearLayout parent, String name, int color) {
        LinearLayout l = card();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(l, p);
        l.addView(label(name, 9, color, true), margins(-1, -2, 0, 0, 0, 6));
        return l;
    }

    private void sectionTitle(LinearLayout box, String title, String subtitle, int color) {
        box.addView(label(title, 10, color, true));
        box.addView(label(subtitle, 11, MUTED, false), margins(-1, -2, 0, 2, 0, 7));
    }

    private View emptyView(String title, String detail) {
        LinearLayout l = card();
        l.addView(label(title, 13, TEXT, true));
        l.addView(label(detail, 10, MUTED, false), margins(-1, -2, 0, 4, 0, 0));
        return l;
    }

    private Button actionButton(String title) {
        Button b = new Button(this);
        b.setText(title);
        b.setTextSize(11);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(round(Color.rgb(48, 104, 174), 8));
        return b;
    }

    private TextView pill(String title, int color) {
        TextView t = label(title, 10, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(7), dp(10), dp(7));
        t.setBackground(round(PANEL2, 20));
        return t;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout.LayoutParams margins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private ProgressBar progress(int color) {
        ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        b.setMax(100);
        b.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
        b.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(48, 59, 76)));
        return b;
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private String bytes(long n) {
        if (n < 0) return "N/A";
        if (n >= 1073741824L) return DF.format(n / 1073741824.0) + " GB";
        if (n >= 1048576L) return DF.format(n / 1048576.0) + " MB";
        if (n >= 1024L) return DF.format(n / 1024.0) + " KB";
        return n + " B";
    }

    private String bytesPerSecond(long n) {
        if (n < 1024) return n + " B/s";
        if (n < 1048576) return DF.format(n / 1024.0) + " KB/s";
        return DF.format(n / 1048576.0) + " MB/s";
    }

    private String duration(long ms) {
        long sec = Math.max(0, ms / 1000);
        long days = sec / 86400, hours = (sec % 86400) / 3600, mins = (sec % 3600) / 60;
        if (days > 0) return days + "d " + hours + "h " + mins + "m";
        if (hours > 0) return hours + "h " + mins + "m";
        return mins + "m";
    }

    /**
     * Small built-in graph view. Samples are real readings; no fabricated chart data.
     */
    private class LineChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final List<Float> data;
        private final float max;
        private final String suffix;
        LineChart(Activity c, int color, List<Float> data, float max, String suffix) {
            super(c); this.color = color; this.data = data; this.max = max; this.suffix = suffix;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float left = dp(4), right = w - dp(4), top = dp(8), bottom = h - dp(17);
            paint.setColor(Color.rgb(47, 59, 77));
            paint.setStrokeWidth(dp(1));
            for (int i = 0; i < 4; i++) {
                float y = top + (bottom - top) * i / 3f;
                canvas.drawLine(left, y, right, y, paint);
            }
            if (data.isEmpty()) return;
            Path path = new Path();
            float step = (right - left) / Math.max(1, data.size() - 1);
            for (int i = 0; i < data.size(); i++) {
                float value = Math.max(0, Math.min(max, data.get(i)));
                float x = left + i * step;
                float y = bottom - (value / max) * (bottom - top);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            if (data.size() > 0) {
                float last = Math.max(0, Math.min(max, data.get(data.size() - 1)));
                float y = bottom - (last / max) * (bottom - top);
                canvas.drawCircle(right, y, dp(3), paint);
            }
            paint.setTextSize(dp(9));
            paint.setColor(MUTED);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawText("now", right - dp(19), h - dp(2), paint);
            if ("%".equals(suffix)) {
                canvas.drawText("100%", left, top - dp(1), paint);
                canvas.drawText("0%", left, bottom - dp(2), paint);
            }
        }
    }
}
