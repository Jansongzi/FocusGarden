package com.focusgarden.app;

import java.time.*;
import java.util.*;
import static com.focusgarden.app.FocusState.MINUTE;

final class PreviewCheck {
    static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
    }
    public static void main(String[] args) {
        var zone = ZoneId.of("Asia/Shanghai");
        long reset = LocalDate.parse("2026-12-31").atTime(4,0).atZone(zone).toInstant().toEpochMilli();
        check(FocusState.resetLabel(reset-10*MINUTE,zone).equals("10 分钟后"), "near reset");
        check(FocusState.resetLabel(reset-180*MINUTE,zone).equals("今日 04:00"), "after midnight");
        check(FocusState.resetLabel(reset,zone).equals("明日 04:00"), "exact reset");
        check(FocusState.resetLabel(reset-1,zone).equals("1 分钟后"), "final second");
        for(int x=0;x<256;x++) {
            var s = new KeepAliveManager.StatusSnapshot((x&1)>0,(x&2)>0,(x&4)>0,(x&8)>0,
                    (x&16)>0,(x&32)>0,(x&64)>0,(x&128)>0);
            check(s.monitoring()==((x&136)==136), "connected");
            check(s.coreReady()==Integer.bitCount(x&23)+((x&136)==136?1:0), "permissions");
            check(s.guardLabel().equals("守护正常")==((x&159)==159), "guard");
        }
        long now = reset + 8*60*MINUTE;
        var state = new FocusState();
        state.applyFreshInstallDefaults(now,zone);
        state.setupStartedMs = now;
        check(state.setupGrace("step_config",now,zone),"grace");
        check(!state.setupGrace("step_config",now-1,zone),"clock moved");
        check(!state.setupGrace("sleep_config",now,zone),"no sleep discount");
        check(!state.setupGrace("app_rule",now,zone),"no rule discount");
        check(!state.setupGrace("cap_step",now+10*MINUTE,zone),"expires");
        state.ruleLock.activate(Set.of(RuleLock.Item.RATE_MODE),1,now);
        check(!state.setupGrace("cap_step",now,zone),"locked");
        state.creditMs=12*MINUTE;
        state.vaultMs=10*MINUTE;
        check(state.spendTime(15*MINUTE,"CONFIG","修改","测试",now,zone),"spend");
        var events=state.day(FocusState.date(now,zone)).events;
        check(events.get(events.size()-1).detail().contains("储蓄扣除 3 分钟"),"split");
        state.pendingLearningMs=18*MINUTE;
        check(state.redeemSummary(now,zone).totalMs()==18*MINUTE,"pending");
        var usage = new FocusState();
        usage.applyFreshInstallDefaults(now,zone);
        usage.rules.put("example.study",new FocusState.Rule("学习", FocusState.Category.LEARNING));
        usage.addUsage("example.study",now,now+10*MINUTE,zone);
        usage.rateMode = FocusState.RateMode.SCHOLAR;
        usage.addUsage("example.study",now+10*MINUTE,now+14*MINUTE,zone);
        check(usage.claimLearning(now+14*MINUTE,zone)==6*MINUTE,"mixed income");
        var ledger=usage.day(FocusState.date(now,zone)).events;
        String receipt=ledger.get(ledger.size()-1).detail();
        check(receipt.contains("2:1") && receipt.contains("4:1") && receipt.contains("→"),"historic rates");
        usage.rules.put("example.play",new FocusState.Rule("游戏", FocusState.Category.LIMITED));
        usage.addUsage("example.play",now+14*MINUTE,now+15*MINUTE,zone);
        usage.addUsage("example.play",now+15*MINUTE,now+16*MINUTE,zone);
        check(ledger.get(ledger.size()-1).deltaMs()==-2*MINUTE,"grouped debit");
        usage.start(2,0,1,now+16*MINUTE);
        check(usage.restriction("example.play",now+17*MINUTE,zone)==FocusState.Restriction.FOCUS,"locked");
        check(usage.restriction("example.study",now+17*MINUTE,zone)==FocusState.Restriction.NONE,"study allowed");
        var gardener=new OrchardDoro(39L);
        gardener.welcomeBack(List.of());
        check(gardener.action==OrchardDoro.Action.RESTING,"rest");
        gardener.greetAt(0.5f,0.78f);
        for (int i=0;i<600 && gardener.action!=OrchardDoro.Action.HAPPY;i++)
            gardener.update(1f/60f,List.of(),false);
        check(gardener.action==OrchardDoro.Action.HAPPY,"greeting");
        System.out.println("PASS: reset boundaries, 256 guard states, grace, split payment, pending and gardener");
    }
}
