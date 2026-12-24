package com.focusgarden.app;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.SensorManager;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.Predicate;

import static com.focusgarden.app.EarlyWakeChallenge.Status.*;
import static com.focusgarden.app.GardenUi.*;

final class EarlyWakeUi {
    static final int PERMISSION_REQUEST = 41;
    static final String OPEN_ACTION = "com.focusgarden.app.OPEN_EARLY_WAKE";
    private static final String[] WEEK_DAYS = {"一", "二", "三", "四", "五", "六", "日"};

    private final MainActivity activity;
    private final FocusState state;
    private final Runnable onChanged;
    private Dialog panel;
    private Dialog editor;

    private TextView heroTitle;
    private TextView heroSub;
    private TextView activeBadge;
    private TextView statusView;
    private CapsuleBar taskProgressBar;
    private TextView taskButton;
    private TextView statusBanner;
    private LinearLayout fixedCard;
    private TextView fixedBadge;
    private TextView fixedDesc;
    private TextView fixedButton;
    private LinearLayout tomorrowCard;
    private TextView tomorrowBadge;
    private TextView tomorrowDesc;
    private LinearLayout overrideList;
    private TextView planButton;
    private TextView pickDateButton;
    private LinearLayout weekSection;
    private LinearLayout weekWrap;
    private LinearLayout historySection;
    private LinearLayout historyCard;
    private String lastVisualKey;

    private EarlyWakeScanner scanner;
    private EarlyWakeChallenge.Plan scanningTask;
    private Runnable permissionAction;

    EarlyWakeUi(MainActivity activity, FocusState state, Runnable onChanged) {
        this.activity = activity;
        this.state = state;
        this.onChanged = onChanged;
    }

    static boolean isSuccessStatus(EarlyWakeChallenge.Status status) {
        return status == READY || status == CLAIMED || status == COMPLETED;
    }

    static boolean isFailedStatus(EarlyWakeChallenge.Status status) {
        return status == MISSED || status == EXPIRED;
    }

    static int wakeStreak(FocusState state, LocalDate today, long now) {
        var todayPlan = state.earlyWake.on(today);
        boolean todayDone = todayPlan != null && isSuccessStatus(todayPlan.status(now));
        LocalDate day = todayDone ? today : today.minusDays(1);
        int count = 0;
        while (true) {
            var plan = state.earlyWake.on(day);
            if (plan == null || !isSuccessStatus(plan.status(now))) break;
            count++;
            day = day.minusDays(1);
        }
        return count;
    }

    static String sleepLockEntry(FocusState state, long now, ZoneId zone) {
        var plan = state.earlyWake.forAction(now, zone);
        if (plan == null) return "";
        return switch (plan.status(now)) {
            case OPEN -> "早起打卡";
            case WORKING -> "继续任务";
            case READY, COMPLETED -> now <= plan.deadline() ? "早起已达标" : "";
            default -> "";
        };
    }

    static String caption(FocusState state, long now, ZoneId zone) {
        var plan = state.earlyWake.forAction(now, zone);
        if (plan == null) {
            var tomorrow = state.earlyWake.effectivePlan(EarlyWakeChallenge.date(now, zone).plusDays(1));
            if (tomorrow != null) {
                boolean overridden = state.earlyWake.isOverridden(tomorrow.day);
                return "明日 " + clock(tomorrow.targetMinute) + (overridden ? " · 已单独设置" : " · 固定时间");
            }
            return "设置固定早起或单日计划（" + EarlyWakeChallenge.targetRangeLabel() + "）";
        }
        return switch (plan.status(now)) {
            case WAITING -> time(plan.opensAt, plan.zone) + " 开始打卡";
            case OPEN -> time(plan.closesAt, plan.zone) + " 前打卡";
            case WORKING -> plan.task == EarlyWakeChallenge.Task.WALK
                    ? "清醒任务 · " + plan.steps + "/" + EarlyWakeChallenge.GOAL_STEPS + " 步"
                    : "清醒任务 · " + countdown(plan.deadline() - now);
            case MISSED -> "错过打卡";
            case EXPIRED -> "清醒任务超时";
            case READY -> "已达标 · 待领取";
            case CLAIMED -> "已领取奖励";
            case COMPLETED -> plan.frozen ? "已达标 · 躺平暂停奖励" : "已达标 · 领取已结束";
        };
    }

    static String cardSubtitle(FocusState state, long now, ZoneId zone) {
        LocalDate today = EarlyWakeChallenge.date(now, zone);
        var plan = state.earlyWake.forAction(now, zone);
        var status = plan == null ? null : plan.status(now);
        if (status == OPEN) return "打卡开放 · " + time(plan.closesAt, plan.zone) + " 前打卡";
        if (status == WORKING) {
            return plan.task == EarlyWakeChallenge.Task.WALK
                    ? "清醒任务 · " + plan.steps + "/" + EarlyWakeChallenge.GOAL_STEPS + " 步"
                    : "清醒任务 · 剩余 " + countdown(plan.deadline() - now);
        }
        long pendingMs = state.pendingEarlyWakeMs(now, zone);
        if (pendingMs > 0L) return "今日达标 · 待领 +" + (pendingMs / FocusState.MINUTE) + "分";
        int streak = wakeStreak(state, today, now);
        if (status != null && isFailedStatus(status)) {
            return "今日挑战未达标 · 连续 " + streak + " 天";
        }
        var tomorrow = state.earlyWake.effectivePlan(today.plusDays(1));
        return "连续早起 " + streak + " 天" + (tomorrow != null ? " · 明日 " + clock(tomorrow.targetMinute) : "");
    }

    static String cardRewardBadge(FocusState state, long now, ZoneId zone) {
        long pendingMs = state.pendingEarlyWakeMs(now, zone);
        if (pendingMs > 0L) return "待领 +" + (pendingMs / FocusState.MINUTE) + "分";
        LocalDate today = EarlyWakeChallenge.date(now, zone);
        var todayPlan = state.earlyWake.on(today);
        if (todayPlan != null) {
            int rew = EarlyWakeChallenge.rewardMinutes(todayPlan.marginMinutes);
            return todayPlan.status(now) == CLAIMED ? "已领 +" + rew + "分" : "达标 +" + rew + "分";
        }
        var tomorrow = state.earlyWake.effectivePlan(today.plusDays(1));
        if (tomorrow != null) return "明日 +" + EarlyWakeChallenge.rewardMinutes(tomorrow.marginMinutes) + "分";
        return "奖励 +" + EarlyWakeChallenge.REWARD_MINUTES + "分";
    }

    static String cardScheduleLabel(FocusState state, long now, ZoneId zone) {
        var plan = state.earlyWake.forAction(now, zone);
        if (plan != null) {
            switch (plan.status(now)) {
                case OPEN:
                    return "立即打卡 · " + time(plan.opensAt, plan.zone) + " - " + time(plan.closesAt, plan.zone);
                case WORKING:
                    return "继续任务 · " + plan.task.label;
                case WAITING:
                    return "今日 " + clock(plan.targetMinute) + " · ±" + plan.marginMinutes + "分 · " + plan.task.label;
                default:
                    break;
            }
        }
        var tomorrow = state.earlyWake.effectivePlan(EarlyWakeChallenge.date(now, zone).plusDays(1));
        if (tomorrow != null) {
            String tag = state.earlyWake.isOverridden(tomorrow.day) ? "单独" : "固定";
            return "明日 " + clock(tomorrow.targetMinute) + "（" + tag + "）· " + tomorrow.task.label;
        }
        return "设置固定/明日早起 · 赢 " + EarlyWakeChallenge.REWARD_MINUTES + " 分钟";
    }

    static LinearLayout weekWakeStrip(Context context, FocusState state, LocalDate today, long now) {
        LocalDate monday = today.with(DayOfWeek.MONDAY);
        LinearLayout strip = row(context);
        for (int i = 0; i < 7; i++) {
            LocalDate d = monday.plusDays(i);
            var plan = d.isAfter(today) ? state.earlyWake.effectivePlan(d) : state.earlyWake.on(d);
            var st = plan == null ? null : plan.status(now);
            boolean done = st != null && isSuccessStatus(st);
            boolean failed = st != null && isFailedStatus(st);
            boolean isToday = d.equals(today);
            boolean plannedFuture = !isToday && plan != null && !done && !failed;
            TextView cell = text(context, WEEK_DAYS[i], 12,
                    done ? ON_ACCENT : failed ? RED : isToday ? BLUE : plannedFuture ? AMBER : MUTED,
                    done || failed || isToday || plannedFuture);
            cell.setGravity(Gravity.CENTER);
            cell.setMinHeight(dp(context, 30));
            cell.setBackground(done ? shape(context, AMBER, 9)
                    : failed ? shape(context, RED_SOFT, 9)
                    : isToday ? cardBg(context, BLUE_SOFT, BLUE, 9)
                    : plannedFuture ? cardBg(context, AMBER_SOFT, amberStroke(), 9)
                    : shape(context, SURFACE_SUBTLE, 9));
            weight(strip, cell);
            if (i < 6) space(strip, 5);
        }
        return strip;
    }

    void show() {
        if (editor != null && editor.isShowing()) editor.dismiss();
        if (panel != null && panel.isShowing()) {
            refresh(System.currentTimeMillis());
            return;
        }
        lastVisualKey = null;
        LinearLayout body = column(activity);

        // 1. Theme-harmonized morning hero matching Early Sleep hero proportions
        FrameLayout hero = new FrameLayout(activity);
        int heroStart = blendColor(BLUE, isDark() ? 0xFF161D17 : 0xFF2D3C2F, isDark() ? 0.55f : 0.14f);
        int heroEnd = blendColor(BLUE, isDark() ? 0xFF2C3A2E : 0xFFF3F6EE, isDark() ? 0.20f : 0.24f);
        hero.setBackground(gradientBg(activity, heroStart, heroEnd, 18));
        hero.setClipToOutline(true);

        LinearLayout heroContent = row(activity);
        heroContent.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));
        LinearLayout heroText = column(activity);
        heroTitle = text(activity, "连续早起 0 天", 18, ON_ACCENT, true);
        heroText.addView(heroTitle);
        gap(heroText, 4);
        heroSub = text(activity, "", 12, 0xE8F3F5EC, false);
        heroSub.setSingleLine(true);
        heroSub.setEllipsize(TextUtils.TruncateAt.END);
        heroText.addView(heroSub);
        weight(heroContent, heroText);
        ImageView wakeMascot = new ImageView(activity);
        wakeMascot.setImageResource(R.drawable.mascot_wake);
        wakeMascot.setScaleType(ImageView.ScaleType.FIT_CENTER);
        heroContent.addView(wakeMascot, dp(activity, 70), dp(activity, 70));
        hero.addView(heroContent, -1, -1);
        body.addView(hero, -1, dp(activity, 98));
        gap(body, 12);

        // 2. Today / Active challenge card
        LinearLayout activeCard = column(activity);
        activeCard.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 16));
        activeCard.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
        LinearLayout activeHead = row(activity);
        weight(activeHead, text(activity, "今日早起挑战", 14, INK, true));
        activeBadge = buildBadge(activity);
        activeHead.addView(activeBadge);
        activeCard.addView(activeHead);
        gap(activeCard, 8);

        statusView = text(activity, "", 13, INK_SUB, false);
        statusView.setLineSpacing(dp(activity, 3), 1.16f);
        activeCard.addView(statusView, -1, -2);

        taskProgressBar = new CapsuleBar(activity);
        taskProgressBar.setColors(isDark() ? 0xff46361a : 0xfff5e3bc, AMBER);
        taskProgressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(activity, 8));
        barLp.topMargin = dp(activity, 10);
        activeCard.addView(taskProgressBar, barLp);

        taskButton = primaryButton(activity, "");
        taskButton.setOnClickListener(v -> {
            tapHaptic(v);
            act();
        });
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-1, -2);
        btnLp.topMargin = dp(activity, 12);
        activeCard.addView(taskButton, btnLp);

        statusBanner = text(activity, "", 13, INK, true);
        statusBanner.setGravity(Gravity.CENTER);
        statusBanner.setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12));
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(-1, -2);
        bannerLp.topMargin = dp(activity, 12);
        activeCard.addView(statusBanner, bannerLp);
        body.addView(activeCard, -1, -2);
        gap(body, 12);

        // 3. Fixed daily early wake rule card
        fixedCard = column(activity);
        fixedCard.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 16));
        fixedCard.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
        LinearLayout fixedHead = row(activity);
        weight(fixedHead, text(activity, "固定早起时间", 14, INK, true));
        fixedBadge = buildBadge(activity);
        fixedHead.addView(fixedBadge);
        fixedCard.addView(fixedHead);
        gap(fixedCard, 6);

        fixedDesc = text(activity, "", 12, INK_SUB, false);
        fixedDesc.setLineSpacing(dp(activity, 3), 1.16f);
        fixedCard.addView(fixedDesc, -1, -2);
        gap(fixedCard, 12);

        fixedButton = secondaryButton(activity, "设置固定时间");
        fixedButton.setOnClickListener(v -> {
            tapHaptic(v);
            showFixedEditor();
        });
        fixedCard.addView(fixedButton, -1, -2);
        body.addView(fixedCard, -1, -2);
        gap(body, 12);

        // 4. Tomorrow & per-day override card
        tomorrowCard = column(activity);
        tomorrowCard.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 16));
        tomorrowCard.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
        LinearLayout tomorrowHead = row(activity);
        weight(tomorrowHead, text(activity, "单日时间设置", 14, INK, true));
        tomorrowBadge = buildBadge(activity);
        tomorrowHead.addView(tomorrowBadge);
        tomorrowCard.addView(tomorrowHead);
        gap(tomorrowCard, 6);

        tomorrowDesc = text(activity, "", 12, INK_SUB, false);
        tomorrowDesc.setLineSpacing(dp(activity, 3), 1.16f);
        tomorrowCard.addView(tomorrowDesc, -1, -2);

        overrideList = column(activity);
        overrideList.setVisibility(View.GONE);
        LinearLayout.LayoutParams ovLp = new LinearLayout.LayoutParams(-1, -2);
        ovLp.topMargin = dp(activity, 10);
        tomorrowCard.addView(overrideList, ovLp);
        gap(tomorrowCard, 12);

        LinearLayout dayActions = row(activity);
        planButton = secondaryButton(activity, "设置明天");
        planButton.setOnClickListener(v -> {
            tapHaptic(v);
            ZoneId z = ZoneId.systemDefault();
            showDayEditor(EarlyWakeChallenge.date(System.currentTimeMillis(), z).plusDays(1));
        });
        weight(dayActions, planButton);
        space(dayActions, 8);
        pickDateButton = secondaryButton(activity, "选择日期");
        pickDateButton.setOnClickListener(v -> {
            tapHaptic(v);
            pickFutureDate();
        });
        weight(dayActions, pickDateButton);
        tomorrowCard.addView(dayActions, -1, -2);
        body.addView(tomorrowCard, -1, -2);
        gap(body, 14);

        // 5. Week check-in strip
        weekSection = column(activity);
        weekSection.addView(text(activity, "本周打卡", 13, INK_SUB, true));
        gap(weekSection, 8);
        weekWrap = column(activity);
        weekSection.addView(weekWrap);
        gap(weekSection, 14);
        body.addView(weekSection, -1, -2);

        // 5. Recent 7 days card
        historySection = column(activity);
        historySection.addView(text(activity, "近 7 天记录", 13, INK_SUB, true));
        gap(historySection, 8);
        historyCard = column(activity);
        historyCard.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 16));
        historyCard.setPadding(dp(activity, 14), dp(activity, 4), dp(activity, 14), dp(activity, 4));
        historySection.addView(historyCard);
        body.addView(historySection, -1, -2);

        panel = bottomSheet(activity, "早起挑战", null, body, true,
                "早起挑战",
                "可固定每日早起时间（" + EarlyWakeChallenge.targetRangeLabel()
                        + "），也可单独调整未来某一天；次日在 ±" + EarlyWakeChallenge.DEFAULT_MARGIN
                        + " 分钟窗口内打卡并于 15 分钟内完成任务，即可手动领取 "
                        + EarlyWakeChallenge.REWARD_MINUTES + " 分钟可用时长。");
        refresh(System.currentTimeMillis());
    }

    void afterSleepUnlock(long now, ZoneId zone) {
        var plan = state.earlyWake.forAction(now, zone);
        if (plan == null) return;
        switch (plan.status(now)) {
            case OPEN, WORKING, READY, COMPLETED -> show();
            default -> { }
        }
    }

    void refresh(long now) {
        if (scanningTask != null && scanningTask.status(now) != WORKING) closeScanner();
        if (panel == null || !panel.isShowing()) return;
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = EarlyWakeChallenge.date(now, zone);
        var plan = state.earlyWake.forAction(now, zone);
        var status = plan == null ? null : plan.status(now);
        boolean locked = state.isSleepLocked(now, zone);
        boolean layFlat = state.isLayFlat();
        long pendingMs = state.pendingEarlyWakeMs(now, zone);
        int streak = wakeStreak(state, today, now);
        var fixed = state.earlyWake.fixedRule();
        LocalDate tomorrowDay = today.plusDays(1);
        var tomorrow = state.earlyWake.effectivePlan(tomorrowDay);
        boolean tomorrowOverridden = state.earlyWake.isOverridden(tomorrowDay);

        MainActivity.setTextIfChanged(heroTitle, "连续早起 " + streak + " 天");
        String heroLine = plan != null
                ? time(plan.opensAt, plan.zone) + "–" + time(plan.closesAt, plan.zone) + " · " + plan.task.label
                : tomorrow != null
                ? "明日 " + clock(tomorrow.targetMinute) + (tomorrowOverridden ? "（单独）" : "（固定）") + " · " + tomorrow.task.label
                : "早起范围 " + EarlyWakeChallenge.targetRangeLabel() + " · ±"
                        + EarlyWakeChallenge.DEFAULT_MARGIN + "分 · +" + EarlyWakeChallenge.REWARD_MINUTES + " 分";
        MainActivity.setTextIfChanged(heroSub, heroLine);

        String badgeText;
        int badgeBg;
        int badgeFg;
        if (plan == null || status == null) {
            badgeText = "未设置";
            badgeBg = BLUE_DISABLED_BG;
            badgeFg = BLUE_DISABLED_TEXT;
        } else {
            switch (status) {
                case WAITING -> { badgeText = "等待开放"; badgeBg = BLUE_SOFT; badgeFg = BLUE; }
                case OPEN -> { badgeText = "可打卡"; badgeBg = AMBER_SOFT; badgeFg = AMBER; }
                case WORKING -> { badgeText = "进行中"; badgeBg = AMBER_SOFT; badgeFg = AMBER; }
                case READY -> { badgeText = "待领奖励"; badgeBg = GREEN_SOFT; badgeFg = GREEN; }
                case CLAIMED, COMPLETED -> { badgeText = "已达标"; badgeBg = GREEN_SOFT; badgeFg = GREEN; }
                case MISSED -> { badgeText = "错过打卡"; badgeBg = RED_SOFT; badgeFg = RED; }
                case EXPIRED -> { badgeText = "任务超时"; badgeBg = RED_SOFT; badgeFg = RED; }
                default -> { badgeText = "未设置"; badgeBg = BLUE_DISABLED_BG; badgeFg = BLUE_DISABLED_TEXT; }
            }
        }
        styleBadge(activity, activeBadge, badgeText, badgeBg, badgeFg);

        String detail = plan == null
                ? "今日暂无早起挑战计划。\n前一天确认明日计划后，即可在设定起床窗口内打卡并完成清醒任务。"
                : clock(plan.targetMinute) + " 目标（" + time(plan.opensAt, plan.zone) + "–" + time(plan.closesAt, plan.zone)
                        + "） · " + plan.task.label + "\n" + caption(state, now, zone);
        String action = "";
        boolean enabled = true;
        if (status == OPEN) {
            action = "立即打卡";
        } else if (status == WORKING) {
            taskProgressBar.setVisibility(View.VISIBLE);
            float progress = switch (plan.task) {
                case WALK -> Math.max(0.06f, (float) plan.steps / EarlyWakeChallenge.GOAL_STEPS);
                case SCAN -> Math.max(0.06f, Math.min(1f,
                        (float) (plan.deadline() - now) / EarlyWakeChallenge.TASK_DURATION));
            };
            taskProgressBar.setColors(isDark() ? 0xff46361a : 0xfff5e3bc, AMBER);
            taskProgressBar.setProgress(progress);
            switch (plan.task) {
                case WALK -> detail += "\n从打卡后开始走动，系统会记录步数。";
                case SCAN -> action = "扫描绑定的二维码";
            }
            detail += "\n任务剩余 " + countdown(plan.deadline() - now);
        } else {
            taskProgressBar.setVisibility(View.GONE);
        }
        if (action.isEmpty() && status != WORKING && pendingMs > 0L && !locked && !layFlat) {
            action = "领取早起奖励 (+" + pendingMs / FocusState.MINUTE + " 分钟)";
        }

        MainActivity.setTextIfChanged(statusView, detail);
        if (!action.isEmpty()) {
            taskButton.setVisibility(View.VISIBLE);
            MainActivity.setTextIfChanged(taskButton, action);
            taskButton.setEnabled(enabled);
            taskButton.setBackground(enabled ? touch(activity, BLUE, 14) : shape(activity, BLUE_DISABLED_BG, 14));
            taskButton.setTextColor(enabled ? ON_ACCENT : BLUE_DISABLED_TEXT);
            statusBanner.setVisibility(View.GONE);
        } else {
            taskButton.setVisibility(View.GONE);
            statusBanner.setVisibility(View.VISIBLE);
            String bTxt;
            if (locked && pendingMs > 0L) {
                bTxt = "早睡锁机结束后可领取奖励";
                statusBanner.setBackground(cardBg(activity, BLUE_SOFT, blueStroke(), 14));
                statusBanner.setTextColor(BLUE);
            } else if (layFlat && (pendingMs > 0L || status == COMPLETED)) {
                bTxt = "躺平模式今日暂停兑换";
                statusBanner.setBackground(shape(activity, BLUE_DISABLED_BG, 14));
                statusBanner.setTextColor(BLUE_DISABLED_TEXT);
            } else if (status == CLAIMED) {
                bTxt = "今日早起奖励已领取 +" + EarlyWakeChallenge.rewardMinutes(plan.marginMinutes) + " 分 ✓";
                statusBanner.setBackground(shape(activity, GREEN_SOFT, 14));
                statusBanner.setTextColor(GREEN);
            } else if (status == COMPLETED) {
                bTxt = "今日早起挑战已达标 ✓";
                statusBanner.setBackground(shape(activity, GREEN_SOFT, 14));
                statusBanner.setTextColor(GREEN);
            } else if (status == MISSED || status == EXPIRED) {
                bTxt = status == MISSED ? "已错过今日打卡窗口" : "清醒任务已超时";
                statusBanner.setBackground(shape(activity, RED_SOFT, 14));
                statusBanner.setTextColor(RED);
            } else if (status == WAITING) {
                bTxt = "已排期 · " + time(plan.opensAt, plan.zone) + " 开放打卡";
                statusBanner.setBackground(cardBg(activity, BLUE_SOFT, blueStroke(), 14));
                statusBanner.setTextColor(BLUE);
            } else if (status == WORKING) {
                bTxt = "走动即可自动计步 · 满 40 步自动完成";
                statusBanner.setBackground(cardBg(activity, AMBER_SOFT, amberStroke(), 14));
                statusBanner.setTextColor(AMBER);
            } else {
                bTxt = "确认明日计划后，将于明日对应时段开放打卡";
                statusBanner.setBackground(shape(activity, BLUE_DISABLED_BG, 14));
                statusBanner.setTextColor(BLUE_DISABLED_TEXT);
            }
            MainActivity.setTextIfChanged(statusBanner, bTxt);
        }

        fixedCard.setVisibility(locked ? View.GONE : View.VISIBLE);
        tomorrowCard.setVisibility(locked ? View.GONE : View.VISIBLE);
        weekSection.setVisibility(locked ? View.GONE : View.VISIBLE);
        historySection.setVisibility(locked ? View.GONE : View.VISIBLE);

        if (!locked) {
            if (fixed != null) {
                boolean pendingEffective = fixed.effectiveFrom.isAfter(today);
                styleBadge(activity, fixedBadge,
                        pendingEffective ? "明日起生效" : "每日 " + clock(fixed.targetMinute),
                        GREEN_SOFT, GREEN);
                var sample = fixed.planFor(tomorrowDay);
                MainActivity.setTextIfChanged(fixedDesc,
                        "每日 " + clock(fixed.targetMinute) + "（" + time(sample.opensAt, sample.zone) + "–"
                                + time(sample.closesAt, sample.zone) + "）· " + fixed.task.label
                                + "\n自 " + fixed.effectiveFrom.getMonthValue() + "月" + fixed.effectiveFrom.getDayOfMonth()
                                + "日 起自动生效，可在下方单独调整某一天。");
                MainActivity.setTextIfChanged(fixedButton, "修改固定时间");
                fixedButton.setBackground(touchCard(activity, CARD, BORDER, 14));
                fixedButton.setTextColor(INK);
            } else {
                styleBadge(activity, fixedBadge, "未设置", AMBER_SOFT, AMBER);
                MainActivity.setTextIfChanged(fixedDesc,
                        "设定固定时间后，明日起每日自动按该时间生成挑战（范围 "
                                + EarlyWakeChallenge.targetRangeLabel() + "）。");
                MainActivity.setTextIfChanged(fixedButton, "设置固定时间");
                fixedButton.setBackground(touch(activity, BLUE, 14));
                fixedButton.setTextColor(ON_ACCENT);
            }

            if (tomorrowOverridden && tomorrow != null) {
                styleBadge(activity, tomorrowBadge, "明日已单独设", BLUE_SOFT, BLUE);
                MainActivity.setTextIfChanged(tomorrowDesc,
                        "明日 " + clock(tomorrow.targetMinute) + "（" + time(tomorrow.opensAt, tomorrow.zone) + "–"
                                + time(tomorrow.closesAt, tomorrow.zone) + "）· " + tomorrow.task.label
                                + " · +" + EarlyWakeChallenge.rewardMinutes(tomorrow.marginMinutes) + " 分钟");
                MainActivity.setTextIfChanged(planButton, "修改明天");
                planButton.setBackground(touchCard(activity, CARD, BORDER, 14));
                planButton.setTextColor(INK);
            } else if (tomorrow != null) {
                styleBadge(activity, tomorrowBadge, "明日跟随固定", GREEN_SOFT, GREEN);
                MainActivity.setTextIfChanged(tomorrowDesc,
                        "明日将按固定时间 " + clock(tomorrow.targetMinute) + "（"
                                + time(tomorrow.opensAt, tomorrow.zone) + "–"
                                + time(tomorrow.closesAt, tomorrow.zone) + "）执行，也可单独调整。");
                MainActivity.setTextIfChanged(planButton, "单独改明天");
                planButton.setBackground(touchCard(activity, CARD, BORDER, 14));
                planButton.setTextColor(INK);
            } else {
                styleBadge(activity, tomorrowBadge, "待设置", AMBER_SOFT, AMBER);
                MainActivity.setTextIfChanged(tomorrowDesc,
                        "暂未设置明日挑战。可单独设置明天或选择任意未来日期（"
                                + EarlyWakeChallenge.targetRangeLabel() + "）。");
                MainActivity.setTextIfChanged(planButton, "设置明天");
                planButton.setBackground(touch(activity, BLUE, 14));
                planButton.setTextColor(ON_ACCENT);
            }

            var overrides = state.earlyWake.upcomingOverrides(today);
            StringBuilder ovKey = new StringBuilder();
            for (var o : overrides) {
                ovKey.append(o.day).append(':').append(o.targetMinute).append(':').append(o.task.name()).append(';');
            }
            String visualKey = today + "|" + (status == null ? "NONE" : status.name())
                    + "|" + (fixed == null ? -1 : fixed.targetMinute)
                    + "|" + (fixed == null ? "" : fixed.effectiveFrom)
                    + "|" + (tomorrow == null ? 0 : tomorrow.targetMinute)
                    + "|" + tomorrowOverridden
                    + "|" + ovKey
                    + "|" + pendingMs + "|" + streak + "|" + layFlat;
            if (!visualKey.equals(lastVisualKey)) {
                lastVisualKey = visualKey;
                rebuildOverrideList(overrides);
                weekWrap.removeAllViews();
                weekWrap.addView(weekWakeStrip(activity, state, today, now));
                rebuildHistoryCard(today, now);
            }
        }
    }

    private void rebuildOverrideList(java.util.List<EarlyWakeChallenge.Plan> overrides) {
        overrideList.removeAllViews();
        if (overrides.isEmpty()) {
            overrideList.setVisibility(View.GONE);
            return;
        }
        overrideList.setVisibility(View.VISIBLE);
        overrideList.addView(text(activity, "已单独设置的未来日期", 11, MUTED, true));
        gap(overrideList, 6);
        int limit = Math.min(overrides.size(), 5);
        for (int i = 0; i < limit; i++) {
            var ov = overrides.get(i);
            LinearLayout item = row(activity);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setBackground(touchCard(activity, CARD, BORDER, 12));
            item.setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 9));
            String dayStr = ov.day.getMonthValue() + "月" + ov.day.getDayOfMonth()
                    + "日（周" + WEEK_DAYS[ov.day.getDayOfWeek().getValue() - 1] + "）";
            LinearLayout left = column(activity);
            left.addView(text(activity, dayStr + " · " + clock(ov.targetMinute), 13, INK, true));
            gap(left, 2);
            left.addView(text(activity, time(ov.opensAt, ov.zone) + "–" + time(ov.closesAt, ov.zone)
                    + " · " + ov.task.label, 11, MUTED, false));
            weight(item, left);
            TextView editPill = buildBadge(activity);
            styleBadge(activity, editPill, "调整", BLUE_SOFT, BLUE);
            item.addView(editPill);
            item.setOnClickListener(v -> {
                tapHaptic(v);
                showDayEditor(ov.day);
            });
            overrideList.addView(item, -1, -2);
            if (i < limit - 1) gap(overrideList, 6);
        }
    }

    private void rebuildHistoryCard(LocalDate today, long now) {
        historyCard.removeAllViews();
        for (int i = 0; i < 7; i++) {
            LocalDate day = today.minusDays(i);
            var plan = state.earlyWake.on(day);
            String dateLabel = (i == 0 ? "今天 · " : "") + day.getMonthValue() + "月" + day.getDayOfMonth()
                    + "日 · 周" + WEEK_DAYS[day.getDayOfWeek().getValue() - 1];
            String subLabel = plan == null ? "未设定早起计划"
                    : clock(plan.targetMinute) + " · " + plan.task.label
                    + " · +" + EarlyWakeChallenge.rewardMinutes(plan.marginMinutes) + "分";

            String badgeLabel;
            int bg;
            int fg;
            if (plan == null) {
                badgeLabel = "未设置";
                bg = CARD;
                fg = MUTED;
            } else {
                switch (plan.status(now)) {
                    case READY, CLAIMED, COMPLETED -> {
                        badgeLabel = state.earlySleepWakeDates.contains(day.toString()) ? "作息达标" : "早起达标";
                        bg = GREEN_SOFT;
                        fg = GREEN;
                    }
                    case MISSED -> { badgeLabel = "错过打卡"; bg = RED_SOFT; fg = RED; }
                    case EXPIRED -> { badgeLabel = "任务超时"; bg = RED_SOFT; fg = RED; }
                    case WORKING -> { badgeLabel = "进行中"; bg = AMBER_SOFT; fg = AMBER; }
                    default -> { badgeLabel = "待打卡"; bg = BLUE_SOFT; fg = BLUE; }
                }
            }

            LinearLayout rowView = row(activity);
            rowView.setGravity(Gravity.CENTER_VERTICAL);
            rowView.setPadding(0, dp(activity, 10), 0, dp(activity, 10));
            LinearLayout leftCol = column(activity);
            leftCol.addView(text(activity, dateLabel, 13, INK, true));
            gap(leftCol, 2);
            leftCol.addView(text(activity, subLabel, 11, MUTED, false));
            weight(rowView, leftCol);
            TextView pill = buildBadge(activity);
            styleBadge(activity, pill, badgeLabel, bg, fg);
            rowView.addView(pill);
            historyCard.addView(rowView, -1, -2);

            if (i < 6) {
                View divider = new View(activity);
                divider.setBackgroundColor(LINE);
                historyCard.addView(divider, -1, 1);
            }
        }
    }

    private void act() {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        var plan = state.earlyWake.forAction(now, zone);
        if (plan != null && plan.status(now) == OPEN) {
            withTaskPermission(plan.task, () -> {
                if (activePanel() && plan.checkIn(System.currentTimeMillis())) onChanged.run();
                refresh(System.currentTimeMillis());
            });
            return;
        }
        if (plan != null && plan.status(now) == WORKING) {
            if (plan.task == EarlyWakeChallenge.Task.SCAN) {
                withTaskPermission(plan.task, () -> {
                    if (!activePanel() || plan.status(System.currentTimeMillis()) != WORKING) return;
                    scan("扫描绑定的二维码", plan, payload -> {
                        if (!plan.scan(EarlyWakeChallenge.digest(payload), System.currentTimeMillis(), state.isLayFlat())) return false;
                        onChanged.run();
                        return true;
                    });
                });
            }
        } else if (!state.isSleepLocked(now, zone)) {
            long reward = state.claimEarlyWake(now, zone);
            if (reward > 0L) {
                onChanged.run();
                toast("已兑换 " + reward / FocusState.MINUTE + " 分钟");
            }
        }
        refresh(System.currentTimeMillis());
    }

    private boolean activePanel() {
        return panel != null && panel.isShowing();
    }

    boolean isShowing() {
        return activePanel() || (editor != null && editor.isShowing());
    }

    private void pickFutureDate() {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        if (state.isSleepLocked(now, zone)) return;
        LocalDate tomorrow = EarlyWakeChallenge.date(now, zone).plusDays(1);
        DatePickerDialog picker = new DatePickerDialog(activity, (view, year, month, dayOfMonth) -> {
            LocalDate picked = LocalDate.of(year, month + 1, dayOfMonth);
            if (!picked.isAfter(EarlyWakeChallenge.date(System.currentTimeMillis(), zone))) {
                toast("仅支持单独设置未开始的未来日期");
                return;
            }
            showDayEditor(picked);
        }, tomorrow.getYear(), tomorrow.getMonthValue() - 1, tomorrow.getDayOfMonth());
        picker.getDatePicker().setMinDate(tomorrow.atStartOfDay(zone).toInstant().toEpochMilli());
        picker.show();
    }

    private void showFixedEditor() {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        if (state.isSleepLocked(now, zone)) return;
        var current = state.earlyWake.fixedRule();
        LocalDate previewDay = EarlyWakeChallenge.date(now, zone).plusDays(1);
        int defaultTarget = current != null
                ? current.targetMinute
                : EarlyWakeChallenge.clampTargetMinute(state.sleepEnd);
        EarlyWakeChallenge.Task defaultTask = current != null ? current.task : EarlyWakeChallenge.Task.WALK;
        String defaultDigest = current != null ? current.qrDigest : "";
        showScheduleEditor(true, previewDay, defaultTarget, defaultTask, defaultDigest, current != null);
    }

    private void showDayEditor(LocalDate day) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        if (state.isSleepLocked(now, zone)) return;
        if (day == null || !day.isAfter(EarlyWakeChallenge.date(now, zone))) {
            toast("仅支持单独设置未开始的未来日期");
            return;
        }
        var existing = state.earlyWake.on(day);
        var effective = state.earlyWake.effectivePlan(day);
        var previous = state.earlyWake.lastBefore(day);
        int defaultTarget = effective != null
                ? EarlyWakeChallenge.clampTargetMinute(effective.targetMinute)
                : previous != null
                ? EarlyWakeChallenge.clampTargetMinute(previous.targetMinute)
                : EarlyWakeChallenge.clampTargetMinute(state.sleepEnd);
        EarlyWakeChallenge.Task defaultTask = effective != null
                ? effective.task
                : previous != null ? previous.task : EarlyWakeChallenge.Task.WALK;
        String defaultDigest = effective != null
                ? effective.qrDigest
                : previous != null ? previous.qrDigest : "";
        showScheduleEditor(false, day, defaultTarget, defaultTask, defaultDigest, existing != null);
    }

    private void showScheduleEditor(boolean isFixed, LocalDate day, int initialTarget,
                                    EarlyWakeChallenge.Task initialTask, String initialDigest,
                                    boolean hasExisting) {
        ZoneId zone = ZoneId.systemDefault();
        int margin = EarlyWakeChallenge.DEFAULT_MARGIN;
        int[] target = {EarlyWakeChallenge.clampTargetMinute(initialTarget)};
        EarlyWakeChallenge.Task[] task = {initialTask};
        String[] digest = {initialDigest == null ? "" : initialDigest};

        LinearLayout body = column(activity);

        // 1. Big wake clock selector card
        LinearLayout clockCard = column(activity);
        clockCard.setBackground(touchCard(activity, SURFACE_SUBTLE, BORDER, 16));
        clockCard.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        LinearLayout clockHead = row(activity);
        String dayTitle = isFixed
                ? "固定每日早起（" + EarlyWakeChallenge.targetRangeLabel() + "）"
                : day.getMonthValue() + "月" + day.getDayOfMonth() + "日（周"
                        + WEEK_DAYS[day.getDayOfWeek().getValue() - 1] + "）· "
                        + EarlyWakeChallenge.targetRangeLabel();
        weight(clockHead, text(activity, dayTitle, 13, INK_SUB, true));
        TextView useWakeTime = buildBadge(activity);
        boolean sleepEndAllowed = EarlyWakeChallenge.isValidTargetMinute(state.sleepEnd);
        styleBadge(activity, useWakeTime,
                sleepEndAllowed ? "沿用作息 " + clock(state.sleepEnd) : "限制 " + EarlyWakeChallenge.targetRangeLabel(),
                BLUE_SOFT, BLUE);
        clockHead.addView(useWakeTime);
        clockCard.addView(clockHead);
        gap(clockCard, 6);

        LinearLayout clockMain = row(activity);
        clockMain.setGravity(Gravity.CENTER_VERTICAL);
        TextView bigClock = text(activity, clock(target[0]), 26, INK, true);
        weight(clockMain, bigClock);
        TextView editClockPill = text(activity, "调整时间", 12, BLUE, true);
        editClockPill.setBackground(touchCard(activity, CARD, BORDER, 10));
        editClockPill.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
        clockMain.addView(editClockPill);
        clockCard.addView(clockMain);
        body.addView(clockCard, -1, -2);
        gap(body, 14);

        // 2. Awake task cards
        body.addView(text(activity, "清醒任务", 13, INK_SUB, true));
        gap(body, 8);
        LinearLayout tasks = column(activity);
        body.addView(tasks, -1, -2);
        TextView bindCode = secondaryButton(activity, "");
        body.addView(bindCode, -1, -2);
        gap(body, 12);

        // 3. Summary preview box
        LinearLayout summaryBox = column(activity);
        summaryBox.setBackground(cardBg(activity, BLUE_SOFT, blueStroke(), 14));
        summaryBox.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        TextView summary = text(activity, "", 13, BLUE, false);
        summary.setLineSpacing(dp(activity, 3), 1.16f);
        summaryBox.addView(summary, -1, -2);
        body.addView(summaryBox, -1, -2);
        gap(body, 12);

        TextView save = primaryButton(activity, isFixed ? "保存固定时间" : "保存此日设置");
        body.addView(save, -1, -2);

        TextView removeBtn = null;
        if (hasExisting) {
            gap(body, 8);
            String removeLabel = isFixed ? "关闭固定早起时间"
                    : state.earlyWake.fixedRule() != null && state.earlyWake.fixedRule().appliesTo(day)
                    ? "恢复跟随固定时间" : "取消此日计划";
            removeBtn = secondaryButton(activity, removeLabel);
            removeBtn.setTextColor(RED);
            body.addView(removeBtn, -1, -2);
        }

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            MainActivity.setTextIfChanged(bigClock, clock(target[0]));
            var draft = new EarlyWakeChallenge.Plan(day, zone, target[0], margin, task[0], digest[0]);
            String header = isFixed
                    ? "自明日起每日生效 · 目标 " + clock(target[0])
                            + "\n" + time(draft.opensAt, zone) + "–" + time(draft.closesAt, zone) + " 打卡"
                            + "\n" + task[0].label + " · 奖励 " + EarlyWakeChallenge.REWARD_MINUTES + " 分钟"
                            + "\n可随时单独调整某一天的时间"
                    : planDetail(draft);
            summary.setText(header);

            tasks.removeAllViews();
            for (var option : EarlyWakeChallenge.Task.values()) {
                boolean selected = task[0] == option;
                LinearLayout optCard = row(activity);
                optCard.setGravity(Gravity.CENTER_VERTICAL);
                optCard.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
                optCard.setBackground(selected
                        ? cardBg(activity, BLUE_SOFT, BLUE, 14)
                        : touchCard(activity, SURFACE_SUBTLE, BORDER, 14));

                FrameLayout iconTile = new FrameLayout(activity);
                iconTile.setBackground(shape(activity, selected ? BLUE : CARD, 10));
                ImageView iv = iconView(activity, taskIconRes(option), 18, selected ? ON_ACCENT : BLUE);
                iconTile.addView(iv, new FrameLayout.LayoutParams(dp(activity, 18), dp(activity, 18), Gravity.CENTER));
                optCard.addView(iconTile, dp(activity, 34), dp(activity, 34));
                space(optCard, 10);

                LinearLayout midCol = column(activity);
                midCol.addView(text(activity, option.label, 14, selected ? BLUE : INK, true));
                gap(midCol, 2);
                midCol.addView(text(activity, taskDescription(option), 11, MUTED, false));
                weight(optCard, midCol);

                if (selected) {
                    space(optCard, 8);
                    optCard.addView(iconView(activity, R.drawable.ic_check, 16, BLUE));
                }
                optCard.setOnClickListener(v -> {
                    tapHaptic(v);
                    task[0] = option;
                    render[0].run();
                });
                tasks.addView(optCard, -1, -2);
                gap(tasks, 8);
            }
            bindCode.setVisibility(task[0] == EarlyWakeChallenge.Task.SCAN ? View.VISIBLE : View.GONE);
            bindCode.setText(digest[0].isEmpty() ? "绑定远离床铺的二维码" : "二维码已绑定 · 点击重扫");
        };

        View.OnClickListener pickTime = v -> {
            tapHaptic(v);
            FocusSheets.pickSleepEndClock(activity, target[0], minute -> {
                if (!EarlyWakeChallenge.isValidTargetMinute(minute)) {
                    toast("早起时间需在 " + EarlyWakeChallenge.targetRangeLabel() + " 之间");
                    return;
                }
                target[0] = minute;
                render[0].run();
            });
        };
        clockCard.setOnClickListener(pickTime);
        editClockPill.setOnClickListener(pickTime);
        useWakeTime.setOnClickListener(v -> {
            tapHaptic(v);
            if (!EarlyWakeChallenge.isValidTargetMinute(state.sleepEnd)) {
                toast("当前作息起床时间超出早起规则（" + EarlyWakeChallenge.targetRangeLabel() + "）");
                return;
            }
            target[0] = state.sleepEnd;
            render[0].run();
        });
        bindCode.setOnClickListener(v -> withTaskPermission(EarlyWakeChallenge.Task.SCAN, () -> {
            if (editor == null || !editor.isShowing()) return;
            scan("绑定清醒任务二维码", null, payload -> {
                if (editor == null || !editor.isShowing()) return false;
                digest[0] = EarlyWakeChallenge.digest(payload);
                render[0].run();
                return true;
            });
        }));
        render[0].run();
        String sheetTitle = isFixed ? "固定早起时间" : "单独设置 · " + day.getMonthValue() + "月" + day.getDayOfMonth() + "日";
        editor = bottomSheet(activity, sheetTitle, null, body, true,
                "早起规则", "仅支持 " + EarlyWakeChallenge.targetRangeLabel() + " 内的时间；固定时间自明日起生效，未开始的未来日期可单独调整。");
        if (removeBtn != null) {
            removeBtn.setOnClickListener(v -> {
                tapHaptic(v);
                long now = System.currentTimeMillis();
                if (isFixed) {
                    state.earlyWake.clearFixedRule();
                    toast("已关闭固定早起时间");
                } else if (!state.earlyWake.clearDayPlan(day, now, ZoneId.systemDefault())) {
                    toast("当天已开始或无单独设置");
                    return;
                } else {
                    toast(state.earlyWake.fixedRule() != null ? "已恢复跟随固定时间" : "已取消该日早起计划");
                }
                editor.dismiss();
                onChanged.run();
                refresh(now);
            });
        }
        save.setOnClickListener(v -> {
            if (!EarlyWakeChallenge.isValidTargetMinute(target[0])) {
                toast("早起时间需在 " + EarlyWakeChallenge.targetRangeLabel() + " 之间");
                return;
            }
            if (!EarlyWakeChallenge.validSettings(target[0], margin, task[0], digest[0])) {
                toast("请先绑定二维码");
                return;
            }
            withTaskPermission(task[0], () -> {
                if (editor == null || !editor.isShowing()) return;
                long confirmedAt = System.currentTimeMillis();
                ZoneId z = ZoneId.systemDefault();
                if (state.isSleepLocked(confirmedAt, z)) {
                    toast("早睡锁机期间暂不可修改");
                    return;
                }
                String qr = task[0] == EarlyWakeChallenge.Task.SCAN ? digest[0] : "";
                boolean ok = isFixed
                        ? state.earlyWake.setFixedRule(target[0], task[0], qr, confirmedAt, z)
                        : state.earlyWake.setDayPlan(day, target[0], task[0], qr, confirmedAt, z);
                if (!ok) {
                    toast(isFixed ? "无法保存固定时间" : "仅支持单独设置未开始的未来日期");
                    return;
                }
                editor.dismiss();
                onChanged.run();
                refresh(confirmedAt);
                toast(isFixed ? "已保存固定早起时间（明日起生效）" : "已保存 " + day.getMonthValue() + "月" + day.getDayOfMonth() + "日早起时间");
            });
        });
    }

    private void withTaskPermission(EarlyWakeChallenge.Task task, Runnable action) {
        String permission = null;
        if (task == EarlyWakeChallenge.Task.WALK) {
            if (EarlyWakeStepMonitor.sensorFor(activity.getSystemService(SensorManager.class)) == null) {
                toast("此设备没有可用的系统计步传感器");
                return;
            }
            if (Build.VERSION.SDK_INT >= 29) permission = Manifest.permission.ACTIVITY_RECOGNITION;
        } else if (task == EarlyWakeChallenge.Task.SCAN) {
            if (!activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA)) {
                toast("此设备没有可用的后置相机");
                return;
            }
            permission = Manifest.permission.CAMERA;
        }
        if (permission == null || activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            action.run();
        } else if (permissionAction == null) {
            permissionAction = action;
            activity.requestPermissions(new String[]{permission}, PERMISSION_REQUEST);
        }
    }

    void permissionResult(int[] results) {
        Runnable action = permissionAction;
        permissionAction = null;
        if (action == null) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) action.run();
        else toast("需要对应权限才能使用这项清醒任务");
    }

    private void scan(String title, EarlyWakeChallenge.Plan plan, Predicate<String> accept) {
        closeScanner();
        scanningTask = plan;
        scanner = new EarlyWakeScanner(activity, title, accept);
    }

    void closeScanner() {
        if (scanner == null) return;
        scanner.dismiss();
        scanner = null;
        scanningTask = null;
    }

    void destroy() {
        closeScanner();
        if (editor != null) editor.dismiss();
        if (panel != null) panel.dismiss();
        lastVisualKey = null;
    }

    private static TextView buildBadge(Context context) {
        TextView badge = text(context, "", 11, INK_SUB, true);
        badge.setSingleLine(true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4));
        return badge;
    }

    private static void styleBadge(Context context, TextView badge, String label, int bg, int fg) {
        MainActivity.setTextIfChanged(badge, label);
        badge.setBackground(shape(context, bg, 9));
        badge.setTextColor(fg);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
    }

    private static int taskIconRes(EarlyWakeChallenge.Task task) {
        return switch (task) {
            case WALK -> R.drawable.ic_steps;
            case SCAN -> R.drawable.ic_target;
        };
    }

    private static String taskDescription(EarlyWakeChallenge.Task task) {
        return switch (task) {
            case WALK -> "打卡后 15 分钟内走满 40 步自动完成";
            case SCAN -> "扫描提前绑定的远离床铺二维码";
        };
    }

    private static String planDetail(EarlyWakeChallenge.Plan plan) {
        return plan.day.getMonthValue() + "月" + plan.day.getDayOfMonth() + "日 · 目标 " + clock(plan.targetMinute)
                + "\n" + time(plan.opensAt, plan.zone) + "–" + time(plan.closesAt, plan.zone) + " 打卡"
                + "\n" + plan.task.label + " · 奖励 " + EarlyWakeChallenge.rewardMinutes(plan.marginMinutes) + " 分钟";
    }

    private static String time(long millis, ZoneId zone) {
        var t = Instant.ofEpochMilli(millis).atZone(zone);
        return clock(t.getHour() * 60 + t.getMinute());
    }

    private static int blendColor(int c1, int c2, float t) {
        int a = Math.round(((c1 >>> 24) & 0xff) * (1f - t) + ((c2 >>> 24) & 0xff) * t);
        int r = Math.round(((c1 >>> 16) & 0xff) * (1f - t) + ((c2 >>> 16) & 0xff) * t);
        int g = Math.round(((c1 >>> 8) & 0xff) * (1f - t) + ((c2 >>> 8) & 0xff) * t);
        int b = Math.round((c1 & 0xff) * (1f - t) + (c2 & 0xff) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}
