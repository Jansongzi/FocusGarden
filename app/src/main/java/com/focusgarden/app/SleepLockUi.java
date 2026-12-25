package com.focusgarden.app;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

import static com.focusgarden.app.GardenUi.*;

final class SleepLockUi extends Dialog {
    private final MainActivity activity;
    private final FocusState state;
    private final Runnable onStateChanged;

    private final FrameLayout stage;
    private final OrchardLockBackdropView backdrop;
    private final TextView titleView;
    private final ImageView lockIcon;
    private final TextView lockText;
    private final TextView clockView;
    private final TextView remainSub;
    private final TextView streakView;
    private final TextView scheduleView;
    private final TextView quoteText;
    private final TextView wakeButton;
    private final TextView delayBtn;
    private final TextView exitBtn;
    private final FrameLayout dimBtn;
    private final ImageView dimIcon;
    private final int[] rootLoc = new int[2];
    private final int[] childLoc = new int[2];

    private boolean dimmed;
    private int quoteOffset;

    SleepLockUi(MainActivity activity, FocusState state, Runnable onStateChanged) {
        super(activity, R.style.Theme_FocusGarden_Timer);
        this.activity = activity;
        this.state = state;
        this.onStateChanged = onStateChanged;

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCancelable(false);
        setCanceledOnTouchOutside(false);
        setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                Toast.makeText(activity, "早睡锁机进行中，如需退出请点击底部按钮", Toast.LENGTH_SHORT).show();
                return true;
            }
            return keyCode == KeyEvent.KEYCODE_BACK;
        });

        stage = new FrameLayout(activity);
        backdrop = new OrchardLockBackdropView(activity, state, OrchardLockBackdropView.Mode.SLEEP);
        backdrop.setModeState(true, true, 0L);
        stage.setBackgroundColor(backdrop.palette().skyTop);
        stage.addView(backdrop, -1, -1);

        LinearLayout content = column(activity);
        int gutter = dp(activity, 20);
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(gutter + bars.left, dp(activity, 14) + bars.top,
                        gutter + bars.right, dp(activity, 16) + bars.bottom);
            } else {
                view.setPadding(gutter + insets.getSystemWindowInsetLeft(),
                        dp(activity, 18) + insets.getSystemWindowInsetTop(),
                        gutter + insets.getSystemWindowInsetRight(),
                        dp(activity, 16) + insets.getSystemWindowInsetBottom());
            }
            Window w = getWindow();
            if (w != null) TimerScene.applyBarAppearance(w, !dimmed && backdrop.palette().lightBars);
            return insets;
        });
        content.setPadding(gutter, dp(activity, 24), gutter, dp(activity, 20));

        // Header
        LinearLayout header = row(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        titleView = text(activity, "早睡挑战", 24, TimerScene.TITLE, true);
        weight(header, titleView);
        LinearLayout lockBadge = row(activity);
        lockBadge.setGravity(Gravity.CENTER_VERTICAL);
        lockIcon = iconView(activity, R.drawable.ic_lock, 14, TimerScene.SECONDARY);
        lockBadge.addView(lockIcon);
        space(lockBadge, 6);
        lockText = text(activity, "夜间锁机中", 13, TimerScene.SECONDARY, false);
        lockBadge.addView(lockText);
        header.addView(lockBadge);
        content.addView(header);

        Runnable updateHeaderAnchor = () -> {
            if (!stage.isAttachedToWindow() || !header.isAttachedToWindow() || header.getHeight() <= 0) return;
            stage.getLocationInWindow(rootLoc);
            header.getLocationInWindow(childLoc);
            backdrop.setHeaderBottom(childLoc[1] - rootLoc[1] + header.getHeight());
        };
        header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateHeaderAnchor.run());

        // Scrollable calm center
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = column(activity);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(0, dp(activity, 6), 0, dp(activity, 6));
        scroll.addView(body, -1, -2);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        body.addView(new View(activity), new LinearLayout.LayoutParams(1, 0, 0.48f));

        clockView = TimerScene.clock(activity, false);
        body.addView(clockView, -1, dp(activity, 100));
        gap(body, 2);

        remainSub = TimerScene.caption(activity, "", 14);
        remainSub.setFontFeatureSettings("tnum");
        body.addView(remainSub, -1, -2);
        gap(body, 6);

        streakView = TimerScene.caption(activity, "", 13);
        body.addView(streakView, -1, -2);
        gap(body, 3);

        scheduleView = TimerScene.caption(activity, "", 12);
        body.addView(scheduleView, -1, -2);

        View sceneSpacer = new View(activity);
        sceneSpacer.setMinimumHeight(dp(activity, 150));
        sceneSpacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(sceneSpacer, new LinearLayout.LayoutParams(-1, dp(activity, 150), 1f));

        Runnable updateSceneAnchor = () -> {
            if (!stage.isAttachedToWindow() || !sceneSpacer.isAttachedToWindow() || sceneSpacer.getHeight() <= 0) return;
            stage.getLocationInWindow(rootLoc);
            sceneSpacer.getLocationInWindow(childLoc);
            float top = childLoc[1] - rootLoc[1];
            backdrop.setSceneBand(top, top + sceneSpacer.getHeight());
        };
        sceneSpacer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateSceneAnchor.run());
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            updateHeaderAnchor.run();
            updateSceneAnchor.run();
        });
        scroll.getViewTreeObserver().addOnScrollChangedListener(updateSceneAnchor::run);

        quoteText = TimerScene.caption(activity, "", 13);
        quoteText.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6));
        quoteText.setMaxLines(2);
        quoteText.setEllipsize(TextUtils.TruncateAt.END);
        Runnable renderQuote = () -> {
            QuoteBank.Quote q = QuoteBank.quoteForOffset(activity, quoteOffset);
            String author = q.author().isEmpty() ? "" : "  — " + q.author();
            quoteText.setText(q.text() + author);
        };
        renderQuote.run();
        quoteText.setOnClickListener(v -> {
            tapHaptic(v);
            quoteOffset++;
            renderQuote.run();
        });
        content.addView(quoteText, -1, -2);

        wakeButton = text(activity, "早起打卡", 14, TimerScene.TITLE, true);
        wakeButton.setGravity(Gravity.CENTER);
        wakeButton.setMinHeight(dp(activity, 44));
        wakeButton.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
        wakeButton.setOnClickListener(v -> {
            tapHaptic(v);
            activity.showEarlyWake();
        });
        LinearLayout.LayoutParams wakeLp = new LinearLayout.LayoutParams(-1, -2);
        wakeLp.topMargin = dp(activity, 8);
        content.addView(wakeButton, wakeLp);

        gap(content, 12);

        // Bottom controls bar
        LinearLayout bottomRow = row(activity);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        dimBtn = iconBadge(activity, R.drawable.ic_moon, TimerScene.CONTROL, TimerScene.TITLE, 46, 20, 23);
        dimIcon = (ImageView) dimBtn.getChildAt(0);
        dimBtn.setContentDescription("切换夜间护眼暗度");
        dimBtn.setOnClickListener(v -> {
            tapHaptic(v);
            dimmed = !dimmed;
            backdrop.setDimmed(dimmed);
            dimBtn.setAlpha(dimmed ? 0.72f : 1f);
            syncPalette();
            Toast.makeText(activity, dimmed ? "已开启深睡护眼暗屏" : "已恢复常规夜览亮度", Toast.LENGTH_SHORT).show();
        });
        bottomRow.addView(dimBtn);
        space(bottomRow, 10);

        delayBtn = actionPill(activity, "修改延后 (35分)");
        delayBtn.setOnClickListener(v -> handleDelayLock(v));
        weight(bottomRow, delayBtn);
        space(bottomRow, 10);

        exitBtn = actionPill(activity, state.isLayFlat() ? "暂停至重置" : "主动退出 (35分)");
        exitBtn.setOnClickListener(v -> handleExitLock(v));
        weight(bottomRow, exitBtn);
        content.addView(bottomRow, -1, -2);

        stage.addView(content, -1, -1);
        setContentView(stage);

        backdrop.setOnPaletteChanged(this::syncPalette);

        Window win = getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(backdrop.palette().skyTop));
            win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            win.setStatusBarColor(Color.TRANSPARENT);
            win.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 29) {
                win.setNavigationBarContrastEnforced(false);
                win.setStatusBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                win.setDecorFitsSystemWindows(false);
            }
            win.setWindowAnimations(R.style.Animation_FocusGarden_FullScreen);
        }
        show();
        if (win != null) {
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        content.requestApplyInsets();
        syncPalette();
        stage.post(this::syncPalette);
        update(System.currentTimeMillis());
    }

    private void syncPalette() {
        // When eye-comfort dimming is active, dark veil covers the backdrop so foreground uses light ink
        OrchardLockTime.Palette pal = dimmed ? OrchardLockTime.NIGHT_PALETTE : backdrop.palette();
        stage.setBackgroundColor(dimmed ? 0xFF0B1113 : pal.skyTop);
        titleView.setTextColor(pal.textPrimary);
        clockView.setTextColor(pal.textPrimary);
        lockIcon.setColorFilter(pal.textSecondary);
        lockText.setTextColor(pal.textSecondary);
        remainSub.setTextColor(pal.textSecondary);
        streakView.setTextColor(pal.textSecondary);
        scheduleView.setTextColor(pal.textSecondary);
        quoteText.setTextColor(pal.textSecondary);

        dimIcon.setColorFilter(pal.textPrimary);
        dimBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                cardBg(activity, pal.controlFill, pal.controlStroke, 23), null));
        int buttonInk = pal.lightBars ? pal.pebbleIcon : pal.textPrimary;
        delayBtn.setTextColor(buttonInk);
        delayBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28000000),
                cardBg(activity, OrchardLockTime.lerpColor(pal.bottomMeadow, pal.pebblePause,
                        pal.lightBars ? .62f : .16f), pal.controlStroke, 18), null));
        exitBtn.setTextColor(buttonInk);
        exitBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28000000),
                cardBg(activity, OrchardLockTime.lerpColor(pal.bottomMeadow, pal.pebbleStop,
                        pal.lightBars ? .62f : .16f), pal.controlStroke, 18), null));
        wakeButton.setTextColor(pal.textPrimary);
        wakeButton.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                cardBg(activity, pal.controlFill, pal.controlStroke, 16), null));

        Window win = getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(dimmed ? 0xFF0B1113 : pal.skyTop));
            TimerScene.applyBarAppearance(win, !dimmed && pal.lightBars);
        }
    }

    private boolean showRuleLockToast(View view, long now) {
        if (!state.isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) return false;
        haptic(view, state.hapticFeedback, HapticKind.REJECT);
        Toast.makeText(activity, "早睡与夜间锁机已锁定 · "
                + RuleLockUi.formatUnlockTime(state.ruleLock.untilMs(RuleLock.Item.EARLY_SLEEP, now), ZoneId.systemDefault()) + " 解锁",
                Toast.LENGTH_SHORT).show();
        return true;
    }

    private void handleDelayLock(View v) {
        if (showRuleLockToast(v, System.currentTimeMillis())) return;
        long costMs = FocusState.SLEEP_CONFIG_COST_MINUTES * FocusState.MINUTE;
        if (!state.canAfford(costMs)) {
            haptic(v, state.hapticFeedback, HapticKind.REJECT);
            infoDialog(activity, R.drawable.ic_shield, RED_SOFT, RED,
                    "可支配时间不足 " + FocusState.SLEEP_CONFIG_COST_MINUTES + " 分钟",
                    "早睡锁机期间修改延后必须消耗 " + FocusState.SLEEP_CONFIG_COST_MINUTES
                            + " 分钟可用时长。\n\n" + (state.isLayFlat() ? "储蓄罐余额：" : "当前可支配时间：")
                            + duration(state.totalSpendableMs()) + "。",
                    "继续早睡");
            return;
        }
        long nowCheck = System.currentTimeMillis();
        java.time.ZonedDateTime curZdt = java.time.Instant.ofEpochMilli(nowCheck).atZone(ZoneId.systemDefault());
        int curMin = curZdt.getHour() * 60 + curZdt.getMinute();
        if (FocusState.inSleepWindow(FocusState.SLEEP_START_MAX_MINUTE, state.sleepEnd, curMin)) {
            haptic(v, state.hapticFeedback, HapticKind.REJECT);
            OnboardingUi.showSleepScheduleError(activity, FocusState.SleepScheduleIssue.NOT_AFTER_NOW);
            return;
        }
        tapHaptic(v);
        FocusSheets.pickSleepStartClock(activity, state.sleepStart, newStart -> {
            long pickNow = System.currentTimeMillis();
            if (newStart == state.sleepStart || showRuleLockToast(v, pickNow)) return;
            FocusState.SleepScheduleIssue issue = FocusState.sleepDelayIssue(newStart, state.sleepEnd, pickNow, ZoneId.systemDefault());
            if (issue != FocusState.SleepScheduleIssue.NONE) {
                haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.REJECT);
                OnboardingUi.showSleepScheduleError(activity, issue);
                return;
            }
            confirmDialog(activity, R.drawable.ic_clock, AMBER_SOFT, AMBER,
                    "消耗 35 分钟延后入睡时间？",
                    "入睡时间将修改为 " + clock(newStart) + "。\n\n" + (state.isLayFlat() ? "仅从储蓄罐扣除 35 分钟" : "扣除 35 分钟可用时长") + "，本轮早睡挑战不可领奖。",
                    "取消", "消耗 35 分钟延后", true, () -> {
                        long now = System.currentTimeMillis();
                        if (showRuleLockToast(v, now)) return;
                        if (state.delayActiveSleepLock(newStart, state.sleepEnd, now, ZoneId.systemDefault())) {
                            haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.CONFIRM);
                            onStateChanged.run();
                            Toast.makeText(activity, "已延后入睡至 " + clock(newStart) + "，消耗 35 分钟（本轮不可领奖）",
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.REJECT);
                            if (!state.canAfford(costMs)) {
                                Toast.makeText(activity, "可支配时间不足 35 分钟", Toast.LENGTH_SHORT).show();
                            } else {
                                OnboardingUi.showSleepScheduleError(activity,
                                        FocusState.sleepDelayIssue(newStart, state.sleepEnd, now, ZoneId.systemDefault()));
                            }
                        }
                    });
        });
    }

    private void handleExitLock(View v) {
        if (showRuleLockToast(v, System.currentTimeMillis())) return;
        if (state.isLayFlat()) {
            FocusSheets.confirmSuspendBedtime(activity, state, onStateChanged);
            return;
        }
        long costMs = FocusState.SLEEP_CONFIG_COST_MINUTES * FocusState.MINUTE;
        if (!state.canAfford(costMs)) {
            haptic(v, state.hapticFeedback, HapticKind.REJECT);
            infoDialog(activity, R.drawable.ic_shield, RED_SOFT, RED,
                    "可支配时间不足 " + FocusState.SLEEP_CONFIG_COST_MINUTES + " 分钟",
                    "主动退出夜间锁机必须消耗 " + FocusState.SLEEP_CONFIG_COST_MINUTES
                            + " 分钟可用时长。\n\n当前可支配时间（可用 + 储蓄罐）：" + duration(state.totalSpendableMs()) + "。",
                    "继续早睡");
            return;
        }
        tapHaptic(v);
        confirmDialog(activity, R.drawable.ic_shield, RED_SOFT, RED,
                "消耗 35 分钟退出早睡锁机？",
                "退出后今晚不再强制锁机，但会立即扣除 35 分钟可用时长（优先扣可用，不足扣储蓄罐），且今晚早睡挑战失败、明天不可领取奖励。",
                "继续早睡", "消耗 35 分钟退出", true, () -> {
                    long now = System.currentTimeMillis();
                    if (showRuleLockToast(v, now)) return;
                    if (state.exitActiveSleepLock(now, ZoneId.systemDefault())) {
                        haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.CONFIRM);
                        onStateChanged.run();
                        Toast.makeText(activity, "已消耗 35 分钟退出今晚锁机，本轮无法领取奖励", Toast.LENGTH_SHORT).show();
                    } else {
                        haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.REJECT);
                        Toast.makeText(activity, "可支配时间不足 35 分钟", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    void update(long now) {
        backdrop.refreshTime();
        syncPalette();
        boolean locked = state.isRuleLocked(RuleLock.Item.EARLY_SLEEP, now);
        MainActivity.setTextIfChanged(delayBtn, locked ? "修改已锁定" : "修改延后 (35分)");
        MainActivity.setTextIfChanged(exitBtn, locked ? "退出已锁定"
                : state.isLayFlat() ? "暂停至重置" : "主动退出 (35分)");
        delayBtn.setAlpha(locked ? 0.65f : 1f);
        exitBtn.setAlpha(locked ? 0.65f : 1f);
        ZoneId zone = ZoneId.systemDefault();
        long endMs = state.currentSleepWindowEndMs(now, zone);
        long remMs = Math.max(0L, endMs - now);
        long totalSec = (remMs + 999L) / 1000L;
        long hrs = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;

        String hhmm = String.format(Locale.ROOT, "%02d:%02d", Math.min(99L, hrs), mins);
        MainActivity.setTextIfChanged(clockView, hhmm);
        clockView.setContentDescription("距离解锁还剩 " + hhmm);

        MainActivity.setTextIfChanged(remainSub,
                String.format(Locale.ROOT, "距 %s 解锁还有 %02d:%02d:%02d",
                        clock(state.sleepEnd), hrs, mins, secs));
        int streak = state.earlySleepStreak(LocalDate.now());
        MainActivity.setTextIfChanged(streakView,
                "已连续早睡 " + streak + " 天 · 今晚安静休息");
        String reward = state.sleepTargetEndMs == endMs && endMs > now
                ? "醒来后可领取 +" : "完成完整时段可领取 +";
        MainActivity.setTextIfChanged(lockText, FocusService.isConnected() ? "夜间锁机中" : "守护未连接");
        MainActivity.setTextIfChanged(scheduleView, state.sleepGuardInterrupted(endMs, zone)
                ? "早睡守护中断 · 本轮无奖励" : clock(state.sleepStart) + " – " + clock(state.sleepEnd)
                        + " · " + reward + state.earlySleepRewardMinutes + " 分钟");
        String wakeAction = EarlyWakeUi.sleepLockEntry(state, now, zone);
        wakeButton.setVisibility(wakeAction.isEmpty() ? View.GONE : View.VISIBLE);
        MainActivity.setTextIfChanged(wakeButton, wakeAction);
    }

    private static TextView actionPill(Context context, String label) {
        TextView btn = text(context, label, 13, 0xFF29251F, true);
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(dp(context, 48));
        btn.setMaxLines(2);
        btn.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6));
        btn.setFocusable(true);
        return btn;
    }
}
