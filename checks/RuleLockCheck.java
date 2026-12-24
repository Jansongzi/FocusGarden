package com.focusgarden.app;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static com.focusgarden.app.FocusState.MINUTE;
import static com.focusgarden.app.RuleLock.DAY_MS;
import static com.focusgarden.app.RuleLock.Item.*;

public final class RuleLockCheck {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final long NOW = Instant.parse("2026-12-02T23:15:00+08:00").toEpochMilli();

    public static void main(String[] args) {
        checkActivation();
        checkPresets();
        checkStrengtheningAndExpiry();
        checkAppRules();
        checkEconomy();
        checkChallenges();
        checkGuardAndDebug();
        checkGuardRecovery();
        checkPerItemDurationsAndAppend();
        checkCustomSchemes();
        System.out.println("PASS: RuleLock presets, duration boundaries, one-way strengthening, expiry, guard recovery, per-item durations and custom schemes");
    }

    private static void checkActivation() {
        var lock = new RuleLock();
        equal(false, lock.activate(Set.of(RATE_MODE), 0, NOW));
        equal(false, lock.activate(Set.of(RATE_MODE), 91, NOW));
        equal(false, lock.activate(Set.of(RATE_MODE), 1, 0L));
        equal(false, lock.activate(Set.of(), 1, NOW));
        equal(false, lock.activate(Arrays.asList((RuleLock.Item) null), 1, NOW));
        equal(false, lock.activate(null, 1, NOW));
        for (int days = 1; days <= 90; days++) {
            equal(true, lock.activate(Arrays.asList(null, RATE_MODE, RATE_MODE), days, NOW));
            equal(false, lock.activate(Set.of(RATE_MODE), days, NOW));
            equal(NOW, lock.startedAtMs);
            equal(NOW + days * DAY_MS, lock.untilMs);
            equal(days, lock.totalDays);
            equal(Set.of(RATE_MODE), lock.items());
            equal(days * DAY_MS, lock.remainingMs(NOW));
            equal(0f, lock.progress(NOW - 1));
            equal(0.5f, lock.progress(NOW + days * DAY_MS / 2));
            equal(true, lock.isActive(lock.untilMs - 1));
            equal(false, lock.isActive(lock.untilMs));
            equal(true, lock.expireIfNeeded(lock.untilMs));
            equal(Set.of(), lock.items());
        }
        equal(RATE_MODE, RuleLock.Item.fromName("RATE_MODE"));
        equal(null, RuleLock.Item.fromName("FUTURE_ITEM"));
        equal(null, RuleLock.Item.fromName(null));
    }

    private static void checkPresets() {
        equal(3, RuleLock.Preset.GENTLE.defaultDays);
        equal(Set.of(LIMITED_APPS, LEARNING_APPS, GLOBAL_ALLOWLIST, RATE_MODE, DAILY_CAPS),
                RuleLock.Preset.GENTLE.defaultItems);
        equal(7, RuleLock.Preset.SPRINT.defaultDays);
        equal(Set.of(LIMITED_APPS, LEARNING_APPS, GLOBAL_ALLOWLIST, RATE_MODE, SPECIAL_MODES, DAILY_CAPS,
                STEP_CONFIG, EARLY_SLEEP, ABSTINENCE, DEVICE_ADMIN), RuleLock.Preset.SPRINT.defaultItems);
        equal(14, RuleLock.Preset.STRICT.defaultDays);
        equal(EnumSet.allOf(RuleLock.Item.class), RuleLock.Preset.STRICT.defaultItems);
        equal(20, RuleLock.Preset.STRICT.defaultItems.size());
    }

    private static void checkStrengtheningAndExpiry() {
        var state = locked(Set.of(LIMITED_APPS), 3);
        var lock = state.ruleLock;
        equal(false, state.strengthenRuleLock(Set.of(EARLY_SLEEP), -1, NOW, ZONE));
        equal(false, state.strengthenRuleLock(Set.of(EARLY_SLEEP), 88, NOW, ZONE));
        equal(false, state.strengthenRuleLock(Set.of(), Integer.MAX_VALUE, NOW, ZONE));
        equal(false, state.strengthenRuleLock(Set.of(LIMITED_APPS), 0, NOW, ZONE));
        equal(false, state.bedtime);

        equal(true, state.strengthenRuleLock(List.of(EARLY_SLEEP, SETTINGS_GUARD), 0, NOW + 1, ZONE));
        equal(true, state.bedtime);
        equal(true, state.guardSettingsDuringFocus);
        equal(true, state.strengthenRuleLock(Set.of(), 87, NOW + MINUTE, ZONE));
        equal(90, lock.totalDays);
        equal(0, lock.remainingExtendableDays());
        equal(Set.of(LIMITED_APPS, EARLY_SLEEP, SETTINGS_GUARD), lock.items());
        equal(NOW, lock.startedAtMs);
        equal(NOW + 90 * DAY_MS, lock.untilMs);
        hasLog(state, NOW, "开启锁定模式");
        hasLog(state, NOW + MINUTE, "加严锁定模式");

        long expiry = lock.untilMs;
        equal(false, state.evaluateRuleLock(expiry - 1, ZONE));
        equal(true, state.evaluateRuleLock(expiry, ZONE));
        hasLog(state, expiry, "锁定模式已到期解锁");
        equal(false, state.evaluateRuleLock(expiry + 1, ZONE));
        equal(0L, lock.startedAtMs);
        equal(0L, lock.untilMs);
        equal(0, lock.totalDays);
        equal(Set.of(), lock.items());
        equal(true, state.bedtime);
        equal(false, state.isSettingsBypassBlocked(expiry));
        equal(false, state.strengthenRuleLock(Set.of(EARLY_SLEEP), 1, expiry, ZONE));

        var expiredWhileEditing = locked(Set.of(LIMITED_APPS), 1);
        equal(false, expiredWhileEditing.strengthenRuleLock(Set.of(EARLY_SLEEP), 1, NOW + DAY_MS, ZONE));
        hasLog(expiredWhileEditing, NOW + DAY_MS, "锁定模式已到期解锁");
    }

    private static void checkAppRules() {
        var state = locked(Set.of(LIMITED_APPS, LEARNING_APPS, GLOBAL_ALLOWLIST), 1);
        var limited = new FocusState.Rule("视频", FocusState.Category.LIMITED);
        var learning = new FocusState.Rule("学习", FocusState.Category.LEARNING);
        equal(true, state.putRule("video", limited, NOW));
        equal(false, state.removeRule("video", NOW));
        equal(false, state.putRule("video", learning, NOW));
        equal(false, state.putRule("new-study", learning, NOW));
        equal(limited, state.rules.get("video"));
        equal(true, state.canRemoveLimitedRule(learning, NOW));
        equal(true, state.canAddLearningRule(learning, NOW));
        state.globalAllowlist.addAll(Set.of("original", "removed"));
        equal(false, state.setGlobalAllowlist(Set.of("original", "new"), NOW));
        equal(Set.of("original", "removed"), state.globalAllowlist);
        equal(true, state.setGlobalAllowlist(Set.of("original"), NOW));
        equal(Set.of("original"), state.globalAllowlist);
        equal(true, state.setGlobalAllowlist(Set.of("original", "video"), NOW));
        equal(Set.of("original"), state.globalAllowlist);
        equal(true, state.removeRule("video", NOW + DAY_MS));
        equal(true, state.putRule("new-study", learning, NOW + DAY_MS));
        equal(true, state.setGlobalAllowlist(Set.of("new"), NOW + DAY_MS));
    }

    private static void checkEconomy() {
        var state = locked(Set.of(RATE_MODE, SPECIAL_MODES, DAILY_CAPS, STEP_CONFIG, VAULT_WITHDRAW), 2);
        state.creditMs = 100 * MINUTE;
        state.indulgentPasses = 2;
        state.layFlatCards = 1;
        equal(FocusState.ModeSwitchCheck.RULE_LOCKED, state.switchMode(FocusState.RateMode.RELAXED, NOW, ZONE));
        equal(FocusState.ModeSwitchCheck.OK, state.switchMode(FocusState.RateMode.MODERATE, NOW, ZONE));
        equal(FocusState.ModeSwitchCheck.RULE_LOCKED, state.checkSwitchMode(FocusState.RateMode.EASY, NOW, ZONE));
        state.rateMode = FocusState.RateMode.INDULGENT;
        state.indulgentActiveDate = FocusState.date(NOW, ZONE);
        equal(FocusState.ModeSwitchCheck.RULE_LOCKED, state.checkSwitchMode(FocusState.RateMode.EASY, NOW, ZONE));
        state.rateMode = FocusState.RateMode.MODERATE;
        equal(false, state.activateIndulgentMode(NOW, ZONE));
        equal(false, state.activateLayFlatMode(NOW, ZONE));
        equal(2, state.indulgentPasses);
        equal(1, state.layFlatCards);
        equal(true, state.exchangeLayFlatCard(NOW, ZONE));

        equal(MINUTE, state.depositToVault(MINUTE, NOW, ZONE));
        equal(0L, state.withdrawFromVault(MINUTE, NOW, ZONE));
        equal(MINUTE, state.vaultMs);
        equal(true, state.canChangeDailyCap(30, 20, NOW));
        equal(true, state.canChangeDailyCap(30, 30, NOW));
        equal(false, state.canChangeDailyCap(30, 31, NOW));
        equal(true, state.canChangeStepConfig(1000, 10, 2000, 5, NOW));
        equal(false, state.canChangeStepConfig(2000, 10, 1000, 5, NOW));
        equal(false, state.canChangeStepConfig(1000, 5, 2000, 10, NOW));

        long unlock = state.ruleLock.untilMs;
        equal(MINUTE, state.withdrawFromVault(MINUTE, unlock, ZONE));
        equal(true, state.canChangeDailyCap(30, 31, unlock));
        equal(true, state.canChangeStepConfig(2000, 5, 1000, 10, unlock));
        equal(true, state.activateLayFlatMode(unlock, ZONE));
    }

    private static void checkChallenges() {
        var state = locked(Set.of(EARLY_SLEEP, ABSTINENCE, AREA_POINTS), 1);
        state.creditMs = 100 * MINUTE;
        equal(true, state.bedtime);
        equal(true, state.isSleepLocked(NOW, ZONE));
        equal(false, state.exitActiveSleepLock(NOW, ZONE));
        equal(false, state.delayActiveSleepLock(1410, 420, NOW, ZONE));
        equal(false, state.failEarlySleepByConfigChange(NOW, ZONE, "test", true));
        state.changeSleepSchedule(1410, 450, NOW, ZONE);
        equal(1380, state.sleepStart);
        equal(420, state.sleepEnd);
        equal(100 * MINUTE, state.creditMs);
        state.rateMode = FocusState.RateMode.LAY_FLAT;
        equal(false, state.suspendBedtimeForToday(NOW, ZONE));
        equal(true, state.isSleepLocked(NOW, ZONE));

        var links = Set.of("video");
        state.addAbstinenceTrackedMinutes("habit", "短视频", NOW, 1440, 10, "", 0, 0, links, NOW, "");
        var habit = state.abstinences.get("habit");
        equal(false, state.removeAbstinence("habit", NOW));
        equal(false, state.canModifyAbstinence(habit, 1439, 10, "", links, NOW));
        equal(false, state.canModifyAbstinence(habit, 1440, 11, "", links, NOW));
        equal(false, state.canModifyAbstinence(habit, 1440, 10, "", Set.of(), NOW));
        state.updateAbstinenceMinutes("habit", "短视频", NOW, 1440, 10, "", 0, 0, Set.of(), NOW, true, "");
        equal(links, habit.linkedPackages);
        state.updateAbstinenceMinutes("habit", "短视频", NOW, 2880, 5, "", 0, 0,
                Set.of("video", "games"), NOW, true, "读书");
        equal(2880, habit.targetMinutes());
        equal(5, habit.rewardMinutes);
        equal(Set.of("video", "games"), habit.linkedPackages);
        equal(false, state.canModifyAbstinence(habit, 2880, 5, "", habit.linkedPackages, NOW));

        var fix = new AreaCheckIn.Fix(30, 120, 8, 30_000, false);
        var point = state.saveAreaPoint(null, "图书馆", 100, fix, 30_000, NOW);
        equal(true, point != null);
        equal(null, state.saveAreaPoint(point, "图书馆", 200, null, 30_000, NOW));
        equal(false, state.removeAreaPoint(point, NOW));
        equal(true, state.removeAreaPoint(point, NOW + DAY_MS));
        equal(true, state.removeAbstinence("habit", NOW + DAY_MS));
    }

    private static void checkGuardAndDebug() {
        var state = locked(Set.of(DEVICE_ADMIN, SETTINGS_GUARD, KEEP_ALIVE), 1);
        equal(false, state.canDisableDeviceAdmin(NOW));
        equal(true, state.guardSettingsDuringFocus);
        equal(false, state.setGuardSettingsDuringFocus(false, NOW));
        equal(true, state.isSettingsBypassBlocked(NOW));
        equal(true, state.setFloatingBall(true, NOW));
        equal(true, state.setExcludeFromRecents(true, NOW));
        equal(false, state.setFloatingBall(false, NOW));
        equal(false, state.setExcludeFromRecents(false, NOW));
        equal(true, state.floatingBall);
        equal(true, state.excludeFromRecents);

        state.debugUnlockAll(NOW, ZONE);
        equal(false, state.isRuleLockActive(NOW));
        equal(true, state.canDisableDeviceAdmin(NOW));
        equal(false, state.isSettingsBypassBlocked(NOW));
        equal(true, state.setGuardSettingsDuringFocus(false, NOW));
        equal(true, state.setFloatingBall(false, NOW));
        equal(true, state.setExcludeFromRecents(false, NOW));
        hasLog(state, NOW, "调试一键解锁");
    }

    private static void checkGuardRecovery() {
        var guards = EnumSet.of(ACCESSIBILITY, USAGE_ACCESS, OVERLAY_PERMISSION, NOTIFICATION_PERMISSION,
                BATTERY_EXEMPTION, KEEP_ALIVE_WALLPAPER);
        var state = locked(Set.of(DEVICE_ADMIN), 1);
        long addedAt = NOW + MINUTE;
        for (var guard : guards) equal(true, state.canOpenGuardSettings(guard, true, addedAt));

        equal(true, state.strengthenRuleLock(guards, 0, addedAt, ZONE));
        equal(NOW + DAY_MS, state.ruleLock.untilMs);
        for (var guard : guards) {
            equal(true, guard.hasSystemRecovery());
            equal(false, state.canOpenGuardSettings(guard, true, addedAt));
            equal(true, state.canOpenGuardSettings(guard, false, addedAt + MINUTE));
            equal(false, state.canOpenGuardSettings(guard, true, addedAt + 2 * MINUTE));
            equal(true, state.canOpenGuardSettings(guard, true, NOW + DAY_MS));
        }
    }

    private static void checkPerItemDurationsAndAppend() {
        var state = new FocusState();
        state.applyFreshInstallDefaults(NOW, ZONE);
        var initial = new java.util.EnumMap<RuleLock.Item, Integer>(RuleLock.Item.class);
        initial.put(RATE_MODE, 1);
        initial.put(LIMITED_APPS, 5);
        equal(true, state.activateRuleLock(initial, NOW, ZONE));
        var lock = state.ruleLock;
        equal(true, lock.hasMixedDeadlines(NOW));
        equal(NOW + DAY_MS, lock.untilMs(RATE_MODE, NOW));
        equal(NOW + 5 * DAY_MS, lock.untilMs(LIMITED_APPS, NOW));
        equal(NOW + DAY_MS, lock.nextExpiryMs(NOW));

        // Append: adds ABSTINENCE (3d), extends RATE_MODE (1d -> 4d), does NOT shorten LIMITED_APPS (5d vs 2d)
        var append = new java.util.EnumMap<RuleLock.Item, Integer>(RuleLock.Item.class);
        append.put(ABSTINENCE, 3);
        append.put(RATE_MODE, 4);
        append.put(LIMITED_APPS, 2);
        equal(true, state.appendRuleLock(append, NOW, ZONE));
        equal(NOW + 3 * DAY_MS, lock.untilMs(ABSTINENCE, NOW));
        equal(NOW + 4 * DAY_MS, lock.untilMs(RATE_MODE, NOW));
        equal(NOW + 5 * DAY_MS, lock.untilMs(LIMITED_APPS, NOW));
        hasLog(state, NOW, "追加规则锁定");

        // Per-item extend on ABSTINENCE (+3d -> 6d)
        var ext = new java.util.EnumMap<RuleLock.Item, Integer>(RuleLock.Item.class);
        ext.put(ABSTINENCE, 3);
        equal(true, state.extendRuleLockItems(ext, NOW, ZONE));
        equal(NOW + 6 * DAY_MS, lock.untilMs(ABSTINENCE, NOW));
        equal(NOW + 5 * DAY_MS, lock.untilMs(LIMITED_APPS, NOW));
        equal(false, state.extendRuleLockItems(java.util.Map.of(ABSTINENCE, 85), NOW, ZONE));
        hasLog(state, NOW, "延长规则锁定");

        // Staggered partial expiry: at 4d, RATE_MODE unlocks while LIMITED_APPS & ABSTINENCE stay locked
        equal(true, state.evaluateRuleLock(NOW + 4 * DAY_MS, ZONE));
        equal(true, lock.isActive(NOW + 4 * DAY_MS));
        equal(false, lock.isLocked(RATE_MODE, NOW + 4 * DAY_MS));
        equal(true, lock.isLocked(LIMITED_APPS, NOW + 4 * DAY_MS));
        equal(true, lock.isLocked(ABSTINENCE, NOW + 4 * DAY_MS));
        hasLog(state, NOW + 4 * DAY_MS, "部分锁定规则已到期解锁");
    }

    private static void checkCustomSchemes() {
        var state = new FocusState();
        var items = new java.util.EnumMap<RuleLock.Item, Integer>(RuleLock.Item.class);
        items.put(LIMITED_APPS, 7);
        items.put(EARLY_SLEEP, 3);
        var saved = state.saveRuleLockScheme(null, "考试周", 7, items);
        equal(true, saved != null);
        equal(1, state.ruleLockSchemes.size());
        equal("2 项 · 3–7 天", saved.summary());
        var updated = state.saveRuleLockScheme(saved.id(), "期末严守", 7, items);
        equal(saved.id(), updated.id());
        equal(1, state.ruleLockSchemes.size());
        equal("期末严守", state.ruleLockSchemes.get(0).name());
        equal(true, state.deleteRuleLockScheme(saved.id()));
        equal(0, state.ruleLockSchemes.size());
    }

    private static FocusState locked(Set<RuleLock.Item> items, int days) {
        var state = new FocusState();
        state.applyFreshInstallDefaults(NOW, ZONE);
        equal(true, state.activateRuleLock(items, days, NOW, ZONE));
        return state;
    }

    private static void hasLog(FocusState state, long now, String title) {
        equal(true, state.day(FocusState.date(now, ZONE)).events.stream().anyMatch(event -> event.title().equals(title)));
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
