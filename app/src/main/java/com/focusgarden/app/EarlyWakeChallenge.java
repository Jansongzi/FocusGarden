package com.focusgarden.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class EarlyWakeChallenge {
    static final int MIN_TARGET_MINUTE = 5 * 60;
    static final int MAX_TARGET_MINUTE = 8 * 60 + 30;
    static final int DEFAULT_MARGIN = 10;
    static final int REWARD_MINUTES = 15;
    static final int GOAL_STEPS = 40;
    static final long TASK_DURATION = 15 * FocusState.MINUTE;

    enum Task {
        WALK("走满 40 步"), SCAN("扫码挑战");

        final String label;

        Task(String label) {
            this.label = label;
        }
    }

    enum Status { WAITING, OPEN, MISSED, WORKING, EXPIRED, READY, CLAIMED, COMPLETED }

    static final class FixedRule {
        final int targetMinute;
        final Task task;
        final String qrDigest;
        final LocalDate effectiveFrom;
        final ZoneId zone;

        FixedRule(int targetMinute, Task task, String qrDigest, LocalDate effectiveFrom, ZoneId zone) {
            this.targetMinute = targetMinute;
            this.task = task;
            this.qrDigest = qrDigest == null ? "" : qrDigest;
            this.effectiveFrom = effectiveFrom;
            this.zone = zone;
        }

        boolean appliesTo(LocalDate day) {
            return day != null && effectiveFrom != null && !day.isBefore(effectiveFrom);
        }

        Plan planFor(LocalDate day) {
            return new Plan(day, zone, targetMinute, DEFAULT_MARGIN, task, qrDigest);
        }
    }

    static final class Plan {
        final LocalDate day;
        final ZoneId zone;
        final int targetMinute;
        final int marginMinutes;
        final Task task;
        final String qrDigest;
        final long opensAt;
        final long closesAt;
        final long claimUntil;
        long checkedInAt;
        long completedAt;
        boolean frozen;
        boolean claimed;
        boolean openingReminderSent;
        int steps;
        int stepBoot = -1;
        long stepTimestamp;
        float stepCounter = -1;

        Plan(LocalDate day, ZoneId zone, int targetMinute, int marginMinutes, Task task, String qrDigest) {
            this.day = day;
            this.zone = zone;
            this.targetMinute = targetMinute;
            this.marginMinutes = marginMinutes;
            this.task = task;
            this.qrDigest = qrDigest;
            long target = day.atTime(targetMinute / 60, targetMinute % 60).atZone(zone).toInstant().toEpochMilli();
            long midnight = day.atStartOfDay(zone).toInstant().toEpochMilli();
            long nextMidnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            long margin = marginMinutes * FocusState.MINUTE;
            opensAt = Math.max(midnight, target - margin);
            closesAt = Math.min(nextMidnight - 1, target + margin);
            claimUntil = FocusState.logicDayStartMs(day.plusDays(1), zone);
        }

        long deadline() {
            return checkedInAt + TASK_DURATION;
        }

        Status status(long now) {
            if (claimed) return Status.CLAIMED;
            if (completedAt != 0) return frozen || now >= claimUntil ? Status.COMPLETED : Status.READY;
            if (checkedInAt != 0) return now < checkedInAt || now > deadline() ? Status.EXPIRED : Status.WORKING;
            if (now < opensAt) return Status.WAITING;
            return now <= closesAt ? Status.OPEN : Status.MISSED;
        }

        boolean checkIn(long now) {
            if (status(now) != Status.OPEN) return false;
            checkedInAt = now;
            return true;
        }

        boolean scan(String digest, long now, boolean layFlat) {
            return task == Task.SCAN && qrDigest.equals(digest) && complete(now, layFlat);
        }

        boolean recordSteps(long now, long sampledAt, int boot, long timestamp, float counter, boolean layFlat) {
            if (task != Task.WALK || status(now) != Status.WORKING || sampledAt < checkedInAt
                    || sampledAt > now || !Float.isFinite(counter)) return false;
            if (stepBoot != boot) {
                stepBoot = boot;
                stepTimestamp = 0L;
                stepCounter = -1;
            }
            if (timestamp <= stepTimestamp) return false;
            stepTimestamp = timestamp;
            if (counter < 0) {
                // The step detector emits one event per step.
                steps++;
            } else {
                // With only a cumulative sensor, its first post-check-in sample is a baseline.
                if (stepCounter >= 0 && counter >= stepCounter) steps += Math.min(GOAL_STEPS, (int) (counter - stepCounter));
                stepCounter = counter;
            }
            if (steps >= GOAL_STEPS) {
                steps = GOAL_STEPS;
                complete(now, layFlat);
            }
            return true;
        }

        private boolean complete(long now, boolean layFlat) {
            if (status(now) != Status.WORKING) return false;
            completedAt = now;
            frozen = layFlat;
            return true;
        }
    }

    private final Map<LocalDate, Plan> plans = new LinkedHashMap<>();
    private FixedRule fixedRule;

    FixedRule fixedRule() {
        return fixedRule;
    }

    boolean setFixedRule(int targetMinute, Task task, String qrDigest, long now, ZoneId zone) {
        String safeDigest = task == Task.SCAN ? (qrDigest == null ? "" : qrDigest) : "";
        if (!validSettings(targetMinute, DEFAULT_MARGIN, task, safeDigest)) return false;
        LocalDate effectiveFrom = date(now, zone).plusDays(1);
        fixedRule = new FixedRule(targetMinute, task, safeDigest, effectiveFrom, zone);
        return true;
    }

    void restoreFixedRule(FixedRule rule) {
        if (rule == null || rule.effectiveFrom == null || rule.zone == null) return;
        if (!validSettings(rule.targetMinute, DEFAULT_MARGIN, rule.task, rule.qrDigest)) return;
        fixedRule = rule;
    }

    boolean clearFixedRule() {
        if (fixedRule == null) return false;
        fixedRule = null;
        return true;
    }

    boolean isOverridden(LocalDate day) {
        return day != null && plans.containsKey(day);
    }

    Plan on(LocalDate day) {
        return plans.get(day);
    }

    Plan effectivePlan(LocalDate day) {
        if (day == null) return null;
        Plan explicit = plans.get(day);
        if (explicit != null) return explicit;
        return fixedRule != null && fixedRule.appliesTo(day) ? fixedRule.planFor(day) : null;
    }

    List<Plan> upcomingOverrides(LocalDate today) {
        List<Plan> list = new ArrayList<>();
        for (Plan p : plans.values()) {
            if (p.day.isAfter(today)) list.add(p);
        }
        list.sort(Comparator.comparing(p -> p.day));
        return list;
    }

    boolean ensureMaterialized(long now, ZoneId zone) {
        LocalDate today = date(now, zone);
        if (plans.containsKey(today) || fixedRule == null || !fixedRule.appliesTo(today)) return false;
        plans.put(today, fixedRule.planFor(today));
        return true;
    }

    Iterable<Plan> all() {
        return plans.values();
    }

    Plan lastBefore(LocalDate day) {
        Plan latest = null;
        for (Plan p : plans.values()) {
            if (p.day.isBefore(day) && (latest == null || p.day.isAfter(latest.day))) latest = p;
        }
        return latest;
    }

    static LocalDate date(long now, ZoneId zone) {
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
    }

    Plan forAction(long now, ZoneId zone) {
        ensureMaterialized(now, zone);
        LocalDate today = date(now, zone);
        Plan previous = on(today.minusDays(1));
        if (previous != null && previous.status(now) == Status.WORKING) return previous;
        Plan current = on(today);
        if (current == null && previous != null && previous.status(now) == Status.READY) return previous;
        return current;
    }

    Plan workingTask(long now, ZoneId zone, Task task) {
        ensureMaterialized(now, zone);
        LocalDate today = date(now, zone);
        Plan previous = on(today.minusDays(1));
        if (previous != null && previous.task == task && previous.status(now) == Status.WORKING) return previous;
        Plan current = on(today);
        return current != null && current.task == task && current.status(now) == Status.WORKING ? current : null;
    }

    long nextAlarmAt(long now, ZoneId zone) {
        ensureMaterialized(now, zone);
        LocalDate today = date(now, zone);
        long next = Long.MAX_VALUE;
        for (int offset = -1; offset <= 1; offset++) {
            LocalDate d = today.plusDays(offset);
            Plan p = offset <= 0 ? on(d) : effectivePlan(d);
            if (p == null) continue;
            if (!p.openingReminderSent && p.status(now) == Status.WAITING) {
                next = Math.min(next, p.opensAt);
            }
            if (p.status(now) == Status.WORKING && p.task == Task.WALK) {
                next = Math.min(next, p.deadline() + 1);
            }
        }
        return next;
    }

    boolean setDayPlan(LocalDate day, int targetMinute, Task task, String qrDigest, long now, ZoneId zone) {
        String safeDigest = task == Task.SCAN ? (qrDigest == null ? "" : qrDigest) : "";
        if (day == null || !day.isAfter(date(now, zone))
                || !validSettings(targetMinute, DEFAULT_MARGIN, task, safeDigest)) return false;
        plans.put(day, new Plan(day, zone, targetMinute, DEFAULT_MARGIN, task, safeDigest));
        return true;
    }

    boolean clearDayPlan(LocalDate day, long now, ZoneId zone) {
        if (day == null || !day.isAfter(date(now, zone))) return false;
        return plans.remove(day) != null;
    }

    boolean lockPlan(LocalDate day, int targetMinute, int marginMinutes, Task task, String qrDigest,
                     long now, ZoneId zone) {
        if (!day.equals(date(now, zone).plusDays(1)) || on(day) != null
                || !validSettings(targetMinute, marginMinutes, task, qrDigest)) return false;
        restore(new Plan(day, zone, targetMinute, marginMinutes, task, qrDigest));
        return true;
    }

    void restore(Plan plan) {
        plans.putIfAbsent(plan.day, plan);
    }

    static boolean isValidTargetMinute(int targetMinute) {
        return targetMinute >= MIN_TARGET_MINUTE && targetMinute <= MAX_TARGET_MINUTE;
    }

    static int clampTargetMinute(int targetMinute) {
        return Math.max(MIN_TARGET_MINUTE, Math.min(MAX_TARGET_MINUTE, targetMinute));
    }

    static String targetRangeLabel() {
        return "05:00–08:30";
    }

    static boolean validLegacySettings(int targetMinute, int margin, Task task, String digest) {
        return targetMinute >= 0 && targetMinute < 24 * 60 && margin == DEFAULT_MARGIN
                && task != null && (task != Task.SCAN || (digest != null && digest.matches("[0-9a-f]{64}")));
    }

    static boolean validSettings(int targetMinute, int margin, Task task, String digest) {
        return isValidTargetMinute(targetMinute) && margin == DEFAULT_MARGIN
                && task != null && (task != Task.SCAN || (digest != null && digest.matches("[0-9a-f]{64}")));
    }

    static boolean isLegacyMargin(int margin) {
        return switch (margin) {
            case 5, 10, 15, 20, 30 -> true;
            default -> false;
        };
    }

    static int rewardMinutes(int margin) {
        return margin == DEFAULT_MARGIN ? REWARD_MINUTES : 0;
    }

    static String digest(String payload) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                hex.append(Character.forDigit((value >>> 4) & 15, 16));
                hex.append(Character.forDigit(value & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
