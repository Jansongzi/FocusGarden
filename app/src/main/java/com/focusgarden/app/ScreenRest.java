package com.focusgarden.app;

import java.time.Instant;
import java.time.ZoneId;
import org.json.JSONObject;
import org.json.JSONException;

import static com.focusgarden.app.FocusState.MINUTE;

/** Persistent completed progress, with a separate, deliberately volatile screen session. */
final class ScreenRest {
    static final String KEY = "screen_rest";
    static final int MAX_CAP = 25;
    static final int[] RATIOS = {10, 15, 20, 30};
    static final int[] CAPS = {5, 10, 15, 20, 25};
    // 60 is divisible by every ratio. A rate change preserves the fraction already earned.
    static final long UNIT = 60 * MINUTE;
    boolean enabled = true;
    int ratio = 15, cap = MAX_CAP;

    static final class Daily {
        long ticks, effective, start, end, lastEffective;
        int claimed, lastGain;
        boolean expired;
        void expire() {
            expired = true;
            ticks -= ticks % UNIT;
        }
        int earned() { return (int)(ticks / UNIT); }
        long pending() { return expired ? 0 : Math.max(0, earned() - claimed) * MINUTE; }
        JSONObject save() throws JSONException {
            return new JSONObject().put("expired", expired).put("ticks", ticks).put("effective", effective).put("claimed", claimed)
                    .put("start", start).put("end", end).put("last", lastEffective).put("gain", lastGain);
        }
        void load(JSONObject data) {
            if (data == null) return;
            expired = data.optBoolean("expired");
            ticks = Math.min(30 * UNIT, Math.max(0, data.optLong("ticks")));
            effective = Math.min(24 * 60 * MINUTE, Math.max(0, data.optLong("effective")));
            claimed = Math.min(earned(), Math.max(0, data.optInt("claimed")));
            start = data.optLong("start");
            end = data.optLong("end");
            lastEffective = data.optLong("last");
            lastGain = data.optInt("gain");
        }
    }

    record Config(boolean enabled, int ratio, int cap) {
        boolean raises(Config old) {
            return enabled && !old.enabled || ratio < old.ratio || cap > old.cap;
        }
        boolean valid() { return allowed(RATIOS, ratio) && allowed(CAPS, cap); }
    }
    static boolean allowed(int[] choices, int n) {
        for (int choice : choices) if (choice == n) return true;
        return false;
    }
    Config config() { return new Config(enabled, ratio, cap); }
    void apply(Config c) {
        if (!c.valid()) throw new IllegalArgumentException();
        enabled = c.enabled; ratio = c.ratio; cap = c.cap;
    }
    JSONObject save() throws JSONException {
        return new JSONObject().put("enabled", enabled).put("ratio", ratio).put("cap", cap);
    }
    void load(JSONObject data) {
        if (data == null) return;
        int loadedCap = data.optInt("cap", MAX_CAP);
        if (loadedCap > MAX_CAP) loadedCap = MAX_CAP;
        Config c = new Config(data.optBoolean("enabled", true), data.optInt("ratio", 15), loadedCap);
        if (c.valid()) apply(c);
    }

    static boolean inWindow(FocusState s, long now, ZoneId zone) {
        var local = Instant.ofEpochMilli(now).atZone(zone);
        int m = local.getHour() * 60 + local.getMinute();
        if (m < 360 || m >= 1380 || s.isSleepLocked(now, zone)) return false;
        if (!s.bedtime || s.sleepStart == s.sleepEnd) return true;
        return !(s.sleepStart < s.sleepEnd ? m >= s.sleepStart && m < s.sleepEnd
                : m >= s.sleepStart || m < s.sleepEnd);
    }

    static boolean blocked(FocusState s, long now) {
        return !s.screenRest.enabled || s.isLayFlat() || s.offlineActive() || s.paused()
                || s.soberActive(now) || s.soberPausedMs > 0;
    }

    // Lives only as long as the connected guard. No timer, wake lock or estimate after a restart.
    static final class Session {
        private static final long GRACE = 15_000L;
        private FocusState owner;
        private ZoneId zone;
        private long startWall, startElapsed, from, until, litAt = -1, gaps;
        private boolean requireFreshUnlock;
        private Config config;

        void discard() {
            owner = null;
            litAt = -1;
            requireFreshUnlock = false;
        }
        private boolean valid(FocusState s, long wall, long elapsed, ZoneId z) {
            return owner == s && zone.equals(z) && config.equals(s.screenRest.config())
                    && elapsed >= startElapsed && Math.abs((wall - startWall) - (elapsed - startElapsed)) <= 2000;
        }
        void off(FocusState s, long wall, long elapsed, ZoneId z) {
            if (owner != null) {
                if (!valid(s, wall, elapsed, z)) {
                    discard();
                    requireFreshUnlock = true;
                    return;
                }
                if (litAt < 0) return;
                long gap = elapsed - litAt;
                if (gap >= 0 && gap <= GRACE && gaps + gap <= MINUTE && elapsed < until) {
                    gaps += Math.max(0, elapsed - Math.max(litAt, from));
                    litAt = -1;
                    return;
                }
                finish(s, wall, elapsed, z);
            }
            if (requireFreshUnlock || blocked(s, wall) || !inWindow(s, wall, z)) {
                requireFreshUnlock = true;
                return;
            }
            Daily day = s.day(FocusState.date(wall, z)).rest;
            if (day.expired || day.earned() >= s.screenRest.cap) return;
            long begin = wall;
            if (s.phaseEnd > 0) {
                long extra = Math.max(0, s.roundsLeft - 1) * (long)(s.workMinutes + s.restMinutes) * MINUTE;
                begin = Math.max(wall, s.phaseEnd + extra + (s.inBreak ? s.workMinutes * MINUTE : 0));
            }
            var date = Instant.ofEpochMilli(wall).atZone(z).toLocalDate();
            long cutoff = date.atTime(23, 0).atZone(z).toInstant().toEpochMilli();
            if (s.bedtime && s.sleepStart != s.sleepEnd && s.sleepStart >= 0 && s.sleepStart < 1440) {
                long sleep = date.atTime(s.sleepStart / 60, s.sleepStart % 60).atZone(z).toInstant().toEpochMilli();
                if (sleep > wall) cutoff = Math.min(cutoff, sleep);
            }
            if (begin >= cutoff) return;
            owner = s;
            config = s.screenRest.config();
            zone = z;
            startWall = wall;
            startElapsed = elapsed;
            from = elapsed + begin - wall;
            until = elapsed + cutoff - wall;
            litAt = -1;
            gaps = 0;
        }

        void light(FocusState s, long wall, long elapsed, ZoneId z, boolean unlocked) {
            if (owner != null) {
                if (litAt < 0) litAt = elapsed;
                if (unlocked || elapsed >= until || elapsed - litAt > GRACE || gaps + elapsed - litAt > MINUTE)
                    finish(s, wall, elapsed, z);
            }
            if (unlocked) {
                requireFreshUnlock = false;
            }
        }

        private void finish(FocusState s, long wall, long elapsed, ZoneId z) {
            boolean accepted = valid(s, wall, elapsed, z);
            owner = null;
            long end = Math.min(until, litAt);
            litAt = -1;
            if (end == until) requireFreshUnlock = true;
            long valid = end - from - gaps;
            if (!accepted || valid < 5 * MINUTE || blocked(s, wall)) return;
            long start = startWall + from - startElapsed;
            var d = s.day(FocusState.date(start, z)).rest;
            long scale = 60 / config.ratio;
            long room = (config.cap * UNIT - d.ticks) / scale;
            long used = Math.min(valid, room);
            if (used <= 0) return;
            int before = d.earned();
            d.ticks += used * scale;
            d.effective += used;
            d.start = start;
            d.end = startWall + end - startElapsed;
            d.lastEffective = used;
            d.lastGain = d.earned() - before;
            boolean sameDay = FocusState.date(start, z).equals(FocusState.date(wall, z));
            if (!sameDay) d.expire();
            if (d.lastGain > 0) {
                String date = FocusState.date(start, z);
                s.logEvent(date, d.end - 1, "SCREEN_REST", "息屏奖励 · 累计进度",
                        "实际息屏 " + FocusState.timeLabel(valid) + " · 有效 " + FocusState.timeLabel(used)
                        + "\n比例 " + config.ratio + ":1 · 新增 " + d.lastGain + " 分钟待兑换"
                        + "\n剩余进度 " + (d.ticks % UNIT * 100 / UNIT) + "%", 0);
            }
        }
    }
}
