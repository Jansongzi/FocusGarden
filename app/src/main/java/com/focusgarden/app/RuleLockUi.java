package com.focusgarden.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.focusgarden.app.GardenUi.*;

final class RuleLockUi {
    private static final DateTimeFormatter UNLOCK_TIME = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA);
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA);
    private static final int[] START_DAYS = {1, 3, 7, 14, 30};
    private static final int[] EXTEND_DAYS = {1, 3, 7, 14};

    private RuleLockUi() {}

    static void showLockModeSheet(MainActivity activity, FocusState state, Runnable onChanged, Runnable onDismissBack) {
        new Panel(activity, state, onChanged, onDismissBack).show();
    }

    private static final class Panel {
        final MainActivity activity;
        final FocusState state;
        final Runnable onChanged;
        final Runnable onDismissBack;
        final LinearLayout body;
        final RuleLock lock;
        final EnumSet<RuleLock.Item> selected = EnumSet.copyOf(RuleLock.Preset.GENTLE.defaultItems);
        final Handler handler = new Handler(Looper.getMainLooper());
        Dialog sheet;
        Runnable liveRefresh;
        int days = RuleLock.Preset.GENTLE.defaultDays;

        Panel(MainActivity activity, FocusState state, Runnable onChanged, Runnable onDismissBack) {
            this.activity = activity;
            this.state = state;
            this.onChanged = onChanged;
            this.onDismissBack = onDismissBack;
            body = column(activity);
            lock = state.ruleLock;
        }

        void show() {
            render();
            sheet = bottomSheet(activity, "锁定模式", null, body, true, "锁定模式说明",
                    "选定规则与天数并经过 30 秒思考确认后，到期前不可提前解除、缩短或放宽已锁规则，但可随时追加规则或延长时间。");
            sheet.setOnDismissListener(d -> {
                stopLiveRefresh();
                FocusSheets.postReturn(activity, onDismissBack);
            });
        }

        void stopLiveRefresh() {
            if (liveRefresh != null) handler.removeCallbacks(liveRefresh);
            liveRefresh = null;
        }

        void render() {
            stopLiveRefresh();
            long now = System.currentTimeMillis();
            if (state.evaluateRuleLock(now, ZoneId.systemDefault())) onChanged.run();
            body.removeAllViews();
            if (lock.isActive(now)) renderActive(now);
            else renderSetup();
            if (body.getParent() instanceof View wrap && wrap.getParent() instanceof ScrollView scroll) {
                scroll.scrollTo(0, 0);
            }
        }

        void renderSetup() {
            LinearLayout hero = row(activity);
            hero.setBackground(cardBg(activity, BLUE_SOFT, blueStroke(), 20));
            pad(hero, 16, 16);
            hero.addView(new LockSealBadgeView(activity), dp(activity, 46), dp(activity, 46));
            space(hero, 12);
            LinearLayout copy = column(activity);
            copy.addView(text(activity, "规则锁定模式", 18, INK, true));
            gap(copy, 4);
            copy.addView(text(activity, "先选规则与天数，再冷静思考 30 秒生效", 12, INK_SUB, false));
            weight(hero, copy);
            body.addView(hero);

            gap(body, 16);
            body.addView(text(activity, "快捷方案", 14, INK, true));
            gap(body, 8);
            LinearLayout presets = row(activity);
            List<Runnable> refreshers = new ArrayList<>();
            Runnable refresh = () -> refreshers.forEach(Runnable::run);
            for (RuleLock.Preset preset : RuleLock.Preset.values()) {
                if (presets.getChildCount() > 0) space(presets, 6);
                LinearLayout card = column(activity);
                pad(card, 8, 10);
                LinearLayout heading = row(activity);
                TextView name = text(activity, preset.title, 12, INK, true);
                weight(heading, name);
                View check = iconView(activity, R.drawable.ic_check, 12, BLUE);
                heading.addView(check);
                card.addView(heading, -1, -2);
                gap(card, 4);
                card.addView(text(activity, preset.subtitle, 10, MUTED, false));
                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    tapHaptic(v);
                    selected.clear();
                    selected.addAll(preset.defaultItems);
                    days = preset.defaultDays;
                    refresh.run();
                });
                refreshers.add(() -> {
                    boolean matches = preset.defaultDays == days && preset.defaultItems.equals(selected);
                    card.setSelected(matches);
                    card.setBackground(touchCard(activity, matches ? BLUE_SOFT : SURFACE_SUBTLE,
                            matches ? blueStroke() : BORDER, 14));
                    name.setTextColor(matches ? BLUE : INK);
                    check.setVisibility(matches ? View.VISIBLE : View.INVISIBLE);
                });
                weight(presets, card);
            }
            body.addView(presets);

            gap(body, 16);
            LinearLayout durationHead = row(activity);
            weight(durationHead, text(activity, "锁定时长", 14, INK, true));
            TextView unlock = chip(activity, "", BLUE_SOFT, BLUE);
            durationHead.addView(unlock);
            body.addView(durationHead);
            refreshers.add(() -> unlock.setText("解锁于 " + formatUnlockTime(
                    System.currentTimeMillis() + days * RuleLock.DAY_MS, ZoneId.systemDefault())));
            for (int r = 0; r < 2; r++) {
                gap(body, 8);
                LinearLayout durationRow = row(activity);
                for (int c = 0; c < 3; c++) {
                    if (c > 0) space(durationRow, 8);
                    int index = r * 3 + c;
                    boolean custom = index == START_DAYS.length;
                    int option = custom ? 0 : START_DAYS[index];
                    TextView button = pillButton(activity, "", SURFACE_SUBTLE, INK_SUB, 12, 38);
                    refreshers.add(() -> {
                        boolean chosen = custom ? !isStandardDays(days) : option == days;
                        button.setText(custom ? (chosen ? "自定 " + days + " 天" : "自定") : option + " 天");
                        button.setSelected(chosen);
                        button.setTextColor(chosen ? BLUE : INK_SUB);
                        button.setBackground(touchCard(activity, chosen ? BLUE_SOFT : SURFACE_SUBTLE,
                                chosen ? blueStroke() : BORDER, 12));
                    });
                    button.setOnClickListener(v -> {
                        tapHaptic(v);
                        if (custom) {
                            FocusSheets.askNumberSheet(activity, "自定义锁定天数", "1 到 90 天", days,
                                    RuleLock.MIN_DAYS, RuleLock.MAX_DAYS, value -> {
                                        days = value;
                                        refresh.run();
                                    });
                        } else {
                            days = option;
                            refresh.run();
                        }
                    });
                    weight(durationRow, button);
                }
                body.addView(durationRow);
            }

            addGroups(activity, body, EnumSet.allOf(RuleLock.Item.class), selected, refreshers, refresh);
            gap(body, 14);
            body.addView(note(activity, "锁定期间将自动禁止恢复旧备份，自动备份与导出不受影响。",
                    SURFACE_SUBTLE, BORDER, INK_SUB));
            gap(body, 12);
            TextView start = primaryButton(activity, "");
            start.setOnClickListener(v -> {
                if (selected.isEmpty()) return;
                tapHaptic(v);
                confirm(selected, days, false, null);
            });
            refreshers.add(() -> {
                styleAction(start, !selected.isEmpty());
                start.setText("开启锁定模式 · 已选 " + selected.size() + " 项 / " + days + " 天");
            });
            body.addView(start, -1, -2);
            refresh.run();
        }

        void renderActive(long initialNow) {
            LinearLayout hero = column(activity);
            hero.setBackground(gradientBg(activity, heroStart(), heroEnd(), 20));
            pad(hero, 16, 16);
            elevate(hero, 5);
            int sheen = withAlpha(ON_ACCENT, 42);
            LinearLayout heading = row(activity);
            LinearLayout badge = row(activity);
            badge.setBackground(shape(activity, sheen, 10));
            pad(badge, 8, 5);
            badge.addView(iconView(activity, R.drawable.ic_lock, 12, ON_ACCENT));
            space(badge, 5);
            badge.addView(text(activity, "锁定模式生效中", 12, ON_ACCENT, true));
            heading.addView(badge);
            space(heading, 8);
            TextView totals = text(activity,
                    "已锁 " + lock.lockedCount(initialNow) + " 项 · 共 " + lock.totalDays + " 天", 11, ON_ACCENT, true);
            totals.setGravity(Gravity.END);
            weight(heading, totals);
            hero.addView(heading);
            gap(hero, 16);

            TextView clock = centered(activity, "", 28, ON_ACCENT, true);
            clock.setFontFeatureSettings("tnum");
            hero.addView(clock, -1, -2);
            ZoneId zone = ZoneId.systemDefault();
            long displayedDeadline = lock.untilMs;
            int displayedCount = lock.lockedCount(initialNow);
            gap(hero, 4);
            hero.addView(centered(activity, "将于 " + formatUnlockTime(displayedDeadline, zone) + " 自动解锁", 12,
                    ON_ACCENT, false), -1, -2);
            gap(hero, 16);
            CapsuleBar bar = new CapsuleBar(activity);
            bar.setColors(sheen, ON_ACCENT);
            hero.addView(bar, -1, dp(activity, 4));
            gap(hero, 6);
            LinearLayout dates = row(activity);
            TextView percent = centered(activity, "", 11, ON_ACCENT, true);
            TextView start = text(activity, formatDate(lock.startedAtMs, zone), 11, ON_ACCENT, false);
            TextView end = text(activity, formatDate(lock.untilMs, zone), 11, ON_ACCENT, false);
            end.setGravity(Gravity.END);
            weight(dates, start);
            weight(dates, percent);
            weight(dates, end);
            hero.addView(dates);
            body.addView(hero);

            addGroups(activity, body, lock.items(), null, null, null);
            gap(body, 12);
            body.addView(note(activity, "备份恢复保护 · 已自动开启", SURFACE_SUBTLE, BORDER, INK_SUB));
            gap(body, 16);

            body.addView(text(activity, "加严锁定", 14, INK, true));
            gap(body, 8);
            LinearLayout actions = row(activity);
            TextView extend = secondaryButton(activity, "延长锁定时长");
            TextView append = secondaryButton(activity, "追加锁定规则");
            extend.setEnabled(lock.remainingExtendableDays() > 0);
            append.setEnabled(lock.items().size() < RuleLock.Item.values().length);
            if (!extend.isEnabled()) styleAction(extend, false);
            if (!append.isEnabled()) styleAction(append, false);
            extend.setOnClickListener(v -> {
                tapHaptic(v);
                showExtend();
            });
            append.setOnClickListener(v -> {
                tapHaptic(v);
                showAppend();
            });
            weight(actions, extend);
            space(actions, 8);
            weight(actions, append);
            body.addView(actions);
            gap(body, 10);
            body.addView(centered(activity, "到期前不可提前关闭或松绑，安心专注当下。", 12, MUTED, false));

            liveRefresh = new Runnable() {
                @Override public void run() {
                    if (activity.isFinishing() || activity.isDestroyed()
                            || (sheet != null && !sheet.isShowing())) return;
                    long now = System.currentTimeMillis();
                    if (!lock.isActive(now) || lock.untilMs != displayedDeadline
                            || lock.lockedCount(now) != displayedCount) {
                        render();
                        return;
                    }
                    MainActivity.setTextIfChanged(clock, formatLiveCountdown(lock.remainingMs(now)));
                    float progress = lock.progress(now);
                    bar.setProgress(progress);
                    MainActivity.setTextIfChanged(percent, Math.round(progress * 100f) + "%");
                    handler.postDelayed(this, 1000L);
                }
            };
            liveRefresh.run();
        }

        void showExtend() {
            long now = System.currentTimeMillis();
            if (!lock.isActive(now)) {
                render();
                return;
            }
            int max = lock.remainingExtendableDays();
            if (max == 0) return;
            LinearLayout options = column(activity);
            Dialog choice = bottomSheet(activity, "延长锁定时长", "还可延长 " + max + " 天", options);
            for (int delta : EXTEND_DAYS) {
                if (delta > max) continue;
                TextView button = secondaryButton(activity, "+" + delta + " 天");
                options.addView(button, -1, -2);
                gap(options, 8);
                button.setOnClickListener(v -> {
                    tapHaptic(v);
                    confirm(Set.of(), delta, true, choice);
                });
            }
            TextView custom = secondaryButton(activity, "自定");
            options.addView(custom, -1, -2);
            custom.setOnClickListener(v -> {
                tapHaptic(v);
                FocusSheets.askNumberSheet(activity, "自定义延长天数", "1 到 " + max + " 天", 1,
                        1, max, value -> confirm(Set.of(), value, true, choice));
            });
        }

        void showAppend() {
            if (!lock.isActive(System.currentTimeMillis())) {
                render();
                return;
            }
            EnumSet<RuleLock.Item> available = EnumSet.allOf(RuleLock.Item.class);
            available.removeAll(lock.items());
            if (available.isEmpty()) return;
            EnumSet<RuleLock.Item> added = EnumSet.noneOf(RuleLock.Item.class);
            List<Runnable> refreshers = new ArrayList<>();
            Runnable refresh = () -> refreshers.forEach(Runnable::run);
            LinearLayout choices = column(activity);
            addGroups(activity, choices, available, added, refreshers, refresh);
            gap(choices, 12);
            TextView review = primaryButton(activity, "");
            choices.addView(review, -1, -2);
            refreshers.add(() -> {
                styleAction(review, !added.isEmpty());
                review.setText("核对追加规则 · 已选 " + added.size() + " 项");
            });
            refresh.run();
            Dialog choice = bottomSheet(activity, "追加锁定规则", "已锁规则将继续生效", choices);
            review.setOnClickListener(v -> {
                if (added.isEmpty()) return;
                tapHaptic(v);
                confirm(added, 0, true, choice);
            });
        }

        void confirm(Set<RuleLock.Item> items, int deltaDays, boolean strengthening, Dialog choice) {
            long now = System.currentTimeMillis();
            if (strengthening && !lock.isActive(now)) {
                if (choice != null) choice.dismiss();
                render();
                showExpiredNotice(activity);
                return;
            }
            Set<RuleLock.Item> chosen = Set.copyOf(items);
            long originalStart = lock.startedAtMs;
            long unlock = lock.untilMs + deltaDays * RuleLock.DAY_MS;
            showThinkingConfirmDialog(activity, state, chosen, deltaDays, unlock, strengthening, () -> {
                long confirmedAt = System.currentTimeMillis();
                ZoneId zone = ZoneId.systemDefault();
                boolean saved = strengthening
                        ? originalStart == lock.startedAtMs && state.strengthenRuleLock(chosen, deltaDays, confirmedAt, zone)
                        : state.activateRuleLock(chosen, deltaDays, confirmedAt, zone);
                if (choice != null) choice.dismiss();
                if (saved) {
                    // Refresh the sheet before changed() can present the newly enabled night lock.
                    render();
                    onChanged.run();
                } else {
                    onChanged.run();
                    render();
                    showExpiredNotice(activity);
                }
            });
        }
    }

    private static void addGroups(Activity activity, LinearLayout body, Set<RuleLock.Item> visible,
                                  EnumSet<RuleLock.Item> selected, List<Runnable> refreshers, Runnable refresh) {
        boolean editable = selected != null;
        for (RuleLock.Group group : RuleLock.Group.values()) {
            EnumSet<RuleLock.Item> entries = EnumSet.noneOf(RuleLock.Item.class);
            for (RuleLock.Item item : visible) {
                if (item.group == group) entries.add(item);
            }
            if (entries.isEmpty()) continue;
            gap(body, 12);
            LinearLayout card = column(activity);
            card.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 18));
            pad(card, 14, 6);
            LinearLayout header = row(activity);
            header.setMinimumHeight(dp(activity, 42));
            TextView title = text(activity, group.label, 14, INK, true);
            weight(header, title);
            if (editable) {
                TextView all = pillButton(activity, "全选", BLUE_SOFT, BLUE, 9, 34);
                header.addView(all);
                refreshers.add(() -> {
                    int count = 0;
                    for (RuleLock.Item item : entries) {
                        if (selected.contains(item)) count++;
                    }
                    title.setText(group.label + "（" + count + "/" + entries.size() + "）");
                    all.setText(count == entries.size() ? "清空" : "全选");
                });
                all.setOnClickListener(v -> {
                    tapHaptic(v);
                    if (selected.containsAll(entries)) selected.removeAll(entries);
                    else selected.addAll(entries);
                    refresh.run();
                });
            }
            card.addView(header);
            for (RuleLock.Item item : entries) {
                View divider = new View(activity);
                divider.setBackgroundColor(LINE);
                card.addView(divider, -1, dp(activity, 1));
                LinearLayout line = row(activity);
                pad(line, 0, editable ? 10 : 9);
                if (!editable) {
                    line.addView(iconView(activity, R.drawable.ic_lock, 14, BLUE));
                    space(line, 8);
                }
                LinearLayout copy = column(activity);
                copy.addView(ruleLabel(activity, item));
                if (editable) {
                    gap(copy, 3);
                    copy.addView(text(activity, item.subtitle, 11, MUTED, false));
                }
                weight(line, copy);
                space(line, 8);
                if (editable) {
                    SwitchView sw = new SwitchView(activity, selected.contains(item));
                    sw.setContentDescription(item.label);
                    sw.setOnToggleListener(on -> {
                        if (on) selected.add(item);
                        else selected.remove(item);
                        refresh.run();
                    });
                    refreshers.add(() -> sw.setChecked(selected.contains(item), true));
                    line.addView(sw);
                    line.setOnClickListener(v -> sw.performClick());
                } else {
                    line.addView(chip(activity, "锁定中", BLUE_SOFT, BLUE));
                }
                card.addView(line);
            }
            body.addView(card);
        }
    }

    private static LinearLayout ruleLabel(Context context, RuleLock.Item item) {
        LinearLayout label = row(context);
        label.addView(text(context, item.label, 13, INK, true), new LinearLayout.LayoutParams(-2, -2));
        if (item.highRisk) {
            space(label, 5);
            label.addView(chip(context, "高强度", AMBER_SOFT, AMBER));
        }
        return label;
    }

    private static void showThinkingConfirmDialog(MainActivity activity, FocusState state, Set<RuleLock.Item> items,
                                                   int days, long unlock, boolean strengthening, Runnable onConfirm) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        FrameLayout backdrop = new FrameLayout(activity);
        pad(backdrop, 24, 12);
        LinearLayout card = column(activity);
        card.setBackground(cardBg(activity, CARD, BORDER, 24));
        pad(card, 18, 16);
        elevate(card, 12);

        ThinkingRingView ring = new ThinkingRingView(activity);
        FrameLayout ringBox = new FrameLayout(activity);
        ringBox.addView(ring, new FrameLayout.LayoutParams(dp(activity, 86), dp(activity, 86), Gravity.CENTER));
        card.addView(ringBox, -1, -2);
        gap(card, 8);
        card.addView(centered(activity, strengthening ? "确认加严规则锁定？" : "确认开启规则锁定？",
                17, INK, true));
        gap(card, 4);
        card.addView(centered(activity, "请核对本次生效的规则与解锁时间", 12, MUTED, false));
        gap(card, 12);

        LinearLayout summary = column(activity);
        LinearLayout period = column(activity);
        period.setBackground(cardBg(activity, BLUE_SOFT, blueStroke(), 13));
        pad(period, 12, 10);
        String term = strengthening
                ? (days == 0 ? "锁定时长不变" : "延长 " + days + " 天 · 共 " + (state.ruleLock.totalDays + days) + " 天")
                : "锁定 " + days + " 天";
        period.addView(text(activity, term, 14, BLUE, true));
        gap(period, 3);
        TextView unlockTime = text(activity, "", 12, INK_SUB, false);
        period.addView(unlockTime);
        summary.addView(period);
        gap(summary, 10);
        summary.addView(note(activity, "确认后，到期前无法在松时内提前解除、缩短或放宽已锁规则。"
                        + "请先确认锁定期间能打开系统电话和必要的通讯、导航、工作及就医应用。无法确认时，请返回修改。",
                AMBER_SOFT, amberStroke(), AMBER));

        if (items.contains(RuleLock.Item.EARLY_SLEEP)) {
            gap(summary, 8);
            String detail = "锁定期间无法修改作息，也无法主动退出、延后或暂停夜间锁机。";
            if (!state.bedtime) {
                detail += " 确认后将自动按 " + FocusSheets.sleepScheduleLabel(state.sleepStart, state.sleepEnd) + " 执行。";
            }
            summary.addView(note(activity, detail, BLUE_SOFT, blueStroke(), INK_SUB));
        }
        if (items.contains(RuleLock.Item.GLOBAL_ALLOWLIST)) {
            gap(summary, 8);
            summary.addView(note(activity, "锁定后无法新增免控应用，请在确认前补齐。",
                    BLUE_SOFT, blueStroke(), INK_SUB));
        }
        if (items.contains(RuleLock.Item.SETTINGS_GUARD)) {
            gap(summary, 8);
            String detail = "自律期间会限制访问系统设置，30 秒临时放行也将停用。";
            if (!state.guardSettingsDuringFocus) detail += " 确认后将自动启用自律中防关闭设置。";
            summary.addView(note(activity, detail, BLUE_SOFT, blueStroke(), INK_SUB));
        }
        if (items.contains(RuleLock.Item.DEVICE_ADMIN)) {
            gap(summary, 8);
            summary.addView(note(activity, "如果防冲动卸载保护已启用，锁定期间无法在松时内关闭。",
                    BLUE_SOFT, blueStroke(), INK_SUB));
        }
        if (items.stream().anyMatch(RuleLock.Item::hasSystemRecovery)) {
            gap(summary, 8);
            summary.addView(note(activity, "由 Android 管理的守护项可在未启用时补开。补开后，松时内对应的设置入口会锁定。",
                    BLUE_SOFT, blueStroke(), INK_SUB));
        }
        if (!items.isEmpty()) {
            gap(summary, 10);
            summary.addView(text(activity, (strengthening ? "本次追加 " : "本次锁定 ") + items.size() + " 项", 13, INK, true));
            for (RuleLock.Item item : RuleLock.Item.values()) {
                if (!items.contains(item)) continue;
                gap(summary, 7);
                summary.addView(ruleLabel(activity, item));
            }
        }
        int maxHeight = Math.max(dp(activity, 100), (int) (activity.getResources()
                .getDisplayMetrics().heightPixels * 0.38f));
        MaxHeightScrollView scroller = new MaxHeightScrollView(activity, maxHeight);
        scroller.addView(summary, -1, -2);
        card.addView(scroller, -1, -2);

        gap(card, 12);
        LinearLayout buttons = row(activity);
        TextView back = secondaryButton(activity, "返回修改");
        TextView confirm = primaryButton(activity, "");
        styleAction(confirm, false);
        weight(buttons, back);
        space(buttons, 8);
        weight(buttons, confirm);
        card.addView(buttons);

        backdrop.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        dialog.setContentView(backdrop);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setGravity(Gravity.CENTER);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            window.setDimAmount(0.45f);
            window.setWindowAnimations(R.style.Animation_FocusGarden_CardDialog);
        }
        Handler handler = new Handler(Looper.getMainLooper());
        long duration = RuleLock.THINKING_SECONDS * 1000L;
        ZoneId zone = ZoneId.systemDefault();
        dialog.show();
        long readyAt = SystemClock.elapsedRealtime() + duration;
        Runnable tick = new Runnable() {
            @Override public void run() {
                if (!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
                long left = Math.max(0, readyAt - SystemClock.elapsedRealtime());
                long projectedUnlock = strengthening ? unlock : System.currentTimeMillis() + left + days * RuleLock.DAY_MS;
                MainActivity.setTextIfChanged(unlockTime, (strengthening ? "解锁于 " : "预计解锁于 ")
                        + formatUnlockTime(projectedUnlock, zone));
                int seconds = (int) ((left + 999L) / 1000L);
                ring.setRemaining(seconds, left / (float) duration);
                if (seconds == 0) {
                    confirm.setText(strengthening ? "确认加严锁定" : "确认开启锁定");
                    styleAction(confirm, true);
                    haptic(confirm, state.hapticFeedback, HapticKind.CONFIRM);
                } else {
                    MainActivity.setTextIfChanged(confirm, "请仔细核对（" + seconds + "s）");
                    handler.postDelayed(this, Math.min(100L, left));
                }
            }
        };
        dialog.setOnDismissListener(d -> handler.removeCallbacks(tick));
        back.setOnClickListener(v -> {
            tapHaptic(v);
            dialog.dismiss();
        });
        confirm.setOnClickListener(v -> {
            if (SystemClock.elapsedRealtime() < readyAt) return;
            tapHaptic(v);
            dialog.dismiss();
            onConfirm.run();
        });
        tick.run();
    }

    static boolean rejectIfLocked(Activity activity, FocusState state, RuleLock.Item item) {
        return !allowChange(activity, state, item, !state.isRuleLocked(item, System.currentTimeMillis()));
    }

    static boolean allowChange(Activity activity, FocusState state, RuleLock.Item item, boolean allowed) {
        if (!allowed) showLockedNotice(activity, state, item);
        return allowed;
    }

    static void showLockedNotice(Activity activity, FocusState state, RuleLock.Item item) {
        haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.REJECT);
        infoDialog(activity, R.drawable.ic_lock, AMBER_SOFT, AMBER, item.label + "已锁定",
                item.subtitle + "。\n解锁于 " + formatUnlockTime(state.ruleLock.untilMs, ZoneId.systemDefault()), "知道了");
    }

    static void showBackupLockedNotice(Activity activity, FocusState state) {
        haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.REJECT);
        infoDialog(activity, R.drawable.ic_lock, AMBER_SOFT, AMBER, "锁定期间暂不可恢复",
                "可继续自动备份与导出。恢复功能将于 "
                        + formatUnlockTime(state.ruleLock.untilMs, ZoneId.systemDefault()) + " 解锁。", "知道了");
    }

    private static void showExpiredNotice(Activity activity) {
        infoDialog(activity, R.drawable.ic_lock, BLUE_SOFT, BLUE, "锁定状态已更新",
                "请返回锁定模式查看当前状态。", "知道了");
    }

    static String formatCompactRemaining(long ms) {
        long seconds = remainingSeconds(ms);
        if (seconds >= 86400) return seconds / 86400 + " 天 " + seconds / 3600 % 24 + " 小时";
        if (seconds >= 3600) return seconds / 3600 + " 小时 " + seconds / 60 % 60 + " 分";
        if (seconds >= 60) return (seconds + 59) / 60 + " 分";
        return seconds + " 秒";
    }

    static String formatLiveCountdown(long ms) {
        long seconds = remainingSeconds(ms);
        long days = seconds / 86400;
        String clock = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600 % 24, seconds / 60 % 60,
                seconds % 60);
        return days > 0 ? days + " 天 " + clock : clock;
    }

    private static long remainingSeconds(long ms) {
        return ms <= 0 ? 0 : (ms - 1) / 1000 + 1;
    }

    static String formatUnlockTime(long untilMs, ZoneId zone) {
        return UNLOCK_TIME.format(Instant.ofEpochMilli(untilMs).atZone(zone));
    }

    private static String formatDate(long time, ZoneId zone) {
        return SHORT_DATE.format(Instant.ofEpochMilli(time).atZone(zone));
    }

    private static boolean isStandardDays(int value) {
        for (int day : START_DAYS) {
            if (day == value) return true;
        }
        return false;
    }

    private static void styleAction(TextView button, boolean enabled) {
        button.setEnabled(enabled);
        button.setTextColor(enabled ? ON_ACCENT : MUTED);
        Context context = button.getContext();
        button.setBackground(enabled ? touch(context, BLUE, 14) : cardBg(context, SURFACE_SUBTLE, BORDER, 14));
    }

    private static LinearLayout note(Context context, String label, int fill, int stroke, int ink) {
        LinearLayout note = row(context);
        note.setBackground(cardBg(context, fill, stroke, 12));
        pad(note, 10, 8);
        note.addView(iconView(context, R.drawable.ic_info, 15, ink));
        space(note, 7);
        weight(note, text(context, label, 12, ink, false));
        return note;
    }

    private static TextView chip(Context context, String label, int bg, int color) {
        TextView chip = text(context, label, 10, color, true);
        chip.setBackground(shape(context, bg, 8));
        pad(chip, 7, 4);
        return chip;
    }

    private static TextView centered(Context context, String label, int size, int ink, boolean bold) {
        TextView view = text(context, label, size, ink, bold);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private static void pad(View view, int horizontal, int vertical) {
        int x = dp(view.getContext(), horizontal);
        int y = dp(view.getContext(), vertical);
        view.setPadding(x, y, x, y);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0xffffff) | (alpha << 24);
    }

    private static final class LockSealBadgeView extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final RectF lock = new RectF();

        LockSealBadgeView(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / 46f, getHeight() / 46f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(BLUE, 22));
            canvas.drawCircle(23, 23, 23, paint);
            paint.setColor(withAlpha(BLUE, 32));
            canvas.drawCircle(23, 23, 18, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(BLUE);
            path.reset();
            path.moveTo(23, 10);
            path.lineTo(33, 14);
            path.lineTo(33, 22);
            path.quadTo(33, 31, 23, 36);
            path.quadTo(13, 31, 13, 22);
            path.lineTo(13, 14);
            path.close();
            canvas.drawPath(path, paint);
            lock.set(18.5f, 21, 27.5f, 28);
            canvas.drawRoundRect(lock, 1.5f, 1.5f, paint);
            canvas.drawArc(20.5f, 16, 25.5f, 23, 180, 180, false, paint);
            canvas.restore();
        }
    }

    private static final class ThinkingRingView extends FrameLayout {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF arc = new RectF();
        final Path check = new Path();
        final TextView label;
        final boolean reduceMotion;
        float fraction = 1f;
        int seconds = RuleLock.THINKING_SECONDS;

        ThinkingRingView(Context context) {
            super(context);
            setWillNotDraw(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            reduceMotion = RedeemUi.reducedMotion(context);
            label = centered(context, String.valueOf(seconds), 26, BLUE, true);
            label.setFontFeatureSettings("tnum");
            addView(label, new FrameLayout.LayoutParams(-1, -1));
        }

        void setRemaining(int seconds, float fraction) {
            float next = reduceMotion ? seconds / (float) RuleLock.THINKING_SECONDS : fraction;
            if (this.seconds == seconds && this.fraction == next) return;
            this.seconds = seconds;
            this.fraction = next;
            MainActivity.setTextIfChanged(label, Integer.toString(seconds));
            label.setVisibility(seconds == 0 ? INVISIBLE : VISIBLE);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / 86f, getHeight() / 86f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(4f);
            arc.set(4, 4, 82, 82);
            paint.setColor(BORDER);
            canvas.drawOval(arc, paint);
            paint.setColor(seconds == 0 ? GREEN : BLUE);
            canvas.drawArc(arc, -90, seconds == 0 ? 360 : 360 * fraction, false, paint);
            if (seconds == 0) {
                check.reset();
                check.moveTo(31, 44);
                check.lineTo(39, 52);
                check.lineTo(55, 35);
                canvas.drawPath(check, paint);
            }
            canvas.restore();
        }
    }
}
