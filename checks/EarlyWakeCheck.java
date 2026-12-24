package com.focusgarden.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static com.focusgarden.app.FocusState.MINUTE;

final class EarlyWakeCheck {
    private static final ZoneId UTC = ZoneId.of("UTC");

    public static void main(String[] args) {
        checkEarlyWake();
        checkFixedScheduleAndOverrides();
        System.out.println("PASS: early wake plan lock, ±10m/15m rules, 05:00–08:30 fixed & overrides, two tasks, sleep linkage and reward deduplication");
    }

    private static void checkEarlyWake() {
        LocalDate day = LocalDate.parse("2026-11-23");
        long evening = at("2026-11-22T21:00:00Z");
        long open = at("2026-11-23T06:50:00Z");
        long close = at("2026-11-23T07:10:00Z");
        int target = 7 * 60;
        var state = new FocusState();
        var challenge = state.earlyWake;
        var walkTask = EarlyWakeChallenge.Task.WALK;
        equal(false, challenge.lockPlan(day.minusDays(1), target, 10, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day.plusDays(1), target, 10, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day, target, 12, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day, target, 5, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day, target, 15, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day, target, 20, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day, target, 30, walkTask, "", evening, UTC));
        equal(true, challenge.lockPlan(day, target, 10, walkTask, "", evening, UTC));
        equal(false, challenge.lockPlan(day, target + 30, 10, walkTask, "", evening + MINUTE, UTC));
        equal(false, challenge.lockPlan(day, target + 30, 10, walkTask, "", open, UTC));
        equal(false, challenge.lockPlan(day, target, 10, walkTask, "", at("2026-11-23T00:10:00Z"), UTC));
        var plan = challenge.on(day);
        equal(target, plan.targetMinute);
        equal(open, plan.opensAt);
        equal(close, plan.closesAt);
        equal(open, challenge.nextAlarmAt(evening, UTC));
        equal(false, plan.checkIn(open - 1));
        equal(EarlyWakeChallenge.Status.MISSED, plan.status(close + 1));
        equal(false, plan.checkIn(close + 1));
        equal(2, EarlyWakeChallenge.Task.values().length);

        // A late valid check-in has its own task deadline.
        equal(true, plan.checkIn(close));
        equal(false, plan.checkIn(close));
        equal(close + 15 * MINUTE + 1, challenge.nextAlarmAt(close, UTC));
        equal(0L, state.claimEarlyWake(close, UTC));
        for (int i = 1; i <= 40; i++) {
            equal(true, plan.recordSteps(close + i, close + i, 1, i, -1, false));
        }
        equal(15 * MINUTE, state.redeemSummary(close + 40, UTC).wakeMs());
        equal(15 * MINUTE, state.claimAllRedeemable(close + 40, UTC).wakeMs());
        equal(0L, state.claimEarlyWake(close + 40, UTC));
        equal(0L, state.claimAllRedeemable(close + MINUTE, UTC).wakeMs());
        equal(15 * MINUTE, state.creditMs);

        var timeout = new FocusState();
        equal(true, timeout.earlyWake.lockPlan(day, target, 10, walkTask, "", evening, UTC));
        var missedTask = timeout.earlyWake.on(day);
        equal(true, missedTask.checkIn(open));
        equal(EarlyWakeChallenge.Status.EXPIRED, missedTask.status(open + 15 * MINUTE + 1));
        equal(false, missedTask.recordSteps(open + 15 * MINUTE + 1, open + 15 * MINUTE + 1, 1, 1, -1, false));
        equal(0L, timeout.claimEarlyWake(open + 20 * MINUTE, UTC));

        var walk = new FocusState();
        equal(true, walk.earlyWake.lockPlan(day, target, 10, EarlyWakeChallenge.Task.WALK, "", evening, UTC));
        var walking = walk.earlyWake.on(day);
        long checked = walking.opensAt;
        equal(true, walking.checkIn(checked));
        equal(false, walking.recordSteps(checked + 1, checked - 1, 3, 12, 500, false));
        equal(true, walking.recordSteps(checked + 2, checked + 2, 3, 13, 510, false));
        equal(0, walking.steps);
        equal(true, walking.recordSteps(checked + 3, checked + 3, 3, 14, 548, false));
        equal(false, walking.recordSteps(checked + 3, checked + 3, 3, 14, 548, false));
        equal(38, walking.steps);
        // The first counter sample after reboot is a new baseline.
        equal(true, walking.recordSteps(checked + 4, checked + 4, 4, 1, 120, false));
        equal(38, walking.steps);
        equal(true, walking.recordSteps(checked + 5, checked + 5, 4, 2, 122, false));
        equal(40, walking.steps);
        equal(15 * MINUTE, walk.claimEarlyWake(checked + 5, UTC));
        equal(0L, walk.claimAllRedeemable(checked + 5, UTC).wakeMs());

        var detector = new FocusState();
        equal(true, detector.earlyWake.lockPlan(day, target, 10, EarlyWakeChallenge.Task.WALK, "", evening, UTC));
        var detected = detector.earlyWake.on(day);
        equal(true, detected.checkIn(open));
        for (int i = 1; i <= 40; i++) {
            equal(true, detected.recordSteps(open + i, open + i, 1, i, -1, false));
        }
        equal(15 * MINUTE, detector.pendingEarlyWakeMs(open + 40, UTC));

        var linked = new FocusState();
        var scan = EarlyWakeChallenge.Task.SCAN;
        String qr = EarlyWakeChallenge.digest("bathroom");
        equal(false, linked.earlyWake.lockPlan(day, target, 10, scan, "", evening, UTC));
        equal(true, linked.earlyWake.lockPlan(day, target, 10, scan, qr, evening, UTC));
        equal(false, linked.earlyWake.lockPlan(day, target, 10, scan,
                EarlyWakeChallenge.digest("another"), evening, UTC));
        linked.enableBedtime(evening, UTC);
        var scanner = linked.earlyWake.on(day);
        equal(true, linked.isSleepLocked(open, UTC));
        equal(true, scanner.checkIn(open));
        equal(false, scanner.scan(EarlyWakeChallenge.digest("wrong"), open + MINUTE, false));
        equal(true, scanner.scan(qr, open + MINUTE, false));
        equal(true, linked.isSleepLocked(open + MINUTE, UTC));
        equal(0L, linked.claimEarlyWake(open + MINUTE, UTC));
        long unlock = at("2026-11-23T07:00:00Z");
        equal(false, linked.isSleepLocked(unlock, UTC));
        equal(true, linked.evaluateEarlySleep(unlock, UTC));
        equal(true, linked.earlySleepWakeDates.contains(day.toString()));
        var rewards = linked.claimAllRedeemable(unlock, UTC);
        equal(15 * MINUTE, rewards.sleepMs());
        equal(15 * MINUTE, rewards.wakeMs());
        equal(30 * MINUTE, linked.creditMs);

        var rollover = new FocusState();
        long reset = at("2026-11-23T04:00:00Z");
        equal(true, rollover.earlyWake.lockPlan(day, 5 * 60, 10, walkTask, "", evening, UTC));
        var early = rollover.earlyWake.on(day);
        equal(true, early.checkIn(at("2026-11-23T04:50:00Z")));
        for (int i = 1; i <= 40; i++) {
            equal(true, early.recordSteps(at("2026-11-23T04:50:00Z") + i, at("2026-11-23T04:50:00Z") + i, 1, i, -1, false));
        }
        equal(15 * MINUTE, rollover.claimEarlyWake(at("2026-11-23T04:50:00Z") + 40, UTC));
        equal(0L, rollover.claimEarlyWake(at("2026-11-23T04:52:00Z"), UTC));
        equal(15 * MINUTE, rollover.day(day.toString()).wakeEarnedMs);

        var layFlat = new FocusState();
        equal(true, layFlat.earlyWake.lockPlan(day, target, 10, walkTask, "", evening, UTC));
        var frozen = layFlat.earlyWake.on(day);
        equal(true, frozen.checkIn(open));
        for (int i = 1; i <= 40; i++) {
            equal(true, frozen.recordSteps(open + i, open + i, 1, i, -1, true));
        }
        equal(EarlyWakeChallenge.Status.COMPLETED, frozen.status(open + 40));
        equal(0L, layFlat.claimEarlyWake(open + 40, UTC));
    }

    private static void checkFixedScheduleAndOverrides() {
        var state = new FocusState();
        var challenge = state.earlyWake;
        var walk = EarlyWakeChallenge.Task.WALK;
        long nov22 = at("2026-11-22T20:00:00Z");
        LocalDate d22 = LocalDate.parse("2026-11-22");
        LocalDate d23 = LocalDate.parse("2026-11-23");
        LocalDate d24 = LocalDate.parse("2026-11-24");

        // Enforce 05:00–08:30 bounds for both fixed rule and single-day overrides.
        equal(false, challenge.setFixedRule(4 * 60 + 59, walk, "", nov22, UTC));
        equal(false, challenge.setFixedRule(8 * 60 + 31, walk, "", nov22, UTC));
        equal(false, challenge.setDayPlan(d23, 4 * 60 + 59, walk, "", nov22, UTC));
        equal(false, challenge.setDayPlan(d23, 8 * 60 + 31, walk, "", nov22, UTC));
        equal(false, challenge.setDayPlan(d22, 7 * 60, walk, "", nov22, UTC));

        // Fixed rule starts tomorrow, leaving today untouched.
        equal(true, challenge.setFixedRule(7 * 60, walk, "", nov22, UTC));
        equal(null, challenge.on(d22));
        equal(null, challenge.effectivePlan(d22));
        equal(7 * 60, challenge.effectivePlan(d23).targetMinute);
        equal(7 * 60, challenge.effectivePlan(d24).targetMinute);
        equal(at("2026-11-23T06:50:00Z"), challenge.nextAlarmAt(nov22, UTC));

        // Single-day override applies only to that future date.
        equal(true, challenge.setDayPlan(d23, 8 * 60 + 30, walk, "", nov22, UTC));
        equal(true, challenge.isOverridden(d23));
        equal(false, challenge.isOverridden(d24));
        equal(8 * 60 + 30, challenge.effectivePlan(d23).targetMinute);
        equal(7 * 60, challenge.effectivePlan(d24).targetMinute);
        equal(at("2026-11-23T08:20:00Z"), challenge.nextAlarmAt(nov22, UTC));
        equal(1, challenge.upcomingOverrides(d22).size());

        // Updating fixed rule preserves existing single-day override.
        equal(true, challenge.setFixedRule(5 * 60, walk, "", nov22, UTC));
        equal(8 * 60 + 30, challenge.effectivePlan(d23).targetMinute);
        equal(5 * 60, challenge.effectivePlan(d24).targetMinute);

        // Clearing override reverts that date back to fixed rule.
        equal(true, challenge.clearDayPlan(d23, nov22, UTC));
        equal(false, challenge.isOverridden(d23));
        equal(5 * 60, challenge.effectivePlan(d23).targetMinute);

        // Once tomorrow arrives, fixed plan materializes and today cannot be modified.
        long nov23Morning = at("2026-11-23T04:55:00Z");
        equal(true, challenge.ensureMaterialized(nov23Morning, UTC));
        equal(false, challenge.ensureMaterialized(nov23Morning, UTC));
        equal(5 * 60, challenge.on(d23).targetMinute);
        equal(false, challenge.setDayPlan(d23, 7 * 60, walk, "", nov23Morning, UTC));
        equal(false, challenge.clearDayPlan(d23, nov23Morning, UTC));
        equal(EarlyWakeChallenge.Status.OPEN, challenge.forAction(nov23Morning, UTC).status(nov23Morning));

        // Updating fixed rule on Nov 23 starts Nov 24, leaving Nov 23 intact.
        equal(true, challenge.setFixedRule(6 * 60 + 30, walk, "", nov23Morning, UTC));
        equal(5 * 60, challenge.on(d23).targetMinute);
        equal(6 * 60 + 30, challenge.effectivePlan(d24).targetMinute);

        // Clearing fixed rule leaves already-materialized today intact.
        equal(true, challenge.clearFixedRule());
        equal(5 * 60, challenge.on(d23).targetMinute);
        equal(null, challenge.effectivePlan(d24));
    }

    private static long at(String instant) {
        return Instant.parse(instant).toEpochMilli();
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
