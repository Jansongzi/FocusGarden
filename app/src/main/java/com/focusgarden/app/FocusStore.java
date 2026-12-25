package com.focusgarden.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

final class FocusStore {
    private static FocusStore instance;
    private GuardMonitor monitor;

    void sampleGuard() {
        if (monitor != null) monitor.run();
    }
    FocusState state;
    private final Context appContext;
    private final SharedPreferences preferences;

    private final LocalSnapshots snapshots;
    private String baseDay = "";
    private long fullTime;
    private EarlyWakeChallenge.Plan walkingPlan;
    private FocusState.RateMode baseMode;
    private boolean protectedState, dismissed;
    private String recoveryNotice;

    static synchronized FocusStore get(Context context) {
        if (instance == null) {
            instance = new FocusStore(context.getApplicationContext());
            if (!instance.appContext.getPackageName().endsWith(".storagecheck"))
                instance.monitor = new GuardMonitor(instance, instance.appContext);
        }
        return instance;
    }

    private FocusStore(Context context) {
        this.appContext = context.getApplicationContext();
        preferences = preferences(appContext);
        snapshots = new LocalSnapshots(appContext, preferences);
        if (snapshots.fresh(context)) {
            state = emptyState();
            state.applyFreshInstallDefaults(System.currentTimeMillis(), ZoneId.systemDefault());
            preferences.edit().putBoolean("offer_backup_restore", true).apply();
            save();
            return;
        }
        if (open(preferences, false)) return;
        for (var copy : snapshots.newestFirst()) {
            if (copy.contains("state") && open(copy, true)) return;
        }
        // Never let onResume, services or scheduled exports replace unreadable data.
        state = emptyState();
        protectedState = true;
    }

    private FocusState emptyState() {
        FocusState fresh = new FocusState();
        fresh.guard.beforeSettlement = () -> {
            if (monitor != null) monitor.sampleForSettlement();
        };
        fresh.indulgentLockPermissions = () -> KeepAliveManager.hasIndulgentLockPermissions(appContext);
        return fresh;
    }

    private boolean open(SharedPreferences source, boolean fallback) {
        try {
            var entry = LocalSnapshots.read(source);
            if (fallback && preferences.contains("image_generation")
                    && !entry.images().equals(preferences.getString("image_generation", ""))) return false;
            JSONObject root = entry.parse();
            boolean brokenCounters = false;
            try {
                snapshots.merge(entry, root);
            } catch (JSONException | RuntimeException e) {
                Log.w("FocusStore", "Ignoring damaged counters", e);
                root = entry.parse();
                brokenCounters = true;
            }
            FocusState candidate = emptyState();
            boolean migrate = load(root, candidate, imageDirectory(appContext, entry.images()));
            migrate |= candidate.migrateLegacySober(System.currentTimeMillis(), ZoneId.systemDefault());
            if (fallback) {
                // Preserve the original payload separately before repairing the primary.
                Object original = preferences.getAll().get("state");
                if (original instanceof String raw && !appContext.getSharedPreferences("focus_damaged", 0)
                        .edit().putString("state", raw).commit()) return false;
                entry.write(preferences.edit()).remove("offer_backup_restore").apply();
            }
            state = candidate;
            baseDay = state.lastResetDate;
            baseMode = state.rateMode;
            walkingPlan = null;
            fullTime = entry.time();
            if (entry.id().isEmpty()) {
                if (!snapshots.mirror(entry, true)) {
                    protectedState = true;
                    return true;
                }
                if (state.lastResetDate.isEmpty()) state.lastResetDate = FocusState.today().toString();
                if (state.firstSeenMs <= 0) state.recordHeartbeat(System.currentTimeMillis());
            }
            if (fallback || brokenCounters) recoveryNotice = "本机存档异常，已恢复可用快照，请核对最近的余额和记录。";
            if (fallback || brokenCounters || migrate || entry.id().isEmpty()) save();
            return true;
        } catch (JSONException | RuntimeException e) {
            Log.e("FocusStore", "Could not read saved state", e);
            return false;
        }
    }

    boolean protectedState() { return protectedState; }

    String takeRecoveryNotice() {
        String notice = recoveryNotice;
        recoveryNotice = null;
        return notice;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("focus_garden", Context.MODE_PRIVATE);
    }

    static File imageDirectory(Context context) {
        return imageDirectory(context, preferences(context).getString("image_generation", ""));
    }

    private static File imageDirectory(Context context, String generation) {
        return generation.isEmpty() ? context.getFilesDir() : new File(context.getFilesDir(), generation);
    }

    record SavedSnapshot(String stateJson, long capturedAt, File imageDirectory) {}

    static SavedSnapshot savedSnapshot(Context context) throws JSONException {
        FocusStore store = get(context);
        if (store.protectedState) throw new JSONException("Local snapshot unavailable");
        var entry = LocalSnapshots.read(store.preferences);
        JSONObject root = entry.parse();
        long time = store.snapshots.merge(entry, root);
        return new SavedSnapshot(root.toString(), time, imageDirectory(context, entry.images()));
    }

    boolean shouldOfferRestore() {
        return protectedState ? !dismissed : preferences.getBoolean("offer_backup_restore", false);
    }

    void dismissRestoreOffer() {
        if (protectedState) dismissed = true;
        else preferences.edit().remove("offer_backup_restore").apply();
    }

    static FocusState decodeBackup(JSONObject root, File images) throws JSONException {
        if (root.getLong("credit") < 0 || root.getLong("vaultMs") < 0
                || root.getLong("vaultMs") > FocusState.MAX_VAULT_MS || root.getLong("firstSeenMs") <= 0) {
            throw new JSONException("Invalid backup balances");
        }
        LocalDate.parse(root.getString("lastResetDate"));
        root.getJSONObject("days");
        root.getJSONObject("rules");
        root.getJSONObject("areaCheckIn");
        root.getJSONArray("earlyWake");
        FocusState restored = new FocusState();
        load(root, restored, images);
        return restored;
    }

    boolean restoreBackup(FocusState restored, long capturedAt, File images, long now, ZoneId zone)
            throws IOException, JSONException {
        long lastCapture = preferences.getLong("last_restored_capture", 0L);
        if (!FocusBackupRestore.canRestore(state, restored, capturedAt, lastCapture, now)) return false;
        FocusBackupRestore.prepare(restored, now, zone);
        String restoredJson = encode(restored).toString();
        var replacement = new LocalSnapshots.Entry(restoredJson, UUID.randomUUID().toString(),
                now, images.getName(), capturedAt);
        var previous = preferences.getAll();
        if (!replacement.write(preferences.edit()).remove("offer_backup_restore").commit()) {
            var undo = preferences.edit().clear();
            previous.forEach((key, value) -> {
                if (value instanceof String v) undo.putString(key, v);
                else if (value instanceof Long v) undo.putLong(key, v);
                else if (value instanceof Boolean v) undo.putBoolean(key, v);
            });
            undo.apply();
            throw new IOException("Cannot commit restored data");
        }
        snapshots.mirror(replacement, true);
        baseDay = restored.lastResetDate;
        baseMode = restored.rateMode;
        walkingPlan = null;
        fullTime = now;
        protectedState = false;
        restored.guard.beforeSettlement = state.guard.beforeSettlement;
        restored.indulgentLockPermissions = state.indulgentLockPermissions;
        state = restored;
        return true;
    }

    private static boolean load(JSONObject root, FocusState state, File images) throws JSONException {
        JSONObject lock = root.optJSONObject("ruleLock");
        JSONArray items = lock == null ? null : lock.optJSONArray("items");
        EnumSet<RuleLock.Item> locked = EnumSet.noneOf(RuleLock.Item.class);
        for (int i = 0; items != null && i < items.length(); i++) {
            RuleLock.Item item = RuleLock.Item.fromName(items.optString(i));
            if (item != null) locked.add(item);
        }
        long lockStarted = lock == null ? 0L : lock.optLong("startedAtMs");
        long lockUntil = lock == null ? 0L : lock.optLong("untilMs");
        int lockTotalDays = lock == null ? 0 : lock.optInt("totalDays");
        JSONObject itemDeadlinesJson = lock == null ? null : lock.optJSONObject("itemDeadlines");
        JSONObject itemStartsJson = lock == null ? null : lock.optJSONObject("itemStarts");
        if (itemDeadlinesJson != null && itemDeadlinesJson.length() > 0) {
            java.util.EnumMap<RuleLock.Item, Long> deadlines = new java.util.EnumMap<>(RuleLock.Item.class);
            java.util.EnumMap<RuleLock.Item, Long> starts = new java.util.EnumMap<>(RuleLock.Item.class);
            for (Iterator<String> it = keys(itemDeadlinesJson); it.hasNext();) {
                String k = it.next();
                RuleLock.Item item = RuleLock.Item.fromName(k);
                long d = itemDeadlinesJson.optLong(k);
                if (item != null && d > 0L) deadlines.put(item, d);
            }
            if (itemStartsJson != null) {
                for (Iterator<String> it = keys(itemStartsJson); it.hasNext();) {
                    String k = it.next();
                    RuleLock.Item item = RuleLock.Item.fromName(k);
                    long s = itemStartsJson.optLong(k);
                    if (item != null && s > 0L) starts.put(item, s);
                }
            }
            state.ruleLock.restorePerItem(lockStarted, lockUntil, lockTotalDays, starts, deadlines);
        } else {
            state.ruleLock.restore(lockStarted, lockUntil, lockTotalDays, locked);
        }
        JSONArray schemesArr = root.optJSONArray("ruleLockSchemes");
        if (schemesArr != null) {
            state.ruleLockSchemes.clear();
            for (int i = 0; i < schemesArr.length() && state.ruleLockSchemes.size() < RuleLock.MAX_CUSTOM_SCHEMES; i++) {
                JSONObject sObj = schemesArr.optJSONObject(i);
                if (sObj == null) continue;
                String sId = sObj.optString("id", "");
                String sName = sObj.optString("name", "");
                int sDefaultDays = sObj.optInt("defaultDays", 7);
                JSONObject sItemsObj = sObj.optJSONObject("items");
                java.util.EnumMap<RuleLock.Item, Integer> sMap = new java.util.EnumMap<>(RuleLock.Item.class);
                if (sItemsObj != null) {
                    for (Iterator<String> it = keys(sItemsObj); it.hasNext();) {
                        String k = it.next();
                        RuleLock.Item item = RuleLock.Item.fromName(k);
                        if (item != null) sMap.put(item, sItemsObj.optInt(k, sDefaultDays));
                    }
                }
                if (!sId.isEmpty() && !sName.isEmpty() && !sMap.isEmpty()) {
                    state.ruleLockSchemes.add(new RuleLock.CustomScheme(sId, sName, sDefaultDays, sMap));
                }
            }
        }

        boolean isFreshInstall = root.length() == 0 || (!root.has("credit") && root.optLong("firstSeenMs") == 0L);
        if (isFreshInstall) {
            state.applyFreshInstallDefaults(System.currentTimeMillis(), java.time.ZoneId.systemDefault());
            return true;
        }
        boolean legacyBeforeOnboarding = !root.has("completedGuides");
        boolean needSave = false;
        state.creditMs = root.optLong("credit");
        state.creditRemainder = root.optInt("creditRemainder");
        state.vaultMs = root.optLong("vaultMs");
        state.vaultStepMinutes = root.optInt("vaultStepMinutes", 10);
        if (root.has("vaultExpansionCount")) {
            state.vaultExpansionCount = Math.max(0, Math.min(FocusState.MAX_VAULT_EXPANSION_COUNT,
                    root.optInt("vaultExpansionCount", 0)));
        } else if (state.vaultMs > FocusState.INITIAL_VAULT_MINUTES * FocusState.MINUTE) {
            long extraMs = state.vaultMs - FocusState.INITIAL_VAULT_MINUTES * FocusState.MINUTE;
            long stepMs = FocusState.VAULT_EXPANSION_STEP_MINUTES * FocusState.MINUTE;
            int needed = (int) ((extraMs + stepMs - 1L) / stepMs);
            state.vaultExpansionCount = Math.max(0, Math.min(FocusState.MAX_VAULT_EXPANSION_COUNT, needed));
        } else {
            state.vaultExpansionCount = 0;
        }
        state.vaultExpandCards = Math.max(0, Math.min(
                FocusState.MAX_VAULT_EXPANSION_COUNT - state.vaultExpansionCount,
                root.optInt("vaultExpandCards", 0)));
        state.indulgentPaidMinutes = Math.max(0, Math.min(
                FocusState.INDULGENT_INSTALLMENT_TOTAL_MINUTES - 1,
                root.optInt("indulgentPaidMinutes", 0)));

        state.ownedShopItems.clear();
        JSONArray ownedArr = root.optJSONArray("ownedShopItems");
        if (ownedArr != null) {
            for (int i = 0; i < ownedArr.length(); i++) {
                String oid = ownedArr.optString(i);
                if (!oid.isEmpty() && !oid.startsWith("liquid_")) state.ownedShopItems.add(oid);
            }
        }
        if (legacyBeforeOnboarding) {
            state.ownedShopItems.add(ShopCatalog.DEFAULT_APP_THEME);
        }
        state.shopItemPaidMinutes.clear();
        JSONObject shopPaidObj = root.optJSONObject("shopItemPaidMinutes");
        if (shopPaidObj != null) {
            for (var it = shopPaidObj.keys(); it.hasNext(); ) {
                String key = it.next();
                int paid = shopPaidObj.optInt(key, 0);
                ShopCatalog.PermanentEntry entry = ShopCatalog.findPermanentItem(key);
                if (entry != null && entry.supportsInstallment() && !state.isShopItemOwned(key) && paid > 0) {
                    state.shopItemPaidMinutes.put(key, Math.min(paid, entry.costMinutes() - 1));
                }
            }
        }
        String skin = root.optString("equippedPiggySkin", "default");
        state.equippedPiggySkin = state.isShopItemOwned(skin) ? ShopCatalog.piggySkin(skin).id() : "default";
        String effect = root.optString("equippedRedeemEffect", "default");
        state.equippedRedeemEffect = state.isShopItemOwned(effect) ? ShopCatalog.redeemEffect(effect).id() : "default";
        state.gardenerCompanion = root.optBoolean("gardenerCompanion", true);
        state.setOrchardGardener(root.optString("orchardGardener", FocusState.GARDENER_DORO));

        state.rateMode = FocusState.RateMode.fromName(
                root.optString("rateMode", FocusState.RateMode.MODERATE.name()));
        state.previousMode = FocusState.RateMode.fromName(
                root.optString("previousMode", state.rateMode.name()));
        if (!state.previousMode.isNormal()) {
            state.previousMode = FocusState.RateMode.MODERATE;
        }
        state.modeSwitchDate = root.optString("modeSwitchDate", "");
        state.indulgentActiveDate = root.optString("indulgentActiveDate", "");
        state.layFlatActiveDate = root.optString("layFlatActiveDate", "");
        state.indulgentPasses = Math.max(0, Math.min(FocusState.MAX_INDULGENT_CARDS, root.optInt("indulgentPasses", 0)));
        state.pendingIndulgentRewards = Math.max(0, root.optInt("pendingIndulgentRewards", 0));
        state.layFlatCards = Math.max(0, Math.min(FocusState.MAX_LAY_FLAT_CARDS, root.optInt("layFlatCards", 0)));
        state.disciplinedProgress = Math.max(0, root.optInt("disciplinedProgress", 0));
        state.normalizeIndulgentProgress();
        state.totalDisciplineSessions = Math.max(0, root.optInt("totalDisciplineSessions", 0));
        state.lastResetDate = root.optString("lastResetDate", "");
        state.syncLegacyPercents();

        JSONArray discDays = root.optJSONArray("disciplinedDays");
        if (discDays != null) {
            for (int i = 0; i < discDays.length(); i++) {
                String d = discDays.optString(i);
                if (!d.isEmpty()) state.disciplinedDays.add(d);
            }
        }
        state.bedtime = root.optBoolean("bedtime");
        readEarlyWake(root.optJSONArray("earlyWake"), state.earlyWake);
        readEarlyWakeFixed(root.optJSONObject("earlyWakeFixed"), state.earlyWake);
        readAreaCheckIn(root.optJSONObject("areaCheckIn"), state.areaCheckIn);
        JSONArray wakeDates = root.optJSONArray("earlySleepWakeDates");
        if (wakeDates != null) {
            for (int i = 0; i < wakeDates.length(); i++) {
                String day = wakeDates.optString(i);
                if (!day.isEmpty()) state.earlySleepWakeDates.add(day);
            }
        }
        state.acknowledgedSleepProtectionEnd = root.optLong("acknowledgedSleepProtectionEnd");
        state.pendingLearningMs = Math.max(0L, root.optLong("pendingLearningMs"));
        int rawSleepStart = root.optInt("sleepStart", 1380);
        int rawSleepEnd = root.optInt("sleepEnd", 420);
        int[] normSleep = FocusState.normalizeSleepSchedule(rawSleepStart, rawSleepEnd);
        state.sleepStart = normSleep[0];
        state.sleepEnd = normSleep[1];
        if ((root.has("sleepStart") && state.sleepStart != rawSleepStart)
                || (root.has("sleepEnd") && state.sleepEnd != rawSleepEnd)) {
            needSave = true;
        }
        state.sleepTargetEndMs = Math.max(0L, root.optLong("sleepTargetEndMs", 0L));
        if (state.bedtime && state.sleepTargetEndMs == 0L) {
            state.sleepTargetEndMs = state.computeNextSleepEndMs(
                    System.currentTimeMillis(), java.time.ZoneId.systemDefault());
        }
        state.bedtimeSuspendedOn = root.optString("bedtimeSuspendedOn", "");
        JSONArray allowlist = root.optJSONArray("globalAllowlist");
        if (allowlist != null) for (int i = 0; i < allowlist.length(); i++) {
            String pkg = allowlist.optString(i);
            if (!pkg.isBlank()) state.globalAllowlist.add(pkg);
        }
        state.sleepLockBypassEndMs = Math.max(0L, root.optLong("sleepLockBypassEndMs", 0L));
        state.earlySleepPendingClaimDate = root.optString("earlySleepPendingClaimDate", "");
        int rawEarlySleepReward = root.optInt("earlySleepRewardMinutes", FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES);
        state.earlySleepRewardMinutes = Math.max(FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES,
                Math.min(FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES, rawEarlySleepReward));
        if (root.has("earlySleepRewardMinutes") && state.earlySleepRewardMinutes != rawEarlySleepReward) {
            needSave = true;
        }
        int rawPendingSleepReward = root.optInt("earlySleepPendingRewardMinutes", 0);
        state.earlySleepPendingRewardMinutes = rawPendingSleepReward <= 0 ? 0
                : Math.max(FocusState.MIN_EARLY_SLEEP_REWARD_MINUTES,
                        Math.min(FocusState.MAX_EARLY_SLEEP_REWARD_MINUTES, rawPendingSleepReward));
        if (root.has("earlySleepPendingRewardMinutes") && state.earlySleepPendingRewardMinutes != rawPendingSleepReward) {
            needSave = true;
        }
        int rawTodoCap = root.optInt("todoDailyCapMinutes", 30);
        state.todoDailyCapMinutes = FocusState.clampDailyCap(rawTodoCap, FocusState.MAX_TODO_DAILY_CAP_MINUTES);
        if (root.has("todoDailyCapMinutes") && state.todoDailyCapMinutes != rawTodoCap) needSave = true;
        int rawHabitCap = root.optInt("habitDailyCapMinutes", 25);
        state.habitDailyCapMinutes = FocusState.clampDailyCap(rawHabitCap, FocusState.MAX_DAILY_CAP_MINUTES);
        if (root.has("habitDailyCapMinutes") && state.habitDailyCapMinutes != rawHabitCap) needSave = true;
        loadGuard(root.optJSONObject("guardHistory"), state.guard);
        state.screenRest.load(root.optJSONObject("screenRest"));
        int rawStepCap = root.optInt("stepDailyCapMinutes", 30);
        state.stepDailyCapMinutes = FocusState.clampDailyCap(rawStepCap, FocusState.MAX_DAILY_CAP_MINUTES);
        if (root.has("stepDailyCapMinutes") && state.stepDailyCapMinutes != rawStepCap) needSave = true;
        state.themeMode = Math.max(0, Math.min(2, root.optInt("themeMode", FocusState.THEME_SYSTEM)));
        state.appLanguage = AppLanguage.clamp(root.optInt("appLanguage", FocusState.LANG_ZH_CN));
        int defaultPalette = legacyBeforeOnboarding ? FocusState.PALETTE_BLUE : FocusState.PALETTE_SAGE;
        int savedPalette = root.optInt("colorTheme", defaultPalette);
        if (!state.setColorTheme(savedPalette)) {
            state.colorTheme = FocusState.PALETTE_SAGE;
        }
        state.completedGuides.clear();
        if (legacyBeforeOnboarding) {
            state.markAllGuidesCompleted();
            needSave = true;
        } else {
            JSONArray guidesArr = root.optJSONArray("completedGuides");
            if (guidesArr != null) {
                for (int i = 0; i < guidesArr.length(); i++) {
                    String g = guidesArr.optString(i);
                    if (!g.isEmpty()) state.completedGuides.add(g);
                }
            }
        }
        JSONArray freeKeys = root.optJSONArray("freeConfigUsedKeys");
        if (freeKeys != null) {
            for (int i = 0; i < freeKeys.length(); i++) {
                String k = freeKeys.optString(i);
                if (!k.isEmpty()) state.freeConfigUsedKeys.add(k);
            }
        }

        state.presetWork = root.optInt("presetWork", 25);
        state.pomodoroWork = root.optInt("pomodoroWork", 25);
        state.pomodoroRest = root.optInt("pomodoroRest", 5);
        state.pomodoroRounds = root.optInt("pomodoroRounds", 4);
        JSONObject customCategories = root.optJSONObject("customDisciplineCategories");
        for (Iterator<String> c = keys(customCategories); c.hasNext();) {
            String id = c.next();
            String name = customCategories.optString(id).trim();
            if (id.startsWith("custom-") && !name.isEmpty()) state.customDisciplineCategories.put(id, name);
        }
        JSONObject customCategoryIcons = root.optJSONObject("customDisciplineCategoryIcons");
        for (Iterator<String> c = keys(customCategoryIcons); c.hasNext();) {
            String id = c.next();
            String icon = customCategoryIcons.optString(id).trim();
            if (state.customDisciplineCategories.containsKey(id) && !icon.isEmpty()) {
                state.customDisciplineCategoryIcons.put(id, icon);
            }
        }
        JSONArray archivedCategories = root.optJSONArray("archivedDisciplineCategories");
        if (archivedCategories != null) {
            for (int i = 0; i < archivedCategories.length(); i++) {
                String id = archivedCategories.optString(i);
                if (state.customDisciplineCategories.containsKey(id)) state.archivedDisciplineCategories.add(id);
            }
        }
        state.phaseEnd = root.optLong("phaseEnd");
        state.phaseRewardCursor = root.optLong("phaseRewardCursor");
        state.phaseDuration = root.optLong("phaseDuration");
        state.phaseEligibleMs = root.optLong("phaseEligibleMs");
        state.pausedRemaining = root.optLong("pausedRemaining");
        state.workMinutes = root.optInt("workMinutes");
        state.restMinutes = root.optInt("restMinutes");
        state.roundsLeft = root.optInt("roundsLeft");
        state.inBreak = root.optBoolean("inBreak");
        state.countdownCategory = state.disciplineCategory(root.optString("countdownCategory"));

        state.offlineSessionStarted = root.optLong("offlineSessionStarted", 0L);
        state.offlineStartMs = root.optLong("offlineStartMs");
        state.offlineAccumulatedMs = root.optLong("offlineAccumulatedMs");
        state.offlineSessionPaused = root.optBoolean("offlineSessionPaused", state.offlineAccumulatedMs > 0L);
        state.offlineEligibleAccumulatedMs = root.optLong("offlineEligibleAccumulatedMs", state.offlineAccumulatedMs);
        state.offlineUnredeemedMs = root.optLong("offlineUnredeemedMs");
        state.stopwatchCategory = state.disciplineCategory(root.optString("stopwatchCategory"));

        state.soberSessionStarted = root.optLong("soberSessionStarted", 0L);
        state.soberStarted = root.optLong("soberStarted", 0L);
        state.soberUntil = root.optLong("soberUntil");
        state.soberPausedMs = Math.max(0L, root.optLong("soberPausedMs"));
        state.soberVaultPaid = Math.max(0L, root.optLong("soberVaultPaid"));
        state.soberPaidOn = root.optString("soberPaidOn", "");
        state.soberPackage = root.optString("soberPackage", "");
        state.soberApp = root.optString("soberApp", "");
        state.soberApps.clear();
        JSONObject soberAppsObj = root.optJSONObject("soberApps");
        for (Iterator<String> i = keys(soberAppsObj); i.hasNext();) {
            String pkg = i.next();
            if (pkg == null || pkg.isEmpty()) continue;
            String lbl = soberAppsObj.optString(pkg, "");
            state.soberApps.put(pkg, lbl.isEmpty() ? pkg : lbl);
        }
        if (state.soberApps.isEmpty() && !state.soberPackage.isEmpty()) {
            state.soberApps.put(state.soberPackage, state.soberApp.isEmpty() ? state.soberPackage : state.soberApp);
        }
        if (!state.soberApps.isEmpty()) {
            state.soberPackage = state.soberApps.keySet().iterator().next();
            state.soberApp = state.soberSummaryLabel();
        }
        JSONArray soberWindows = root.optJSONArray("soberWindows");
        if (soberWindows != null) {
            for (int i = 0; i < soberWindows.length(); i++) {
                JSONArray window = soberWindows.optJSONArray(i);
                if (window != null && window.optLong(0) > 0 && window.optLong(1) > window.optLong(0)) {
                    state.soberWindows.add(new FocusState.SoberWindow(window.optLong(0), window.optLong(1)));
                }
            }
        }

        int rawStepsPerReward = root.optInt("stepsPerReward", 2000);
        state.stepsPerReward = FocusState.normalizeStepsPerReward(rawStepsPerReward);
        if (root.has("stepsPerReward") && state.stepsPerReward != rawStepsPerReward) needSave = true;
        int rawStepReward = root.optInt("stepRewardMinutes", 5);
        state.stepRewardMinutes = FocusState.normalizeStepRewardMinutes(rawStepReward);
        if (root.has("stepRewardMinutes") && state.stepRewardMinutes != rawStepReward) needSave = true;
        state.stepBaselineDate = root.optString("stepBaselineDate", "");
        state.stepLastCounter = (float) root.optDouble("stepLastCounter", -1.0);
        state.stepBoot = root.optInt("stepBoot", -1);
        state.stepLastTimestamp = Math.max(0L, root.optLong("stepLastTimestamp", 0L));
        state.stepLastWallMs = Math.max(0L, root.optLong("stepLastWallMs", 0L));

        state.firstSeenMs = root.optLong("firstSeenMs");
        state.setupStartedMs = root.optLong("setupStartedMs", state.isGuideCompleted(FocusState.GUIDE_HOME) ? state.firstSeenMs : 0L);
        JSONObject breakdown = root.optJSONObject("learningByMode");
        if (breakdown != null) {
            for (var mode : FocusState.RateMode.values()) {
                long duration = breakdown.optLong(mode.name());
                if (duration > 0) state.learningByMode.put(mode.name(), duration);
            }
        }
        state.floatingBall = root.optBoolean("floatingBall");
        state.persistentNotification = root.optBoolean("persistentNotification", true);
        state.excludeFromRecents = root.optBoolean("excludeFromRecents");
        state.guardSettingsDuringFocus = root.optBoolean("guardSettingsDuringFocus");
        state.hapticFeedback = root.optBoolean("hapticFeedback", true);
        state.vaultCardCollapsed = root.optBoolean("vaultCardCollapsed", false);
        if (root.has("rewardsSeeded")) {
            state.rewardsSeeded = root.optBoolean("rewardsSeeded", true);
        } else if (!root.has("credit")) {
            state.rewardsSeeded = false;
        }
        state.freeLearningSlotUsed = root.optBoolean("freeLearningSlotUsed", false);
        state.freeHabitSlotUsed = root.optBoolean("freeHabitSlotUsed", false);
        state.totalUrgeResistedCount = Math.max(0, root.optInt("totalUrgeResistedCount", 0));
        state.archivedAbstinenceMs = Math.max(0L, root.optLong("archivedAbstinenceMs", 0L));
        state.archivedAbstinenceEarnedMinutes = Math.max(0, root.optInt("archivedAbstinenceEarnedMinutes", 0));
        state.harvestedTrees.clear();
        JSONObject harvestedObj = root.optJSONObject("harvestedTrees");
        for (Iterator<String> i = keys(harvestedObj); i.hasNext();) {
            String key = i.next();
            int count = harvestedObj.optInt(key, 0);
            if (key != null && !key.isEmpty() && count > 0) {
                state.harvestedTrees.put(key, count);
            }
        }

        state.timeAwarenessBar = root.optBoolean("timeAwarenessBar", true);
        state.layFlatAuraEffect = root.optBoolean("layFlatAuraEffect", true);
        state.themeAtmosphereMotion = root.optBoolean("themeAtmosphereMotion", true);
        loadBlockAppearances(root, state, images);
        String focusBg = root.optString("focusTimerBackgroundId", "");
        if (!state.setFocusTimerBackgroundId(focusBg)) {
            state.focusTimerBackgroundId = TimerAppearance.Mode.FOCUS.hasCustom(images)
                    ? FocusState.TIMER_BG_CUSTOM : FocusState.BUILTIN_FULL_1;
        }
        String purposeBg = root.optString("purposeTimerBackgroundId", "");
        if (!state.setPurposeTimerBackgroundId(purposeBg)) {
            state.purposeTimerBackgroundId = TimerAppearance.Mode.PURPOSE.hasCustom(images)
                    ? FocusState.TIMER_BG_CUSTOM : FocusState.BUILTIN_FULL_1;
        }
        String sleepBg = root.optString("sleepLockBackgroundId", "");
        if (!state.setSleepLockBackgroundId(sleepBg)) {
            state.sleepLockBackgroundId = TimerAppearance.Mode.SLEEP.hasCustom(images)
                    ? FocusState.TIMER_BG_CUSTOM : FocusState.SLEEP_BG_AURORA;
        }

        JSONArray earlySleep = root.optJSONArray("earlySleepDays");
        if (earlySleep != null) {
            for (int i = 0; i < earlySleep.length(); i++) {
                String d = earlySleep.optString(i);
                if (!d.isEmpty()) state.earlySleepDays.add(d);
            }
        }

        JSONArray earlyFailed = root.optJSONArray("earlySleepFailed");
        if (earlyFailed != null) {
            for (int i = 0; i < earlyFailed.length(); i++) {
                String d = earlyFailed.optString(i);
                if (!d.isEmpty()) state.earlySleepFailed.add(d);
            }
        }

        JSONArray beats = root.optJSONArray("heartbeats");
        if (beats != null) {
            for (int i = 0; i < beats.length(); i++) {
                long b = beats.optLong(i, -1L);
                if (b >= 0L) state.heartbeats.add(b);
            }
        }

        JSONArray hidden = root.optJSONArray("hiddenCards");
        if (hidden != null) {
            for (int i = 0; i < hidden.length(); i++) {
                String key = hidden.optString(i);
                if (!key.isEmpty() && !"flashcards".equals(key)) state.hiddenCards.add(key);
            }
        }

        JSONArray expandedRedeem = root.optJSONArray("expandedRedeemCards");
        state.expandedRedeemCards.clear();
        if (expandedRedeem != null) {
            for (int i = 0; i < expandedRedeem.length(); i++) {
                String key = expandedRedeem.optString(i);
                if (!key.isEmpty()) state.expandedRedeemCards.add(key);
            }
        }

        JSONObject rules = root.optJSONObject("rules");
        for (Iterator<String> i = keys(rules); i.hasNext();) {
            String pkg = i.next();
            JSONObject row = rules.getJSONObject(pkg);
            FocusState.Category category = "LEARNING".equals(row.optString("category"))
                    ? FocusState.Category.LEARNING : FocusState.Category.LIMITED;
            state.rules.put(pkg, new FocusState.Rule(row.optString("label", pkg), category));
        }
        if (state.globalAllowlist.removeIf(state::isLimitedPackage)) needSave = true;

        JSONObject habits = root.optJSONObject("habits");
        for (Iterator<String> i = keys(habits); i.hasNext();) {
            String id = i.next();
            JSONObject row = habits.getJSONObject(id);
            FocusState.Habit habit = new FocusState.Habit(
                    row.getString("name"),
                    row.optInt("reward"),
                    row.optString("checkedOn"),
                    row.optLong("createdMs", 0L));
            JSONArray checkIns = row.optJSONArray("checkIns");
            if (checkIns != null) {
                for (int index = 0; index < checkIns.length(); index++) {
                    String date = checkIns.optString(index);
                    if (!date.isEmpty()) habit.checkIns.add(date);
                }
            }
            state.habits.put(id, habit);
        }
        JSONObject abstinences = root.optJSONObject("abstinences");
        for (Iterator<String> i = keys(abstinences); i.hasNext();) {
            String id = i.next();
            JSONObject row = abstinences.getJSONObject(id);
            int rawAbsReward = row.optInt("rewardMinutes", 30);
            FocusState.Abstinence abs = new FocusState.Abstinence(
                    id,
                    row.optString("name", ""),
                    row.optLong("startedMs", System.currentTimeMillis()),
                    row.optInt("targetHours", 24),
                    rawAbsReward,
                    row.optInt("completedCount", 0),
                    row.optInt("relapseCount", 0),
                    row.optLong("longestMs", 0L),
                    row.optBoolean("rewardClaimed", false),
                    row.optString("reason", ""),
                    row.optDouble("dailySavingYuan", 0.0),
                    row.optInt("iconIndex", 0)
            );
            if (row.has("rewardMinutes") && abs.rewardMinutes != rawAbsReward) needSave = true;
            abs.extraTargetMinutes = Math.max(0, Math.min(abs.targetHours == 8760 ? 0 : 59, row.optInt("extraTargetMinutes")));
            abs.customReward = row.optString("customReward", "");
            abs.blockPrompt = row.optString("blockPrompt", "");
            abs.createdMs = row.optLong("createdMs", abs.startedMs);
            abs.rewardGuardUntilMs = Math.max(0L, row.optLong("rewardGuardUntilMs", 0L));
            if (row.has("totalEarnedMinutes")) {
                abs.totalEarnedMinutes = Math.max(0, row.optInt("totalEarnedMinutes", 0));
            }
            abs.urgeResistedCount = Math.max(0, row.optInt("urgeResistedCount", 0));
            abs.treeSpecies = FocusState.normalizeTreeSpecies(row.optString("treeSpecies", ""), abs.targetHours);
            abs.stageStartedMs = row.optLong("stageStartedMs", abs.startedMs);
            abs.previousStartedMs = Math.max(0L, row.optLong("previousStartedMs", 0L));
            abs.previousStartedForDate = row.optString("previousStartedForDate", "");
            abs.previouslyClaimedTargetHours = row.optInt("previouslyClaimedTargetHours", 0);
            JSONArray relapseArr = row.optJSONArray("relapseDates");
            if (relapseArr != null) {
                for (int idx = 0; idx < relapseArr.length(); idx++) {
                    String ds = relapseArr.optString(idx);
                    if (!ds.isEmpty()) abs.relapseDates.add(ds);
                }
            }
            JSONObject diaryObj = row.optJSONObject("diaryNotes");
            for (Iterator<String> dk = keys(diaryObj); dk.hasNext();) {
                String ds = dk.next();
                String note = diaryObj.optString(ds, "");
                if (!ds.isEmpty() && !note.isEmpty()) abs.diaryNotes.put(ds, note);
            }
            JSONObject trigObj = row.optJSONObject("diaryTriggers");
            for (Iterator<String> tk = keys(trigObj); tk.hasNext();) {
                String ds = tk.next();
                String trig = trigObj.optString(ds, "");
                if (!ds.isEmpty() && !trig.isEmpty()) abs.diaryTriggers.put(ds, trig);
            }
            JSONArray linkArr = row.optJSONArray("linkedPackages");
            if (linkArr != null) {
                for (int idx = 0; idx < linkArr.length(); idx++) {
                    String pkg = linkArr.optString(idx);
                    if (!pkg.isEmpty()) abs.linkedPackages.add(pkg);
                }
            }
            JSONArray runsArr = row.optJSONArray("runs");
            if (runsArr != null) {
                for (int idx = 0; idx < runsArr.length(); idx++) {
                    JSONObject r = runsArr.optJSONObject(idx);
                    if (r == null) continue;
                    long rs = r.optLong("startedMs", 0L);
                    long re = r.optLong("endedMs", 0L);
                    if (re > rs) {
                        abs.runs.add(new FocusState.AbstinenceRun(
                                rs, re,
                                r.optBoolean("relapsed", false),
                                r.optString("triggerTag", ""),
                                r.optString("note", "")));
                    }
                }
                while (abs.runs.size() > FocusState.MAX_ABSTINENCE_RUNS) {
                    abs.runs.remove(0);
                }
            }
            state.abstinences.put(id, abs);
        }
        if (state.learningRuleCount() > 0) state.freeLearningSlotUsed = true;
        if (!state.habits.isEmpty() || !state.abstinences.isEmpty()) state.freeHabitSlotUsed = true;

        JSONObject todos = root.optJSONObject("todos");
        for (Iterator<String> i = keys(todos); i.hasNext();) {
            String id = i.next();
            JSONObject row = todos.getJSONObject(id);
            int rawTodoReward = row.optInt("reward", 5);
            FocusState.Todo loadedTodo = new FocusState.Todo(
                    id,
                    row.optString("title", ""),
                    rawTodoReward,
                    row.optBoolean("done"),
                    row.optBoolean("claimed"),
                    row.optString("createdDate", ""),
                    row.optString("doneDate", ""),
                    row.optLong("createdMs", 0L),
                    row.optBoolean("daily", false)
            );
            if (row.has("reward") && loadedTodo.rewardMinutes != rawTodoReward) needSave = true;
            state.todos.put(id, loadedTodo);
            state.todos.get(id).scheduledDate = row.optString("scheduledDate", "");
        }

        if (root.has("rewards")) {
            state.rewards.clear();
            JSONObject rewardsObj = root.optJSONObject("rewards");
            for (Iterator<String> i = keys(rewardsObj); i.hasNext();) {
                String id = i.next();
                JSONObject row = rewardsObj.getJSONObject(id);
                state.rewards.put(id, new FocusState.Reward(
                        id,
                        row.optString("title", ""),
                        row.optString("subtitle", ""),
                        row.optInt("costMinutes", 30),
                        row.optInt("iconIndex", 0),
                        row.optInt("colorIndex", 0),
                        row.optBoolean("repeatable", true),
                        row.optInt("redeemedCount", 0),
                        row.optLong("lastRedeemedMs", 0L)
                ));
            }
        }
        state.seedDefaultRewardsIfNeeded();

        state.wishVouchers.clear();
        JSONArray vouchersArr = root.optJSONArray("wishVouchers");
        if (vouchersArr != null) {
            for (int i = 0; i < vouchersArr.length(); i++) {
                JSONObject row = vouchersArr.optJSONObject(i);
                if (row == null) continue;
                String vid = row.optString("id", "");
                if (vid.isEmpty()) continue;
                state.wishVouchers.add(new FocusState.WishVoucher(
                        vid,
                        row.optString("rewardId", ""),
                        row.optString("title", ""),
                        row.optString("subtitle", ""),
                        row.optInt("costMinutes", 30),
                        row.optInt("iconIndex", 0),
                        row.optInt("colorIndex", 0),
                        row.optLong("issuedMs", 0L),
                        row.optBoolean("used", false),
                        row.optLong("usedMs", 0L)
                ));
            }
        }

        JSONObject days = root.optJSONObject("days");
        for (Iterator<String> i = keys(days); i.hasNext();) {
            String date = i.next();
            JSONObject row = days.getJSONObject(date);
            FocusState.Day day = state.day(date);
            day.learningMs = row.optLong("learning");
            day.limitedMs = row.optLong("limited");
            day.focusMs = row.optLong("focus");
            day.offlineMs = row.optLong("offline");
            day.signedIn = row.optBoolean("signedIn");
            JSONObject categoryMs = row.optJSONObject("disciplineCategoryMs");
            for (Iterator<String> c = keys(categoryMs); c.hasNext();) {
                String key = c.next();
                long duration = categoryMs.optLong(key);
                if (duration > 0 && state.disciplineCategory(key) != FocusState.DisciplineCategory.UNCLASSIFIED) {
                    day.disciplineCategoryMs.put(key, duration);
                }
            }
            day.earnedMs = row.optLong("earned");
            // The old rule could already have counted the saved day. Give it no second credit.
            long legacyProgress = date.equals(state.lastResetDate) && state.disciplinedDays.contains(date)
                    ? FocusState.INDULGENT_DAILY_GOAL_MS : 0L;
            day.indulgentEligibleEarnedMs = Math.max(0L, Math.min(FocusState.INDULGENT_DAILY_GOAL_MS,
                    row.optLong("indulgentEligibleEarnedMs", legacyProgress)));
            day.spentMs = row.optLong("spent");
            day.checkIns = row.optInt("checkIns");
            day.learningEarnedMs = row.optLong("learningEarned");
            day.focusEarnedMs = row.optLong("focusEarned");
            day.offlineEarnedMs = row.optLong("offlineEarned");
            day.todoEarnedMs = row.optLong("todoEarned");
            day.todoClaimedCount = Math.max(0, row.optInt("todoClaimedCount", 0));
            day.habitEarnedMs = row.optLong("habitEarned");
            day.wakeEarnedMs = row.optLong("wakeEarned");
            day.rest.load(row.optJSONObject("rest"));
            day.areaEarnedMs = row.optLong("areaEarned");
            int steps = Math.max(0, row.optInt("steps"));
            int manualSteps = Math.max(0, Math.min(steps, row.optInt("manualSteps")));
            day.steps = steps - manualSteps;
            day.stepsClaimed = Math.max(0, Math.min(day.steps, row.optInt("stepsClaimed") - manualSteps));
            day.stepsEarnedMs = row.optLong("stepsEarned");
            day.rewardSpentMs = row.optLong("rewardSpent");
            day.configSpentMs = row.optLong("configSpent");

            JSONObject usage = row.optJSONObject("usage");
            for (Iterator<String> p = keys(usage); p.hasNext();) {
                String pkg = p.next();
                day.usage.put(pkg, usage.getLong(pkg));
            }
            JSONArray events = row.optJSONArray("events");
            if (events != null) {
                for (int idx = 0; idx < events.length(); idx++) {
                    JSONObject ev = events.optJSONObject(idx);
                    if (ev != null) {
                        day.events.add(new FocusState.Event(
                                ev.optLong("time"),
                                ev.optString("type", "INFO"),
                                ev.optString("title", ""),
                                ev.optString("detail", ""),
                                ev.optLong("delta")
                        ));
                    }
                }
            }
        }
        if (state.totalDisciplineSessions == 0) {
            int fallbackSessions = 0;
            for (FocusState.Day day : state.days.values()) {
                if (day.focusMs + day.offlineMs > 0L) fallbackSessions++;
            }
            state.totalDisciplineSessions = fallbackSessions;
        }
        return needSave;
    }

    static void readAreaCheckIn(JSONObject root, AreaCheckIn area) {
        if (root == null) return;
        JSONArray points = root.optJSONArray("points");
        if (points != null) {
            for (int i = 0; i < points.length(); i++) {
                JSONObject p = points.optJSONObject(i);
                if (p == null) continue;
                area.restore(new AreaCheckIn.Point(p.optString("id"), p.optString("name"),
                        p.optDouble("lat"), p.optDouble("lon"), p.optDouble("accuracy"), p.optInt("radius")));
            }
        }
        JSONArray arrivals = root.optJSONArray("arrivals");
        if (arrivals != null) {
            for (int i = 0; i < arrivals.length(); i++) {
                JSONObject a = arrivals.optJSONObject(i);
                if (a == null) continue;
                area.restore(new AreaCheckIn.Arrival(a.optString("point"), a.optString("name"), a.optLong("at")));
            }
        }
        JSONObject rewards = root.optJSONObject("rewards");
        for (Iterator<String> it = keys(rewards); it.hasNext();) {
            String day = it.next();
            try {
                area.restore(LocalDate.parse(day), AreaCheckIn.Reward.valueOf(rewards.optString(day)));
            } catch (DateTimeException | IllegalArgumentException ignored) {
                // Keep the other dates if one entry is malformed.
            }
        }
        JSONObject rewardEntries = root.optJSONObject("rewardEntries");
        for (Iterator<String> it = keys(rewardEntries); it.hasNext();) {
            String day = it.next();
            JSONArray list = rewardEntries.optJSONArray(day);
            if (list == null) continue;
            try {
                LocalDate parsedDay = LocalDate.parse(day);
                java.util.List<AreaCheckIn.Reward> parsed = new java.util.ArrayList<>();
                for (int i = 0; i < list.length(); i++) {
                    try {
                        parsed.add(AreaCheckIn.Reward.valueOf(list.optString(i)));
                    } catch (IllegalArgumentException ignored) {}
                }
                area.restore(parsedDay, parsed);
            } catch (DateTimeException ignored) {
                // Keep the other dates if one entry is malformed.
            }
        }
    }

    static JSONObject writeAreaCheckIn(AreaCheckIn area) throws JSONException {
        JSONArray points = new JSONArray();
        for (AreaCheckIn.Point p : area.points()) {
            points.put(new JSONObject().put("id", p.id()).put("name", p.name()).put("lat", p.latitude())
                    .put("lon", p.longitude()).put("accuracy", p.accuracyMeters()).put("radius", p.radiusMeters()));
        }
        JSONArray arrivals = new JSONArray();
        for (AreaCheckIn.Arrival a : area.arrivals()) {
            arrivals.put(new JSONObject().put("point", a.pointId()).put("name", a.pointName()).put("at", a.at()));
        }
        JSONObject rewards = new JSONObject();
        for (var entry : area.rewards().entrySet()) {
            rewards.put(entry.getKey().toString(), entry.getValue().name());
        }
        JSONObject rewardEntries = new JSONObject();
        for (var entry : area.rewardEntries().entrySet()) {
            JSONArray list = new JSONArray();
            for (AreaCheckIn.Reward r : entry.getValue()) list.put(r.name());
            rewardEntries.put(entry.getKey().toString(), list);
        }
        return new JSONObject().put("points", points).put("arrivals", arrivals)
                .put("rewards", rewards).put("rewardEntries", rewardEntries);
    }

    static void readEarlyWake(JSONArray rows, EarlyWakeChallenge challenge) {
        if (rows == null) return;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            try {
                LocalDate day = LocalDate.parse(row.optString("day"));
                ZoneId zone = ZoneId.of(row.optString("zone"));
                EarlyWakeChallenge.Task task = EarlyWakeChallenge.Task.valueOf(row.optString("task"));
                int target = row.optInt("target", -1);
                int rawMargin = row.optInt("margin", -1);
                if (!EarlyWakeChallenge.isLegacyMargin(rawMargin)) continue;
                int margin = EarlyWakeChallenge.DEFAULT_MARGIN;
                String digest = row.optString("qrDigest");
                if (!EarlyWakeChallenge.validLegacySettings(target, margin, task, digest)) continue;
                var plan = new EarlyWakeChallenge.Plan(day, zone, target, margin, task, digest);
                plan.checkedInAt = row.optLong("checkedInAt");
                plan.completedAt = row.optLong("completedAt");
                plan.frozen = row.optBoolean("frozen");
                plan.claimed = row.optBoolean("claimed");
                if (!day.isBefore(EarlyWakeChallenge.date(System.currentTimeMillis(), zone))
                        && plan.checkedInAt == 0L && plan.completedAt == 0L && !plan.claimed
                        && !EarlyWakeChallenge.isValidTargetMinute(target)) {
                    plan = new EarlyWakeChallenge.Plan(day, zone, EarlyWakeChallenge.clampTargetMinute(target),
                            margin, task, digest);
                }
                plan.openingReminderSent = row.optBoolean("openingReminderSent");
                plan.steps = Math.max(0, Math.min(EarlyWakeChallenge.GOAL_STEPS, row.optInt("steps")));
                plan.stepBoot = row.optInt("stepBoot", -1);
                plan.stepTimestamp = row.optLong("stepTimestamp");
                float counter = (float) row.optDouble("stepCounter", -1);
                plan.stepCounter = Float.isFinite(counter) && counter >= 0 ? counter : -1;
                challenge.restore(plan);
            } catch (DateTimeException | IllegalArgumentException ignored) {
                // Skip the malformed plan and keep other days intact.
            }
        }
    }

    static JSONArray writeEarlyWake(EarlyWakeChallenge challenge) throws JSONException {
        JSONArray rows = new JSONArray();
        for (EarlyWakeChallenge.Plan p : challenge.all()) {
            rows.put(encodeWakePlan(p));
        }
        return rows;
    }

    private static JSONObject encodeWakePlan(EarlyWakeChallenge.Plan p) throws JSONException {
        return new JSONObject()
                .put("day", p.day.toString())
                .put("zone", p.zone.getId())
                .put("target", p.targetMinute)
                .put("margin", p.marginMinutes)
                .put("task", p.task.name())
                .put("qrDigest", p.qrDigest)
                .put("checkedInAt", p.checkedInAt)
                .put("completedAt", p.completedAt)
                .put("frozen", p.frozen)
                .put("claimed", p.claimed)
                .put("openingReminderSent", p.openingReminderSent)
                .put("steps", p.steps)
                .put("stepBoot", p.stepBoot)
                .put("stepTimestamp", p.stepTimestamp)
                .put("stepCounter", p.stepCounter);
    }

    static void readEarlyWakeFixed(JSONObject obj, EarlyWakeChallenge challenge) {
        if (obj == null) return;
        try {
            int target = obj.optInt("target", -1);
            EarlyWakeChallenge.Task task = EarlyWakeChallenge.Task.valueOf(obj.optString("task"));
            String digest = obj.optString("qrDigest", "");
            LocalDate effectiveFrom = LocalDate.parse(obj.optString("effectiveFrom"));
            ZoneId zone = ZoneId.of(obj.optString("zone"));
            challenge.restoreFixedRule(new EarlyWakeChallenge.FixedRule(target, task, digest, effectiveFrom, zone));
        } catch (DateTimeException | IllegalArgumentException ignored) {
            // Skip malformed fixed rule.
        }
    }

    static JSONObject writeEarlyWakeFixed(EarlyWakeChallenge challenge) throws JSONException {
        EarlyWakeChallenge.FixedRule rule = challenge.fixedRule();
        if (rule == null) return null;
        return new JSONObject()
                .put("target", rule.targetMinute)
                .put("task", rule.task.name())
                .put("qrDigest", rule.qrDigest)
                .put("effectiveFrom", rule.effectiveFrom.toString())
                .put("zone", rule.zone.getId());
    }

    private static Iterator<String> keys(JSONObject o) {
        return o == null ? java.util.Collections.emptyIterator() : o.keys();
    }

    private static void loadBlockAppearances(JSONObject root, FocusState state, File images) {
        int catalogVer = root.optInt("builtInBlockCatalogVersion", 0);
        JSONArray entries = root.optJSONArray("blockAppearances");
        state.blockAppearances.clear();
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject item = entries.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                if (!FocusState.BlockAppearance.validId(id) || FocusState.isBuiltInBlockId(id)) continue;
                boolean full = item.optBoolean("fullImage");
                int square = item.optInt("squarePercent", 50);
                int zoom = item.optInt("fullZoom", 100);
                int textSize = item.optInt("textSize", 27);
                String text = item.optString("text", "");
                String sleepText = item.optString("sleepText", "");
                if (catalogVer < 1 && FocusState.LEGACY_DEFAULT_BLOCK_APPEARANCE.equals(id)
                        && !full && square == 50 && zoom == 100 && textSize == 27
                        && text.trim().isEmpty() && sleepText.isEmpty() && !BlockImage.hasCustom(images, id)) {
                    continue;
                }
                state.blockAppearances.put(id, new FocusState.BlockAppearance(id, full, square, zoom, textSize,
                        text, sleepText, false));
            }
        }
        state.enabledBlockAppearances.clear();
        JSONArray enabled = root.optJSONArray("enabledBlockAppearances");
        state.ensureBuiltInBlockAppearances(catalogVer < 1);
        state.builtInBlockCatalogVersion = 1;
        if (enabled != null) {
            if (catalogVer >= 1) {
                state.enabledBlockAppearances.clear();
            }
            for (int i = 0; i < enabled.length(); i++) {
                state.setBlockAppearanceEnabled(enabled.optString(i), true);
            }
        } else if (root.optBoolean("rotateBlockAppearances")) {
            state.enabledBlockAppearances.addAll(state.blockAppearances.keySet());
        } else {
            String legacySel = root.optString("selectedBlockAppearance", "");
            if (state.blockAppearances.containsKey(legacySel)) {
                state.setBlockAppearanceEnabled(legacySel, true);
            }
        }
        state.enabledBlockAppearances.retainAll(state.blockAppearances.keySet());
        if (state.enabledBlockAppearances.isEmpty()) {
            state.enabledBlockAppearances.add(FocusState.DEFAULT_BLOCK_APPEARANCE);
        }
        state.lastBlockAppearance = root.optString("lastBlockAppearance", "");
        state.lastBedtimeBlockAppearance = root.optString("lastBedtimeBlockAppearance", "");
    }

    void saveWalkProgress(EarlyWakeChallenge.Plan plan) {
        if (walkingPlan != null && walkingPlan != plan) {
            save();
            return;
        }
        walkingPlan = plan;
        saveCounters();
    }

    // Only usage accounting and sensor callbacks may take this path. Reset, purchases,
    // claims and settings always publish a complete new revision.
    void saveCounters() {
        if (protectedState) return;
        long now = System.currentTimeMillis();
        if (baseMode != state.rateMode || !baseDay.equals(state.lastResetDate)
                || !baseDay.equals(FocusState.today().toString())
                || now < fullTime || now - fullTime >= 5 * FocusState.MINUTE) {
            save();
            return;
        }
        try {
            JSONObject patch = encodeCounters(state);
            if (walkingPlan != null) patch.put("wakePlan", encodeWakePlan(walkingPlan));
            snapshots.saveCounters(patch.toString(), now);
        } catch (JSONException e) {
            Log.w("FocusStore", "Cannot checkpoint counters", e);
            save();
        }
    }

    void save() {
        if (protectedState) return;
        try {
            String eventCutoff = FocusState.today().minusDays(90).toString();
            for (var entry : state.days.entrySet()) {
                if (entry.getKey().compareTo(eventCutoff) < 0) entry.getValue().events.clear();
            }
            long now = System.currentTimeMillis();
            var entry = snapshots.create(encode(state).toString(), now);
            entry.write(preferences.edit()).apply();
            snapshots.mirror(entry, false);
            baseDay = state.lastResetDate;
            baseMode = state.rateMode;
            walkingPlan = null;
            fullTime = now;
        } catch (JSONException e) {
            Log.e("FocusStore", "Could not save state", e);
        }
    }

    void debugReplaceState(JSONObject root) throws JSONException {
        if (!BuildConfig.DEBUG) throw new SecurityException("Debug only");
        FocusState fresh = emptyState();
        load(root, fresh, imageDirectory(appContext));
        state = fresh;
        save();
    }

    static JSONObject saveGuard(GuardHistory guard) throws JSONException {
        JSONArray rows = new JSONArray();
        for (var s : guard.spans) rows.put(new JSONArray().put(s.start()).put(s.end())
                .put(s.status().name()).put(s.excludedFrom()));
        return new JSONObject().put("strict", guard.strict).put("spans", rows);
    }

    static void loadGuard(JSONObject data, GuardHistory guard) {
        if (data == null) return;
        guard.strict = data.optBoolean("strict", false);
        JSONArray rows = data.optJSONArray("spans");
        if (rows == null) return;
        long previous = 0;
        for (int i = Math.max(0, rows.length() - 1024); i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null) continue;
            long start = row.optLong(0), end = row.optLong(1), excluded = row.optLong(3);
            if (start <= 0 || start < previous || end <= start || end > System.currentTimeMillis()) continue;
            GuardHistory.Status status;
            try { status = GuardHistory.Status.valueOf(row.optString(2)); }
            catch (IllegalArgumentException invalid) { continue; }
            if (status == GuardHistory.Status.UNKNOWN) continue;
            if (status != GuardHistory.Status.OFF || excluded < start || excluded >= end) excluded = 0;
            guard.spans.add(new GuardHistory.Span(start, end, status, excluded));
            previous = end;
        }
    }

    static JSONObject encode(FocusState state) throws JSONException {
        JSONArray blockAppearances = new JSONArray();
        for (FocusState.BlockAppearance appearance : state.blockAppearances.values()) {
            if (appearance.builtIn()) continue;
            blockAppearances.put(new JSONObject()
                    .put("id", appearance.id()).put("fullImage", appearance.fullImage())
                    .put("squarePercent", appearance.squarePercent()).put("fullZoom", appearance.fullZoom())
                    .put("textSize", appearance.textSize()).put("text", appearance.text())
                    .put("sleepText", appearance.sleepText()));
        }

        JSONArray soberWindows = new JSONArray();
        for (FocusState.SoberWindow window : state.soberWindows) {
            soberWindows.put(new JSONArray().put(window.start()).put(window.end()));
        }
        JSONObject shopPaidJson = new JSONObject();
        for (Map.Entry<String, Integer> entry : state.shopItemPaidMinutes.entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                shopPaidJson.put(entry.getKey(), entry.getValue());
            }
        }
        JSONArray lockedItems = new JSONArray();
        for (RuleLock.Item item : state.ruleLock.items()) lockedItems.put(item.name());
        JSONObject itemDeadlines = new JSONObject();
        for (var e : state.ruleLock.itemUntilMs.entrySet()) {
            if (e.getValue() > 0L) itemDeadlines.put(e.getKey().name(), e.getValue());
        }
        JSONObject itemStarts = new JSONObject();
        for (var e : state.ruleLock.itemStartedAtMs.entrySet()) {
            if (e.getValue() > 0L) itemStarts.put(e.getKey().name(), e.getValue());
        }
        JSONArray schemesJson = new JSONArray();
        for (RuleLock.CustomScheme scheme : state.ruleLockSchemes) {
            JSONObject sItems = new JSONObject();
            for (var e : scheme.itemDays().entrySet()) {
                sItems.put(e.getKey().name(), e.getValue());
            }
            schemesJson.put(new JSONObject()
                    .put("id", scheme.id())
                    .put("name", scheme.name())
                    .put("defaultDays", scheme.defaultDays())
                    .put("items", sItems));
        }
        JSONObject root = counterFields(state)
                .put("disciplinedDays", new JSONArray(state.disciplinedDays))
                .put("ruleLock", new JSONObject()
                        .put("startedAtMs", state.ruleLock.startedAtMs)
                        .put("untilMs", state.ruleLock.untilMs)
                        .put("totalDays", state.ruleLock.totalDays)
                        .put("items", lockedItems)
                        .put("itemDeadlines", itemDeadlines)
                        .put("itemStarts", itemStarts))
                .put("ruleLockSchemes", schemesJson)
                .put("vaultStepMinutes", state.vaultStepMinutes)
                .put("vaultExpansionCount", state.vaultExpansionCount)
                .put("vaultExpandCards", state.vaultExpandCards)
                .put("indulgentPaidMinutes", state.indulgentPaidMinutes)
                .put("ownedShopItems", new JSONArray(state.ownedShopItems))
                .put("shopItemPaidMinutes", shopPaidJson)
                .put("equippedPiggySkin", state.equippedPiggySkin)
                .put("equippedRedeemEffect", state.equippedRedeemEffect)
                .put("orchardGardener", state.orchardGardener)
                .put("gardenerCompanion", state.gardenerCompanion)
                .put("rateMode", state.rateMode.name())
                .put("previousMode", state.previousMode.name())
                .put("modeSwitchDate", state.modeSwitchDate)
                .put("indulgentActiveDate", state.indulgentActiveDate)
                .put("layFlatActiveDate", state.layFlatActiveDate)
                .put("indulgentPasses", state.indulgentPasses)
                .put("pendingIndulgentRewards", state.pendingIndulgentRewards)
                .put("layFlatCards", state.layFlatCards)
                .put("disciplinedProgress", state.disciplinedProgress)
                .put("totalDisciplineSessions", state.totalDisciplineSessions)
                .put("learningPercent", state.learningPercent)
                .put("focusPercent", state.focusPercent)
                .put("offlinePercent", state.offlinePercent)
                .put("bedtime", state.bedtime)
                .put("earlyWake", writeEarlyWake(state.earlyWake))
                .put("earlyWakeFixed", writeEarlyWakeFixed(state.earlyWake))
                .put("areaCheckIn", writeAreaCheckIn(state.areaCheckIn))
                .put("earlySleepWakeDates", new JSONArray(state.earlySleepWakeDates))
                .put("sleepStart", state.sleepStart)
                .put("sleepEnd", state.sleepEnd)
                .put("acknowledgedSleepProtectionEnd", state.acknowledgedSleepProtectionEnd)
                .put("sleepTargetEndMs", state.sleepTargetEndMs)
                .put("sleepLockBypassEndMs", state.sleepLockBypassEndMs)
                .put("bedtimeSuspendedOn", state.bedtimeSuspendedOn)
                .put("globalAllowlist", new JSONArray(state.globalAllowlist))
                .put("earlySleepPendingClaimDate", state.earlySleepPendingClaimDate)
                .put("earlySleepPendingRewardMinutes", state.earlySleepPendingRewardMinutes)
                .put("earlySleepRewardMinutes", state.earlySleepRewardMinutes)
                .put("todoDailyCapMinutes", state.todoDailyCapMinutes)
                .put("habitDailyCapMinutes", state.habitDailyCapMinutes)
                .put("guardHistory", saveGuard(state.guard))
                .put("screenRest", state.screenRest.save())
                .put("stepDailyCapMinutes", state.stepDailyCapMinutes)
                .put("themeMode", state.themeMode)
                .put("appLanguage", state.appLanguage)
                .put("colorTheme", state.colorTheme)
                .put("freeConfigUsedKeys", new JSONArray(state.freeConfigUsedKeys))
                .put("presetWork", state.presetWork)
                .put("pomodoroWork", state.pomodoroWork)
                .put("pomodoroRest", state.pomodoroRest)
                .put("pomodoroRounds", state.pomodoroRounds)
                .put("phaseEnd", state.phaseEnd)
                .put("phaseRewardCursor", state.phaseRewardCursor)
                .put("phaseDuration", state.phaseDuration)
                .put("phaseEligibleMs", state.phaseEligibleMs)
                .put("pausedRemaining", state.pausedRemaining)
                .put("workMinutes", state.workMinutes)
                .put("restMinutes", state.restMinutes)
                .put("roundsLeft", state.roundsLeft)
                .put("inBreak", state.inBreak)
                .put("countdownCategory", state.countdownCategory.id())
                .put("offlineStartMs", state.offlineStartMs)
                .put("offlineSessionStarted", state.offlineSessionStarted)
                .put("offlineAccumulatedMs", state.offlineAccumulatedMs)
                .put("offlineSessionPaused", state.offlineSessionPaused)
                .put("offlineEligibleAccumulatedMs", state.offlineEligibleAccumulatedMs)
                .put("offlineUnredeemedMs", state.offlineUnredeemedMs)
                .put("stopwatchCategory", state.stopwatchCategory.id())
                .put("customDisciplineCategories", new JSONObject(state.customDisciplineCategories))
                .put("customDisciplineCategoryIcons", new JSONObject(state.customDisciplineCategoryIcons))
                .put("archivedDisciplineCategories", new JSONArray(state.archivedDisciplineCategories))
                .put("soberUntil", state.soberUntil)
                .put("soberStarted", state.soberStarted)
                .put("soberSessionStarted", state.soberSessionStarted)
                .put("soberPausedMs", state.soberPausedMs)
                .put("soberVaultPaid", state.soberVaultPaid)
                .put("soberPaidOn", state.soberPaidOn)
                .put("soberPackage", state.soberPackage)
                .put("soberApp", state.soberSummaryLabel())
                .put("soberApps", new JSONObject(state.soberApps))
                .put("soberWindows", soberWindows)
                .put("stepsPerReward", state.stepsPerReward)
                .put("stepRewardMinutes", state.stepRewardMinutes)
                .put("firstSeenMs", state.firstSeenMs)
                .put("setupStartedMs", state.setupStartedMs)
                .put("floatingBall", state.floatingBall)
                .put("persistentNotification", state.persistentNotification)
                .put("excludeFromRecents", state.excludeFromRecents)
                .put("guardSettingsDuringFocus", state.guardSettingsDuringFocus)
                .put("hapticFeedback", state.hapticFeedback)
                .put("vaultCardCollapsed", state.vaultCardCollapsed)
                .put("rewardsSeeded", state.rewardsSeeded)
                .put("freeLearningSlotUsed", state.freeLearningSlotUsed)
                .put("freeHabitSlotUsed", state.freeHabitSlotUsed)
                .put("totalUrgeResistedCount", state.totalUrgeResistedCount)
                .put("archivedAbstinenceMs", state.archivedAbstinenceMs)
                .put("archivedAbstinenceEarnedMinutes", state.archivedAbstinenceEarnedMinutes)
                .put("harvestedTrees", new JSONObject(state.harvestedTrees))
                .put("timeAwarenessBar", state.timeAwarenessBar)
                .put("layFlatAuraEffect", state.layFlatAuraEffect)
                .put("themeAtmosphereMotion", state.themeAtmosphereMotion)
                .put("builtInBlockCatalogVersion", state.builtInBlockCatalogVersion)
                .put("blockAppearances", blockAppearances)
                .put("enabledBlockAppearances", new JSONArray(state.enabledBlockAppearances))
                .put("lastBlockAppearance", state.lastBlockAppearance)
                .put("lastBedtimeBlockAppearance", state.lastBedtimeBlockAppearance)
                .put("focusTimerBackgroundId", state.focusTimerBackgroundId)
                .put("purposeTimerBackgroundId", state.purposeTimerBackgroundId)
                .put("sleepLockBackgroundId", state.sleepLockBackgroundId)
                .put("earlySleepDays", new JSONArray(state.earlySleepDays))
                .put("earlySleepFailed", new JSONArray(state.earlySleepFailed))
                .put("heartbeats", new JSONArray(state.heartbeats))
                .put("hiddenCards", new JSONArray(state.hiddenCards))
                .put("expandedRedeemCards", new JSONArray(state.expandedRedeemCards))
                .put("completedGuides", new JSONArray(state.completedGuides));

        JSONObject rules = new JSONObject();
        for (var entry : state.rules.entrySet()) {
            FocusState.Rule rule = entry.getValue();
            rules.put(entry.getKey(), new JSONObject()
                    .put("label", rule.label())
                    .put("category", rule.category().name()));
        }

        JSONObject habits = new JSONObject();
        for (var entry : state.habits.entrySet()) {
            FocusState.Habit habit = entry.getValue();
            habits.put(entry.getKey(), new JSONObject()
                    .put("name", habit.name)
                    .put("reward", habit.rewardMinutes)
                    .put("createdMs", habit.createdMs)
                    .put("checkIns", new JSONArray(habit.checkIns)));
        }

        JSONObject abstinences = new JSONObject();
        for (var entry : state.abstinences.entrySet()) {
            FocusState.Abstinence a = entry.getValue();
            JSONArray runsArr = new JSONArray();
            for (FocusState.AbstinenceRun run : a.runs) {
                runsArr.put(new JSONObject()
                        .put("startedMs", run.startedMs())
                        .put("endedMs", run.endedMs())
                        .put("relapsed", run.relapsed())
                        .put("triggerTag", run.triggerTag())
                        .put("note", run.note()));
            }
            abstinences.put(entry.getKey(), new JSONObject()
                    .put("name", a.name)
                    .put("startedMs", a.startedMs)
                    .put("targetHours", a.targetHours)
                    .put("extraTargetMinutes", a.extraTargetMinutes)
                    .put("customReward", a.customReward)
                    .put("rewardMinutes", a.rewardMinutes)
                    .put("completedCount", a.completedCount)
                    .put("relapseCount", a.relapseCount)
                    .put("longestMs", a.longestMs)
                    .put("rewardClaimed", a.rewardClaimed)
                    .put("reason", a.reason)
                    .put("blockPrompt", a.blockPrompt)
                    .put("dailySavingYuan", a.dailySavingYuan)
                    .put("iconIndex", a.iconIndex)
                    .put("createdMs", a.createdMs)
                    .put("rewardGuardUntilMs", a.rewardGuardUntilMs)
                    .put("totalEarnedMinutes", a.totalEarnedMinutes)
                    .put("urgeResistedCount", a.urgeResistedCount)
                    .put("treeSpecies", a.resolvedTreeSpecies())
                    .put("stageStartedMs", a.stageStartedMs)
                    .put("previousStartedMs", a.previousStartedMs)
                    .put("previousStartedForDate", a.previousStartedForDate)
                    .put("previouslyClaimedTargetHours", a.previouslyClaimedTargetHours)
                    .put("relapseDates", new JSONArray(a.relapseDates))
                    .put("diaryNotes", new JSONObject(a.diaryNotes))
                    .put("diaryTriggers", new JSONObject(a.diaryTriggers))
                    .put("linkedPackages", new JSONArray(a.linkedPackages))
                    .put("runs", runsArr));
        }

        JSONObject todos = new JSONObject();
        for (var entry : state.todos.entrySet()) {
            FocusState.Todo todo = entry.getValue();
            todos.put(entry.getKey(), new JSONObject()
                    .put("title", todo.title)
                    .put("reward", todo.rewardMinutes)
                    .put("done", todo.done)
                    .put("claimed", todo.claimed)
                    .put("createdDate", todo.createdDate)
                    .put("scheduledDate", todo.scheduledDate)
                    .put("doneDate", todo.doneDate)
                    .put("createdMs", todo.createdMs)
                    .put("daily", todo.daily));
        }

        JSONObject rewards = new JSONObject();
        for (var entry : state.rewards.entrySet()) {
            FocusState.Reward r = entry.getValue();
            rewards.put(entry.getKey(), new JSONObject()
                    .put("title", r.title)
                    .put("subtitle", r.subtitle)
                    .put("costMinutes", r.costMinutes)
                    .put("iconIndex", r.iconIndex)
                    .put("colorIndex", r.colorIndex)
                    .put("repeatable", r.repeatable)
                    .put("redeemedCount", r.redeemedCount)
                    .put("lastRedeemedMs", r.lastRedeemedMs));
        }

        JSONArray wishVouchers = new JSONArray();
        for (FocusState.WishVoucher v : state.wishVouchers) {
            wishVouchers.put(new JSONObject()
                    .put("id", v.id)
                    .put("rewardId", v.rewardId)
                    .put("title", v.title)
                    .put("subtitle", v.subtitle)
                    .put("costMinutes", v.costMinutes)
                    .put("iconIndex", v.iconIndex)
                    .put("colorIndex", v.colorIndex)
                    .put("issuedMs", v.issuedMs)
                    .put("used", v.used)
                    .put("usedMs", v.usedMs));
        }

        JSONObject days = new JSONObject();
        for (var entry : state.days.entrySet()) {
            days.put(entry.getKey(), encodeDay(entry.getValue()));
        }

        root.put("rules", rules).put("habits", habits).put("abstinences", abstinences)
                .put("todos", todos).put("rewards", rewards).put("wishVouchers", wishVouchers).put("days", days);
        return root;
    }

    private static JSONObject counterFields(FocusState state) throws JSONException {
        return new JSONObject()
                .put("credit", state.creditMs)
                .put("creditRemainder", state.creditRemainder)
                .put("vaultMs", state.vaultMs)
                .put("lastResetDate", state.lastResetDate)
                .put("pendingLearningMs", state.pendingLearningMs)
                .put("stepBaselineDate", state.stepBaselineDate)
                .put("stepLastCounter", state.stepLastCounter)
                .put("stepBoot", state.stepBoot)
                .put("stepLastTimestamp", state.stepLastTimestamp)
                .put("stepLastWallMs", state.stepLastWallMs)
                .put("learningByMode", new JSONObject(state.learningByMode));
    }

    static JSONObject encodeCounters(FocusState state) throws JSONException {
        JSONObject patch = counterFields(state);
        if (state.disciplinedDays.contains(state.lastResetDate)) patch.put("disciplinedToday", true);
        FocusState.Day day = state.days.get(state.lastResetDate);
        if (day != null) patch.put("day", encodeDay(day));
        return patch;
    }

    private static JSONObject encodeDay(FocusState.Day day) throws JSONException {
        JSONArray events = new JSONArray();
        for (FocusState.Event ev : day.events) {
            events.put(new JSONObject()
                    .put("time", ev.timeMs())
                    .put("type", ev.type())
                    .put("title", ev.title())
                    .put("detail", ev.detail())
                    .put("delta", ev.deltaMs()));
        }
        JSONObject categoryMs = new JSONObject();
        for (var category : day.disciplineCategoryMs.entrySet()) {
            categoryMs.put(category.getKey(), category.getValue());
        }
        return new JSONObject()
                .put("learning", day.learningMs)
                .put("limited", day.limitedMs)
                .put("focus", day.focusMs)
                .put("offline", day.offlineMs)
                .put("signedIn", day.signedIn)
                .put("disciplineCategoryMs", categoryMs)
                .put("earned", day.earnedMs)
                .put("indulgentEligibleEarnedMs", day.indulgentEligibleEarnedMs)
                .put("spent", day.spentMs)
                .put("checkIns", day.checkIns)
                .put("learningEarned", day.learningEarnedMs)
                .put("focusEarned", day.focusEarnedMs)
                .put("offlineEarned", day.offlineEarnedMs)
                .put("todoEarned", day.todoEarnedMs)
                .put("todoClaimedCount", day.todoClaimedCount)
                .put("habitEarned", day.habitEarnedMs)
                .put("wakeEarned", day.wakeEarnedMs)
                .put("rest", day.rest.save())
                .put("areaEarned", day.areaEarnedMs)
                .put("steps", day.steps)
                .put("stepsClaimed", day.stepsClaimed)
                .put("stepsEarned", day.stepsEarnedMs)
                .put("rewardSpent", day.rewardSpentMs)
                .put("configSpent", day.configSpentMs)
                .put("usage", new JSONObject(day.usage))
                .put("events", events);
    }
}
