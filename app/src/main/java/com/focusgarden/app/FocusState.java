package com.focusgarden.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;

final class FocusState {
    static final long MINUTE = 60_000L;
    static final int DAILY_SIGN_IN_MINUTES = 10;
    static final long MIN_OFFLINE_CLAIM_MS = 5 * MINUTE;
    static final long TODO_MATURE_MS = 3L * 60 * MINUTE;
    static final int TODO_REWARD_MINUTES = 10;
    static final int MAX_REWARDED_TODOS_PER_DAY = 3;
    static final int MAX_TODOS = 99;
    static final long HABIT_MATURE_MS = 10 * MINUTE;
    static final int MAX_SOBER_MINUTES = 180;
    static final int EARLY_SLEEP_PRE_WINDOW_MIN = 60;
    static final int EARLY_SLEEP_POST_WINDOW_MIN = 240;
    static final int RESET_HOUR = 4;
    static final int INITIAL_VAULT_MINUTES = 15;
    static final int INITIAL_CREDIT_MINUTES = 60;
    static final int VAULT_EXPANSION_STEP_MINUTES = 15;
    static final int MAX_VAULT_MINUTES = 120;
    static final long MAX_VAULT_MS = MAX_VAULT_MINUTES * MINUTE;
    static final int MAX_VAULT_EXPANSION_COUNT = (MAX_VAULT_MINUTES - INITIAL_VAULT_MINUTES) / VAULT_EXPANSION_STEP_MINUTES;
    static final int VAULT_EXPAND_CARD_COST_MINUTES = 60;
    static final int INDULGENT_INSTALLMENT_TOTAL_MINUTES = 20 * 60;
    static final int SHOP_INSTALLMENT_THRESHOLD_MINUTES = 150;
    static final int SLEEP_CONFIG_COST_MINUTES = 35;
    static final int SLEEP_START_MIN_MINUTE = 20 * 60;
    static final int SLEEP_START_MAX_MINUTE = 23 * 60 + 30;
    static final int SLEEP_END_MIN_MINUTE = 5 * 60;
    static final int SLEEP_END_MAX_MINUTE = 8 * 60 + 30;
    static final int MIN_SLEEP_DURATION_MINUTES = 6 * 60;
    static final int MAX_SLEEP_DURATION_MINUTES = 10 * 60;
    static final int DEFAULT_SLEEP_PROTECTION_START_MINUTE = 23 * 60 + 30;
    static final int DEFAULT_SLEEP_PROTECTION_END_MINUTE = 5 * 60;
    static final int MIN_EARLY_SLEEP_REWARD_MINUTES = 15;
    static final int MAX_EARLY_SLEEP_REWARD_MINUTES = 30;
    static final int MIN_DAILY_CAP_MINUTES = 5;
    static final int MAX_DAILY_CAP_MINUTES = 120;
    static final int MAX_TODO_DAILY_CAP_MINUTES = MAX_REWARDED_TODOS_PER_DAY * TODO_REWARD_MINUTES;
    static final int MODE_SWITCH_COST_MINUTES = 30;
    static final int DAILY_CAP_CHANGE_COST_MINUTES = 30;
    static final int INDULGENT_UNLOCK_DAYS = 3;
    static final long INDULGENT_DAILY_GOAL_MS = 60 * MINUTE;
    static final int MAX_INDULGENT_CARDS = 5;
    static final int INDULGENT_CARDS_PER_LAY_FLAT = 2;
    static final int MAX_LAY_FLAT_CARDS = 2;
    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;
    static final int LANG_ZH_CN = 0;
    static final int LANG_ZH_TW = 1;
    static final int LANG_EN = 2;
    static final int PALETTE_BLUE = 0;
    static final int PALETTE_SAGE = 1;
    static final int PALETTE_SAKURA = 2;
    static final int PALETTE_INDULGENT = 3;
    static final int PALETTE_LAY_FLAT = 4;
    static final int PALETTE_JOURNAL = 5;
    static final int PALETTE_AURORA = 6;
    static final int PALETTE_STUDY = 7;
    static final int[] ABSTINENCE_STAGE_HOURS = {24, 72, 168, 360, 720, 1440, 2160, 4320, 6480, 8760};
    static final int MAX_ACTIVE_ABSTINENCES = 5;
    static final String[] TREE_SPECIES_IDS = {"lemon", "apple", "peach", "orange", "cherry", "pear"};
    static final int MAX_ABSTINENCE_UI_REWARD_MINUTES = 30;
    static final long ABSTINENCE_BACKDATE_GUARD_MS = 24L * 60 * MINUTE;
    static final long ABSTINENCE_BACKDATE_GRACE_MS = 5L * MINUTE;
    static final int ABSTINENCE_CONFIG_CHANGE_COST_MINUTES = 15;
    static final int MAX_ABSTINENCE_RUNS = 40;

    static final String GUIDE_DISCLAIMER = "usage_notice_v1";
    static final String GUIDE_PERMS = "perm_setup";
    static final String GUIDE_QUICK = "quick_start";
    static final String GUIDE_HOME = "home";
    static final String GUIDE_REDEEM = "redeem";
    static final String GUIDE_ABSTINENCE = "abstinence";
    static final String GUIDE_INSIGHTS = "insights";
    static final String GUIDE_RULES = "rules";
    static final String GUIDE_SHOP = "shop";
    static final List<String> ALL_GUIDE_KEYS = List.of(
            GUIDE_DISCLAIMER, GUIDE_PERMS, GUIDE_QUICK, GUIDE_HOME, GUIDE_REDEEM,
            GUIDE_ABSTINENCE, GUIDE_INSIGHTS, GUIDE_RULES, GUIDE_SHOP);

    static final String PKG_GEMINI = "com.google.android.apps.bard";
    static final String PKG_GOOGLE_APP = "com.google.android.googlequicksearchbox";
    private static final Map<String, List<String>> RUNTIME_HOST_ALIASES =
            Map.of(PKG_GOOGLE_APP, List.of(PKG_GEMINI));

    enum Category { LEARNING, LIMITED }
    enum Restriction { NONE, FOCUS, BEDTIME, BUDGET, SOBER, ABSTINENCE }
    enum Transition { NONE, BREAK, WORK, FINISHED }
    enum CheckInResult { OK, OK_CAPPED, ALREADY_DONE, COOLING_DOWN, NOT_FOUND }
    enum ModeSwitchCheck { OK, SAME_MODE, INDULGENT_LOCKED, DAILY_LIMIT_REACHED, INSUFFICIENT_TIME, RULE_LOCKED }
    enum InstallmentResult { PAID, COMPLETED, FULL_INVENTORY, INSUFFICIENT_TIME, INVALID }

    enum RateMode {
        RELAXED("松弛模式", "1:1", "每自律 / 学习 1 分钟兑换 1 分钟", 1, 1, 100),
        EASY("简单模式", "2:1", "每自律 / 学习 2 分钟兑换 1 分钟", 1, 2, 50),
        MODERATE("适中模式", "3:1", "每自律 / 学习 3 分钟兑换 1 分钟", 1, 3, 33),
        SCHOLAR("学霸模式", "4:1", "每自律 / 学习 4 分钟兑换 1 分钟", 1, 4, 25),
        INDULGENT("放纵模式", "1:2", "每自律 / 学习 1 分钟兑换 2 分钟 · 3 个达标日可领取放纵卡", 2, 1, 200),
        LAY_FLAT("躺平模式", "免限", "受限额度放开 · 下一个 04:00 自动恢复", 1, 1, 100);

        final String label;
        final String ratioText;
        final String summary;
        final int rewardNum;
        final int rewardDen;
        final int approxPercent;

        RateMode(String label, String ratioText, String summary, int rewardNum, int rewardDen, int approxPercent) {
            this.label = label;
            this.ratioText = ratioText;
            this.summary = summary;
            this.rewardNum = rewardNum;
            this.rewardDen = rewardDen;
            this.approxPercent = approxPercent;
        }

        boolean isNormal() {
            return this != INDULGENT && this != LAY_FLAT;
        }

        static RateMode fromName(String name) {
            if (name != null) {
                for (RateMode m : values()) if (m.name().equals(name)) return m;
            }
            return MODERATE;
        }
    }

    record Rule(String label, Category category) {}
    record Event(long timeMs, String type, String title, String detail, long deltaMs) {}
    record SoberWindow(long start, long end) {}

    static final class Habit {
        String name;
        int rewardMinutes;
        long createdMs;
        final TreeSet<String> checkIns = new TreeSet<>();

        Habit(String name, int rewardMinutes, String checkedOn) {
            this(name, rewardMinutes, checkedOn, 0L);
        }

        Habit(String name, int rewardMinutes, String checkedOn, long createdMs) {
            this.name = name;
            this.rewardMinutes = rewardMinutes;
            this.createdMs = createdMs;
            if (checkedOn != null && !checkedOn.isEmpty()) checkIns.add(checkedOn);
        }

        boolean checked(LocalDate date) {
            return checkIns.contains(date.toString());
        }

        int streak(LocalDate today) {
            LocalDate day = checked(today) ? today : today.minusDays(1);
            int count = 0;
            while (checked(day)) {
                count++;
                day = day.minusDays(1);
            }
            return count;
        }
    }

    static final class Todo {
        String id;
        String title;
        int rewardMinutes;
        boolean done;
        boolean claimed;
        String createdDate;
        String scheduledDate = "";
        String doneDate;
        long createdMs;
        boolean daily;

        Todo(String id, String title, int rewardMinutes, boolean done, boolean claimed,
             String createdDate, String doneDate) {
            this(id, title, rewardMinutes, done, claimed, createdDate, doneDate, 0L, false);
        }

        Todo(String id, String title, int rewardMinutes, boolean done, boolean claimed,
             String createdDate, String doneDate, long createdMs) {
            this(id, title, rewardMinutes, done, claimed, createdDate, doneDate, createdMs, false);
        }

        Todo(String id, String title, int rewardMinutes, boolean done, boolean claimed,
             String createdDate, String doneDate, long createdMs, boolean daily) {
            this.id = id;
            this.title = title;
            this.rewardMinutes = Math.max(0, Math.min(TODO_REWARD_MINUTES, rewardMinutes));
            this.done = done;
            this.claimed = claimed;
            this.createdDate = createdDate == null ? "" : createdDate;
            this.doneDate = doneDate == null ? "" : doneDate;
            this.createdMs = createdMs;
            this.daily = daily;
        }
    }

    static final class Reward {
        String id;
        String title;
        String subtitle;
        int costMinutes;
        int iconIndex;
        int colorIndex;
        boolean repeatable;
        int redeemedCount;
        long lastRedeemedMs;

        Reward(String id, String title, int costMinutes, int redeemedCount, long lastRedeemedMs) {
            this(id, title, "", costMinutes, 0, 0, true, redeemedCount, lastRedeemedMs);
        }

        Reward(String id, String title, String subtitle, int costMinutes, int iconIndex,
               int colorIndex, boolean repeatable, int redeemedCount, long lastRedeemedMs) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle == null ? "" : subtitle.trim();
            this.costMinutes = Math.max(5, Math.min(480, costMinutes));
            this.iconIndex = Math.max(0, Math.min(ShopCatalog.WISH_ICON_LABELS.length - 1, iconIndex));
            this.colorIndex = Math.max(0, Math.min(ShopCatalog.wishStyles().size() - 1, colorIndex));
            this.repeatable = repeatable;
            this.redeemedCount = Math.max(0, redeemedCount);
            this.lastRedeemedMs = lastRedeemedMs;
        }
    }

    static final class WishVoucher {
        String id;
        String rewardId;
        String title;
        String subtitle;
        int costMinutes;
        int iconIndex;
        int colorIndex;
        long issuedMs;
        boolean used;
        long usedMs;

        WishVoucher(String id, String rewardId, String title, String subtitle, int costMinutes,
                    int iconIndex, int colorIndex, long issuedMs, boolean used, long usedMs) {
            this.id = id;
            this.rewardId = rewardId == null ? "" : rewardId;
            this.title = title == null ? "" : title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.costMinutes = Math.max(0, costMinutes);
            this.iconIndex = Math.max(0, Math.min(ShopCatalog.WISH_ICON_LABELS.length - 1, iconIndex));
            this.colorIndex = Math.max(0, Math.min(ShopCatalog.wishStyles().size() - 1, colorIndex));
            this.issuedMs = issuedMs;
            this.used = used;
            this.usedMs = usedMs;
        }
    }

    record AbstinenceRun(long startedMs, long endedMs, boolean relapsed, String triggerTag, String note) {
        long durationMs() {
            return Math.max(0L, endedMs - startedMs);
        }
    }

    static final class Abstinence {
        String id;
        String name;
        long startedMs;
        int targetHours;
        int extraTargetMinutes;
        String customReward = "";

        int targetMinutes() {
            return targetHours * 60 + extraTargetMinutes;
        }

        void setTargetMinutes(int minutes) {
            int bounded = Math.max(60, Math.min(8760 * 60, minutes));
            targetHours = bounded / 60;
            extraTargetMinutes = bounded % 60;
        }

        String rewardLabel() {
            return customReward.isEmpty() ? "+" + rewardMinutes + " 分钟" : customReward;
        }

        String resolvedTreeSpecies() {
            return normalizeTreeSpecies(treeSpecies, targetHours);
        }
        int rewardMinutes;
        int completedCount;
        int relapseCount;
        long longestMs;
        boolean rewardClaimed;
        String reason;
        String blockPrompt = "";
        double dailySavingYuan;
        int iconIndex;
        long createdMs;
        long rewardGuardUntilMs;
        int totalEarnedMinutes;
        int urgeResistedCount;
        String treeSpecies = "";
        long stageStartedMs;
        long previousStartedMs;
        String previousStartedForDate = "";
        int previouslyClaimedTargetHours;
        final TreeSet<String> relapseDates = new TreeSet<>();
        final Map<String, String> diaryNotes = new LinkedHashMap<>();
        final Map<String, String> diaryTriggers = new LinkedHashMap<>();
        final LinkedHashSet<String> linkedPackages = new LinkedHashSet<>();
        final List<AbstinenceRun> runs = new ArrayList<>();

        Abstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                   int completedCount, int relapseCount, long longestMs, boolean rewardClaimed) {
            this(id, name, startedMs, targetHours, rewardMinutes, completedCount, relapseCount,
                    longestMs, rewardClaimed, "", 0.0, 0);
        }

        Abstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                   int completedCount, int relapseCount, long longestMs, boolean rewardClaimed,
                   String reason, double dailySavingYuan, int iconIndex) {
            this.id = id;
            this.name = name;
            this.startedMs = startedMs;
            this.stageStartedMs = startedMs;
            this.createdMs = startedMs;
            this.targetHours = Math.max(1, Math.min(8760, targetHours));
            this.rewardMinutes = Math.max(5, Math.min(MAX_ABSTINENCE_UI_REWARD_MINUTES, rewardMinutes));
            this.completedCount = Math.max(0, completedCount);
            this.relapseCount = Math.max(0, relapseCount);
            this.longestMs = Math.max(0L, longestMs);
            this.rewardClaimed = rewardClaimed;
            this.totalEarnedMinutes = this.completedCount * this.rewardMinutes;
            this.reason = reason == null ? "" : reason.trim();
            this.dailySavingYuan = (Double.isFinite(dailySavingYuan) && dailySavingYuan > 0.0)
                    ? Math.min(100_000.0, dailySavingYuan) : 0.0;
            this.iconIndex = Math.max(0, iconIndex);
        }
    }

    record DisciplineCategory(String id, String label, String icon) {
        static final DisciplineCategory STUDY = new DisciplineCategory("STUDY", "学习", "🎓");
        static final DisciplineCategory WORK = new DisciplineCategory("WORK", "工作", "💻");
        static final DisciplineCategory EXERCISE = new DisciplineCategory("EXERCISE", "运动", "🏃");
        static final DisciplineCategory FITNESS = new DisciplineCategory("FITNESS", "健身", "🏋️");
        static final DisciplineCategory VOCABULARY = new DisciplineCategory("VOCABULARY", "记单词", "📖");
        static final DisciplineCategory UNCLASSIFIED = new DisciplineCategory("UNCLASSIFIED", "未分类", "");
        static final List<DisciplineCategory> PRESETS = List.of(STUDY, WORK, EXERCISE, FITNESS, VOCABULARY);
    }

    record DisciplineReport(long totalMs, long learningMs, long earnedMs, int activeDays,
                            Map<DisciplineCategory, Long> categoryMs) {}

    final ScreenRest screenRest = new ScreenRest();

    static final class Day {
        final ScreenRest.Daily rest = new ScreenRest.Daily();
        final Map<String, Long> usage = new LinkedHashMap<>();
        final Map<String, Long> disciplineCategoryMs = new LinkedHashMap<>();
        boolean signedIn;
        long learningMs;
        long limitedMs;
        long focusMs;
        long offlineMs;
        long earnedMs;
        long indulgentEligibleEarnedMs;
        long spentMs;
        int checkIns;
        long learningEarnedMs;
        long focusEarnedMs;
        long offlineEarnedMs;
        long todoEarnedMs;
        int todoClaimedCount;
        long habitEarnedMs;
        long wakeEarnedMs;
        long areaEarnedMs;
        int steps;
        int stepsClaimed;
        long stepsEarnedMs;
        long rewardSpentMs;
        long configSpentMs;
        final List<Event> events = new ArrayList<>();

        long exchangeEarnedMinutes() {
            return Math.max(0L, earnedMs / MINUTE - (signedIn ? DAILY_SIGN_IN_MINUTES : 0));
        }
    }

    final Map<String, Rule> rules = new LinkedHashMap<>();
    final Map<String, Habit> habits = new LinkedHashMap<>();
    final Map<String, Abstinence> abstinences = new LinkedHashMap<>();
    final Map<String, Day> days = new LinkedHashMap<>();
    final Map<String, Todo> todos = new LinkedHashMap<>();
    final Map<String, Reward> rewards = new LinkedHashMap<>();
    final TreeSet<String> earlySleepDays = new TreeSet<>();
    final TreeSet<String> earlySleepFailed = new TreeSet<>();
    final TreeSet<String> earlySleepWakeDates = new TreeSet<>();
    final EarlyWakeChallenge earlyWake = new EarlyWakeChallenge();
    final AreaCheckIn areaCheckIn = new AreaCheckIn();
    final TreeSet<Long> heartbeats = new TreeSet<>();
    final Set<String> hiddenCards = new LinkedHashSet<>();
    final Set<String> expandedRedeemCards = new LinkedHashSet<>();
    final Set<String> completedGuides = new LinkedHashSet<>();

    long creditMs;
    DisciplineCategory stopwatchCategory = DisciplineCategory.UNCLASSIFIED;
    DisciplineCategory countdownCategory = DisciplineCategory.UNCLASSIFIED;
    final Map<String, String> customDisciplineCategories = new LinkedHashMap<>();
    final Map<String, String> customDisciplineCategoryIcons = new LinkedHashMap<>();
    final Set<String> archivedDisciplineCategories = new LinkedHashSet<>();
    int creditRemainder;
    long vaultMs;
    int vaultStepMinutes = 10;

    RateMode rateMode = RateMode.MODERATE;
    RateMode previousMode = RateMode.MODERATE;
    String modeSwitchDate = "";
    String indulgentActiveDate = "";
    String layFlatActiveDate = "";
    int indulgentPasses;
    int pendingIndulgentRewards;
    int layFlatCards;
    int disciplinedProgress;
    BooleanSupplier indulgentLockPermissions = () -> false;
    int totalDisciplineSessions;
    final TreeSet<String> disciplinedDays = new TreeSet<>();
    String lastResetDate = "";

    int vaultExpansionCount;
    int vaultExpandCards;
    int indulgentPaidMinutes;
    final Set<String> ownedShopItems = new LinkedHashSet<>();
    final Map<String, Integer> shopItemPaidMinutes = new LinkedHashMap<>();
    String equippedPiggySkin = "default";
    String equippedRedeemEffect = "default";
    static final String GARDENER_DORO = "doro";
    static final String GARDENER_PHOEBE = "phoebe";
    static final String GARDENER_FISH = "fish";
    static final String GARDENER_XIAOSI = "xiaosi";
    String orchardGardener = GARDENER_DORO;
    boolean gardenerCompanion = true;
    final List<WishVoucher> wishVouchers = new ArrayList<>();

    int learningPercent = 33;
    int focusPercent = 33;
    int offlinePercent = 33;
    boolean bedtime;
    int sleepStart = 23 * 60;
    int sleepEnd = 7 * 60;
    long sleepTargetEndMs;
    long sleepLockBypassEndMs;
    String earlySleepPendingClaimDate = "";
    int earlySleepRewardMinutes = MIN_EARLY_SLEEP_REWARD_MINUTES;
    int earlySleepPendingRewardMinutes;
    long acknowledgedSleepProtectionEnd;
    long pendingLearningMs;
    int todoDailyCapMinutes = 30;
    int habitDailyCapMinutes = 25;
    int stepDailyCapMinutes = 30;
    int themeMode = THEME_SYSTEM;
    int appLanguage = LANG_ZH_CN;
    int colorTheme = PALETTE_SAGE;
    final Set<String> freeConfigUsedKeys = new LinkedHashSet<>();

    int presetWork = 25;
    int pomodoroWork = 25;
    int pomodoroRest = 5;
    int pomodoroRounds = 4;
    long phaseEnd;
    long phaseRewardCursor;
    long phaseEligibleMs;
    long phaseDuration;
    long pausedRemaining;
    int workMinutes;
    int restMinutes;
    int roundsLeft;
    boolean inBreak;

    long offlineStartMs;
    long offlineSessionStarted;
    boolean offlineSessionPaused;
    long offlineAccumulatedMs;
    long offlineEligibleAccumulatedMs;
    long offlineUnredeemedMs;

    long soberUntil;
    long soberPausedMs;
    long soberStarted;
    long soberSessionStarted;
    long soberVaultPaid;
    String bedtimeSuspendedOn = "";
    final Set<String> globalAllowlist = new LinkedHashSet<>();
    String soberPaidOn = "";
    String soberPackage = "";
    String soberApp = "";
    final Map<String, String> soberApps = new LinkedHashMap<>();
    final List<SoberWindow> soberWindows = new ArrayList<>();

    int stepsPerReward = 2000;
    int stepRewardMinutes = 5;
    String stepBaselineDate = "";
    float stepLastCounter = -1f;
    int stepBoot = -1;
    long stepLastTimestamp;
    long stepLastWallMs;

    long firstSeenMs;
    long setupStartedMs;
    final Map<String, Long> learningByMode = new LinkedHashMap<>();
    boolean floatingBall;
    boolean persistentNotification = true;
    boolean excludeFromRecents;
    final GuardHistory guard = new GuardHistory();
    boolean guardSettingsDuringFocus;
    final RuleLock ruleLock = new RuleLock();
    final List<RuleLock.CustomScheme> ruleLockSchemes = new ArrayList<>();
    boolean hapticFeedback = true;
    boolean vaultCardCollapsed;
    boolean rewardsSeeded;
    boolean freeLearningSlotUsed;
    boolean freeHabitSlotUsed;
    int totalUrgeResistedCount;
    long archivedAbstinenceMs;
    int archivedAbstinenceEarnedMinutes;
    final Map<String, Integer> harvestedTrees = new LinkedHashMap<>();

    boolean timeAwarenessBar = true;
    boolean layFlatAuraEffect = true;
    boolean themeAtmosphereMotion = true;
    static final String LEGACY_DEFAULT_BLOCK_APPEARANCE = "default";
    static final String BUILTIN_FULL_1 = "builtin_full_1";
    static final String BUILTIN_FULL_2 = "builtin_full_2";
    static final String BUILTIN_FULL_3 = "builtin_full_3";
    static final String BUILTIN_FULL_4 = "builtin_full_4";
    static final String BUILTIN_SQUARE_1 = "builtin_square_1";
    static final String BUILTIN_SQUARE_2 = "builtin_square_2";
    static final String BUILTIN_SQUARE_3 = "builtin_square_3";
    static final String BUILTIN_SQUARE_4 = "builtin_square_4";
    static final String BUILTIN_SQUARE_5 = "builtin_square_5";
    static final String DEFAULT_BLOCK_APPEARANCE = BUILTIN_FULL_1;
    static final int BUILTIN_SQUARE_PERCENT = 55;
    static final int BUILTIN_TEXT_SIZE = 30;
    static final String TIMER_BG_CUSTOM = "custom";
    static final String SLEEP_BG_AURORA = "aurora";

    record BlockAppearance(String id, boolean fullImage, int squarePercent, int fullZoom, int textSize,
                           String text, String sleepText, boolean builtIn) {
        BlockAppearance {
            squarePercent = Math.max(30, Math.min(90, squarePercent));
            fullZoom = Math.max(100, Math.min(175, fullZoom));
            textSize = Math.max(18, Math.min(48, textSize));
            text = text == null ? "" : text;
            sleepText = sleepText == null ? "" : sleepText;
        }

        BlockAppearance(String id, boolean fullImage, int squarePercent, int fullZoom, int textSize, String text) {
            this(id, fullImage, squarePercent, fullZoom, textSize, text, "", isBuiltInBlockId(id));
        }

        String displayText(Restriction reason) {
            if (reason == Restriction.BEDTIME && !sleepText.isEmpty()) return sleepText;
            if (reason == Restriction.ABSTINENCE) return builtIn ? "" : text;
            return text;
        }

        static BlockAppearance defaults(String id, String text) {
            return new BlockAppearance(id, false, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE, text, "", false);
        }

        static boolean validId(String id) {
            return LEGACY_DEFAULT_BLOCK_APPEARANCE.equals(id)
                    || isBuiltInBlockId(id)
                    || (id != null && id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
        }
    }

    private static final List<BlockAppearance> BUILTIN_BLOCK_APPEARANCES = createBuiltInBlockAppearances();

    private static List<BlockAppearance> createBuiltInBlockAppearances() {
        List<BlockAppearance> list = new ArrayList<>();
        list.add(new BlockAppearance(BUILTIN_FULL_1, true, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "呆货，不准看了", "呆货，快去睡觉", true));
        list.add(new BlockAppearance(BUILTIN_FULL_2, true, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "该学习啦！", "该睡觉啦！", true));
        list.add(new BlockAppearance(BUILTIN_FULL_3, true, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "你就是扶不起的阿斗？", "还不睡，你就是扶不起的阿斗？", true));
        list.add(new BlockAppearance(BUILTIN_FULL_4, true, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "不准玩了，听到没有", "不准熬夜了，听到没有", true));
        list.add(new BlockAppearance(BUILTIN_SQUARE_1, false, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "你不要再假装学习了", "", true));
        list.add(new BlockAppearance(BUILTIN_SQUARE_2, false, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "还在玩，真棒", "", true));
        list.add(new BlockAppearance(BUILTIN_SQUARE_3, false, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "求你别玩了活爹", "", true));
        list.add(new BlockAppearance(BUILTIN_SQUARE_4, false, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "回家吧孩子", "", true));
        list.add(new BlockAppearance(BUILTIN_SQUARE_5, false, BUILTIN_SQUARE_PERCENT, 100, BUILTIN_TEXT_SIZE,
                "这个人还在玩", "", true));
        return java.util.Collections.unmodifiableList(list);
    }

    static List<BlockAppearance> builtInAppearances() {
        return BUILTIN_BLOCK_APPEARANCES;
    }

    static List<BlockAppearance> builtInFullAppearances() {
        List<BlockAppearance> out = new ArrayList<>();
        for (BlockAppearance item : BUILTIN_BLOCK_APPEARANCES) {
            if (item.fullImage()) out.add(item);
        }
        return out;
    }

    static BlockAppearance builtInBlockAppearance(String id) {
        if (id == null) return null;
        for (BlockAppearance item : BUILTIN_BLOCK_APPEARANCES) {
            if (item.id().equals(id)) return item;
        }
        return null;
    }

    static boolean isBuiltInBlockId(String id) {
        return builtInBlockAppearance(id) != null;
    }

    static boolean isBuiltInFullBlockId(String id) {
        BlockAppearance item = builtInBlockAppearance(id);
        return item != null && item.fullImage();
    }

    final Map<String, BlockAppearance> blockAppearances = new LinkedHashMap<>();
    final Set<String> enabledBlockAppearances = new LinkedHashSet<>();
    int builtInBlockCatalogVersion = 1;
    String lastBlockAppearance = "";
    String lastBedtimeBlockAppearance = "";
    String lastAbstinenceBlockAppearance = "";
    String focusTimerBackgroundId = BUILTIN_FULL_1;
    String purposeTimerBackgroundId = BUILTIN_FULL_1;
    String sleepLockBackgroundId = SLEEP_BG_AURORA;

    FocusState() {
        ensureBuiltInBlockAppearances(true);
        seedDefaultRewardsIfNeeded();
        syncLegacyPercents();
    }

    void applyFreshInstallDefaults(long now, ZoneId zone) {
        rateMode = RateMode.EASY;
        previousMode = RateMode.EASY;
        syncLegacyPercents();
        creditMs = INITIAL_CREDIT_MINUTES * MINUTE;
        layFlatCards = 1;
        String todayStr = date(now, zone);
        lastResetDate = todayStr;
        colorTheme = PALETTE_SAGE;
        hiddenCards.clear();
        hiddenCards.add("sleep");
        hiddenCards.add("wake");
        hiddenCards.add(AreaCheckIn.CARD_KEY);
        hiddenCards.add("todos");
        hiddenCards.add("steps");
        completedGuides.clear();
        if (firstSeenMs == 0L) firstSeenMs = now;
        seedDefaultRewardsIfNeeded();
        logEvent(todayStr, now, "INFO", "初次见面欢迎礼",
                "初始赠送 " + INITIAL_CREDIT_MINUTES + " 分钟今日可用时长及 1 张躺平卡",
                INITIAL_CREDIT_MINUTES * MINUTE);
    }

    boolean isGuideCompleted(String key) {
        return key != null && completedGuides.contains(key);
    }

    void markGuideCompleted(String key) {
        if (key != null && !key.isEmpty()) completedGuides.add(key);
    }

    void markAllGuidesCompleted() {
        completedGuides.addAll(ALL_GUIDE_KEYS);
    }

    void resetAllGuides() {
        completedGuides.clear();
    }

    void ensureBuiltInBlockAppearances(boolean enableMissingBuiltIns) {
        Map<String, BlockAppearance> custom = new LinkedHashMap<>();
        for (BlockAppearance item : blockAppearances.values()) {
            if (!isBuiltInBlockId(item.id())) {
                custom.put(item.id(), new BlockAppearance(item.id(), item.fullImage(), item.squarePercent(),
                        item.fullZoom(), item.textSize(), item.text(), item.sleepText(), false));
            }
        }
        blockAppearances.clear();
        for (BlockAppearance builtIn : BUILTIN_BLOCK_APPEARANCES) {
            blockAppearances.put(builtIn.id(), builtIn);
            if (enableMissingBuiltIns) enabledBlockAppearances.add(builtIn.id());
        }
        blockAppearances.putAll(custom);
        enabledBlockAppearances.retainAll(blockAppearances.keySet());
        if (enabledBlockAppearances.isEmpty()) {
            enabledBlockAppearances.add(DEFAULT_BLOCK_APPEARANCE);
        }
    }

    boolean putCustomBlockAppearance(BlockAppearance appearance) {
        if (appearance == null || isBuiltInBlockId(appearance.id()) || !BlockAppearance.validId(appearance.id())) {
            return false;
        }
        blockAppearances.put(appearance.id(), new BlockAppearance(appearance.id(), appearance.fullImage(),
                appearance.squarePercent(), appearance.fullZoom(), appearance.textSize(),
                appearance.text(), appearance.sleepText(), false));
        return true;
    }

    boolean setBlockAppearanceEnabled(String id, boolean enabled) {
        if (!blockAppearances.containsKey(id)) return false;
        if (enabled) return enabledBlockAppearances.add(id);
        return enabledBlockAppearances.size() > 1 && enabledBlockAppearances.remove(id);
    }

    boolean removeBlockAppearance(String id) {
        if (isBuiltInBlockId(id)) return false;
        if (blockAppearances.size() <= 1 || blockAppearances.remove(id) == null) return false;
        enabledBlockAppearances.remove(id);
        if (enabledBlockAppearances.isEmpty()) enabledBlockAppearances.add(blockAppearances.keySet().iterator().next());
        if (id.equals(lastBlockAppearance)) lastBlockAppearance = "";
        if (id.equals(lastBedtimeBlockAppearance)) lastBedtimeBlockAppearance = "";
        if (id.equals(lastAbstinenceBlockAppearance)) lastAbstinenceBlockAppearance = "";
        return true;
    }

    BlockAppearance nextBlockAppearance() {
        return nextBlockAppearance(Restriction.BUDGET);
    }

    BlockAppearance nextBlockAppearance(Restriction reason) {
        if (reason == Restriction.ABSTINENCE) {
            List<BlockAppearance> custom = new ArrayList<>();
            for (BlockAppearance appearance : blockAppearances.values()) {
                if (!appearance.builtIn() && enabledBlockAppearances.contains(appearance.id())) {
                    custom.add(appearance);
                }
            }
            if (!custom.isEmpty()) {
                BlockAppearance first = null;
                boolean next = false;
                for (BlockAppearance appearance : custom) {
                    if (first == null) first = appearance;
                    if (next) return appearance;
                    next = appearance.id().equals(lastAbstinenceBlockAppearance);
                }
                return first;
            }
        }
        if (reason == Restriction.BEDTIME) {
            List<BlockAppearance> candidates = new ArrayList<>();
            for (BlockAppearance appearance : blockAppearances.values()) {
                if (appearance.fullImage() && enabledBlockAppearances.contains(appearance.id())) {
                    candidates.add(appearance);
                }
            }
            if (candidates.isEmpty()) {
                candidates.addAll(builtInFullAppearances());
            }
            BlockAppearance first = null;
            boolean next = false;
            for (BlockAppearance appearance : candidates) {
                if (first == null) first = appearance;
                if (next) return appearance;
                next = appearance.id().equals(lastBedtimeBlockAppearance);
            }
            return first == null ? BUILTIN_BLOCK_APPEARANCES.get(0) : first;
        }
        BlockAppearance first = null;
        boolean next = false;
        for (BlockAppearance appearance : blockAppearances.values()) {
            if (!enabledBlockAppearances.contains(appearance.id())) continue;
            if (first == null) first = appearance;
            if (next) return appearance;
            next = appearance.id().equals(lastBlockAppearance);
        }
        return first == null ? blockAppearances.values().iterator().next() : first;
    }

    static boolean isCustomTimerBackground(String id) {
        return id != null && (TIMER_BG_CUSTOM.equals(id) || id.matches("custom_[0-9a-f]{32}"));
    }

    boolean setFocusTimerBackgroundId(String id) {
        if (!isCustomTimerBackground(id) && !isBuiltInFullBlockId(id)) return false;
        focusTimerBackgroundId = id;
        return true;
    }

    boolean setPurposeTimerBackgroundId(String id) {
        if (!isCustomTimerBackground(id) && !isBuiltInFullBlockId(id)) return false;
        purposeTimerBackgroundId = id;
        return true;
    }

    boolean setSleepLockBackgroundId(String id) {
        if (!SLEEP_BG_AURORA.equals(id) && !isCustomTimerBackground(id) && !isBuiltInFullBlockId(id)) return false;
        sleepLockBackgroundId = id;
        return true;
    }

    boolean setColorTheme(int palette) {
        for (ShopCatalog.AppTheme theme : ShopCatalog.appThemes()) {
            if (theme.palette() == palette) {
                if (!isShopItemOwned(theme.id())) return false;
                colorTheme = palette;
                return true;
            }
        }
        return false;
    }

    int effectiveColorTheme() {
        if (rateMode == RateMode.INDULGENT) return PALETTE_INDULGENT;
        if (rateMode == RateMode.LAY_FLAT) return PALETTE_LAY_FLAT;
        return colorTheme;
    }

    boolean isModeThemeActive() {
        return rateMode == RateMode.INDULGENT || rateMode == RateMode.LAY_FLAT;
    }

    void syncLegacyPercents() {
        learningPercent = rateMode.approxPercent;
        focusPercent = rateMode.approxPercent;
        offlinePercent = rateMode.approxPercent;
    }

    static LocalDate logicDate(long now, ZoneId zone) {
        ZonedDateTime zdt = Instant.ofEpochMilli(now).atZone(zone);
        return zdt.getHour() < RESET_HOUR ? zdt.toLocalDate().minusDays(1) : zdt.toLocalDate();
    }

    static LocalDate today() {
        return logicDate(System.currentTimeMillis(), ZoneId.systemDefault());
    }

    static String date(long now, ZoneId zone) {
        return logicDate(now, zone).toString();
    }

    static long logicDayStartMs(LocalDate logicDay, ZoneId zone) {
        return logicDay.atTime(RESET_HOUR, 0).atZone(zone).toInstant().toEpochMilli();
    }

    static String resetLabel() {
        return resetLabel(System.currentTimeMillis(), ZoneId.systemDefault());
    }

    static String resetLabel(long now, ZoneId zone) {
        long reset = nextResetMs(now, zone);
        long remaining = (reset - now + MINUTE - 1) / MINUTE;
        if (remaining <= 15) return remaining + " 分钟后";
        boolean same = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                .equals(java.time.Instant.ofEpochMilli(reset).atZone(zone).toLocalDate());
        return same ? "今日 04:00" : "明日 04:00";
    }

    boolean setupGrace(String key, long now, ZoneId zone) {
        if (setupStartedMs <= 0 || now < setupStartedMs || now - setupStartedMs >= 10 * MINUTE
                || isRuleLockActive(now) || active() || offlineRunning() || soberActive(now)
                || isSleepLocked(now, zone) || !rateMode.isNormal()) return false;
        if (!("step_config".equals(key) || "cap_todo".equals(key) || "cap_habit".equals(key)
                || "cap_step".equals(key))) return false;
        Day d = days.get(date(now, zone));
        return d == null || (d.todoEarnedMs == 0 && d.habitEarnedMs == 0 && d.stepsEarnedMs == 0);
    }

    static long nextResetMs(long now, ZoneId zone) {
        return logicDayStartMs(logicDate(now, zone).plusDays(1), zone);
    }

    boolean syncResetDay(long now, ZoneId zone) {
        String todayStr = date(now, zone);
        if (lastResetDate == null || lastResetDate.isEmpty()) {
            lastResetDate = todayStr;
            return restoreTemporaryModeIfExpired(todayStr, now);
        }
        if (todayStr.equals(lastResetDate)) {
            return restoreTemporaryModeIfExpired(todayStr, now);
        }
        if (todayStr.compareTo(lastResetDate) > 0) {
            Day previous = days.get(lastResetDate);
            if (previous != null && previous.rest.effective > 0) previous.rest.expire();
            for (Todo todo : todos.values()) {
                if (todo.daily) {
                    todo.done = false;
                    todo.claimed = false;
                    todo.doneDate = "";
                }
            }
        }
        long clearedCredit = creditMs;
        creditMs = 0L;
        creditRemainder = 0;
        if (sleepScheduleIssue(sleepStart, sleepEnd) != SleepScheduleIssue.NONE) {
            int[] norm = normalizeSleepSchedule(sleepStart, sleepEnd);
            sleepStart = norm[0];
            sleepEnd = norm[1];
        }
        restoreTemporaryModeIfExpired(todayStr, now);
        lastResetDate = todayStr;
        if (clearedCredit > 0L) {
            logEvent(todayStr, now, "RESET", "凌晨 04:00 每日重置",
                    "已清零上一周期剩余可用 " + (clearedCredit / MINUTE) + " 分钟（储蓄罐已保留）", -clearedCredit);
        }
        return true;
    }

    private boolean restoreTemporaryModeIfExpired(String todayStr, long now) {
        if (rateMode == RateMode.INDULGENT
                && !indulgentActiveDate.isEmpty()
                && !todayStr.equals(indulgentActiveDate)) {
            restoreToNormalMode("放纵模式到期恢复", todayStr, now);
            return true;
        }
        if (rateMode == RateMode.LAY_FLAT
                && !layFlatActiveDate.isEmpty()
                && !todayStr.equals(layFlatActiveDate)) {
            restoreToNormalMode("躺平模式到期恢复", todayStr, now);
            return true;
        }
        return false;
    }

    private void restoreToNormalMode(String title, String dateStr, long now) {
        RateMode restore = (previousMode != null && previousMode.isNormal())
                ? previousMode : RateMode.MODERATE;
        rateMode = restore;
        previousMode = restore;
        indulgentActiveDate = "";
        layFlatActiveDate = "";
        creditRemainder = 0;
        syncLegacyPercents();
        logEvent(dateStr, now, "CONFIG", title,
                "本次 04:00 重置后恢复为" + restore.label, 0L);
    }

    void seedDefaultRewardsIfNeeded() {
        if (rewardsSeeded || !rewards.isEmpty()) {
            rewardsSeeded = true;
            return;
        }
        rewards.put("rw_milktea", new Reward("rw_milktea", "喝一杯奶茶", "忙碌生活中的一点甜",
                30, 0, 0, true, 0, 0L));
        rewards.put("rw_movie", new Reward("rw_movie", "看一场电影", "留一段时间给自己",
                90, 1, 1, true, 0, 0L));
        rewardsSeeded = true;
    }

    Day day(String date) {
        return days.computeIfAbsent(date, ignored -> new Day());
    }

    boolean isSignedIn(LocalDate logicDay) {
        Day stats = days.get(logicDay.toString());
        return stats != null && stats.signedIn;
    }

    synchronized boolean signIn(long now, ZoneId zone) {
        syncResetDay(now, zone);
        String date = date(now, zone);
        Day stats = day(date);
        if (stats.signedIn) return false;
        stats.signedIn = true;
        long gain = DAILY_SIGN_IN_MINUTES * MINUTE;
        grant(stats, gain, date, now, zone);
        logEvent(date, now, "SIGN_IN", "每日签到", "领取 " + DAILY_SIGN_IN_MINUTES + " 分钟可用时长", gain);
        return true;
    }

    long used(String pkg, String date) {
        Day entry = days.get(date);
        return entry == null ? 0 : entry.usage.getOrDefault(pkg, 0L);
    }

    boolean bedtimeAt(long time, ZoneId zone) {
        if (!bedtime || sleepStart == sleepEnd || bedtimeSuspended(date(time, zone))) return false;
        LocalTime clock = Instant.ofEpochMilli(time).atZone(zone).toLocalTime();
        int minute = clock.getHour() * 60 + clock.getMinute();
        return sleepStart < sleepEnd
                ? minute >= sleepStart && minute < sleepEnd
                : minute >= sleepStart || minute < sleepEnd;
    }

    private long sleepBoundary(LocalDate date, int minute, ZoneId zone) {
        return date.atTime(LocalTime.ofSecondOfDay(minute * 60L)).atZone(zone).toInstant().toEpochMilli();
    }

    private long protectionEnd(LocalDate startDate, int startMinute, int endMinute, ZoneId zone) {
        LocalDate endDate = startMinute > endMinute ? startDate.plusDays(1) : startDate;
        return sleepBoundary(endDate, endMinute, zone);
    }

    private long protectionEndContaining(long now, ZoneId zone) {
        int startMinute = sleepProtectionStartMinute();
        int endMinute = sleepProtectionEndMinute();
        LocalDate date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        long todayStart = sleepBoundary(date, startMinute, zone);
        if (now < todayStart) date = date.minusDays(1);
        long end = protectionEnd(date, startMinute, endMinute, zone);
        return now < end ? end : 0L;
    }

    private boolean usesCustomSleepProtection() {
        return bedtime && sleepStart >= 0 && sleepStart < 24 * 60
                && sleepEnd >= 0 && sleepEnd < 24 * 60 && sleepStart != sleepEnd;
    }

    private int sleepProtectionStartMinute() {
        return usesCustomSleepProtection() ? sleepStart : DEFAULT_SLEEP_PROTECTION_START_MINUTE;
    }

    private int sleepProtectionEndMinute() {
        return usesCustomSleepProtection() ? sleepEnd : DEFAULT_SLEEP_PROTECTION_END_MINUTE;
    }

    long sleepProtectionPromptKey(long now, ZoneId zone) {
        long end = protectionEndContaining(now, zone);
        return end > 0L && end != acknowledgedSleepProtectionEnd
                && !isSleepLocked(now, zone) && !bedtimeSuspended(date(now, zone)) ? end : 0L;
    }

    long nextSleepProtectionStart(long now, ZoneId zone) {
        int startMinute = sleepProtectionStartMinute();
        LocalDate date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        long start = sleepBoundary(date, startMinute, zone);
        return start > now ? start : sleepBoundary(date.plusDays(1), startMinute, zone);
    }

    long eligibleDisciplineMs(long start, long end, ZoneId zone) {
        long total = 0;
        for (var span : guard.spans) {
            if (span.start() >= end) break;
            if (span.excludedFrom() == 0 || span.end() <= start) continue;
            total += outsideSleepMs(start, Math.min(end, span.excludedFrom()), zone);
            start = Math.max(start, span.end());
            if (start >= end) return total;
        }
        return total + outsideSleepMs(start, end, zone);
    }

    private long outsideSleepMs(long start, long end, ZoneId zone) {
        if (end <= start) return 0L;
        int startMinute = sleepProtectionStartMinute();
        int endMinute = sleepProtectionEndMinute();
        long eligible = end - start;
        LocalDate date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate().minusDays(1);
        LocalDate endDate = Instant.ofEpochMilli(end).atZone(zone).toLocalDate();
        for (; !date.isAfter(endDate); date = date.plusDays(1)) {
            long from = Math.max(start, sleepBoundary(date, startMinute, zone));
            long until = Math.min(end, protectionEnd(date, startMinute, endMinute, zone));
            eligible -= Math.max(0L, until - from);
        }
        return Math.max(0L, eligible);
    }

    void changeSleepSchedule(int start, int end, long now, ZoneId zone) {
        if (isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) return;
        if (bedtime) checkpointDisciplineReward(now, zone);
        sleepStart = start;
        sleepEnd = end;
    }

    private void checkpointDisciplineReward(long now, ZoneId zone) {
        if (offlineRunning() && now > offlineStartMs) {
            pauseOffline(now, zone);
            offlineStartMs = now;
        }
        if (phaseEnd > 0L && !inBreak) checkpointCountdown(Math.min(now, phaseEnd), zone);
    }

    boolean hasSoberApps() {
        return !soberApps.isEmpty() || !soberPackage.isEmpty();
    }

    boolean isSoberAllowed(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if (soberApps.containsKey(pkg) || pkg.equals(soberPackage)) return true;
        List<String> aliases = RUNTIME_HOST_ALIASES.get(pkg);
        if (aliases != null) {
            for (String alias : aliases) {
                if (soberApps.containsKey(alias) || alias.equals(soberPackage)) return true;
            }
        }
        return false;
    }

    String soberSummaryLabel() {
        if (!soberApps.isEmpty()) return summarizeApps(soberApps);
        return soberApp == null ? "" : soberApp;
    }

    private static String summarizeApps(Map<String, String> apps) {
        if (apps == null || apps.isEmpty()) return "";
        int size = apps.size();
        var it = apps.values().iterator();
        String first = it.next();
        if (size == 1) return first;
        String second = it.next();
        if (size == 2) return first + "、" + second;
        return first + "、" + second + " 等 " + size + " 个应用";
    }

    boolean soberActive(long now) {
        return hasSoberApps() && soberUntil > now;
    }

    long soberRemaining(long now) {
        long remaining = Math.max(0L, soberUntil - now);
        if (soberStarted > 0) return Math.min(remaining, Math.max(0L, soberUntil - soberStarted));
        if (!soberWindows.isEmpty()) {
            SoberWindow window = soberWindows.get(soberWindows.size() - 1);
            if (window.end() == soberUntil) return Math.min(remaining, window.end() - window.start());
        }
        return remaining;
    }

    boolean canStartSober(long now, ZoneId zone) {
        return !soberActive(now) && !active() && !offlineActive() && !isSleepLocked(now, zone);
    }

    boolean startSober(String pkg, String label, int minutes, long now, ZoneId zone) {
        if (pkg == null || pkg.isEmpty()) return false;
        Map<String, String> apps = new LinkedHashMap<>();
        apps.put(pkg, (label == null || label.isEmpty()) ? pkg : label);
        return startSober(apps, minutes, now, zone);
    }

    boolean startSober(Map<String, String> apps, int minutes, long now, ZoneId zone) {
        if (minutes < 1 || minutes > MAX_SOBER_MINUTES || soberPausedMs > 0) return false;
        return beginSober(apps, minutes * MINUTE, now, zone, "开启目的模式");
    }

    boolean resumeSober(long now, ZoneId zone) {
        Map<String, String> apps = new LinkedHashMap<>(soberApps);
        if (apps.isEmpty() && !soberPackage.isEmpty()) {
            apps.put(soberPackage, soberApp.isEmpty() ? soberPackage : soberApp);
        }
        return beginSober(apps, soberPausedMs, now, zone, "继续目的模式");
    }

    private boolean beginSober(Map<String, String> apps, long duration, long now, ZoneId zone, String action) {
        if (apps == null || apps.isEmpty() || duration <= 0 || !canStartSober(now, zone)) return false;
        Map<String, String> cleaned = new LinkedHashMap<>();
        for (var entry : apps.entrySet()) {
            String pkg = entry.getKey();
            if (pkg == null || pkg.isEmpty()) continue;
            String label = entry.getValue();
            cleaned.put(pkg, (label == null || label.isEmpty()) ? pkg : label);
        }
        if (cleaned.isEmpty()) return false;
        syncResetDay(now, zone);
        soberApps.clear();
        soberApps.putAll(cleaned);
        soberPackage = cleaned.keySet().iterator().next();
        soberApp = summarizeApps(cleaned);
        soberVaultPaid = 0;
        soberPaidOn = "";
        if (soberPausedMs == 0 || soberSessionStarted == 0) soberSessionStarted = now;
        soberPausedMs = 0;
        soberStarted = now;
        soberUntil = now + duration;
        long retainFrom = logicDayStartMs(logicDate(now, zone).minusDays(1), zone);
        soberWindows.removeIf(window -> window.end() <= retainFrom);
        logEvent(date(now, zone), now, "SOBER", action, soberApp, 0L);
        return true;
    }

    long pauseSober(long now, ZoneId zone) {
        if (!soberActive(now)) return 0;
        soberPausedMs = soberRemaining(now);
        if (soberStarted > 0) {
            soberStarted = 0;
            soberUntil = 0;
            logEvent(date(now, zone), now, "SOBER", "暂停目的模式", soberSummaryLabel(), 0L);
        } else {
            refundSober(now, zone, "暂停目的模式");
        }
        return soberPausedMs;
    }

    long stopSober(long now, ZoneId zone) {
        long refunded = soberStarted == 0 && soberActive(now) ? refundSober(now, zone, "结束目的模式") : 0;
        if (soberStarted > 0) logEvent(date(now, zone), now, "SOBER", "结束目的模式", soberSummaryLabel(), 0L);
        soberStarted = 0;
        soberPausedMs = 0;
        soberUntil = 0;
        soberVaultPaid = 0;
        soberPaidOn = "";
        soberPackage = "";
        soberApp = "";
        soberApps.clear();
        return refunded;
    }

    boolean expireSober(long now, ZoneId zone) {
        if (soberUntil <= 0 || soberUntil > now) return false;
        stopSober(now, zone);
        return true;
    }

    private long refundSober(long now, ZoneId zone, String action) {
        long remaining = soberRemaining(now);
        syncResetDay(now, zone);
        long toVault = Math.min(Math.min(remaining, soberVaultPaid), vaultRemainingCapacityMs());
        vaultMs += toVault;
        creditMs += remaining - toVault;
        Day paidDay = days.get(soberPaidOn);
        if (paidDay != null) paidDay.spentMs = Math.max(0L, paidDay.spentMs - remaining);
        logEvent(date(now, zone), now, "SOBER", action + " · 退回未用时长", soberSummaryLabel(), remaining);
        if (!soberWindows.isEmpty()) {
            int last = soberWindows.size() - 1;
            SoberWindow window = soberWindows.get(last);
            soberWindows.set(last, new SoberWindow(window.start(), Math.max(window.start(), now)));
        }
        soberUntil = 0;
        soberVaultPaid = 0;
        soberPaidOn = "";
        return remaining;
    }

    boolean migrateLegacySober(long now, ZoneId zone) {
        if (soberUntil == 0 || hasSoberApps()) return false;
        long remaining = soberRemaining(now);
        if (remaining > 0) {
            syncResetDay(now, zone);
            creditMs += remaining;
            Day day = day(date(now, zone));
            day.spentMs = Math.max(0L, day.spentMs - remaining);
            logEvent(date(now, zone), now, "SOBER", "退回旧版目的模式剩余时长", "", remaining);
        }
        soberUntil = 0;
        return true;
    }

    static long usageOutsideSober(long start, long end, List<SoberWindow> windows) {
        long duration = end - start;
        for (SoberWindow window : windows) {
            duration -= Math.max(0L, Math.min(end, window.end()) - Math.max(start, window.start()));
        }
        return Math.max(0L, duration);
    }

    long totalSpendableMs() {
        return isLayFlat() ? vaultMs : creditMs + vaultMs;
    }

    long rewardSpendableMs() {
        return totalSpendableMs();
    }

    boolean canAfford(long costMs) {
        return costMs <= 0L || totalSpendableMs() >= costMs;
    }

    boolean canAffordReward(long costMs) {
        return costMs <= 0L || rewardSpendableMs() >= costMs;
    }

    boolean spendTime(long costMs, String eventType, String title, String detail, long now, ZoneId zone) {
        if (costMs <= 0L) return true;
        syncResetDay(now, zone);
        if (totalSpendableMs() < costMs) return false;
        long fromCredit = isLayFlat() ? 0L : Math.min(creditMs, costMs);
        creditMs -= fromCredit;
        long rem = costMs - fromCredit;
        vaultMs = Math.max(0L, vaultMs - rem);
        String d = date(now, zone);
        Day stats = day(d);
        stats.spentMs += costMs;
        if ("REWARD".equals(eventType)) stats.rewardSpentMs += costMs;
        else if ("CONFIG".equals(eventType)) stats.configSpentMs += costMs;
        logEvent(d, now, eventType, title, detail + "\n可用时长扣除 " + timeLabel(fromCredit)
                + " · 储蓄扣除 " + timeLabel(rem), -costMs);
        return true;
    }


    boolean hasSwitchedModeToday(long now, ZoneId zone) {
        return date(now, zone).equals(modeSwitchDate);
    }

    boolean isFirstConfigModifyFree(String key) {
        return key != null && !key.isEmpty() && !freeConfigUsedKeys.contains(key);
    }

    void markFirstConfigModifyUsed(String key) {
        if (key != null && !key.isEmpty()) freeConfigUsedKeys.add(key);
    }

    boolean isRuleLockActive(long now) {
        return ruleLock.isActive(now);
    }

    boolean isRuleLocked(RuleLock.Item item, long now) {
        return ruleLock.isLocked(item, now);
    }

    boolean activateRuleLock(Collection<RuleLock.Item> items, int days, long now, ZoneId zone) {
        syncResetDay(now, zone);
        ruleLock.expireIfNeeded(now);
        if (!ruleLock.activate(items, days, now)) return false;
        applyRuleLockLinks(now, zone);
        logEvent(date(now, zone), now, "CONFIG", "开启锁定模式",
                "锁定 " + ruleLock.lockedCount(now) + " 项 · " + days + " 天", 0L);
        return true;
    }

    boolean activateRuleLock(Map<RuleLock.Item, Integer> itemDays, long now, ZoneId zone) {
        syncResetDay(now, zone);
        ruleLock.expireIfNeeded(now);
        if (!ruleLock.activate(itemDays, now)) return false;
        applyRuleLockLinks(now, zone);
        logEvent(date(now, zone), now, "CONFIG", "开启锁定模式",
                "锁定 " + ruleLock.lockedCount(now) + " 项 · 最长 " + ruleLock.totalDays + " 天", 0L);
        return true;
    }

    boolean strengthenRuleLock(Collection<RuleLock.Item> addItems, int extraDays, long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (evaluateRuleLock(now, zone) && !ruleLock.isActive(now)) return false;
        int previousCount = ruleLock.lockedCount(now);
        if (!ruleLock.strengthen(addItems, extraDays, now)) return false;
        applyRuleLockLinks(now, zone);
        logEvent(date(now, zone), now, "CONFIG", "加严锁定模式",
                "新增 " + (ruleLock.lockedCount(now) - previousCount) + " 项 · 延长 " + extraDays + " 天", 0L);
        return true;
    }

    boolean appendRuleLock(Map<RuleLock.Item, Integer> itemDays, long now, ZoneId zone) {
        syncResetDay(now, zone);
        evaluateRuleLock(now, zone);
        if (!ruleLock.isActive(now)) return false;
        int previousCount = ruleLock.lockedCount(now);
        if (!ruleLock.appendItems(itemDays, now)) return false;
        applyRuleLockLinks(now, zone);
        int added = Math.max(0, ruleLock.lockedCount(now) - previousCount);
        logEvent(date(now, zone), now, "CONFIG", "追加规则锁定",
                "新增 " + added + " 项 · 共 " + ruleLock.lockedCount(now) + " 项", 0L);
        return true;
    }

    boolean extendRuleLockItems(Map<RuleLock.Item, Integer> extraDaysByItem, long now, ZoneId zone) {
        syncResetDay(now, zone);
        evaluateRuleLock(now, zone);
        if (!ruleLock.isActive(now)) return false;
        if (!ruleLock.extendItems(extraDaysByItem, now)) return false;
        logEvent(date(now, zone), now, "CONFIG", "延长规则锁定",
                "调整 " + extraDaysByItem.size() + " 项锁定时长", 0L);
        return true;
    }

    RuleLock.CustomScheme saveRuleLockScheme(String id, String name, int defaultDays,
                                             Map<RuleLock.Item, Integer> itemDays) {
        String trimmedName = name == null ? "" : name.trim();
        if (trimmedName.isEmpty() || itemDays == null || itemDays.isEmpty()) return null;
        String schemeId = (id == null || id.trim().isEmpty())
                ? java.util.UUID.randomUUID().toString() : id.trim();
        RuleLock.CustomScheme scheme = new RuleLock.CustomScheme(schemeId, trimmedName, defaultDays, itemDays);
        if (scheme.itemDays().isEmpty()) return null;
        for (int i = 0; i < ruleLockSchemes.size(); i++) {
            if (ruleLockSchemes.get(i).id().equals(schemeId)) {
                ruleLockSchemes.set(i, scheme);
                return scheme;
            }
        }
        if (ruleLockSchemes.size() >= RuleLock.MAX_CUSTOM_SCHEMES) return null;
        ruleLockSchemes.add(scheme);
        return scheme;
    }

    boolean deleteRuleLockScheme(String id) {
        if (id == null || id.isEmpty()) return false;
        return ruleLockSchemes.removeIf(s -> id.equals(s.id()));
    }

    private void applyRuleLockLinks(long now, ZoneId zone) {
        if (isRuleLocked(RuleLock.Item.SETTINGS_GUARD, now)) guardSettingsDuringFocus = true;
        if (isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) {
            if (!bedtime) enableBedtime(now, zone);
            bedtimeSuspendedOn = "";
            sleepLockBypassEndMs = 0L;
        }
    }

    boolean evaluateRuleLock(long now, ZoneId zone) {
        int before = ruleLock.items().size();
        if (!ruleLock.expireIfNeeded(now)) return false;
        syncResetDay(now, zone);
        if (!ruleLock.isActive(now)) {
            logEvent(date(now, zone), now, "CONFIG", "锁定模式已到期解锁", "", 0L);
        } else {
            int remaining = ruleLock.lockedCount(now);
            int unlocked = Math.max(0, before - remaining);
            logEvent(date(now, zone), now, "CONFIG", "部分锁定规则已到期解锁",
                    unlocked + " 项已解锁，剩余 " + remaining + " 项", 0L);
        }
        return true;
    }

    boolean canRemoveLimitedRule(Rule existing, long now) {
        return existing == null || existing.category != Category.LIMITED
                || !isRuleLocked(RuleLock.Item.LIMITED_APPS, now);
    }

    boolean canConvertLimitedToLearning(Rule existing, boolean newIsLearning, long now) {
        return !newIsLearning || canRemoveLimitedRule(existing, now);
    }

    boolean canAddLearningRule(Rule existing, long now) {
        return existing != null || !isRuleLocked(RuleLock.Item.LEARNING_APPS, now);
    }

    boolean canAddToGlobalAllowlist(long now) {
        return !isRuleLocked(RuleLock.Item.GLOBAL_ALLOWLIST, now);
    }

    String resolveRulePackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        if (rules.containsKey(pkg)) return pkg;
        List<String> aliases = RUNTIME_HOST_ALIASES.get(pkg);
        if (aliases != null) {
            for (String alias : aliases) {
                if (rules.containsKey(alias)) return alias;
            }
        }
        return null;
    }

    Rule ruleFor(String pkg) {
        String rulePkg = resolveRulePackage(pkg);
        return rulePkg == null ? null : rules.get(rulePkg);
    }

    Map<String, String> trackedRulePackageMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String pkg : rules.keySet()) map.put(pkg, pkg);
        for (var entry : RUNTIME_HOST_ALIASES.entrySet()) {
            String hostPkg = entry.getKey();
            if (map.containsKey(hostPkg)) continue;
            for (String alias : entry.getValue()) {
                if (rules.containsKey(alias)) {
                    map.put(hostPkg, alias);
                    break;
                }
            }
        }
        return map;
    }

    boolean isLimitedPackage(String pkg) {
        Rule rule = ruleFor(pkg);
        return rule != null && rule.category == Category.LIMITED;
    }

    boolean isGlobalAllowlisted(String pkg) {
        if (pkg == null || pkg.isEmpty() || isLimitedPackage(pkg)) return false;
        if (globalAllowlist.contains(pkg)) return true;
        if (!rules.containsKey(pkg)) {
            List<String> aliases = RUNTIME_HOST_ALIASES.get(pkg);
            if (aliases != null) {
                for (String alias : aliases) {
                    if (!isLimitedPackage(alias) && globalAllowlist.contains(alias)) return true;
                }
            }
        }
        return false;
    }

    boolean setGlobalAllowlist(Collection<String> packages, long now) {
        Set<String> filtered = new LinkedHashSet<>();
        if (packages != null) {
            for (String pkg : packages) {
                if (pkg != null && !pkg.isBlank() && !isLimitedPackage(pkg)) filtered.add(pkg);
            }
        }
        if (!canAddToGlobalAllowlist(now) && !globalAllowlist.containsAll(filtered)) return false;
        globalAllowlist.clear();
        globalAllowlist.addAll(filtered);
        return true;
    }

    boolean canChangeDailyCap(int oldCap, int newCap, long now) {
        return newCap <= oldCap || !isRuleLocked(RuleLock.Item.DAILY_CAPS, now);
    }

    boolean canChangeStepConfig(int oldSteps, int oldReward, int newSteps, int newReward, long now) {
        return !isRuleLocked(RuleLock.Item.STEP_CONFIG, now) || (newSteps >= oldSteps && newReward <= oldReward);
    }

    boolean canModifyAbstinence(Abstinence existing, int newTargetMinutes, int newRewardMinutes,
                                String newCustomReward, Collection<String> newLinkedPackages, long now) {
        if (existing == null || !isRuleLocked(RuleLock.Item.ABSTINENCE, now)) return true;
        String prevGift = existing.customReward == null ? "" : existing.customReward;
        String nextGift = newCustomReward == null ? "" : newCustomReward.trim();
        boolean raisesReward = nextGift.isEmpty() && (!prevGift.isEmpty() || newRewardMinutes > existing.rewardMinutes);
        return newTargetMinutes >= existing.targetMinutes() && !raisesReward
                && newLinkedPackages != null && newLinkedPackages.containsAll(existing.linkedPackages);
    }

    boolean canDeleteAbstinence(long now) {
        return !isRuleLocked(RuleLock.Item.ABSTINENCE, now);
    }

    boolean canModifyOrDeleteAreaPoint(long now) {
        return !isRuleLocked(RuleLock.Item.AREA_POINTS, now);
    }

    boolean canDisableDeviceAdmin(long now) {
        return !isRuleLocked(RuleLock.Item.DEVICE_ADMIN, now);
    }

    boolean canOpenGuardSettings(RuleLock.Item item, boolean enabled, long now) {
        return !enabled || !isRuleLocked(item, now);
    }

    boolean setFloatingBall(boolean enabled, long now) {
        if (!enabled && isRuleLocked(RuleLock.Item.KEEP_ALIVE, now)) return false;
        floatingBall = enabled;
        return true;
    }

    boolean setPersistentNotification(boolean enabled, long now) {
        if (!enabled && isRuleLocked(RuleLock.Item.KEEP_ALIVE, now)) return false;
        persistentNotification = enabled;
        return true;
    }

    boolean setExcludeFromRecents(boolean enabled, long now) {
        if (!enabled && isRuleLocked(RuleLock.Item.KEEP_ALIVE, now)) return false;
        excludeFromRecents = enabled;
        return true;
    }

    boolean setGuardSettingsDuringFocus(boolean enabled, long now) {
        if (!enabled && isSettingsBypassBlocked(now)) return false;
        guardSettingsDuringFocus = enabled;
        return true;
    }

    boolean isSettingsBypassBlocked(long now) {
        return isRuleLocked(RuleLock.Item.SETTINGS_GUARD, now);
    }

    static int rateStrictness(RateMode mode) {
        if (mode == null) return -1;
        return switch (mode) {
            case RELAXED -> 0;
            case EASY -> 1;
            case MODERATE -> 2;
            case SCHOLAR -> 3;
            default -> -1;
        };
    }

    ModeSwitchCheck checkSwitchMode(RateMode target, long now, ZoneId zone) {
        if (target == null || target == rateMode) return ModeSwitchCheck.SAME_MODE;
        if (!target.isNormal()) return ModeSwitchCheck.INDULGENT_LOCKED;
        syncResetDay(now, zone);
        RateMode base = rateMode.isNormal() ? rateMode : previousMode;
        if (isRuleLocked(RuleLock.Item.RATE_MODE, now) && rateStrictness(target) < rateStrictness(base)) {
            return ModeSwitchCheck.RULE_LOCKED;
        }
        if (hasSwitchedModeToday(now, zone)) return ModeSwitchCheck.DAILY_LIMIT_REACHED;
        if (!isFirstConfigModifyFree("mode_switch") && !canAfford(MODE_SWITCH_COST_MINUTES * MINUTE)) {
            return ModeSwitchCheck.INSUFFICIENT_TIME;
        }
        return ModeSwitchCheck.OK;
    }

    ModeSwitchCheck switchMode(RateMode target, long now, ZoneId zone) {
        ModeSwitchCheck status = checkSwitchMode(target, now, zone);
        if (status != ModeSwitchCheck.OK) return status;
        String detail = rateMode.label + " → " + target.label;
        if (isFirstConfigModifyFree("mode_switch")) {
            markFirstConfigModifyUsed("mode_switch");
            logEvent(date(now, zone), now, "CONFIG", "首次免费切换时间获取模式", detail, 0L);
        } else if (!spendTime(MODE_SWITCH_COST_MINUTES * MINUTE, "CONFIG", "切换时间获取模式", detail, now, zone)) {
            return ModeSwitchCheck.INSUFFICIENT_TIME;
        }
        rateMode = target;
        previousMode = target;
        indulgentActiveDate = "";
        layFlatActiveDate = "";
        modeSwitchDate = date(now, zone);
        creditRemainder = 0;
        syncLegacyPercents();
        return ModeSwitchCheck.OK;
    }

    private boolean qualifiesForDisciplineStats(String logicDateStr) {
        if (logicDateStr == null || logicDateStr.isEmpty()) return false;
        LocalDate ld;
        try {
            ld = LocalDate.parse(logicDateStr);
        } catch (Exception e) {
            return false;
        }
        if (earlySleepFailedOn(ld)) return false;
        Day d = days.get(logicDateStr);
        if (d == null) return false;
        boolean hasPositive = (d.focusMs + d.offlineMs + d.learningMs >= 10 * MINUTE)
                || d.checkIns > 0
                || earlySleepChecked(ld)
                || d.wakeEarnedMs > 0
                || d.areaEarnedMs > 0
                || d.todoEarnedMs > 0
                || d.stepsEarnedMs > 0;
        return hasPositive;
    }

    void normalizeIndulgentProgress() {
        indulgentPasses = Math.max(0, Math.min(MAX_INDULGENT_CARDS, indulgentPasses));
        pendingIndulgentRewards = Math.max(0, Math.min(MAX_INDULGENT_CARDS - indulgentPasses, pendingIndulgentRewards));
        while (disciplinedProgress >= INDULGENT_UNLOCK_DAYS
                && indulgentPasses + pendingIndulgentRewards < MAX_INDULGENT_CARDS) {
            disciplinedProgress -= INDULGENT_UNLOCK_DAYS;
            pendingIndulgentRewards++;
        }
        if (indulgentPasses + pendingIndulgentRewards >= MAX_INDULGENT_CARDS) {
            disciplinedProgress = Math.min(disciplinedProgress, INDULGENT_UNLOCK_DAYS);
        }
    }

    private void recordDisciplineStatsDay(long now, ZoneId zone) {
        String d = date(now, zone);
        if (!disciplinedDays.contains(d) && qualifiesForDisciplineStats(d)) disciplinedDays.add(d);
    }

    boolean isFocusSettingsGuardEnabled() {
        return guardSettingsDuringFocus && !globalAllowlist.contains("com.android.settings");
    }

    boolean hasIndulgentLockProtection() {
        return isFocusSettingsGuardEnabled() && indulgentLockPermissions.getAsBoolean();
    }

    boolean hasPendingIndulgentReward() {
        return pendingIndulgentRewards > 0;
    }

    boolean canClaimIndulgentReward() {
        return pendingIndulgentRewards > 0 && indulgentPasses < MAX_INDULGENT_CARDS;
    }

    int indulgentTrackProgressDays() {
        return pendingIndulgentRewards > 0
                ? INDULGENT_UNLOCK_DAYS
                : Math.min(INDULGENT_UNLOCK_DAYS, Math.max(0, disciplinedProgress));
    }

    boolean claimPendingIndulgentReward(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (!canClaimIndulgentReward()) return false;
        pendingIndulgentRewards--;
        indulgentPasses++;
        normalizeIndulgentProgress();
        logEvent(date(now, zone), now, "HABIT", "领取放纵卡",
                "开启自律 " + INDULGENT_UNLOCK_DAYS + " 天成就宝箱 · 放纵卡 "
                        + indulgentPasses + "/" + MAX_INDULGENT_CARDS, 0L);
        return true;
    }

    boolean debugAdvanceDisciplinedProgress(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (indulgentPasses + pendingIndulgentRewards >= MAX_INDULGENT_CARDS
                && disciplinedProgress >= INDULGENT_UNLOCK_DAYS) {
            return false;
        }
        disciplinedProgress++;
        int before = pendingIndulgentRewards;
        normalizeIndulgentProgress();
        if (pendingIndulgentRewards > before) {
            logEvent(date(now, zone), now, "HABIT", "解锁放纵卡宝箱",
                    "累计自律满 " + INDULGENT_UNLOCK_DAYS + " 天 · 可开启宝箱领取放纵卡", 0L);
        }
        return true;
    }

    boolean canActivateIndulgent(long now, ZoneId zone) {
        syncResetDay(now, zone);
        return !isRuleLocked(RuleLock.Item.SPECIAL_MODES, now)
                && rateMode != RateMode.INDULGENT && indulgentPasses > 0;
    }

    boolean activateIndulgentMode(long now, ZoneId zone) {
        if (!canActivateIndulgent(now, zone)) return false;
        if (rateMode.isNormal()) previousMode = rateMode;
        else if (previousMode == null || !previousMode.isNormal()) previousMode = RateMode.MODERATE;
        rateMode = RateMode.INDULGENT;
        indulgentActiveDate = date(now, zone);
        layFlatActiveDate = "";
        indulgentPasses--;
        normalizeIndulgentProgress();
        creditRemainder = 0;
        syncLegacyPercents();
        logEvent(indulgentActiveDate, now, "CONFIG", "开启放纵模式",
                logicDate(now, zone).plusDays(1) + " 04:00 自动恢复为" + previousMode.label, 0L);
        return true;
    }

    boolean canExchangeLayFlatCard() {
        return indulgentPasses >= INDULGENT_CARDS_PER_LAY_FLAT && layFlatCards < MAX_LAY_FLAT_CARDS;
    }

    boolean exchangeLayFlatCard(long now, ZoneId zone) {
        if (!canExchangeLayFlatCard()) return false;
        syncResetDay(now, zone);
        indulgentPasses -= INDULGENT_CARDS_PER_LAY_FLAT;
        layFlatCards++;
        normalizeIndulgentProgress();
        String d = date(now, zone);
        logEvent(d, now, "CONFIG", "合成躺平卡",
                "消耗 " + INDULGENT_CARDS_PER_LAY_FLAT + " 张放纵卡合成 · 躺平卡 "
                        + layFlatCards + "/" + MAX_LAY_FLAT_CARDS, 0L);
        return true;
    }

    boolean canActivateLayFlat(long now, ZoneId zone) {
        syncResetDay(now, zone);
        return !isRuleLocked(RuleLock.Item.SPECIAL_MODES, now)
                && rateMode != RateMode.LAY_FLAT && layFlatCards > 0;
    }

    boolean activateLayFlatMode(long now, ZoneId zone) {
        if (!canActivateLayFlat(now, zone)) return false;
        if (rateMode.isNormal()) previousMode = rateMode;
        else if (previousMode == null || !previousMode.isNormal()) previousMode = RateMode.MODERATE;
        rateMode = RateMode.LAY_FLAT;
        layFlatActiveDate = date(now, zone);
        indulgentActiveDate = "";
        layFlatCards--;
        creditRemainder = 0;
        syncLegacyPercents();
        logEvent(layFlatActiveDate, now, "CONFIG", "开启躺平模式",
                "受限额度放开 · " + logicDate(now, zone).plusDays(1) + " 04:00 恢复为" + previousMode.label, 0L);
        return true;
    }

    boolean isLayFlat() {
        return rateMode == RateMode.LAY_FLAT;
    }

    boolean isLayFlatAuraVisible() {
        return isLayFlat() && layFlatAuraEffect;
    }

    long convertByMode(long effortMs) {
        if (effortMs <= 0L || rateMode == RateMode.LAY_FLAT) return 0L;
        return (effortMs * rateMode.rewardNum) / rateMode.rewardDen;
    }

    long effortConsumedForReward(long rewardMs) {
        if (rewardMs <= 0L) return 0L;
        return (rewardMs * rateMode.rewardDen + rateMode.rewardNum - 1L) / rateMode.rewardNum;
    }

    private boolean spendForShop(long costMs, String title, String detail, long now, ZoneId zone) {
        syncResetDay(now, zone);
        return spendTime(costMs, "REWARD", title, isLayFlat() ? "躺平模式 · 仅消耗储蓄时长 · " + detail : detail, now, zone);
    }

    int vaultCapacityMinutes() {
        int steps = Math.max(0, Math.min(MAX_VAULT_EXPANSION_COUNT, vaultExpansionCount));
        return Math.min(MAX_VAULT_MINUTES, INITIAL_VAULT_MINUTES + steps * VAULT_EXPANSION_STEP_MINUTES);
    }

    long vaultCapacityMs() {
        return vaultCapacityMinutes() * MINUTE;
    }

    boolean canExpandVault() {
        return vaultExpansionCount < MAX_VAULT_EXPANSION_COUNT;
    }

    boolean canBuyVaultExpandCard() {
        return vaultExpansionCount + vaultExpandCards < MAX_VAULT_EXPANSION_COUNT;
    }

    void addReward(String id, String title, int costMinutes) {
        addReward(id, title, "", costMinutes, 0, 0, true);
    }

    void addReward(String id, String title, String subtitle, int costMinutes,
                   int iconIndex, int colorIndex, boolean repeatable) {
        if (id == null || title == null) return;
        String trimmed = title.trim();
        if (trimmed.isEmpty()) return;
        rewards.put(id, new Reward(id, trimmed, subtitle, costMinutes, iconIndex, colorIndex, repeatable, 0, 0L));
        rewardsSeeded = true;
    }

    void updateReward(String id, String title, int costMinutes) {
        Reward existing = rewards.get(id);
        if (existing == null) return;
        updateReward(id, title, existing.subtitle, costMinutes, existing.iconIndex, existing.colorIndex, existing.repeatable);
    }

    void updateReward(String id, String title, String subtitle, int costMinutes,
                      int iconIndex, int colorIndex, boolean repeatable) {
        Reward r = rewards.get(id);
        if (r == null || title == null) return;
        String trimmed = title.trim();
        if (trimmed.isEmpty()) return;
        r.title = trimmed;
        r.subtitle = subtitle == null ? "" : subtitle.trim();
        r.costMinutes = Math.max(5, Math.min(480, costMinutes));
        r.iconIndex = Math.max(0, Math.min(ShopCatalog.WISH_ICON_LABELS.length - 1, iconIndex));
        r.colorIndex = Math.max(0, Math.min(ShopCatalog.wishStyles().size() - 1, colorIndex));
        r.repeatable = repeatable;
    }

    void removeReward(String id) {
        rewards.remove(id);
    }

    boolean redeemReward(String id, long now, ZoneId zone) {
        Reward r = rewards.get(id);
        if (r == null) return false;
        if (!r.repeatable && r.redeemedCount > 0) return false;
        syncResetDay(now, zone);
        long costMs = r.costMinutes * MINUTE;
        boolean ok = spendForShop(costMs, "兑换心愿 · " + r.title,
                "第 " + (r.redeemedCount + 1) + " 次兑换", now, zone);
        if (!ok) {
            return false;
        }
        r.redeemedCount++;
        r.lastRedeemedMs = now;
        wishVouchers.add(0, new WishVoucher(
                java.util.UUID.randomUUID().toString(),
                r.id, r.title, r.subtitle, r.costMinutes,
                r.iconIndex, r.colorIndex, now, false, 0L));
        trimUsedWishVouchers();
        return true;
    }

    private void trimUsedWishVouchers() {
        int usedCount = 0;
        for (int i = 0; i < wishVouchers.size(); i++) {
            if (wishVouchers.get(i).used) {
                usedCount++;
                if (usedCount > 200) {
                    wishVouchers.remove(i);
                    i--;
                }
            }
        }
    }

    boolean useWishVoucher(String voucherId, long now, ZoneId zone) {
        if (voucherId == null || voucherId.isEmpty()) return false;
        for (WishVoucher v : wishVouchers) {
            if (voucherId.equals(v.id)) {
                if (v.used) return false;
                v.used = true;
                v.usedMs = now;
                syncResetDay(now, zone);
                logEvent(date(now, zone), now, "REWARD", "核销心愿兑换券 · " + v.title,
                        "心愿已兑现（" + v.costMinutes + " 分钟）", 0L);
                return true;
            }
        }
        return false;
    }

    int unusedWishVoucherCount() {
        int count = 0;
        for (WishVoucher v : wishVouchers) {
            if (!v.used) count++;
        }
        return count;
    }

    boolean buyVaultExpandCard(long now, ZoneId zone) {
        if (!canBuyVaultExpandCard()) return false;
        long costMs = VAULT_EXPAND_CARD_COST_MINUTES * MINUTE;
        int afterCards = vaultExpandCards + 1;
        if (!spendForShop(costMs, "购买储蓄扩容卡",
                "可永久扩充 +15 分钟储蓄上限（背包 " + afterCards + " 张）", now, zone)) {
            return false;
        }
        vaultExpandCards++;
        return true;
    }

    boolean useVaultExpandCard(long now, ZoneId zone) {
        if (vaultExpandCards <= 0 || !canExpandVault()) return false;
        syncResetDay(now, zone);
        vaultExpandCards--;
        vaultExpansionCount++;
        logEvent(date(now, zone), now, "CONFIG", "使用储蓄扩容卡",
                "储蓄罐容量永久提升至 " + vaultCapacityMinutes() + " 分钟", 0L);
        return true;
    }

    InstallmentResult contributeIndulgentInstallment(int requestedMinutes, long now, ZoneId zone) {
        if (requestedMinutes <= 0) return InstallmentResult.INVALID;
        syncResetDay(now, zone);
        if (indulgentPasses >= MAX_INDULGENT_CARDS) return InstallmentResult.FULL_INVENTORY;
        int remaining = Math.max(0, INDULGENT_INSTALLMENT_TOTAL_MINUTES - indulgentPaidMinutes);
        int pay = remaining == 0 ? 0 : Math.min(requestedMinutes, remaining);
        if (pay <= 0) return InstallmentResult.INVALID;
        long costMs = pay * MINUTE;
        if (!spendForShop(costMs, "放纵卡分期投入",
                "累计进度 " + (indulgentPaidMinutes + pay) + "/" + INDULGENT_INSTALLMENT_TOTAL_MINUTES + " 分钟",
                now, zone)) {
            return InstallmentResult.INSUFFICIENT_TIME;
        }
        indulgentPaidMinutes += pay;
        if (indulgentPaidMinutes >= INDULGENT_INSTALLMENT_TOTAL_MINUTES) {
            indulgentPaidMinutes = 0;
            indulgentPasses++;
            normalizeIndulgentProgress();
            logEvent(date(now, zone), now, "HABIT", "获得放纵卡（分期满 20 小时）",
                    "放纵卡 " + indulgentPasses + "/" + MAX_INDULGENT_CARDS, 0L);
            return InstallmentResult.COMPLETED;
        }
        return InstallmentResult.PAID;
    }

    boolean isShopItemOwned(String id) {
        return "default".equals(id) || ShopCatalog.appTheme(id) != null || ownedShopItems.contains(id);
    }

    int shopItemPaidMinutes(String id) {
        if (id == null || id.isEmpty() || isShopItemOwned(id)) return 0;
        ShopCatalog.PermanentEntry entry = ShopCatalog.findPermanentItem(id);
        if (entry == null || entry.costMinutes() <= 1) return 0;
        Integer v = shopItemPaidMinutes.get(id);
        if (v == null || v <= 0) return 0;
        return Math.min(v, entry.costMinutes() - 1);
    }

    int shopItemRemainingMinutes(String id) {
        if (id == null || id.isEmpty() || isShopItemOwned(id)) return 0;
        ShopCatalog.PermanentEntry entry = ShopCatalog.findPermanentItem(id);
        if (entry == null) return 0;
        return Math.max(0, entry.costMinutes() - shopItemPaidMinutes(id));
    }

    InstallmentResult contributePermanentItemInstallment(String id, int requestedMinutes, long now, ZoneId zone) {
        syncResetDay(now, zone);
        ShopCatalog.PermanentEntry entry = ShopCatalog.findPermanentItem(id);
        if (entry == null || requestedMinutes <= 0 || !entry.supportsInstallment()) return InstallmentResult.INVALID;
        if (isShopItemOwned(id)) return InstallmentResult.FULL_INVENTORY;
        int paid = shopItemPaidMinutes(id);
        int remaining = Math.max(0, entry.costMinutes() - paid);
        int pay = remaining == 0 ? 0 : Math.min(requestedMinutes, remaining);
        if (pay <= 0) return InstallmentResult.INVALID;
        long costMs = pay * MINUTE;
        if (!spendForShop(costMs, "分期积攒 · " + entry.name(),
                "累计进度 " + (paid + pay) + "/" + entry.costMinutes() + " 分钟",
                now, zone)) {
            return InstallmentResult.INSUFFICIENT_TIME;
        }
        int nextPaid = paid + pay;
        if (nextPaid >= entry.costMinutes()) {
            shopItemPaidMinutes.remove(id);
            ownedShopItems.add(id);
            logEvent(date(now, zone), now, "REWARD", "分期集齐外观 · " + entry.name(),
                    "累计满 " + entry.costMinutes() + " 分钟 · 永久收藏", 0L);
            return InstallmentResult.COMPLETED;
        }
        shopItemPaidMinutes.put(id, nextPaid);
        return InstallmentResult.PAID;
    }

    boolean buyPermanentShopItem(String id, int costMinutes, String title, long now, ZoneId zone) {
        if (id == null || id.isEmpty() || costMinutes <= 0 || isShopItemOwned(id)) return false;
        var appTheme = ShopCatalog.appTheme(id);
        if (appTheme != null && costMinutes != appTheme.costMinutes()) return false;
        long costMs = costMinutes * MINUTE;
        if (!spendForShop(costMs, "兑换外观 · " + (title == null ? id : title), "永久收藏", now, zone)) {
            return false;
        }
        shopItemPaidMinutes.remove(id);
        ownedShopItems.add(id);
        return true;
    }

    boolean equipPiggySkin(String id) {
        if (!isShopItemOwned(id)) return false;
        equippedPiggySkin = ShopCatalog.piggySkin(id).id();
        return true;
    }

    boolean equipRedeemEffect(String id) {
        if (!isShopItemOwned(id)) return false;
        equippedRedeemEffect = ShopCatalog.redeemEffect(id).id();
        return true;
    }

    void setOrchardGardener(String id) {
        orchardGardener = GARDENER_PHOEBE.equals(id) || GARDENER_FISH.equals(id) || GARDENER_XIAOSI.equals(id)
                ? id : GARDENER_DORO;
    }

    int warehouseBadgeCount() {
        return Math.max(0, vaultExpandCards)
                + Math.max(0, indulgentPasses)
                + Math.max(0, layFlatCards)
                + Math.max(0, pendingIndulgentRewards)
                + unusedWishVoucherCount();
    }

    int learningRuleCount() {
        int count = 0;
        for (Rule r : rules.values()) if (r.category == Category.LEARNING) count++;
        return count;
    }

    void putRule(String pkg, Rule rule) {
        putRule(pkg, rule, System.currentTimeMillis());
    }

    boolean putRule(String pkg, Rule rule, long now) {
        if (pkg == null || rule == null) return false;
        Rule existing = rules.get(pkg);
        if (rule.category == Category.LEARNING
                && (!canConvertLimitedToLearning(existing, true, now) || !canAddLearningRule(existing, now))) return false;
        rules.put(pkg, rule);
        if (rule.category == Category.LIMITED) globalAllowlist.removeIf(this::isLimitedPackage);
        if (rule.category == Category.LEARNING) freeLearningSlotUsed = true;
        return true;
    }

    boolean removeRule(String pkg, long now) {
        return canRemoveLimitedRule(rules.get(pkg), now) && rules.remove(pkg) != null;
    }

    int batchRuleChangeCostMinutes(Collection<String> pkgs, boolean targetLearning) {
        if (pkgs == null || pkgs.isEmpty()) return 0;
        boolean freeUsed = freeLearningSlotUsed || learningRuleCount() > 0;
        int total = 0;
        for (String pkg : pkgs) {
            Rule existing = rules.get(pkg);
            if (targetLearning) {
                if (existing == null) {
                    total += !freeUsed ? 0 : 10;
                    freeUsed = true;
                } else if (existing.category == Category.LIMITED) {
                    total += removeRuleCostMinutes(existing);
                    freeUsed = true;
                }
            }
        }
        return total;
    }

    void addHabit(String id, Habit habit) {
        if (id == null || habit == null) return;
        habits.put(id, habit);
        freeHabitSlotUsed = true;
    }

    int rateChangeCostMinutes(int oldPercent, int newPercent) {
        if (oldPercent == newPercent) return 0;
        if (newPercent > oldPercent) {
            return 10 + Math.min(20, ((newPercent - oldPercent + 9) / 10) * 5);
        }
        return 10;
    }

    int stepConfigChangeCostMinutes(int oldSteps, int oldReward, int newSteps, int newReward) {
        if (oldSteps == newSteps && oldReward == newReward) return 0;
        return (newSteps < oldSteps || newReward > oldReward) ? 15 : 10;
    }

    int earlySleepConfigCostMinutes(boolean turningOffBedtime, int oldReward, int newReward, boolean clockChanged) {
        if (turningOffBedtime || clockChanged) return SLEEP_CONFIG_COST_MINUTES;
        if (newReward != oldReward) {
            return bedtime ? SLEEP_CONFIG_COST_MINUTES
                    : (newReward > oldReward ? Math.max(15, newReward) : 10);
        }
        return 0;
    }

    int ruleChangeCostMinutes(Rule existing, boolean newIsLearning) {
        if (!newIsLearning) return 0;
        if (existing == null) {
            return (!freeLearningSlotUsed && learningRuleCount() == 0) ? 0 : 10;
        }
        return removeRuleCostMinutes(existing);
    }

    int removeRuleCostMinutes(Rule existing) {
        return existing != null && existing.category == Category.LIMITED ? 45 : 0;
    }

    int habitChangeCostMinutes(Habit existing, int newReward) {
        if (existing == null) return (!freeHabitSlotUsed && habits.isEmpty()) ? 0 : 10;
        if (existing.rewardMinutes == newReward) return 0;
        return newReward > existing.rewardMinutes ? 15 : 10;
    }

    int dailyCapChangeCostMinutes(int oldCap, int newCap) {
        if (oldCap == newCap) return 0;
        return DAILY_CAP_CHANGE_COST_MINUTES;
    }

    boolean offlineRunning() {
        return offlineStartMs > 0L;
    }

    boolean offlinePaused() {
        return !offlineRunning() && offlineSessionPaused;
    }

    boolean offlineActive() {
        return offlineRunning() || offlinePaused();
    }

    long offlineElapsed(long now) {
        return offlineAccumulatedMs + (offlineStartMs > 0L ? Math.max(0L, now - offlineStartMs) : 0L);
    }

    void startOffline(long now) {
        startOffline(now, DisciplineCategory.UNCLASSIFIED);
    }

    void startOffline(long now, DisciplineCategory category) {
        if (!offlineActive()) {
            stopwatchCategory = category;
            offlineSessionStarted = now;
        }
        if (offlineStartMs == 0L) offlineStartMs = now;
        offlineSessionPaused = false;
    }

    void pauseOffline(long now) {
        pauseOffline(now, ZoneId.systemDefault());
    }

    void pauseOffline(long now, ZoneId zone) {
        guard.beforeSettlement.run();
        if (offlineStartMs > 0L) {
            offlineEligibleAccumulatedMs += eligibleDisciplineMs(offlineStartMs, now, zone);
            offlineAccumulatedMs += Math.max(0L, now - offlineStartMs);
            offlineStartMs = 0L;
            offlineSessionPaused = true;
        }
    }

    long stopOffline(long now, ZoneId zone) {
        guard.beforeSettlement.run();
        syncResetDay(now, zone);
        long elapsed = offlineElapsed(now);
        long eligible = offlineEligibleMs(now, zone);
        offlineStartMs = 0L;
        offlineSessionPaused = false;
        offlineAccumulatedMs = 0L;
        offlineEligibleAccumulatedMs = 0L;
        if (elapsed <= 0L) return 0L;
        String d = date(now, zone);
        Day stats = day(d);
        stats.offlineMs += elapsed;
        recordDisciplineCategory(stats, stopwatchCategory, elapsed);
        offlineUnredeemedMs += eligible;
        if (elapsed >= MINUTE) {
            totalDisciplineSessions++;
            logEvent(d, now, "OFFLINE", "完成自律正计时", "累计自律 " + (elapsed / MINUTE) + " 分钟", 0L);
        }
        recordDisciplineStatsDay(now, zone);
        return elapsed;
    }

    private long offlineEligibleMs(long now, ZoneId zone) {
        return offlineEligibleAccumulatedMs
                + (offlineRunning() ? eligibleDisciplineMs(offlineStartMs, now, zone) : 0L);
    }

    boolean canClaimOffline(long now) {
        return canClaimOffline(now, ZoneId.systemDefault());
    }

    boolean canClaimOffline(long now, ZoneId zone) {
        if (rateMode == RateMode.LAY_FLAT) return false;
        long total = offlineUnredeemedMs + offlineEligibleMs(now, zone);
        return total >= MIN_OFFLINE_CLAIM_MS && convertByMode(total) >= MINUTE;
    }

    long claimableOfflineMs(long now) {
        return claimableOfflineMs(now, ZoneId.systemDefault());
    }

    long claimableOfflineMs(long now, ZoneId zone) {
        return convertByMode(offlineUnredeemedMs + offlineEligibleMs(now, zone));
    }

    long claimOffline(long now, ZoneId zone) {
        guard.beforeSettlement.run();
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        long live = offlineElapsed(now);
        long eligible = offlineEligibleMs(now, zone);
        long totalRaw = offlineUnredeemedMs + eligible;
        if (totalRaw < MIN_OFFLINE_CLAIM_MS) return 0L;
        long rewardMs = convertByMode(totalRaw);
        long granted = (rewardMs / MINUTE) * MINUTE;
        if (granted <= 0L) return 0L;
        String d = date(now, zone);
        if (live > 0L) {
            Day stats = day(d);
            stats.offlineMs += live;
            recordDisciplineCategory(stats, stopwatchCategory, live);
            offlineUnredeemedMs += eligible;
            if (offlineStartMs > 0L) offlineStartMs = now;
            offlineAccumulatedMs = 0L;
            offlineEligibleAccumulatedMs = 0L;
        }
        long consumed = Math.min(offlineUnredeemedMs, effortConsumedForReward(granted));
        offlineUnredeemedMs = Math.max(0L, offlineUnredeemedMs - consumed);
        Day stats = day(d);
        stats.offlineEarnedMs += granted;
        grant(stats, granted, d, now, zone);
        logEvent(d, now, "OFFLINE", "兑换自律模式奖励",
                "结算自律 " + timeLabel(consumed), granted);
        recordDisciplineStatsDay(now, zone);
        return granted;
    }

    boolean isDisciplineLocked(long now) {
        return offlineRunning() || ((phaseEnd > now || paused()) && !inBreak);
    }

    Restriction restriction(String pkg, long now, ZoneId zone) {
        if (pkg == null || pkg.isEmpty()) return Restriction.NONE;
        Rule rule = ruleFor(pkg);
        boolean purpose = soberActive(now);
        if (!purpose && isGlobalAllowlisted(pkg)) return Restriction.NONE;
        if (isSleepLocked(now, zone)) return Restriction.BEDTIME;
        if (purpose) {
            if (!isSoberAllowed(pkg)) return Restriction.SOBER;
            if (linkedAbstinenceForPackage(pkg) != null) return Restriction.ABSTINENCE;
            boolean paidTarget = soberStarted > 0 && rule != null && rule.category == Category.LIMITED;
            return paidTarget && totalSpendableMs() <= 0L ? Restriction.BUDGET : Restriction.NONE;
        }
        if (linkedAbstinenceForPackage(pkg) != null) return Restriction.ABSTINENCE;
        if (rateMode == RateMode.LAY_FLAT) return Restriction.NONE;
        if (isDisciplineLocked(now)) {
            return (rule != null && rule.category == Category.LEARNING)
                    ? Restriction.NONE : Restriction.FOCUS;
        }
        if (rule == null || rule.category != Category.LIMITED) return Restriction.NONE;
        return creditMs <= 0L ? Restriction.BUDGET : Restriction.NONE;
    }

    long syncUsageTotal(String pkg, long reportedTotalMs, long now, ZoneId zone) {
        String rulePkg = resolveRulePackage(pkg);
        Rule rule = rulePkg == null ? null : rules.get(rulePkg);
        if (rule == null || reportedTotalMs <= 0L) return 0L;
        syncResetDay(now, zone);
        LocalDate logicToday = logicDate(now, zone);
        String d = logicToday.toString();
        long recorded = used(rulePkg, d);
        long delta = reportedTotalMs - recorded;
        if (delta < 5_000L) return 0L;
        long dayStart = logicDayStartMs(logicToday, zone);
        long start = Math.max(dayStart, now - delta);
        long actual = Math.max(0L, now - start);
        if (actual <= 0L) return 0L;
        addUsage(rulePkg, start, now, zone, false);
        return actual;
    }

    void addUsage(String pkg, long start, long end, ZoneId zone) {
        addUsage(pkg, start, end, zone, true);
    }

    private void addUsage(String pkg, long start, long end, ZoneId zone, boolean excludeSober) {
        String rulePkg = resolveRulePackage(pkg);
        Rule rule = rulePkg == null ? null : rules.get(rulePkg);
        if (rule == null || end <= start) return;
        long cursor = start;
        while (cursor < end) {
            syncResetDay(cursor, zone);
            LocalDate logicDay = logicDate(cursor, zone);
            String dayStr = logicDay.toString();
            long nextReset = logicDayStartMs(logicDay.plusDays(1), zone);
            long sliceEnd = Math.min(end, nextReset);
            long duration = excludeSober ? usageOutsideSober(cursor, sliceEnd, soberWindows) : sliceEnd - cursor;
            Day stats = day(dayStr);
            long previous = stats.usage.getOrDefault(rulePkg, 0L);
            long purposeMs = soberStarted > 0
                    ? Math.max(0L, Math.min(sliceEnd, soberUntil) - Math.max(cursor, soberStarted)) : 0L;
            if (purposeMs > 0 && !isSoberAllowed(pkg)) duration -= Math.min(duration, purposeMs);
            if (rule.category == Category.LEARNING) {
                if (isSoberAllowed(pkg)) duration -= Math.min(duration, purposeMs);
                stats.learningMs += duration;
                pendingLearningMs += rewardByMode(duration);
                if (duration > 0 && !isLayFlat()) learningByMode.merge(rateMode.name(), duration, Long::sum);
                if (stats.learningMs >= 10 * MINUTE) recordDisciplineStatsDay(sliceEnd - 1, zone);
            } else {
                long purposeCharge = isSoberAllowed(pkg) ? Math.min(duration, purposeMs) : 0L;
                long charge = isGlobalAllowlisted(pkg) || isLayFlat() ? 0L : duration - purposeCharge;
                long normalDebit = Math.min(charge, creditMs);
                creditMs -= normalDebit;
                long purposeDebit = Math.min(purposeCharge, totalSpendableMs());
                long fromCredit = isLayFlat() ? 0L : Math.min(creditMs, purposeDebit);
                creditMs -= fromCredit;
                vaultMs -= purposeDebit - fromCredit;
                stats.spentMs += normalDebit + purposeDebit;
                long chargeMs = normalDebit + purposeDebit;
                if (chargeMs > 0) {
                    String title = "使用受限应用 · " + rule.label();
                    int last = stats.events.size() - 1;
                    if (last >= 0) {
                        Event prior = stats.events.get(last);
                        if ("USAGE".equals(prior.type()) && prior.title().equals(title)
                                && sliceEnd >= prior.timeMs() && cursor <= prior.timeMs() + MINUTE) {
                            stats.events.remove(last);
                            chargeMs -= prior.deltaMs();
                        }
                    }
                    logEvent(dayStr, sliceEnd, "USAGE", title, "本段累计消耗 " + timeLabel(chargeMs), -chargeMs);
                }
                duration -= charge - normalDebit + purposeCharge - purposeDebit;
                stats.limitedMs += duration;
            }
            if (duration > 0) stats.usage.put(rulePkg, previous + duration);
            cursor = sliceEnd;
        }
    }

    private long rewardByMode(long duration) {
        if (rateMode == RateMode.LAY_FLAT || duration <= 0L) return 0L;
        long numerator = duration * rateMode.rewardNum + creditRemainder;
        creditRemainder = (int) (numerator % rateMode.rewardDen);
        return numerator / rateMode.rewardDen;
    }

    long claimableLearningMs() {
        return isLayFlat() ? 0L : pendingLearningMs / MINUTE * MINUTE;
    }

    long claimLearning(long now, ZoneId zone) {
        syncResetDay(now, zone);
        long granted = claimableLearningMs();
        if (granted <= 0L) return 0L;
        StringBuilder calculation = new StringBuilder();
        double accounted = 0;
        for (var entry : learningByMode.entrySet()) {
            RateMode mode = RateMode.fromName(entry.getKey());
            long elapsed = entry.getValue();
            accounted += (double) elapsed * mode.rewardNum / mode.rewardDen;
            calculation.append(mode.label).append(" · ").append(mode.ratioText).append(" · 学习 ")
                    .append(timeLabel(elapsed)).append("\n");
        }
        long carried = pendingLearningMs - Math.round(accounted);
        if (carried > 1) calculation.append("此前待兑换 ").append(timeLabel(carried)).append("\n");
        learningByMode.clear();
        pendingLearningMs -= granted;
        String date = date(now, zone);
        Day stats = day(date);
        stats.learningEarnedMs += granted;
        grant(stats, granted, date, now, zone);
        logEvent(date, now, "LEARNING", "兑换正向学习时长", calculation + "整分钟到账，剩余待兑换 " + timeLabel(pendingLearningMs), granted);
        return granted;
    }

    private void grant(Day day, long value, String date, long now, ZoneId zone) {
        creditMs += value;
        day.earnedMs += value;
        if (value <= 0L || day.indulgentEligibleEarnedMs >= INDULGENT_DAILY_GOAL_MS
                || !rateMode.isNormal() || !hasIndulgentLockProtection()) return;

        // Keep earned credit and any previously unlocked chest. Only stop new progress for this day.
        if (guard.interrupted(logicDayStartMs(LocalDate.parse(date), zone), now)) return;
        day.indulgentEligibleEarnedMs += Math.min(value, INDULGENT_DAILY_GOAL_MS - day.indulgentEligibleEarnedMs);
        if (day.indulgentEligibleEarnedMs == INDULGENT_DAILY_GOAL_MS) {
            disciplinedProgress++;
            int beforePending = pendingIndulgentRewards;
            normalizeIndulgentProgress();
            if (pendingIndulgentRewards > beforePending) {
                logEvent(date, now, "HABIT", "解锁放纵卡宝箱",
                        "累计达标 " + INDULGENT_UNLOCK_DAYS + " 天 · 可开启宝箱领取放纵卡", 0L);
            }
        }
    }

    long vaultRemainingCapacityMs() {
        return Math.max(0L, vaultCapacityMs() - vaultMs);
    }

    boolean isVaultFull() {
        return vaultMs >= vaultCapacityMs();
    }

    long depositToVault(long requestedMs, long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        long cap = vaultRemainingCapacityMs();
        long moved = Math.max(0L, Math.min(requestedMs, Math.min(creditMs, cap)));
        if (moved <= 0L) return 0L;
        creditMs -= moved;
        vaultMs += moved;
        logEvent(date(now, zone), now, "VAULT", "存入时间储蓄罐",
                "已存 " + (vaultMs / MINUTE) + " / " + vaultCapacityMinutes() + " 分钟", -moved);
        return moved;
    }

    long withdrawFromVault(long requestedMs, long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        if (isRuleLocked(RuleLock.Item.VAULT_WITHDRAW, now)) return 0L;
        long moved = Math.max(0L, Math.min(requestedMs, vaultMs));
        if (moved <= 0L) return 0L;
        vaultMs -= moved;
        creditMs += moved;
        logEvent(date(now, zone), now, "VAULT", "从储蓄罐提取时长", "充入今日可用时长", moved);
        return moved;
    }

    boolean habitMature(Habit habit, long now) {
        return habit != null && (habit.createdMs <= 0L || now - habit.createdMs >= HABIT_MATURE_MS);
    }

    long habitWaitRemainingMs(Habit habit, long now) {
        if (habit == null || habitMature(habit, now)) return 0L;
        return Math.max(0L, HABIT_MATURE_MS - (now - habit.createdMs));
    }

    long remainingHabitCapMs(LocalDate today) {
        Day d = days.get(today.toString());
        long earned = d == null ? 0L : d.habitEarnedMs;
        return Math.max(0L, Math.max(0, habitDailyCapMinutes) * MINUTE - earned);
    }

    CheckInResult checkInWithResult(String id, long now, ZoneId zone) {
        Habit habit = habits.get(id);
        if (habit == null) return CheckInResult.NOT_FOUND;
        syncResetDay(now, zone);
        LocalDate today = logicDate(now, zone);
        String date = today.toString();
        if (habit.checkIns.contains(date)) return CheckInResult.ALREADY_DONE;
        if (!habitMature(habit, now)) return CheckInResult.COOLING_DOWN;
        habit.checkIns.add(date);
        Day day = day(date);
        day.checkIns++;
        long capLeft = remainingHabitCapMs(today);
        long raw = Math.max(0, habit.rewardMinutes) * MINUTE;
        long reward = rateMode == RateMode.LAY_FLAT ? 0L : Math.min(raw, capLeft);
        day.habitEarnedMs += reward;
        if (reward > 0L) grant(day, reward, date, now, zone);
        String detail = "连续 " + habit.streak(today) + " 天" + (reward < raw ? " · 今日习惯已达上限" : "");
        logEvent(date, now, "HABIT", "习惯打卡 · " + habit.name, detail, reward);
        recordDisciplineStatsDay(now, zone);
        return reward < raw ? CheckInResult.OK_CAPPED : CheckInResult.OK;
    }

    boolean checkIn(String id, long now, ZoneId zone) {
        CheckInResult res = checkInWithResult(id, now, zone);
        return res == CheckInResult.OK || res == CheckInResult.OK_CAPPED;
    }

    static int sleepDurationMinutes(int startMinute, int endMinute) {
        int s = Math.floorMod(startMinute, 24 * 60);
        int e = Math.floorMod(endMinute, 24 * 60);
        int diff = Math.floorMod(e - s, 24 * 60);
        return diff == 0 ? 24 * 60 : diff;
    }

    static boolean isValidSleepStart(int minute) {
        return minute >= SLEEP_START_MIN_MINUTE && minute <= SLEEP_START_MAX_MINUTE;
    }

    static boolean isValidSleepEnd(int minute) {
        return minute >= SLEEP_END_MIN_MINUTE && minute <= SLEEP_END_MAX_MINUTE;
    }

    enum SleepScheduleIssue { NONE, INVALID, START_OUT_OF_RANGE, END_OUT_OF_RANGE, TOO_SHORT, TOO_LONG, NOT_AFTER_NOW }

    static boolean inSleepWindow(int start, int end, int minuteOfDay) {
        int m = Math.floorMod(minuteOfDay, 24 * 60);
        int s = Math.floorMod(start, 24 * 60);
        int e = Math.floorMod(end, 24 * 60);
        return s < e ? m >= s && m < e : m >= s || m < e;
    }

    static int[] normalizeSleepSchedule(int start, int end) {
        int s = clampSleepStart(start);
        int e = clampSleepEnd(end);
        int dur = sleepDurationMinutes(s, e);
        if (dur < MIN_SLEEP_DURATION_MINUTES) {
            e = clampSleepEnd((s + MIN_SLEEP_DURATION_MINUTES) % (24 * 60));
        } else if (dur > MAX_SLEEP_DURATION_MINUTES) {
            e = clampSleepEnd((s + MAX_SLEEP_DURATION_MINUTES) % (24 * 60));
        }
        return new int[]{s, e};
    }

    static int clampDailyCap(int value, int max) {
        return Math.max(MIN_DAILY_CAP_MINUTES, Math.min(max, value));
    }

    static int normalizeStepsPerReward(int steps) {
        return steps == 1000 ? 1000 : 2000;
    }

    static int normalizeStepRewardMinutes(int mins) {
        return mins == 10 ? 10 : 5;
    }

    int setEarlySleepRewardMinutes(int minutes) {
        earlySleepRewardMinutes = Math.max(MIN_EARLY_SLEEP_REWARD_MINUTES,
                Math.min(MAX_EARLY_SLEEP_REWARD_MINUTES, minutes));
        return earlySleepRewardMinutes;
    }

    int pendingEarlySleepRewardMinutes() {
        int raw = earlySleepPendingRewardMinutes > 0 ? earlySleepPendingRewardMinutes : earlySleepRewardMinutes;
        return Math.max(MIN_EARLY_SLEEP_REWARD_MINUTES, Math.min(MAX_EARLY_SLEEP_REWARD_MINUTES, raw));
    }

    static SleepScheduleIssue sleepScheduleIssue(int start, int end) {
        if (start < 0 || start >= 24 * 60 || end < 0 || end >= 24 * 60 || start == end) {
            return SleepScheduleIssue.INVALID;
        }
        if (!isValidSleepStart(start)) return SleepScheduleIssue.START_OUT_OF_RANGE;
        if (!isValidSleepEnd(end)) return SleepScheduleIssue.END_OUT_OF_RANGE;
        int duration = sleepDurationMinutes(start, end);
        if (duration < MIN_SLEEP_DURATION_MINUTES) return SleepScheduleIssue.TOO_SHORT;
        if (duration > MAX_SLEEP_DURATION_MINUTES) return SleepScheduleIssue.TOO_LONG;
        return SleepScheduleIssue.NONE;
    }

    /** Paid delay must still obey 20:00-23:30 / 05:00-08:30 / 6-10h rules. */
    static SleepScheduleIssue sleepDelayIssue(int start, int end) {
        return sleepScheduleIssue(start, end);
    }

    /** Paid delay during an active lock must be within rules and strictly after current local minute. */
    static SleepScheduleIssue sleepDelayIssue(int start, int end, long now, ZoneId zone) {
        SleepScheduleIssue issue = sleepScheduleIssue(start, end);
        if (issue != SleepScheduleIssue.NONE) return issue;
        ZonedDateTime zdt = Instant.ofEpochMilli(now).atZone(zone);
        int curMin = zdt.getHour() * 60 + zdt.getMinute();
        if (inSleepWindow(start, end, curMin)) return SleepScheduleIssue.NOT_AFTER_NOW;
        return SleepScheduleIssue.NONE;
    }

    static boolean isValidSleepDuration(int startMinute, int endMinute) {
        return sleepScheduleIssue(startMinute, endMinute) == SleepScheduleIssue.NONE;
    }

    static boolean isValidSleepSchedule(int startMinute, int endMinute) {
        return isValidSleepDuration(startMinute, endMinute);
    }

    static boolean isSleepStartAfterLatest(int minute) {
        int m = Math.floorMod(minute, 24 * 60);
        return m > SLEEP_START_MAX_MINUTE || m < 12 * 60;
    }

    static int rollbackLateSleepStart(int minute) {
        int m = Math.floorMod(minute, 24 * 60);
        return isSleepStartAfterLatest(m) ? SLEEP_START_MAX_MINUTE : m;
    }

    static int clampSleepStart(int minute) {
        int m = rollbackLateSleepStart(minute);
        return Math.max(SLEEP_START_MIN_MINUTE, Math.min(SLEEP_START_MAX_MINUTE, m));
    }

    static int clampSleepEnd(int minute) {
        return Math.max(SLEEP_END_MIN_MINUTE, Math.min(SLEEP_END_MAX_MINUTE, minute));
    }

    boolean earlySleepChecked(LocalDate date) {
        return earlySleepDays.contains(date.toString());
    }

    boolean earlySleepFailedOn(LocalDate date) {
        return earlySleepFailed.contains(date.toString());
    }

    boolean isEarlySleepClaimWindow(long now, ZoneId zone) {
        if (!bedtime || sleepStart == sleepEnd) return false;
        LocalTime clock = Instant.ofEpochMilli(now).atZone(zone).toLocalTime();
        int minute = clock.getHour() * 60 + clock.getMinute();
        int beforeStart = (sleepStart - minute + 1440) % 1440;
        int afterEnd = (minute - sleepEnd + 1440) % 1440;
        return beforeStart <= EARLY_SLEEP_PRE_WINDOW_MIN || afterEnd <= EARLY_SLEEP_POST_WINDOW_MIN;
    }

    boolean markEarlySleepFailed(long now, ZoneId zone) {
        String date = date(now, zone);
        if (earlySleepDays.contains(date)) return false;
        if (earlySleepFailed.add(date)) {
            logEvent(date, now, "SLEEP", "早睡挑战未达标", "睡眠时段打开了受限应用", 0L);
            return true;
        }
        return false;
    }

    int earlySleepStreak(LocalDate today) {
        LocalDate day = earlySleepChecked(today) ? today : today.minusDays(1);
        int count = 0;
        while (earlySleepChecked(day)) {
            count++;
            day = day.minusDays(1);
        }
        return count;
    }

    boolean claimEarlySleep(long now, ZoneId zone) {
        if (rateMode == RateMode.LAY_FLAT || !isEarlySleepClaimWindow(now, zone)) return false;
        syncResetDay(now, zone);
        String date = date(now, zone);
        if (earlySleepFailed.contains(date) || !earlySleepDays.add(date)) return false;
        long reward = Math.max(0, earlySleepRewardMinutes) * MINUTE;
        Day day = day(date);
        grant(day, reward, date, now, zone);
        String target = String.format(Locale.ROOT, "%02d:%02d", sleepStart / 60, sleepStart % 60);
        logEvent(date, now, "SLEEP", "早睡挑战打卡", "目标入睡 " + target, reward);
        recordDisciplineStatsDay(now, zone);
        return true;
    }

    long currentSleepWindowEndMs(long now, ZoneId zone) {
        if (!bedtime || sleepStart == sleepEnd || !bedtimeAt(now, zone)) return 0L;
        ZonedDateTime zdt = Instant.ofEpochMilli(now).atZone(zone);
        LocalDate curDate = zdt.toLocalDate();
        int minute = zdt.getHour() * 60 + zdt.getMinute();
        LocalTime endClock = LocalTime.ofSecondOfDay(Math.max(0, Math.min(1439, sleepEnd)) * 60L);
        LocalDate endDate = (sleepStart > sleepEnd && minute >= sleepStart) ? curDate.plusDays(1) : curDate;
        return endDate.atTime(endClock).atZone(zone).toInstant().toEpochMilli();
    }

    boolean isSleepLocked(long now, ZoneId zone) {
        if (!bedtimeAt(now, zone)) return false;
        long winEnd = currentSleepWindowEndMs(now, zone);
        return winEnd > 0L && winEnd != sleepLockBypassEndMs;
    }

    long computeNextSleepEndMs(long afterMs, ZoneId zone) {
        if (sleepStart == sleepEnd) return afterMs + 24L * 60 * MINUTE;
        LocalDate base = Instant.ofEpochMilli(afterMs).atZone(zone).toLocalDate();
        LocalTime startClock = LocalTime.ofSecondOfDay(Math.max(0, Math.min(1439, sleepStart)) * 60L);
        LocalTime endClock = LocalTime.ofSecondOfDay(Math.max(0, Math.min(1439, sleepEnd)) * 60L);
        for (int offset = -1; offset <= 3; offset++) {
            LocalDate startDate = base.plusDays(offset);
            long cycleStart = startDate.atTime(startClock).atZone(zone).toInstant().toEpochMilli();
            if (cycleStart < afterMs) continue;
            LocalDate endDate = sleepStart < sleepEnd ? startDate : startDate.plusDays(1);
            return endDate.atTime(endClock).atZone(zone).toInstant().toEpochMilli();
        }
        return afterMs + 24L * 60 * MINUTE;
    }

    void enableBedtime(long now, ZoneId zone) {
        if (!bedtime) checkpointDisciplineReward(now, zone);
        bedtime = true;
        bedtimeSuspendedOn = "";
        sleepLockBypassEndMs = 0L;
        sleepTargetEndMs = computeNextSleepEndMs(now, zone);
    }

    boolean sleepGuardInterrupted(long end, ZoneId zone) {
        LocalDate night = Instant.ofEpochMilli(end).atZone(zone).toLocalDate();
        if (sleepStart > sleepEnd) night = night.minusDays(1);
        return guard.interrupted(sleepBoundary(night, sleepStart, zone), end);
    }

    boolean evaluateEarlySleep(long now, ZoneId zone) {
        String curLogicDate = date(now, zone);
        if (earlySleepPendingClaimDate != null && !earlySleepPendingClaimDate.isEmpty()
                && curLogicDate.compareTo(earlySleepPendingClaimDate) > 0) {
            earlySleepPendingClaimDate = "";
            earlySleepPendingRewardMinutes = 0;
        }
        if (!bedtime || sleepStart == sleepEnd) {
            if (sleepTargetEndMs != 0L) {
                sleepTargetEndMs = 0L;
                return true;
            }
            return false;
        }
        if (sleepTargetEndMs <= 0L) {
            sleepTargetEndMs = computeNextSleepEndMs(now, zone);
            return true;
        }
        if (now < sleepTargetEndMs) return false;

        guard.beforeSettlement.run();
        long completedEnd = sleepTargetEndMs;
        sleepTargetEndMs = computeNextSleepEndMs(now, zone);
        String targetDate = date(completedEnd, zone);
        if (earlySleepFailed.contains(targetDate) || earlySleepDays.contains(targetDate)) return true;

        if (sleepGuardInterrupted(completedEnd, zone)) {
            earlySleepFailed.add(targetDate);
            logEvent(targetDate, completedEnd, "SLEEP", "早睡守护中断", "严格模式下确认无障碍关闭，本次不发放奖励", 0L);
            return true;
        }

        if (targetDate.equals(curLogicDate)) {
            earlySleepPendingClaimDate = targetDate;
            earlySleepPendingRewardMinutes = Math.max(MIN_EARLY_SLEEP_REWARD_MINUTES,
                    Math.min(MAX_EARLY_SLEEP_REWARD_MINUTES, earlySleepRewardMinutes));
            earlySleepWakeDates.add(EarlyWakeChallenge.date(completedEnd, zone).toString());
            logEvent(curLogicDate, now, "SLEEP", "完成夜间锁机 · 待领取奖励", "请主动领取早睡奖励", 0L);
        }
        return true;
    }

    boolean hasPendingEarlySleepReward(long now, ZoneId zone) {
        evaluateEarlySleep(now, zone);
        String d = date(now, zone);
        return earlySleepPendingClaimDate != null
                && earlySleepPendingClaimDate.equals(d)
                && !earlySleepFailed.contains(d)
                && !earlySleepDays.contains(d);
    }

    long claimPendingEarlySleep(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        if (!hasPendingEarlySleepReward(now, zone)) return 0L;
        String d = date(now, zone);
        long reward = pendingEarlySleepRewardMinutes() * MINUTE;
        earlySleepPendingClaimDate = "";
        earlySleepPendingRewardMinutes = 0;
        earlySleepDays.add(d);
        Day day = day(d);
        if (reward > 0L) grant(day, reward, d, now, zone);
        logEvent(d, now, "SLEEP", "领取早睡挑战奖励", "完成夜间锁机后主动领取", reward);
        recordDisciplineStatsDay(now, zone);
        return reward;
    }

    boolean bedtimeSuspended(String logicDate) {
        return !bedtimeSuspendedOn.isEmpty() && bedtimeSuspendedOn.equals(logicDate);
    }

    boolean suspendBedtimeForToday(long now, ZoneId zone) {
        if (isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) return false;
        syncResetDay(now, zone);
        if (!bedtime || !isLayFlat()) return false;
        failEarlySleepByConfigChange(now, zone, "躺平模式 · 暂停睡眠锁定", false);
        bedtimeSuspendedOn = date(now, zone);
        return true;
    }

    boolean exitActiveSleepLock(long now, ZoneId zone) {
        if (isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) return false;
        if (!isSleepLocked(now, zone)) return false;
        long winEnd = currentSleepWindowEndMs(now, zone);
        if (isLayFlat()) return suspendBedtimeForToday(now, zone);
        if (!spendTime(SLEEP_CONFIG_COST_MINUTES * MINUTE, "CONFIG",
                "主动退出早睡锁机", "消耗 35 分钟提前退出，本轮不可领奖", now, zone)) {
            return false;
        }
        sleepLockBypassEndMs = winEnd;
        String curDate = date(now, zone);
        String wakeDate = winEnd > 0L ? date(winEnd, zone) : curDate;
        if (!earlySleepDays.contains(curDate) && earlySleepFailed.add(curDate)) {
            logEvent(curDate, now, "SLEEP", "早睡挑战失败", "主动退出早睡锁机", 0L);
        }
        if (!earlySleepDays.contains(wakeDate)) earlySleepFailed.add(wakeDate);
        if (curDate.equals(earlySleepPendingClaimDate) || wakeDate.equals(earlySleepPendingClaimDate)) {
            earlySleepPendingClaimDate = "";
            earlySleepPendingRewardMinutes = 0;
        }
        sleepTargetEndMs = computeNextSleepEndMs(Math.max(now, winEnd) + MINUTE, zone);
        return true;
    }

    boolean delayActiveSleepLock(int newSleepStart, int newSleepEnd, long now, ZoneId zone) {
        if (isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) return false;
        if (sleepDelayIssue(newSleepStart, newSleepEnd, now, zone) != SleepScheduleIssue.NONE) return false;
        long prevWinEnd = currentSleepWindowEndMs(now, zone);
        long prevTarget = sleepTargetEndMs;
        if (!spendTime(SLEEP_CONFIG_COST_MINUTES * MINUTE, "CONFIG",
                "修改延后早睡时间", "消耗 35 分钟延后睡眠时段，本轮不可领奖", now, zone)) {
            return false;
        }
        changeSleepSchedule(newSleepStart, newSleepEnd, now, zone);
        String curDate = date(now, zone);
        String wakeDate = prevWinEnd > 0L ? date(prevWinEnd, zone)
                : (prevTarget > 0L ? date(prevTarget, zone) : curDate);
        if (!earlySleepDays.contains(curDate) && earlySleepFailed.add(curDate)) {
            logEvent(curDate, now, "SLEEP", "早睡挑战失败", "修改延后早睡时间", 0L);
        }
        if (!earlySleepDays.contains(wakeDate)) earlySleepFailed.add(wakeDate);
        earlySleepPendingClaimDate = "";
        earlySleepPendingRewardMinutes = 0;
        long afterBase = Math.max(now, Math.max(prevWinEnd, prevTarget) + MINUTE);
        sleepTargetEndMs = computeNextSleepEndMs(afterBase, zone);
        return true;
    }

    boolean failEarlySleepByConfigChange(long now, ZoneId zone, String reason, boolean disableBedtime) {
        if (isRuleLocked(RuleLock.Item.EARLY_SLEEP, now)) return false;
        String date = date(now, zone);
        long prevTarget = sleepTargetEndMs;
        long activeWinEnd = currentSleepWindowEndMs(now, zone);
        boolean newlyFailed = false;
        if (!earlySleepDays.contains(date) && earlySleepFailed.add(date)) {
            logEvent(date, now, "SLEEP", "早睡挑战失败", reason, 0L);
            newlyFailed = true;
        }
        if (activeWinEnd > 0L) {
            String winWakeDate = date(activeWinEnd, zone);
            if (!earlySleepDays.contains(winWakeDate)) earlySleepFailed.add(winWakeDate);
            if (winWakeDate.equals(earlySleepPendingClaimDate)) {
                earlySleepPendingClaimDate = "";
                earlySleepPendingRewardMinutes = 0;
            }
        }
        if (prevTarget > 0L) {
            String prevWakeDate = date(prevTarget, zone);
            if (!earlySleepDays.contains(prevWakeDate)) earlySleepFailed.add(prevWakeDate);
            if (prevWakeDate.equals(earlySleepPendingClaimDate)) {
                earlySleepPendingClaimDate = "";
                earlySleepPendingRewardMinutes = 0;
            }
        }
        if (date.equals(earlySleepPendingClaimDate)) {
            earlySleepPendingClaimDate = "";
            earlySleepPendingRewardMinutes = 0;
        }
        if (disableBedtime) {
            if (bedtime) checkpointDisciplineReward(now, zone);
            bedtime = false;
            sleepTargetEndMs = 0L;
            sleepLockBypassEndMs = 0L;
        } else if (bedtime) {
            sleepTargetEndMs = computeNextSleepEndMs(Math.max(now, prevTarget + MINUTE), zone);
        }
        return newlyFailed;
    }

    long abstinenceElapsedMs(Abstinence a, long now) {
        return a == null || a.startedMs <= 0L ? 0L : Math.max(0L, now - a.startedMs);
    }

    long abstinenceTargetMs(Abstinence a) {
        return a == null ? 24L * 60 * MINUTE : a.targetMinutes() * MINUTE;
    }

    boolean abstinenceReached(Abstinence a, long now) {
        return a != null && abstinenceElapsedMs(a, now) >= abstinenceTargetMs(a);
    }

    long abstinenceGuardRemainingMs(Abstinence a, long now) {
        if (a == null || a.rewardGuardUntilMs <= now) return 0L;
        return a.rewardGuardUntilMs - now;
    }

    boolean canClaimAbstinence(Abstinence a, long now) {
        return abstinenceReached(a, now) && !a.rewardClaimed && abstinenceGuardRemainingMs(a, now) <= 0L;
    }

    static boolean isKnownTreeSpecies(String species) {
        if (species == null) return false;
        for (String id : TREE_SPECIES_IDS) {
            if (id.equals(species)) return true;
        }
        return false;
    }

    static String defaultTreeSpeciesForHours(int targetHours) {
        return targetHours <= 24 ? "lemon" : "apple";
    }

    static String normalizeTreeSpecies(String species, int targetHours) {
        return isKnownTreeSpecies(species) ? species : defaultTreeSpeciesForHours(targetHours);
    }

    boolean canAddAbstinence() {
        return abstinences.size() < MAX_ACTIVE_ABSTINENCES;
    }

    float abstinenceStageProgress(Abstinence a, long now) {
        if (a == null) return 0f;
        long stageStart = a.stageStartedMs > 0L ? Math.max(a.startedMs, a.stageStartedMs) : a.startedMs;
        long targetEnd = a.startedMs + abstinenceTargetMs(a);
        if (now >= targetEnd) return 1f;
        long span = Math.max(MINUTE, targetEnd - stageStart);
        return Math.max(0f, Math.min(1f, (float) Math.max(0L, now - stageStart) / (float) span));
    }

    int totalHarvestedTrees() {
        int sum = 0;
        for (Integer count : harvestedTrees.values()) {
            if (count != null && count > 0) sum += count;
        }
        return sum;
    }

    private void recordTreeHarvest(Abstinence a) {
        if (a == null) return;
        String species = a.resolvedTreeSpecies();
        harvestedTrees.put(species, harvestedTrees.getOrDefault(species, 0) + 1);
    }

    boolean addAbstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes) {
        return addAbstinence(id, name, startedMs, targetHours, rewardMinutes, "", 0.0, 0);
    }

    boolean addAbstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                          String reason, double dailySavingYuan, int iconIndex) {
        if (id == null || name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return false;
        if (!abstinences.containsKey(id) && abstinences.size() >= MAX_ACTIVE_ABSTINENCES) return false;
        Abstinence a = new Abstinence(id, trimmed, startedMs, targetHours, rewardMinutes,
                0, 0, 0L, false, reason, dailySavingYuan, iconIndex);
        a.treeSpecies = defaultTreeSpeciesForHours(a.targetHours);
        abstinences.put(id, a);
        freeHabitSlotUsed = true;
        return true;
    }

    boolean addAbstinenceTracked(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                                 String reason, double dailySavingYuan, int iconIndex,
                                 Collection<String> linkedPackages, long now) {
        return addAbstinenceTracked(id, name, startedMs, targetHours, rewardMinutes,
                reason, dailySavingYuan, iconIndex, linkedPackages, now, "");
    }

    boolean addAbstinenceTracked(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                                 String reason, double dailySavingYuan, int iconIndex,
                                 Collection<String> linkedPackages, long now, String treeSpecies) {
        return addAbstinenceTrackedMinutes(id, name, startedMs, targetHours * 60, rewardMinutes,
                reason, dailySavingYuan, iconIndex, linkedPackages, now, "", treeSpecies);
    }

    boolean addAbstinenceTrackedMinutes(String id, String name, long startedMs, int targetMinutes, int rewardMinutes,
                                        String reason, double dailySavingYuan, int iconIndex,
                                        Collection<String> linkedPackages, long now, String customReward) {
        return addAbstinenceTrackedMinutes(id, name, startedMs, targetMinutes, rewardMinutes,
                reason, dailySavingYuan, iconIndex, linkedPackages, now, customReward, "");
    }

    boolean addAbstinenceTrackedMinutes(String id, String name, long startedMs, int targetMinutes, int rewardMinutes,
                                        String reason, double dailySavingYuan, int iconIndex,
                                        Collection<String> linkedPackages, long now, String customReward,
                                        String treeSpecies) {
        if (id == null || name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return false;
        if (!abstinences.containsKey(id) && abstinences.size() >= MAX_ACTIVE_ABSTINENCES) return false;
        Abstinence a = new Abstinence(id, trimmed, startedMs, targetMinutes / 60, rewardMinutes,
                0, 0, 0L, false, reason, dailySavingYuan, iconIndex);
        a.setTargetMinutes(targetMinutes);
        a.treeSpecies = normalizeTreeSpecies(treeSpecies, a.targetHours);
        a.stageStartedMs = startedMs;
        a.customReward = customReward;
        a.createdMs = now;
        if (startedMs < now - ABSTINENCE_BACKDATE_GRACE_MS) {
            long guardSpan = Math.min(abstinenceTargetMs(a), ABSTINENCE_BACKDATE_GUARD_MS);
            a.rewardGuardUntilMs = now + guardSpan;
        }
        if (linkedPackages != null) {
            for (String p : linkedPackages) {
                if (p != null && !p.trim().isEmpty()) a.linkedPackages.add(p.trim());
            }
        }
        abstinences.put(id, a);
        freeHabitSlotUsed = true;
        return true;
    }

    int abstinenceConfigCostMinutes(Abstinence existing, int newTargetHours, int newRewardMinutes) {
        return abstinenceConfigCostForMinutes(existing, newTargetHours * 60, newRewardMinutes, "");
    }

    int abstinenceConfigCostForMinutes(Abstinence existing, int targetMinutes, int rewardMinutes, String customReward) {
        if (existing == null) return 0;
        int clampedTarget = Math.max(60, Math.min(8760 * 60, targetMinutes));
        int clampedReward = Math.max(5, Math.min(MAX_ABSTINENCE_UI_REWARD_MINUTES, rewardMinutes));
        boolean raisesTimeReward = customReward.isEmpty()
                && (!existing.customReward.isEmpty() || clampedReward > existing.rewardMinutes);
        if (clampedTarget < existing.targetMinutes() || raisesTimeReward) {
            return ABSTINENCE_CONFIG_CHANGE_COST_MINUTES;
        }
        return 0;
    }

    void updateAbstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes, long now) {
        Abstinence a = abstinences.get(id);
        if (a == null) return;
        updateAbstinence(id, name, startedMs, targetHours, rewardMinutes, a.reason, a.dailySavingYuan, a.iconIndex, now);
    }

    void updateAbstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                          String reason, double dailySavingYuan, int iconIndex, long now) {
        updateAbstinence(id, name, startedMs, targetHours, rewardMinutes, reason, dailySavingYuan, iconIndex,
                null, now, false);
    }

    void updateAbstinence(String id, String name, long startedMs, int targetHours, int rewardMinutes,
                          String reason, double dailySavingYuan, int iconIndex,
                          Collection<String> linkedPackages, long now, boolean protectBackdate) {
        Abstinence existing = abstinences.get(id);
        updateAbstinenceMinutes(id, name, startedMs, targetHours * 60, rewardMinutes, reason, dailySavingYuan,
                iconIndex, linkedPackages, now, protectBackdate, existing == null ? "" : existing.customReward);
    }

    void updateAbstinenceMinutes(String id, String name, long startedMs, int targetMinutes, int rewardMinutes,
                                String reason, double dailySavingYuan, int iconIndex, Collection<String> linkedPackages,
                                long now, boolean protectBackdate, String customReward) {
        Abstinence existing = abstinences.get(id);
        updateAbstinenceMinutes(id, name, startedMs, targetMinutes, rewardMinutes, reason, dailySavingYuan,
                iconIndex, linkedPackages, now, protectBackdate, customReward,
                existing == null ? "" : existing.treeSpecies);
    }

    void updateAbstinenceMinutes(String id, String name, long startedMs, int targetMinutes, int rewardMinutes,
                                String reason, double dailySavingYuan, int iconIndex, Collection<String> linkedPackages,
                                long now, boolean protectBackdate, String customReward, String treeSpecies) {
        Abstinence a = abstinences.get(id);
        if (a == null || name == null) return;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return;
        int clampedTarget = Math.max(60, Math.min(8760 * 60, targetMinutes));
        int clampedReward = Math.max(5, Math.min(MAX_ABSTINENCE_UI_REWARD_MINUTES, rewardMinutes));
        if (!canModifyAbstinence(a, clampedTarget, clampedReward, customReward,
                linkedPackages == null ? a.linkedPackages : linkedPackages, now)) return;
        boolean backdatedOrShortened = protectBackdate
                && (startedMs < a.startedMs - ABSTINENCE_BACKDATE_GRACE_MS || clampedTarget < a.targetMinutes());
        a.name = trimmed;
        long prevStart = a.startedMs;
        if (startedMs != prevStart) {
            a.previousStartedMs = 0L;
            a.previousStartedForDate = "";
            a.previouslyClaimedTargetHours = 0;
        }
        a.startedMs = startedMs;
        if (a.stageStartedMs <= 0L || a.stageStartedMs == prevStart || a.stageStartedMs < startedMs) {
            a.stageStartedMs = startedMs;
        }
        a.setTargetMinutes(clampedTarget);
        a.treeSpecies = normalizeTreeSpecies(treeSpecies, a.targetHours);
        a.customReward = customReward;
        a.rewardMinutes = clampedReward;
        a.reason = reason == null ? "" : reason.trim();
        a.dailySavingYuan = (Double.isFinite(dailySavingYuan) && dailySavingYuan > 0.0)
                ? Math.min(100_000.0, dailySavingYuan) : 0.0;
        a.iconIndex = Math.max(0, iconIndex);
        if (linkedPackages != null) {
            a.linkedPackages.clear();
            for (String p : linkedPackages) {
                if (p != null && !p.trim().isEmpty()) a.linkedPackages.add(p.trim());
            }
        }
        if (backdatedOrShortened) {
            long guardSpan = Math.min(abstinenceTargetMs(a), ABSTINENCE_BACKDATE_GUARD_MS);
            a.rewardGuardUntilMs = Math.max(a.rewardGuardUntilMs, now + guardSpan);
        }
        if (abstinenceElapsedMs(a, now) < abstinenceTargetMs(a)) {
            a.rewardClaimed = false;
        }
    }

    void setAbstinenceBlockPrompt(String id, String prompt) {
        Abstinence a = abstinences.get(id);
        if (a == null) return;
        String clean = prompt == null ? "" : prompt.trim();
        if (clean.length() > 120) clean = clean.substring(0, 120);
        a.blockPrompt = clean;
    }

    boolean removeAbstinence(String id, long now) {
        if (!canDeleteAbstinence(now)) return false;
        Abstinence removed = abstinences.remove(id);
        if (removed == null) return false;
        archivedAbstinenceMs += abstinenceCumulativeMs(removed, now);
        archivedAbstinenceEarnedMinutes += Math.max(0, removed.totalEarnedMinutes);
        return true;
    }

    long pendingAbstinenceRewardMs(long now) {
        return pendingAbstinenceRewardMs(now, ZoneId.systemDefault());
    }

    long pendingAbstinenceRewardMs(long now, ZoneId zone) {
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        long capLeft = remainingHabitCapMs(logicDate(now, zone));
        if (capLeft <= 0L) return 0L;
        long sum = 0L;
        for (Abstinence a : abstinences.values()) {
            if (a.customReward.isEmpty() && canClaimAbstinence(a, now)) {
                long raw = Math.max(0, a.rewardMinutes) * MINUTE;
                long grantable = Math.min(raw, capLeft - sum);
                if (grantable <= 0L) break;
                sum += grantable;
            }
        }
        return sum;
    }

    long claimAllAbstinences(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        long total = 0L;
        for (Abstinence a : abstinences.values()) {
            total += claimAbstinence(a.id, now, zone);
        }
        return total;
    }

    private long wakeReward(EarlyWakeChallenge.Plan plan, long now) {
        return plan != null && plan.status(now) == EarlyWakeChallenge.Status.READY
                ? EarlyWakeChallenge.rewardMinutes(plan.marginMinutes) * MINUTE : 0L;
    }

    long pendingEarlyWakeMs(long now, ZoneId zone) {
        earlyWake.ensureMaterialized(now, zone);
        LocalDate day = EarlyWakeChallenge.date(now, zone);
        return wakeReward(earlyWake.on(day.minusDays(1)), now) + wakeReward(earlyWake.on(day), now);
    }

    long claimEarlyWake(long now, ZoneId zone) {
        if (isLayFlat() || isSleepLocked(now, zone)) return 0L;
        syncResetDay(now, zone);
        earlyWake.ensureMaterialized(now, zone);
        LocalDate day = EarlyWakeChallenge.date(now, zone);
        long previous = claimEarlyWakePlan(earlyWake.on(day.minusDays(1)), now, zone);
        return previous + claimEarlyWakePlan(earlyWake.on(day), now, zone);
    }

    private long claimEarlyWakePlan(EarlyWakeChallenge.Plan plan, long now, ZoneId zone) {
        long reward = wakeReward(plan, now);
        if (reward == 0L) return 0L;
        plan.claimed = true;
        String creditDay = date(now, zone);
        Day stats = day(creditDay);
        stats.wakeEarnedMs += reward;
        grant(stats, reward, creditDay, now, zone);
        logEvent(creditDay, now, "WAKE", "领取早起挑战奖励", plan.task.label, reward);
        recordDisciplineStatsDay(now, zone);
        return reward;
    }

    AreaCheckIn.Point saveAreaPoint(AreaCheckIn.Point point, String name, int radiusMeters, AreaCheckIn.Fix center,
                                  long nowElapsed, long now) {
        if (point != null && !canModifyOrDeleteAreaPoint(now)) return null;
        return areaCheckIn.savePoint(point, name, radiusMeters, center, nowElapsed);
    }

    boolean removeAreaPoint(AreaCheckIn.Point point, long now) {
        return canModifyOrDeleteAreaPoint(now) && areaCheckIn.removePoint(point);
    }

    AreaCheckIn.Result checkInArea(AreaCheckIn.Point point, AreaCheckIn.Fix fix, long elapsed, long now, ZoneId zone) {
        syncResetDay(now, zone);
        LocalDate day = logicDate(now, zone);
        var result = areaCheckIn.arrive(point, fix, elapsed, now, day, zone, isLayFlat());
        switch (result) {
            case FIRST_REWARD, REWARDED, RECORDED, FROZEN -> logEvent(day.toString(), now, "AREA",
                    "到达打卡 · " + point.name(),
                    result == AreaCheckIn.Result.FIRST_REWARD || result == AreaCheckIn.Result.REWARDED
                            ? "获得 " + AreaCheckIn.REWARD_MINUTES + " 分钟待兑换时长" : "", 0L);
            default -> { }
        }
        return result;
    }

    long claimAreaCheckIn(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (isLayFlat()) return 0L;
        long reward = areaCheckIn.claim();
        if (reward <= 0L) return 0L;
        String date = date(now, zone);
        Day stats = day(date);
        stats.areaEarnedMs += reward;
        grant(stats, reward, date, now, zone);
        logEvent(date, now, "AREA", "领取区域打卡奖励", "", reward);
        recordDisciplineStatsDay(now, zone);
        return reward;
    }

    long pendingRest(long now, ZoneId zone) {
        Day d = days.get(date(now, zone));
        return d == null || isLayFlat() ? 0L : d.rest.pending();
    }

    synchronized long claimRest(long now, ZoneId zone) {
        syncResetDay(now, zone);
        long gain = pendingRest(now, zone);
        if (gain <= 0) return 0;
        String key = date(now, zone);
        Day d = day(key);
        d.rest.claimed = d.rest.earned();
        // Passive income must not advance the discipline chest or streak.
        creditMs += gain;
        d.earnedMs += gain;
        logEvent(key, now, "SCREEN_REST", "兑换息屏奖励",
                "今日有效息屏 " + timeLabel(d.rest.effective) + " · 已领取 " + d.rest.claimed + " 分钟", gain);
        return gain;
    }

    boolean canSetRest(ScreenRest.Config next, long now) {
        return next.valid() && (!next.raises(screenRest.config())
                || (!isRuleLocked(RuleLock.Item.SCREEN_REST, now)
                && !isRuleLocked(RuleLock.Item.DAILY_CAPS, now)));
    }

    record RedeemSummary(long totalMs, long timerMs, long sleepMs, long todoMs,
                         long abstinenceMs, long stepMs, long learningMs, long wakeMs, long areaMs, long restMs, int readySourceCount) {}

    record ClaimAllResult(long totalMs, long timerMs, long sleepMs, long todoMs,
                          long abstinenceMs, long stepMs, long learningMs, long wakeMs, long areaMs, long restMs, int claimedSources) {}

    RedeemSummary redeemSummary(long now, ZoneId zone) {
        if (rateMode == RateMode.LAY_FLAT) {
            return new RedeemSummary(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0);
        }
        LocalDate today = logicDate(now, zone);
        long timerMs = (!hiddenCards.contains("timer") && canClaimOffline(now, zone))
                ? (claimableOfflineMs(now, zone) / MINUTE) * MINUTE : 0L;
        long sleepMs = (!hiddenCards.contains("sleep") && hasPendingEarlySleepReward(now, zone))
                ? pendingEarlySleepRewardMinutes() * MINUTE : 0L;
        long todoMs = !hiddenCards.contains("todos") ? pendingTodoRewardMs(now, today) : 0L;
        long abstinenceMs = !hiddenCards.contains("habits") ? pendingAbstinenceRewardMs(now, zone) : 0L;
        int units = !hiddenCards.contains("steps") ? claimableStepUnits(today) : 0;
        long stepMs = units > 0
                ? Math.min((long) units * Math.max(0, stepRewardMinutes) * MINUTE, remainingStepCapMs(today))
                : 0L;
        long learningMs = !hiddenCards.contains("apps") ? claimableLearningMs() : 0L;
        long wakeMs = !hiddenCards.contains("wake") ? pendingEarlyWakeMs(now, zone) : 0L;
        long areaMs = !hiddenCards.contains(AreaCheckIn.CARD_KEY) ? areaCheckIn.pendingMs() : 0L;
        long restMs = !hiddenCards.contains(ScreenRest.KEY) ? pendingRest(now, zone) : 0L;
        long total = timerMs + sleepMs + todoMs + abstinenceMs + stepMs + learningMs + wakeMs + areaMs + restMs;
        int ready = (timerMs > 0L ? 1 : 0) + (sleepMs > 0L ? 1 : 0) + (todoMs > 0L ? 1 : 0)
                + (abstinenceMs > 0L ? 1 : 0) + (stepMs > 0L ? 1 : 0) + (learningMs > 0L ? 1 : 0)
                + (wakeMs > 0L ? 1 : 0) + (areaMs > 0L ? 1 : 0) + (restMs > 0L ? 1 : 0);
        return new RedeemSummary(total, timerMs, sleepMs, todoMs, abstinenceMs, stepMs, learningMs, wakeMs, areaMs, restMs, ready);
    }

    ClaimAllResult claimAllRedeemable(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) {
            return new ClaimAllResult(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0);
        }
        long timerMs = !hiddenCards.contains("timer") ? claimOffline(now, zone) : 0L;
        long sleepMs = !hiddenCards.contains("sleep") ? claimPendingEarlySleep(now, zone) : 0L;
        long todoMs = !hiddenCards.contains("todos") ? claimTodos(now, zone) : 0L;
        long abstinenceMs = !hiddenCards.contains("habits") ? claimAllAbstinences(now, zone) : 0L;
        long stepMs = !hiddenCards.contains("steps") ? claimSteps(now, zone) : 0L;
        long learningMs = !hiddenCards.contains("apps") ? claimLearning(now, zone) : 0L;
        long wakeMs = !hiddenCards.contains("wake") ? claimEarlyWake(now, zone) : 0L;
        long areaMs = !hiddenCards.contains(AreaCheckIn.CARD_KEY) ? claimAreaCheckIn(now, zone) : 0L;
        long restMs = !hiddenCards.contains(ScreenRest.KEY) ? claimRest(now, zone) : 0L;
        long total = timerMs + sleepMs + todoMs + abstinenceMs + stepMs + learningMs + wakeMs + areaMs + restMs;
        int claimed = (timerMs > 0L ? 1 : 0) + (sleepMs > 0L ? 1 : 0) + (todoMs > 0L ? 1 : 0)
                + (abstinenceMs > 0L ? 1 : 0) + (stepMs > 0L ? 1 : 0) + (learningMs > 0L ? 1 : 0)
                + (wakeMs > 0L ? 1 : 0) + (areaMs > 0L ? 1 : 0) + (restMs > 0L ? 1 : 0);
        return new ClaimAllResult(total, timerMs, sleepMs, todoMs, abstinenceMs, stepMs, learningMs, wakeMs, areaMs, restMs, claimed);
    }

    private void addAbstinenceRun(Abstinence a, AbstinenceRun run) {
        if (a == null || run == null) return;
        a.runs.add(run);
        while (a.runs.size() > MAX_ABSTINENCE_RUNS) {
            AbstinenceRun evicted = a.runs.remove(0);
            archivedAbstinenceMs += evicted.durationMs();
        }
    }

    static int nextAbstinenceStageHours(int currentHours) {
        for (int h : ABSTINENCE_STAGE_HOURS) {
            if (h > currentHours) return h;
        }
        if (currentHours < 8760) {
            return Math.min(8760, currentHours + 720);
        }
        return 8760;
    }

    int advanceAbstinenceStage(String id, long now, ZoneId zone) {
        return advanceAbstinenceStage(id, "", now, zone);
    }

    int advanceAbstinenceStage(String id, String nextTreeSpecies, long now, ZoneId zone) {
        Abstinence a = abstinences.get(id);
        if (a == null) return 0;
        long elapsed = abstinenceElapsedMs(a, now);
        a.longestMs = Math.max(a.longestMs, elapsed);
        int next = nextAbstinenceStageHours(a.targetHours);
        if (next > a.targetHours) {
            a.setTargetMinutes(next * 60);
            a.stageStartedMs = now;
            a.treeSpecies = normalizeTreeSpecies(nextTreeSpecies, next);
            a.rewardClaimed = false;
            syncResetDay(now, zone);
            logEvent(date(now, zone), now, "HABIT", "进阶下一阶段 · " + a.name,
                    "保持连胜推进至 " + next + " 小时目标", 0L);
        } else {
            a.treeSpecies = normalizeTreeSpecies(nextTreeSpecies, a.targetHours);
            resetAbstinence(id, now, zone, false, "", "");
        }
        return a.targetHours;
    }

    long claimAbstinence(String id, long now, ZoneId zone) {
        Abstinence a = abstinences.get(id);
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        if (!canClaimAbstinence(a, now) || !a.customReward.isEmpty()) return 0L;
        LocalDate today = logicDate(now, zone);
        long capLeft = remainingHabitCapMs(today);
        if (capLeft <= 0L) return 0L;
        long raw = Math.max(0, a.rewardMinutes) * MINUTE;
        long reward = Math.min(raw, capLeft);
        if (reward <= 0L) return 0L;
        long elapsed = abstinenceElapsedMs(a, now);
        a.rewardClaimed = true;
        a.completedCount++;
        a.longestMs = Math.max(a.longestMs, elapsed);
        a.totalEarnedMinutes += (int) (reward / MINUTE);
        recordTreeHarvest(a);
        String d = date(now, zone);
        Day day = day(d);
        day.checkIns++;
        day.habitEarnedMs += reward;
        grant(day, reward, d, now, zone);
        String capNote = reward < raw ? "（受每日戒断 " + habitDailyCapMinutes + "m 上限约束）" : "";
        logEvent(d, now, "HABIT", "达成戒断目标 · " + a.name,
                "已坚持 " + a.targetMinutes() + " 分钟（第 " + a.completedCount + " 次达成）" + capNote, reward);
        recordDisciplineStatsDay(now, zone);
        return reward;
    }

    boolean claimCustomAbstinenceReward(String id, long now, ZoneId zone) {
        Abstinence a = abstinences.get(id);
        if (!canClaimAbstinence(a, now) || a.customReward.isEmpty()) return false;
        a.rewardClaimed = true;
        a.completedCount++;
        a.longestMs = Math.max(a.longestMs, abstinenceElapsedMs(a, now));
        recordTreeHarvest(a);
        logEvent(date(now, zone), now, "HABIT", "领取戒断奖励 · " + a.name, a.customReward, 0L);
        return true;
    }

    void resetAbstinence(String id, long now, ZoneId zone, boolean relapse) {
        resetAbstinence(id, now, zone, relapse, "", "");
    }

    void resetAbstinence(String id, long now, ZoneId zone, boolean relapse, String diaryNote) {
        resetAbstinence(id, now, zone, relapse, diaryNote, "");
    }

    void resetAbstinence(String id, long now, ZoneId zone, boolean relapse, String diaryNote, String triggerTag) {
        Abstinence a = abstinences.get(id);
        if (a == null) return;
        long prevStart = a.startedMs;
        long elapsed = abstinenceElapsedMs(a, now);
        a.longestMs = Math.max(a.longestMs, elapsed);
        String note = diaryNote == null ? "" : diaryNote.trim();
        String trig = triggerTag == null ? "" : triggerTag.trim();
        if (prevStart > 0L && now > prevStart) {
            addAbstinenceRun(a, new AbstinenceRun(prevStart, now, relapse, trig, note));
        }
        if (relapse) {
            String calDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString();
            a.previousStartedMs = prevStart;
            a.previousStartedForDate = calDate;
            a.previouslyClaimedTargetHours = a.rewardClaimed ? a.targetHours : 0;
            a.relapseDates.add(calDate);
            a.relapseCount++;
            if (!note.isEmpty()) a.diaryNotes.put(calDate, note);
            if (!trig.isEmpty()) a.diaryTriggers.put(calDate, trig);
        } else {
            a.previousStartedMs = 0L;
            a.previousStartedForDate = "";
            a.previouslyClaimedTargetHours = 0;
        }
        a.startedMs = now;
        a.stageStartedMs = now;
        a.rewardClaimed = false;
        syncResetDay(now, zone);
        logEvent(date(now, zone), now, "HABIT",
                (relapse ? "戒断破戒重计 · " : "开启新一轮戒断 · ") + a.name,
                (elapsed >= MINUTE ? "本轮坚持 " + (elapsed / MINUTE) + " 分钟" : "重新开始计时")
                        + (trig.isEmpty() ? "" : " · 诱因：" + trig), 0L);
    }

    void setAbstinenceCalendarRecord(String id, LocalDate targetDate, boolean relapsed,
                                     String note, long now, ZoneId zone) {
        setAbstinenceCalendarRecord(id, targetDate, relapsed, note, "", now, zone);
    }

    void setAbstinenceCalendarRecord(String id, LocalDate targetDate, boolean relapsed,
                                     String note, String triggerTag, long now, ZoneId zone) {
        Abstinence a = abstinences.get(id);
        if (a == null || targetDate == null) return;
        LocalDate calToday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        if (targetDate.isAfter(calToday)) return;
        String key = targetDate.toString();
        String trimmedNote = note == null ? "" : note.trim();
        String trimmedTrig = triggerTag == null ? "" : triggerTag.trim();
        if (trimmedNote.isEmpty()) a.diaryNotes.remove(key);
        else a.diaryNotes.put(key, trimmedNote);
        if (trimmedTrig.isEmpty()) a.diaryTriggers.remove(key);
        else a.diaryTriggers.put(key, trimmedTrig);

        boolean wasRelapsed = a.relapseDates.contains(key);
        if (relapsed && !wasRelapsed) {
            a.relapseDates.add(key);
            a.relapseCount++;
            LocalDate startDay = Instant.ofEpochMilli(a.startedMs).atZone(zone).toLocalDate();
            if (!targetDate.isBefore(startDay)) {
                long prevStart = a.startedMs;
                long relapseAt = targetDate.equals(calToday)
                        ? now
                        : Math.min(now, targetDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
                a.longestMs = Math.max(a.longestMs, Math.max(0L, relapseAt - prevStart));
                if (prevStart > 0L && relapseAt > prevStart) {
                    addAbstinenceRun(a, new AbstinenceRun(prevStart, relapseAt, true, trimmedTrig, trimmedNote));
                }
                a.previousStartedMs = prevStart;
                a.previousStartedForDate = key;
                a.previouslyClaimedTargetHours = a.rewardClaimed ? a.targetHours : 0;
                a.startedMs = relapseAt;
                a.stageStartedMs = relapseAt;
                if (abstinenceElapsedMs(a, now) < abstinenceTargetMs(a)) a.rewardClaimed = false;
            }
            syncResetDay(now, zone);
            logEvent(date(now, zone), now, "HABIT", "记录戒断复发 · " + a.name,
                    key + (trimmedTrig.isEmpty() ? "" : " · " + trimmedTrig)
                            + (trimmedNote.isEmpty() ? "" : " · " + trimmedNote), 0L);
        } else if (!relapsed && wasRelapsed) {
            a.relapseDates.remove(key);
            a.relapseCount = Math.max(0, a.relapseCount - 1);
            a.diaryTriggers.remove(key);
            if (key.equals(a.previousStartedForDate) && a.previousStartedMs > 0L && a.previousStartedMs <= now) {
                long restartedAt = a.startedMs;
                a.startedMs = a.previousStartedMs;
                a.stageStartedMs = a.startedMs;
                a.previousStartedMs = 0L;
                a.previousStartedForDate = "";
                a.rewardClaimed = a.rewardClaimed || a.previouslyClaimedTargetHours == a.targetHours;
                a.previouslyClaimedTargetHours = 0;
                if (!a.runs.isEmpty()) {
                    AbstinenceRun last = a.runs.get(a.runs.size() - 1);
                    if (last.relapsed() && last.startedMs() == a.startedMs && last.endedMs() == restartedAt) {
                        a.runs.remove(a.runs.size() - 1);
                    }
                }
                if (abstinenceElapsedMs(a, now) < abstinenceTargetMs(a)) {
                    a.rewardClaimed = false;
                }
            }
        }
    }

    Abstinence linkedAbstinenceForPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (Abstinence a : abstinences.values()) {
            if (a.linkedPackages.contains(pkg)) return a;
        }
        if (!rules.containsKey(pkg)) {
            List<String> aliases = RUNTIME_HOST_ALIASES.get(pkg);
            if (aliases != null) {
                for (String alias : aliases) {
                    for (Abstinence a : abstinences.values()) {
                        if (a.linkedPackages.contains(alias)) return a;
                    }
                }
            }
        }
        return null;
    }

    LocalDate abstinenceFirstTrackedDay(Abstinence a, ZoneId zone) {
        long earliestMs = a.startedMs;
        for (AbstinenceRun run : a.runs) {
            if (run.startedMs() > 0L && (earliestMs <= 0L || run.startedMs() < earliestMs)) {
                earliestMs = run.startedMs();
            }
        }
        return earliestMs > 0L ? Instant.ofEpochMilli(earliestMs).atZone(zone).toLocalDate() : null;
    }

    int abstinenceCleanDaysLast30(Abstinence a, long now, ZoneId zone) {
        if (a == null) return 0;
        LocalDate calToday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        LocalDate windowStart = calToday.minusDays(29);
        LocalDate earliestDay = abstinenceFirstTrackedDay(a, zone);
        if (earliestDay == null) return 0;
        LocalDate start = earliestDay.isAfter(windowStart) ? earliestDay : windowStart;
        if (start.isAfter(calToday)) return 0;
        int clean = 0;
        for (LocalDate d = start; !d.isAfter(calToday); d = d.plusDays(1)) {
            if (!a.relapseDates.contains(d.toString())) clean++;
        }
        return clean;
    }

    int totalAbstinenceCompleted() {
        int sum = 0;
        for (Abstinence a : abstinences.values()) sum += a.completedCount;
        return sum;
    }

    int totalAbstinenceSuccessCount() {
        return Math.max(totalHarvestedTrees(), totalAbstinenceCompleted());
    }

    long longestAbstinenceMs(long now) {
        long best = 0L;
        for (Abstinence a : abstinences.values()) {
            best = Math.max(best, Math.max(a.longestMs, abstinenceElapsedMs(a, now)));
        }
        return best;
    }

    long abstinenceCumulativeMs(Abstinence a, long now) {
        if (a == null) return 0L;
        long total = abstinenceElapsedMs(a, now);
        for (AbstinenceRun run : a.runs) {
            total += run.durationMs();
        }
        return Math.max(a.longestMs, total);
    }

    long totalAbstinencePersistedMs(long now) {
        long total = Math.max(0L, archivedAbstinenceMs);
        for (Abstinence a : abstinences.values()) {
            total += abstinenceCumulativeMs(a, now);
        }
        return total;
    }

    int totalAbstinenceDays(long now) {
        return (int) (totalAbstinencePersistedMs(now) / (24L * 60L * MINUTE));
    }

    int totalAbstinenceEarnedMinutes() {
        int total = Math.max(0, archivedAbstinenceEarnedMinutes);
        for (Abstinence a : abstinences.values()) {
            total += Math.max(0, a.totalEarnedMinutes);
        }
        return total;
    }

    static int abstinenceGardenStageForDays(int cumulativeDays) {
        if (cumulativeDays >= 30) return 4;
        if (cumulativeDays >= 7) return 3;
        if (cumulativeDays >= 3) return 2;
        if (cumulativeDays >= 1) return 1;
        return 0;
    }

    int abstinenceGardenStage(long now) {
        return abstinenceGardenStageForDays(totalAbstinenceDays(now));
    }

    void recordAbstinenceUrgeResisted(String id, long now, ZoneId zone) {
        totalUrgeResistedCount++;
        Abstinence a = id == null ? null : abstinences.get(id);
        if (a != null) {
            a.urgeResistedCount++;
            syncResetDay(now, zone);
            logEvent(date(now, zone), now, "HABIT", "抵御一次冲动 · " + a.name, "稳住节奏，继续坚持", 0L);
        }
    }

    long lifetimeDisciplineMs(long now) {
        long total = Math.max(0L, offlineElapsed(now));
        for (Day d : days.values()) total += d.focusMs + d.offlineMs;
        return total;
    }

    DisciplineCategory disciplineCategory(String id) {
        for (var preset : DisciplineCategory.PRESETS) {
            if (preset.id().equals(id)) return preset;
        }
        String name = customDisciplineCategories.get(id);
        return name == null ? DisciplineCategory.UNCLASSIFIED
                : new DisciplineCategory(id, name, customDisciplineCategoryIcons.getOrDefault(id, ""));
    }

    List<DisciplineCategory> disciplineCategories() {
        List<DisciplineCategory> categories = new ArrayList<>(DisciplineCategory.PRESETS);
        for (var entry : customDisciplineCategories.entrySet()) {
            if (!archivedDisciplineCategories.contains(entry.getKey())) {
                categories.add(new DisciplineCategory(entry.getKey(), entry.getValue(),
                        customDisciplineCategoryIcons.getOrDefault(entry.getKey(), "")));
            }
        }
        return categories;
    }

    DisciplineCategory saveDisciplineCategory(String id, String rawName) {
        return saveDisciplineCategory(id, rawName, null);
    }

    DisciplineCategory saveDisciplineCategory(String id, String rawName, String rawIcon) {
        String name = rawName.trim();
        if (name.isEmpty() || name.equalsIgnoreCase(DisciplineCategory.UNCLASSIFIED.label())) return null;
        if (id != null && !customDisciplineCategories.containsKey(id)) return null;
        for (var preset : DisciplineCategory.PRESETS) {
            if (preset.label().equalsIgnoreCase(name)) return null;
        }
        for (var entry : customDisciplineCategories.entrySet()) {
            if (!entry.getKey().equals(id) && entry.getValue().equalsIgnoreCase(name)) {
                if (id != null || !archivedDisciplineCategories.remove(entry.getKey())) return null;
                id = entry.getKey();
                break;
            }
        }
        if (id == null) id = "custom-" + UUID.randomUUID();
        customDisciplineCategories.put(id, name);
        if (rawIcon != null) {
            String trimmedIcon = rawIcon.trim();
            if (trimmedIcon.isEmpty()) customDisciplineCategoryIcons.remove(id);
            else customDisciplineCategoryIcons.put(id, trimmedIcon);
        }
        return disciplineCategory(id);
    }

    private static void recordDisciplineCategory(Day stats, DisciplineCategory category, long elapsed) {
        if (category != DisciplineCategory.UNCLASSIFIED) stats.disciplineCategoryMs.merge(category.id(), elapsed, Long::sum);
    }

    DisciplineReport disciplineReport(LocalDate start, LocalDate end, long now, ZoneId zone) {
        String first = start.toString();
        String last = end.toString();
        LocalDate today = logicDate(now, zone);
        long total = 0L;
        long learning = 0L;
        long earned = 0L;
        int activeDays = 0;
        Map<DisciplineCategory, Long> categories = new LinkedHashMap<>();
        for (var entry : days.entrySet()) {
            if (entry.getKey().compareTo(first) < 0 || entry.getKey().compareTo(last) > 0) continue;
            Day stats = entry.getValue();
            total += stats.focusMs + stats.offlineMs;
            learning += stats.learningMs;
            earned += stats.earnedMs;
            if (stats.focusMs + stats.offlineMs + stats.learningMs > 0) activeDays++;
            stats.disciplineCategoryMs.forEach((id, time) -> categories.merge(disciplineCategory(id), time, Long::sum));
        }
        long live = offlineElapsed(now);
        if (live > 0 && !today.isBefore(start) && !today.isAfter(end)) {
            total += live;
            if (stopwatchCategory != DisciplineCategory.UNCLASSIFIED) {
                categories.merge(disciplineCategory(stopwatchCategory.id()), live, Long::sum);
            }
            Day stats = days.get(today.toString());
            if (stats == null || stats.focusMs + stats.offlineMs + stats.learningMs == 0) activeDays++;
        }
        long classified = 0;
        for (long time : categories.values()) classified += time;
        if (total > classified) categories.merge(DisciplineCategory.UNCLASSIFIED, total - classified, Long::sum);
        return new DisciplineReport(total, learning, earned, activeDays, categories);
    }

    long lifetimeLearningMs() {
        long total = 0L;
        for (Day d : days.values()) total += d.learningMs;
        return total;
    }

    long lifetimeEarnedMs() {
        long total = 0L;
        for (Day d : days.values()) total += d.earnedMs;
        return total;
    }

    long monthDisciplineMs(LocalDate logicToday, long now) {
        String ym = String.format(Locale.ROOT, "%04d-%02d-", logicToday.getYear(), logicToday.getMonthValue());
        long total = Math.max(0L, offlineElapsed(now));
        for (var entry : days.entrySet()) {
            if (entry.getKey().startsWith(ym)) {
                Day d = entry.getValue();
                total += d.focusMs + d.offlineMs;
            }
        }
        return total;
    }

    int activeDisciplineDaysCount() {
        int count = 0;
        for (Day d : days.values()) {
            if (d.focusMs + d.offlineMs + d.learningMs > 0L) count++;
        }
        return count;
    }

    int lifetimeDisciplinedDaysCount() {
        return disciplinedDays.size();
    }

    int currentDisciplinedStreak(LocalDate logicToday) {
        if (disciplinedDays.isEmpty()) return 0;
        LocalDate cur = disciplinedDays.contains(logicToday.toString()) ? logicToday : logicToday.minusDays(1);
        int streak = 0;
        while (disciplinedDays.contains(cur.toString())) {
            streak++;
            cur = cur.minusDays(1);
        }
        return streak;
    }

    int bestDisciplinedStreak() {
        int best = 0;
        int cur = 0;
        LocalDate prev = null;
        for (String dateStr : disciplinedDays) {
            try {
                LocalDate d = LocalDate.parse(dateStr);
                if (prev != null && prev.plusDays(1).equals(d)) cur++;
                else cur = 1;
                if (cur > best) best = cur;
                prev = d;
            } catch (Exception ignored) {}
        }
        return best;
    }

    void addTodo(String id, String title, int rewardMinutes, LocalDate date, long now) {
        addTodo(id, title, rewardMinutes, date, now, false);
    }

    boolean addTodo(String id, String title, int rewardMinutes, LocalDate date, long now, boolean daily) {
        if (id == null || title == null) return false;
        String trimmed = title.trim();
        if (trimmed.isEmpty()) return false;
        if (!todos.containsKey(id) && todos.size() >= MAX_TODOS) return false;
        todos.put(id, new Todo(id, trimmed, Math.max(0, rewardMinutes), false, false, date.toString(), "", now, daily));
        return true;
    }

    int nextAutoTodoRewardMinutes(LocalDate today) {
        int activeSlots = claimedTodoCountOn(today);
        for (Todo todo : todos.values()) {
            if (!todo.claimed && todo.rewardMinutes > 0 && todoDateReached(todo, today)) {
                activeSlots++;
            }
        }
        return activeSlots < MAX_REWARDED_TODOS_PER_DAY ? TODO_REWARD_MINUTES : 0;
    }

    int claimedTodoCountOn(LocalDate today) {
        Day d = days.get(today.toString());
        return d == null ? 0 : Math.max(0, d.todoClaimedCount);
    }

    int remainingTodoRewardSlots(LocalDate today) {
        return Math.max(0, MAX_REWARDED_TODOS_PER_DAY - claimedTodoCountOn(today));
    }

    boolean scheduleTodo(String id, String title, int rewardMinutes, LocalDate scheduled, long now, ZoneId zone) {
        LocalDate today = logicDate(now, zone);
        if (scheduled == null || !scheduled.isAfter(today)) return false;
        if (!addTodo(id, title, rewardMinutes, today, now, false)) return false;
        Todo todo = todos.get(id);
        if (todo == null) return false;
        todo.scheduledDate = scheduled.toString();
        return true;
    }

    boolean todoDateReached(Todo todo, LocalDate today) {
        return todo.daily || todo.scheduledDate.isEmpty() || today.toString().compareTo(todo.scheduledDate) >= 0;
    }

    boolean todoMature(Todo todo, long now) {
        return todo != null && (todo.createdMs <= 0L || now - todo.createdMs >= TODO_MATURE_MS);
    }

    long todoWaitRemainingMs(Todo todo, long now) {
        if (todo == null || todoMature(todo, now)) return 0L;
        return Math.max(0L, TODO_MATURE_MS - (now - todo.createdMs));
    }

    long remainingTodoCapMs(LocalDate today) {
        if (remainingTodoRewardSlots(today) <= 0) return 0L;
        Day d = days.get(today.toString());
        long earned = d == null ? 0L : d.todoEarnedMs;
        return Math.max(0L, Math.max(0, todoDailyCapMinutes) * MINUTE - earned);
    }

    void toggleTodo(String id, LocalDate date) {
        Todo todo = todos.get(id);
        if (todo == null || todo.claimed || !todoDateReached(todo, date)) return;
        todo.done = !todo.done;
        todo.doneDate = todo.done ? date.toString() : "";
    }

    long pendingTodoRewardMs(long now, LocalDate today) {
        int slotsLeft = remainingTodoRewardSlots(today);
        if (slotsLeft <= 0) return 0L;
        long capLeft = remainingTodoCapMs(today);
        if (capLeft <= 0L) return 0L;
        long sum = 0L;
        int counted = 0;
        for (Todo todo : todos.values()) {
            if (!todo.done || todo.claimed || todo.rewardMinutes <= 0 || !todoMature(todo, now) || !todoDateReached(todo, today)) continue;
            if (counted >= slotsLeft || sum >= capLeft) break;
            sum += Math.min(todo.rewardMinutes * MINUTE, capLeft - sum);
            counted++;
        }
        return sum;
    }

    int pendingTodoCount() {
        int count = 0;
        for (Todo todo : todos.values()) if (!todo.done) count++;
        return count;
    }

    long claimTodos(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        LocalDate today = logicDate(now, zone);
        int slotsLeft = remainingTodoRewardSlots(today);
        long capLeft = remainingTodoCapMs(today);
        if (slotsLeft <= 0 || capLeft <= 0L) return 0L;
        long total = 0L;
        int count = 0;
        for (Todo todo : todos.values()) {
            if (!todo.done || todo.claimed || todo.rewardMinutes <= 0 || !todoMature(todo, now) || !todoDateReached(todo, today)) continue;
            if (count >= slotsLeft || capLeft <= 0L) break;
            long raw = todo.rewardMinutes * MINUTE;
            long give = Math.min(raw, capLeft);
            todo.claimed = true;
            total += give;
            capLeft -= give;
            count++;
        }
        if (count == 0 || total <= 0L) return 0L;
        String d = today.toString();
        Day day = day(d);
        day.todoEarnedMs += total;
        day.todoClaimedCount += count;
        grant(day, total, d, now, zone);
        logEvent(d, now, "TODO", "领取待办奖励", "完成 " + count + " 项待办", total);
        recordDisciplineStatsDay(now, zone);
        return total;
    }

    boolean recordStepCounter(float counter, LocalDate today) {
        return recordStepCounter(counter, today, -1, 0L, 0L);
    }

    boolean recordStepCounter(float counter, LocalDate today, int bootCount,
                              long eventTimestampNanos, long nowMs) {
        if (!Float.isFinite(counter) || counter < 0f) return false;
        String date = today.toString();
        long ts = Math.max(0L, eventTimestampNanos);
        long wall = Math.max(0L, nowMs);

        // New logical day or uninitialized baseline: record baseline without adding steps.
        if (!date.equals(stepBaselineDate) || stepLastCounter < 0f) {
            stepBaselineDate = date;
            stepBoot = bootCount;
            stepLastCounter = counter;
            stepLastTimestamp = ts;
            stepLastWallMs = wall;
            return true;
        }

        // First reading after upgrade when stepBoot wasn't persisted yet.
        if (stepBoot < 0 && bootCount >= 0) {
            stepBoot = bootCount;
            if (counter < stepLastCounter || (counter - stepLastCounter) > 5000f) {
                stepLastCounter = counter;
                if (ts > 0L) stepLastTimestamp = ts;
                if (wall > 0L) stepLastWallMs = wall;
                return true;
            }
        }

        // Verified device reboot: hardware TYPE_STEP_COUNTER genuinely reset to 0.
        if (bootCount >= 0 && stepBoot >= 0 && bootCount != stepBoot) {
            long uptimeSec = ts > 0L ? Math.max(1L, ts / 1_000_000_000L) : 600L;
            long wallSec = (wall > 0L && stepLastWallMs > 0L && wall > stepLastWallMs)
                    ? Math.max(1L, (wall - stepLastWallMs) / 1000L) : uptimeSec;
            long maxPlausible = Math.max(60L, Math.min(20_000L, Math.min(uptimeSec, wallSec) * 6L));
            stepBoot = bootCount;
            stepLastCounter = counter;
            stepLastTimestamp = ts;
            stepLastWallMs = wall;
            if (counter > 0f && counter <= maxPlausible) {
                day(date).steps += Math.round(counter);
            }
            return true;
        }

        // Same boot: drop stale or duplicate callbacks (e.g. dual listeners / cached event replay).
        if (ts > 0L && stepLastTimestamp > 0L && ts <= stepLastTimestamp) {
            return false;
        }
        if (counter == stepLastCounter) {
            return false;
        }

        // Counter decreased on the SAME boot: never treat it as a reboot and add the entire counter.
        if (counter < stepLastCounter) {
            if (stepLastCounter - counter <= 100f) {
                // Small OEM sensor-hub jitter/recalibration: keep high-water mark.
                if (ts > stepLastTimestamp) stepLastTimestamp = ts;
                return false;
            }
            // Large drop on same boot (e.g. sensor-hub reset/crash): safely re-baseline.
            stepLastCounter = counter;
            if (ts > 0L) stepLastTimestamp = ts;
            if (wall > 0L) stepLastWallMs = wall;
            return true;
        }

        float delta = counter - stepLastCounter;
        // Anti-spike plausibility guard: reject sudden phantom jumps in a short interval.
        if (stepLastTimestamp > 0L || stepLastWallMs > 0L) {
            long sensorDt = (ts > 0L && stepLastTimestamp > 0L && ts > stepLastTimestamp)
                    ? (ts - stepLastTimestamp) / 1_000_000_000L : 0L;
            long wallDt = (wall > 0L && stepLastWallMs > 0L && wall > stepLastWallMs)
                    ? (wall - stepLastWallMs) / 1000L : 0L;
            long dtSec = Math.max(1L, Math.max(sensorDt, wallDt));
            long maxPlausible = Math.max(120L, Math.min(30_000L, dtSec * 6L));
            if (delta > maxPlausible) {
                stepLastCounter = counter;
                if (ts > 0L) stepLastTimestamp = ts;
                if (wall > 0L) stepLastWallMs = wall;
                return true;
            }
        }

        stepLastCounter = counter;
        if (ts > 0L) stepLastTimestamp = ts;
        if (wall > 0L) stepLastWallMs = wall;
        day(date).steps += Math.round(delta);
        return true;
    }

    long remainingStepCapMs(LocalDate today) {
        Day d = days.get(today.toString());
        long earned = d == null ? 0L : d.stepsEarnedMs;
        return Math.max(0L, Math.max(0, stepDailyCapMinutes) * MINUTE - earned);
    }

    int claimableStepUnits(LocalDate today) {
        Day day = days.get(today.toString());
        if (day == null || stepsPerReward <= 0) return 0;
        int unredeemed = Math.max(0, day.steps - day.stepsClaimed);
        int bySteps = unredeemed / stepsPerReward;
        if (stepRewardMinutes <= 0) return 0;
        int byCap = (int) (remainingStepCapMs(today) / (stepRewardMinutes * MINUTE));
        return Math.min(bySteps, Math.max(0, byCap));
    }

    int pendingStepsRemainder(LocalDate today) {
        Day day = days.get(today.toString());
        if (day == null) return 0;
        return Math.max(0, day.steps - day.stepsClaimed);
    }

    long claimSteps(long now, ZoneId zone) {
        syncResetDay(now, zone);
        if (rateMode == RateMode.LAY_FLAT) return 0L;
        LocalDate today = logicDate(now, zone);
        int units = claimableStepUnits(today);
        if (units <= 0) return 0L;
        Day day = day(today.toString());
        int consumed = units * stepsPerReward;
        long rawReward = (long) units * Math.max(0, stepRewardMinutes) * MINUTE;
        long reward = Math.min(rawReward, remainingStepCapMs(today));
        if (reward <= 0L) return 0L;
        day.stepsClaimed += consumed;
        day.stepsEarnedMs += reward;
        grant(day, reward, today.toString(), now, zone);
        logEvent(today.toString(), now, "STEPS", "兑换步数奖励", "兑换 " + consumed + " 步", reward);
        recordDisciplineStatsDay(now, zone);
        return reward;
    }

    void recordHeartbeat(long now) {
        if (now <= 0L) return;
        if (firstSeenMs == 0L || now < firstSeenMs) firstSeenMs = now;
        long bucket = now / (30L * MINUTE);
        heartbeats.add(bucket);
        long minKeep = bucket - 96L;
        heartbeats.removeIf(b -> b < minKeep);
    }

    int[] heartbeatBuckets24h(long now) {
        int[] out = new int[48];
        long curBucket = now / (30L * MINUTE);
        long firstBucket = firstSeenMs > 0L ? firstSeenMs / (30L * MINUTE) : curBucket + 1L;
        for (int i = 0; i < 48; i++) {
            long b = curBucket - 47L + i;
            if (heartbeats.contains(b)) out[i] = 2;
            else if (b >= firstBucket) out[i] = 1;
            else out[i] = 0;
        }
        return out;
    }

    static String timeLabel(long ms) {
        long seconds = Math.abs(ms) / 1000;
        if (seconds == 0 && ms != 0) return "不足 1 秒";
        return seconds % 60 == 0 ? seconds / 60 + " 分钟" :
                (seconds >= 60 ? seconds / 60 + " 分 " : "") + seconds % 60 + " 秒";
    }

    void logEvent(String date, long timeMs, String type, String title, String detail, long deltaMs) {
        Day day = day(date);
        String note = detail == null ? "" : detail;
        if (deltaMs != 0) {
            if ("FOCUS".equals(type) || "OFFLINE".equals(type)) {
                note += "\n" + rateMode.label + " · " + rateMode.ratioText;
            }
            if (!note.isEmpty()) note += "\n";
            if ((deltaMs > 0 && !"SOBER".equals(type) && !"INFO".equals(type)) || "VAULT".equals(type) || "RESET".equals(type)) {
                note += "可用时长 " + timeLabel(creditMs - deltaMs) + " → " + timeLabel(creditMs);
            } else {
                note += "可用时长 " + timeLabel(creditMs);
            }
            note += "\n储蓄时长 " + ("VAULT".equals(type) ? timeLabel(vaultMs + deltaMs) + " → " : "") + timeLabel(vaultMs);
        }
        day.events.add(new Event(timeMs, type, title, note, deltaMs));
        if (day.events.size() > 60) day.events.remove(0);
    }

    void start(int minutes, int rest, int rounds, long now) {
        start(minutes, rest, rounds, now, DisciplineCategory.UNCLASSIFIED);
    }

    void start(int minutes, int rest, int rounds, long now, DisciplineCategory category) {
        if (active()) return;
        countdownCategory = category;
        workMinutes = minutes;
        restMinutes = rest;
        roundsLeft = rounds;
        setPhase(false, minutes, now);
    }

    private void setPhase(boolean resting, int minutes, long now) {
        inBreak = resting;
        phaseDuration = minutes * MINUTE;
        phaseRewardCursor = now;
        phaseEligibleMs = 0L;
        phaseEnd = now + phaseDuration;
    }

    boolean active() {
        return phaseEnd > 0 || paused();
    }

    boolean paused() {
        return pausedRemaining > 0;
    }

    long remaining(long now) {
        return paused() ? pausedRemaining : Math.max(0, phaseEnd - now);
    }

    private void checkpointCountdown(long end, ZoneId zone) {
        guard.beforeSettlement.run();
        long start = phaseRewardCursor > 0L ? phaseRewardCursor : phaseEnd - phaseDuration;
        if (end <= start) return;
        phaseEligibleMs += eligibleDisciplineMs(start, end, zone);
        phaseRewardCursor = end;
    }

    long projectedCountdownRewardMs(ZoneId zone) {
        if (inBreak) return 0L;
        long start = phaseRewardCursor > 0L ? phaseRewardCursor : phaseEnd - phaseDuration;
        return convertByMode(phaseEligibleMs + eligibleDisciplineMs(start, phaseEnd, zone));
    }

    void togglePause(long now) {
        if (paused()) {
            phaseEnd = now + pausedRemaining;
            phaseRewardCursor = now;
            pausedRemaining = 0;
        } else if (phaseEnd > now) {
            if (!inBreak) checkpointCountdown(now, ZoneId.systemDefault());
            pausedRemaining = phaseEnd - now;
            phaseEnd = 0;
        }
    }

    Transition advance(long now, ZoneId zone) {
        Transition result = Transition.NONE;
        while (phaseEnd > 0 && phaseEnd <= now) {
            long completedAt = phaseEnd;
            if (!inBreak) {
                syncResetDay(completedAt, zone);
                String d = date(completedAt, zone);
                Day stats = day(d);
                stats.focusMs += phaseDuration;
                recordDisciplineCategory(stats, countdownCategory, phaseDuration);
                totalDisciplineSessions++;
                checkpointCountdown(completedAt, zone);
                long earned = rewardByMode(phaseEligibleMs);
                grant(stats, earned, d, completedAt, zone);
                stats.focusEarnedMs += earned;
                logEvent(d, completedAt, "FOCUS", "完成自律倒计时",
                        (phaseDuration / MINUTE) + " 分钟倒计时 · 有效收益时长 " + (phaseEligibleMs / MINUTE) + " 分钟", earned);
                recordDisciplineStatsDay(completedAt, zone);
                if (--roundsLeft == 0) {
                    cancel();
                    return Transition.FINISHED;
                }
                setPhase(true, restMinutes, completedAt);
                result = Transition.BREAK;
            } else {
                setPhase(false, workMinutes, completedAt);
                result = Transition.WORK;
            }
        }
        return result;
    }

    void cancel() {
        phaseEnd = 0;
        phaseRewardCursor = 0L;
        phaseEligibleMs = 0L;
        phaseDuration = 0;
        pausedRemaining = 0;
        roundsLeft = 0;
        inBreak = false;
    }

    void debugAdjustCredit(long deltaMs) {
        creditMs = Math.max(0L, creditMs + deltaMs);
    }

    void debugAdjustVault(long deltaMs) {
        vaultMs = Math.max(0L, Math.min(vaultCapacityMs(), vaultMs + deltaMs));
    }

    void debugUnlockAll(long now, ZoneId zone) {
        syncResetDay(now, zone);
        cancel();
        offlineStartMs = 0L;
        offlineSessionPaused = false;
        offlineAccumulatedMs = 0L;
        offlineEligibleAccumulatedMs = 0L;
        bedtime = false;
        sleepTargetEndMs = 0L;
        sleepLockBypassEndMs = 0L;
        stopSober(now, zone);
        ruleLock.clearForDebug();
        logEvent(date(now, zone), now, "DEBUG", "调试一键解锁", "已解除自律、睡眠、目的模式与规则锁定", 0L);
    }

    void debugSeedRedeemables(long now, ZoneId zone) {
        syncResetDay(now, zone);
        String d = date(now, zone);
        offlineUnredeemedMs += 15 * MINUTE;
        Day today = day(d);
        int targetStepAdd = Math.max(2225, Math.max(1, stepsPerReward) + 225);
        today.steps += targetStepAdd;
        earlySleepDays.remove(d);
        earlySleepFailed.remove(d);
        earlySleepPendingClaimDate = d;
        earlySleepPendingRewardMinutes = Math.max(MIN_EARLY_SLEEP_REWARD_MINUTES,
                Math.min(MAX_EARLY_SLEEP_REWARD_MINUTES, earlySleepRewardMinutes));
        logEvent(d, now, "DEBUG", "模拟多源可兑换奖励", "注入自律、早睡与步数待领奖励", 0L);
    }
}
