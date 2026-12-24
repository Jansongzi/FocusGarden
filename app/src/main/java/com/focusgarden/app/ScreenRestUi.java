package com.focusgarden.app;

import android.app.Dialog;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.IntConsumer;

import static com.focusgarden.app.GardenUi.*;
import static com.focusgarden.app.FocusState.MINUTE;

final class ScreenRestUi {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final String RULES = "每天 06:00–23:00，连续息屏满 5 分钟后从头计入。充电、听歌和系统息屏显示都可以。"
            + "未解锁亮屏不超过 15 秒可续算，累计容错 60 秒，亮屏时间不计入。\n\n"
            + "自律和目的模式（含暂停和休息）、睡眠时段及躺平时不累计。不随时间获取模式加倍，不计入自律天数或宝箱。"
            + "不限单次时长，每日最多可领取 25 分钟。监测中断、重启或时间异常不补算。\n\n"
            + "解锁后可领取，零散进度当天累计。凌晨 04:00 清空未领取奖励和进度。";
    private final MainActivity activity;
    private final FocusState state;
    final LinearLayout body;
    final TextView subtitle;
    private final TextView earned, progress, status, last;
    private final CapsuleBar bar;
    private final Runnable guard;
    private long lastUpdate;
    private long lastTicks = -1, lastEffective = -1;
    private int lastClaimed = -1;
    private boolean connected;

    ScreenRestUi(MainActivity a, FocusState s, Runnable guard, Runnable changed) {
        activity = a;
        state = s;
        this.guard = guard;
        subtitle = text(a, "", 12, MUTED, false);
        body = column(a);
        LinearLayout line = row(a);
        weight(line, titleWithInfo(a, "今日已获得", 14, INK, "息屏奖励说明", RULES));
        earned = text(a, "", 15, BLUE, true);
        line.addView(earned);
        body.addView(line);
        gap(body, 10);
        bar = new CapsuleBar(a);
        bar.setColors(LINE, BLUE);
        body.addView(bar, -1, dp(a, 7));
        gap(body, 8);
        progress = text(a, "", 13, INK_SUB, false);
        body.addView(progress);
        last = text(a, "", 12, INK_SUB, false);
        body.addView(last);
        status = text(a, "", 12, MUTED, false);
        status.setPadding(0, dp(a, 10), 0, dp(a, 10));
        body.addView(status);
        TextView settings = secondaryButton(a, "息屏奖励设置");
        settings.setOnClickListener(v -> { tapHaptic(v); edit(changed); });
        body.addView(settings);
        refresh(System.currentTimeMillis(), ZoneId.systemDefault());
    }

    void refresh(long now, ZoneId zone) {
        ScreenRest config = state.screenRest;
        var d = state.day(FocusState.date(now, zone)).rest;
        boolean live = FocusService.isConnected();
        if (live == connected && lastTicks == d.ticks && lastClaimed == d.claimed
                && lastEffective == d.effective && lastUpdate / MINUTE == now / MINUTE) return;
        connected = live;
        lastTicks = d.ticks;
        lastClaimed = d.claimed;
        lastEffective = d.effective;
        lastUpdate = now;
        boolean capped = d.earned() >= config.cap;
        subtitle.setText(!config.enabled ? "已关闭" : capped ? "今日已达上限" : !live ? "需开启应用监测"
                : "有效息屏 " + duration(d.effective));
        earned.setText(d.earned() + " / " + config.cap + " 分钟");
        long fraction = d.ticks % ScreenRest.UNIT;
        bar.setProgress(capped ? 1f : fraction / (float)ScreenRest.UNIT);
        long missing = (ScreenRest.UNIT - fraction + (60 / config.ratio) - 1) / (60 / config.ratio);
        progress.setText(capped ? "今天已经达标，享受屏幕之外的生活吧。" :
                "再息屏 " + FocusState.timeLabel(missing) + " 可得 1 分钟");
        last.setVisibility(d.lastEffective > 0 ? View.VISIBLE : View.GONE);
        if (d.lastEffective > 0) {
            last.setPadding(0, dp(activity, 8), 0, 0);
            last.setText("最近一次  " + HM.format(Instant.ofEpochMilli(d.start).atZone(zone)) + " – "
                    + HM.format(Instant.ofEpochMilli(d.end).atZone(zone)) + "  ·  有效 " + duration(d.lastEffective)
                    + (d.lastGain > 0 ? "  ·  +" + d.lastGain + " 分钟" : ""));
        }
        String hint = !config.enabled ? "已暂停累计，已获得的奖励仍可在重置前领取。"
                : !live ? "监测服务未连接，前往强力守护检查 ›"
                : ScreenRest.blocked(state, now) || state.active() ? "当前模式暂停累计"
                : !ScreenRest.inWindow(state, now, zone) ? "当前不在奖励时段，白天重新息屏后开始。"
                : "连续息屏满 5 分钟起算，解锁后结算。";
        status.setText(hint + "\n待领取 " + duration(d.pending()) + "，凌晨 04:00 清空奖励和进度。");
        status.setTextColor(!live && config.enabled ? BLUE : MUTED);
        status.setOnClickListener(!live && config.enabled ? v -> guard.run() : null);
    }

    private void options(LinearLayout parent, String label, int[] values, int value, IntConsumer choose) {
        gap(parent, 16);
        parent.addView(text(activity, label, 14, INK, true));
        gap(parent, 8);
        String[] labels = new String[values.length];
        int current = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = String.valueOf(values[i]);
            if (values[i] == value) current = i;
        }
        parent.addView(chipRow(activity, labels, current, i -> choose.accept(values[i])));
    }

    private void edit(Runnable changed) {
        var previous = state.screenRest.config();
        LinearLayout content = column(activity);
        LinearLayout header = row(activity);
        weight(header, text(activity, "开启息屏奖励", 16, INK, true));
        SwitchView enabled = new SwitchView(activity, previous.enabled());
        enabled.setContentDescription("开启息屏奖励");
        header.addView(enabled);
        content.addView(header);
        LinearLayout choices = column(activity);
        content.addView(choices);
        int[] values = {previous.ratio(), previous.cap()};
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            choices.removeAllViews();
            options(choices, "兑换 1 分钟所需息屏时长（分钟）", ScreenRest.RATIOS, values[0], n -> { values[0]=n; draw[0].run(); });
            options(choices, "每日奖励上限（分钟）", ScreenRest.CAPS, values[1], n -> { values[1]=n; draw[0].run(); });
            choices.addView(text(activity, "\n不限单次息屏时长，每日最多可领取 " + values[1] + " 分钟，零散进度当天累计。", 12, INK_SUB, false));
        };
        draw[0].run();
        boolean[] on = {previous.enabled()};
        choices.setVisibility(on[0] ? View.VISIBLE : View.GONE);
        enabled.setOnToggleListener(active -> {
            on[0] = active;
            choices.setVisibility(active ? View.VISIBLE : View.GONE);
        });
        gap(content, 16);
        content.addView(text(activity, "仅影响新记录。提高收益或上限首次免费，之后每次消耗 15 分钟。降低收益、关闭功能免费。", 13, MUTED, false));
        gap(content, 14);
        TextView save = primaryButton(activity, "保存设置");
        content.addView(save);
        Dialog sheet = bottomSheet(activity, "息屏奖励设置", null, content, true, "息屏奖励说明", RULES);
        save.setOnClickListener(v -> {
            ScreenRest.Config next = on[0] ? new ScreenRest.Config(true, values[0], values[1])
                    : new ScreenRest.Config(false, previous.ratio(), previous.cap());
            if (previous.equals(next)) { sheet.dismiss(); return; }
            int cost = next.ratio() < previous.ratio() || next.cap() > previous.cap() ? 15 : 0;
            FocusSheets.confirmPaidChange(activity, state, ScreenRest.KEY, "调整息屏奖励",
                    "每 " + next.ratio() + " 分钟兑换 1 分钟，不限单次时长，每日最多获得 " + next.cap() + " 分钟。", cost, false,
                    () -> {
                        long now = System.currentTimeMillis();
                        return previous.equals(state.screenRest.config()) && RuleLockUi.allowChange(activity, state,
                                state.isRuleLocked(RuleLock.Item.SCREEN_REST, now) ? RuleLock.Item.SCREEN_REST : RuleLock.Item.DAILY_CAPS,
                                state.canSetRest(next, now));
                    }, () -> {
                        state.screenRest.apply(next);
                        sheet.dismiss();
                        changed.run();
                    });
        });
    }
}
