package com.focusgarden.app;

import java.time.*;
import java.util.Set;
import static com.focusgarden.app.FocusState.MINUTE;

final class ScreenRestCheck {
    static final ZoneId Z = ZoneId.of("Asia/Shanghai");
    static final long NOON = LocalDate.of(2026,12,24).atTime(12,0).atZone(Z).toInstant().toEpochMilli();
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }
    static final class Run {
        FocusState s = new FocusState();
        ScreenRest.Session session = new ScreenRest.Session();
        long wall = NOON, elapsed = 1000;
        void off() { session.off(s, wall, elapsed, Z); }
        void waitMs(long ms) { wall += ms; elapsed += ms; }
        void on(boolean unlock) { session.light(s,wall,elapsed,Z,unlock); }
        void segment(long minutes) { off(); waitMs(minutes*MINUTE); on(true); }
        ScreenRest.Daily ledger() { return s.day(FocusState.date(wall,Z)).rest; }
    }
    public static void main(String[] args) throws Exception {
        Run r = new Run();
        r.segment(4);
        check(r.ledger().effective==0,"minimum");
        r.segment(5); r.segment(10);
        check(r.ledger().pending()==MINUTE,"carry");
        r.off(); r.waitMs(12*MINUTE); r.on(false); r.waitMs(6000); r.off();
        r.waitMs(18*MINUTE-6000); r.on(true); r.on(true);
        check(r.ledger().effective==45*MINUTE-6000 && r.ledger().earned()==2,"notification");
        r = new Run();
        r.off(); r.waitMs(3*MINUTE); r.on(false); r.waitMs(15001); r.off();
        r.waitMs(3*MINUTE); r.on(true);
        check(r.ledger().effective==0,"long light");
        r.off();
        for(int i=0;i<5;i++) {
            r.waitMs(MINUTE); r.on(false); r.waitMs(15000); r.off();
        }
        r.waitMs(2*MINUTE); r.on(true);
        check(r.ledger().effective==5*MINUTE,"cumulative tolerance");
        r = new Run();
        r.segment(180);
        check(r.ledger().earned()==12 && r.ledger().effective==180*MINUTE,"no single limit");
        r.segment(240);
        check(r.ledger().earned()==25 && r.ledger().effective==375*MINUTE,"daily limit 25");
        check(r.s.redeemSummary(r.wall,Z).restMs()==25*MINUTE,"summary");
        r.s.indulgentLockPermissions=()->true;
        r.s.hiddenCards.add(ScreenRest.KEY);
        check(r.s.claimAllRedeemable(r.wall,Z).restMs()==0,"hidden");
        r.s.hiddenCards.clear();
        check(r.s.claimAllRedeemable(r.wall,Z).restMs()==25*MINUTE,"all");
        check(r.s.claimRest(r.wall,Z)==0 && r.ledger().claimed==25,"once");
        check(r.s.disciplinedDays.isEmpty() && r.s.day(FocusState.date(r.wall,Z)).indulgentEligibleEarnedMs==0,"no streak");
        check(FocusBackupRestore.rollsBackRewards(r.s, new FocusState(),r.wall,0),"old backup rejected");
        r = new Run();
        r.wall += 630*MINUTE; r.segment(60);
        check(r.ledger().effective==30*MINUTE,"23 cutoff");
        r.segment(8*60);
        check(r.s.pendingRest(r.wall,Z)==0 && r.ledger().effective==0,"overnight and daily reset");
        r = new Run(); r.s.bedtime=true; r.s.sleepStart=21*60; r.s.sleepEnd=7*60;
        r.wall+=510*MINUTE; r.segment(90);
        check(r.ledger().effective==30*MINUTE,"sleep cutoff");
        r = new Run(); r.s.start(10,0,1,r.wall); r.off(); r.waitMs(25*MINUTE); r.s.advance(r.wall,Z); r.on(true);
        check(r.ledger().effective==15*MINUTE,"countdown");
        r = new Run(); r.s.offlineSessionPaused=true; r.segment(15); r.s.offlineSessionPaused=false;
        r.s.soberPausedMs=MINUTE; r.segment(15); r.s.soberPausedMs=0;
        r.s.rateMode=FocusState.RateMode.LAY_FLAT; r.segment(15);
        check(r.ledger().effective==0,"paused and lay flat");
        r.s.rateMode=FocusState.RateMode.INDULGENT;
        r.segment(15); check(r.ledger().earned()==1,"no multiplier");
        r = new Run(); r.off(); r.waitMs(15*MINUTE); r.wall+=3600000; r.on(true);
        r.off(); r.waitMs(15*MINUTE); r.session.discard(); r.on(true);
        check(r.ledger().effective==0,"clock or disconnect");
        r.off(); r.waitMs(3*MINUTE); r.off(); r.waitMs(2*MINUTE); r.on(true);
        r.s.screenRest.apply(new ScreenRest.Config(true,30,25)); r.segment(20);
        check(r.ledger().earned()==1,"no retroactive rate");
        var restored = new ScreenRest.Daily(); restored.load(r.ledger().save());
        check(restored.pending()==MINUTE && restored.effective==25*MINUTE,"save");
        r.s.ruleLock.activate(Set.of(RuleLock.Item.SCREEN_REST),1,r.wall);
        check(!r.s.canSetRest(new ScreenRest.Config(true,15,25),r.wall),"locked");
        check(r.s.canSetRest(new ScreenRest.Config(false,30,25),r.wall),"disable");
        r = new Run();
        r.s.syncResetDay(r.wall,Z);
        r.segment(16);
        var old = r.ledger();
        r.s.syncResetDay(r.wall+24*60*MINUTE,Z);
        check(old.expired && old.pending()==0 && old.ticks%ScreenRest.UNIT==0, "expire on reset");
        check(old.effective==16*MINUTE, "trend survives reset");
        r = new Run();
        r.s.screenRest.apply(new ScreenRest.Config(true,10,5));
        r.segment(80);
        check(r.ledger().pending()==5*MINUTE && r.ledger().effective==50*MINUTE,"custom caps");
        var copy = new ScreenRest(); copy.load(r.s.screenRest.save());
        check(copy.config().equals(r.s.screenRest.config()), "persist options");
        var legacy = new ScreenRest();
        legacy.load(new org.json.JSONObject().put("enabled", true).put("ratio", 15).put("cap", 30).put("limit", 90).put("needsUnlock", true));
        check(legacy.cap==25, "legacy cap clamped to 25");
        r = new Run(); r.s.screenRest.enabled=false; r.segment(15);
        r.s.screenRest.enabled=true; r.s.soberUntil=r.wall+20*MINUTE;
        r.s.soberPackage="example"; r.segment(15);
        check(r.ledger().effective==0, "disabled and purpose");
        System.out.println("PASS: screen rest timing, exclusions, caps, clock, receipts, settings, restore");
    }
}
