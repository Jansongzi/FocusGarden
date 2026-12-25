package com.focusgarden.app;

import java.time.ZoneId;

final class FocusBackupRestore {
    private FocusBackupRestore() {}

    static boolean rollsBackRewards(FocusState current, FocusState restored, long capturedAt,
                                    long lastRestoredCapture) {
        if (capturedAt < lastRestoredCapture) return true;
        for (var entry : current.days.entrySet()) {
            var local = entry.getValue();
            var saved = restored.days.get(entry.getKey());
            if (local.rest.claimed > (saved == null ? 0 : saved.rest.claimed)) return true;
            if (local.signedIn && (saved == null || !saved.signedIn)) return true;
            if (local.earnedMs > (saved == null ? 0L : saved.earnedMs)
                    || local.spentMs > (saved == null ? 0L : saved.spentMs)) return true;
            // Comparing receipts also covers rewards that are not limited to one claim per day.
            for (var event : local.events) {
                if (event.timeMs() < capturedAt || event.deltaMs() == 0
                        || "INFO".equals(event.type()) || "RESET".equals(event.type())) continue;
                if (saved == null || !saved.events.contains(event)) return true;
            }
        }
        for (var entry : current.areaCheckIn.rewardEntries().entrySet()) {
            var day = entry.getKey();
            if (current.areaCheckIn.countOn(day, AreaCheckIn.Reward.CLAIMED)
                    > restored.areaCheckIn.countOn(day, AreaCheckIn.Reward.CLAIMED)) return true;
            if (current.areaCheckIn.countOn(day, AreaCheckIn.Reward.FROZEN)
                    > restored.areaCheckIn.countOn(day, AreaCheckIn.Reward.FROZEN)) return true;
        }
        for (var plan : current.earlyWake.all()) {
            if (!plan.claimed) continue;
            var saved = restored.earlyWake.on(plan.day);
            if (saved == null || !saved.claimed) return true;
        }
        return !restored.earlySleepDays.containsAll(current.earlySleepDays);
    }

    static boolean canRestore(FocusState current, FocusState restored, long capturedAt,
                              long lastRestoredCapture, long now) {
        return !current.isRuleLockActive(now)
                && !rollsBackRewards(current, restored, capturedAt, lastRestoredCapture);
    }

    static void prepare(FocusState state, long now, ZoneId zone) {
        state.ruleLock.expireIfNeeded(now);
        state.phaseEnd = 0L;
        state.phaseRewardCursor = 0L;
        state.phaseDuration = 0L;
        state.phaseEligibleMs = 0L;
        state.pausedRemaining = 0L;
        state.roundsLeft = 0;
        state.inBreak = false;
        state.offlineStartMs = 0L;
        state.offlineSessionStarted = 0L;
        state.offlineSessionPaused = false;
        state.offlineAccumulatedMs = 0L;
        state.offlineEligibleAccumulatedMs = 0L;
        state.soberSessionStarted = 0L;
        state.soberStarted = 0L;
        state.soberUntil = 0L;
        state.soberPausedMs = 0L;
        state.soberVaultPaid = 0L;
        state.soberPaidOn = "";
        int[] normSleep = FocusState.normalizeSleepSchedule(state.sleepStart, state.sleepEnd);
        state.sleepStart = normSleep[0];
        state.sleepEnd = normSleep[1];
        state.earlySleepRewardMinutes = Math.max(FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES,
                Math.min(FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES, state.earlySleepRewardMinutes));
        state.earlySleepPendingRewardMinutes = state.earlySleepPendingRewardMinutes <= 0 ? 0
                : Math.max(FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES,
                        Math.min(FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES, state.earlySleepPendingRewardMinutes));
        state.todoDailyCapMinutes = FocusState.clampDailyCap(state.todoDailyCapMinutes, FocusState.MAX_TODO_DAILY_CAP_MINUTES);
        state.habitDailyCapMinutes = FocusState.clampDailyCap(state.habitDailyCapMinutes, FocusState.MAX_DAILY_CAP_MINUTES);
        state.stepDailyCapMinutes = FocusState.clampDailyCap(state.stepDailyCapMinutes, FocusState.MAX_DAILY_CAP_MINUTES);
        state.stepsPerReward = FocusState.normalizeStepsPerReward(state.stepsPerReward);
        state.stepRewardMinutes = FocusState.normalizeStepRewardMinutes(state.stepRewardMinutes);
        for (FocusState.Abstinence abs : state.abstinences.values()) {
            abs.rewardMinutes = Math.max(5, Math.min(FocusState.MAX_ABSTINENCE_UI_REWARD_MINUTES, abs.rewardMinutes));
        }
        for (FocusState.Todo todo : state.todos.values()) {
            todo.rewardMinutes = Math.max(0, Math.min(FocusState.TODO_REWARD_MINUTES, todo.rewardMinutes));
        }
        if (!state.isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) {
            state.bedtime = false;
            state.sleepTargetEndMs = 0L;
            state.sleepLockBypassEndMs = 0L;
            state.bedtimeSuspendedOn = "";
        }
        state.stepBaselineDate = "";
        state.stepLastCounter = -1f;
        state.stepBoot = -1;
        state.stepLastTimestamp = 0L;
        state.stepLastWallMs = 0L;
        for (var plan : state.earlyWake.all()) {
            plan.stepBoot = -1;
            plan.stepTimestamp = 0;
            plan.stepCounter = -1f;
        }
        state.syncResetDay(now, zone);
    }
}
