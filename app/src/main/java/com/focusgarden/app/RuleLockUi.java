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
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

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

    private enum ConfirmMode { ACTIVATE, APPEND, EXTEND_ALL, EXTEND_ITEMS }

    private static final class Panel {
        final MainActivity activity;
        final FocusState state;
        final Runnable onChanged;
        final Runnable onDismissBack;
        final LinearLayout body;
        final RuleLock lock;
        final EnumSet<RuleLock.Item> selected = EnumSet.copyOf(RuleLock.Preset.GENTLE.defaultItems);
        final EnumMap<RuleLock.Item, Integer> itemDaysOverride = new EnumMap<>(RuleLock.Item.class);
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
            sheet = settingsPage(activity, "规则锁定", body, "规则锁定说明",
                    "支持使用快捷方案、保存自定义锁机方案，并可为每条规则单独设置锁定时长。经过 30 秒思考确认后，到期前不可提前解除、缩短或放宽已锁规则，但可随时追加新规则或延长时间。");
            sheet.setOnDismissListener(d -> stopLiveRefresh());
            FocusSheets.attachReturn(sheet, activity, onDismissBack, null);
        }

        void stopLiveRefresh() {
            if (liveRefresh != null) handler.removeCallbacks(liveRefresh);
            liveRefresh = null;
        }

        int effectiveDays(RuleLock.Item item) {
            Integer custom = itemDaysOverride.get(item);
            return custom == null ? days : custom;
        }

        EnumMap<RuleLock.Item, Integer> buildSelectedMap() {
            EnumMap<RuleLock.Item, Integer> map = new EnumMap<>(RuleLock.Item.class);
            for (RuleLock.Item item : selected) {
                map.put(item, effectiveDays(item));
            }
            return map;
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
            copy.addView(text(activity, "规则锁定", 18, INK, true));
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
                    itemDaysOverride.clear();
                    days = preset.defaultDays;
                    refresh.run();
                });
                refreshers.add(() -> {
                    boolean matches = itemDaysOverride.isEmpty()
                            && preset.defaultDays == days
                            && preset.defaultItems.equals(selected);
                    card.setSelected(matches);
                    card.setBackground(touchCard(activity, matches ? BLUE_SOFT : SURFACE_SUBTLE,
                            matches ? blueStroke() : BORDER, 14));
                    name.setTextColor(matches ? BLUE : INK);
                    check.setVisibility(matches ? View.VISIBLE : View.INVISIBLE);
                });
                weight(presets, card);
            }
            body.addView(presets);

            // Custom schemes section
            gap(body, 16);
            LinearLayout customHead = row(activity);
            customHead.setGravity(Gravity.CENTER_VERTICAL);
            weight(customHead, text(activity, "我的自定义方案", 14, INK, true));
            TextView saveSchemeBtn = pillButton(activity, "保存当前方案", BLUE_SOFT, BLUE, 10, 30);
            saveSchemeBtn.setOnClickListener(v -> {
                if (selected.isEmpty()) {
                    haptic(v, state.hapticFeedback, HapticKind.REJECT);
                    Toast.makeText(activity, "请先选择至少 1 条锁定规则", Toast.LENGTH_SHORT).show();
                    return;
                }
                tapHaptic(v);
                promptSaveScheme(days, buildSelectedMap(), this::render);
            });
            refreshers.add(() -> {
                saveSchemeBtn.setAlpha(selected.isEmpty() ? 0.5f : 1f);
            });
            customHead.addView(saveSchemeBtn, -2, -2);
            body.addView(customHead);
            gap(body, 8);
            LinearLayout schemeList = column(activity);
            if (state.ruleLockSchemes.isEmpty()) {
                LinearLayout empty = row(activity);
                empty.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 14));
                pad(empty, 12, 10);
                empty.addView(text(activity, "选好规则与单项时长后，可保存为常用锁机方案", 12, MUTED, false));
                schemeList.addView(empty, -1, -2);
            } else {
                for (int i = 0; i < state.ruleLockSchemes.size(); i++) {
                    if (i > 0) gap(schemeList, 8);
                    RuleLock.CustomScheme scheme = state.ruleLockSchemes.get(i);
                    LinearLayout card = row(activity);
                    card.setGravity(Gravity.CENTER_VERTICAL);
                    pad(card, 12, 10);
                    LinearLayout info = column(activity);
                    TextView nameTv = text(activity, scheme.name(), 13, INK, true);
                    info.addView(nameTv);
                    gap(info, 2);
                    info.addView(text(activity, scheme.summary(), 11, MUTED, false));
                    weight(card, info);
                    space(card, 8);
                    FrameLayout delBtn = iconBadge(activity, R.drawable.ic_close, SURFACE_SUBTLE, MUTED, 28, 12, 14);
                    delBtn.setContentDescription("删除方案 " + scheme.name());
                    delBtn.setOnClickListener(v -> {
                        tapHaptic(v);
                        confirmDialog(activity, R.drawable.ic_close, RED_SOFT, RED,
                                "删除方案「" + scheme.name() + "」？",
                                "删除后不会影响当前已开启的锁定。",
                                "取消", "删除", true, () -> {
                                    state.deleteRuleLockScheme(scheme.id());
                                    onChanged.run();
                                    render();
                                });
                    });
                    card.addView(delBtn);
                    card.setFocusable(true);
                    card.setOnClickListener(v -> {
                        tapHaptic(v);
                        selected.clear();
                        selected.addAll(scheme.itemDays().keySet());
                        days = scheme.defaultDays();
                        itemDaysOverride.clear();
                        for (Map.Entry<RuleLock.Item, Integer> e : scheme.itemDays().entrySet()) {
                            if (e.getValue() != days) {
                                itemDaysOverride.put(e.getKey(), e.getValue());
                            }
                        }
                        refresh.run();
                    });
                    refreshers.add(() -> {
                        boolean matches = buildSelectedMap().equals(scheme.itemDays());
                        card.setSelected(matches);
                        card.setBackground(touchCard(activity, matches ? BLUE_SOFT : SURFACE_SUBTLE,
                                matches ? blueStroke() : BORDER, 14));
                        nameTv.setTextColor(matches ? BLUE : INK);
                    });
                    schemeList.addView(card, -1, -2);
                }
            }
            body.addView(schemeList, -1, -2);

            gap(body, 16);
            LinearLayout durationHead = row(activity);
            durationHead.setGravity(Gravity.CENTER_VERTICAL);
            weight(durationHead, text(activity, "默认锁定时长", 14, INK, true));
            TextView resetOverrides = pillButton(activity, "统一恢复默认", SURFACE_SUBTLE, BLUE, 9, 28);
            resetOverrides.setOnClickListener(v -> {
                tapHaptic(v);
                itemDaysOverride.clear();
                refresh.run();
            });
            durationHead.addView(resetOverrides, -2, -2);
            space(durationHead, 6);
            TextView unlock = chip(activity, "", BLUE_SOFT, BLUE);
            durationHead.addView(unlock);
            body.addView(durationHead);
            refreshers.add(() -> {
                resetOverrides.setVisibility(itemDaysOverride.isEmpty() ? View.GONE : View.VISIBLE);
                EnumMap<RuleLock.Item, Integer> current = buildSelectedMap();
                int maxD = current.isEmpty() ? days : maxDays(current);
                int minD = current.isEmpty() ? days : minDays(current);
                String text = minD == maxD
                        ? ("解锁于 " + formatUnlockTime(System.currentTimeMillis() + maxD * RuleLock.DAY_MS, ZoneId.systemDefault()))
                        : ("范围 " + minD + "–" + maxD + " 天");
                unlock.setText(text);
            });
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
                            FocusSheets.askNumberSheet(activity, "自定义默认锁定天数", "1 到 90 天", days,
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

            addGroups(activity, body, EnumSet.allOf(RuleLock.Item.class), selected,
                    itemDaysOverride, () -> days, null, null, refreshers, refresh);
            gap(body, 14);
            body.addView(note(activity, "锁定期间将自动禁止恢复旧备份，自动备份与导出不受影响。点击已选规则右侧的天数标签可单独设置时长。",
                    SURFACE_SUBTLE, BORDER, INK_SUB));
            gap(body, 12);
            TextView start = primaryButton(activity, "");
            start.setOnClickListener(v -> {
                if (selected.isEmpty()) return;
                tapHaptic(v);
                confirmActivate(buildSelectedMap());
            });
            refreshers.add(() -> {
                styleAction(start, !selected.isEmpty());
                EnumMap<RuleLock.Item, Integer> map = buildSelectedMap();
                String span = map.isEmpty() ? (days + " 天") : formatDaysSpan(map);
                start.setText("开启规则锁定 · 已选 " + selected.size() + " 项 / " + span);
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
            badge.addView(text(activity, "规则锁定生效中", 12, ON_ACCENT, true));
            heading.addView(badge);
            space(heading, 8);
            TextView totals = text(activity,
                    "已锁 " + lock.lockedCount(initialNow) + " 项 · 最长 " + lock.totalDays + " 天", 11, ON_ACCENT, true);
            totals.setGravity(Gravity.END);
            weight(heading, totals);
            hero.addView(heading);
            gap(hero, 16);

            TextView clock = centered(activity, "", 28, ON_ACCENT, true);
            clock.setFontFeatureSettings("tnum");
            hero.addView(clock, -1, -2);
            ZoneId zone = ZoneId.systemDefault();
            long displayedFingerprint = lock.stateFingerprint(initialNow);
            long earliest = lock.nextExpiryMs(initialNow);
            boolean mixed = lock.hasMixedDeadlines(initialNow);
            String deadlineText = mixed
                    ? ("最近解锁 " + formatUnlockTime(earliest, zone) + " · 最晚 " + formatUnlockTime(lock.untilMs, zone))
                    : ("将于 " + formatUnlockTime(lock.untilMs, zone) + " 自动解锁");
            gap(hero, 4);
            hero.addView(centered(activity, deadlineText, 12, ON_ACCENT, false), -1, -2);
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

            addGroups(activity, body, lock.activeItems(initialNow), null, null, null,
                    lock, this::showSingleItemExtend, null, null);
            gap(body, 12);
            body.addView(note(activity, "备份恢复保护 · 已自动开启。轻点上方任意已锁规则可单独延长其锁定时长。",
                    SURFACE_SUBTLE, BORDER, INK_SUB));
            gap(body, 16);

            body.addView(text(activity, "加严与追加锁定", 14, INK, true));
            gap(body, 8);
            LinearLayout actions = row(activity);
            TextView extend = secondaryButton(activity, "延长锁定时长");
            TextView append = secondaryButton(activity, "追加锁定规则");
            boolean canExtendAny = lock.remainingExtendableDays() > 0;
            if (!canExtendAny) {
                for (RuleLock.Item item : lock.activeItems(initialNow)) {
                    if (lock.remainingExtendableDays(item, initialNow) > 0) {
                        canExtendAny = true;
                        break;
                    }
                }
            }
            extend.setEnabled(canExtendAny);
            if (!extend.isEnabled()) styleAction(extend, false);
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
            gap(body, 8);
            TextView saveCurrent = secondaryButton(activity, "保存当前锁定为自定义方案");
            saveCurrent.setOnClickListener(v -> {
                tapHaptic(v);
                long nowSave = System.currentTimeMillis();
                EnumMap<RuleLock.Item, Integer> map = new EnumMap<>(RuleLock.Item.class);
                int maxD = RuleLock.MIN_DAYS;
                for (RuleLock.Item item : lock.activeItems(nowSave)) {
                    long rem = lock.remainingMs(item, nowSave);
                    int d = RuleLock.clampDays((int) Math.ceil(rem / (double) RuleLock.DAY_MS));
                    map.put(item, d);
                    if (d > maxD) maxD = d;
                }
                if (!map.isEmpty()) {
                    promptSaveScheme(maxD, map, null);
                }
            });
            body.addView(saveCurrent, -1, -2);
            gap(body, 10);
            body.addView(centered(activity, "到期前不可提前关闭或松绑，安心专注当下。", 12, MUTED, false));

            liveRefresh = new Runnable() {
                @Override public void run() {
                    if (activity.isFinishing() || activity.isDestroyed()
                            || (sheet != null && !sheet.isShowing())) return;
                    long now = System.currentTimeMillis();
                    if (!lock.isActive(now) || lock.stateFingerprint(now) != displayedFingerprint) {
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

        void showSingleItemExtend(RuleLock.Item item) {
            long now = System.currentTimeMillis();
            if (!lock.isLocked(item, now)) {
                render();
                return;
            }
            int max = lock.remainingExtendableDays(item, now);
            if (max <= 0) {
                Toast.makeText(activity, "该规则已达 " + RuleLock.MAX_DAYS + " 天上限", Toast.LENGTH_SHORT).show();
                return;
            }
            LinearLayout options = column(activity);
            options.addView(text(activity, "当前解锁于 "
                    + formatUnlockTime(lock.untilMs(item, now), ZoneId.systemDefault())
                    + "，最多还可延长 " + max + " 天", 12, MUTED, false));
            gap(options, 10);
            Dialog choice = bottomSheet(activity, "延长「" + item.label + "」", null, options);
            for (int delta : EXTEND_DAYS) {
                if (delta > max) continue;
                TextView button = secondaryButton(activity, "+" + delta + " 天");
                options.addView(button, -1, -2);
                gap(options, 8);
                button.setOnClickListener(v -> {
                    tapHaptic(v);
                    EnumMap<RuleLock.Item, Integer> map = new EnumMap<>(RuleLock.Item.class);
                    map.put(item, delta);
                    confirmExtendItems(map, choice);
                });
            }
            TextView custom = secondaryButton(activity, "自定");
            options.addView(custom, -1, -2);
            custom.setOnClickListener(v -> {
                tapHaptic(v);
                FocusSheets.askNumberSheet(activity, "自定义延长天数", "1 到 " + max + " 天", 1,
                        1, max, value -> {
                            EnumMap<RuleLock.Item, Integer> map = new EnumMap<>(RuleLock.Item.class);
                            map.put(item, value);
                            confirmExtendItems(map, choice);
                        });
            });
        }

        void showExtend() {
            long now = System.currentTimeMillis();
            if (!lock.isActive(now)) {
                render();
                return;
            }
            LinearLayout root = column(activity);
            int[] mode = {lock.remainingExtendableDays() > 0 ? 0 : 1};
            LinearLayout modeTabs = column(activity);
            LinearLayout content = column(activity);
            root.addView(modeTabs, -1, -2);
            gap(root, 12);
            root.addView(content, -1, -2);

            EnumSet<RuleLock.Item> picked = EnumSet.noneOf(RuleLock.Item.class);
            int[] perItemDelta = {1};
            Dialog[] choiceRef = new Dialog[1];

            Runnable[] rebuildRef = new Runnable[1];
            rebuildRef[0] = () -> {
                long curNow = System.currentTimeMillis();
                modeTabs.removeAllViews();
                LinearLayout chips = chipRow(activity, new String[]{"全部已锁规则", "按单项延长"}, mode[0], idx -> {
                    if (mode[0] == idx) return;
                    mode[0] = idx;
                    rebuildRef[0].run();
                });
                modeTabs.addView(chips, -1, -2);
                content.removeAllViews();

                if (mode[0] == 0) {
                    int max = lock.remainingExtendableDays();
                    if (max <= 0) {
                        content.addView(note(activity, "当前总跨度已达 " + RuleLock.MAX_DAYS + " 天上限，可切换「按单项延长」延长剩余较短的规则。",
                                SURFACE_SUBTLE, BORDER, INK_SUB));
                        return;
                    }
                    content.addView(text(activity, "所有已锁规则统一延长（最多还可延长 " + max + " 天）", 12, MUTED, false));
                    gap(content, 10);
                    for (int delta : EXTEND_DAYS) {
                        if (delta > max) continue;
                        TextView button = secondaryButton(activity, "+" + delta + " 天");
                        content.addView(button, -1, -2);
                        gap(content, 8);
                        button.setOnClickListener(v -> {
                            tapHaptic(v);
                            confirmExtendAll(delta, choiceRef[0]);
                        });
                    }
                    TextView custom = secondaryButton(activity, "自定");
                    content.addView(custom, -1, -2);
                    custom.setOnClickListener(v -> {
                        tapHaptic(v);
                        FocusSheets.askNumberSheet(activity, "自定义延长天数", "1 到 " + max + " 天", 1,
                                1, max, value -> confirmExtendAll(value, choiceRef[0]));
                    });
                } else {
                    EnumSet<RuleLock.Item> extendable = EnumSet.noneOf(RuleLock.Item.class);
                    for (RuleLock.Item item : lock.activeItems(curNow)) {
                        if (lock.remainingExtendableDays(item, curNow) > 0) extendable.add(item);
                    }
                    if (extendable.isEmpty()) {
                        content.addView(note(activity, "所有已锁规则都已达 " + RuleLock.MAX_DAYS + " 天上限。",
                                SURFACE_SUBTLE, BORDER, INK_SUB));
                        return;
                    }
                    picked.retainAll(extendable);
                    if (picked.isEmpty()) picked.add(extendable.iterator().next());

                    List<Runnable> refreshers = new ArrayList<>();
                    Runnable refresh = () -> refreshers.forEach(Runnable::run);

                    LinearLayout deltaRow = row(activity);
                    for (int i = 0; i < EXTEND_DAYS.length; i++) {
                        if (i > 0) space(deltaRow, 6);
                        int opt = EXTEND_DAYS[i];
                        TextView b = pillButton(activity, "+" + opt + " 天", SURFACE_SUBTLE, INK_SUB, 12, 36);
                        refreshers.add(() -> {
                            boolean on = perItemDelta[0] == opt;
                            b.setTextColor(on ? BLUE : INK_SUB);
                            b.setBackground(touchCard(activity, on ? BLUE_SOFT : SURFACE_SUBTLE,
                                    on ? blueStroke() : BORDER, 11));
                        });
                        b.setOnClickListener(v -> {
                            tapHaptic(v);
                            perItemDelta[0] = opt;
                            refresh.run();
                        });
                        weight(deltaRow, b);
                    }
                    space(deltaRow, 6);
                    TextView customB = pillButton(activity, "自定", SURFACE_SUBTLE, INK_SUB, 12, 36);
                    refreshers.add(() -> {
                        boolean isStd = perItemDelta[0] == 1 || perItemDelta[0] == 3
                                || perItemDelta[0] == 7 || perItemDelta[0] == 14;
                        boolean on = !isStd;
                        customB.setText(on ? "+" + perItemDelta[0] + "天" : "自定");
                        customB.setTextColor(on ? BLUE : INK_SUB);
                        customB.setBackground(touchCard(activity, on ? BLUE_SOFT : SURFACE_SUBTLE,
                                on ? blueStroke() : BORDER, 11));
                    });
                    customB.setOnClickListener(v -> {
                        tapHaptic(v);
                        long checkNow = System.currentTimeMillis();
                        int maxAllowed = RuleLock.MAX_DAYS - 1;
                        if (!picked.isEmpty()) {
                            for (RuleLock.Item it : picked) {
                                maxAllowed = Math.min(maxAllowed, lock.remainingExtendableDays(it, checkNow));
                            }
                        }
                        maxAllowed = Math.max(1, Math.min(RuleLock.MAX_DAYS - 1, maxAllowed));
                        int initVal = Math.max(1, Math.min(maxAllowed, perItemDelta[0]));
                        FocusSheets.askNumberSheet(activity, "自定义延长天数", "1 到 " + maxAllowed + " 天", initVal,
                                1, maxAllowed, value -> {
                                    perItemDelta[0] = value;
                                    refresh.run();
                                });
                    });
                    weight(deltaRow, customB);
                    content.addView(deltaRow, -1, -2);
                    gap(content, 10);

                    LinearLayout listCard = column(activity);
                    listCard.setBackground(cardBg(activity, SURFACE_SUBTLE, BORDER, 16));
                    pad(listCard, 12, 6);
                    boolean first = true;
                    for (RuleLock.Item item : extendable) {
                        if (!first) {
                            View div = new View(activity);
                            div.setBackgroundColor(LINE);
                            listCard.addView(div, -1, dp(activity, 1));
                        }
                        first = false;
                        int itemMax = lock.remainingExtendableDays(item, curNow);
                        LinearLayout line = row(activity);
                        line.setGravity(Gravity.CENTER_VERTICAL);
                        pad(line, 0, 9);
                        LinearLayout info = column(activity);
                        info.addView(ruleLabel(activity, item));
                        gap(info, 2);
                        info.addView(text(activity, "剩 " + formatCompactRemaining(lock.remainingMs(item, curNow))
                                + " · 最多 +" + itemMax + " 天", 11, MUTED, false));
                        weight(line, info);
                        space(line, 8);
                        SwitchView sw = new SwitchView(activity, picked.contains(item));
                        sw.setOnToggleListener(on -> {
                            if (on) picked.add(item);
                            else picked.remove(item);
                            refresh.run();
                        });
                        refreshers.add(() -> sw.setChecked(picked.contains(item), true));
                        line.addView(sw);
                        line.setOnClickListener(v -> sw.performClick());
                        listCard.addView(line);
                    }
                    content.addView(listCard, -1, -2);
                    gap(content, 12);

                    TextView go = primaryButton(activity, "");
                    refreshers.add(() -> {
                        boolean valid = !picked.isEmpty();
                        long checkNow = System.currentTimeMillis();
                        for (RuleLock.Item it : picked) {
                            if (perItemDelta[0] > lock.remainingExtendableDays(it, checkNow)) {
                                valid = false;
                                break;
                            }
                        }
                        styleAction(go, valid);
                        go.setText(valid
                                ? ("确认延长 " + picked.size() + " 项（各 +" + perItemDelta[0] + " 天）")
                                : (picked.isEmpty() ? "请先选择要延长的规则" : "所选规则超出 90 天上限"));
                    });
                    go.setOnClickListener(v -> {
                        if (picked.isEmpty()) return;
                        long checkNow = System.currentTimeMillis();
                        EnumMap<RuleLock.Item, Integer> map = new EnumMap<>(RuleLock.Item.class);
                        for (RuleLock.Item it : picked) {
                            if (perItemDelta[0] > lock.remainingExtendableDays(it, checkNow)) return;
                            map.put(it, perItemDelta[0]);
                        }
                        tapHaptic(v);
                        confirmExtendItems(map, choiceRef[0]);
                    });
                    content.addView(go, -1, -2);
                    refresh.run();
                }
            };
            rebuildRef[0].run();
            choiceRef[0] = bottomSheet(activity, "延长锁定时长", null, root);
        }

        void showAppend() {
            long now = System.currentTimeMillis();
            if (!lock.isActive(now)) {
                render();
                return;
            }
            EnumSet<RuleLock.Item> selectedAppend = EnumSet.noneOf(RuleLock.Item.class);
            EnumMap<RuleLock.Item, Integer> appendOverrides = new EnumMap<>(RuleLock.Item.class);
            int[] appendDefaultDays = {7};
            List<Runnable> refreshers = new ArrayList<>();
            Runnable refresh = () -> refreshers.forEach(Runnable::run);

            LinearLayout choices = column(activity);
            if (!state.ruleLockSchemes.isEmpty()) {
                choices.addView(text(activity, "快速套用自定义方案（仅追加或延长，不会松绑）", 12, MUTED, false));
                gap(choices, 6);
                LinearLayout schemeStrip = column(activity);
                for (int i = 0; i < state.ruleLockSchemes.size(); i++) {
                    if (i > 0) gap(schemeStrip, 6);
                    RuleLock.CustomScheme scheme = state.ruleLockSchemes.get(i);
                    LinearLayout sc = row(activity);
                    sc.setGravity(Gravity.CENTER_VERTICAL);
                    sc.setBackground(touchCard(activity, SURFACE_SUBTLE, BORDER, 12));
                    pad(sc, 10, 8);
                    LinearLayout sInfo = column(activity);
                    sInfo.addView(text(activity, scheme.name(), 12.5f, INK, true));
                    sInfo.addView(text(activity, scheme.summary(), 10.5f, MUTED, false));
                    weight(sc, sInfo);
                    sc.addView(chip(activity, "套用", BLUE_SOFT, BLUE));
                    sc.setOnClickListener(v -> {
                        tapHaptic(v);
                        long curNow = System.currentTimeMillis();
                        int addedCount = 0;
                        selectedAppend.clear();
                        appendOverrides.clear();
                        appendDefaultDays[0] = scheme.defaultDays();
                        for (Map.Entry<RuleLock.Item, Integer> e : scheme.itemDays().entrySet()) {
                            RuleLock.Item it = e.getKey();
                            int d = e.getValue();
                            long target = curNow + d * RuleLock.DAY_MS;
                            if (!lock.isLocked(it, curNow) || target > lock.untilMs(it, curNow)) {
                                selectedAppend.add(it);
                                if (d != appendDefaultDays[0]) appendOverrides.put(it, d);
                                addedCount++;
                            }
                        }
                        if (addedCount == 0) {
                            Toast.makeText(activity, "当前锁定已全部涵盖该方案且时长更长", Toast.LENGTH_SHORT).show();
                        }
                        refresh.run();
                    });
                    schemeStrip.addView(sc, -1, -2);
                }
                choices.addView(schemeStrip, -1, -2);
                gap(choices, 12);
            }

            LinearLayout durHead = row(activity);
            durHead.setGravity(Gravity.CENTER_VERTICAL);
            weight(durHead, text(activity, "追加规则默认时长", 13, INK, true));
            TextView resetBtn = pillButton(activity, "统一恢复默认", SURFACE_SUBTLE, BLUE, 9, 26);
            resetBtn.setOnClickListener(v -> {
                tapHaptic(v);
                appendOverrides.clear();
                refresh.run();
            });
            durHead.addView(resetBtn, -2, -2);
            choices.addView(durHead);
            refreshers.add(() -> resetBtn.setVisibility(appendOverrides.isEmpty() ? View.GONE : View.VISIBLE));
            gap(choices, 6);
            LinearLayout durRow = row(activity);
            for (int i = 0; i < START_DAYS.length; i++) {
                if (i > 0) space(durRow, 6);
                int opt = START_DAYS[i];
                TextView btn = pillButton(activity, opt + " 天", SURFACE_SUBTLE, INK_SUB, 11, 34);
                refreshers.add(() -> {
                    boolean on = appendDefaultDays[0] == opt;
                    btn.setTextColor(on ? BLUE : INK_SUB);
                    btn.setBackground(touchCard(activity, on ? BLUE_SOFT : SURFACE_SUBTLE,
                            on ? blueStroke() : BORDER, 10));
                });
                btn.setOnClickListener(v -> {
                    tapHaptic(v);
                    appendDefaultDays[0] = opt;
                    refresh.run();
                });
                weight(durRow, btn);
            }
            choices.addView(durRow, -1, -2);
            gap(choices, 6);

            EnumSet<RuleLock.Item> available = EnumSet.allOf(RuleLock.Item.class);
            available.removeAll(lock.activeItems(now));
            addGroups(activity, choices, EnumSet.allOf(RuleLock.Item.class), selectedAppend,
                    appendOverrides, () -> appendDefaultDays[0], lock, null, refreshers, refresh);
            gap(choices, 12);
            TextView review = primaryButton(activity, "");
            choices.addView(review, -1, -2);
            refreshers.add(() -> {
                long curNow = System.currentTimeMillis();
                int effective = 0;
                for (RuleLock.Item it : selectedAppend) {
                    int d = appendOverrides.getOrDefault(it, appendDefaultDays[0]);
                    long cand = curNow + d * RuleLock.DAY_MS;
                    if (!lock.isLocked(it, curNow) || cand > lock.untilMs(it, curNow)) effective++;
                }
                styleAction(review, effective > 0);
                String hint = available.isEmpty() ? "（仅延长更短项）" : "";
                review.setText(effective > 0
                        ? ("核对追加/加严 · " + effective + " 项" + hint)
                        : "请勾选要追加或加严的规则");
            });
            refresh.run();
            Dialog choice = bottomSheet(activity, "追加锁定规则", "已锁规则将继续生效，可随时追加新规则或套用方案加严", choices);
            review.setOnClickListener(v -> {
                long curNow = System.currentTimeMillis();
                EnumMap<RuleLock.Item, Integer> map = new EnumMap<>(RuleLock.Item.class);
                for (RuleLock.Item it : selectedAppend) {
                    int d = appendOverrides.getOrDefault(it, appendDefaultDays[0]);
                    long cand = curNow + d * RuleLock.DAY_MS;
                    if (!lock.isLocked(it, curNow) || cand > lock.untilMs(it, curNow)) {
                        map.put(it, d);
                    }
                }
                if (map.isEmpty()) return;
                tapHaptic(v);
                confirmAppend(map, choice);
            });
        }

        void promptSaveScheme(int defaultDays, Map<RuleLock.Item, Integer> itemDays, Runnable onSaved) {
            LinearLayout content = column(activity);
            content.addView(text(activity, "包含 " + itemDays.size() + " 条规则（"
                    + formatDaysSpan(itemDays) + "）", 12, MUTED, false));
            gap(content, 10);
            EditText nameInput = styledInput(activity, "例如：期末冲刺方案、晚间严守", "",
                    InputType.TYPE_CLASS_TEXT);
            nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});
            content.addView(nameInput, -1, -2);
            gap(content, 14);
            TextView saveBtn = primaryButton(activity, "保存方案");
            content.addView(saveBtn, -1, -2);
            Dialog dlg = bottomSheet(activity, "保存为自定义锁机方案", null, content);
            saveBtn.setOnClickListener(v -> {
                String name = nameInput.getText().toString().trim();
                if (name.isEmpty()) {
                    haptic(v, state.hapticFeedback, HapticKind.REJECT);
                    nameInput.setError("请输入方案名称");
                    return;
                }
                if (state.ruleLockSchemes.size() >= RuleLock.MAX_CUSTOM_SCHEMES) {
                    haptic(v, state.hapticFeedback, HapticKind.REJECT);
                    Toast.makeText(activity, "最多保存 " + RuleLock.MAX_CUSTOM_SCHEMES + " 个自定义方案", Toast.LENGTH_SHORT).show();
                    return;
                }
                RuleLock.CustomScheme saved = state.saveRuleLockScheme(null, name, defaultDays, itemDays);
                if (saved != null) {
                    haptic(v, state.hapticFeedback, HapticKind.CONFIRM);
                    Toast.makeText(activity, "已保存方案「" + saved.name() + "」", Toast.LENGTH_SHORT).show();
                    onChanged.run();
                    dlg.dismiss();
                    if (onSaved != null) onSaved.run();
                }
            });
        }

        void confirmActivate(Map<RuleLock.Item, Integer> itemDays) {
            Map<RuleLock.Item, Integer> chosen = Map.copyOf(itemDays);
            int maxD = maxDays(chosen);
            long now = System.currentTimeMillis();
            showThinkingConfirmDialog(activity, state, ConfirmMode.ACTIVATE, chosen, maxD,
                    now + maxD * RuleLock.DAY_MS, () -> {
                        long confirmedAt = System.currentTimeMillis();
                        ZoneId zone = ZoneId.systemDefault();
                        boolean saved = state.activateRuleLock(chosen, confirmedAt, zone);
                        if (saved) {
                            render();
                            onChanged.run();
                        } else {
                            onChanged.run();
                            render();
                            showExpiredNotice(activity);
                        }
                    });
        }

        void confirmAppend(Map<RuleLock.Item, Integer> itemDays, Dialog choice) {
            long now = System.currentTimeMillis();
            if (!lock.isActive(now)) {
                if (choice != null) choice.dismiss();
                render();
                showExpiredNotice(activity);
                return;
            }
            Map<RuleLock.Item, Integer> chosen = Map.copyOf(itemDays);
            int maxD = maxDays(chosen);
            long projected = Math.max(lock.untilMs, now + maxD * RuleLock.DAY_MS);
            showThinkingConfirmDialog(activity, state, ConfirmMode.APPEND, chosen, maxD, projected, () -> {
                long confirmedAt = System.currentTimeMillis();
                ZoneId zone = ZoneId.systemDefault();
                boolean saved = state.appendRuleLock(chosen, confirmedAt, zone);
                if (choice != null) choice.dismiss();
                if (saved) {
                    render();
                    onChanged.run();
                } else {
                    onChanged.run();
                    render();
                    showExpiredNotice(activity);
                }
            });
        }

        void confirmExtendAll(int extraDays, Dialog choice) {
            long now = System.currentTimeMillis();
            if (!lock.isActive(now)) {
                if (choice != null) choice.dismiss();
                render();
                showExpiredNotice(activity);
                return;
            }
            long originalStart = lock.startedAtMs;
            long unlock = lock.untilMs + extraDays * RuleLock.DAY_MS;
            showThinkingConfirmDialog(activity, state, ConfirmMode.EXTEND_ALL, Map.of(), extraDays, unlock, () -> {
                long confirmedAt = System.currentTimeMillis();
                ZoneId zone = ZoneId.systemDefault();
                boolean saved = originalStart == lock.startedAtMs
                        && state.strengthenRuleLock(Set.of(), extraDays, confirmedAt, zone);
                if (choice != null) choice.dismiss();
                if (saved) {
                    render();
                    onChanged.run();
                } else {
                    onChanged.run();
                    render();
                    showExpiredNotice(activity);
                }
            });
        }

        void confirmExtendItems(Map<RuleLock.Item, Integer> extraDaysByItem, Dialog choice) {
            long now = System.currentTimeMillis();
            if (!lock.isActive(now)) {
                if (choice != null) choice.dismiss();
                render();
                showExpiredNotice(activity);
                return;
            }
            Map<RuleLock.Item, Integer> chosen = Map.copyOf(extraDaysByItem);
            long maxProjected = lock.untilMs;
            int maxDelta = 0;
            for (Map.Entry<RuleLock.Item, Integer> e : chosen.entrySet()) {
                long cur = lock.untilMs(e.getKey(), now);
                if (cur > 0L) {
                    maxProjected = Math.max(maxProjected, cur + e.getValue() * RuleLock.DAY_MS);
                }
                maxDelta = Math.max(maxDelta, e.getValue());
            }
            showThinkingConfirmDialog(activity, state, ConfirmMode.EXTEND_ITEMS, chosen, maxDelta, maxProjected, () -> {
                long confirmedAt = System.currentTimeMillis();
                ZoneId zone = ZoneId.systemDefault();
                boolean saved = state.extendRuleLockItems(chosen, confirmedAt, zone);
                if (choice != null) choice.dismiss();
                if (saved) {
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

    private static void showItemDurationSheet(MainActivity activity, RuleLock.Item item, int defaultDays,
                                              int currentDays, boolean hasOverride,
                                              Consumer<Integer> onPicked) {
        LinearLayout body = column(activity);
        Dialog[] dlgRef = new Dialog[1];
        for (int r = 0; r < 2; r++) {
            if (r > 0) gap(body, 8);
            LinearLayout line = row(activity);
            for (int c = 0; c < 3; c++) {
                if (c > 0) space(line, 8);
                int idx = r * 3 + c;
                boolean custom = idx == START_DAYS.length;
                int opt = custom ? 0 : START_DAYS[idx];
                boolean chosen = custom ? !isStandardDays(currentDays) : opt == currentDays;
                TextView btn = pillButton(activity,
                        custom ? (chosen ? "自定 " + currentDays + " 天" : "自定") : opt + " 天",
                        chosen ? BLUE_SOFT : SURFACE_SUBTLE, chosen ? BLUE : INK_SUB, 12, 40);
                btn.setBackground(touchCard(activity, chosen ? BLUE_SOFT : SURFACE_SUBTLE,
                        chosen ? blueStroke() : BORDER, 12));
                btn.setOnClickListener(v -> {
                    tapHaptic(v);
                    if (custom) {
                        FocusSheets.askNumberSheet(activity, "「" + item.label + "」锁定时长",
                                "1 到 90 天", currentDays, RuleLock.MIN_DAYS, RuleLock.MAX_DAYS, val -> {
                                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                                    onPicked.accept(val);
                                });
                    } else {
                        if (dlgRef[0] != null) dlgRef[0].dismiss();
                        onPicked.accept(opt);
                    }
                });
                weight(line, btn);
            }
            body.addView(line);
        }
        if (hasOverride) {
            gap(body, 12);
            TextView followDefault = secondaryButton(activity, "跟随默认（" + defaultDays + " 天）");
            followDefault.setOnClickListener(v -> {
                tapHaptic(v);
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                onPicked.accept(null);
            });
            body.addView(followDefault, -1, -2);
        }
        dlgRef[0] = bottomSheet(activity, "设置单项锁定时长", item.label, body);
    }

    private static void addGroups(Activity activity, LinearLayout body, Set<RuleLock.Item> visible,
                                  EnumSet<RuleLock.Item> selected,
                                  EnumMap<RuleLock.Item, Integer> overrides,
                                  IntSupplier defaultDaysSupplier,
                                  RuleLock existingLock,
                                  Consumer<RuleLock.Item> onActiveItemClick,
                                  List<Runnable> refreshers, Runnable refresh) {
        boolean editable = selected != null;
        long now = System.currentTimeMillis();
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
                line.setGravity(Gravity.CENTER_VERTICAL);
                pad(line, 0, editable ? 10 : 9);
                if (!editable) {
                    line.addView(iconView(activity, R.drawable.ic_lock, 14, BLUE));
                    space(line, 8);
                }
                LinearLayout copy = column(activity);
                copy.addView(ruleLabel(activity, item));
                if (editable) {
                    gap(copy, 3);
                    String sub = item.subtitle;
                    if (existingLock != null && existingLock.isLocked(item, now)) {
                        sub = "已锁 · 剩 " + formatCompactRemaining(existingLock.remainingMs(item, now)) + "（仅勾选且更长时延长）";
                    }
                    copy.addView(text(activity, sub, 11, MUTED, false));
                }
                weight(line, copy);
                space(line, 8);
                if (editable) {
                    if (overrides != null && defaultDaysSupplier != null) {
                        TextView durPill = chip(activity, "", SURFACE_SUBTLE, INK_SUB);
                        durPill.setOnClickListener(v -> {
                            tapHaptic(v);
                            if (activity instanceof MainActivity ma) {
                                int defD = defaultDaysSupplier.getAsInt();
                                boolean hasOv = overrides.containsKey(item);
                                int curD = hasOv ? overrides.get(item) : defD;
                                showItemDurationSheet(ma, item, defD, curD, hasOv, picked -> {
                                    if (picked == null) overrides.remove(item);
                                    else overrides.put(item, picked);
                                    selected.add(item);
                                    refresh.run();
                                });
                            }
                        });
                        refreshers.add(() -> {
                            boolean on = selected.contains(item);
                            durPill.setVisibility(on ? View.VISIBLE : View.GONE);
                            if (on) {
                                int defD = defaultDaysSupplier.getAsInt();
                                boolean hasOv = overrides.containsKey(item);
                                int curD = hasOv ? overrides.get(item) : defD;
                                durPill.setText(curD + " 天");
                                durPill.setTextColor(hasOv ? BLUE : INK_SUB);
                                durPill.setBackground(touchCard(activity,
                                        hasOv ? BLUE_SOFT : CARD, hasOv ? blueStroke() : BORDER, 8));
                            }
                        });
                        line.addView(durPill);
                        space(line, 6);
                    }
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
                    String badgeLabel = existingLock != null
                            ? ("剩 " + formatCompactRemaining(existingLock.remainingMs(item, now)))
                            : "锁定中";
                    line.addView(chip(activity, badgeLabel, BLUE_SOFT, BLUE));
                    if (onActiveItemClick != null) {
                        line.setFocusable(true);
                        line.setOnClickListener(v -> {
                            tapHaptic(v);
                            onActiveItemClick.accept(item);
                        });
                    }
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

    private static void showThinkingConfirmDialog(MainActivity activity, FocusState state, ConfirmMode mode,
                                                   Map<RuleLock.Item, Integer> itemDays, int summaryDays,
                                                   long unlock, Runnable onConfirm) {
        boolean strengthening = mode != ConfirmMode.ACTIVATE;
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
        String headingText = switch (mode) {
            case ACTIVATE -> "确认开启规则锁定？";
            case APPEND -> "确认追加锁定规则？";
            case EXTEND_ALL -> "确认延长锁定时长？";
            case EXTEND_ITEMS -> "确认延长所选规则？";
        };
        card.addView(centered(activity, headingText, 17, INK, true));
        gap(card, 4);
        card.addView(centered(activity, "请核对本次生效的规则与解锁时间", 12, MUTED, false));
        gap(card, 12);

        LinearLayout summary = column(activity);
        LinearLayout period = column(activity);
        period.setBackground(cardBg(activity, BLUE_SOFT, blueStroke(), 13));
        pad(period, 12, 10);
        String term = switch (mode) {
            case ACTIVATE -> "锁定 " + itemDays.size() + " 项 · " + formatDaysSpan(itemDays);
            case APPEND -> "追加/加严 " + itemDays.size() + " 项 · " + formatDaysSpan(itemDays);
            case EXTEND_ALL -> "全部延长 " + summaryDays + " 天 · 共 " + (state.ruleLock.totalDays + summaryDays) + " 天";
            case EXTEND_ITEMS -> "单项延长 " + itemDays.size() + " 项 · 最多 +" + summaryDays + " 天";
        };
        period.addView(text(activity, term, 14, BLUE, true));
        gap(period, 3);
        TextView unlockTime = text(activity, "", 12, INK_SUB, false);
        period.addView(unlockTime);
        summary.addView(period);
        gap(summary, 10);
        summary.addView(note(activity, "确认后，到期前无法在松时内提前解除、缩短或放宽已锁规则。"
                        + "请先确认锁定期间能打开系统电话和必要的通讯、导航、工作及就医应用。无法确认时，请返回修改。",
                AMBER_SOFT, amberStroke(), AMBER));

        Set<RuleLock.Item> items = itemDays.keySet();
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
        if (!itemDays.isEmpty()) {
            gap(summary, 10);
            String listTitle = switch (mode) {
                case ACTIVATE -> "本次锁定 " + itemDays.size() + " 项";
                case APPEND -> "本次追加/加严 " + itemDays.size() + " 项";
                case EXTEND_ITEMS -> "本次延长 " + itemDays.size() + " 项";
                default -> "";
            };
            summary.addView(text(activity, listTitle, 13, INK, true));
            for (RuleLock.Item item : RuleLock.Item.values()) {
                Integer d = itemDays.get(item);
                if (d == null) continue;
                gap(summary, 7);
                LinearLayout entry = row(activity);
                entry.setGravity(Gravity.CENTER_VERTICAL);
                weight(entry, ruleLabel(activity, item));
                space(entry, 6);
                String tag = mode == ConfirmMode.EXTEND_ITEMS ? ("+" + d + " 天") : (d + " 天");
                entry.addView(chip(activity, tag, BLUE_SOFT, BLUE));
                summary.addView(entry);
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
                long projectedUnlock = strengthening ? unlock : System.currentTimeMillis() + left + summaryDays * RuleLock.DAY_MS;
                String prefix = mode == ConfirmMode.ACTIVATE ? "最晚预计解锁于 " : "最晚解锁于 ";
                MainActivity.setTextIfChanged(unlockTime, prefix + formatUnlockTime(projectedUnlock, zone));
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
        long itemUntil = state.ruleLock.untilMs(item, System.currentTimeMillis());
        long displayUntil = itemUntil > 0L ? itemUntil : state.ruleLock.untilMs;
        infoDialog(activity, R.drawable.ic_lock, AMBER_SOFT, AMBER, item.label + "已锁定",
                item.subtitle + "。\n解锁于 " + formatUnlockTime(displayUntil, ZoneId.systemDefault()), "知道了");
    }

    static void showBackupLockedNotice(Activity activity, FocusState state) {
        haptic(activity.getWindow().getDecorView(), state.hapticFeedback, HapticKind.REJECT);
        infoDialog(activity, R.drawable.ic_lock, AMBER_SOFT, AMBER, "锁定期间暂不可恢复",
                "可继续自动备份与导出。恢复功能将于 "
                        + formatUnlockTime(state.ruleLock.untilMs, ZoneId.systemDefault()) + " 解锁。", "知道了");
    }

    private static void showExpiredNotice(Activity activity) {
        infoDialog(activity, R.drawable.ic_lock, BLUE_SOFT, BLUE, "锁定状态已更新",
                "请返回规则锁定查看当前状态。", "知道了");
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

    private static int minDays(Map<RuleLock.Item, Integer> map) {
        int min = RuleLock.MAX_DAYS;
        for (int d : map.values()) min = Math.min(min, d);
        return min;
    }

    private static int maxDays(Map<RuleLock.Item, Integer> map) {
        int max = RuleLock.MIN_DAYS;
        for (int d : map.values()) max = Math.max(max, d);
        return max;
    }

    private static String formatDaysSpan(Map<RuleLock.Item, Integer> map) {
        int min = minDays(map);
        int max = maxDays(map);
        return min == max ? (min + " 天") : (min + "–" + max + " 天");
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
