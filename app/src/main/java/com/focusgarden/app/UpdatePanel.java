package com.focusgarden.app;

import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class UpdatePanel {
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private final MainActivity activity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean checking;
    private boolean manualCheck;
    private Dialog progress;
    private Dialog panel;
    private GitHubUpdates.Release deferredRelease;
    private Runnable returnAfterClose;
    private boolean transitioning;
    private boolean resumeInstallAfterSettings;

    UpdatePanel(MainActivity activity) {
        this.activity = activity;
    }

    void checkAutomatically() {
        if (activity.getPackageName().endsWith(".preview")) return;
        if (deferredRelease != null || hasPanel() || BUSY.get()) return;
        GitHubUpdates.cleanupObsoletePending(activity, GitHubUpdates.installed(activity));
        if (resumeInstallAfterSettings) return;
        check(false);
    }

    void presentWhenReady() {
        if (!activity.canShowAutomaticUpdate() || hasPanel() || BUSY.get()) return;
        if (resumeInstallAfterSettings) {
            resumeInstallAfterSettings = false;
            PackageInfo current = GitHubUpdates.installed(activity);
            if (GitHubUpdates.hasPending(activity, current)) {
                if (activity.getPackageManager().canRequestPackageInstalls()) {
                    install();
                } else {
                    showPendingDialog(current, false);
                }
                return;
            }
        }
        if (deferredRelease == null) return;
        GitHubUpdates.Release release = deferredRelease;
        deferredRelease = null;
        showRelease(release);
    }

    void dismiss() {
        returnAfterClose = null;
        if (progress != null) progress.dismiss();
        if (panel != null) panel.dismiss();
    }

    private boolean hasPanel() {
        return (panel != null && panel.isShowing()) || (progress != null && progress.isShowing());
    }

    private void bindReturn(Dialog dialog) {
        if (dialog == null) return;
        dialog.setOnDismissListener(d -> mainHandler.post(() -> {
            if (returnAfterClose == null || activity.isFinishing() || activity.isDestroyed()) return;
            if (transitioning || hasPanel()) return;
            Runnable r = returnAfterClose;
            returnAfterClose = null;
            r.run();
        }));
    }

    void open() {
        open(null);
    }

    void open(Runnable onClosed) {
        if (activity.getPackageName().endsWith(".preview")) {
            GardenUi.infoDialog(activity, R.drawable.ic_info, GardenUi.BLUE_SOFT, GardenUi.BLUE,
                    "独立预览版", "预览版不会下载安装正式版更新。原版松时及其数据保持独立。", "知道了");
            return;
        }
        returnAfterClose = onClosed;
        deferredRelease = null;
        PackageInfo current = GitHubUpdates.installed(activity);
        GitHubUpdates.cleanupObsoletePending(activity, current);
        check(true);
    }

    private void showPendingDialog(PackageInfo current, boolean offline) {
        String version = current.versionName;
        String pendingVer = GitHubUpdates.pendingVersion(activity, current);
        String downloadedLabel = formatVersion(pendingVer);
        String message = downloadedLabel.isEmpty()
                ? "当前版本 v" + version + "\n已下载新版安装包，可以直接覆盖安装，或删除后重新检查。"
                : "当前版本 v" + version + "\n已下载 " + downloadedLabel + " 安装包，可以直接覆盖安装，或删除后重新检查。";
        if (offline) message = "未能确认最新版本，以下为本地缓存。\n" + message;
        Dialog[] dialogRef = new Dialog[1];
        LinearLayout extraActions = GardenUi.column(activity);
        TextView recheck = GardenUi.secondaryButton(activity, "重新检查最新版本");
        recheck.setOnClickListener(v -> {
            GardenUi.tapHaptic(v);
            transitioning = true;
            if (dialogRef[0] != null) dialogRef[0].dismiss();
            transitioning = false;
            check(true);
        });
        extraActions.addView(recheck, -1, -2);
        GardenUi.gap(extraActions, 8);
        TextView deleteBtn = GardenUi.secondaryButton(activity, "删除本地安装包");
        deleteBtn.setTextColor(GardenUi.RED);
        deleteBtn.setOnClickListener(v -> {
            GardenUi.tapHaptic(v);
            GitHubUpdates.clearPending(activity);
            Toast.makeText(activity, "已删除本地安装包", Toast.LENGTH_SHORT).show();
            transitioning = true;
            if (dialogRef[0] != null) dialogRef[0].dismiss();
            transitioning = false;
            check(true);
        });
        extraActions.addView(deleteBtn, -1, -2);
        dialogRef[0] = GardenUi.cardDialog(activity, R.drawable.ic_info, GardenUi.BLUE_SOFT, GardenUi.BLUE,
                "发现待安装更新", message, extraActions, "稍后", "立即安装", false, true, () -> {
                    transitioning = true;
                    install();
                    transitioning = false;
                });
        panel = dialogRef[0];
        bindReturn(panel);
    }

    private void check(boolean manual) {
        if (manual && !manualCheck) {
            manualCheck = true;
            progress = GardenUi.loadingDialog(activity, "检查更新", "正在检查最新版本…");
            bindReturn(progress);
        }
        if (checking) return;
        checking = true;
        new Thread(() -> {
            try {
                GitHubUpdates.Release release = GitHubUpdates.latestUpdate();
                activity.runOnUiThread(() -> finishCheck(release, null));
            } catch (Exception e) {
                activity.runOnUiThread(() -> finishCheck(null, errorMessage(e)));
            }
        }, "focus-garden-update-check").start();
    }

    private void finishCheck(GitHubUpdates.Release release, String error) {
        checking = false;
        boolean manual = manualCheck;
        manualCheck = false;
        transitioning = true;
        if (progress != null) {
            progress.dismiss();
            progress = null;
        }
        if (activity.isFinishing() || activity.isDestroyed()) {
            transitioning = false;
            returnAfterClose = null;
            return;
        }
        if (error != null) {
            if (manual && activity.isResumedForUpdate()) {
                PackageInfo current = GitHubUpdates.installed(activity);
                if (GitHubUpdates.hasPending(activity, current)) showPendingDialog(current, true);
                else message("暂时无法完成", error);
            }
            else if (manual) returnAfterClose = null;
            transitioning = false;
            return;
        }
        PackageInfo current = GitHubUpdates.installed(activity);
        String installed = current.versionName;
        if (!release.newerThan(installed, GitHubUpdates.code(current))) {
            if (!release.unavailable().isEmpty()) {
                if (manual && activity.isResumedForUpdate()) {
                    if (GitHubUpdates.hasPending(activity, current)) showPendingDialog(current, true);
                    else message("未能确认最新版本", release.unavailable() + " 暂时无法访问，请稍后重新检查更新。");
                }
                transitioning = false;
                return;
            }
            GitHubUpdates.clearPending(activity);
            if (manual && activity.isResumedForUpdate()) {
                panel = GardenUi.infoDialog(activity, R.drawable.ic_check, GardenUi.GREEN_SOFT, GardenUi.GREEN,
                        "已是最新版本", "当前版本 v" + installed + " 已是最新正式版本。", "知道了");
                bindReturn(panel);
            } else if (manual) {
                returnAfterClose = null;
            }
            transitioning = false;
            return;
        }
        if (manual && activity.isResumedForUpdate()) {
            showRelease(release);
        } else {
            if (manual) returnAfterClose = null;
            if (release.unavailable().isEmpty()) {
                deferredRelease = release;
                presentWhenReady();
            }
        }
        transitioning = false;
    }

    private static String notice(GitHubUpdates.Release release) {
        return release.unavailable().isEmpty() ? "" :
                release.unavailable() + " 暂时无法访问，以下为单个更新源的结果。\n\n";
    }

    private void showRelease(GitHubUpdates.Release release) {
        PackageInfo current = GitHubUpdates.installed(activity);
        GitHubUpdates.Asset target = release.assets().size() == 1 ? release.assets().get(0) : null;
        if (!release.newerThan(current.versionName, GitHubUpdates.code(current))) return;
        boolean pendingMatches = GitHubUpdates.hasPendingForRelease(activity, current, release.version(), target);
        if (!pendingMatches && release.unavailable().isEmpty() && GitHubUpdates.hasPending(activity, current)) {
            GitHubUpdates.clearPending(activity);
        }
        if (pendingMatches) {
            String trimmedNotes = notice(release) + release.notes().trim();
            String detail = trimmedNotes.isEmpty()
                    ? "该版本安装包已下载并校验完成，可直接覆盖安装；如安装异常也可删除并重新下载。"
                    : trimmedNotes + "\n\n该版本安装包已下载到本地，可直接覆盖安装；如安装异常也可删除并重新下载。";
            Dialog[] dialogRef = new Dialog[1];
            TextView redownload = GardenUi.secondaryButton(activity, "删除并重新下载");
            redownload.setTextColor(GardenUi.RED);
            redownload.setOnClickListener(v -> {
                GardenUi.tapHaptic(v);
                GitHubUpdates.clearPending(activity);
                transitioning = true;
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                if (release.assets().size() == 1) {
                    downloadAsset(release.assets().get(0), release.version(), true);
                } else if (!release.assets().isEmpty()) {
                    choose(release, true);
                } else {
                    check(true);
                }
                transitioning = false;
            });
            dialogRef[0] = GardenUi.cardDialog(activity, R.drawable.ic_check, GardenUi.GREEN_SOFT, GardenUi.GREEN,
                    "已下载新版本 " + formatVersion(release.version()), detail, redownload, "稍后安装", "立即安装",
                    false, true, () -> {
                        transitioning = true;
                        install();
                        transitioning = false;
                    });
            panel = dialogRef[0];
            bindReturn(panel);
            return;
        }
        if (release.assets().isEmpty()) {
            panel = GardenUi.infoDialog(activity, R.drawable.ic_info, GardenUi.AMBER_SOFT, GardenUi.AMBER,
                    "发现新版本 " + release.version(), "新版本暂无可用的安装包附件，请稍后再试。", "知道了");
            bindReturn(panel);
            return;
        }
        String notes = release.notes().trim().isEmpty()
                ? "已检测到新版松时，可点击下方按钮下载安装。" : release.notes();
        notes = notice(release) + notes;
        if (release.assets().size() == 1) {
            GitHubUpdates.Asset asset = release.assets().get(0);
            panel = GardenUi.confirmDialog(activity, R.drawable.ic_info, GardenUi.BLUE_SOFT, GardenUi.BLUE,
                    "发现新版本 " + release.version(), notes, "暂不更新", "立即下载", false, () -> {
                        transitioning = true;
                        downloadAsset(asset, release.version(), false);
                        transitioning = false;
                    });
            bindReturn(panel);
        } else {
            panel = GardenUi.confirmDialog(activity, R.drawable.ic_info, GardenUi.BLUE_SOFT, GardenUi.BLUE,
                    "发现新版本 " + release.version(), notes, "暂不更新", "选择安装包", false, () -> {
                        transitioning = true;
                        choose(release, false);
                        transitioning = false;
                    });
            bindReturn(panel);
        }
    }

    private void choose(GitHubUpdates.Release release, boolean forceRedownload) {
        var assets = release.assets();
        LinearLayout body = GardenUi.column(activity);
        Dialog[] sheetRef = new Dialog[1];
        for (int i = 0; i < assets.size(); i++) {
            GitHubUpdates.Asset asset = assets.get(i);
            LinearLayout row = GardenUi.row(activity);
            row.setBackground(GardenUi.touchCard(activity, GardenUi.SURFACE_SUBTLE, GardenUi.BORDER, 14));
            int p = GardenUi.dp(activity, 13);
            row.setPadding(p, GardenUi.dp(activity, 12), p, GardenUi.dp(activity, 12));
            GardenUi.weight(row, GardenUi.text(activity, asset.name(), 14, GardenUi.INK, true));
            row.addView(GardenUi.iconView(activity, R.drawable.ic_chevron_right, 16, GardenUi.MUTED));
            row.setOnClickListener(v -> {
                GardenUi.tapHaptic(v);
                transitioning = true;
                if (sheetRef[0] != null) sheetRef[0].dismiss();
                downloadAsset(asset, release.version(), forceRedownload);
                transitioning = false;
            });
            body.addView(row);
            if (i + 1 < assets.size()) GardenUi.gap(body, 8);
        }
        sheetRef[0] = panel = GardenUi.bottomSheet(activity, "选择安装包", "新版本 " + release.version(), body);
        bindReturn(panel);
    }

    private void downloadAsset(GitHubUpdates.Asset asset, String releaseVersion, boolean forceRedownload) {
        if (!forceRedownload && GitHubUpdates.hasPendingForRelease(
                activity, GitHubUpdates.installed(activity), releaseVersion, asset)) {
            showDownloadedReadyDialog(asset, releaseVersion);
            return;
        }
        if (forceRedownload) GitHubUpdates.clearPending(activity);
        run("正在下载更新", "正在下载并校验安装包…", () -> {
            GitHubUpdates.downloadUpdate(activity.getApplicationContext(), asset, releaseVersion);
            return releaseVersion;
        }, ver -> showDownloadedReadyDialog(asset, ver));
    }

    private void showDownloadedReadyDialog(GitHubUpdates.Asset asset, String version) {
        Dialog[] dialogRef = new Dialog[1];
        TextView deleteBtn = GardenUi.secondaryButton(activity, "删除并重新下载");
        deleteBtn.setTextColor(GardenUi.RED);
        deleteBtn.setOnClickListener(v -> {
            GardenUi.tapHaptic(v);
            GitHubUpdates.clearPending(activity);
            transitioning = true;
            if (dialogRef[0] != null) dialogRef[0].dismiss();
            if (asset != null) downloadAsset(asset, version, true);
            else check(true);
            transitioning = false;
        });
        dialogRef[0] = GardenUi.cardDialog(activity, R.drawable.ic_check, GardenUi.GREEN_SOFT, GardenUi.GREEN,
                "已下载 " + version, "版本和签名校验已通过，是否立即覆盖安装？", deleteBtn,
                "稍后安装", "立即安装", false, true, () -> {
                    transitioning = true;
                    install();
                    transitioning = false;
                });
        panel = dialogRef[0];
        bindReturn(panel);
    }

    private void install() {
        run("正在准备安装", "正在核对安装包签名与完整性…",
                () -> GitHubUpdates.validatePending(activity.getApplicationContext()), archive -> {
            if (!activity.getPackageManager().canRequestPackageInstalls()) {
                panel = GardenUi.confirmDialog(activity, R.drawable.ic_shield, GardenUi.AMBER_SOFT, GardenUi.AMBER,
                        "需要安装授权", "允许松时请求安装后，返回「检查更新」并点击「立即安装」。",
                        "稍后", "前往设置", false, () -> {
                            resumeInstallAfterSettings = true;
                            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName())));
                        });
                bindReturn(panel);
                return;
            }
            Uri uri = GitHubUpdates.installUri(activity);
            Intent intent = new Intent(Intent.ACTION_INSTALL_PACKAGE, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri("松时更新", uri));
            try {
                activity.startActivity(intent);
            } catch (android.content.ActivityNotFoundException e) {
                message("找不到系统安装器", "请检查当前设备的安装设置。");
            }
        });
    }

    private <T> void run(String title, String subtitle, Callable<T> work, Consumer<T> complete) {
        if (!BUSY.compareAndSet(false, true)) {
            message("正在处理", "更新任务正在进行中，请稍候。");
            return;
        }
        Dialog progressDlg = panel = GardenUi.loadingDialog(activity, title, subtitle);
        bindReturn(progressDlg);
        new Thread(() -> {
            try {
                T value = work.call();
                activity.runOnUiThread(() -> finish(progressDlg, () -> complete.accept(value)));
            } catch (Exception e) {
                activity.runOnUiThread(() -> finish(progressDlg, () -> message("暂时无法完成", errorMessage(e))));
            }
        }, "focus-garden-update").start();
    }

    private void finish(Dialog progressDlg, Runnable done) {
        BUSY.set(false);
        if (activity.isFinishing() || activity.isDestroyed()) {
            returnAfterClose = null;
            return;
        }
        transitioning = true;
        progressDlg.dismiss();
        done.run();
        transitioning = false;
    }

    private void message(String title, String detail) {
        panel = GardenUi.infoDialog(activity, R.drawable.ic_info, GardenUi.BLUE_SOFT, GardenUi.BLUE, title, detail, "知道了");
        bindReturn(panel);
    }

    private static String formatVersion(String version) {
        if (version == null || version.isEmpty()) return "";
        return (version.charAt(0) == 'v' || version.charAt(0) == 'V') ? version : "v" + version;
    }

    private static String errorMessage(Exception e) {
        String detail = e.getMessage();
        return detail != null && detail.chars().anyMatch(c -> c >= 0x4e00 && c <= 0x9fff)
                ? detail : "网络连接异常，请检查网络后重试。";
    }
}
