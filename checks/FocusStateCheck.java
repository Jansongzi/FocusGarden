package com.focusgarden.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static com.focusgarden.app.FocusState.MINUTE;
import static com.focusgarden.app.FocusState.Category.*;
import static com.focusgarden.app.FocusState.Restriction.*;

final class FocusStateCheck {
    private static final String STUDY = "test.reading";
    private static final String VIDEO = "test.video";
    private static final ZoneId UTC = ZoneId.of("UTC");

    public static void main(String[] args) {
        long noon = at("2026-11-22T12:00:00Z");
        var state = new FocusState();
        // v1.5.1 defaults: MODERATE (3:1), 04:00 AM reset, 2h vault cap, 35m sleep config cost
        equal(FocusState.RateMode.MODERATE, state.rateMode);
        equal(FocusState.RESET_HOUR, 4);
        equal(120 * MINUTE, FocusState.MAX_VAULT_MS);
        equal(35, FocusState.SLEEP_CONFIG_COST_MINUTES);
        equal(30, FocusState.MODE_SWITCH_COST_MINUTES);
        equal(30, FocusState.DAILY_CAP_CHANGE_COST_MINUTES);
        equal(FocusState.THEME_SYSTEM, state.themeMode);
        equal(FocusState.PALETTE_SAGE, state.colorTheme);
        equal(true, state.isShopItemOwned(ShopCatalog.SAGE_APP_THEME));
        equal(true, state.isShopItemOwned(ShopCatalog.DEFAULT_APP_THEME));
        equal(true, state.setColorTheme(FocusState.PALETTE_BLUE));
        equal(true, state.setColorTheme(FocusState.PALETTE_SAKURA));
        equal(false, state.setColorTheme(FocusState.PALETTE_INDULGENT));
        equal(false, state.setColorTheme(FocusState.PALETTE_LAY_FLAT));
        equal(false, state.setColorTheme(99));
        equal(true, state.setColorTheme(FocusState.PALETTE_SAGE));
        checkAppThemePurchase(noon);
        checkFreshInstallAndOnboarding(noon);
        checkScopedRules(noon);
        checkSleepProtectionAndManualLearning(noon);
        checkAbstinenceGarden(noon);
        checkAbstinenceTrees(noon);
        equal(3, FocusState.INDULGENT_UNLOCK_DAYS);
        equal(5, FocusState.MAX_INDULGENT_CARDS);
        equal(2, FocusState.INDULGENT_CARDS_PER_LAY_FLAT);
        equal(2, FocusState.MAX_LAY_FLAT_CARDS);
        equal(33, state.offlinePercent);
        equal(33, state.learningPercent);
        equal(33, state.focusPercent);
        equal(15, state.earlySleepRewardMinutes);
        equal(2000, state.stepsPerReward);
        equal(5, state.stepRewardMinutes);
        equal(30, state.todoDailyCapMinutes);
        equal(25, state.habitDailyCapMinutes);
        equal(30, state.stepDailyCapMinutes);
        equal(2, state.rewards.size());

        state.rules.put(STUDY, new FocusState.Rule("Reading", LEARNING));
        state.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));

        // Learning earns pending time, while the shared balance changes only after redemption.
        state.addUsage(STUDY, noon, noon + 9 * MINUTE, UTC);
        equal(0L, state.creditMs);
        equal(3 * MINUTE, state.claimLearning(noon + 9 * MINUTE, UTC));
        equal(0L, state.claimLearning(noon + 9 * MINUTE, UTC));
        equal(3 * MINUTE, state.creditMs);
        state.addUsage(VIDEO, noon, noon + 150_000, UTC);
        equal(30_000L, state.creditMs);
        state.addUsage(VIDEO, noon + 150_000, noon + 270_000, UTC);
        equal(0L, state.creditMs);
        equal(180_000L, state.used(VIDEO, "2026-11-22"));
        equal(BUDGET, state.restriction(VIDEO, noon + 270_000, UTC));

        // 04:00 AM reset boundary: 03:59:59Z stays in 2026-11-22; 04:00:00Z starts 2026-11-23
        equal("2026-11-22", FocusState.date(at("2026-11-23T03:59:59Z"), UTC));
        equal("2026-11-23", FocusState.date(at("2026-11-23T04:00:00Z"), UTC));
        long resetBoundary = at("2026-11-23T04:00:00Z");
        state.addUsage(VIDEO, resetBoundary - 500, resetBoundary + 500, UTC);
        equal(0L, state.used(VIDEO, "2026-11-23"));
        equal(BUDGET, state.restriction(VIDEO, resetBoundary + 500, UTC));

        state.bedtime = true;
        long midnight = at("2026-11-23T00:00:00Z");
        equal(BEDTIME, state.restriction(VIDEO, at("2026-11-22T23:00:00Z"), UTC));
        equal(BEDTIME, state.restriction(VIDEO, midnight + 1, UTC));
        equal(BUDGET, state.restriction(VIDEO, at("2026-11-23T07:00:00Z"), UTC));
        equal(BEDTIME, state.restriction(STUDY, midnight + 1, UTC));
        equal(BEDTIME, state.restriction("test.unconfigured", midnight + 1, UTC));

        // Pomodoro 15m * 4 rounds under MODERATE 3:1 = 5m per round -> 20m total
        var pomo = new FocusState();
        pomo.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        pomo.start(15, 5, 4, noon);
        equal(FOCUS, pomo.restriction(VIDEO, noon + 1, UTC));
        equal(FocusState.Transition.BREAK, pomo.advance(noon + 15 * MINUTE, UTC));
        equal(NONE, pomo.restriction(VIDEO, noon + 16 * MINUTE, UTC));
        equal(5 * MINUTE, pomo.creditMs);
        equal(FocusState.Transition.WORK, pomo.advance(noon + 20 * MINUTE, UTC));
        equal(FocusState.Transition.FINISHED, pomo.advance(noon + 80 * MINUTE, UTC));
        equal(20 * MINUTE, pomo.creditMs);
        equal(60 * MINUTE, pomo.days.get("2026-11-22").focusMs);
        equal(FocusState.Transition.NONE, pomo.advance(noon + 80 * MINUTE, UTC));
        pomo.start(10, 0, 1, noon + 90 * MINUTE);
        pomo.cancel();
        equal(20 * MINUTE, pomo.creditMs);

        // Habits follow 04:00 AM logic days; rollover clears creditMs (20m) & grants new day's habit reward (5m)
        pomo.habits.put("reading", new FocusState.Habit("Reading", 5, ""));
        equal(true, pomo.checkIn("reading", noon, UTC));
        equal(25 * MINUTE, pomo.creditMs);
        equal(false, pomo.checkIn("reading", at("2026-11-23T03:50:00Z"), UTC));
        equal(true, pomo.checkIn("reading", resetBoundary, UTC));
        equal(5 * MINUTE, pomo.creditMs);
        equal(2, pomo.habits.get("reading").streak(LocalDate.parse("2026-11-23")));
        equal(false, pomo.checkIn("reading", noon, UTC));

        var habitGuard = new FocusState();
        habitGuard.habits.put("h1", new FocusState.Habit("Meditate", 15, "", noon));
        habitGuard.habits.put("h2", new FocusState.Habit("Walk", 15, "", noon));
        equal(false, habitGuard.habitMature(habitGuard.habits.get("h1"), noon + 9 * MINUTE));
        equal(FocusState.CheckInResult.COOLING_DOWN, habitGuard.checkInWithResult("h1", noon + 9 * MINUTE, UTC));
        equal(FocusState.CheckInResult.OK, habitGuard.checkInWithResult("h1", noon + 10 * MINUTE, UTC));
        equal(15 * MINUTE, habitGuard.creditMs);
        equal(FocusState.CheckInResult.OK_CAPPED, habitGuard.checkInWithResult("h2", noon + 10 * MINUTE, UTC));
        equal(25 * MINUTE, habitGuard.creditMs);

        // Pause / resume focus under MODERATE 3:1 (24m focus -> 8m reward)
        var paused = new FocusState();
        paused.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        paused.start(24, 5, 2, noon);
        paused.togglePause(noon + 2 * MINUTE);
        equal(true, paused.paused());
        equal(22 * MINUTE, paused.remaining(noon + 100 * MINUTE));
        equal(FOCUS, paused.restriction(VIDEO, noon + 100 * MINUTE, UTC));
        equal(FocusState.Transition.NONE, paused.advance(noon + 100 * MINUTE, UTC));
        equal(0L, paused.creditMs);
        paused.togglePause(noon + 100 * MINUTE);
        equal(false, paused.paused());
        equal(FocusState.Transition.BREAK, paused.advance(noon + 122 * MINUTE, UTC));
        equal(8 * MINUTE, paused.creditMs);

        // Vault deposit/withdraw: starts at 15m initial cap, expandable up to 120m
        var initCap = new FocusState();
        equal(15 * MINUTE, initCap.vaultCapacityMs());
        initCap.creditMs = 25 * MINUTE;
        equal(15 * MINUTE, initCap.depositToVault(25 * MINUTE, noon, UTC));
        equal(15 * MINUTE, initCap.vaultMs);
        equal(10 * MINUTE, initCap.creditMs);
        equal(true, initCap.isVaultFull());

        var extra = new FocusState();
        extra.vaultExpansionCount = 1; // 30m cap
        extra.creditMs = 25 * MINUTE;
        equal(10 * MINUTE, extra.depositToVault(10 * MINUTE, noon, UTC));
        equal(15 * MINUTE, extra.creditMs);
        equal(10 * MINUTE, extra.vaultMs);
        equal(15 * MINUTE, extra.depositToVault(30 * MINUTE, noon + 1_000, UTC));
        equal(0L, extra.creditMs);
        equal(25 * MINUTE, extra.vaultMs);
        equal(10 * MINUTE, extra.withdrawFromVault(10 * MINUTE, noon + 2_000, UTC));
        equal(10 * MINUTE, extra.creditMs);
        equal(15 * MINUTE, extra.vaultMs);

        var capTest = new FocusState();
        capTest.vaultExpansionCount = FocusState.MAX_VAULT_EXPANSION_COUNT;
        capTest.vaultMs = 100 * MINUTE;
        capTest.creditMs = 50 * MINUTE;
        equal(20 * MINUTE, capTest.vaultRemainingCapacityMs());
        equal(20 * MINUTE, capTest.depositToVault(30 * MINUTE, noon, UTC));
        equal(120 * MINUTE, capTest.vaultMs);
        equal(30 * MINUTE, capTest.creditMs);
        equal(true, capTest.isVaultFull());
        equal(0L, capTest.depositToVault(10 * MINUTE, noon + 1_000, UTC));

        // Purpose sessions charge only time spent in selected LIMITED apps.
        extra.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        extra.creditMs = 4 * MINUTE;
        extra.vaultMs = 15 * MINUTE;
        var targets = java.util.Map.of(VIDEO, "Video", "test.unconfigured", "Documents");
        equal(true, extra.startSober(targets, 30, noon, UTC));
        equal(4 * MINUTE, extra.creditMs);
        equal(15 * MINUTE, extra.vaultMs);
        equal(NONE, extra.restriction("test.unconfigured", noon + MINUTE, UTC));
        equal(SOBER, extra.restriction(STUDY, noon + MINUTE, UTC));
        extra.addUsage("test.unconfigured", noon, noon + 10 * MINUTE, UTC);
        equal(4 * MINUTE, extra.creditMs);
        extra.addUsage(VIDEO, noon + 10 * MINUTE, noon + 16 * MINUTE, UTC);
        equal(0L, extra.creditMs);
        equal(13 * MINUTE, extra.vaultMs);
        equal(6 * MINUTE, extra.used(VIDEO, "2026-11-22"));
        equal(0L, extra.stopSober(noon + 16 * MINUTE, UTC));
        equal(BUDGET, extra.restriction(VIDEO, noon + 16 * MINUTE, UTC));
        checkSoberRefund(noon);

        // Early sleep requires bedtime=true AND claim window (1h before sleepStart or 4h after sleepEnd)
        long preSleep = at("2026-11-22T22:15:00Z");
        long postWake = at("2026-11-23T08:30:00Z");
        long midAfternoon = at("2026-11-22T15:00:00Z");
        extra.bedtime = false;
        equal(false, extra.claimEarlySleep(preSleep, UTC));
        extra.bedtime = true;
        equal(false, extra.claimEarlySleep(midAfternoon, UTC));
        equal(true, extra.claimEarlySleep(preSleep, UTC));
        equal(false, extra.claimEarlySleep(preSleep + 1_000, UTC));
        equal(15 * MINUTE, extra.creditMs);
        equal(true, extra.markEarlySleepFailed(at("2026-11-23T04:30:00Z"), UTC));
        equal(false, extra.claimEarlySleep(postWake, UTC));
        equal(true, extra.earlySleepFailedOn(LocalDate.parse("2026-11-23")));
        equal(1, extra.earlySleepStreak(LocalDate.parse("2026-11-23")));
        // Next clean morning resets at 04:00 and succeeds with +15m
        equal(true, extra.claimEarlySleep(at("2026-11-24T09:30:00Z"), UTC));
        equal(15 * MINUTE, extra.creditMs);

        // Todos: 3h creation cooldown, 10m fixed reward, max 3 rewarded/day, max 99 items, daily repeat
        extra.creditMs = 10 * MINUTE;
        long todoNoon = at("2026-11-24T12:00:00Z");
        var dayTodo = LocalDate.parse("2026-11-24");
        extra.addTodo("t1", "Finish essay", 10, dayTodo, todoNoon, true);
        extra.addTodo("t2", "Deep work", 10, dayTodo, todoNoon, false);
        extra.addTodo("t3", "Extra task", 10, dayTodo, todoNoon, false);
        extra.addTodo("t4", "Bonus task", 10, dayTodo, todoNoon, false);
        equal(0, extra.nextAutoTodoRewardMinutes(dayTodo));
        equal(4, extra.pendingTodoCount());
        extra.toggleTodo("t1", dayTodo);
        equal(3, extra.pendingTodoCount());
        equal(0L, extra.pendingTodoRewardMs(todoNoon + 179 * MINUTE, dayTodo));
        equal(0L, extra.claimTodos(todoNoon + 179 * MINUTE, UTC));
        equal(10 * MINUTE, extra.pendingTodoRewardMs(todoNoon + 180 * MINUTE, dayTodo));
        equal(10 * MINUTE, extra.claimTodos(todoNoon + 180 * MINUTE, UTC));
        equal(0L, extra.pendingTodoRewardMs(todoNoon + 180 * MINUTE, dayTodo));
        equal(20 * MINUTE, extra.creditMs);
        extra.toggleTodo("t1", dayTodo); // Claimed todo cannot be untoggled
        equal(true, extra.todos.get("t1").done);
        equal(3, extra.pendingTodoCount());
        extra.toggleTodo("t2", dayTodo);
        extra.toggleTodo("t3", dayTodo);
        extra.toggleTodo("t4", dayTodo);
        equal(20 * MINUTE, extra.pendingTodoRewardMs(todoNoon + 182 * MINUTE, dayTodo));
        equal(20 * MINUTE, extra.claimTodos(todoNoon + 182 * MINUTE, UTC));
        equal(0, extra.remainingTodoRewardSlots(dayTodo));
        equal(0L, extra.remainingTodoCapMs(dayTodo));
        equal(40 * MINUTE, extra.creditMs);
        equal(false, extra.todos.get("t4").claimed);

        // Daily todo resets cleanly on next 04:00 logical day while keeping non-daily done state
        extra.syncResetDay(at("2026-11-25T04:00:00Z"), UTC);
        equal(false, extra.todos.get("t1").done);
        equal(false, extra.todos.get("t1").claimed);
        equal(true, extra.todos.get("t2").claimed);
        equal(3, extra.remainingTodoRewardSlots(LocalDate.parse("2026-11-25")));

        // Hard cap of 99 todos total
        for (int i = 5; i <= 105; i++) {
            extra.addTodo("tx" + i, "Task " + i, 0, dayTodo, todoNoon);
        }
        equal(FocusState.MAX_TODOS, extra.todos.size());

        // Offline lock-phone timer under MODERATE 3:1: min 5m required to claim, 15m -> 5m reward, then +6m -> +2m
        var offline = new FocusState();
        offline.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        offline.startOffline(noon);
        equal(true, offline.offlineRunning());
        equal(FOCUS, offline.restriction(VIDEO, noon + MINUTE, UTC));
        equal(4 * MINUTE, offline.offlineElapsed(noon + 4 * MINUTE));
        equal(false, offline.canClaimOffline(noon + 4 * MINUTE));
        equal(0L, offline.claimOffline(noon + 4 * MINUTE, UTC));
        offline.pauseOffline(noon + 4 * MINUTE);
        equal(false, offline.offlineRunning());
        equal(true, offline.offlinePaused());
        equal(BUDGET, offline.restriction(VIDEO, noon + 5 * MINUTE, UTC));
        equal(NONE, offline.restriction("test.unconfigured", noon + 5 * MINUTE, UTC));
        offline.startOffline(noon + 5 * MINUTE);
        equal(15 * MINUTE, offline.offlineElapsed(noon + 16 * MINUTE));
        equal(true, offline.canClaimOffline(noon + 16 * MINUTE));
        equal(5 * MINUTE, offline.claimOffline(noon + 16 * MINUTE, UTC));
        equal(5 * MINUTE, offline.creditMs);
        equal(true, offline.offlineRunning());
        equal(6 * MINUTE, offline.stopOffline(noon + 22 * MINUTE, UTC));
        equal(false, offline.offlineActive());
        equal(21 * MINUTE, offline.days.get("2026-11-22").offlineMs);
        equal(true, offline.canClaimOffline(noon + 22 * MINUTE));
        equal(2 * MINUTE, offline.claimOffline(noon + 22 * MINUTE, UTC));
        equal(7 * MINUTE, offline.creditMs);

        var pausedClaim = new FocusState();
        pausedClaim.startOffline(noon);
        pausedClaim.pauseOffline(noon + 15 * MINUTE, UTC);
        equal(5 * MINUTE, pausedClaim.claimOffline(noon + 16 * MINUTE, UTC));
        equal(true, pausedClaim.offlinePaused());
        equal(0L, pausedClaim.offlineElapsed(noon + 17 * MINUTE));
        equal(0L, pausedClaim.stopOffline(noon + 17 * MINUTE, UTC));
        equal(false, pausedClaim.offlineActive());

        // UsageStats sync reconciliation under MODERATE 3:1 (9m learning -> 3m)
        var sync = new FocusState();
        sync.rules.put(STUDY, new FocusState.Rule("Reading", LEARNING));
        sync.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        equal(9 * MINUTE, sync.syncUsageTotal(STUDY, 9 * MINUTE, noon + 20 * MINUTE, UTC));
        equal(0L, sync.creditMs);
        equal(3 * MINUTE, sync.claimLearning(noon + 20 * MINUTE, UTC));
        equal(0L, sync.syncUsageTotal(STUDY, 9 * MINUTE, noon + 21 * MINUTE, UTC));
        equal(4 * MINUTE, sync.syncUsageTotal(VIDEO, 4 * MINUTE, noon + 22 * MINUTE, UTC));
        equal(0L, sync.creditMs);

        // System steps: 2000 per 5m with a 30m daily cap
        extra.creditMs = 0L;
        equal(true, extra.recordStepCounter(100, dayTodo));
        equal(true, extra.recordStepCounter(4100, dayTodo));
        equal(2, extra.claimableStepUnits(dayTodo));
        equal(4000, extra.pendingStepsRemainder(dayTodo));
        equal(10 * MINUTE, extra.claimSteps(todoNoon, UTC));
        equal(0, extra.claimableStepUnits(dayTodo));
        equal(0, extra.pendingStepsRemainder(dayTodo));
        equal(10 * MINUTE, extra.creditMs);

        var counter = new FocusState();
        long t0 = 1_700_000_000_000L;
        long s = 1_000_000_000L;
        // Normal increments on same boot
        equal(true, counter.recordStepCounter(400, dayTodo, 1, 100 * s, t0));
        equal(true, counter.recordStepCounter(480, dayTodo, 1, 120 * s, t0 + 20_000L));
        equal(false, counter.recordStepCounter(480, dayTodo, 1, 121 * s, t0 + 21_000L));
        // Stale/duplicate timestamp ignored
        equal(false, counter.recordStepCounter(485, dayTodo, 1, 120 * s, t0 + 22_000L));
        equal(true, counter.recordStepCounter(490, dayTodo, 1, 125 * s, t0 + 25_000L));
        equal(90, counter.day(dayTodo.toString()).steps);
        // Same-boot small backwards jitter: never adds counter, preserves high-water mark
        equal(false, counter.recordStepCounter(485, dayTodo, 1, 130 * s, t0 + 30_000L));
        equal(90, counter.day(dayTodo.toString()).steps);
        // Same-boot large drop (sensor-hub reset): re-baselines without adding 490 or 10
        equal(true, counter.recordStepCounter(10, dayTodo, 1, 140 * s, t0 + 40_000L));
        equal(90, counter.day(dayTodo.toString()).steps);
        equal(true, counter.recordStepCounter(35, dayTodo, 1, 150 * s, t0 + 50_000L));
        equal(115, counter.day(dayTodo.toString()).steps);
        // Same-boot impossible spike: re-baselines without adding 49,965
        equal(true, counter.recordStepCounter(50_000, dayTodo, 1, 152 * s, t0 + 52_000L));
        equal(115, counter.day(dayTodo.toString()).steps);
        // Verified reboot (bootCount 1 -> 2): adds plausible post-boot count
        equal(true, counter.recordStepCounter(5, dayTodo, 2, 10 * s, t0 + 120_000L));
        equal(120, counter.day(dayTodo.toString()).steps);
        // Next logical day re-baselines cleanly
        equal(true, counter.recordStepCounter(70, dayTodo.plusDays(1), 2, 200 * s, t0 + 86_400_000L));
        equal(true, counter.recordStepCounter(72, dayTodo.plusDays(1), 2, 205 * s, t0 + 86_405_000L));
        equal(2, counter.day(dayTodo.plusDays(1).toString()).steps);

        // 5 fixed RateModes exact rational math + remainder continuity
        var modes = new FocusState();
        modes.rules.put(STUDY, new FocusState.Rule("Reading", LEARNING));
        modes.rateMode = FocusState.RateMode.RELAXED;
        equal(12 * MINUTE, modes.convertByMode(12 * MINUTE));
        modes.rateMode = FocusState.RateMode.EASY;
        equal(6 * MINUTE, modes.convertByMode(12 * MINUTE));
        modes.rateMode = FocusState.RateMode.MODERATE;
        equal(4 * MINUTE, modes.convertByMode(12 * MINUTE));
        // Three 1m learning sessions under 3:1 preserve remainder cleanly -> exact 1m total
        modes.addUsage(STUDY, noon, noon + MINUTE, UTC);
        modes.addUsage(STUDY, noon + MINUTE, noon + 2 * MINUTE, UTC);
        modes.addUsage(STUDY, noon + 2 * MINUTE, noon + 3 * MINUTE, UTC);
        equal(0L, modes.creditMs);
        equal(MINUTE, modes.claimableLearningMs());
        modes.rateMode = FocusState.RateMode.SCHOLAR;
        equal(3 * MINUTE, modes.convertByMode(12 * MINUTE));
        modes.rateMode = FocusState.RateMode.INDULGENT;
        equal(24 * MINUTE, modes.convertByMode(12 * MINUTE));

        // 04:00 AM syncResetDay: upgrade safety (lastResetDate=="") preserves credit; rollover clears credit & keeps vault
        var resetTest = new FocusState();
        resetTest.creditMs = 45 * MINUTE;
        resetTest.vaultMs = 50 * MINUTE;
        equal(false, resetTest.syncResetDay(at("2026-11-23T03:59:59Z"), UTC));
        equal(45 * MINUTE, resetTest.creditMs);
        equal("2026-11-22", resetTest.lastResetDate);
        equal(true, resetTest.syncResetDay(at("2026-11-23T04:00:00Z"), UTC));
        equal(0L, resetTest.creditMs);
        equal(50 * MINUTE, resetTest.vaultMs);
        equal("2026-11-23", resetTest.lastResetDate);
        equal(1, resetTest.day("2026-11-23").events.size());
        equal("RESET", resetTest.day("2026-11-23").events.get(0).type());

        // Mode switching: 1st switch is free (with reminder); 2nd+ costs 30m, 1/day limit, unlocked again after next 04:00 AM
        var sw = new FocusState();
        sw.creditMs = 20 * MINUTE;
        sw.vaultMs = 0L;
        equal(FocusState.ModeSwitchCheck.SAME_MODE, sw.checkSwitchMode(FocusState.RateMode.MODERATE, noon, UTC));
        equal(FocusState.ModeSwitchCheck.INDULGENT_LOCKED, sw.checkSwitchMode(FocusState.RateMode.INDULGENT, noon, UTC));
        equal(true, sw.isFirstConfigModifyFree("mode_switch"));
        equal(FocusState.ModeSwitchCheck.OK, sw.checkSwitchMode(FocusState.RateMode.RELAXED, noon, UTC));
        equal(FocusState.ModeSwitchCheck.OK, sw.switchMode(FocusState.RateMode.RELAXED, noon, UTC));
        equal(FocusState.RateMode.RELAXED, sw.rateMode);
        equal(20 * MINUTE, sw.creditMs); // 1st time free!
        equal(false, sw.isFirstConfigModifyFree("mode_switch"));
        equal("2026-11-22", sw.modeSwitchDate);
        // Same day 2nd attempt (even with extra credit) blocked by daily limit
        sw.creditMs = 40 * MINUTE;
        equal(FocusState.ModeSwitchCheck.DAILY_LIMIT_REACHED,
                sw.checkSwitchMode(FocusState.RateMode.SCHOLAR, at("2026-11-23T03:30:00Z"), UTC));
        // After 04:00 AM reset: 2nd lifetime switch requires >=30m spendable and deducts 30m
        long nextDayNoon = at("2026-11-23T12:00:00Z");
        sw.syncResetDay(nextDayNoon, UTC);
        equal(0L, sw.creditMs);
        sw.creditMs = 20 * MINUTE;
        equal(FocusState.ModeSwitchCheck.INSUFFICIENT_TIME, sw.checkSwitchMode(FocusState.RateMode.SCHOLAR, nextDayNoon, UTC));
        sw.vaultMs = 15 * MINUTE; // total 35m spendable -> deducts 20m credit + 10m vault = 5m vault left
        equal(FocusState.ModeSwitchCheck.OK, sw.switchMode(FocusState.RateMode.SCHOLAR, nextDayNoon, UTC));
        equal(FocusState.RateMode.SCHOLAR, sw.rateMode);
        equal(0L, sw.creditMs);
        equal(5 * MINUTE, sw.vaultMs);

        // Only new credit earned while lock protections are active counts towards a daily chest milestone.
        var chest = new FocusState();
        long chestDay = at("2026-11-10T12:00:00Z");
        chest.applyFreshInstallDefaults(chestDay, UTC);
        equal(60 * MINUTE, chest.creditMs);
        boolean[] systemProtection = {true};
        chest.indulgentLockPermissions = () -> systemProtection[0];
        chest.pendingLearningMs = 60 * MINUTE;
        equal(60 * MINUTE, chest.claimLearning(chestDay, UTC)); // Settings guard off.
        chest.guardSettingsDuringFocus = true;
        systemProtection[0] = false;
        chest.pendingLearningMs = 60 * MINUTE;
        equal(60 * MINUTE, chest.claimLearning(chestDay + MINUTE, UTC)); // System permission missing.
        equal(0L, chest.day("2026-11-10").indulgentEligibleEarnedMs);
        systemProtection[0] = true;
        chest.globalAllowlist.add("com.android.settings");
        chest.pendingLearningMs = 60 * MINUTE;
        equal(60 * MINUTE, chest.claimLearning(chestDay + 90_000L, UTC));
        equal(0L, chest.day("2026-11-10").indulgentEligibleEarnedMs);
        chest.globalAllowlist.clear();
        chest.pendingLearningMs = 49 * MINUTE;
        equal(49 * MINUTE, chest.claimLearning(chestDay + 2 * MINUTE, UTC));
        equal(true, chest.signIn(chestDay + 3 * MINUTE, UTC));
        chest.vaultMs = 15 * MINUTE;
        equal(15 * MINUTE, chest.withdrawFromVault(15 * MINUTE, chestDay + 4 * MINUTE, UTC));
        equal(59 * MINUTE, chest.day("2026-11-10").indulgentEligibleEarnedMs);
        equal(0, chest.disciplinedProgress);
        chest.pendingLearningMs = MINUTE;
        equal(MINUTE, chest.claimLearning(at("2026-11-11T03:59:59Z"), UTC));
        equal(1, chest.disciplinedProgress);
        chest.pendingLearningMs = MINUTE;
        equal(MINUTE, chest.claimLearning(at("2026-11-11T04:00:00Z"), UTC));
        equal(MINUTE, chest.day("2026-11-11").indulgentEligibleEarnedMs);
        equal(1, chest.disciplinedProgress);

        // 3 cumulative qualifying days unlock a manual chest; ordinary earning can qualify at most once per day.
        var ind = new FocusState();
        ind.rateMode = FocusState.RateMode.SCHOLAR;
        ind.previousMode = FocusState.RateMode.SCHOLAR;
        ind.guardSettingsDuringFocus = true;
        ind.indulgentLockPermissions = () -> true;
        for (int d = 0; d < 3; d++) {
            long t = at("2026-11-10T07:00:00Z") + d * 24L * 60 * MINUTE;
            ind.start(120, 0, 1, t);
            equal(FocusState.Transition.FINISHED, ind.advance(t + 120 * MINUTE, UTC));
            equal(d, ind.disciplinedProgress);
            ind.start(120, 0, 1, t + 120 * MINUTE);
            equal(FocusState.Transition.FINISHED, ind.advance(t + 240 * MINUTE, UTC));
            equal(true, ind.signIn(t + 241 * MINUTE, UTC));
            if (d < 2) {
                equal(d + 1, ind.disciplinedProgress);
                equal(0, ind.pendingIndulgentRewards);
                equal(0, ind.indulgentPasses);
            }
        }
        equal(0, ind.disciplinedProgress);
        equal(1, ind.pendingIndulgentRewards);
        equal(3, ind.indulgentTrackProgressDays());
        equal(true, ind.canClaimIndulgentReward());
        equal(0, ind.indulgentPasses);
        equal(true, ind.claimPendingIndulgentReward(at("2026-11-12T13:00:00Z"), UTC));
        equal(false, ind.claimPendingIndulgentReward(at("2026-11-12T13:01:00Z"), UTC));
        equal(0, ind.pendingIndulgentRewards);
        equal(1, ind.indulgentPasses);
        long day5Time = at("2026-11-14T15:00:00Z");
        equal(true, ind.canActivateIndulgent(day5Time, UTC));
        equal(true, ind.activateIndulgentMode(day5Time, UTC));
        equal(FocusState.RateMode.INDULGENT, ind.rateMode);
        equal(FocusState.RateMode.SCHOLAR, ind.previousMode);
        equal(0, ind.indulgentPasses);
        // Double earning under 1:2 while active
        ind.creditMs = 0L;
        ind.vaultMs = 30 * MINUTE;
        ind.start(31, 0, 1, day5Time);
        equal(FocusState.Transition.FINISHED, ind.advance(day5Time + 31 * MINUTE, UTC));
        equal(62 * MINUTE, ind.creditMs);
        equal(0L, ind.day("2026-11-14").indulgentEligibleEarnedMs);
        equal(0, ind.disciplinedProgress);
        // Before 04:00 AM next day -> still INDULGENT
        ind.syncResetDay(at("2026-11-15T03:59:59Z"), UTC);
        equal(FocusState.RateMode.INDULGENT, ind.rateMode);
        // Cross 04:00 AM -> restores SCHOLAR, clears creditMs, preserves vaultMs
        ind.syncResetDay(at("2026-11-15T04:00:00Z"), UTC);
        equal(FocusState.RateMode.SCHOLAR, ind.rateMode);
        equal(0L, ind.creditMs);
        equal(30 * MINUTE, ind.vaultMs);

        // Proactive Rewards & Paid Config Change Cost Calculators
        var eco = new FocusState();
        eco.creditMs = 15 * MINUTE;
        eco.vaultMs = 20 * MINUTE;
        equal(35 * MINUTE, eco.totalSpendableMs());
        eco.addReward("coffee", "冰美式", 30);
        eco.updateReward("coffee", "手冲咖啡", 25);
        equal("手冲咖啡", eco.rewards.get("coffee").title);
        equal(25, eco.rewards.get("coffee").costMinutes);
        equal(true, eco.redeemReward("coffee", noon, UTC));
        equal(0L, eco.creditMs);
        equal(10 * MINUTE, eco.vaultMs);
        equal(1, eco.rewards.get("coffee").redeemedCount);
        equal(25 * MINUTE, eco.day("2026-11-22").rewardSpentMs);
        equal(false, eco.redeemReward("coffee", noon + 1_000, UTC));

        // Config cost rules
        equal(15, eco.stepConfigChangeCostMinutes(2000, 5, 1000, 5));
        equal(10, eco.stepConfigChangeCostMinutes(1000, 5, 2000, 5));
        equal(35, eco.earlySleepConfigCostMinutes(true, 10, 10, false));
        equal(35, eco.earlySleepConfigCostMinutes(false, 10, 10, true));
        eco.bedtime = true;
        equal(35, eco.earlySleepConfigCostMinutes(false, 10, 20, false));
        eco.bedtime = false;
        equal(20, eco.earlySleepConfigCostMinutes(false, 10, 20, false));
        equal(0, eco.earlySleepConfigCostMinutes(false, 10, 10, false));

        var limitedRule = new FocusState.Rule("Games", LIMITED);
        equal(0, eco.ruleChangeCostMinutes(null, false));
        equal(0, eco.ruleChangeCostMinutes(null, true));
        eco.putRule("study1", new FocusState.Rule("Docs", LEARNING));
        equal(10, eco.ruleChangeCostMinutes(null, true));
        eco.rules.remove("study1");
        equal(10, eco.ruleChangeCostMinutes(null, true));
        equal(0, eco.ruleChangeCostMinutes(limitedRule, false));
        equal(45, eco.ruleChangeCostMinutes(limitedRule, true));
        equal(45, eco.removeRuleCostMinutes(limitedRule));

        // Batch app classification costs
        var batch = new FocusState();
        equal(10, batch.batchRuleChangeCostMinutes(java.util.Arrays.asList("learn.a", "learn.b"), true));
        equal(0, batch.batchRuleChangeCostMinutes(java.util.Arrays.asList("lim.a", "lim.b"), false));

        // A newly restricted app draws from the same remaining balance as existing apps.
        var quota = new FocusState();
        String qDate = "2026-11-22";
        quota.putRule("lim.first", new FocusState.Rule("First app", LIMITED));
        quota.creditMs = 20 * MINUTE;
        quota.addUsage("lim.first", noon, noon + 15 * MINUTE, UTC);
        equal(5 * MINUTE, quota.creditMs);
        quota.putRule("lim.second", new FocusState.Rule("Second app", LIMITED));
        equal(NONE, quota.restriction("lim.second", noon + 15 * MINUTE, UTC));
        quota.addUsage("lim.second", noon + 15 * MINUTE, noon + 23 * MINUTE, UTC);
        equal(0L, quota.creditMs);
        equal(15 * MINUTE, quota.used("lim.first", qDate));
        equal(5 * MINUTE, quota.used("lim.second", qDate));
        equal(20 * MINUTE, quota.day(qDate).limitedMs);
        equal(BUDGET, quota.restriction("lim.first", noon + 23 * MINUTE, UTC));
        equal(BUDGET, quota.restriction("lim.second", noon + 23 * MINUTE, UTC));

        // Strict lock semantics: discipline lock blocks unconfigured & limited (allows only LEARNING); bedtime ignores Sober
        var strict = new FocusState();
        strict.putRule(STUDY, new FocusState.Rule("Study", LEARNING));
        strict.putRule(VIDEO, new FocusState.Rule("Video", LIMITED));
        strict.creditMs = 30 * MINUTE;
        strict.startOffline(noon);
        equal(true, strict.isDisciplineLocked(noon + MINUTE));
        equal(NONE, strict.restriction(STUDY, noon + MINUTE, UTC));
        equal(FOCUS, strict.restriction(VIDEO, noon + MINUTE, UTC));
        equal(FOCUS, strict.restriction("test.unconfigured", noon + MINUTE, UTC));
        strict.stopOffline(noon + 2 * MINUTE, UTC);
        strict.start(10, 0, 1, noon + 3 * MINUTE);
        equal(true, strict.isDisciplineLocked(noon + 4 * MINUTE));
        equal(NONE, strict.restriction(STUDY, noon + 4 * MINUTE, UTC));
        equal(FOCUS, strict.restriction(VIDEO, noon + 4 * MINUTE, UTC));
        equal(FOCUS, strict.restriction("test.unconfigured", noon + 4 * MINUTE, UTC));
        strict.cancel();

        strict.bedtime = true;
        strict.creditMs = 60 * MINUTE;
        equal(false, strict.startSober(VIDEO, "Late chat", 10, midnight + 1, UTC));
        equal(false, strict.soberActive(midnight + MINUTE));
        equal(BEDTIME, strict.restriction(STUDY, midnight + MINUTE, UTC));
        equal(BEDTIME, strict.restriction(VIDEO, midnight + MINUTE, UTC));
        equal(BEDTIME, strict.restriction("test.unconfigured", midnight + MINUTE, UTC));

        // Debug mode helpers
        strict.debugAdjustCredit(-200 * MINUTE);
        equal(0L, strict.creditMs);
        strict.debugAdjustCredit(25 * MINUTE);
        equal(25 * MINUTE, strict.creditMs);
        strict.vaultExpansionCount = FocusState.MAX_VAULT_EXPANSION_COUNT;
        strict.debugAdjustVault(200 * MINUTE);
        equal(120 * MINUTE, strict.vaultMs);
        strict.startOffline(noon);
        strict.start(10, 0, 1, noon);
        strict.debugUnlockAll(midnight + MINUTE, UTC);
        equal(false, strict.offlineActive());
        equal(false, strict.active());
        equal(false, strict.bedtime);
        equal(false, strict.soberActive(midnight + MINUTE));
        equal(false, strict.isDisciplineLocked(midnight + MINUTE));

        equal(0, eco.habitChangeCostMinutes(null, 5));
        eco.addHabit("h0", new FocusState.Habit("Read", 5, ""));
        equal(10, eco.habitChangeCostMinutes(null, 5));
        eco.habits.remove("h0");
        equal(10, eco.habitChangeCostMinutes(null, 5));
        eco.addHabit("h0", new FocusState.Habit("Read", 5, ""));
        equal(15, eco.habitChangeCostMinutes(eco.habits.get("h0"), 8));
        equal(30, eco.dailyCapChangeCostMinutes(30, 45));
        equal(30, eco.dailyCapChangeCostMinutes(30, 20));
        equal(0, eco.dailyCapChangeCostMinutes(30, 30));

        equal(true, eco.spendTime(10 * MINUTE, "CONFIG", "调整上限", "待办改为45分", noon + 2_000, UTC));
        equal(0L, eco.vaultMs);
        equal(10 * MINUTE, eco.day("2026-11-22").configSpentMs);

        // 24h keep-alive heartbeat buckets
        var hb = new FocusState();
        long hbStart = noon - 2 * 30 * MINUTE;
        hb.recordHeartbeat(hbStart);
        hb.recordHeartbeat(noon);
        int[] strip = hb.heartbeatBuckets24h(noon);
        equal(48, strip.length);
        equal(0, strip[44]);
        equal(2, strip[45]);
        equal(1, strip[46]);
        equal(2, strip[47]);

        checkBlockAppearances();
        checkSignInAndDisciplineReports(noon);
        System.out.println("PASS: economy, daily sign-in, discipline categories, strict locks and restriction appearance rotation");
    }

    private static void checkSignInAndDisciplineReports(long noon) {
        var state = new FocusState();
        LocalDate day = FocusState.logicDate(noon, UTC);
        state.syncResetDay(noon, UTC);
        equal(0L, state.creditMs);
        equal(true, state.signIn(noon, UTC));
        equal(false, state.signIn(noon + MINUTE, UTC));
        equal(10 * MINUTE, state.creditMs);
        equal(true, state.isSignedIn(day));
        equal(0L, state.day(day.toString()).exchangeEarnedMinutes());
        long boundary = FocusState.nextResetMs(noon, UTC);
        equal(false, state.signIn(boundary - 1, UTC));
        state.syncResetDay(boundary, UTC);
        equal(0L, state.creditMs);
        equal(false, state.isSignedIn(day.plusDays(1)));
        equal(true, state.signIn(boundary, UTC));
        equal(10 * MINUTE, state.creditMs);
        equal(true, state.isSignedIn(day));

        var durations = new FocusState();
        durations.day(day.minusDays(1).toString()).offlineMs = 4 * MINUTE;
        durations.startOffline(noon, FocusState.DisciplineCategory.WORK);
        durations.pauseOffline(noon + 2 * MINUTE);
        durations.startOffline(noon + 5 * MINUTE);
        var running = durations.disciplineReport(day, day, noon + 12 * MINUTE, UTC);
        equal(9 * MINUTE, running.totalMs());
        equal(1, running.activeDays());
        equal(9 * MINUTE, running.categoryMs().get(FocusState.DisciplineCategory.WORK));
        equal(3 * MINUTE, durations.claimOffline(noon + 12 * MINUTE, UTC));
        equal(3 * MINUTE, durations.stopOffline(noon + 15 * MINUTE, UTC));
        durations.start(2, 0, 1, noon + 16 * MINUTE, FocusState.DisciplineCategory.VOCABULARY);
        equal(FocusState.Transition.FINISHED, durations.advance(noon + 18 * MINUTE, UTC));

        var today = durations.disciplineReport(day, day, noon + 18 * MINUTE, UTC);
        equal(14 * MINUTE, today.totalMs());
        equal(12 * MINUTE, today.categoryMs().get(FocusState.DisciplineCategory.WORK));
        equal(2 * MINUTE, today.categoryMs().get(FocusState.DisciplineCategory.VOCABULARY));
        var custom = durations.disciplineReport(day.minusDays(1), day, noon + 18 * MINUTE, UTC);
        equal(18 * MINUTE, custom.totalMs());
        equal(4 * MINUTE, custom.categoryMs().get(FocusState.DisciplineCategory.UNCLASSIFIED));

        var focusCategory = durations.saveDisciplineCategory(null, " 写作 ");
        equal("写作", focusCategory.label());
        equal(true, durations.saveDisciplineCategory(null, "学习") == null);
        equal(true, durations.saveDisciplineCategory(null, "写作") == null);
        durations.startOffline(noon + 19 * MINUTE, focusCategory);
        equal(MINUTE, durations.stopOffline(noon + 20 * MINUTE, UTC));
        var renamed = durations.saveDisciplineCategory(focusCategory.id(), "写论文");
        equal(focusCategory.id(), renamed.id());
        durations.archivedDisciplineCategories.add(renamed.id());
        equal(false, durations.disciplineCategories().contains(renamed));
        equal(MINUTE, durations.disciplineReport(day, day, noon + 20 * MINUTE, UTC).categoryMs().get(renamed));
        equal(renamed, durations.saveDisciplineCategory(null, "写论文"));
        equal(true, durations.disciplineCategories().contains(renamed));
        durations.start(1, 0, 1, noon + 21 * MINUTE, renamed);
        equal(FocusState.Transition.FINISHED, durations.advance(noon + 22 * MINUTE, UTC));
        equal(2 * MINUTE, durations.disciplineReport(day, day, noon + 22 * MINUTE, UTC).categoryMs().get(renamed));
    }

    private static void checkAppThemePurchase(long noon) {
        FocusState state = new FocusState();
        equal(FocusState.PALETTE_SAGE, state.colorTheme);
        equal(6, ShopCatalog.appThemes().size());
        for (ShopCatalog.AppTheme th : ShopCatalog.appThemes()) {
            equal(0, th.costMinutes());
            equal(true, state.isShopItemOwned(th.id()));
            equal(true, state.setColorTheme(th.palette()));
            equal(th.palette(), state.colorTheme);
        }
        equal(true, state.setColorTheme(FocusState.PALETTE_SAGE));
        equal(FocusState.PALETTE_SAGE, state.colorTheme);
        equal(false, state.buyPermanentShopItem(ShopCatalog.DEFAULT_APP_THEME, 60, "晴空蓝", noon, UTC));

        // Mode-locked non-purchasable auto hot-swap themes (Indulgent Orange & Lay-Flat Purple)
        equal(2, ShopCatalog.modeThemes().size());
        equal(false, state.setColorTheme(FocusState.PALETTE_INDULGENT));
        equal(false, state.setColorTheme(FocusState.PALETTE_LAY_FLAT));
        equal(true, state.setColorTheme(FocusState.PALETTE_SAKURA));
        equal(FocusState.PALETTE_SAKURA, state.effectiveColorTheme());
        equal(false, state.isModeThemeActive());
        equal(true, state.layFlatAuraEffect);
        equal(false, state.isLayFlatAuraVisible());

        state.indulgentPasses = 1;
        equal(true, state.activateIndulgentMode(noon, UTC));
        equal(FocusState.PALETTE_INDULGENT, state.effectiveColorTheme());
        equal(true, state.isModeThemeActive());
        equal(false, state.isLayFlatAuraVisible());
        equal(FocusState.PALETTE_SAKURA, state.colorTheme);

        state.layFlatCards = 1;
        equal(true, state.activateLayFlatMode(noon, UTC));
        equal(FocusState.PALETTE_LAY_FLAT, state.effectiveColorTheme());
        equal(true, state.isModeThemeActive());
        equal(true, state.isLayFlatAuraVisible());
        state.layFlatAuraEffect = false;
        equal(false, state.isLayFlatAuraVisible());
        state.layFlatAuraEffect = true;
        equal(true, state.isLayFlatAuraVisible());
        equal(FocusState.PALETTE_SAKURA, state.colorTheme);

        long nextDay = noon + 24L * 60 * MINUTE;
        equal(true, state.syncResetDay(nextDay, UTC));
        equal(FocusState.PALETTE_SAKURA, state.effectiveColorTheme());
        equal(false, state.isModeThemeActive());
        equal(false, state.isLayFlatAuraVisible());

        state.indulgentPasses = 1;
        equal(true, state.activateIndulgentMode(nextDay, UTC));
        equal(FocusState.PALETTE_INDULGENT, state.effectiveColorTheme());
        equal(FocusState.ModeSwitchCheck.OK, state.switchMode(FocusState.RateMode.RELAXED, nextDay, UTC));
        equal(FocusState.PALETTE_SAKURA, state.effectiveColorTheme());
        equal(false, state.isModeThemeActive());
    }

    private static void checkBlockAppearances() {
        FocusState state = new FocusState();
        equal(9, state.blockAppearances.size());
        equal(9, state.enabledBlockAppearances.size());
        equal(FocusState.BUILTIN_FULL_1, state.focusTimerBackgroundId);
        equal(FocusState.BUILTIN_FULL_1, state.purposeTimerBackgroundId);
        equal(FocusState.SLEEP_BG_AURORA, state.sleepLockBackgroundId);

        int fullCount = 0;
        int squareCount = 0;
        for (FocusState.BlockAppearance item : state.blockAppearances.values()) {
            equal(true, item.builtIn());
            equal(30, item.textSize());
            equal(55, item.squarePercent());
            if (item.fullImage()) {
                fullCount++;
                equal(false, item.sleepText().isEmpty());
                equal(false, item.displayText(FocusState.Restriction.BEDTIME).equals(item.text()));
            } else {
                squareCount++;
            }
        }
        equal(4, fullCount);
        equal(5, squareCount);

        // Built-in presets cannot be deleted or edited directly
        equal(false, state.removeBlockAppearance(FocusState.BUILTIN_FULL_1));
        equal(false, state.putCustomBlockAppearance(new FocusState.BlockAppearance(
                FocusState.BUILTIN_FULL_1, false, 70, 110, 20, "hack")));
        equal(30, state.blockAppearances.get(FocusState.BUILTIN_FULL_1).textSize());

        // Bedtime rotation picks only enabled full-screen items with sleep-adapted prompt
        FocusState.BlockAppearance firstSleep = state.nextBlockAppearance(FocusState.Restriction.BEDTIME);
        equal(true, firstSleep.fullImage());
        equal("呆货，快去睡觉", firstSleep.displayText(FocusState.Restriction.BEDTIME));
        state.lastBedtimeBlockAppearance = FocusState.BUILTIN_FULL_1;
        equal("该睡觉啦！", state.nextBlockAppearance(FocusState.Restriction.BEDTIME).displayText(FocusState.Restriction.BEDTIME));
        state.lastBedtimeBlockAppearance = FocusState.BUILTIN_FULL_2;
        equal("还不睡，你就是扶不起的阿斗？", state.nextBlockAppearance(FocusState.Restriction.BEDTIME).displayText(FocusState.Restriction.BEDTIME));
        state.lastBedtimeBlockAppearance = FocusState.BUILTIN_FULL_3;
        equal("不准熬夜了，听到没有", state.nextBlockAppearance(FocusState.Restriction.BEDTIME).displayText(FocusState.Restriction.BEDTIME));

        // Disabling all full-screen items still falls back to built-in full-screen presets on bedtime lock
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_FULL_1, false);
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_FULL_2, false);
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_FULL_3, false);
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_FULL_4, false);
        equal(true, state.nextBlockAppearance(FocusState.Restriction.BEDTIME).fullImage());

        // Disabling down to 1 enabled item leaves the last item locked on
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_SQUARE_1, false);
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_SQUARE_2, false);
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_SQUARE_3, false);
        state.setBlockAppearanceEnabled(FocusState.BUILTIN_SQUARE_4, false);
        equal(1, state.enabledBlockAppearances.size());
        equal(false, state.setBlockAppearanceEnabled(FocusState.BUILTIN_SQUARE_5, false));
        equal(FocusState.BUILTIN_SQUARE_5, state.nextBlockAppearance().id());

        // Custom UUID appearances work alongside built-ins
        String customA = "11111111-1111-1111-1111-111111111111";
        var configured = new FocusState.BlockAppearance(customA, true, 10, 230, 80, "Take a break");
        equal(30, configured.squarePercent());
        equal(175, configured.fullZoom());
        equal(48, configured.textSize());
        equal(false, configured.builtIn());
        equal(true, state.putCustomBlockAppearance(configured));
        equal(true, state.setBlockAppearanceEnabled(customA, true));
        // Abstinence blocking hides built-in study slogans and prefers custom appearances
        equal("", FocusState.builtInBlockAppearance(FocusState.BUILTIN_FULL_2)
                .displayText(FocusState.Restriction.ABSTINENCE));
        equal("Take a break", configured.displayText(FocusState.Restriction.ABSTINENCE));
        equal(customA, state.nextBlockAppearance(FocusState.Restriction.ABSTINENCE).id());
        state.lastBlockAppearance = FocusState.BUILTIN_SQUARE_5;
        equal(customA, state.nextBlockAppearance().id());
        equal(true, state.removeBlockAppearance(customA));
        equal("", state.lastAbstinenceBlockAppearance);
        equal(false, state.setBlockAppearanceEnabled(customA, true));
        equal(false, FocusState.BlockAppearance.validId("../escape"));

        // Abstinence custom blockPrompt and persistentNotification lock guard
        state.addAbstinenceTrackedMinutes("abs-prompt", "短视频", 1000L, 1440, 10, "专注", 0, 0,
                java.util.Set.of("com.example.short"), 1000L, "", "");
        state.setAbstinenceBlockPrompt("abs-prompt", "  深呼吸，放回口袋  ");
        equal("深呼吸，放回口袋", state.abstinences.get("abs-prompt").blockPrompt);
        equal(true, state.persistentNotification);
        equal(true, state.activateRuleLock(java.util.Set.of(RuleLock.Item.KEEP_ALIVE), 1, 1000L, UTC));
        equal(false, state.setPersistentNotification(false, 2000L));
        equal(true, state.persistentNotification);
        equal(true, state.setPersistentNotification(false, 1000L + RuleLock.DAY_MS));
        equal(false, state.persistentNotification);

        // Timer & Sleep background validation
        equal(true, state.setFocusTimerBackgroundId(FocusState.BUILTIN_FULL_2));
        equal(true, state.setPurposeTimerBackgroundId(FocusState.TIMER_BG_CUSTOM));
        equal(false, state.setFocusTimerBackgroundId(FocusState.BUILTIN_SQUARE_1));
        equal(false, state.setPurposeTimerBackgroundId(FocusState.SLEEP_BG_AURORA));
        equal(true, state.setSleepLockBackgroundId(FocusState.BUILTIN_FULL_4));
        equal(false, state.setSleepLockBackgroundId(FocusState.BUILTIN_SQUARE_2));
    }

    private static void checkSoberRefund(long noon) {
        var state = new FocusState();
        state.creditMs = 4 * MINUTE;
        state.vaultMs = 15 * MINUTE;
        equal(false, state.startSober("", "Empty package", 5, noon, UTC));
        equal(true, state.startSober(VIDEO, "Video", 10, noon, UTC));
        equal(10 * MINUTE, state.soberRemaining(noon - MINUTE));
        equal(false, state.startSober(STUDY, "Study", 1, noon + 100, UTC));
        equal(8 * MINUTE, state.pauseSober(noon + 2 * MINUTE, UTC));
        equal(4 * MINUTE, state.creditMs);
        equal(15 * MINUTE, state.vaultMs);
        equal(0L, state.pauseSober(noon + 2 * MINUTE, UTC));
        equal(true, state.resumeSober(noon + 3 * MINUTE, UTC));
        equal(0L, state.stopSober(noon + 6 * MINUTE, UTC));
        equal(4 * MINUTE, state.creditMs);
        equal(15 * MINUTE, state.vaultMs);
        equal(false, state.resumeSober(noon + 7 * MINUTE, UTC));
        equal(true, state.startSober(VIDEO, "Video", 1, noon + 8 * MINUTE, UTC));
        equal(true, state.expireSober(noon + 9 * MINUTE, UTC));
        equal(false, state.soberActive(noon + 9 * MINUTE));

        var oldPrepaid = new FocusState();
        oldPrepaid.soberApps.put(VIDEO, "Video");
        oldPrepaid.soberUntil = noon + 10 * MINUTE;
        oldPrepaid.soberWindows.add(new FocusState.SoberWindow(noon, oldPrepaid.soberUntil));
        oldPrepaid.soberVaultPaid = 4 * MINUTE;
        oldPrepaid.soberPaidOn = FocusState.date(noon, UTC);
        equal(7 * MINUTE, oldPrepaid.stopSober(noon + 3 * MINUTE, UTC));
        equal(4 * MINUTE, oldPrepaid.vaultMs);
        equal(3 * MINUTE, oldPrepaid.creditMs);

        var legacy = new FocusState();
        legacy.soberUntil = noon + 5 * MINUTE;
        equal(false, legacy.soberActive(noon));
        equal(true, legacy.migrateLegacySober(noon, UTC));
        equal(5 * MINUTE, legacy.creditMs);
        equal(false, legacy.migrateLegacySober(noon, UTC));

        // Multi-app Sober Mode: multiple purpose apps allowed (including restricted apps), all others & launcher blocked
        var multi = new FocusState();
        multi.putRule(VIDEO, new FocusState.Rule("Video", LIMITED));
        multi.putRule("test.docs", new FocusState.Rule("Docs", LIMITED));
        multi.creditMs = 20 * MINUTE;
        var chosen2 = new java.util.LinkedHashMap<String, String>();
        chosen2.put(VIDEO, "Video");
        chosen2.put("test.docs", "Docs");
        equal(true, multi.startSober(chosen2, 10, noon, UTC));
        equal(20 * MINUTE, multi.creditMs);
        equal(true, multi.isSoberAllowed(VIDEO));
        equal(true, multi.isSoberAllowed("test.docs"));
        equal(false, multi.isSoberAllowed("com.android.launcher3"));
        equal("Video、Docs", multi.soberSummaryLabel());
        equal(NONE, multi.restriction(VIDEO, noon + MINUTE, UTC));
        equal(NONE, multi.restriction("test.docs", noon + MINUTE, UTC));
        equal(FocusState.Restriction.SOBER, multi.restriction("com.android.launcher3", noon + MINUTE, UTC));
        equal(FocusState.Restriction.SOBER, multi.restriction("test.unconfigured", noon + MINUTE, UTC));

        equal(7 * MINUTE, multi.pauseSober(noon + 3 * MINUTE, UTC));
        equal(2, multi.soberApps.size());
        equal(20 * MINUTE, multi.creditMs);
        equal(true, multi.resumeSober(noon + 4 * MINUTE, UTC));
        equal(20 * MINUTE, multi.creditMs);
        equal(true, multi.isSoberAllowed("test.docs"));
        equal(0L, multi.stopSober(noon + 6 * MINUTE, UTC));
        equal(0, multi.soberApps.size());
        equal("", multi.soberPackage);
        equal("", multi.soberSummaryLabel());

        var chosen3 = new java.util.LinkedHashMap<String, String>();
        chosen3.put(VIDEO, "A");
        chosen3.put("test.docs", "B");
        chosen3.put(STUDY, "C");
        multi.creditMs = 10 * MINUTE;
        equal(true, multi.startSober(chosen3, 5, noon + 20 * MINUTE, UTC));
        equal("A、B 等 3 个应用", multi.soberSummaryLabel());

        // Restricted app (BUDGET with zero shared credit) opened via Sober Mode paid from vaultMs
        var restrictedSober = new FocusState();
        restrictedSober.vaultExpansionCount = 1;
        restrictedSober.putRule(VIDEO, new FocusState.Rule("Video", LIMITED));
        restrictedSober.creditMs = 0L;
        restrictedSober.vaultMs = 20 * MINUTE;
        equal(BUDGET, restrictedSober.restriction(VIDEO, noon, UTC));
        equal(true, restrictedSober.startSober(VIDEO, "Video", 10, noon, UTC));
        equal(0L, restrictedSober.creditMs);
        equal(20 * MINUTE, restrictedSober.vaultMs);
        equal(NONE, restrictedSober.restriction(VIDEO, noon + MINUTE, UTC));
        equal(FocusState.Restriction.SOBER, restrictedSober.restriction("com.android.launcher3", noon + MINUTE, UTC));
        restrictedSober.addUsage(VIDEO, noon, noon + 3 * MINUTE, UTC);
        String todayStr = FocusState.date(noon, UTC);
        equal(3 * MINUTE, restrictedSober.day(todayStr).limitedMs);
        equal(0L, restrictedSober.creditMs);
        equal(0L, restrictedSober.stopSober(noon + 3 * MINUTE, UTC));
        equal(17 * MINUTE, restrictedSober.vaultMs);
        equal(BUDGET, restrictedSober.restriction(VIDEO, noon + 4 * MINUTE, UTC));

        // 1. Lay-flat card economy: 3d normal progress (max 5 indulgent), non-normal doesn't count, 2 indulgent -> 1 lay-flat (max 2)
        var cards = new FocusState();
        cards.rateMode = FocusState.RateMode.SCHOLAR;
        cards.previousMode = FocusState.RateMode.SCHOLAR;
        cards.indulgentPasses = 2;
        equal(true, cards.canExchangeLayFlatCard());
        equal(true, cards.exchangeLayFlatCard(at("2026-11-20T12:00:00Z"), UTC));
        equal(0, cards.indulgentPasses);
        equal(1, cards.layFlatCards);
        cards.indulgentPasses = 4;
        equal(true, cards.exchangeLayFlatCard(at("2026-11-20T12:01:00Z"), UTC));
        equal(2, cards.layFlatCards);
        equal(false, cards.canExchangeLayFlatCard()); // cap 2 lay-flat cards

        // Activate INDULGENT then LAY_FLAT on same day; next 04:00 AM restores SCHOLAR (skipping INDULGENT)
        long nov20 = at("2026-11-20T13:00:00Z");
        cards.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        cards.creditMs = 0L;
        equal(true, cards.activateIndulgentMode(nov20, UTC));
        equal(FocusState.RateMode.INDULGENT, cards.rateMode);
        equal(FocusState.RateMode.SCHOLAR, cards.previousMode);
        // Disciplined session during INDULGENT must NOT increment normal-mode progress
        cards.start(12, 0, 1, nov20);
        equal(FocusState.Transition.FINISHED, cards.advance(nov20 + 12 * MINUTE, UTC));
        equal(0, cards.disciplinedProgress);
        // Switch directly from INDULGENT into LAY_FLAT -> still remembers SCHOLAR
        cards.creditMs = 0L;
        equal(true, cards.activateLayFlatMode(nov20 + 15 * MINUTE, UTC));
        equal(FocusState.RateMode.LAY_FLAT, cards.rateMode);
        equal(FocusState.RateMode.SCHOLAR, cards.previousMode);
        equal(1, cards.layFlatCards);
        // Ordinary budgets are open in LAY_FLAT while bedtime lock still applies.
        cards.bedtime = true;
        equal(BEDTIME, cards.restriction(VIDEO, at("2026-11-21T01:00:00Z"), UTC));
        cards.addUsage(VIDEO, nov20 + 20 * MINUTE, nov20 + 25 * MINUTE, UTC);
        equal(0L, cards.creditMs);
        equal(5 * MINUTE, cards.used(VIDEO, "2026-11-20"));
        cards.syncResetDay(at("2026-11-21T04:00:00Z"), UTC);
        equal(FocusState.RateMode.SCHOLAR, cards.rateMode);

        // 2. Early Sleep manual next-day claim + active sleep lock 35m exit/delay failure
        var sleep = new FocusState();
        sleep.sleepStart = 1380; // 23:00
        sleep.sleepEnd = 420;    // 07:00
        sleep.enableBedtime(at("2026-11-24T22:00:00Z"), UTC);
        equal(at("2026-11-25T07:00:00Z"), sleep.sleepTargetEndMs);
        equal(false, sleep.evaluateEarlySleep(at("2026-11-25T06:59:59Z"), UTC));
        equal(true, sleep.evaluateEarlySleep(at("2026-11-25T07:00:00Z"), UTC));
        // v1.6.2: reward is NOT auto-granted; waits for manual claim
        equal(0L, sleep.creditMs);
        equal(false, sleep.earlySleepChecked(LocalDate.parse("2026-11-25")));
        equal(true, sleep.hasPendingEarlySleepReward(at("2026-11-25T07:05:00Z"), UTC));
        equal(15 * MINUTE, sleep.claimPendingEarlySleep(at("2026-11-25T08:00:00Z"), UTC));
        equal(15 * MINUTE, sleep.creditMs);
        equal(true, sleep.earlySleepChecked(LocalDate.parse("2026-11-25")));
        equal(false, sleep.hasPendingEarlySleepReward(at("2026-11-25T08:05:00Z"), UTC));
        equal(0L, sleep.claimPendingEarlySleep(at("2026-11-25T08:05:00Z"), UTC));

        // Daytime and cross-midnight schedules work with arbitrary minutes.
        for (boolean overnight : new boolean[]{false, true}) {
            var custom = new FocusState();
            int rewardMinutes = overnight ? 30 : 15;
            custom.earlySleepRewardMinutes = rewardMinutes;
            custom.sleepStart = overnight ? 23 * 60 + 57 : 8 * 60 + 13;
            custom.sleepEnd = overnight ? 6 * 60 + 43 : 15 * 60 + 47;
            long start = at(overnight ? "2026-11-25T23:57:00Z" : "2026-11-25T08:13:00Z");
            long end = at(overnight ? "2026-11-26T06:43:00Z" : "2026-11-25T15:47:00Z");
            custom.enableBedtime(start - 1, UTC);
            equal(end, custom.sleepTargetEndMs);
            equal(false, custom.isSleepLocked(start - 1, UTC));
            equal(true, custom.isSleepLocked(start, UTC));
            equal(BEDTIME, custom.restriction(VIDEO, end - 1, UTC));
            equal(false, custom.isSleepLocked(end, UTC));
            equal(false, custom.evaluateEarlySleep(end - 1, UTC));
            equal(true, custom.evaluateEarlySleep(end, UTC));
            equal(rewardMinutes * MINUTE, custom.redeemSummary(end, UTC).sleepMs());
            equal(rewardMinutes * MINUTE, custom.claimPendingEarlySleep(end, UTC));
        }

        // Enabling bedtime at 06:50 inside an existing sleep window must lock now, but require next full 23:00->07:00 cycle for reward
        var midEnable = new FocusState();
        midEnable.sleepStart = 1380;
        midEnable.sleepEnd = 420;
        midEnable.enableBedtime(at("2026-11-26T06:50:00Z"), UTC);
        equal(true, midEnable.isSleepLocked(at("2026-11-26T06:50:00Z"), UTC));
        equal(at("2026-11-27T07:00:00Z"), midEnable.sleepTargetEndMs);
        equal(false, midEnable.evaluateEarlySleep(at("2026-11-26T07:00:00Z"), UTC));

        // Active sleep lock 35m paid exit & delay prevent claiming tomorrow's reward
        var lockExit = new FocusState();
        lockExit.sleepStart = 1380;
        lockExit.sleepEnd = 420;
        lockExit.creditMs = 40 * MINUTE;
        lockExit.enableBedtime(at("2026-11-27T22:00:00Z"), UTC);
        long sleepNight = at("2026-11-27T23:30:00Z");
        equal(true, lockExit.isSleepLocked(sleepNight, UTC));
        equal(BEDTIME, lockExit.restriction(VIDEO, sleepNight, UTC));
        equal(true, lockExit.exitActiveSleepLock(sleepNight, UTC));
        equal(5 * MINUTE, lockExit.creditMs);
        equal(false, lockExit.isSleepLocked(sleepNight + MINUTE, UTC));
        equal(NONE, lockExit.restriction(VIDEO, sleepNight + MINUTE, UTC));
        equal(true, lockExit.earlySleepFailedOn(LocalDate.parse("2026-11-28")));
        equal(false, lockExit.hasPendingEarlySleepReward(at("2026-11-28T07:05:00Z"), UTC));

        var sleepFail = new FocusState();
        sleepFail.sleepStart = 22 * 60 + 30;
        sleepFail.sleepEnd = 7 * 60;
        sleepFail.creditMs = 40 * MINUTE;
        sleepFail.enableBedtime(at("2026-11-27T21:00:00Z"), UTC);
        // Delay past 23:30 or not after current minute must be rejected without charging 35m.
        equal(false, sleepFail.delayActiveSleepLock(23 * 60 + 55, 7 * 60, at("2026-11-27T22:45:00Z"), UTC));
        equal(false, sleepFail.delayActiveSleepLock(22 * 60 + 30, 7 * 60, at("2026-11-27T22:45:00Z"), UTC));
        equal(false, sleepFail.delayActiveSleepLock(23 * 60 + 30, 7 * 60, at("2026-11-28T00:30:00Z"), UTC));
        equal(40 * MINUTE, sleepFail.creditMs);
        // Valid delay within 20:00-23:30 and strictly after current local minute succeeds.
        equal(true, sleepFail.delayActiveSleepLock(23 * 60 + 30, 7 * 60, at("2026-11-27T22:45:00Z"), UTC));
        equal(5 * MINUTE, sleepFail.creditMs);
        equal(23 * 60 + 30, sleepFail.sleepStart);
        equal(false, sleepFail.isSleepLocked(at("2026-11-27T22:46:00Z"), UTC));
        equal(true, sleepFail.earlySleepFailedOn(LocalDate.parse("2026-11-27")));
        equal(false, sleepFail.hasPendingEarlySleepReward(at("2026-11-28T07:05:00Z"), UTC));
        // Next clean overnight cycle completes properly
        equal(true, sleepFail.evaluateEarlySleep(at("2026-11-29T07:05:00Z"), UTC));
        equal(true, sleepFail.hasPendingEarlySleepReward(at("2026-11-29T07:05:00Z"), UTC));

        // Pending early sleep reward is locked in at completion and cannot be raised before claiming.
        var lockReward = new FocusState();
        lockReward.sleepStart = 23 * 60;
        lockReward.sleepEnd = 7 * 60;
        lockReward.setEarlySleepRewardMinutes(15);
        lockReward.enableBedtime(at("2026-11-24T22:00:00Z"), UTC);
        equal(true, lockReward.evaluateEarlySleep(at("2026-11-25T07:00:00Z"), UTC));
        lockReward.setEarlySleepRewardMinutes(30);
        equal(15, lockReward.pendingEarlySleepRewardMinutes());
        equal(15 * MINUTE, lockReward.redeemSummary(at("2026-11-25T07:05:00Z"), UTC).sleepMs());
        equal(15 * MINUTE, lockReward.claimPendingEarlySleep(at("2026-11-25T07:05:00Z"), UTC));
        equal(0, lockReward.earlySleepPendingRewardMinutes);

        // Full sleep schedule normalization & bounds tests.
        int[] n1 = FocusState.normalizeSleepSchedule(1435, 300);
        equal(23 * 60 + 30, n1[0]);
        equal(5 * 60 + 30, n1[1]);
        int[] n2 = FocusState.normalizeSleepSchedule(15 * 60, 10 * 60);
        equal(20 * 60, n2[0]);
        equal(6 * 60, n2[1]);
        int[] n3 = FocusState.normalizeSleepSchedule(30, 420);
        equal(23 * 60 + 30, n3[0]);
        equal(7 * 60, n3[1]);

        // Abstinence reward cap (30m), Todo reward cap (10m) & future date guard, daily cap / step normalizers.
        var clampedAbs = new FocusState.Abstinence("ca", "test", noon, 24, 120, 0, 0, 0L, false, "", 0.0, 0);
        equal(30, clampedAbs.rewardMinutes);
        var capState = new FocusState();
        capState.addAbstinence("ca2", "test2", noon, 24, 10);
        capState.updateAbstinenceMinutes("ca2", "test2", noon, 24 * 60, 90, "", 0.0, 0, null, noon, false, "");
        equal(30, capState.abstinences.get("ca2").rewardMinutes);
        var clampedTodo = new FocusState.Todo("ct", "todo", 50, true, false, "2026-11-22", "2026-11-22", noon - 4L * 60 * MINUTE);
        equal(10, clampedTodo.rewardMinutes);
        clampedTodo.scheduledDate = "2026-11-23";
        capState.todos.put("ct", clampedTodo);
        equal(0L, capState.pendingTodoRewardMs(noon, LocalDate.parse("2026-11-22")));
        equal(0L, capState.claimTodos(noon, UTC));
        equal(30, FocusState.clampDailyCap(120, FocusState.MAX_TODO_DAILY_CAP_MINUTES));
        equal(5, FocusState.clampDailyCap(1, FocusState.MAX_DAILY_CAP_MINUTES));
        equal(120, FocusState.clampDailyCap(200, FocusState.MAX_DAILY_CAP_MINUTES));
        equal(1000, FocusState.normalizeStepsPerReward(1000));
        equal(2000, FocusState.normalizeStepsPerReward(500));
        equal(10, FocusState.normalizeStepRewardMinutes(10));
        equal(5, FocusState.normalizeStepRewardMinutes(99));

        // Sleep schedule range bounds (20:00-23:30 / 05:00-08:30) & 6-10h validation
        equal(15, FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES);
        equal(30, FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES);
        equal(23 * 60 + 30, FocusState.rollbackLateSleepStart(23 * 60 + 30));
        equal(23 * 60 + 30, FocusState.rollbackLateSleepStart(23 * 60 + 31));
        equal(23 * 60 + 30, FocusState.rollbackLateSleepStart(23 * 60 + 55));
        equal(23 * 60 + 30, FocusState.rollbackLateSleepStart(0));
        equal(23 * 60 + 30, FocusState.rollbackLateSleepStart(30));
        equal(23 * 60 + 30, FocusState.rollbackLateSleepStart(2 * 60));
        equal(20 * 60, FocusState.rollbackLateSleepStart(20 * 60));
        equal(22 * 60, FocusState.rollbackLateSleepStart(22 * 60));
        equal(23 * 60 + 30, FocusState.clampSleepStart(30));
        equal(20 * 60, FocusState.clampSleepStart(19 * 60));
        var lateReset1 = new FocusState();
        lateReset1.lastResetDate = "2026-11-27";
        lateReset1.sleepStart = 23 * 60 + 55;
        lateReset1.syncResetDay(at("2026-11-28T04:00:00Z"), UTC);
        equal(23 * 60 + 30, lateReset1.sleepStart);
        var lateReset2 = new FocusState();
        lateReset2.lastResetDate = "2026-11-27";
        lateReset2.sleepStart = 30;
        lateReset2.syncResetDay(at("2026-11-28T04:00:00Z"), UTC);
        equal(23 * 60 + 30, lateReset2.sleepStart);
        equal(true, FocusState.isValidSleepStart(20 * 60));
        equal(true, FocusState.isValidSleepStart(21 * 60));
        equal(true, FocusState.isValidSleepStart(23 * 60 + 30));
        equal(false, FocusState.isValidSleepStart(19 * 60 + 59));
        equal(false, FocusState.isValidSleepStart(23 * 60 + 31));
        equal(false, FocusState.isValidSleepStart(23 * 60 + 40));
        equal(true, FocusState.isValidSleepEnd(5 * 60));
        equal(true, FocusState.isValidSleepEnd(8 * 60 + 30));
        equal(false, FocusState.isValidSleepEnd(4 * 60 + 59));
        equal(false, FocusState.isValidSleepEnd(8 * 60 + 31));
        equal(FocusState.SleepScheduleIssue.START_OUT_OF_RANGE, FocusState.sleepScheduleIssue(23 * 60 + 40, 7 * 60));
        equal(FocusState.SleepScheduleIssue.END_OUT_OF_RANGE, FocusState.sleepScheduleIssue(22 * 60, 9 * 60));
        equal(FocusState.SleepScheduleIssue.START_OUT_OF_RANGE, FocusState.sleepDelayIssue(23 * 60 + 55, 7 * 60));
        equal(FocusState.SleepScheduleIssue.START_OUT_OF_RANGE, FocusState.sleepDelayIssue(19 * 60, 5 * 60));
        equal(FocusState.SleepScheduleIssue.NOT_AFTER_NOW,
                FocusState.sleepDelayIssue(22 * 60 + 30, 7 * 60, at("2026-11-27T22:45:00Z"), UTC));
        equal(FocusState.SleepScheduleIssue.NOT_AFTER_NOW,
                FocusState.sleepDelayIssue(23 * 60 + 30, 7 * 60, at("2026-11-28T00:30:00Z"), UTC));
        equal(600, FocusState.sleepDurationMinutes(21 * 60, 7 * 60));
        equal(true, FocusState.isValidSleepDuration(21 * 60, 7 * 60));
        equal(601, FocusState.sleepDurationMinutes(21 * 60, 7 * 60 + 1));
        equal(false, FocusState.isValidSleepDuration(21 * 60, 7 * 60 + 1));
        equal(690, FocusState.sleepDurationMinutes(21 * 60, 8 * 60 + 30));
        equal(false, FocusState.isValidSleepDuration(21 * 60, 8 * 60 + 30));
        equal(600, FocusState.sleepDurationMinutes(22 * 60 + 30, 8 * 60 + 30));
        equal(true, FocusState.isValidSleepDuration(22 * 60 + 30, 8 * 60 + 30));
        equal(330, FocusState.sleepDurationMinutes(23 * 60 + 30, 5 * 60));
        equal(false, FocusState.isValidSleepSchedule(23 * 60 + 30, 5 * 60));
        equal(false, FocusState.isValidSleepSchedule(21 * 60, 8 * 60 + 30));
        equal(true, FocusState.isValidSleepSchedule(20 * 60 + 30, 6 * 60));
        equal(20 * 60, FocusState.clampSleepStart(18 * 60));
        equal(23 * 60 + 30, FocusState.clampSleepStart(23 * 60 + 55));
        equal(5 * 60, FocusState.clampSleepEnd(4 * 60 + 30));
        equal(8 * 60 + 30, FocusState.clampSleepEnd(9 * 60));

        // 3. Abstinence lifecycle + anti-reclaim edit guard + calendar relapse diary + permanent stats
        var abs = new FocusState();
        long startAbs = at("2026-11-20T08:00:00Z");
        abs.addAbstinence("a1", "戒熬夜刷手机", startAbs, 24, 25, "想要早睡精力更好", 15.0, 1);
        var item = abs.abstinences.get("a1");
        equal("想要早睡精力更好", item.reason);
        equal(15.0, item.dailySavingYuan);
        equal(1, item.iconIndex);
        equal(false, abs.abstinenceReached(item, startAbs + 23 * 60 * MINUTE));
        equal(0L, abs.claimAbstinence("a1", startAbs + 23 * 60 * MINUTE, UTC));
        long hitAbs = startAbs + 24 * 60 * MINUTE;
        equal(true, abs.canClaimAbstinence(item, hitAbs));
        equal(25 * MINUTE, abs.claimAbstinence("a1", hitAbs, UTC));
        equal(false, abs.canClaimAbstinence(item, hitAbs + MINUTE));
        // Editing title while still past target must NOT allow claiming again
        abs.updateAbstinence("a1", "戒熬夜", startAbs, 24, 30, hitAbs + 2 * MINUTE);
        equal(false, abs.canClaimAbstinence(item, hitAbs + 2 * MINUTE));
        equal(0L, abs.claimAbstinence("a1", hitAbs + 2 * MINUTE, UTC));
        // Next round & relapse tracking
        abs.resetAbstinence("a1", hitAbs + 3 * MINUTE, UTC, false);
        equal(true, abs.longestAbstinenceMs(hitAbs + 3 * MINUTE) >= 24 * 60 * MINUTE);
        abs.resetAbstinence("a1", hitAbs + 10 * MINUTE, UTC, true, "刷太晚");
        equal(1, item.relapseCount);
        equal(true, item.relapseDates.contains("2026-11-21"));
        equal("刷太晚", item.diaryNotes.get("2026-11-21"));
        equal(1, abs.totalAbstinenceCompleted());
        // Calendar diary edit & clear cross
        LocalDate nov22 = LocalDate.parse("2026-11-22");
        long nov22Noon = at("2026-11-22T12:00:00Z");
        abs.setAbstinenceCalendarRecord("a1", nov22, true, "压力大破戒一次", nov22Noon, UTC);
        equal(2, item.relapseCount);
        equal(true, item.relapseDates.contains("2026-11-22"));
        equal("压力大破戒一次", item.diaryNotes.get("2026-11-22"));
        equal(nov22Noon, item.startedMs);
        abs.setAbstinenceCalendarRecord("a1", nov22, false, "补充复盘", nov22Noon + MINUTE, UTC);
        equal(1, item.relapseCount);
        equal(false, item.relapseDates.contains("2026-11-22"));
        equal("补充复盘", item.diaryNotes.get("2026-11-22"));

        // 4. Lay-Flat Mode v1.6.2 freeze: zero time earning/claiming & vault untouched
        var lf = new FocusState();
        lf.rules.put(STUDY, new FocusState.Rule("Study", LEARNING));
        lf.rules.put(VIDEO, new FocusState.Rule("Video", LIMITED));
        lf.creditMs = 15 * MINUTE;
        lf.vaultMs = 25 * MINUTE;
        lf.layFlatCards = 1;
        long lfNow = at("2026-11-22T12:00:00Z");
        LocalDate lfDay = LocalDate.parse("2026-11-22");
        lf.addTodo("lt1", "Write notes", 10, lfDay, lfNow - 190 * MINUTE);
        lf.toggleTodo("lt1", lfDay);
        lf.recordStepCounter(100, lfDay);
        lf.recordStepCounter(4100, lfDay);
        lf.addAbstinence("la1", "戒短视频", lfNow - 30L * 60 * MINUTE, 24, 20);
        lf.earlySleepPendingClaimDate = "2026-11-22";
        lf.startOffline(lfNow - 10 * MINUTE);
        equal(true, lf.activateLayFlatMode(lfNow, UTC));
        equal(true, lf.isLayFlat());
        // Learning, offline, todo, steps, abstinence, early sleep, vault all frozen during LAY_FLAT
        lf.addUsage(STUDY, lfNow, lfNow + 9 * MINUTE, UTC);
        equal(15 * MINUTE, lf.creditMs);
        equal(false, lf.canClaimOffline(lfNow + 10 * MINUTE));
        equal(0L, lf.claimOffline(lfNow + 10 * MINUTE, UTC));
        equal(0L, lf.claimTodos(lfNow + 10 * MINUTE, UTC));
        equal(false, lf.todos.get("lt1").claimed);
        equal(0L, lf.claimSteps(lfNow + 10 * MINUTE, UTC));
        equal(0L, lf.claimAbstinence("la1", lfNow + 10 * MINUTE, UTC));
        equal(false, lf.abstinences.get("la1").rewardClaimed);
        equal(0L, lf.claimPendingEarlySleep(lfNow + 10 * MINUTE, UTC));
        equal(0L, lf.depositToVault(10 * MINUTE, lfNow + 10 * MINUTE, UTC));
        equal(0L, lf.withdrawFromVault(10 * MINUTE, lfNow + 10 * MINUTE, UTC));
        equal(25 * MINUTE, lf.vaultMs);
        // Next day 04:00 reset restores MODERATE and preserves vault & claimable rewards
        lf.syncResetDay(at("2026-11-23T04:00:00Z"), UTC);
        equal(FocusState.RateMode.MODERATE, lf.rateMode);
        equal(25 * MINUTE, lf.vaultMs);
        equal(0L, lf.creditMs);
        equal(10 * MINUTE, lf.claimTodos(at("2026-11-23T04:01:00Z"), UTC));
        equal(20 * MINUTE, lf.claimAbstinence("la1", at("2026-11-23T04:02:00Z"), UTC));

        // 4. Permanent discipline stats (sessions + lifetime + month + streaks)
        var perm = new FocusState();
        perm.startOffline(at("2026-11-21T10:00:00Z"));
        perm.stopOffline(at("2026-11-21T10:15:00Z"), UTC);
        perm.start(10, 0, 1, at("2026-11-22T10:00:00Z"));
        equal(FocusState.Transition.FINISHED, perm.advance(at("2026-11-22T10:10:00Z"), UTC));
        equal(2, perm.totalDisciplineSessions);
        equal(25 * MINUTE, perm.lifetimeDisciplineMs(at("2026-11-22T10:10:00Z")));
        equal(25 * MINUTE, perm.monthDisciplineMs(LocalDate.parse("2026-11-22"), at("2026-11-22T10:10:00Z")));
        equal(2, perm.activeDisciplineDaysCount());
        equal(2, perm.lifetimeDisciplinedDaysCount());
        equal(2, perm.currentDisciplinedStreak(LocalDate.parse("2026-11-22")));
        equal(2, perm.bestDisciplinedStreak());

        // 5. v1.6.3 Redeem Voucher aggregation, atomic/idempotent one-click claim, LAY_FLAT & hiddenCards
        var rv = new FocusState();
        long rvNow = at("2026-11-24T10:36:00Z");
        rv.creditMs = 0L;
        rv.debugSeedRedeemables(rvNow, UTC);
        // Seeded: offline 15m (3:1 -> 5m) + sleep 15m + steps >= 2225 (5m) = 25m across 3 sources
        FocusState.RedeemSummary s1 = rv.redeemSummary(rvNow, UTC);
        equal(25 * MINUTE, s1.totalMs());
        equal(5 * MINUTE, s1.timerMs());
        equal(15 * MINUTE, s1.sleepMs());
        equal(5 * MINUTE, s1.stepMs());
        equal(3, s1.readySourceCount());
        equal(0L, rv.creditMs);

        // Add mature todo (+8m) and reached abstinence (+12m) -> 45m across 5 sources
        LocalDate rvDay = LocalDate.parse("2026-11-24");
        rv.addTodo("t_rv", "背单词", 8, rvDay, rvNow - 190 * MINUTE);
        rv.toggleTodo("t_rv", rvDay);
        rv.addAbstinence("a_rv", "戒夜宵", rvNow - 25L * 60 * MINUTE, 24, 12);
        FocusState.RedeemSummary s2 = rv.redeemSummary(rvNow, UTC);
        equal(45 * MINUTE, s2.totalMs());
        equal(5, s2.readySourceCount());

        // Hiding a card excludes it from summary and claimAllRedeemable
        rv.hiddenCards.add("todos");
        FocusState.RedeemSummary sHidden = rv.redeemSummary(rvNow, UTC);
        equal(37 * MINUTE, sHidden.totalMs());
        equal(4, sHidden.readySourceCount());

        // Atomic one-click claim & strict idempotency
        FocusState.ClaimAllResult c1 = rv.claimAllRedeemable(rvNow, UTC);
        equal(37 * MINUTE, c1.totalMs());
        equal(4, c1.claimedSources());
        equal(37 * MINUTE, rv.creditMs);
        equal(37 * MINUTE, rv.day("2026-11-24").earnedMs);
        equal(false, rv.todos.get("t_rv").claimed);
        FocusState.ClaimAllResult c2 = rv.claimAllRedeemable(rvNow, UTC);
        equal(0L, c2.totalMs());
        equal(0, c2.claimedSources());
        equal(37 * MINUTE, rv.creditMs);

        // Unhiding todos reveals remaining 8m; LAY_FLAT blocks one-click claim cleanly
        rv.hiddenCards.remove("todos");
        equal(8 * MINUTE, rv.redeemSummary(rvNow, UTC).totalMs());
        rv.layFlatCards = 1;
        equal(true, rv.activateLayFlatMode(rvNow, UTC));
        equal(0L, rv.redeemSummary(rvNow, UTC).totalMs());
        equal(0L, rv.claimAllRedeemable(rvNow, UTC).totalMs());
        equal(false, rv.todos.get("t_rv").claimed);

        // 6. v1.6.3+ Lay-Flat active reward redemption consumes vault time only + vaultCardCollapsed default
        var lr = new FocusState();
        equal(false, lr.vaultCardCollapsed);
        lr.vaultCardCollapsed = true;
        equal(true, lr.vaultCardCollapsed);
        long lrNow = at("2026-11-24T12:00:00Z");
        lr.creditMs = 60 * MINUTE;
        lr.vaultMs = 20 * MINUTE;
        lr.layFlatCards = 1;
        lr.addReward("rw_big", "看电影", 30);
        lr.addReward("rw_small", "喝饮品", 15);
        equal(true, lr.activateLayFlatMode(lrNow, UTC));
        equal(20 * MINUTE, lr.rewardSpendableMs());
        equal(false, lr.canAffordReward(30 * MINUTE));
        equal(false, lr.redeemReward("rw_big", lrNow, UTC));
        equal(60 * MINUTE, lr.creditMs);
        equal(20 * MINUTE, lr.vaultMs);
        equal(true, lr.canAffordReward(15 * MINUTE));
        equal(true, lr.redeemReward("rw_small", lrNow, UTC));
        equal(60 * MINUTE, lr.creditMs);
        equal(5 * MINUTE, lr.vaultMs);
        equal(1, lr.rewards.get("rw_small").redeemedCount);
        equal(15 * MINUTE, lr.day("2026-11-24").rewardSpentMs);
        // After next day 04:00 reset, normal mode restores and rewards can use newly earned credit + vault
        lr.syncResetDay(at("2026-11-25T04:00:00Z"), UTC);
        equal(FocusState.RateMode.MODERATE, lr.rateMode);
        equal(5 * MINUTE, lr.vaultMs);
        lr.creditMs = 30 * MINUTE;
        equal(35 * MINUTE, lr.rewardSpendableMs());
        equal(true, lr.redeemReward("rw_big", at("2026-11-25T04:05:00Z"), UTC));
        equal(0L, lr.creditMs);
        equal(5 * MINUTE, lr.vaultMs);

        // 7. Gamified chest overflow, cap-at-5 deferment & crafting atomicity
        var g = new FocusState();
        long gNow = at("2026-11-24T12:00:00Z");
        equal(true, g.debugAdvanceDisciplinedProgress(gNow, UTC));
        equal(true, g.debugAdvanceDisciplinedProgress(gNow, UTC));
        equal(2, g.indulgentTrackProgressDays());
        equal(false, g.hasPendingIndulgentReward());
        equal(true, g.debugAdvanceDisciplinedProgress(gNow, UTC)); // 3/3 unlocks chest #1
        equal(1, g.pendingIndulgentRewards);
        equal(3, g.indulgentTrackProgressDays());
        equal(true, g.debugAdvanceDisciplinedProgress(gNow, UTC)); // Day 4 overflow while chest #1 still unclaimed
        equal(1, g.pendingIndulgentRewards);
        equal(1, g.disciplinedProgress);
        equal(3, g.indulgentTrackProgressDays());
        equal(true, g.claimPendingIndulgentReward(gNow, UTC)); // claims chest #1; Day 4 progress preserved
        equal(1, g.indulgentPasses);
        equal(0, g.pendingIndulgentRewards);
        equal(1, g.indulgentTrackProgressDays());

        // Cap at 5 cards + capped overflow 3 days -> crafting 2->1 frees space and unlocks chest (no auto-grant!)
        g.indulgentPasses = 5;
        g.pendingIndulgentRewards = 0;
        g.disciplinedProgress = 3;
        g.normalizeIndulgentProgress();
        equal(5, g.indulgentPasses);
        equal(0, g.pendingIndulgentRewards);
        equal(false, g.canClaimIndulgentReward());
        equal(true, g.exchangeLayFlatCard(gNow, UTC));
        equal(3, g.indulgentPasses);
        equal(1, g.layFlatCards);
        equal(1, g.pendingIndulgentRewards);
        equal(true, g.canClaimIndulgentReward());
        equal(true, g.claimPendingIndulgentReward(gNow, UTC));
        equal(4, g.indulgentPasses);
        equal(0, g.pendingIndulgentRewards);
        equal(true, g.exchangeLayFlatCard(gNow, UTC));
        equal(2, g.indulgentPasses);
        equal(2, g.layFlatCards);
        equal(false, g.canExchangeLayFlatCard());
        equal(false, g.exchangeLayFlatCard(gNow, UTC));

        // 8. Time Shop (时光杂货铺): vault expansion (15m -> 120m), 20h installment, cosmetics, wish vouchers
        var shop = new FocusState();
        long shopNow = at("2026-11-24T12:00:00Z");
        equal(15, shop.vaultCapacityMinutes());
        equal(true, shop.canExpandVault());
        equal(true, shop.canBuyVaultExpandCard());
        shop.creditMs = 600 * MINUTE;
        for (int step = 0; step < FocusState.MAX_VAULT_EXPANSION_COUNT; step++) {
            equal(true, shop.buyVaultExpandCard(shopNow, UTC));
        }
        // Holding 7 expand cards == already enough for max 120m -> 8th purchase blocked
        equal(7, shop.vaultExpandCards);
        equal(false, shop.canBuyVaultExpandCard());
        equal(false, shop.buyVaultExpandCard(shopNow, UTC));
        for (int step = 0; step < FocusState.MAX_VAULT_EXPANSION_COUNT; step++) {
            equal(true, shop.useVaultExpandCard(shopNow, UTC));
        }
        equal(0, shop.vaultExpandCards);
        equal(120, shop.vaultCapacityMinutes());
        equal(false, shop.canExpandVault());
        equal(false, shop.useVaultExpandCard(shopNow, UTC));

        // Indulgent card 20h (1200m) installment + Lay-Flat vault-only rule
        var inst = new FocusState();
        inst.creditMs = 1500 * MINUTE;
        equal(FocusState.InstallmentResult.INVALID, inst.contributeIndulgentInstallment(0, shopNow, UTC));
        equal(FocusState.InstallmentResult.PAID, inst.contributeIndulgentInstallment(500, shopNow, UTC));
        equal(500, inst.indulgentPaidMinutes);
        equal(0, inst.indulgentPasses);
        equal(FocusState.InstallmentResult.PAID, inst.contributeIndulgentInstallment(400, shopNow, UTC));
        equal(900, inst.indulgentPaidMinutes);
        equal(FocusState.InstallmentResult.COMPLETED, inst.contributeIndulgentInstallment(500, shopNow, UTC)); // Clamped to remaining 300m
        equal(0, inst.indulgentPaidMinutes);
        equal(1, inst.indulgentPasses);
        equal(300 * MINUTE, inst.creditMs);
        inst.indulgentPasses = FocusState.MAX_INDULGENT_CARDS;
        equal(FocusState.InstallmentResult.FULL_INVENTORY, inst.contributeIndulgentInstallment(60, shopNow, UTC));
        inst.indulgentPasses = 0;
        inst.rateMode = FocusState.RateMode.LAY_FLAT;
        inst.layFlatActiveDate = "2026-11-24";
        inst.creditMs = 500 * MINUTE;
        inst.vaultMs = 20 * MINUTE;
        equal(FocusState.InstallmentResult.INSUFFICIENT_TIME, inst.contributeIndulgentInstallment(30, shopNow, UTC));
        equal(FocusState.InstallmentResult.PAID, inst.contributeIndulgentInstallment(15, shopNow, UTC));
        equal(5 * MINUTE, inst.vaultMs);
        equal(500 * MINUTE, inst.creditMs);

        // Cosmetics: permanent ownership idempotency + equip gating
        var cos = new FocusState();
        equal(true, cos.isShopItemOwned("default"));
        equal(false, cos.isShopItemOwned("piggy_obsidian"));
        equal(false, cos.equipPiggySkin("piggy_obsidian"));
        cos.creditMs = 500 * MINUTE;
        equal(true, cos.buyPermanentShopItem("piggy_obsidian", 75, "墨夜小猪", shopNow, UTC));
        equal(425 * MINUTE, cos.creditMs);
        equal(false, cos.buyPermanentShopItem("piggy_obsidian", 75, "墨夜小猪", shopNow, UTC));
        equal(425 * MINUTE, cos.creditMs);
        equal(true, cos.equipPiggySkin("piggy_obsidian"));
        equal("piggy_obsidian", cos.equippedPiggySkin);
        equal(true, cos.buyPermanentShopItem("fx_starlight", 60, "星河蓝焰", shopNow, UTC));
        equal(true, cos.equipRedeemEffect("fx_starlight"));
        equal("fx_starlight", cos.equippedRedeemEffect);

        // Non-repeatable wish & WishVoucher lifecycle
        var wish = new FocusState();
        wish.creditMs = 200 * MINUTE;
        wish.addReward("w_once", "限定盲盒", "只买一次", 50, 7, 4, false);
        equal(true, wish.redeemReward("w_once", shopNow, UTC));
        equal(150 * MINUTE, wish.creditMs);
        equal(false, wish.redeemReward("w_once", shopNow + 1000, UTC));
        equal(1, wish.unusedWishVoucherCount());
        String vid = wish.wishVouchers.get(0).id;
        equal(true, wish.useWishVoucher(vid, shopNow + 2000, UTC));
        equal(0, wish.unusedWishVoucherCount());
        equal(false, wish.useWishVoucher(vid, shopNow + 3000, UTC));

        // Vault style pricing tiers, pruned skins & >2.5h permanent installment rules
        equal(0, ShopCatalog.piggySkin("default").costMinutes());
        equal(75, ShopCatalog.piggySkin("piggy_obsidian").costMinutes());
        equal(120, ShopCatalog.piggySkin("vault_boba_cup").costMinutes());
        equal(150, ShopCatalog.piggySkin("vault_wish_jar").costMinutes());
        equal(300, ShopCatalog.piggySkin("vault_moon_phase").costMinutes());
        equal(1, ShopCatalog.classicPiggySkins().size());
        equal(3, ShopCatalog.specialVaultSkins().size());
        equal(true, ShopCatalog.findPermanentItem("piggy_sakura") == null);
        equal(true, ShopCatalog.findPermanentItem("piggy_jade") == null);
        equal(true, ShopCatalog.findPermanentItem("piggy_crystal") == null);
        equal(true, ShopCatalog.findPermanentItem("piggy_gold") == null);
        equal(true, ShopCatalog.findPermanentItem("piggy_starry") == null);
        equal(true, ShopCatalog.findPermanentItem("vault_mug") == null);
        equal(true, ShopCatalog.findPermanentItem("vault_lucky_cat") == null);
        equal(true, ShopCatalog.findPermanentItem("vault_bonsai") == null);
        equal(true, ShopCatalog.piggySkin("piggy_obsidian").isPiggyShape());
        equal(false, ShopCatalog.piggySkin("vault_moon_phase").isPiggyShape());
        equal(true, ShopCatalog.findPermanentItem("liquid_mint") == null);
        equal(false, ShopCatalog.findPermanentItem("vault_wish_jar").supportsInstallment());
        equal(true, ShopCatalog.findPermanentItem("vault_moon_phase").supportsInstallment());

        // >2.5h permanent cosmetic installment lifecycle + lay-flat vault-only spending
        var permInst = new FocusState();
        permInst.creditMs = 400 * MINUTE;
        equal(FocusState.InstallmentResult.INVALID,
                permInst.contributePermanentItemInstallment("vault_wish_jar", 50, shopNow, UTC));
        equal(FocusState.InstallmentResult.INVALID,
                permInst.contributePermanentItemInstallment("vault_moon_phase", 0, shopNow, UTC));
        equal(FocusState.InstallmentResult.PAID,
                permInst.contributePermanentItemInstallment("vault_moon_phase", 120, shopNow, UTC));
        equal(120, permInst.shopItemPaidMinutes("vault_moon_phase"));
        equal(180, permInst.shopItemRemainingMinutes("vault_moon_phase"));
        equal(280 * MINUTE, permInst.creditMs);
        equal(false, permInst.isShopItemOwned("vault_moon_phase"));
        permInst.rateMode = FocusState.RateMode.LAY_FLAT;
        permInst.layFlatActiveDate = "2026-11-24";
        permInst.vaultMs = 30 * MINUTE;
        equal(FocusState.InstallmentResult.INSUFFICIENT_TIME,
                permInst.contributePermanentItemInstallment("vault_moon_phase", 60, shopNow, UTC));
        equal(FocusState.InstallmentResult.PAID,
                permInst.contributePermanentItemInstallment("vault_moon_phase", 30, shopNow, UTC));
        equal(0L, permInst.vaultMs);
        equal(150, permInst.shopItemPaidMinutes("vault_moon_phase"));
        permInst.rateMode = FocusState.RateMode.MODERATE;
        equal(FocusState.InstallmentResult.COMPLETED,
                permInst.contributePermanentItemInstallment("vault_moon_phase", 220, shopNow, UTC)); // Clamped to remaining 150m
        equal(130 * MINUTE, permInst.creditMs);
        equal(0, permInst.shopItemPaidMinutes("vault_moon_phase"));
        equal(0, permInst.shopItemRemainingMinutes("vault_moon_phase"));
        equal(true, permInst.isShopItemOwned("vault_moon_phase"));
        equal(true, permInst.equipPiggySkin("vault_moon_phase"));
        equal("vault_moon_phase", permInst.equippedPiggySkin);
        equal(FocusState.InstallmentResult.FULL_INVENTORY,
                permInst.contributePermanentItemInstallment("vault_moon_phase", 30, shopNow, UTC));

        // Regression: spendForShop syncs 04:00 reset before checking isLayFlat(), so post-reset purchases use creditMs
        var lfShop = new FocusState();
        lfShop.rateMode = FocusState.RateMode.SCHOLAR;
        lfShop.previousMode = FocusState.RateMode.SCHOLAR;
        lfShop.layFlatCards = 1;
        equal(true, lfShop.activateLayFlatMode(at("2026-11-24T12:00:00Z"), UTC));
        lfShop.vaultMs = 0L;
        lfShop.creditMs = 200 * MINUTE;
        long nextDayAfterReset = at("2026-11-25T04:05:00Z");
        // Note: syncResetDay zeroes old creditMs when crossing 04:00; verify syncResetDay restores SCHOLAR and normal spend applies
        equal(false, lfShop.buyVaultExpandCard(nextDayAfterReset, UTC));
        equal(FocusState.RateMode.SCHOLAR, lfShop.rateMode);
        lfShop.creditMs = 80 * MINUTE;
        equal(true, lfShop.buyVaultExpandCard(nextDayAfterReset + 1_000, UTC));
        equal(20 * MINUTE, lfShop.creditMs);
        equal(1, lfShop.vaultExpandCards);

        // Abstinence anti-inflation rules: daily cap clamp, backdate 24h guard, config cost, stage progression, runs & undo
        var ac = new FocusState();
        long acNow = at("2026-11-24T12:00:00Z");
        ac.creditMs = 0L;
        ac.addAbstinenceTracked("ac1", "戒夜宵", acNow - 25L * 60 * MINUTE, 24, 20, "", 0.0, 0,
                java.util.Collections.singletonList("com.example.food"), acNow - 26L * 60 * MINUTE);
        ac.addAbstinenceTracked("ac2", "戒短视频", acNow - 25L * 60 * MINUTE, 24, 15, "保护视力", 0.0, 1,
                java.util.Collections.singletonList("com.example.video"), acNow - 26L * 60 * MINUTE);
        ac.addAbstinenceTracked("ac3", "戒游戏", acNow - 25L * 60 * MINUTE, 24, 10, "", 0.0, 3,
                null, acNow - 26L * 60 * MINUTE);
        // Un-backdated items created 26h ago have no guard and total pending is clamped to habitDailyCapMinutes (25m)
        equal(25 * MINUTE, ac.pendingAbstinenceRewardMs(acNow, UTC));
        equal(20 * MINUTE, ac.claimAbstinence("ac1", acNow, UTC));
        equal(20, ac.abstinences.get("ac1").totalEarnedMinutes);
        equal(5 * MINUTE, ac.claimAbstinence("ac2", acNow, UTC));
        equal(5, ac.abstinences.get("ac2").totalEarnedMinutes);
        equal(25 * MINUTE, ac.day("2026-11-24").habitEarnedMs);
        // Third claim when cap is exhausted yields 0 and keeps rewardClaimed = false for next day
        equal(0L, ac.claimAbstinence("ac3", acNow, UTC));
        equal(false, ac.abstinences.get("ac3").rewardClaimed);
        long acNextDay = at("2026-11-25T04:05:00Z");
        equal(10 * MINUTE, ac.claimAbstinence("ac3", acNextDay, UTC));
        equal(10, ac.abstinences.get("ac3").totalEarnedMinutes);

        // Progressive stage advancement preserves startedMs streak
        long beforeAdvStart = ac.abstinences.get("ac1").startedMs;
        equal(72, ac.advanceAbstinenceStage("ac1", acNow, UTC));
        equal(beforeAdvStart, ac.abstinences.get("ac1").startedMs);
        equal(false, ac.abstinences.get("ac1").rewardClaimed);
        equal(168, FocusState.nextAbstinenceStageHours(72));
        equal(360, FocusState.nextAbstinenceStageHours(168));

        // Backdate guard locks reward for min(targetMs, 24h)
        long bdNow = at("2026-11-24T12:00:00Z");
        var bdState = new FocusState();
        bdState.addAbstinenceTracked("bd24", "回溯测试24", bdNow - 30L * 60 * MINUTE, 24, 15, "", 0.0, 0, null, bdNow);
        equal(true, bdState.abstinenceReached(bdState.abstinences.get("bd24"), bdNow));
        equal(false, bdState.canClaimAbstinence(bdState.abstinences.get("bd24"), bdNow));
        equal(FocusState.ABSTINENCE_BACKDATE_GUARD_MS, bdState.abstinenceGuardRemainingMs(bdState.abstinences.get("bd24"), bdNow));
        equal(0L, bdState.claimAbstinence("bd24", bdNow, UTC));
        bdState.addAbstinenceTracked("bd12", "回溯测试12", bdNow - 15L * 60 * MINUTE, 12, 10, "", 0.0, 0, null, bdNow);
        equal(12L * 60 * MINUTE, bdState.abstinenceGuardRemainingMs(bdState.abstinences.get("bd12"), bdNow));
        equal(true, bdState.canClaimAbstinence(bdState.abstinences.get("bd12"), bdNow + 12L * 60 * MINUTE));

        // Config change cost & relapse run trigger / same-day calendar undo restoration
        FocusState.Abstinence bdItem = bdState.abstinences.get("bd24");
        equal(15, bdState.abstinenceConfigCostMinutes(bdItem, 12, 15));
        equal(15, bdState.abstinenceConfigCostMinutes(bdItem, 24, 25));
        equal(0, bdState.abstinenceConfigCostMinutes(bdItem, 72, 15));
        equal("ac2", ac.linkedAbstinenceForPackage("com.example.video").id);

        // Abstinence-linked packages must be completely blocked across normal, unconfigured, lay-flat and sober modes
        long blockNow = at("2026-11-24T12:00:00Z");
        var abBlock = new FocusState();
        abBlock.creditMs = 60L * MINUTE;
        abBlock.rules.put("com.example.short", new FocusState.Rule("短视频", FocusState.Category.LIMITED));
        abBlock.addAbstinenceTracked("ab1", "戒刷短视频", blockNow, 24, 15, "专注", 0.0, 0,
                java.util.List.of("com.example.short", "com.example.unlisted"), blockNow);
        equal(FocusState.Restriction.ABSTINENCE, abBlock.restriction("com.example.short", blockNow, UTC));
        equal(FocusState.Restriction.ABSTINENCE, abBlock.restriction("com.example.unlisted", blockNow, UTC));
        abBlock.rateMode = FocusState.RateMode.LAY_FLAT;
        equal(FocusState.Restriction.ABSTINENCE, abBlock.restriction("com.example.short", blockNow, UTC));
        equal(FocusState.Restriction.ABSTINENCE, abBlock.restriction("com.example.unlisted", blockNow, UTC));
        abBlock.rateMode = FocusState.RateMode.MODERATE;
        abBlock.soberUntil = blockNow + 30L * MINUTE;
        abBlock.soberApps.put("com.example.short", "短视频");
        equal(FocusState.Restriction.ABSTINENCE, abBlock.restriction("com.example.short", blockNow, UTC));
        abBlock.soberUntil = 0L;
        abBlock.globalAllowlist.add("com.example.short");
        equal(FocusState.Restriction.ABSTINENCE, abBlock.restriction("com.example.short", blockNow, UTC));
        abBlock.globalAllowlist.remove("com.example.short");
        abBlock.globalAllowlist.add("com.example.unlisted");
        equal(FocusState.Restriction.NONE, abBlock.restriction("com.example.unlisted", blockNow, UTC));
        abBlock.globalAllowlist.remove("com.example.unlisted");
        abBlock.bedtime = true;
        abBlock.sleepStart = 0;
        abBlock.sleepEnd = 23 * 60 + 59;
        equal(FocusState.Restriction.BEDTIME, abBlock.restriction("com.example.unlisted", blockNow, UTC));
        abBlock.bedtime = false;
        abBlock.removeAbstinence("ab1", blockNow);
        equal(FocusState.Restriction.NONE, abBlock.restriction("com.example.short", blockNow, UTC));
        equal(FocusState.Restriction.NONE, abBlock.restriction("com.example.unlisted", blockNow, UTC));

        var relState = new FocusState();
        long originalStart = acNextDay - 50L * 60 * MINUTE;
        relState.addAbstinenceTracked("rel", "戒喝奶茶", originalStart, 24, 10, "省钱", 15.0, 0, null, originalStart);
        relState.resetAbstinence("rel", acNextDay, UTC, true, "夜宵摊前没忍住", "熬夜");
        FocusState.Abstinence relItem = relState.abstinences.get("rel");
        equal(1, relItem.relapseCount);
        equal(1, relItem.runs.size());
        equal("熬夜", relItem.runs.get(0).triggerTag());
        equal(acNextDay, relItem.startedMs);
        // Undo today's relapse from calendar restores originalStart & clears trigger
        relState.setAbstinenceCalendarRecord("rel", LocalDate.of(2026, 11, 25), false, "", "", acNextDay + 60_000L, UTC);
        equal(0, relItem.relapseCount);
        equal(originalStart, relItem.startedMs);
        equal(0, relItem.runs.size());
        equal(true, relState.abstinenceCleanDaysLast30(relItem, acNextDay + 60_000L, UTC) >= 2);

        // A backfilled relapse closes its run at the end of the selected day, including on undo.
        var backfillState = new FocusState();
        long backfillStart = at("2026-11-20T12:00:00Z");
        LocalDate backfillDate = LocalDate.of(2026, 11, 21);
        backfillState.addAbstinence("backfill", "历史破戒补记", backfillStart, 24, 10);
        var backfill = backfillState.abstinences.get("backfill");
        backfillState.setAbstinenceCalendarRecord("backfill", backfillDate, true, "", "无聊", acNextDay, UTC);
        equal(at("2026-11-22T00:00:00Z"), backfill.startedMs);
        equal(36L * 60 * MINUTE, backfill.longestMs);
        backfillState.setAbstinenceCalendarRecord("backfill", backfillDate, false, "", "", acNextDay, UTC);
        equal(backfillStart, backfill.startedMs);
        equal(0, backfill.runs.size());

        // Undoing a mistaken reset preserves an already-claimed reward for that stage.
        long rewardDay = at("2026-11-26T10:00:00Z");
        equal(10L * MINUTE, backfillState.claimAbstinence("backfill", rewardDay, UTC));
        backfillState.resetAbstinence("backfill", rewardDay + MINUTE, UTC, true);
        backfillState.setAbstinenceCalendarRecord("backfill", LocalDate.of(2026, 11, 26), false, "", "",
                rewardDay + 2 * MINUTE, UTC);
        equal(true, backfill.rewardClaimed);
        equal(0L, backfillState.claimAbstinence("backfill", at("2026-11-27T10:00:00Z"), UTC));
    }

    private static void checkAbstinenceGarden(long noon) {
        equal(0, FocusState.abstinenceGardenStageForDays(0));
        equal(1, FocusState.abstinenceGardenStageForDays(1));
        equal(1, FocusState.abstinenceGardenStageForDays(2));
        equal(2, FocusState.abstinenceGardenStageForDays(3));
        equal(2, FocusState.abstinenceGardenStageForDays(6));
        equal(3, FocusState.abstinenceGardenStageForDays(7));
        equal(3, FocusState.abstinenceGardenStageForDays(29));
        equal(4, FocusState.abstinenceGardenStageForDays(30));

        long dayMs = 24L * 60L * MINUTE;
        var garden = new FocusState();
        equal(0, garden.totalAbstinenceDays(noon));
        equal(0, garden.abstinenceGardenStage(noon));

        garden.addAbstinenceTracked("g1", "戒刷短视频", noon - 3L * dayMs, 24, 15, "专注", 0.0, 1,
                null, noon - 4L * dayMs);
        equal(3, garden.totalAbstinenceDays(noon));
        equal(2, garden.abstinenceGardenStage(noon));
        equal(15 * MINUTE, garden.claimAbstinence("g1", noon, UTC));
        equal(15, garden.totalAbstinenceEarnedMinutes());

        // Single relapse does not wither the plant or drop cumulative days.
        garden.resetAbstinence("g1", noon + 2 * 60 * MINUTE, UTC, true, "看太晚", "熬夜");
        equal(3, garden.totalAbstinenceDays(noon + 2 * 60 * MINUTE));
        equal(2, garden.abstinenceGardenStage(noon + 2 * 60 * MINUTE));

        // Same-day calendar undo preserves continuous duration without double counting.
        LocalDate relapseDay = Instant.ofEpochMilli(noon + 2 * 60 * MINUTE).atZone(UTC).toLocalDate();
        garden.setAbstinenceCalendarRecord("g1", relapseDay, false, "", "", noon + 5 * 60 * MINUTE, UTC);
        equal(3L * dayMs + 5 * 60 * MINUTE, garden.totalAbstinencePersistedMs(noon + 5 * 60 * MINUTE));

        // Urge rescue counting.
        garden.recordAbstinenceUrgeResisted("g1", noon + 6 * 60 * MINUTE, UTC);
        equal(1, garden.totalUrgeResistedCount);
        equal(1, garden.abstinences.get("g1").urgeResistedCount);

        // Removing an item archives its cumulative growth & earned minutes.
        garden.addAbstinenceTracked("g2", "戒奶茶", noon - 4L * dayMs, 24, 10, "", 12.0, 0,
                null, noon - 5L * dayMs);
        equal(7, garden.totalAbstinenceDays(noon + 6 * 60 * MINUTE));
        equal(3, garden.abstinenceGardenStage(noon + 6 * 60 * MINUTE));
        equal(true, garden.removeAbstinence("g1", noon + 10 * 60 * MINUTE));
        equal(7, garden.totalAbstinenceDays(noon + 10 * 60 * MINUTE));
        equal(3, garden.abstinenceGardenStage(noon + 10 * 60 * MINUTE));
        equal(15, garden.totalAbstinenceEarnedMinutes());
        equal(1, garden.totalUrgeResistedCount);
    }

    private static void checkAbstinenceTrees(long noon) {
        equal("lemon", FocusState.defaultTreeSpeciesForHours(24));
        equal("apple", FocusState.defaultTreeSpeciesForHours(72));
        equal("lemon", FocusState.normalizeTreeSpecies("lemon", 72));
        equal("apple", FocusState.normalizeTreeSpecies("unknown", 72));

        long hrMs = 60L * MINUTE;
        var orchard = new FocusState();
        long start1 = noon - 12L * hrMs;
        orchard.addAbstinenceTracked("t1", "戒睡前刷屏", start1, 24, 15, "早睡", 0.0, 2,
                null, start1, "");
        FocusState.Abstinence t1 = orchard.abstinences.get("t1");
        equal("lemon", t1.resolvedTreeSpecies());
        float midProg = orchard.abstinenceStageProgress(t1, noon);
        equal(true, midProg >= 0.49f && midProg <= 0.51f);

        long reach1 = noon + 12L * hrMs;
        equal(1.0f, orchard.abstinenceStageProgress(t1, reach1));
        equal(15L * MINUTE, orchard.claimAbstinence("t1", reach1, UTC));
        equal(1, orchard.totalHarvestedTrees());
        equal(1, orchard.harvestedTrees.getOrDefault("lemon", 0));

        long advAt = reach1 + hrMs;
        equal(72, orchard.advanceAbstinenceStage("t1", "apple", advAt, UTC));
        equal(start1, t1.startedMs);
        equal(advAt, t1.stageStartedMs);
        equal("apple", t1.resolvedTreeSpecies());
        equal(false, t1.rewardClaimed);
        equal(0.0f, orchard.abstinenceStageProgress(t1, advAt));
        long targetEnd2 = start1 + 72L * hrMs;
        long mid2 = advAt + (targetEnd2 - advAt) / 2L;
        float mid2Prog = orchard.abstinenceStageProgress(t1, mid2);
        equal(true, mid2Prog >= 0.49f && mid2Prog <= 0.51f);

        // Relapse resets current sapling while preserving harvested orchard trees.
        long relapseAt = advAt + 2L * hrMs;
        orchard.resetAbstinence("t1", relapseAt, UTC, true, "失误", "熬夜");
        equal(relapseAt, t1.stageStartedMs);
        equal(0.0f, orchard.abstinenceStageProgress(t1, relapseAt));
        equal(1, orchard.totalHarvestedTrees());
        equal(1, orchard.harvestedTrees.getOrDefault("lemon", 0));

        // Custom reward harvest also records harvested orchard count.
        long start2 = relapseAt - 72L * hrMs;
        orchard.addAbstinenceTrackedMinutes("t2", "戒奶茶", start2, 72 * 60, 15, "省钱", 15.0, 0,
                null, start2, "看一场电影", "apple");
        equal(true, orchard.claimCustomAbstinenceReward("t2", relapseAt, UTC));
        equal(2, orchard.totalHarvestedTrees());
        equal(1, orchard.harvestedTrees.getOrDefault("apple", 0));

        // Enforce max 5 simultaneous active targets & support all 6 species.
        equal(5, FocusState.MAX_ACTIVE_ABSTINENCES);
        for (String spId : FocusState.TREE_SPECIES_IDS) {
            equal(spId, FocusState.normalizeTreeSpecies(spId, 24));
        }
        equal(true, orchard.canAddAbstinence());
        equal(true, orchard.addAbstinenceTracked("t3", "戒外卖", relapseAt - 24L * hrMs, 24, 10, "", 0.0, 0, null, relapseAt - 24L * hrMs, "peach"));
        equal(true, orchard.addAbstinenceTracked("t4", "戒夜宵", relapseAt - 24L * hrMs, 24, 10, "", 0.0, 0, null, relapseAt - 24L * hrMs, "orange"));
        equal(true, orchard.addAbstinenceTracked("t5", "戒熬夜", relapseAt - 24L * hrMs, 24, 10, "", 0.0, 0, null, relapseAt - 24L * hrMs, "pear"));
        equal(false, orchard.canAddAbstinence());
        equal(false, orchard.addAbstinenceTracked("t6", "第6个目标", relapseAt, 24, 10, "", 0.0, 0, null, relapseAt, "orange"));
        equal(5, orchard.abstinences.size());
        equal(true, orchard.removeAbstinence("t2", relapseAt));
        equal(true, orchard.canAddAbstinence());
        equal(true, orchard.addAbstinenceTracked("t6", "第6个目标", relapseAt - 24L * hrMs, 24, 10, "", 0.0, 0, null, relapseAt - 24L * hrMs, "cherry"));
        equal(10L * MINUTE, orchard.claimAbstinence("t6", relapseAt, UTC));
        equal(1, orchard.harvestedTrees.getOrDefault("cherry", 0));
        equal(3, orchard.totalHarvestedTrees());
        equal(3, orchard.totalAbstinenceSuccessCount());
    }

    private static void checkSleepProtectionAndManualLearning(long noon) {
        long bedtime = at("2026-11-22T23:30:00Z");
        long wake = at("2026-11-23T05:00:00Z");
        long customBedtime = at("2026-11-22T22:30:00Z");
        long customWake = at("2026-11-23T07:00:00Z");
        var timer = new FocusState();
        timer.sleepStart = 22 * 60 + 30;
        equal(bedtime, timer.nextSleepProtectionStart(noon, UTC));
        equal(0L, timer.sleepProtectionPromptKey(bedtime - 1, UTC));
        equal(wake, timer.sleepProtectionPromptKey(bedtime, UTC));
        equal(wake, timer.sleepProtectionPromptKey(wake - 1, UTC));
        equal(0L, timer.sleepProtectionPromptKey(wake, UTC));
        equal(false, timer.isSleepLocked(bedtime, UTC));
        equal(20 * 60 * MINUTE, timer.eligibleDisciplineMs(wake - 24 * 60 * MINUTE, wake + 90 * MINUTE, UTC));
        timer.acknowledgedSleepProtectionEnd = wake;
        equal(0L, timer.sleepProtectionPromptKey(bedtime + MINUTE, UTC));
        equal(wake + 24 * 60 * MINUTE, timer.sleepProtectionPromptKey(bedtime + 24 * 60 * MINUTE, UTC));

        timer.start(30, 0, 1, bedtime - 15 * MINUTE);
        equal(FOCUS, timer.restriction(VIDEO, bedtime, UTC));
        equal(5 * MINUTE, timer.projectedCountdownRewardMs(UTC));
        equal(FocusState.Transition.FINISHED, timer.advance(bedtime + 15 * MINUTE, UTC));
        equal(5 * MINUTE, timer.creditMs);
        equal(30 * MINUTE, timer.day("2026-11-22").focusMs);

        var night = new FocusState();
        night.sleepStart = timer.sleepStart;
        night.start(30, 0, 1, bedtime);
        equal(FOCUS, night.restriction(VIDEO, bedtime + MINUTE, UTC));
        equal(FocusState.Transition.FINISHED, night.advance(bedtime + 30 * MINUTE, UTC));
        equal(0L, night.creditMs);
        equal(30 * MINUTE, night.day("2026-11-22").focusMs);

        var stopwatch = new FocusState();
        stopwatch.sleepStart = timer.sleepStart;
        stopwatch.startOffline(bedtime - 15 * MINUTE);
        stopwatch.pauseOffline(bedtime + 5 * MINUTE, UTC);
        stopwatch.startOffline(wake - 10 * MINUTE);
        equal(10 * MINUTE, stopwatch.claimOffline(wake + 15 * MINUTE, UTC));
        equal(45 * MINUTE, stopwatch.day("2026-11-23").offlineMs);
        equal(0L, stopwatch.claimOffline(wake + 15 * MINUTE, UTC));

        // A schedule edit cannot turn already recorded night minutes into income.
        var edited = new FocusState();
        edited.sleepStart = timer.sleepStart;
        edited.enableBedtime(noon, UTC);
        equal(customBedtime, edited.nextSleepProtectionStart(noon, UTC));
        equal(0L, edited.eligibleDisciplineMs(customBedtime, customWake, UTC));
        equal(MINUTE, edited.eligibleDisciplineMs(customWake, customWake + MINUTE, UTC));
        equal(0L, edited.sleepProtectionPromptKey(customBedtime, UTC));
        edited.startOffline(customBedtime - 15 * MINUTE);
        edited.changeSleepSchedule(23 * 60, 7 * 60, customBedtime + 15 * MINUTE, UTC);
        equal(10 * MINUTE, edited.claimOffline(customBedtime + 30 * MINUTE, UTC));

        var enabledMidStopwatch = new FocusState();
        enabledMidStopwatch.sleepStart = timer.sleepStart;
        enabledMidStopwatch.startOffline(customBedtime - 15 * MINUTE);
        enabledMidStopwatch.enableBedtime(customBedtime + 15 * MINUTE, UTC);
        equal(10 * MINUTE, enabledMidStopwatch.claimOffline(customBedtime + 30 * MINUTE, UTC));

        var disabledMidCountdown = new FocusState();
        disabledMidCountdown.sleepStart = timer.sleepStart;
        disabledMidCountdown.enableBedtime(noon, UTC);
        disabledMidCountdown.start(60, 0, 1, customBedtime - 15 * MINUTE);
        disabledMidCountdown.failEarlySleepByConfigChange(customBedtime + 15 * MINUTE, UTC, "test", true);
        equal(bedtime, disabledMidCountdown.nextSleepProtectionStart(customBedtime + 15 * MINUTE, UTC));
        equal(15 * MINUTE, disabledMidCountdown.projectedCountdownRewardMs(UTC));
        equal(FocusState.Transition.FINISHED, disabledMidCountdown.advance(customBedtime + 45 * MINUTE, UTC));
        equal(15 * MINUTE, disabledMidCountdown.creditMs);

        equal(FocusState.SleepScheduleIssue.INVALID, FocusState.sleepScheduleIssue(420, 420));
        equal(FocusState.SleepScheduleIssue.END_OUT_OF_RANGE, FocusState.sleepScheduleIssue(23 * 60, 4 * 60));
        equal(FocusState.SleepScheduleIssue.TOO_SHORT, FocusState.sleepScheduleIssue(23 * 60 + 30, 5 * 60));
        equal(FocusState.SleepScheduleIssue.TOO_LONG, FocusState.sleepScheduleIssue(21 * 60, 8 * 60));
        equal(FocusState.SleepScheduleIssue.NONE, FocusState.sleepScheduleIssue(22 * 60 + 30, 7 * 60));

        var learner = new FocusState();
        learner.rules.put(STUDY, new FocusState.Rule("Reading", LEARNING));
        learner.day("2026-11-22").learningEarnedMs = 10 * MINUTE; // already paid in a previous version
        equal(0L, learner.claimableLearningMs());
        learner.addUsage(STUDY, noon, noon + 10 * MINUTE, UTC);
        equal(0L, learner.creditMs);
        equal(3 * MINUTE, learner.redeemSummary(noon + 11 * MINUTE, UTC).learningMs());
        learner.hiddenCards.add("apps");
        equal(0L, learner.claimAllRedeemable(noon + 11 * MINUTE, UTC).learningMs());
        learner.hiddenCards.remove("apps");
        equal(3 * MINUTE, learner.claimAllRedeemable(noon + 11 * MINUTE, UTC).learningMs());
        equal(3 * MINUTE, learner.creditMs);
        equal(20_000L, learner.pendingLearningMs);
        equal(0L, learner.claimAllRedeemable(noon + 11 * MINUTE, UTC).totalMs());
    }

    private static void checkScopedRules(long noon) {
        var state = new FocusState();
        state.globalAllowlist.add(VIDEO);
        state.putRule(VIDEO, new FocusState.Rule("Video", LIMITED));
        equal(false, state.globalAllowlist.contains(VIDEO));
        equal(true, state.setGlobalAllowlist(java.util.List.of("test.util", VIDEO), noon));
        equal(java.util.Set.of("test.util"), state.globalAllowlist);

        // Even if a limited package is forced into globalAllowlist, it must remain restricted and charged.
        state.globalAllowlist.add(VIDEO);
        state.creditMs = 0L;
        equal(BUDGET, state.restriction(VIDEO, noon, UTC));
        state.creditMs = 10 * MINUTE;
        equal(NONE, state.restriction(VIDEO, noon, UTC));
        state.addUsage(VIDEO, noon, noon + MINUTE, UTC);
        equal(MINUTE, state.day(FocusState.date(noon, UTC)).spentMs);
        equal(9 * MINUTE, state.creditMs);

        state.startOffline(noon);
        equal(FOCUS, state.restriction(VIDEO, noon + MINUTE, UTC));
        equal(NONE, state.restriction("test.util", noon + MINUTE, UTC));
        state.stopOffline(noon + 2 * MINUTE, UTC);

        state.start(25, 0, 1, noon);
        equal(FOCUS, state.restriction(VIDEO, noon + MINUTE, UTC));
        equal(NONE, state.restriction("test.util", noon + MINUTE, UTC));
        state.cancel();

        equal(true, state.startSober("test.free", "Free", 5, noon, UTC));
        equal(SOBER, state.restriction(VIDEO, noon + MINUTE, UTC));
        equal(SOBER, state.restriction("test.util", noon + MINUTE, UTC));
        state.stopSober(noon + 2 * MINUTE, UTC);

        long night = at("2026-11-22T23:30:00Z");
        long reset = at("2026-11-23T04:00:00Z");
        state.enableBedtime(noon, UTC);
        state.layFlatCards = 1;
        state.creditMs = 60 * MINUTE;
        state.vaultMs = 5 * MINUTE;
        equal(true, state.activateLayFlatMode(noon, UTC));
        equal(BEDTIME, state.restriction("test.other", night, UTC));
        equal(BEDTIME, state.restriction(VIDEO, night, UTC));
        equal(NONE, state.restriction("test.util", night, UTC));
        equal(false, state.spendTime(6 * MINUTE, "CONFIG", "test", "", night, UTC));
        equal(true, state.spendTime(2 * MINUTE, "CONFIG", "test", "", night, UTC));
        equal(60 * MINUTE, state.creditMs);
        equal(3 * MINUTE, state.vaultMs);
        equal(true, state.exitActiveSleepLock(night, UTC));
        equal(3 * MINUTE, state.vaultMs);
        equal(false, state.isSleepLocked(reset - 1, UTC));
        equal(true, state.isSleepLocked(reset, UTC));

        // Gemini launcher stub alias -> Google app runtime host
        var gemini = new FocusState();
        gemini.putRule(FocusState.PKG_GEMINI, new FocusState.Rule("Gemini", LEARNING));
        equal(FocusState.PKG_GEMINI, gemini.trackedRulePackageMap().get(FocusState.PKG_GOOGLE_APP));
        gemini.startOffline(noon);
        equal(NONE, gemini.restriction(FocusState.PKG_GEMINI, noon + MINUTE, UTC));
        equal(NONE, gemini.restriction(FocusState.PKG_GOOGLE_APP, noon + MINUTE, UTC));
        gemini.stopOffline(noon + 2 * MINUTE, UTC);
        gemini.start(25, 0, 1, noon);
        equal(NONE, gemini.restriction(FocusState.PKG_GEMINI, noon + MINUTE, UTC));
        equal(NONE, gemini.restriction(FocusState.PKG_GOOGLE_APP, noon + MINUTE, UTC));
        gemini.cancel();
        String geminiDate = FocusState.date(noon, UTC);
        gemini.addUsage(FocusState.PKG_GOOGLE_APP, noon, noon + 3 * MINUTE, UTC);
        equal(3 * MINUTE, gemini.day(geminiDate).learningMs);
        equal(MINUTE, gemini.pendingLearningMs);
        equal(3 * MINUTE, gemini.used(FocusState.PKG_GEMINI, geminiDate));
        gemini.syncUsageTotal(FocusState.PKG_GOOGLE_APP, 5 * MINUTE, noon + 5 * MINUTE, UTC);
        equal(5 * MINUTE, gemini.used(FocusState.PKG_GEMINI, geminiDate));

        // Explicit rule on Google app takes precedence over Gemini alias
        gemini.putRule(FocusState.PKG_GOOGLE_APP, new FocusState.Rule("Google", LIMITED));
        equal(FocusState.PKG_GOOGLE_APP, gemini.trackedRulePackageMap().get(FocusState.PKG_GOOGLE_APP));
        gemini.creditMs = 0L;
        equal(BUDGET, gemini.restriction(FocusState.PKG_GOOGLE_APP, noon, UTC));
        gemini.startOffline(noon);
        equal(FOCUS, gemini.restriction(FocusState.PKG_GOOGLE_APP, noon + MINUTE, UTC));
        equal(NONE, gemini.restriction(FocusState.PKG_GEMINI, noon + MINUTE, UTC));
        gemini.stopOffline(noon + 2 * MINUTE, UTC);

        // Purpose mode, global allowlist, limited bypass guard, and abstinence link for Gemini alias
        var geminiSober = new FocusState();
        equal(true, geminiSober.startSober(FocusState.PKG_GEMINI, "Gemini", 5, noon, UTC));
        equal(true, geminiSober.isSoberAllowed(FocusState.PKG_GOOGLE_APP));
        equal(NONE, geminiSober.restriction(FocusState.PKG_GOOGLE_APP, noon + MINUTE, UTC));
        geminiSober.stopSober(noon + 2 * MINUTE, UTC);

        var geminiAllow = new FocusState();
        geminiAllow.globalAllowlist.add(FocusState.PKG_GEMINI);
        equal(true, geminiAllow.isGlobalAllowlisted(FocusState.PKG_GOOGLE_APP));
        geminiAllow.startOffline(noon);
        equal(NONE, geminiAllow.restriction(FocusState.PKG_GOOGLE_APP, noon + MINUTE, UTC));
        geminiAllow.stopOffline(noon + 2 * MINUTE, UTC);

        var geminiLimited = new FocusState();
        geminiLimited.putRule(FocusState.PKG_GEMINI, new FocusState.Rule("Gemini", LIMITED));
        geminiLimited.globalAllowlist.add(FocusState.PKG_GOOGLE_APP);
        geminiLimited.creditMs = 0L;
        equal(BUDGET, geminiLimited.restriction(FocusState.PKG_GOOGLE_APP, noon, UTC));
        geminiLimited.startOffline(noon);
        equal(FOCUS, geminiLimited.restriction(FocusState.PKG_GOOGLE_APP, noon + MINUTE, UTC));
        geminiLimited.stopOffline(noon + 2 * MINUTE, UTC);

        var geminiAbs = new FocusState();
        geminiAbs.addAbstinenceTracked("ab-gem", "戒 AI 闲聊", noon, 24, 15, "", 0.0, 0,
                java.util.List.of(FocusState.PKG_GEMINI), noon);
        equal(ABSTINENCE, geminiAbs.restriction(FocusState.PKG_GOOGLE_APP, noon, UTC));

        var planned = new FocusState();
        LocalDate today = FocusState.logicDate(reset - 1, UTC);
        equal(false, planned.scheduleTodo("t1", "Today", 5, today, reset - 1, UTC));
        equal(true, planned.scheduleTodo("t2", "Tomorrow", 5, today.plusDays(1), reset - 1, UTC));
        planned.toggleTodo("t2", today);
        equal(false, planned.todos.get("t2").done);
        planned.toggleTodo("t2", FocusState.logicDate(reset, UTC));
        equal(true, planned.todos.get("t2").done);

        planned.addAbstinenceTrackedMinutes("g", "Book", noon, 95, 15, "", 0, 0,
                java.util.List.of(), noon, "一本书");
        equal(false, planned.canClaimAbstinence(planned.abstinences.get("g"), noon + 94 * MINUTE));
        equal(0L, planned.claimAbstinence("g", noon + 95 * MINUTE, UTC));
        equal(true, planned.claimCustomAbstinenceReward("g", noon + 95 * MINUTE, UTC));
        equal(false, planned.claimCustomAbstinenceReward("g", noon + 96 * MINUTE, UTC));
        equal(0L, planned.creditMs);
    }

    private static void checkFreshInstallAndOnboarding(long noon) {
        FocusState fresh = new FocusState();
        fresh.applyFreshInstallDefaults(noon, UTC);
        equal(FocusState.RateMode.EASY, fresh.rateMode);
        equal(FocusState.RateMode.EASY, fresh.previousMode);
        equal(50, fresh.learningPercent);
        equal(50, fresh.focusPercent);
        equal(50, fresh.offlinePercent);
        equal(60L * MINUTE, fresh.creditMs);
        equal(1, fresh.layFlatCards);
        equal("2026-11-22", fresh.lastResetDate);
        equal(FocusState.PALETTE_SAGE, fresh.colorTheme);
        equal(true, fresh.isShopItemOwned(ShopCatalog.SAGE_APP_THEME));
        equal(true, fresh.isShopItemOwned(ShopCatalog.DEFAULT_APP_THEME));

        equal(true, fresh.hiddenCards.contains("sleep"));
        equal(true, fresh.hiddenCards.contains("wake"));
        equal(true, fresh.hiddenCards.contains(AreaCheckIn.CARD_KEY));
        equal(true, fresh.hiddenCards.contains("todos"));
        equal(true, fresh.hiddenCards.contains("steps"));
        equal(false, fresh.hiddenCards.contains("apps"));
        equal(false, fresh.hiddenCards.contains("timer"));
        equal(false, fresh.hiddenCards.contains("habits"));

        equal(0, fresh.completedGuides.size());
        equal(false, fresh.isGuideCompleted(FocusState.GUIDE_DISCLAIMER));
        equal(false, fresh.isGuideCompleted(FocusState.GUIDE_HOME));
        fresh.markGuideCompleted(FocusState.GUIDE_HOME);
        equal(true, fresh.isGuideCompleted(FocusState.GUIDE_HOME));
        fresh.markAllGuidesCompleted();
        equal(true, fresh.isGuideCompleted(FocusState.GUIDE_DISCLAIMER));
        equal(FocusState.ALL_GUIDE_KEYS.size(), fresh.completedGuides.size());
        fresh.resetAllGuides();
        equal(0, fresh.completedGuides.size());

        // Same-day reset check preserves initial 40m credit; crossing 04:00 resets it as normal
        equal(false, fresh.syncResetDay(noon + 60_000L, UTC));
        equal(60L * MINUTE, fresh.creditMs);
        equal(1, fresh.layFlatCards);
        equal(true, fresh.syncResetDay(at("2026-11-23T04:05:00Z"), UTC));
        equal(0L, fresh.creditMs);
    }

    private static long at(String instant) {
        return Instant.parse(instant).toEpochMilli();
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
