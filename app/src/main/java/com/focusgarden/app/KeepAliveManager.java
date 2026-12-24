package com.focusgarden.app;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.util.AtomicFile;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class KeepAliveManager {
    static final int TOTAL_CORE_PERMS = 5;

    record StatusSnapshot(boolean usageOk, boolean overlayOk, boolean notifOk, boolean accOk,
                          boolean batteryOk, boolean wallpaperOk, boolean adminOk,
                          boolean accessibilityConnected) {
        boolean monitoring() { return accOk && accessibilityConnected; }

        String guardLabel() {
            if (!accOk) return "未开启应用监测";
            if (!accessibilityConnected) return "监测服务已断开";
            int missing = TOTAL_CORE_PERMS - coreReady();
            return missing == 0 ? "守护正常" : missing + " 项权限待开启";
        }

        int coreReady() {
            return (usageOk ? 1 : 0) + (overlayOk ? 1 : 0) + (notifOk ? 1 : 0)
                    + (monitoring() ? 1 : 0) + (batteryOk ? 1 : 0);
        }
    }

    private static final ExecutorService STATUS_IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile StatusSnapshot cached;

    private static final String[][] AUTOSTART_TARGETS = {
            {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
            {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
            {"com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
            {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
            {"com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
            {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
            {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
            {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
            {"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"},
            {"com.meizu.safe", "com.meizu.safe.SecurityMainActivity"},
            {"com.asus.mobilemanager", "com.asus.mobilemanager.entry.FunctionActivity"}
    };

    private KeepAliveManager() {}

    static boolean hasUsageStatsPermission(Context context) {
        AppOpsManager ops = context.getSystemService(AppOpsManager.class);
        if (ops == null) return false;
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    static void openUsageStatsSettings(Activity activity) {
        if (!allowGuardSettings(activity, RuleLock.Item.USAGE_ACCESS, hasUsageStatsPermission(activity))) return;
        openPackageSetting(activity, Settings.ACTION_USAGE_ACCESS_SETTINGS);
    }

    static boolean hasOverlayPermission(Context context) {
        return Settings.canDrawOverlays(context);
    }

    static void openOverlaySettings(Activity activity) {
        if (!allowGuardSettings(activity, RuleLock.Item.OVERLAY_PERMISSION, hasOverlayPermission(activity))) return;
        openPackageSetting(activity, Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
    }

    static boolean hasNotificationPermission(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        boolean enabled = nm != null && nm.areNotificationsEnabled();
        if (Build.VERSION.SDK_INT >= 33) {
            return enabled && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return enabled;
    }

    static void openNotificationSettings(Activity activity) {
        if (!allowGuardSettings(activity, RuleLock.Item.NOTIFICATION_PERMISSION, hasNotificationPermission(activity))) return;
        if (Build.VERSION.SDK_INT >= 33
                && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12);
            return;
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
        } catch (Exception e) {
            openAppDetails(activity);
        }
    }

    static boolean hasAccessibilityPermission(Context context) {
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        if (manager == null) return false;
        for (var service : manager.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            var info = service.getResolveInfo().serviceInfo;
            if (info.packageName.equals(context.getPackageName())
                    && info.name.equals(FocusService.class.getName())) {
                return true;
            }
        }
        return false;
    }

    static boolean hasIndulgentLockPermissions(Context context) {
        return FocusService.isConnected()
                && hasAccessibilityPermission(context)
                && hasUsageStatsPermission(context)
                && isDeviceAdminActive(context);
    }

    static boolean isIgnoringBatteryOptimizations(Context context) {
        PowerManager pm = context.getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    static void requestIgnoreBatteryOptimizations(Activity activity) {
        if (!allowGuardSettings(activity, RuleLock.Item.BATTERY_EXEMPTION, isIgnoringBatteryOptimizations(activity))) return;
        try {
            activity.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + activity.getPackageName())));
        } catch (Exception e) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                openAppDetails(activity);
            }
        }
    }

    static File wallpaperFile(Context context) {
        return new File(FocusStore.imageDirectory(context), "keepalive_wallpaper.jpg");
    }

    static boolean isLiveWallpaperActive(Context context) {
        WallpaperManager wm = WallpaperManager.getInstance(context);
        WallpaperInfo info = wm != null ? wm.getWallpaperInfo() : null;
        return info != null
                && context.getPackageName().equals(info.getPackageName())
                && KeepAliveWallpaperService.class.getName().equals(info.getServiceName());
    }

    static boolean allowGuardSettings(Activity activity, RuleLock.Item item, boolean enabled) {
        FocusState state = FocusStore.get(activity).state;
        return RuleLockUi.allowChange(activity, state, item,
                state.canOpenGuardSettings(item, enabled, System.currentTimeMillis()));
    }

    static boolean saveWallpaperUri(Context context, Uri uri) {
        if (uri == null) return false;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;

            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > 1920) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                bmp = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bmp == null) return false;

            AtomicFile out = new AtomicFile(wallpaperFile(context));
            FileOutputStream fos = null;
            try {
                fos = out.startWrite();
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)) return false;
                out.finishWrite(fos);
                fos = null;
            } finally {
                if (fos != null) out.failWrite(fos);
                bmp.recycle();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void openLiveWallpaperChooser(Activity activity) {
        try {
            Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            intent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    new ComponentName(activity, KeepAliveWallpaperService.class));
            activity.startActivity(intent);
        } catch (Exception e) {
            try {
                activity.startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
            } catch (Exception ex) {
                Toast.makeText(activity, "当前设备不支持直接跳转动态壁纸选择器", Toast.LENGTH_SHORT).show();
            }
        }
    }

    static boolean isDeviceAdminActive(Context context) {
        DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(new ComponentName(context, FocusDeviceAdmin.class));
    }

    static void requestDeviceAdmin(Activity activity) {
        try {
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    new ComponentName(activity, FocusDeviceAdmin.class));
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    activity.getString(R.string.admin_description));
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "当前设备不支持激活设备管理器", Toast.LENGTH_SHORT).show();
        }
    }

    static void removeDeviceAdmin(Context context) {
        if (!FocusStore.get(context).state.canDisableDeviceAdmin(System.currentTimeMillis())) return;
        DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);
        if (dpm != null && isDeviceAdminActive(context)) {
            dpm.removeActiveAdmin(new ComponentName(context, FocusDeviceAdmin.class));
        }
    }

    static void applyExcludeFromRecents(Activity activity, boolean exclude) {
        try {
            ActivityManager am = activity.getSystemService(ActivityManager.class);
            if (am == null) return;
            for (ActivityManager.AppTask task : am.getAppTasks()) {
                task.setExcludeFromRecents(exclude);
            }
        } catch (Exception ignored) {}
    }

    static void openAutostartSettings(Activity activity) {
        PackageManager pm = activity.getPackageManager();
        for (String[] pair : AUTOSTART_TARGETS) {
            Intent intent = new Intent().setComponent(new ComponentName(pair[0], pair[1]));
            if (pm.resolveActivity(intent, 0) != null) {
                try {
                    activity.startActivity(intent);
                    return;
                } catch (Exception ignored) {}
            }
        }
        Toast.makeText(activity, "请在应用信息页中开启「自启动」和「无限制耗电」", Toast.LENGTH_SHORT).show();
        openAppDetails(activity);
    }

    static void openAppDetails(Activity activity) {
        openPackageSetting(activity, Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
    }

    private static void openPackageSetting(Activity activity, String action) {
        try {
            activity.startActivity(new Intent(action, Uri.parse("package:" + activity.getPackageName())));
        } catch (Exception e) {
            try {
                activity.startActivity(new Intent(action));
            } catch (Exception ignored) {
                Toast.makeText(activity, "无法打开对应系统设置页面", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static Map<String, Long> queryTodayUsageTotals(Context context, Map<String, String> trackedPkgToRule,
                                                           java.util.List<FocusState.SoberWindow> soberWindows) {
        UsageStatsManager usm = context.getSystemService(UsageStatsManager.class);
        if (usm == null || trackedPkgToRule.isEmpty()) return java.util.Collections.emptyMap();
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        long dayStart = FocusState.logicDayStartMs(FocusState.logicDate(now, zone), zone);
        UsageEvents events = usm.queryEvents(dayStart, now);
        if (events == null) return java.util.Collections.emptyMap();

        Map<String, Long> totals = new HashMap<>();
        Map<String, Long> activeStart = new HashMap<>();
        UsageEvents.Event ev = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(ev);
            String pkg = ev.getPackageName();
            if (pkg == null || !trackedPkgToRule.containsKey(pkg)) continue;
            int type = ev.getEventType();
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                activeStart.putIfAbsent(pkg, ev.getTimeStamp());
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED
                    || type == UsageEvents.Event.ACTIVITY_STOPPED) {
                Long started = activeStart.remove(pkg);
                if (started != null && ev.getTimeStamp() > started) {
                    long duration = FocusState.usageOutsideSober(started, ev.getTimeStamp(), soberWindows);
                    if (duration > 0) totals.merge(trackedPkgToRule.get(pkg), duration, Long::sum);
                }
            }
        }
        return totals;
    }

    static boolean syncUsageStats(Context context, FocusState state) {
        if (!hasUsageStatsPermission(context) || state.rules.isEmpty()) return false;
        Map<String, Long> totals = queryTodayUsageTotals(context, state.trackedRulePackageMap(), state.soberWindows);
        return applyUsageTotals(context, state, totals);
    }

    static void syncUsageStatsAsync(Context context, Runnable onUpdated) {
        Context app = context.getApplicationContext();
        FocusState state = FocusStore.get(app).state;
        if (state.rules.isEmpty()) return;
        Map<String, String> tracked = state.trackedRulePackageMap();
        var soberWindows = new java.util.ArrayList<>(state.soberWindows);
        STATUS_IO.execute(() -> {
            if (!hasUsageStatsPermission(app)) return;
            Map<String, Long> totals = queryTodayUsageTotals(app, tracked, soberWindows);
            if (totals.isEmpty()) return;
            MAIN.post(() -> {
                if (FocusStore.get(app).state != state || !soberWindows.equals(state.soberWindows)) return;
                if (applyUsageTotals(app, state, totals) && onUpdated != null) onUpdated.run();
            });
        });
    }

    private static boolean applyUsageTotals(Context context, FocusState state, Map<String, Long> totals) {
        if (totals.isEmpty()) return false;
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        long synced = 0L;
        for (var entry : totals.entrySet()) {
            synced += state.syncUsageTotal(entry.getKey(), entry.getValue(), now, zone);
        }
        if (synced > 0L) {
            FocusStore.get(context).saveCounters();
            return true;
        }
        return false;
    }

    static boolean needsService(FocusState state) {
        long now = System.currentTimeMillis();
        return state.floatingBall || state.offlineRunning() || state.active()
                || state.soberActive(now) || state.isRuleLockActive(now)
                || EarlyWakeStepMonitor.isNeeded(state, now, ZoneId.systemDefault());
    }

    static boolean needsService(Context context, FocusState state) {
        return needsService(state) || (state.persistentNotification && hasNotificationPermission(context));
    }

    static boolean isGuardNotificationPosted(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        try {
            for (var n : nm.getActiveNotifications()) {
                if (n.getId() == KeepAliveService.NOTIF_ID) return true;
            }
            return false;
        } catch (Exception ignored) {
            return true;
        }
    }

    static void ensureGuardAlive(Context context) {
        FocusState state = FocusStore.get(context).state;
        if (!needsService(context, state)) return;
        if (KeepAliveService.isRunning()) {
            if (hasNotificationPermission(context) && !isGuardNotificationPosted(context)) {
                KeepAliveService.restoreNotificationNow();
            }
        } else {
            syncServiceState(context);
        }
    }

    static void syncServiceState(Context context) {
        Intent intent = new Intent(context, KeepAliveService.class);
        if (needsService(context, FocusStore.get(context).state)) {
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
                else context.startService(intent);
            } catch (Exception ignored) {}
        } else {
            context.stopService(intent);
        }
    }

    static StatusSnapshot queryStatus(Context context) {
        Context app = context.getApplicationContext();
        boolean usageOk = hasUsageStatsPermission(app);
        boolean overlayOk = hasOverlayPermission(app);
        boolean notifOk = hasNotificationPermission(app);
        boolean accOk = hasAccessibilityPermission(app);
        boolean batteryOk = isIgnoringBatteryOptimizations(app);
        boolean wallpaperOk = isLiveWallpaperActive(app);
        boolean adminOk = isDeviceAdminActive(app);
        StatusSnapshot snap = new StatusSnapshot(usageOk, overlayOk, notifOk, accOk,
                batteryOk, wallpaperOk, adminOk, FocusService.isConnected());
        cached = snap;
        return snap;
    }

    static boolean hasSnapshot() { return cached != null; }

    static StatusSnapshot cachedStatus(Context context) {
        StatusSnapshot snap = cached;
        if (snap != null) return snap;
        refreshStatusAsync(context, null);
        return new StatusSnapshot(false, false, false, false, false, false, false, false);
    }

    static void refreshStatusAsync(Context context, Consumer<StatusSnapshot> onReady) {
        Context app = context.getApplicationContext();
        STATUS_IO.execute(() -> {
            StatusSnapshot snap = queryStatus(app);
            if (onReady != null) MAIN.post(() -> onReady.accept(snap));
        });
    }
}
