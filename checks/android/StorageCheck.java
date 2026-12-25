package com.focusgarden.app;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import org.json.JSONObject;
import java.time.ZoneId;

/** Only run inside the disposable, separately packaged storage test application. */
public final class StorageCheck extends Instrumentation {
    private boolean verify;
    @Override public void onCreate(Bundle args) {
        verify = args != null && "verify".equals(args.getString("phase"));
        start();
    }

    @Override public void onStart() {
        Bundle results = new Bundle();
        try {
            results.putString("result", exercise(getTargetContext()));
            finish(-1, results);
        } catch (Throwable failure) {
            results.putString("error", android.util.Log.getStackTraceString(failure));
            finish(0, results);
        }
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static FocusStore reopen(Context c) throws Exception {
        var field = FocusStore.class.getDeclaredField("instance");
        field.setAccessible(true);
        field.set(null, null);
        return FocusStore.get(c);
    }

    private String exercise(Context c) throws Exception {
        check("com.focusgarden.storagecheck".equals(c.getPackageName()), "isolated package required");
        if (verify) {
            var reopened = FocusStore.get(c);
            check(!reopened.protectedState() && reopened.state.creditMs == 875000
                    && reopened.state.days.size() == 1096, "new process");
            return "PASS new process";
        }
        for (String name : new String[]{"focus_garden", "focus_counters", "focus_copy_0",
                "focus_copy_1", "focus_copy_2"}) c.getSharedPreferences(name, 0).edit().clear().commit();
        AppLanguage.init(c, AppLanguage.EN);
        check("Settings".equals(AppLanguage.t("设置")), "English assets");
        AppLanguage.init(c, AppLanguage.ZH_TW);
        check("設定".equals(AppLanguage.t("设置")), "Traditional Chinese assets");
        var prefs = c.getSharedPreferences("focus_garden", 0);
        var counters = c.getSharedPreferences("focus_counters", 0);
        var zone = ZoneId.systemDefault();
        var today = FocusState.today();
        var old = today.minusDays(1095).toString();
        var days = new JSONObject();
        for (int i = 1; i <= 1095; i++)
            days.put(today.minusDays(i).toString(), new JSONObject().put("spent", 1234));
        var legacy = new JSONObject().put("credit", 900000).put("vaultMs", 1200000)
                .put("days", days).put("rules", new JSONObject().put("test", new JSONObject()
                        .put("category", "LIMITED").put("label", "Example")));
        prefs.edit().putString("state", legacy.toString()).commit();
        var store = reopen(c);
        var state = store.state;
        check(!store.protectedState() && state.creditMs == 900000 && state.vaultMs == 1200000
                && state.days.get(old).spentMs == 1234 && state.rules.containsKey("test"), "legacy migration");
        check(!state.guard.strict && state.guard.spans.isEmpty(), "old saves start in record-only mode");
        state.guard.strict = true;
        long probe = System.currentTimeMillis() - 180000;
        for (int i = 0; i <= 8; i++)
            state.guard.observe(probe + 15000L*i, 15000L*i, GuardHistory.Status.OFF);
        state.lastResetDate = today.toString();
        state.rules.put("study", new FocusState.Rule("Study", FocusState.Category.LEARNING));
        var plan = new EarlyWakeChallenge.Plan(today, zone, 420, 10, EarlyWakeChallenge.Task.WALK, "");
        state.earlyWake.restore(plan);
        store.save();
        String full = prefs.getString("state", "");
        long start = FocusState.logicDayStartMs(today, zone);
        state.addUsage("test", start, start + 12345, zone);
        state.addUsage("study", start + 13000, start + 700001, zone);
        state.recordStepCounter(100, today);
        state.recordStepCounter(108, today);
        plan.steps = 11;
        store.saveWalkProgress(plan);
        store.saveCounters();
        check(full.equals(prefs.getString("state", "")), "unchanged full file");
        String patch = counters.getString("patch", "");
        check(!patch.contains(old) && patch.length() < full.length() / 10, "bounded patch");
        var export = FocusStore.savedSnapshot(c);
        check(new JSONObject(export.stateJson()).getLong("credit") == 887655, "export counters");
        store = reopen(c);
        check(store.state.guard.strict && !store.state.guard.paused()
                && store.state.guard.summary(probe, probe + 180000).excluded() == 60000, "guard history restart");
        check(store.state.creditMs == 887655 && store.state.days.get(old).spentMs == 1234
                && store.state.pendingLearningMs == state.pendingLearningMs && state.pendingLearningMs > 0
                && store.state.day(today.toString()).steps == 8
                && store.state.earlyWake.on(today).steps == 11, "merged restart");
        check(store.state.disciplinedDays.contains(today.toString()), "learning milestone");
        store.state.lastResetDate = today.minusDays(1).toString();
        store.save();
        store.state.syncResetDay(start, zone);
        store.saveCounters();
        store = reopen(c);
        check(store.state.creditMs == 0 && store.state.lastResetDate.equals(today.toString())
                && store.state.vaultMs == 1200000, "04:00 full checkpoint");
        store.state.creditMs = 234567;
        store.save();
        check(reopen(c).state.creditMs == 234567, "stale patch ignored");
        store = FocusStore.get(c);
        store.state.creditMs = 234500;
        store.saveCounters();
        prefs.edit().putString("state", "{broken").commit();
        store = reopen(c);
        check(store.state.creditMs == 234500 && store.takeRecoveryNotice() != null, "mirror plus counters");
        store.state.creditMs = 123;
        store.saveCounters();
        counters.edit().putString("patch", "{}").commit();
        store = reopen(c);
        check(store.state.creditMs == 234500 && store.takeRecoveryNotice() != null, "bad patch fallback");
        for (int i = 0; i < 3; i++)
            c.getSharedPreferences("focus_copy_" + i, 0).edit().putString("state", "{}").commit();
        prefs.edit().putString("state", "damaged").commit();
        store = reopen(c);
        store.save();
        store.saveCounters();
        check(store.protectedState() && store.shouldOfferRestore()
                && "damaged".equals(prefs.getString("state", "")), "no overwrite");
        try {
            FocusStore.savedSnapshot(c);
            throw new AssertionError("damaged export");
        } catch (org.json.JSONException expected) { }
        var restored = FocusStore.decodeBackup(new JSONObject(export.stateJson()), c.getFilesDir());
        check(store.restoreBackup(restored, export.capturedAt(), new java.io.File(c.getFilesDir(), "images"),
                System.currentTimeMillis(), zone) && !store.protectedState(), "manual restore");
        check(reopen(c).state.creditMs == 887655, "restore survives restart");
        store = FocusStore.get(c);
        store.state.creditMs = 875000;
        store.saveCounters();
        check(prefs.edit().commit() && counters.edit().commit(), "flush test files");
        return "PASS storage and languages, full=" + full.length() + ", counters=" + patch.length();
    }
}
