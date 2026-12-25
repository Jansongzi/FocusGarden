package com.focusgarden.app;

import java.time.ZoneId;
import java.time.Instant;
import static com.focusgarden.app.GuardHistory.Status.*;

final class GuardHistoryCheck {
    static final ZoneId UTC = ZoneId.of("UTC");
    static final long NOON = Instant.parse("2026-01-02T12:00:00Z").toEpochMilli();
    static final long M = 60_000;
    static void require(boolean condition, String text) {
        if (!condition) throw new AssertionError(text);
    }
    static void observe(GuardHistory history, long start, int seconds, GuardHistory.Status status) {
        for (long t = start; t <= start + seconds * 1000L; t += 15000)
            history.observe(t, t, status);
    }
    public static void main(String[] args) throws Exception {
        var state = new FocusState();
        var h = state.guard;
        FocusStore.loadGuard(null, h);
        require(!h.strict && h.spans.isEmpty(), "legacy default");
        observe(h, NOON - 5*M, 120, OFF);
        require(!h.paused() && !h.interrupted(NOON-5*M,NOON), "record only");
        h.strict = true;
        observe(h, NOON, 120, DISCONNECTED);
        observe(h, NOON + 3*M, 120, UNKNOWN);
        observe(h, NOON + 6*M, 60, OFF);
        observe(h, NOON + 8*M, 30, OFF);
        require(!h.interrupted(NOON, NOON+9*M), "process gap, transient, stale connection");
        long t = NOON + 10*M;
        state.startOffline(t);
        observe(h, t, 180, OFF);
        require(h.paused(), "confirmed switch off");
        observe(h, t+3*M, 120, CONNECTED);
        require(!h.paused(), "resume");
        state.stopOffline(t+6*M,UTC);
        require(state.offlineUnredeemedMs == 4*M, "only confirmed time excluded");
        var restored = new GuardHistory();
        FocusStore.loadGuard(FocusStore.saveGuard(h), restored);
        require(restored.strict && !restored.paused() &&
                restored.summary(t,t+6*M).excluded()==2*M, "restore closed intervals only");
        require(restored.summary(t+2*M,t+5*M).interrupted()==M, "day clipping");
        long reset = Instant.parse("2026-01-03T04:00:00Z").toEpochMilli();
        var chest = new FocusState();
        chest.indulgentLockPermissions = () -> true;
        chest.guardSettingsDuringFocus = true;
        chest.guard.strict = true;
        observe(chest.guard, reset - 5*M, 120, OFF);
        chest.signIn(reset-M,UTC);
        require(chest.day(FocusState.date(reset-M,UTC)).indulgentEligibleEarnedMs == 0,"chest interrupted");
        chest.signIn(reset+M,UTC);
        require(chest.day(FocusState.date(reset+M,UTC)).indulgentEligibleEarnedMs > 0,"04:00 resumes progress");
        var timer = new FocusState();
        timer.guard.strict=true;
        timer.start(10,0,1,NOON);
        observe(timer.guard,NOON,180,OFF);
        timer.advance(NOON+10*M,UTC);
        require(timer.day(FocusState.date(NOON,UTC)).focusEarnedMs==timer.convertByMode(8*M),"countdown");
        for (boolean off : new boolean[]{true,false}) {
            var sleep = new FocusState();
            sleep.guard.strict=true;
            sleep.sleepStart=22*60;
            sleep.sleepEnd=7*60;
            sleep.enableBedtime(NOON, UTC);
            long end = sleep.sleepTargetEndMs;
            observe(sleep.guard,end-180*M-M,180,off?OFF:DISCONNECTED);
            sleep.evaluateEarlySleep(end,UTC);
            require(sleep.earlySleepPendingClaimDate.isEmpty()==off,"overnight guard");
            require(sleep.eligibleDisciplineMs(end-3*M,end,UTC)==0,"sleep overlap");
        }
        System.out.println("PASS: guard status, grace, reconnect, gaps, legacy restore, timers and overnight rewards");
    }
}
