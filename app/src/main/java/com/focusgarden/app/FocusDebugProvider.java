package com.focusgarden.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Debug-only ContentProvider exposing live state inspection and hot mutation to local ADB tooling.
 * Release builds neither declare this provider in AndroidManifest nor pass BuildConfig.DEBUG checks.
 */
public final class FocusDebugProvider extends ContentProvider {
    private static final Object FILE_LOCK = new Object();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final long MAIN_TIMEOUT_SECONDS = 5L;

    // Only used by the explicitly launched emulator preview. Never saved to FocusStore.
    static FocusState insightSample(LocalDate today) {
        FocusState sample = new FocusState();
        sample.customDisciplineCategories.put("NAP", "睡午觉");
        int[] minutes = {92, 124, 47, 63, 108, 136, 39};
        for (int i = 0; i < 84; i++) {
            String key = today.minusDays(i).toString();
            FocusState.Day day = sample.day(key);
            int m = minutes[i % minutes.length];
            day.focusMs = m * FocusState.MINUTE;
            day.disciplineCategoryMs.put("VOCABULARY", (m - 27) * FocusState.MINUTE);
            day.disciplineCategoryMs.put("STUDY", 10 * FocusState.MINUTE);
            day.disciplineCategoryMs.put("NAP", 13 * FocusState.MINUTE);
            day.disciplineCategoryMs.put("FITNESS", 4 * FocusState.MINUTE);
            day.earnedMs = (m / 2 + 15 + i % 3 * 17) * FocusState.MINUTE;
            day.spentMs = (26 + i * 29 % 83) * FocusState.MINUTE;
            day.usage.put("com.android.settings", (11 + i % 5) * FocusState.MINUTE);
            if (i < 3) sample.disciplinedDays.add(key);
        }
        return sample;
    }

    @Override public boolean onCreate() {
        return true;
    }

    private static void enforceDebugCaller() {
        if (!BuildConfig.DEBUG) throw new SecurityException("Debug provider disabled");
        int uid = Binder.getCallingUid();
        int appId = uid % 100000;
        if (appId != Process.SHELL_UID && appId != Process.ROOT_UID && uid != Process.myUid()) {
            throw new SecurityException("ADB shell or self only");
        }
    }

    private Context requireAppContext() {
        Context ctx = getContext();
        if (ctx == null) throw new IllegalStateException("Context unavailable");
        Context app = ctx.getApplicationContext();
        return app == null ? ctx : app;
    }

    private static <T> T runOnMainSync(Callable<T> task) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return task.call();
        }
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        if (!MAIN_HANDLER.post(() -> {
            try {
                result.set(task.call());
            } catch (Throwable t) {
                error.set(t);
            } finally {
                latch.countDown();
            }
        })) {
            throw new IllegalStateException("Failed to post to main looper");
        }
        if (!latch.await(MAIN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for main thread");
        }
        Throwable thrown = error.get();
        if (thrown != null) {
            if (thrown instanceof Exception e) throw e;
            throw new RuntimeException(thrown);
        }
        return result.get();
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        enforceDebugCaller();
        Context ctx = requireAppContext();
        if ("ping".equals(method)) {
            return resultBundle(true, "pong");
        }
        if ("exec".equals(method)) {
            try {
                if (arg == null || arg.trim().isEmpty()) {
                    return resultBundle(false, "Empty debug command");
                }
                byte[] decoded = Base64.decode(arg.trim(), Base64.DEFAULT);
                JSONObject cmd = new JSONObject(new String(decoded, StandardCharsets.UTF_8));
                String msg = runOnMainSync(() -> executeCommand(ctx, cmd));
                return resultBundle(true, msg);
            } catch (Exception e) {
                return resultBundle(false, describeError(e));
            }
        }
        if ("exec_inbox".equals(method)) {
            File inbox = new File(ctx.getCacheDir(), "debug_inbox.json");
            try {
                byte[] raw;
                synchronized (FILE_LOCK) {
                    if (!inbox.isFile()) return resultBundle(false, "Inbox file missing");
                    raw = readAllBytes(inbox);
                    inbox.delete();
                }
                JSONObject cmd = new JSONObject(new String(raw, StandardCharsets.UTF_8));
                String msg = runOnMainSync(() -> executeCommand(ctx, cmd));
                return resultBundle(true, msg);
            } catch (Exception e) {
                return resultBundle(false, describeError(e));
            } finally {
                synchronized (FILE_LOCK) {
                    if (inbox.exists()) inbox.delete();
                }
            }
        }
        return resultBundle(false, "Unknown debug method: " + method);
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        enforceDebugCaller();
        Context ctx = requireAppContext();
        String path = uri == null ? "" : uri.getPath();
        File cacheDir = ctx.getCacheDir();
        if (!cacheDir.exists()) cacheDir.mkdirs();

        if ("/state".equals(path)) {
            final String payload;
            try {
                payload = runOnMainSync(() -> buildStateEnvelope(ctx).toString());
            } catch (Exception e) {
                FileNotFoundException fnf = new FileNotFoundException("Failed to build debug state: " + describeError(e));
                fnf.initCause(e);
                throw fnf;
            }
            File outFile = new File(cacheDir, "debug_state_out.json");
            File tmpFile = new File(cacheDir, "debug_state_out.json.tmp");
            synchronized (FILE_LOCK) {
                try {
                    try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
                        fos.write(payload.getBytes(StandardCharsets.UTF_8));
                        fos.flush();
                    }
                    if (!tmpFile.renameTo(outFile)) {
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            fos.write(payload.getBytes(StandardCharsets.UTF_8));
                            fos.flush();
                        }
                        tmpFile.delete();
                    }
                } catch (IOException e) {
                    FileNotFoundException fnf = new FileNotFoundException("Failed writing state snapshot: " + e.getMessage());
                    fnf.initCause(e);
                    throw fnf;
                }
            }
            return ParcelFileDescriptor.open(outFile, ParcelFileDescriptor.MODE_READ_ONLY);
        }

        if ("/inbox".equals(path)) {
            File inbox = new File(cacheDir, "debug_inbox.json");
            synchronized (FILE_LOCK) {
                return ParcelFileDescriptor.open(inbox,
                        ParcelFileDescriptor.MODE_CREATE
                                | ParcelFileDescriptor.MODE_WRITE_ONLY
                                | ParcelFileDescriptor.MODE_TRUNCATE);
            }
        }

        throw new FileNotFoundException("Unsupported debug uri: " + uri);
    }

    @Override public Cursor query(Uri uri, String[] p, String s, String[] sa, String so) {
        enforceDebugCaller();
        return null;
    }

    @Override public String getType(Uri uri) {
        return "application/json";
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        enforceDebugCaller();
        throw new UnsupportedOperationException("Insert not supported");
    }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        enforceDebugCaller();
        throw new UnsupportedOperationException("Delete not supported");
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        enforceDebugCaller();
        throw new UnsupportedOperationException("Update not supported");
    }

    private static Bundle resultBundle(boolean ok, String message) {
        Bundle b = new Bundle();
        b.putBoolean("ok", ok);
        String text = message == null ? "" : message;
        b.putString("msg_b64", Base64.encodeToString(text.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        return b;
    }

    private static String describeError(Throwable t) {
        String msg = t.getMessage();
        return (msg == null || msg.isEmpty()) ? t.getClass().getSimpleName() : t.getClass().getSimpleName() + ": " + msg;
    }

    private static byte[] readAllBytes(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) >= 0) {
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        }
    }

    private static JSONObject buildStateEnvelope(Context ctx) throws Exception {
        FocusStore store = FocusStore.get(ctx);
        FocusState state = store.state;
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        state.syncResetDay(now, zone);
        LocalDate today = FocusState.logicDate(now, zone);
        String todayStr = today.toString();
        FocusState.Day day = state.days.get(todayStr);

        JSONObject summary = new JSONObject();
        summary.put("creditMs", state.creditMs);
        summary.put("vaultMs", state.vaultMs);
        summary.put("vaultCapacityMs", state.vaultCapacityMs());
        summary.put("vaultCapacityMinutes", state.vaultCapacityMinutes());
        summary.put("vaultExpansionCount", state.vaultExpansionCount);
        summary.put("vaultExpandCards", state.vaultExpandCards);

        summary.put("rateMode", state.rateMode.name());
        summary.put("rateModeLabel", state.rateMode.label);
        summary.put("previousMode", state.previousMode.name());
        summary.put("indulgentPasses", state.indulgentPasses);
        summary.put("pendingIndulgentRewards", state.pendingIndulgentRewards);
        summary.put("disciplinedProgressDays", state.indulgentTrackProgressDays());
        summary.put("layFlatCards", state.layFlatCards);
        summary.put("indulgentPaidMinutes", state.indulgentPaidMinutes);
        summary.put("modeSwitchDate", state.modeSwitchDate);
        summary.put("modeSwitchUsedToday", state.hasSwitchedModeToday(now, zone));

        summary.put("themeMode", state.themeMode);
        summary.put("colorTheme", state.colorTheme);
        summary.put("effectiveColorTheme", state.effectiveColorTheme());
        summary.put("equippedPiggySkin", state.equippedPiggySkin);
        summary.put("equippedRedeemEffect", state.equippedRedeemEffect);
        summary.put("ownedShopItems", new JSONArray(state.ownedShopItems));

        summary.put("bedtime", state.bedtime);
        summary.put("sleepStart", state.sleepStart);
        summary.put("sleepEnd", state.sleepEnd);
        summary.put("earlySleepRewardMinutes", state.earlySleepRewardMinutes);
        summary.put("earlySleepPendingClaimDate", state.earlySleepPendingClaimDate);
        summary.put("todoDailyCapMinutes", state.todoDailyCapMinutes);
        summary.put("habitDailyCapMinutes", state.habitDailyCapMinutes);
        summary.put("stepDailyCapMinutes", state.stepDailyCapMinutes);

        summary.put("stepsToday", day == null ? 0 : day.steps);
        summary.put("stepsClaimedToday", day == null ? 0 : day.stepsClaimed);
        summary.put("offlineUnredeemedMs", state.offlineUnredeemedMs);
        summary.put("todaySignedIn", state.isSignedIn(today));
        summary.put("freeConfigUsedCount", state.freeConfigUsedKeys.size());
        summary.put("completedGuidesCount", state.completedGuides.size());
        summary.put("totalGuidesCount", FocusState.ALL_GUIDE_KEYS.size());

        summary.put("hapticFeedback", state.hapticFeedback);
        summary.put("timeAwarenessBar", state.timeAwarenessBar);
        summary.put("layFlatAuraEffect", state.layFlatAuraEffect);
        summary.put("themeAtmosphereMotion", state.themeAtmosphereMotion);
        summary.put("vaultCardCollapsed", state.vaultCardCollapsed);
        summary.put("floatingBall", state.floatingBall);
        summary.put("guardSettingsDuringFocus", state.guardSettingsDuringFocus);

        JSONObject locks = new JSONObject();
        locks.put("stopwatch", state.offlineActive());
        locks.put("countdown", state.active());
        locks.put("bedtime", state.bedtime);
        locks.put("sober", state.soberActive(now));
        locks.put("ruleLock", state.isRuleLockActive(now));
        locks.put("ruleLockRemainingMs", state.ruleLock.remainingMs(now));
        summary.put("locks", locks);

        JSONObject harvested = new JSONObject();
        for (var e : state.harvestedTrees.entrySet()) {
            harvested.put(e.getKey(), e.getValue());
        }
        summary.put("harvestedTrees", harvested);
        summary.put("totalHarvestedTrees", state.totalHarvestedTrees());
        summary.put("totalUrgeResistedCount", state.totalUrgeResistedCount);

        JSONArray abstinences = new JSONArray();
        for (FocusState.Abstinence a : state.abstinences.values()) {
            String species = a.resolvedTreeSpecies();
            float progress = state.abstinenceStageProgress(a, now);
            int stageIndex = TreeCatalog.stageIndexForProgress(progress);
            long guardRemainingMs = state.abstinenceGuardRemainingMs(a, now);
            boolean reached = state.abstinenceReached(a, now);
            AbstinenceTreeView.FruitState fruitState;
            if (a.rewardClaimed) fruitState = AbstinenceTreeView.FruitState.HARVESTED;
            else if (guardRemainingMs > 0L) fruitState = AbstinenceTreeView.FruitState.GUARDED;
            else if (reached) fruitState = AbstinenceTreeView.FruitState.RIPE;
            else fruitState = AbstinenceTreeView.FruitState.GROWING;

            JSONObject row = new JSONObject();
            row.put("id", a.id);
            row.put("name", a.name);
            row.put("treeSpecies", species);
            row.put("targetHours", a.targetHours);
            row.put("targetMinutes", a.targetMinutes());
            row.put("rewardMinutes", a.rewardMinutes);
            row.put("customReward", a.customReward);
            row.put("reason", a.reason);
            row.put("startedMs", a.startedMs);
            row.put("stageStartedMs", a.stageStartedMs);
            row.put("elapsedMs", state.abstinenceElapsedMs(a, now));
            row.put("stageProgress", progress);
            row.put("stageIndex", stageIndex);
            row.put("stageName", TreeCatalog.stageCaption(TreeCatalog.of(species), progress, fruitState));
            row.put("reached", reached);
            row.put("canClaim", state.canClaimAbstinence(a, now));
            row.put("rewardClaimed", a.rewardClaimed);
            row.put("guardRemainingMs", guardRemainingMs);
            row.put("completedCount", a.completedCount);
            row.put("relapseCount", a.relapseCount);
            row.put("urgeResistedCount", a.urgeResistedCount);
            abstinences.put(row);
        }
        summary.put("abstinences", abstinences);
        summary.put("catalog", buildCatalogJson());

        JSONObject root = new JSONObject();
        root.put("ok", true);
        root.put("nowMs", now);
        root.put("logicDate", todayStr);
        root.put("zone", zone.getId());
        root.put("packageName", ctx.getPackageName());
        root.put("buildDebug", BuildConfig.DEBUG);
        root.put("localEmulatorDebug", BuildConfig.LOCAL_EMULATOR_DEBUG);
        root.put("summary", summary);
        root.put("rawState", FocusStore.encode(state));
        return root;
    }

    private static JSONObject buildCatalogJson() throws Exception {
        JSONArray rateModes = new JSONArray();
        for (FocusState.RateMode m : FocusState.RateMode.values()) {
            rateModes.put(new JSONObject()
                    .put("name", m.name())
                    .put("label", m.label)
                    .put("ratioText", m.ratioText)
                    .put("summary", m.summary));
        }
        JSONArray themes = new JSONArray();
        for (ShopCatalog.AppTheme t : ShopCatalog.appThemes()) {
            themes.put(new JSONObject()
                    .put("id", t.id())
                    .put("palette", t.palette())
                    .put("name", t.name())
                    .put("subtitle", t.subtitle())
                    .put("costMinutes", t.costMinutes())
                    .put("accentHex", String.format("#%06X", t.swatches()[0] & 0xFFFFFF)));
        }
        JSONArray skins = new JSONArray();
        for (ShopCatalog.PiggySkinPalette s : ShopCatalog.piggySkins()) {
            skins.put(new JSONObject()
                    .put("id", s.id())
                    .put("name", s.name())
                    .put("subtitle", s.subtitle())
                    .put("costMinutes", s.costMinutes()));
        }
        JSONArray effects = new JSONArray();
        for (ShopCatalog.RedeemEffectPalette fx : ShopCatalog.redeemEffects()) {
            effects.put(new JSONObject()
                    .put("id", fx.id())
                    .put("name", fx.name())
                    .put("subtitle", fx.subtitle())
                    .put("costMinutes", fx.costMinutes()));
        }
        JSONArray species = new JSONArray();
        for (TreeCatalog.Species sp : TreeCatalog.ALL) {
            species.put(new JSONObject()
                    .put("id", sp.id())
                    .put("name", sp.name())
                    .put("fruitName", sp.fruitName())
                    .put("tag", sp.tag()));
        }
        return new JSONObject()
                .put("rateModes", rateModes)
                .put("themes", themes)
                .put("piggySkins", skins)
                .put("redeemEffects", effects)
                .put("treeSpecies", species);
    }

    private static String executeCommand(Context ctx, JSONObject cmd) throws Exception {
        String action = cmd.optString("action", "");
        if (action.isEmpty()) throw new IllegalArgumentException("Missing action");

        FocusStore store = FocusStore.get(ctx);
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();

        if ("navigate".equals(action)) {
            String page = cmd.optString("page", "");
            String detailId = cmd.optString("detailId", "");
            MainActivity.notifyDebugChanged(false, page, detailId);
            return "已切换页面：" + page;
        }

        if ("replace_raw_state".equals(action)) {
            JSONObject raw = cmd.optJSONObject("rawState");
            if (raw == null) throw new IllegalArgumentException("Missing rawState object");
            store.debugReplaceState(raw);
            TimerReceiver.changed(ctx);
            FocusService.refreshConnected();
            MainActivity.notifyDebugChanged(true, null, null);
            return "已应用完整状态并重建界面";
        }

        FocusState state = store.state;
        state.syncResetDay(now, zone);
        String todayStr = FocusState.date(now, zone);
        String nav = cmd.optString("navigate", "");
        String detailId = cmd.optString("detailId", "");
        String msg = switch (action) {
            case "set_credit" -> {
                long mins = Math.max(0L, cmd.optLong("minutes", 0L));
                state.creditMs = mins * FocusState.MINUTE;
                yield "可用时长已设为 " + mins + " 分钟";
            }
            case "adjust_credit" -> {
                long delta = cmd.optLong("deltaMinutes", 0L);
                state.debugAdjustCredit(delta * FocusState.MINUTE);
                yield "可用时长已调整为 " + (state.creditMs / FocusState.MINUTE) + " 分钟";
            }
            case "set_vault" -> {
                long mins = Math.max(0L, cmd.optLong("minutes", 0L));
                state.vaultMs = Math.min(state.vaultCapacityMs(), mins * FocusState.MINUTE);
                yield "储蓄罐已设为 " + (state.vaultMs / FocusState.MINUTE) + " 分钟";
            }
            case "adjust_vault" -> {
                long delta = cmd.optLong("deltaMinutes", 0L);
                state.debugAdjustVault(delta * FocusState.MINUTE);
                yield "储蓄罐已调整为 " + (state.vaultMs / FocusState.MINUTE) + " 分钟";
            }
            case "fill_vault" -> {
                state.vaultMs = state.vaultCapacityMs();
                yield "储蓄罐已存满（" + state.vaultCapacityMinutes() + " 分钟）";
            }
            case "set_vault_expansion" -> {
                int exp = clamp(cmd.optInt("expansionCount", state.vaultExpansionCount),
                        0, FocusState.MAX_VAULT_EXPANSION_COUNT);
                state.vaultExpansionCount = exp;
                if (cmd.has("expandCards")) {
                    state.vaultExpandCards = clamp(cmd.optInt("expandCards", state.vaultExpandCards),
                            0, FocusState.MAX_VAULT_EXPANSION_COUNT - exp);
                } else {
                    state.vaultExpandCards = Math.min(state.vaultExpandCards, FocusState.MAX_VAULT_EXPANSION_COUNT - exp);
                }
                state.vaultMs = Math.min(state.vaultMs, state.vaultCapacityMs());
                yield "储蓄罐容量已设为 " + state.vaultCapacityMinutes() + " 分钟";
            }
            case "set_rate_mode" -> {
                String modeName = cmd.optString("mode", state.rateMode.name());
                FocusState.RateMode target = FocusState.RateMode.fromName(modeName);
                applyRateMode(state, target, todayStr);
                yield "模式已切换为 " + target.label;
            }
            case "set_cards" -> {
                if (cmd.has("indulgentPasses")) {
                    state.indulgentPasses = clamp(cmd.optInt("indulgentPasses", state.indulgentPasses),
                            0, FocusState.MAX_INDULGENT_CARDS);
                }
                if (cmd.has("layFlatCards")) {
                    state.layFlatCards = clamp(cmd.optInt("layFlatCards", state.layFlatCards),
                            0, FocusState.MAX_LAY_FLAT_CARDS);
                }
                if (cmd.has("pendingIndulgentRewards")) {
                    state.pendingIndulgentRewards = clamp(
                            cmd.optInt("pendingIndulgentRewards", state.pendingIndulgentRewards),
                            0, FocusState.MAX_INDULGENT_CARDS);
                }
                if (cmd.has("indulgentPaidMinutes")) {
                    state.indulgentPaidMinutes = clamp(
                            cmd.optInt("indulgentPaidMinutes", state.indulgentPaidMinutes),
                            0, FocusState.INDULGENT_INSTALLMENT_TOTAL_MINUTES);
                }
                state.normalizeIndulgentProgress();
                yield "卡牌与分期进度已更新";
            }
            case "advance_disciplined_day" -> {
                boolean ok = state.debugAdvanceDisciplinedProgress(now, zone);
                yield ok ? (state.hasPendingIndulgentReward()
                        ? "已点亮第 3 天 · 放纵卡宝箱已解锁"
                        : "自律进度推进至 " + state.indulgentTrackProgressDays() + "/3 天")
                        : "已达放纵卡与待领宝箱上限（5 张）";
            }
            case "unlock_all" -> {
                state.debugUnlockAll(now, zone);
                yield "已解除全部锁定（自律/睡眠/目的/规则锁定）";
            }
            case "reset_mode_switch" -> {
                state.modeSwitchDate = "";
                yield "已重置今日模式切换次数";
            }
            case "clear_cooldowns" -> {
                for (FocusState.Todo t : state.todos.values()) t.createdMs = 0L;
                for (FocusState.Habit h : state.habits.values()) h.createdMs = 0L;
                yield "已跳过所有待办与习惯冷静期";
            }
            case "reset_first_free" -> {
                state.freeConfigUsedKeys.clear();
                yield "已重置全部配置首次免费机会";
            }
            case "mock_early_sleep_reward" -> {
                state.earlySleepDays.remove(todayStr);
                state.earlySleepFailed.remove(todayStr);
                state.earlySleepPendingClaimDate = todayStr;
                state.earlySleepPendingRewardMinutes = Math.max(FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES,
                        Math.min(FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES, state.earlySleepRewardMinutes));
                yield "已生成今日早睡待领奖励";
            }
            case "seed_redeemables" -> {
                state.debugSeedRedeemables(now, zone);
                yield "已注入多源待兑换奖励（自律/早睡/步数）";
            }
            case "reset_guides" -> {
                state.resetAllGuides();
                yield "已重置全部新手引导";
            }
            case "complete_all_guides" -> {
                state.completedGuides.addAll(FocusState.ALL_GUIDE_KEYS);
                yield "已标记全部新手引导为完成";
            }
            case "set_daily_caps" -> {
                if (cmd.has("todoDailyCapMinutes")) {
                    state.todoDailyCapMinutes = clamp(cmd.optInt("todoDailyCapMinutes", state.todoDailyCapMinutes), 5, 480);
                }
                if (cmd.has("habitDailyCapMinutes")) {
                    state.habitDailyCapMinutes = clamp(cmd.optInt("habitDailyCapMinutes", state.habitDailyCapMinutes), 5, 480);
                }
                if (cmd.has("stepDailyCapMinutes")) {
                    state.stepDailyCapMinutes = clamp(cmd.optInt("stepDailyCapMinutes", state.stepDailyCapMinutes), 5, 480);
                }
                yield "每日兑换上限已更新";
            }
            case "set_today_metrics" -> {
                FocusState.Day day = state.day(todayStr);
                if (cmd.has("steps")) {
                    int steps = Math.max(0, cmd.optInt("steps", day.steps));
                    day.steps = steps;
                    if (day.stepsClaimed > steps) day.stepsClaimed = steps;
                }
                if (cmd.has("offlineUnredeemedMinutes")) {
                    long mins = Math.max(0L, cmd.optLong("offlineUnredeemedMinutes", 0L));
                    state.offlineUnredeemedMs = mins * FocusState.MINUTE;
                }
                if (cmd.has("signedIn")) {
                    day.signedIn = cmd.optBoolean("signedIn", day.signedIn);
                }
                yield "今日行为指标已更新";
            }
            case "set_sleep_config" -> {
                if (cmd.has("sleepStart")) {
                    state.sleepStart = clamp(cmd.optInt("sleepStart", state.sleepStart), 0, 1439);
                }
                if (cmd.has("sleepEnd")) {
                    state.sleepEnd = clamp(cmd.optInt("sleepEnd", state.sleepEnd), 0, 1439);
                }
                if (cmd.has("earlySleepRewardMinutes")) {
                    state.earlySleepRewardMinutes = clamp(
                            cmd.optInt("earlySleepRewardMinutes", state.earlySleepRewardMinutes),
                            FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES, FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES);
                }
                if (cmd.has("bedtime")) {
                    boolean want = cmd.optBoolean("bedtime", state.bedtime);
                    if (want && !state.bedtime) {
                        state.enableBedtime(now, zone);
                    } else if (!want && state.bedtime) {
                        state.bedtime = false;
                        state.sleepTargetEndMs = 0L;
                        state.sleepLockBypassEndMs = 0L;
                    }
                }
                yield "早睡锁机配置已更新";
            }
            case "set_appearance" -> applyAppearance(state, cmd);
            case "unlock_all_shop_items" -> {
                unlockAllShopItems(state);
                yield "已解锁全部主题、存钱罐皮肤与兑换动效";
            }
            case "set_toggles" -> {
                if (cmd.has("hapticFeedback")) state.hapticFeedback = cmd.optBoolean("hapticFeedback", state.hapticFeedback);
                if (cmd.has("timeAwarenessBar")) state.timeAwarenessBar = cmd.optBoolean("timeAwarenessBar", state.timeAwarenessBar);
                if (cmd.has("layFlatAuraEffect")) state.layFlatAuraEffect = cmd.optBoolean("layFlatAuraEffect", state.layFlatAuraEffect);
                if (cmd.has("themeAtmosphereMotion")) state.themeAtmosphereMotion = cmd.optBoolean("themeAtmosphereMotion", state.themeAtmosphereMotion);
                if (cmd.has("vaultCardCollapsed")) state.vaultCardCollapsed = cmd.optBoolean("vaultCardCollapsed", state.vaultCardCollapsed);
                if (cmd.has("floatingBall")) state.floatingBall = cmd.optBoolean("floatingBall", state.floatingBall);
                if (cmd.has("guardSettingsDuringFocus")) state.guardSettingsDuringFocus = cmd.optBoolean("guardSettingsDuringFocus", state.guardSettingsDuringFocus);
                if (cmd.has("gardenerCompanion")) state.gardenerCompanion = cmd.optBoolean("gardenerCompanion", state.gardenerCompanion);
                if (cmd.has("orchardGardener")) state.setOrchardGardener(cmd.optString("orchardGardener", state.orchardGardener));
                yield "功能开关已更新";
            }
            case "set_abstinence_progress" -> {
                String id = cmd.optString("id", "");
                FocusState.Abstinence a = state.abstinences.get(id);
                if (a == null) throw new IllegalArgumentException("未找到戒断项目: " + id);
                float progress = (float) Math.max(0.0, Math.min(1.0, cmd.optDouble("progress", 0.0)));
                applyAbstinenceProgress(state, a, progress, now);
                boolean guarded = cmd.optBoolean("guarded", false);
                a.rewardGuardUntilMs = guarded ? (now + 2L * 60L * FocusState.MINUTE) : 0L;
                a.rewardClaimed = cmd.optBoolean("rewardClaimed", false);
                yield "已更新「" + a.name + "」成长进度至 " + Math.round(progress * 100f) + "%";
            }
            case "set_abstinence_species" -> {
                String id = cmd.optString("id", "");
                FocusState.Abstinence a = state.abstinences.get(id);
                if (a == null) throw new IllegalArgumentException("未找到戒断项目: " + id);
                String sp = cmd.optString("species", a.resolvedTreeSpecies());
                a.treeSpecies = FocusState.normalizeTreeSpecies(sp, a.targetHours);
                yield "已将「" + a.name + "」树种切换为 " + TreeCatalog.of(a.treeSpecies).name();
            }
            case "add_abstinence" -> {
                if (!state.canAddAbstinence()) {
                    throw new IllegalArgumentException("最多同时开启 " + FocusState.MAX_ACTIVE_ABSTINENCES + " 个戒断目标");
                }
                String name = cmd.optString("name", "").trim();
                if (name.isEmpty()) throw new IllegalArgumentException("戒断名称不能为空");
                int targetHours = clamp(cmd.optInt("targetHours", 24), 1, 8760);
                int rewardMinutes = clamp(cmd.optInt("rewardMinutes", 10), 5, FocusState.MAX_ABSTINENCE_UI_REWARD_MINUTES);
                String species = FocusState.normalizeTreeSpecies(cmd.optString("species", ""), targetHours);
                String reason = cmd.optString("reason", "");
                float progress = (float) Math.max(0.0, Math.min(1.0, cmd.optDouble("progress", 0.0)));
                String id = UUID.randomUUID().toString();
                state.addAbstinenceTracked(id, name, now, targetHours, rewardMinutes,
                        reason, 0.0, 0, null, now, species);
                FocusState.Abstinence created = state.abstinences.get(id);
                if (created != null && progress > 0f) {
                    applyAbstinenceProgress(state, created, progress, now);
                    created.rewardGuardUntilMs = 0L;
                }
                yield "已种下「" + name + "」（" + TreeCatalog.of(species).name() + "）";
            }
            case "delete_abstinence" -> {
                String id = cmd.optString("id", "");
                FocusState.Abstinence removed = state.abstinences.remove(id);
                if (removed == null) throw new IllegalArgumentException("未找到戒断项目: " + id);
                yield "已移除「" + removed.name + "」";
            }
            case "set_orchard_stats" -> {
                for (String spId : FocusState.TREE_SPECIES_IDS) {
                    String key = spId + "Harvested";
                    if (cmd.has(key)) {
                        state.harvestedTrees.put(spId, Math.max(0, cmd.optInt(key, 0)));
                    }
                }
                if (cmd.has("totalUrgeResistedCount")) {
                    state.totalUrgeResistedCount = Math.max(0, cmd.optInt("totalUrgeResistedCount", 0));
                }
                yield "果园累计收获与抵御冲动次数已更新";
            }
            case "set_lock_scene_time" -> {
                int minuteOfDay = cmd.optInt("minuteOfDay", -1);
                OrchardLockTime.debugMinuteOfDay = (minuteOfDay >= 0 && minuteOfDay < 1440) ? minuteOfDay : -1;
                yield OrchardLockTime.debugMinuteOfDay < 0
                        ? "锁机场景时间已恢复为设备实时时间"
                        : "锁机场景时间已设为 " + String.format(java.util.Locale.ROOT, "%02d:%02d",
                                minuteOfDay / 60, minuteOfDay % 60);
            }
            default -> throw new IllegalArgumentException("未知调试指令: " + action);
        };

        store.save();
        TimerReceiver.changed(ctx);
        FocusService.refreshConnected();
        MainActivity.notifyDebugChanged(false, nav, detailId);
        return msg;
    }

    private static void applyRateMode(FocusState state, FocusState.RateMode target, String todayStr) {
        if (target == FocusState.RateMode.INDULGENT) {
            if (state.rateMode.isNormal()) state.previousMode = state.rateMode;
            state.rateMode = FocusState.RateMode.INDULGENT;
            state.indulgentActiveDate = todayStr;
            state.layFlatActiveDate = "";
        } else if (target == FocusState.RateMode.LAY_FLAT) {
            if (state.rateMode.isNormal()) state.previousMode = state.rateMode;
            state.rateMode = FocusState.RateMode.LAY_FLAT;
            state.layFlatActiveDate = todayStr;
            state.indulgentActiveDate = "";
        } else {
            state.rateMode = target;
            state.previousMode = target;
            state.indulgentActiveDate = "";
            state.layFlatActiveDate = "";
        }
        state.syncLegacyPercents();
    }

    private static String applyAppearance(FocusState state, JSONObject cmd) {
        if (cmd.has("themeMode")) {
            int tm = cmd.optInt("themeMode", state.themeMode);
            if (tm == FocusState.THEME_SYSTEM || tm == FocusState.THEME_LIGHT || tm == FocusState.THEME_DARK) {
                state.themeMode = tm;
            }
        }
        if (cmd.has("colorTheme")) {
            int palette = cmd.optInt("colorTheme", state.colorTheme);
            for (ShopCatalog.AppTheme theme : ShopCatalog.appThemes()) {
                if (theme.palette() == palette) {
                    if (!state.isShopItemOwned(theme.id())) state.ownedShopItems.add(theme.id());
                    state.setColorTheme(palette);
                    break;
                }
            }
        }
        if (cmd.has("equippedPiggySkin")) {
            ShopCatalog.PiggySkinPalette skin = ShopCatalog.piggySkin(cmd.optString("equippedPiggySkin", "default"));
            if (skin.costMinutes() > 0) state.ownedShopItems.add(skin.id());
            state.equipPiggySkin(skin.id());
        }
        if (cmd.has("equippedRedeemEffect")) {
            ShopCatalog.RedeemEffectPalette fx = ShopCatalog.redeemEffect(cmd.optString("equippedRedeemEffect", "default"));
            if (fx.costMinutes() > 0) state.ownedShopItems.add(fx.id());
            state.equipRedeemEffect(fx.id());
        }
        return "外观与主题已实时应用";
    }

    private static void unlockAllShopItems(FocusState state) {
        for (ShopCatalog.AppTheme theme : ShopCatalog.appThemes()) {
            if (theme.costMinutes() > 0) state.ownedShopItems.add(theme.id());
        }
        for (ShopCatalog.PiggySkinPalette skin : ShopCatalog.piggySkins()) {
            if (skin.costMinutes() > 0) state.ownedShopItems.add(skin.id());
        }
        for (ShopCatalog.RedeemEffectPalette fx : ShopCatalog.redeemEffects()) {
            if (fx.costMinutes() > 0) state.ownedShopItems.add(fx.id());
        }
        state.shopItemPaidMinutes.clear();
    }

    private static void applyAbstinenceProgress(FocusState state, FocusState.Abstinence a, float progress, long now) {
        long targetMs = state.abstinenceTargetMs(a);
        if (progress >= 1.0f) {
            long elapsed = targetMs + FocusState.MINUTE;
            a.startedMs = now - elapsed;
            a.stageStartedMs = a.startedMs;
            a.longestMs = Math.max(a.longestMs, elapsed);
        } else {
            long elapsed = Math.min(Math.max(0L, targetMs - FocusState.MINUTE),
                    Math.round(targetMs * (double) Math.max(0f, progress)));
            a.startedMs = now - elapsed;
            a.stageStartedMs = a.startedMs;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
