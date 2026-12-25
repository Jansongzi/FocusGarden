package com.focusgarden.app;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Icon;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.focusgarden.app.GardenUi.*;

public final class MainActivity extends Activity implements SensorEventListener {
    static final String EXTRA_CONFIRM_STOPWATCH = "com.focusgarden.app.CONFIRM_STOPWATCH";
    private static final int REQ_PICK_WALLPAPER = 31;
    private static final int REQ_PICK_BLOCK_IMAGE = 32;
    private static final int RULES_PAGE = 1;
    private static final int ABSTINENCE_PAGE = 2;
    private static final int INSIGHTS_PAGE = 3;
    private static final int REDEEM_PAGE = 4;
    private static final int[] TAB_PAGES = {0, REDEEM_PAGE, ABSTINENCE_PAGE, INSIGHTS_PAGE};
    private static final String[] TABS = {"首页", "兑换", "戒断", "洞察"};
    private static final int[] TAB_ICONS = {
            R.drawable.ic_nav_home,
            R.drawable.ic_nav_redeem,
            R.drawable.ic_nav_abstain,
            R.drawable.ic_nav_insights
    };
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("M月d日 E", Locale.SIMPLIFIED_CHINESE);
    private static final DateTimeFormatter TIME_HM = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private static WeakReference<MainActivity> debugActiveActivity;

    private final Handler main = new Handler(Looper.getMainLooper());
    private int tab;
    private int rulesParentTab;
    private FocusSheets.SettingsMenu settingsMenu;
    private LinearLayout settingsRules;
    private Dialog settingsRulesDialog;
    private UpdatePanel updatePanel;
    private int pendingSubTabDir;
    private int ruleCategory;
    private int dayOffset;
    private int insightsMode;
    private InsightChart.Metric trendMetric = InsightChart.Metric.DISCIPLINE;
    private int trendIndex = -1;
    private FocusState insightSample;
    private boolean showingSample;
    private DisciplineInsights.Period disciplinePeriod = DisciplineInsights.Period.WEEK;
    private DisciplineInsights.Range customDisciplineRange;
    private int timerTabMode; // 0 = 自律正计时, 1 = 自律倒计时
    private int topInset;
    private boolean resumed;
    private Object homeBackCallback;

    private FocusState state;
    private FrameLayout stageHost;
    private FrameLayout activeStage;
    private ScrollView scroll;
    private LinearLayout pages;
    private View navSeparator;
    private FrameLayout navBarHost;
    private View navIndicatorPill;
    private LinearLayout navBar;
    private LinearLayout[] navTabLinks;
    private FrameLayout[] navTabIconSlots;
    private ImageView[] navTabIcons;
    private TextView[] navTabLabels;
    private ValueAnimator tabTransitionAnim;
    private ValueAnimator navPillAnim;
    private ValueAnimator navBarVisAnim;
    private int tabTransitionToken;

    // Swipe gesture tracking
    private float swipeDownX;
    private float swipeDownY;
    private boolean swipeCandidate;

    // Live Home references updated every 500ms without tearing down scroll
    private PiggyBankView homePiggyBank;
    private float lastPiggyRatio = -1f;
    private FrameLayout homeVaultWrap;
    private LinearLayout homeVaultCard;
    private LinearLayout homeRuleLockBanner;
    private TextView homeRuleLockCountdown;
    private long rulesLockUntil;
    private long rulesLockFingerprint;
    private LinearLayout homeContentRoot;
    private ValueAnimator vaultToggleAnimator;
    private View homeScrim;
    private LinearLayout homeFloatingActions;
    private TextView homeSignIn;
    private FrameLayout homeFloatingSettings;
    private TextView homeVaultBig;
    private TextView homeCreditBig;
    private TextView pendingHint, resetHint, backupHint;
    private Dialog quickSetup;
    private String guardState = "";
    private long nextGuardCheck;
    private long nextBalanceCheck;
    private TextView homeCreditUnit;
    private ImageView homeCreditEditIcon;
    private TextView homeLimitedSub;
    private TextView homeSoberBadge;
    private TextView homeSoberSub;
    private SwitchView homeSoberSwitch;
    private ImageView homeTimerHeadIcon;
    private TextView homeTimerHomeStatus;
    private TextView homeTimerSub;
    private TextView homeTimerReward;
    private TextView homeTimerEarnedLabel;
    private TextView homeTimerCollapsedSub;
    private LinearLayout homeTimerSetup;
    private LinearLayout homeTimerModeSwitchRow;
    private TextView homeTimerTabUp;
    private TextView homeTimerTabDown;
    private LinearLayout homeTimerPresetRow;
    private TextView[] homeTimerPresetChips;
    private RedeemUi.Pressable3DButton homeTimerStartBtn;
    private RedeemUi.Pressable3DButton homeTimerPrimaryBtn;
    private TextView homeTimerRedeemHint;
    private RedeemUi.Pressable3DButton homeTimerCountdownBtn;
    private LinearLayout homeTimerIdleRow;
    private LinearLayout homeTimerStopWatchRunRow;
    private LinearLayout homeTimerCountdownRunRow;
    private RedeemUi.RedeemAnimOverlay redeemAnimOverlay;
    private TextView redeemHeaderTimerPill;
    private TextView redeemVoucherAmountTv;
    private TextView redeemVoucherEarnedTv;
    private TextView redeemVoucherCaptionTv;
    private RedeemUi.RedeemCoinView redeemVoucherCoin;
    private RedeemUi.Pressable3DButton redeemOneClickBtn;
    private TextView redeemToggleAllBtn;
    private final List<RedeemUi.AccordionHandle> redeemAccordions = new ArrayList<>();
    private final Map<String, RedeemUi.Pressable3DButton> redeemCardBtns = new LinkedHashMap<>();
    private ScreenRestUi restCard;
    private final Map<String, TextView> redeemCardSubs = new LinkedHashMap<>();
    private boolean redeemClaimInFlight;
    private Runnable redeemSettleRunnable;
    private ValueAnimator redeemNumberAnim;
    private long displayedVoucherClaimableMin = -1L;
    private long displayedVoucherEarnedMin = -1L;
    private String selectedAbstinenceId;
    private String openedAbstinenceDetailId;
    private AbstinenceUi.Dashboard abstinenceDashboard;
    private AbstinenceUi.GardenHeroCard abstinenceGardenHero;
    private final List<AbstinenceUi.ActiveAbstinenceCard> liveAbstinenceCards = new ArrayList<>();
    private LocalDate abstinenceDiaryDate;
    private String abstinenceDiaryProject;
    private String lastLogicDate = "";
    private int lastDisciplineSessions;
    private boolean lastAccessibilityEnabled;
    private Dialog timerConfirmation;
    private String requestedBlockImage;
    private String loadingBlockImage;
    private Runnable blockImageChanged;
    private Boolean lastSoberBadgeActive;
    private Boolean lastStopwatchRunning;
    private Boolean lastHomeTimerActive;
    private FocusSheets.FocusTimer liveTimerSheet;
    private FocusSheets.LiveRefresh liveStepsSheet;
    private SoberModeUi.Timer soberTimer;
    private SleepLockUi sleepLockUi;
    private FocusSheets.LiveRefresh liveKeepAliveSheet;
    private FocusSheets.LiveRefresh liveDisclaimerDialog;
    private FocusSheets.LiveRefresh livePermissionWizard;
    private FrameLayout windowHost;
    private OnboardingUi.SpotlightGuideView activeSpotlight;
    private String activeSpotlightKey;
    private int activeSpotlightStep;
    private View homeBudgetCard;
    private View homeDisciplineCardView;
    private View redeemVoucherGuideTarget;
    private View redeemCardsGuideTarget;
    private View abstinenceGuideTarget;
    private View insightsGuideTarget;
    private View rulesGuideTarget;
    private LayFlatAuraView layFlatAuraOverlay;
    private ThemeAtmosphereView themeAtmosphereView;
    private View abstinenceParallaxTarget;
    private final List<AbstinenceTicker> liveAbstinenceTickers = new ArrayList<>();
    private final Runnable onboardingTrigger = this::maybeTriggerOnboarding;

    private record AbstinenceTicker(FocusState.Abstinence item, TextView clockView) {}

    private SensorManager sensorManager;
    private boolean stepListenerActive;
    private int stepBootCount;

    private TextView learningRedeemedLabel;
    private TextView wakeTopStatusLabel;
    private TextView wakeScheduleLabel;
    private LinearLayout wakeWeekWrap;
    private String lastWakeWeekKey;
    private Dialog sleepProtectionPrompt;
    private EarlyWakeUi earlyWakeUi;
    private AreaCheckInUi areaCheckInUi;
    private BackupUi backupUi;
    private boolean reloadingBackup;
    private EarlyWakeStepMonitor wakeSteps;
    private long sleepLockEndsAt;

    private final Runnable clock = new Runnable() {
        @Override public void run() {
            long now = System.currentTimeMillis();
            TimerReceiver.advance(MainActivity.this, now);
            if ((tab == 0 || settingsMenu != null || settingsRules != null || livePermissionWizard != null || liveKeepAliveSheet != null)
                    && android.os.SystemClock.elapsedRealtime() >= nextGuardCheck) {
                nextGuardCheck = android.os.SystemClock.elapsedRealtime() + 5000;
                KeepAliveManager.refreshStatusAsync(MainActivity.this, snap -> {
                    if (!resumed || isDestroyed() || isFinishing() || snap.guardLabel().equals(guardState)) return;
                    if (livePermissionWizard != null && livePermissionWizard.isShowing()) livePermissionWizard.refresh();
                    if (liveKeepAliveSheet != null && liveKeepAliveSheet.isShowing()) liveKeepAliveSheet.refresh();
                    refreshSettings();
                    if (activeSpotlight == null) redraw();
                });
            }
            String logicToday = FocusState.date(now, ZoneId.systemDefault());
            if (applyTheme(MainActivity.this, state.themeMode, state.effectiveColorTheme())) {
                render();
            } else if (!logicToday.equals(lastLogicDate)
                    || (tab == INSIGHTS_PAGE && insightsMode == 0
                    && lastDisciplineSessions != state.totalDisciplineSessions)) {
                redraw();
            } else {
                updateHomeLive();
            }
            updateDisciplineTimer(now);
            if (liveStepsSheet != null && liveStepsSheet.isShowing()) liveStepsSheet.refresh();
            updateSleepLock(now);
            earlyWakeUi.refresh(now);
            areaCheckInUi.refreshStatus();
            updateSleepProtection(now);
            updateSoberTimer(now);
            main.postDelayed(this, 580);
        }
    };

    @Override protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    void applyThemeNow() {
        applyTheme(this, state.themeMode, state.effectiveColorTheme());
        render();
        refreshSettings();
    }

    void applyLanguageNow(int lang) {
        int clamped = AppLanguage.clamp(lang);
        if (state.appLanguage == clamped && AppLanguage.get() == clamped) return;
        state.appLanguage = clamped;
        AppLanguage.save(this, clamped);
        FocusStore.get(this).save();
        FocusWidget.refresh(this);
        FocusService.refreshConnected();
        recreate();
    }

    int getTimerTabMode() {
        return timerTabMode;
    }

    void setTimerTabMode(int value) {
        this.timerTabMode = value == 1 ? 1 : 0;
    }

    void setRuleCategory(int value) {
        this.ruleCategory = value;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (BuildConfig.DEBUG) debugActiveActivity = new WeakReference<>(this);
        state = FocusStore.get(this).state;
        AppLanguage.init(this, state.appLanguage);
        backupUi = new BackupUi(this, saved);
        String recovery = FocusStore.get(this).takeRecoveryNotice();
        if (recovery != null) Toast.makeText(this, recovery, Toast.LENGTH_LONG).show();
        earlyWakeUi = new EarlyWakeUi(this, state, this::changed);
        areaCheckInUi = new AreaCheckInUi(this, state, this::changed);
        wakeSteps = new EarlyWakeStepMonitor(this);
        applyTheme(this, state.themeMode, state.effectiveColorTheme());
        updatePanel = new UpdatePanel(this);
        if (saved != null) {
            tab = saved.getInt("tab", 0);
            rulesParentTab = saved.getInt("rulesParentTab", 0);
            ruleCategory = saved.getInt("ruleCategory");
            dayOffset = saved.getInt("dayOffset");
            insightsMode = saved.getInt("insightsMode");
            trendMetric = InsightChart.Metric.values()[saved.getInt("trendMetric")];
            trendIndex = saved.getInt("trendIndex", -1);
            int savedPeriod = saved.getInt("disciplinePeriod", disciplinePeriod.ordinal());
            disciplinePeriod = DisciplineInsights.Period.values()[savedPeriod];
            if (saved.containsKey("disciplineFrom")) {
                customDisciplineRange = new DisciplineInsights.Range(
                        LocalDate.ofEpochDay(saved.getLong("disciplineFrom")), LocalDate.ofEpochDay(saved.getLong("disciplineTo")));
            }
            setTimerTabMode(saved.getInt("timerTabMode", 0));
            requestedBlockImage = saved.getString("requestedBlockImage");
            selectedAbstinenceId = saved.getString("selectedAbstinenceId");
            ArrayList<String> expanded = saved.getStringArrayList("expandedRedeemCards");
            if (expanded != null) state.expandedRedeemCards.addAll(expanded);
        }
        if (BuildConfig.DEBUG && BuildConfig.LOCAL_EMULATOR_DEBUG && "ranchu".equals(Build.HARDWARE)
                && getIntent().getBooleanExtra("previewInsights", false)) {
            insightSample = FocusDebugProvider.insightSample(FocusState.today());
            showingSample = saved == null || saved.getBoolean("showingSample");
            if (saved == null) tab = INSIGHTS_PAGE;
        }
        topInset = statusBarFallback();
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        render();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (state != null && state.themeMode == FocusState.THEME_SYSTEM
                && applyTheme(this, state.themeMode, state.effectiveColorTheme())) {
            render();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (reloadingBackup) return;
        backupUi.saveInstance(out);
        out.putInt("tab", tab);
        out.putInt("rulesParentTab", rulesParentTab);
        out.putInt("ruleCategory", ruleCategory);
        out.putInt("dayOffset", dayOffset);
        out.putInt("insightsMode", insightsMode);
        out.putInt("trendMetric", trendMetric.ordinal());
        out.putInt("trendIndex", trendIndex);
        out.putBoolean("showingSample", showingSample);
        out.putInt("disciplinePeriod", disciplinePeriod.ordinal());
        if (customDisciplineRange != null) {
            out.putLong("disciplineFrom", customDisciplineRange.start().toEpochDay());
            out.putLong("disciplineTo", customDisciplineRange.end().toEpochDay());
        }
        out.putInt("timerTabMode", timerTabMode);
        out.putString("requestedBlockImage", requestedBlockImage);
        out.putString("selectedAbstinenceId", selectedAbstinenceId);
        out.putStringArrayList("expandedRedeemCards", new ArrayList<>(state.expandedRedeemCards));
    }

    @Override protected void onStart() {
        super.onStart();
        if (state.isGuideCompleted(FocusState.GUIDE_DISCLAIMER)) updatePanel.checkAutomatically();
    }

    @Override protected void onResume() {
        super.onResume();
        if (BuildConfig.DEBUG) {
            state = FocusStore.get(this).state;
            debugActiveActivity = new WeakReference<>(this);
        }
        resumed = true;
        long now = System.currentTimeMillis();
        TimerReceiver.advance(this, now);
        state.syncResetDay(now, ZoneId.systemDefault());
        boolean themeChanged = applyTheme(this, state.themeMode, state.effectiveColorTheme());
        state.recordHeartbeat(now);
        KeepAliveManager.applyExcludeFromRecents(this, state.excludeFromRecents);
        KeepAliveManager.syncServiceState(this);
        FocusStore.get(this).save();
        KeepAliveManager.syncUsageStatsAsync(this, () -> {
            if (resumed) redraw();
        });
        registerStepListener();
        wakeSteps.sync(state);
        if (themeChanged) {
            render();
        } else {
            redraw();
        }
        KeepAliveManager.refreshStatusAsync(this, snap -> {
            if (liveKeepAliveSheet != null && liveKeepAliveSheet.isShowing()) {
                liveKeepAliveSheet.refresh();
            }
            if (livePermissionWizard != null && livePermissionWizard.isShowing()) {
                livePermissionWizard.refresh();
            }
            if (resumed && !snap.guardLabel().equals(guardState)) redraw();
        });
        updateDisciplineTimer(now);
        updateSleepLock(now);
        handleEarlyWakeShortcut(getIntent());
        updateSleepProtection(now);
        updateSoberTimer(now);
        areaCheckInUi.resume();
        main.post(clock);
        handleTimerShortcut(getIntent());
        scheduleOnboardingCheck(120L);
        updatePanel.presentWhenReady();
    }

    @Override protected void onPause() {
        resumed = false;
        hideSleepProtection();
        syncLayFlatAura();
        syncThemeAtmosphere();
        main.removeCallbacks(clock);
        main.removeCallbacks(onboardingTrigger);
        cancelRedeemAnimations();
        unregisterStepListener();
        wakeSteps.stop();
        earlyWakeUi.closeScanner();
        areaCheckInUi.pause();
        super.onPause();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (Intent.ACTION_MAIN.equals(intent.getAction()) && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
                && state.isGuideCompleted(FocusState.GUIDE_DISCLAIMER)) {
            updatePanel.checkAutomatically();
        }
        if (resumed) {
            long now = System.currentTimeMillis();
            TimerReceiver.advance(this, now);
            updateDisciplineTimer(now);
            updateSleepLock(now);
            handleEarlyWakeShortcut(intent);
            updateSleepProtection(now);
            updateSoberTimer(now);
            handleTimerShortcut(intent);
            scheduleOnboardingCheck(120L);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && updatePanel != null) main.post(updatePanel::presentWhenReady);
    }

    boolean canShowAutomaticUpdate() {
        return isResumedForUpdate() && hasWindowFocus()
                && !disciplineTimerActive()
                && !earlyWakeUi.isShowing() && !areaCheckInUi.isShowing()
                && !backupUi.blocksOtherPrompts()
                && !isOnboardingActive() && !hasPendingOnboardingForCurrentScreen();
    }

    boolean isResumedForUpdate() {
        return resumed && !isFinishing() && !isDestroyed();
    }

    @Override protected void onDestroy() {
        closeSettings();
        if (quickSetup != null) {
            quickSetup.setOnDismissListener(null);
            quickSetup.dismiss();
        }
        main.removeCallbacks(onboardingTrigger);
        if (activeSpotlight != null) {
            activeSpotlight.dismissWithoutFinish();
            activeSpotlight = null;
        }
        if (layFlatAuraOverlay != null) layFlatAuraOverlay.release();
        cancelAllShellTransitions();
        cancelVaultToggleAnimator();
        updatePanel.dismiss();
        backupUi.destroy();
        earlyWakeUi.destroy();
        areaCheckInUi.destroy();
        if (liveTimerSheet != null) liveTimerSheet.dismiss();
        if (sleepLockUi != null) sleepLockUi.dismiss();
        if (soberTimer != null) soberTimer.dismiss();
        if (debugActiveActivity != null && debugActiveActivity.get() == this) {
            debugActiveActivity = null;
        }
        super.onDestroy();
    }

    private void handleTimerShortcut(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_CONFIRM_STOPWATCH, false)) return;
        intent.removeExtra(EXTRA_CONFIRM_STOPWATCH);
        if (disciplineTimerActive()) return;
        switchTab(REDEEM_PAGE);
        confirmDisciplineStart(0, this::openStartedTimer);
    }

    private void handleEarlyWakeShortcut(Intent intent) {
        if (intent != null && EarlyWakeUi.OPEN_ACTION.equals(intent.getAction())) {
            intent.setAction(null);
            if (!disciplineTimerActive()) showEarlyWake();
        }
    }

    void showEarlyWake() {
        hideSleepProtection();
        earlyWakeUi.show();
    }

    @Override public void onBackPressed() {
        if (handleBackPress()) return;
        super.onBackPressed();
    }

    private void backToParent() {
        if (tab == RULES_PAGE) {
            switchTab(rulesParentTab);
        } else {
            switchTab(0);
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == EarlyWakeUi.PERMISSION_REQUEST) {
            earlyWakeUi.permissionResult(grantResults);
        } else if (requestCode == AreaCheckInUi.PERMISSION_REQUEST) {
            areaCheckInUi.permissionResult();
        } else if (requestCode == 24) {
            registerStepListener();
            redraw();
        } else if (requestCode == 12) {
            if (liveKeepAliveSheet != null && liveKeepAliveSheet.isShowing()) liveKeepAliveSheet.refresh();
            if (livePermissionWizard != null && livePermissionWizard.isShowing()) livePermissionWizard.refresh();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (backupUi.handleResult(requestCode, resultCode, data)) return;
        if (requestCode == REQ_PICK_BLOCK_IMAGE) {
            String id = requestedBlockImage;
            requestedBlockImage = null;
            if (resultCode != RESULT_OK || data == null || data.getData() == null
                    || !state.blockAppearances.containsKey(id)) {
                finishBlockImageSelection();
                return;
            }
            var uri = data.getData();
            var app = getApplicationContext();
            loadingBlockImage = id;
            new Thread(() -> {
                boolean saved = BlockImage.save(app, id, uri);
                main.post(() -> {
                    if (!isDestroyed() && !isFinishing()) {
                        finishBlockImageSelection();
                        toast(saved ? "已更新拦截提示图片" : "无法读取该图片，请换一张重试");
                    }
                });
            }, "focus-block-image").start();
            return;
        }
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (!canChangeKeepAliveWallpaper()) return;
            if (KeepAliveManager.saveWallpaperUri(this, data.getData())) {
                toast("已载入自选壁纸，请在系统页面设为壁纸");
                KeepAliveManager.openLiveWallpaperChooser(this);
            } else {
                toast("无法读取该图片，请换一张重试");
            }
        }
    }

    boolean pickBlockImage(String id, Runnable onFinished) {
        if (blockImageBusy()) {
            toast("正在载入图片");
            return false;
        }
        blockImageChanged = onFinished;
        requestedBlockImage = id;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQ_PICK_BLOCK_IMAGE);
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            finishBlockImageSelection();
            toast("无法打开系统图片选择器");
            return false;
        }
    }

    boolean blockImageBusy() {
        return requestedBlockImage != null || loadingBlockImage != null;
    }

    boolean imageImportInProgress() {
        return blockImageBusy();
    }

    private void finishBlockImageSelection() {
        Runnable callback = blockImageChanged;
        blockImageChanged = null;
        requestedBlockImage = null;
        loadingBlockImage = null;
        if (callback != null) callback.run();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        boolean modalOpen = (liveTimerSheet != null && liveTimerSheet.isShowing())
                || (liveKeepAliveSheet != null && liveKeepAliveSheet.isShowing())
                || (sleepLockUi != null && sleepLockUi.isShowing())
                || isOnboardingActive();
        if (!modalOpen) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    swipeDownX = ev.getX();
                    swipeDownY = ev.getY();
                    swipeCandidate = true;
                }
                case MotionEvent.ACTION_UP -> {
                    if (swipeCandidate) {
                        swipeCandidate = false;
                        float dx = ev.getX() - swipeDownX;
                        float dy = ev.getY() - swipeDownY;
                        if (Math.abs(dx) > dp(this, 80) && Math.abs(dx) > Math.abs(dy) * 2.4f) {
                            for (int i = 0; i < TAB_PAGES.length; i++) {
                                if (TAB_PAGES[i] != tab) continue;
                                int next = i + (dx < 0 ? 1 : -1);
                                if (next >= 0 && next < TAB_PAGES.length) {
                                    switchTab(TAB_PAGES[next]);
                                    return true;
                                }
                                break;
                            }
                        }
                    }
                }
                case MotionEvent.ACTION_CANCEL -> swipeCandidate = false;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private void registerStepListener() {
        if (stepListenerActive) return;
        if (Build.VERSION.SDK_INT >= 29 && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED) return;
        sensorManager = getSystemService(SensorManager.class);
        if (sensorManager == null) return;
        Sensor counter = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (counter != null) {
            stepBootCount = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
            stepListenerActive = sensorManager.registerListener(this, counter, SensorManager.SENSOR_DELAY_UI);
        }
    }

    private void unregisterStepListener() {
        if (stepListenerActive && sensorManager != null) {
            sensorManager.unregisterListener(this);
            stepListenerActive = false;
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_STEP_COUNTER || event.values.length == 0) return;
        if (state.recordStepCounter(event.values[0], FocusState.today(),
                stepBootCount, event.timestamp, System.currentTimeMillis())) {
            FocusStore.get(this).saveCounters();
            if (tab == 0 || tab == REDEEM_PAGE) redraw();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private int statusBarFallback() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(this, 24);
    }

    private void cancelVaultToggleAnimator() {
        if (vaultToggleAnimator != null) {
            vaultToggleAnimator.cancel();
            vaultToggleAnimator = null;
        }
    }

    private void clearHomeRefs() {
        cancelVaultToggleAnimator();
        homePiggyBank = null;
        homeVaultWrap = null;
        homeVaultCard = null;
        homeRuleLockBanner = null;
        homeRuleLockCountdown = null;
        homeContentRoot = null;
        homeVaultBig = null;
        pendingHint = resetHint = backupHint = null;
        nextBalanceCheck = 0;
        homeCreditBig = null;
        homeCreditUnit = null;
        homeCreditEditIcon = null;
        homeLimitedSub = null;
        homeSoberBadge = null;
        homeSoberSub = null;
        homeSoberSwitch = null;
        lastSoberBadgeActive = null;
        lastStopwatchRunning = null;
        lastHomeTimerActive = null;
        homeTimerHeadIcon = null;
        homeTimerHomeStatus = null;
        homeTimerSub = null;
        homeTimerReward = null;
        homeTimerEarnedLabel = null;
        homeTimerCollapsedSub = null;
        homeTimerSetup = null;
        homeTimerModeSwitchRow = null;
        homeTimerTabUp = null;
        homeTimerTabDown = null;
        homeTimerPresetRow = null;
        homeTimerPresetChips = null;
        homeTimerStartBtn = null;
        homeTimerPrimaryBtn = null;
        homeTimerRedeemHint = null;
        homeTimerCountdownBtn = null;
        homeTimerIdleRow = null;
        homeTimerStopWatchRunRow = null;
        homeTimerCountdownRunRow = null;
        cancelRedeemAnimations();
        redeemHeaderTimerPill = null;
        redeemVoucherAmountTv = null;
        redeemVoucherEarnedTv = null;
        redeemVoucherCaptionTv = null;
        redeemVoucherCoin = null;
        redeemOneClickBtn = null;
        redeemToggleAllBtn = null;
        redeemAccordions.clear();
        redeemCardBtns.clear();
        learningRedeemedLabel = null;
        wakeTopStatusLabel = null;
        wakeScheduleLabel = null;
        wakeWeekWrap = null;
        lastWakeWeekKey = null;
        restCard = null;
        redeemCardSubs.clear();
        displayedVoucherClaimableMin = -1L;
        displayedVoucherEarnedMin = -1L;
        if (activeSpotlight != null) {
            activeSpotlightStep = activeSpotlight.currentStepIndex();
            activeSpotlight.dismissWithoutFinish();
            activeSpotlight = null;
        }
        homeBudgetCard = null;
        homeDisciplineCardView = null;
        redeemVoucherGuideTarget = null;
        redeemCardsGuideTarget = null;
        abstinenceGuideTarget = null;
        insightsGuideTarget = null;
        rulesGuideTarget = null;
        abstinenceDashboard = null;
        abstinenceGardenHero = null;
        abstinenceParallaxTarget = null;
        liveAbstinenceCards.clear();
        liveAbstinenceTickers.clear();
    }

    private void cancelRedeemAnimations() {
        if (redeemSettleRunnable != null) {
            main.removeCallbacks(redeemSettleRunnable);
            redeemSettleRunnable = null;
        }
        if (redeemNumberAnim != null) {
            redeemNumberAnim.cancel();
            redeemNumberAnim = null;
        }
        if (redeemAnimOverlay != null) {
            redeemAnimOverlay.cancel();
        }
        redeemClaimInFlight = false;
    }

    private void cancelTabTransition() {
        tabTransitionToken++;
        if (tabTransitionAnim != null) {
            ValueAnimator anim = tabTransitionAnim;
            tabTransitionAnim = null;
            anim.cancel();
        }
        cleanupStageChildren();
    }

    private void cleanupStageChildren() {
        if (stageHost == null) return;
        for (int i = stageHost.getChildCount() - 1; i >= 0; i--) {
            View child = stageHost.getChildAt(i);
            if (child != activeStage) {
                child.animate().cancel();
                child.setLayerType(View.LAYER_TYPE_NONE, null);
                stageHost.removeViewAt(i);
            }
        }
        if (activeStage != null) {
            activeStage.setLayerType(View.LAYER_TYPE_NONE, null);
            activeStage.setTranslationX(0f);
            activeStage.setAlpha(1f);
            activeStage.setVisibility(View.VISIBLE);
        }
    }

    private void cancelAllShellTransitions() {
        cancelTabTransition();
        if (navPillAnim != null) {
            ValueAnimator anim = navPillAnim;
            navPillAnim = null;
            anim.cancel();
        }
        if (navBarVisAnim != null) {
            ValueAnimator anim = navBarVisAnim;
            navBarVisAnim = null;
            anim.cancel();
        }
        if (navBarHost != null) {
            navBarHost.setLayerType(View.LAYER_TYPE_NONE, null);
            navBarHost.setTranslationY(0f);
            navBarHost.setAlpha(1f);
        }
        if (navSeparator != null) {
            navSeparator.setAlpha(1f);
        }
    }

    private FrameLayout buildTabStage() {
        themeAtmosphereView = null;
        homeScrim = null;
        homeFloatingSettings = null;
        homeFloatingActions = null;
        homeSignIn = null;
        abstinenceParallaxTarget = null;

        scroll = new ScrollView(this);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        pages = column(this);
        pages.setClipChildren(false);
        pages.setClipToPadding(false);
        scroll.addView(pages, -1, -2);

        FrameLayout contentStage = new FrameLayout(this);
        themeAtmosphereView = new ThemeAtmosphereView(this);
        FrameLayout.LayoutParams atmosLp = new FrameLayout.LayoutParams(-1, topInset + dp(this, 240));
        atmosLp.gravity = Gravity.TOP;
        contentStage.addView(themeAtmosphereView, atmosLp);
        contentStage.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        if (tab == 0) {
            homeScrim = new View(this);
            int paperBase = PAPER & 0x00ffffff;
            homeScrim.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xf2000000 | paperBase, paperBase}));
            homeScrim.setAlpha(0f);
            homeScrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(-1, topInset + dp(this, 10));
            scrimLp.gravity = Gravity.TOP;
            contentStage.addView(homeScrim, scrimLp);

            homeFloatingSettings = topBarBtn(R.drawable.ic_settings, INK, "设置", this::openPageSettings);
            FrameLayout.LayoutParams settingsLp = new FrameLayout.LayoutParams(dp(this, 38), dp(this, 38));
            settingsLp.gravity = Gravity.TOP | Gravity.END;
            settingsLp.topMargin = topInset + dp(this, 14);
            settingsLp.rightMargin = dp(this, 16);
            contentStage.addView(homeFloatingSettings, settingsLp);

            homeFloatingActions = row(this);
            homeSignIn = pillButton(this, "", BLUE, ON_ACCENT, 12, 38);
            homeSignIn.setTextSize(12);
            homeSignIn.setSingleLine(true);
            homeSignIn.setPadding(dp(this, 10), 0, dp(this, 10), 0);
            homeSignIn.setOnClickListener(this::handleDailySignIn);
            elevate(homeSignIn, 4);
            homeFloatingActions.addView(homeSignIn, -2, dp(this, 38));
            space(homeFloatingActions, 8);
            homeFloatingActions.addView(topBarBtn(R.drawable.ic_shop, INK, "时间商店",
                    () -> TimeShopUi.showTimeShopSheet(this, state, this::changed)), dp(this, 38), dp(this, 38));
            FrameLayout.LayoutParams actionsLp = new FrameLayout.LayoutParams(-2, dp(this, 38), Gravity.TOP | Gravity.END);
            actionsLp.topMargin = topInset + dp(this, 14);
            actionsLp.rightMargin = dp(this, 62);
            contentStage.addView(homeFloatingActions, actionsLp);

            final View scrimRef = homeScrim;
            scroll.setOnScrollChangeListener((v, sx, sy, osx, osy) ->
                    scrimRef.setAlpha(Math.min(1f, Math.max(0f, (sy - dp(this, 12)) / (float) dp(this, 56)))));
        } else if (tab == ABSTINENCE_PAGE) {
            scroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
                if (abstinenceParallaxTarget != null) {
                    abstinenceParallaxTarget.setTranslationY(Math.min(dp(this, 140), sy * 0.38f));
                }
            });
        }
        redeemAnimOverlay = new RedeemUi.RedeemAnimOverlay(this);
        contentStage.addView(redeemAnimOverlay, new FrameLayout.LayoutParams(-1, -1));
        return contentStage;
    }

    private void render() {
        cancelAllShellTransitions();
        LinearLayout root = column(this);
        root.setBackgroundColor(PAPER);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int left, top, right, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                var edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = edges.left;
                top = edges.top;
                right = edges.right;
                bottom = edges.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (view.getPaddingLeft() != left || view.getPaddingRight() != right
                    || view.getPaddingBottom() != bottom) view.setPadding(left, 0, right, bottom);
            if (top != topInset) {
                topInset = top;
                view.post(() -> {
                    if (view.isAttachedToWindow()) redraw();
                });
            }
            return insets;
        });

        stageHost = new FrameLayout(this);
        stageHost.setClipChildren(true);
        stageHost.setClipToPadding(true);
        activeStage = buildTabStage();
        stageHost.addView(activeStage, new FrameLayout.LayoutParams(-1, -1));
        root.addView(stageHost, new LinearLayout.LayoutParams(-1, 0, 1f));

        navSeparator = new View(this);
        navSeparator.setBackgroundColor(BORDER);
        root.addView(navSeparator, -1, dp(this, 1));

        navBarHost = new FrameLayout(this);
        navBarHost.setBackgroundColor(CARD);
        navBarHost.setClipChildren(false);
        navBarHost.setClipToPadding(false);

        navIndicatorPill = new View(this);
        navIndicatorPill.setBackground(shape(this, BLUE_SOFT, 14));
        navBarHost.addView(navIndicatorPill, new FrameLayout.LayoutParams(dp(this, 48), dp(this, 28), Gravity.TOP | Gravity.START));

        navBar = row(this);
        navBar.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        navBar.setPadding(dp(this, 12), dp(this, 6), dp(this, 12), dp(this, 6));
        navTabLinks = new LinearLayout[TABS.length];
        navTabIconSlots = new FrameLayout[TABS.length];
        navTabIcons = new ImageView[TABS.length];
        navTabLabels = new TextView[TABS.length];
        for (int i = 0; i < TABS.length; i++) {
            int index = TAB_PAGES[i];
            LinearLayout link = column(this);
            link.setGravity(Gravity.CENTER);
            link.setMinimumHeight(dp(this, 54));

            FrameLayout iconSlot = new FrameLayout(this);
            ImageView icon = iconView(this, TAB_ICONS[i], 20, MUTED);
            iconSlot.addView(icon, new FrameLayout.LayoutParams(dp(this, 20), dp(this, 20), Gravity.CENTER));
            link.addView(iconSlot, dp(this, 48), dp(this, 28));
            gap(link, 3);

            TextView name = text(this, TABS[i], 11, MUTED, false);
            name.setGravity(Gravity.CENTER);
            name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            link.addView(name);
            link.setOnClickListener(v -> switchTab(index));

            navTabLinks[i] = link;
            navTabIconSlots[i] = iconSlot;
            navTabIcons[i] = icon;
            navTabLabels[i] = name;

            weight(navBar, link);
            if (i + 1 < TABS.length) space(navBar, 4);
        }
        navBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (tab != RULES_PAGE && navPillAnim == null) {
                positionNavPillImmediate();
            }
        });
        navBarHost.addView(navBar, -1, -2);
        root.addView(navBarHost, -1, -2);

        int initNavVis = tab == RULES_PAGE ? View.GONE : View.VISIBLE;
        navSeparator.setVisibility(initNavVis);
        navBarHost.setVisibility(initNavVis);

        redraw();
        syncNavBarVisuals(false);
        if (layFlatAuraOverlay == null) {
            layFlatAuraOverlay = new LayFlatAuraView(this);
        } else if (layFlatAuraOverlay.getParent() instanceof android.view.ViewGroup oldParent) {
            oldParent.removeView(layFlatAuraOverlay);
        }
        FrameLayout host = new FrameLayout(this);
        host.addView(root, new FrameLayout.LayoutParams(-1, -1));
        host.addView(layFlatAuraOverlay, new FrameLayout.LayoutParams(-1, -1));
        windowHost = host;
        setContentView(host);
        host.requestApplyInsets();
        getWindow().setBackgroundDrawable(new ColorDrawable(PAPER));
        updateStatusBar(isDark());
        syncLayFlatAura();

        if (Build.VERSION.SDK_INT >= 33) BackNavigation.update(this);
    }

    private void positionNavPillImmediate() {
        if (navIndicatorPill == null || navBar == null || navTabLinks == null || tab == RULES_PAGE) return;
        int pos = tabPos(tab);
        LinearLayout link = navTabLinks[pos];
        FrameLayout slot = navTabIconSlots[pos];
        if (link == null || slot == null || slot.getWidth() <= 0) return;
        float tx = navBar.getLeft() + link.getLeft() + slot.getLeft();
        float ty = navBar.getTop() + link.getTop() + slot.getTop();
        navIndicatorPill.setTranslationX(tx);
        navIndicatorPill.setTranslationY(ty);
        navIndicatorPill.setScaleX(1f);
        navIndicatorPill.setVisibility(View.VISIBLE);
    }

    private void syncNavBarVisuals(boolean animate) {
        if (navTabLinks == null || tab == RULES_PAGE) return;
        int pos = tabPos(tab);
        for (int i = 0; i < TABS.length; i++) {
            boolean selected = (i == pos);
            int tint = selected ? BLUE : MUTED;
            navTabLinks[i].setContentDescription(TABS[i] + (selected ? "，当前页面" : ""));
            navTabLinks[i].setSelected(selected);
            navTabIcons[i].setColorFilter(tint, android.graphics.PorterDuff.Mode.SRC_IN);
            if (!selected || !animate || RedeemUi.reducedMotion(this)) {
                navTabIcons[i].animate().cancel();
                navTabIcons[i].setScaleX(1f);
                navTabIcons[i].setScaleY(1f);
            }
            navTabLabels[i].setTextColor(tint);
            navTabLabels[i].setTypeface(android.graphics.Typeface.DEFAULT,
                    selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }

        if (navIndicatorPill == null || navBar == null) return;
        if (navPillAnim != null) {
            ValueAnimator old = navPillAnim;
            navPillAnim = null;
            old.cancel();
        }
        LinearLayout targetLink = navTabLinks[pos];
        FrameLayout targetSlot = navTabIconSlots[pos];
        if (targetLink == null || targetSlot == null || navBar.getWidth() <= 0 || targetSlot.getWidth() <= 0) {
            navIndicatorPill.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    navIndicatorPill.getViewTreeObserver().removeOnPreDrawListener(this);
                    if (navPillAnim == null) positionNavPillImmediate();
                    return true;
                }
            });
            return;
        }
        float targetX = navBar.getLeft() + targetLink.getLeft() + targetSlot.getLeft();
        float targetY = navBar.getTop() + targetLink.getTop() + targetSlot.getTop();
        if (!animate || RedeemUi.reducedMotion(this)) {
            navIndicatorPill.setTranslationX(targetX);
            navIndicatorPill.setTranslationY(targetY);
            navIndicatorPill.setScaleX(1f);
            navIndicatorPill.setVisibility(View.VISIBLE);
            return;
        }
        float startX = navIndicatorPill.getVisibility() == View.VISIBLE ? navIndicatorPill.getTranslationX() : targetX;
        float startY = navIndicatorPill.getVisibility() == View.VISIBLE ? navIndicatorPill.getTranslationY() : targetY;
        navIndicatorPill.setVisibility(View.VISIBLE);
        if (Math.abs(targetX - startX) < 1f) {
            navIndicatorPill.setTranslationX(targetX);
            navIndicatorPill.setTranslationY(targetY);
            navIndicatorPill.setScaleX(1f);
        } else {
            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(280L);
            anim.setInterpolator(SILK_STANDARD);
            anim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                navIndicatorPill.setTranslationX(startX + (targetX - startX) * f);
                navIndicatorPill.setTranslationY(startY + (targetY - startY) * f);
                navIndicatorPill.setScaleX(1f + 0.16f * (float) Math.sin(Math.PI * f));
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationCancel(Animator animation) {
                    navIndicatorPill.setScaleX(1f);
                    if (navPillAnim == animation) navPillAnim = null;
                }

                @Override public void onAnimationEnd(Animator animation) {
                    navIndicatorPill.setTranslationX(targetX);
                    navIndicatorPill.setTranslationY(targetY);
                    navIndicatorPill.setScaleX(1f);
                    if (navPillAnim == animation) navPillAnim = null;
                }
            });
            navPillAnim = anim;
            anim.start();
        }
        ImageView activeIcon = navTabIcons[pos];
        activeIcon.animate().cancel();
        activeIcon.setScaleX(0.86f);
        activeIcon.setScaleY(0.86f);
        activeIcon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(SILK_ENTER)
                .start();
    }

    private void animateNavBarVisibility(boolean show) {
        if (navBarHost == null || navSeparator == null) return;
        if (navBarVisAnim != null) {
            ValueAnimator old = navBarVisAnim;
            navBarVisAnim = null;
            old.cancel();
        }
        if (RedeemUi.reducedMotion(this)) {
            int vis = show ? View.VISIBLE : View.GONE;
            navSeparator.setAlpha(1f);
            navSeparator.setVisibility(vis);
            navBarHost.setAlpha(1f);
            navBarHost.setTranslationY(0f);
            navBarHost.setVisibility(vis);
            return;
        }
        final float slidePx = dp(this, 14);
        navBarHost.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        if (show) {
            navSeparator.setAlpha(0f);
            navSeparator.setVisibility(View.VISIBLE);
            navBarHost.setAlpha(0f);
            navBarHost.setTranslationY(slidePx);
            navBarHost.setVisibility(View.VISIBLE);
        }
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(240L);
        anim.setInterpolator(show ? SILK_ENTER : SILK_EXIT);
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            if (show) {
                navSeparator.setAlpha(f);
                navBarHost.setAlpha(f);
                navBarHost.setTranslationY(slidePx * (1f - f));
            } else {
                navSeparator.setAlpha(1f - f);
                navBarHost.setAlpha(1f - f);
                navBarHost.setTranslationY(slidePx * f);
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            private void finish() {
                navBarHost.setLayerType(View.LAYER_TYPE_NONE, null);
                navSeparator.setAlpha(1f);
                navBarHost.setAlpha(1f);
                navBarHost.setTranslationY(0f);
                int vis = show ? View.VISIBLE : View.GONE;
                navSeparator.setVisibility(vis);
                navBarHost.setVisibility(vis);
                if (navBarVisAnim == anim) navBarVisAnim = null;
            }

            @Override public void onAnimationCancel(Animator animation) {
                finish();
            }

            @Override public void onAnimationEnd(Animator animation) {
                finish();
            }
        });
        navBarVisAnim = anim;
        anim.start();
    }

    private void transitionStage(int slideDir, int pageTrans) {
        if (stageHost == null || windowHost == null || !stageHost.isAttachedToWindow()) {
            render();
            return;
        }
        cancelTabTransition();
        final int token = tabTransitionToken;
        final FrameLayout outgoingStage = activeStage;
        final ThemeAtmosphereView outgoingAtmos = themeAtmosphereView;
        if (outgoingAtmos != null) {
            outgoingAtmos.setThemeState(state.effectiveColorTheme(), isDark(), false, false);
        }

        final FrameLayout incomingStage = buildTabStage();
        activeStage = incomingStage;
        redraw();

        incomingStage.setVisibility(View.INVISIBLE);
        stageHost.addView(incomingStage, new FrameLayout.LayoutParams(-1, -1));
        if (pageTrans < 0 && outgoingStage != null) {
            outgoingStage.bringToFront();
        }
        if (Build.VERSION.SDK_INT >= 33) BackNavigation.update(this);
        syncLayFlatAura();

        boolean showNav = tab != RULES_PAGE;
        boolean navVisChanged = navBarHost != null
                && ((showNav && navBarHost.getVisibility() != View.VISIBLE)
                    || (!showNav && navBarHost.getVisibility() == View.VISIBLE));
        if (navVisChanged) {
            animateNavBarVisibility(showNav);
        }
        if (showNav) {
            syncNavBarVisuals(slideDir != 0);
        }

        incomingStage.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                incomingStage.getViewTreeObserver().removeOnPreDrawListener(this);
                if (token != tabTransitionToken || isFinishing() || isDestroyed()) {
                    return true;
                }
                if (RedeemUi.reducedMotion(MainActivity.this)
                        || outgoingStage == null
                        || (slideDir == 0 && pageTrans == 0)) {
                    cleanupStageChildren();
                    return true;
                }

                int w = stageHost.getWidth();
                if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
                final float enterDist;
                final float exitDist;
                final float baseInAlpha;
                final float inAlphaRate;
                final float outAlphaRate;
                final long durationMs;
                final int mode;
                if (slideDir != 0) {
                    mode = 0;
                    enterDist = Math.min(dp(MainActivity.this, 88), w * 0.24f);
                    exitDist = enterDist * 0.55f;
                    baseInAlpha = 0f;
                    inAlphaRate = 1.45f;
                    outAlphaRate = 1.65f;
                    durationMs = 300L;
                } else if (pageTrans > 0) {
                    mode = 1;
                    enterDist = w * 0.30f;
                    exitDist = w * 0.12f;
                    baseInAlpha = 0f;
                    inAlphaRate = 1.50f;
                    outAlphaRate = 1.25f;
                    durationMs = 320L;
                } else {
                    mode = -1;
                    enterDist = w * 0.12f;
                    exitDist = w * 0.32f;
                    baseInAlpha = 0.55f;
                    inAlphaRate = 0.45f;
                    outAlphaRate = 1.35f;
                    durationMs = 280L;
                }

                outgoingStage.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                incomingStage.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                incomingStage.setVisibility(View.VISIBLE);
                applyStageTransitionFrame(mode, slideDir, enterDist, exitDist,
                        baseInAlpha, inAlphaRate, outAlphaRate, incomingStage, outgoingStage, 0f);

                ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
                anim.setDuration(durationMs);
                anim.setInterpolator(SILK_ENTER);
                anim.addUpdateListener(a -> {
                    if (token != tabTransitionToken) return;
                    applyStageTransitionFrame(mode, slideDir, enterDist, exitDist,
                            baseInAlpha, inAlphaRate, outAlphaRate,
                            incomingStage, outgoingStage, (float) a.getAnimatedValue());
                });
                anim.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationCancel(Animator animation) {
                        finishStageTransition(animation, token, outgoingStage, incomingStage);
                    }

                    @Override public void onAnimationEnd(Animator animation) {
                        finishStageTransition(animation, token, outgoingStage, incomingStage);
                    }
                });
                tabTransitionAnim = anim;
                anim.start();
                return true;
            }
        });
    }

    private static void applyStageTransitionFrame(int mode, int slideDir, float enterDist, float exitDist,
                                                  float baseInAlpha, float inAlphaRate, float outAlphaRate,
                                                  FrameLayout incomingStage, FrameLayout outgoingStage, float f) {
        if (mode == 0) {
            incomingStage.setTranslationX(slideDir * enterDist * (1f - f));
            incomingStage.setAlpha(Math.min(1f, f * inAlphaRate));
            outgoingStage.setTranslationX(-slideDir * exitDist * f);
            outgoingStage.setAlpha(Math.max(0f, 1f - f * outAlphaRate));
        } else if (mode > 0) {
            incomingStage.setTranslationX(enterDist * (1f - f));
            incomingStage.setAlpha(Math.min(1f, f * inAlphaRate));
            outgoingStage.setTranslationX(-exitDist * f);
            outgoingStage.setAlpha(Math.max(0f, 1f - f * outAlphaRate));
        } else {
            outgoingStage.setTranslationX(exitDist * f);
            outgoingStage.setAlpha(Math.max(0f, 1f - f * outAlphaRate));
            incomingStage.setTranslationX(-enterDist * (1f - f));
            incomingStage.setAlpha(Math.min(1f, baseInAlpha + inAlphaRate * f));
        }
    }

    private void finishStageTransition(Animator animation, int token,
                                       FrameLayout outgoingStage, FrameLayout incomingStage) {
        if (tabTransitionAnim == animation) tabTransitionAnim = null;
        if (outgoingStage != null) {
            outgoingStage.setLayerType(View.LAYER_TYPE_NONE, null);
            if (outgoingStage.getParent() == stageHost && outgoingStage != activeStage) {
                stageHost.removeView(outgoingStage);
            }
        }
        if (incomingStage != null) {
            incomingStage.setLayerType(View.LAYER_TYPE_NONE, null);
            if (incomingStage == activeStage) {
                incomingStage.setTranslationX(0f);
                incomingStage.setAlpha(1f);
                incomingStage.setVisibility(View.VISIBLE);
            }
        }
        if (token == tabTransitionToken) {
            cleanupStageChildren();
        }
    }

    private static final class BackNavigation {
        static void update(MainActivity activity) {
            var dispatcher = activity.getOnBackInvokedDispatcher();
            boolean needCallback = activity.tab != 0 || activity.activeSpotlight != null;
            if (needCallback && activity.homeBackCallback == null) {
                android.window.OnBackInvokedCallback callback = activity::handleBackPress;
                dispatcher.registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                activity.homeBackCallback = callback;
            } else if (!needCallback && activity.homeBackCallback != null) {
                dispatcher.unregisterOnBackInvokedCallback(
                        (android.window.OnBackInvokedCallback) activity.homeBackCallback);
                activity.homeBackCallback = null;
            }
        }
    }

    private void updateStatusBar(boolean darkBackdrop) {
        applySystemBars(getWindow(), darkBackdrop);
    }

    private void syncLayFlatAura() {
        if (layFlatAuraOverlay == null) return;
        layFlatAuraOverlay.setAuraState(state != null && state.isLayFlatAuraVisible(), resumed, isDark());
    }

    int topInsetPx() {
        return topInset;
    }

    void setAbstinenceParallaxTarget(View target) {
        abstinenceParallaxTarget = target;
    }

    FrameLayout frostedSettingsButton() {
        FrameLayout btn = topBarBtn(R.drawable.ic_settings, INK, "设置", this::openPageSettings);
        btn.setBackground(AbstinenceUi.frostedPillDrawable(this, 12));
        elevate(btn, 4);
        return btn;
    }

    private void syncThemeAtmosphere() {
        if (themeAtmosphereView == null || state == null) return;
        boolean hideAtmos = false;
        themeAtmosphereView.setVisibility(hideAtmos ? View.GONE : View.VISIBLE);
        if (themeAtmosphereView.getLayoutParams() instanceof FrameLayout.LayoutParams lp) {
            int desiredH = topInset + dp(this, 240);
            if (lp.height != desiredH) {
                lp.height = desiredH;
                themeAtmosphereView.setLayoutParams(lp);
            }
        }
        themeAtmosphereView.setThemeState(state.effectiveColorTheme(), isDark(),
                state.themeAtmosphereMotion, resumed && tab != RULES_PAGE && !hideAtmos);
    }

    private void redraw() {
        syncLayFlatAura();
        syncThemeAtmosphere();
        clearHomeRefs();
        pages.removeAllViews();
        boolean edgeToEdge = tab == 0;
        int side = edgeToEdge ? 0 : dp(this, 16);
        int top = edgeToEdge ? 0 : topInset + dp(this, 14);
        int bottom = dp(this, 24);
        pages.setPadding(side, top, side, bottom);
        if (tab == 0) {
            if (homeScrim != null && homeScrim.getLayoutParams() instanceof FrameLayout.LayoutParams lp) {
                int h = topInset + dp(this, 10);
                if (lp.height != h) {
                    lp.height = h;
                    homeScrim.setLayoutParams(lp);
                }
            }
            if (homeFloatingSettings != null && homeFloatingSettings.getLayoutParams() instanceof FrameLayout.LayoutParams lp) {
                int tm = topInset + dp(this, 14);
                if (lp.topMargin != tm) {
                    lp.topMargin = tm;
                    homeFloatingSettings.setLayoutParams(lp);
                }
            }
            if (homeFloatingActions != null && homeFloatingActions.getLayoutParams() instanceof FrameLayout.LayoutParams lp) {
                int tm = topInset + dp(this, 14);
                if (lp.topMargin != tm) {
                    lp.topMargin = tm;
                    homeFloatingActions.setLayoutParams(lp);
                }
                boolean signedIn = state.isSignedIn(FocusState.today());
                homeSignIn.setText(signedIn ? "✓ 已签到" : "签到");
                homeSignIn.setTextColor(signedIn ? INK_SUB : ON_ACCENT);
                homeSignIn.setBackground(touchCard(this, signedIn ? SURFACE_SUBTLE : BLUE,
                        signedIn ? BORDER : blueStroke(), 12));
            }
        }
        lastLogicDate = FocusState.today().toString();
        lastDisciplineSessions = state.totalDisciplineSessions;
        var guard = KeepAliveManager.cachedStatus(this);
        guardState = KeepAliveManager.hasSnapshot() ? guard.guardLabel() : "正在检测";
        lastAccessibilityEnabled = guard.monitoring();
        if (settingsRules != null) {
            settingsRules.removeAllViews();
            renderRules(settingsRules, true);
        }
        switch (tab) {
            case RULES_PAGE -> rules();
            case REDEEM_PAGE -> redeem();
            case ABSTINENCE_PAGE -> abstinence();
            case INSIGHTS_PAGE -> insights();
            default -> home();
        }
        if (resumed && activeSpotlight == null && activeSpotlightKey != null
                && activeSpotlightKey.equals(currentPageGuideKey())
                && !state.isGuideCompleted(activeSpotlightKey)) {
            scheduleOnboardingCheck(80L);
        }
    }

    private int tabPos(int page) {
        for (int i = 0; i < TAB_PAGES.length; i++) if (TAB_PAGES[i] == page) return i;
        return 0;
    }

    private void switchTab(int index) {
        if (tab == index) {
            if (index == ABSTINENCE_PAGE && openedAbstinenceDetailId != null) {
                closeAbstinenceDetail();
            }
            return;
        }
        if (tab == ABSTINENCE_PAGE && index != ABSTINENCE_PAGE) {
            openedAbstinenceDetailId = null;
        }
        activeSpotlightKey = null;
        activeSpotlightStep = 0;
        if (activeSpotlight != null) {
            activeSpotlight.dismissWithoutFinish();
            activeSpotlight = null;
        }
        pendingSubTabDir = 0;
        int slideDir = 0;
        int pageTrans = 0;
        if (index == RULES_PAGE) {
            pageTrans = 1;
        } else if (tab == RULES_PAGE) {
            pageTrans = -1;
        } else {
            slideDir = Integer.compare(tabPos(index), tabPos(tab));
        }
        tab = index;
        haptic(navBar, state.hapticFeedback, HapticKind.NAV);
        transitionStage(slideDir, pageTrans);
        scheduleOnboardingCheck(340L);
    }

    private void openRules() {
        showSettingsRules();
    }

    // =========================================================================
    // TAB 0: 首页 (Control Center Dashboard)
    // =========================================================================
    private void home() {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = FocusState.today();
        FocusState.Day day = state.days.getOrDefault(today.toString(), new FocusState.Day());
        boolean layFlat = state.isLayFlat();

        // 1. Pastel Peach Piggy Bank Hero Stage
        FrameLayout piggyStage = new FrameLayout(this);
        piggyStage.setClipChildren(false);
        piggyStage.setClipToPadding(false);
        piggyStage.setPadding(dp(this, 16), topInset + dp(this, 52), dp(this, 16), dp(this, 6));
        homePiggyBank = new PiggyBankView(this);
        homePiggyBank.setAppearance(state.equippedPiggySkin);
        homePiggyBank.setVaultCapacityMinutes(state.vaultCapacityMinutes());
        long capMs = Math.max(1L, state.vaultCapacityMs());
        float vaultRatio = Math.min(1f, (float) state.vaultMs / capMs);
        if (lastPiggyRatio < 0f) {
            homePiggyBank.setProgress(vaultRatio, false);
        } else {
            homePiggyBank.setProgress(lastPiggyRatio, false);
            if (Math.abs(vaultRatio - lastPiggyRatio) > 0.0005f) {
                homePiggyBank.setProgress(vaultRatio, true);
            }
        }
        lastPiggyRatio = vaultRatio;
        homePiggyBank.setVaultMinutes(state.vaultMs);
        homePiggyBank.setVaultCollapsed(state.vaultCardCollapsed);
        homePiggyBank.setOnClickListener(v -> toggleVaultCardIntoPiggy());
        piggyStage.addView(homePiggyBank,
                new FrameLayout.LayoutParams(dp(this, 228), dp(this, 152), Gravity.CENTER));
        pages.addView(piggyStage, -1, -2);

        LinearLayout content = column(this);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        content.setPadding(dp(this, 16), dp(this, 4), dp(this, 16), 0);
        homeContentRoot = content;
        pages.addView(content, -1, -2);

        // 2. Hero Card: 时间储蓄罐 (Blue/Sage/Sakura normally, Orange in 放纵模式, Purple when 躺平模式 is active; sucks into piggy when collapsed)
        LinearLayout vaultCard = column(this);
        vaultCard.setBackground(gradientBg(this, heroStart(), heroEnd(), 22));
        vaultCard.setPadding(dp(this, 18), dp(this, 16), dp(this, 18), dp(this, 16));
        elevate(vaultCard, 5);

        LinearLayout vaultTop = row(this);
        homeVaultBig = text(this, shortMinutes(state.vaultMs), 34, ON_ACCENT, true);
        vaultTop.addView(homeVaultBig);
        space(vaultTop, 6);
        TextView vaultUnit = text(this, "分钟已存", 13, PALE, false);
        weight(vaultTop, vaultUnit);

        LinearLayout vaultTag = row(this);
        vaultTag.setBackground(touch(this, 0x26ffffff, 10));
        vaultTag.setPadding(dp(this, 10), dp(this, 5), dp(this, 10), dp(this, 5));
        vaultTag.setContentDescription("查看储蓄罐规则与卡牌详情");
        vaultTag.addView(text(this, layFlat ? "躺平 · 储蓄冻结" : "上限 " + state.vaultCapacityMinutes() + " 分 · 不清零",
                11, ON_ACCENT, false));
        space(vaultTag, 4);
        vaultTag.addView(iconView(this, R.drawable.ic_info, 12, ON_ACCENT));
        vaultTag.setOnClickListener(v -> {
            tapHaptic(v);
            showVaultInfoDialog();
        });
        vaultTop.addView(vaultTag);
        vaultCard.addView(vaultTop);
        gap(vaultCard, 14);

        int withdrawInk = switch (colorTheme()) {
            case FocusState.PALETTE_SAGE -> 0xff4e754d;
            case FocusState.PALETTE_SAKURA -> 0xffa64d69;
            case FocusState.PALETTE_INDULGENT -> 0xffad530b;
            case FocusState.PALETTE_LAY_FLAT -> 0xff5b3fd6;
            case FocusState.PALETTE_JOURNAL -> 0xff9b5d2e;
            case FocusState.PALETTE_AURORA -> 0xff0e8a8c;
            case FocusState.PALETTE_STUDY -> 0xffb47824;
            default -> BLUE;
        };
        LinearLayout vaultBtns = row(this);
        RedeemUi.Pressable3DButton depositBtn = new RedeemUi.Pressable3DButton(this, 38, 13, 13, 8, R.drawable.ic_deposit);
        depositBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "存入 " + state.vaultStepMinutes + " 分");
        depositBtn.setEnabledColors(
                switch (colorTheme()) {
                    case FocusState.PALETTE_SAGE -> 0xff94b48d;
                    case FocusState.PALETTE_SAKURA -> 0xffcb6f8a;
                    case FocusState.PALETTE_INDULGENT -> 0xffd16d16;
                    case FocusState.PALETTE_LAY_FLAT -> 0xff7659ea;
                    case FocusState.PALETTE_JOURNAL -> 0xffc17d47;
                    case FocusState.PALETTE_AURORA -> 0xff1ea1a4;
                    case FocusState.PALETTE_STUDY -> 0xffc9892e;
                    default -> 0xff397ce8;
                },
                switch (colorTheme()) {
                    case FocusState.PALETTE_SAGE -> 0xff3c5f3b;
                    case FocusState.PALETTE_SAKURA -> 0xff873953;
                    case FocusState.PALETTE_INDULGENT -> 0xff8f4104;
                    case FocusState.PALETTE_LAY_FLAT -> 0xff4832ae;
                    case FocusState.PALETTE_JOURNAL -> 0xff9b5d2e;
                    case FocusState.PALETTE_AURORA -> 0xff0d7477;
                    case FocusState.PALETTE_STUDY -> 0xff9b6318;
                    default -> 0xff0948a8;
                },
                isSageTheme() ? 0xff203621 : ON_ACCENT);
        depositBtn.setActionListener(() -> {
            if (state.isLayFlat()) {
                haptic(depositBtn, state.hapticFeedback, HapticKind.REJECT);
                toast("躺平模式期间储蓄罐时长保持不变，" + FocusState.resetLabel() + "恢复");
                return;
            }
            long nowClick = System.currentTimeMillis();
            if (state.isVaultFull()) {
                haptic(depositBtn, state.hapticFeedback, HapticKind.REJECT);
                toast("时间储蓄罐已达 " + state.vaultCapacityMinutes() + " 分钟上限，可在时间商店扩容");
                return;
            }
            long moved = state.depositToVault(state.vaultStepMinutes * FocusState.MINUTE,
                    nowClick, ZoneId.systemDefault());
            if (moved > 0) {
                haptic(depositBtn, state.hapticFeedback, HapticKind.CONFIRM);
                TimerReceiver.changed(this);
                updateHomeLive();
                if (homePiggyBank != null) homePiggyBank.playDepositBurst();
                if (redeemAnimOverlay != null && homePiggyBank != null) {
                    redeemAnimOverlay.playBurst(depositBtn, homePiggyBank, "+" + duration(moved),
                            BLUE, state.equippedRedeemEffect);
                }
                toast(state.isVaultFull()
                        ? "已存入 " + duration(moved) + "，储蓄罐已满 " + state.vaultCapacityMinutes() + " 分钟"
                        : "已存入 " + duration(moved) + " 到时间储蓄罐");
            } else {
                haptic(depositBtn, state.hapticFeedback, HapticKind.REJECT);
                toast("当前可用时长不足，先开启自律模式或打卡赚取时间吧");
            }
        });

        RedeemUi.Pressable3DButton withdrawBtn = new RedeemUi.Pressable3DButton(this, 38, 13, 13, 8, R.drawable.ic_withdraw);
        boolean withdrawLocked = state.isRuleLocked(RuleLock.Item.VAULT_WITHDRAW, now);
        withdrawBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED,
                withdrawLocked ? "只存不取" : "提取 " + state.vaultStepMinutes + " 分");
        withdrawBtn.setEnabledColors(ON_ACCENT,
                switch (colorTheme()) {
                    case FocusState.PALETTE_SAGE -> 0xffc2d6b6;
                    case FocusState.PALETTE_SAKURA -> 0xffe8b7c6;
                    case FocusState.PALETTE_INDULGENT -> 0xfff0c8a0;
                    case FocusState.PALETTE_LAY_FLAT -> 0xffb6a7f2;
                    case FocusState.PALETTE_JOURNAL -> 0xffe3ceb5;
                    case FocusState.PALETTE_AURORA -> 0xffb4e0e2;
                    case FocusState.PALETTE_STUDY -> 0xffe6d2b0;
                    default -> 0xff9cb9eb;
                },
                withdrawInk);
        if (withdrawLocked) {
            withdrawBtn.setIcon(R.drawable.ic_lock);
            withdrawBtn.setEnabledColors(SURFACE_SUBTLE, BORDER, MUTED);
        }
        withdrawBtn.setActionListener(() -> {
            if (RuleLockUi.rejectIfLocked(this, state, RuleLock.Item.VAULT_WITHDRAW)) return;
            if (state.isLayFlat()) {
                haptic(withdrawBtn, state.hapticFeedback, HapticKind.REJECT);
                toast("躺平模式期间储蓄罐时长保持不变，" + FocusState.resetLabel() + "恢复");
                return;
            }
            long moved = state.withdrawFromVault(state.vaultStepMinutes * FocusState.MINUTE,
                    System.currentTimeMillis(), ZoneId.systemDefault());
            if (moved > 0) {
                haptic(withdrawBtn, state.hapticFeedback, HapticKind.CONFIRM);
                TimerReceiver.changed(this);
                updateHomeLive();
                if (homePiggyBank != null) homePiggyBank.playWithdrawRipple();
                toast("已提取 " + duration(moved) + " 到今日可用时长");
            } else {
                haptic(withdrawBtn, state.hapticFeedback, HapticKind.REJECT);
                toast("时间储蓄罐为空，先存入一些储备时长吧");
            }
        });

        weight(vaultBtns, depositBtn);
        space(vaultBtns, 10);
        weight(vaultBtns, withdrawBtn);
        vaultCard.addView(vaultBtns);
        homeVaultCard = vaultCard;
        homeVaultWrap = new FrameLayout(this);
        homeVaultWrap.setClipChildren(false);
        homeVaultWrap.setClipToPadding(false);
        homeVaultWrap.setPadding(0, 0, 0, dp(this, 12));
        homeVaultWrap.addView(vaultCard, new FrameLayout.LayoutParams(-1, -2));
        homeVaultWrap.setVisibility(state.vaultCardCollapsed ? View.GONE : View.VISIBLE);
        content.addView(homeVaultWrap, new LinearLayout.LayoutParams(-1, -2));

        if (state.isRuleLockActive(now)) {
            homeRuleLockBanner = ruleLockEntry(true, now, zone);
            content.addView(homeRuleLockBanner);
            gap(content, 12);
        }

        // 3. 可用时长 & 限制应用卡 (Becomes countdown to 04:00 reset during 躺平模式)
        LinearLayout budgetCard = surfaceCard();
        LinearLayout budgetTop = row(this);
        LinearLayout creditTap = row(this);
        if (layFlat) {
            long remReset = Math.max(0L, FocusState.nextResetMs(now, zone) - now);
            homeCreditBig = text(this, formatHmsCountdown(remReset), 23, PURPLE, true);
            homeCreditBig.setFontFeatureSettings("tnum");
            homeCreditUnit = text(this, "后重置恢复", 12, INK_SUB, false);
        } else {
            homeCreditBig = text(this, shortMinutes(state.creditMs), 32, BLUE, true);
            homeCreditBig.setFontFeatureSettings("tnum");
            homeCreditUnit = text(this, "分钟可用", 13, INK_SUB, false);
        }
        creditTap.addView(homeCreditBig);
        space(creditTap, 5);
        creditTap.addView(homeCreditUnit);
        space(creditTap, 6);
        homeCreditEditIcon = iconView(this, R.drawable.ic_edit, 14, MUTED);
        homeCreditEditIcon.setVisibility(layFlat ? View.GONE : View.VISIBLE);
        creditTap.addView(homeCreditEditIcon);
        creditTap.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showBudgetDetailSheet(this, state, this::changed, () -> {
                ruleCategory = 1;
                openRules();
            });
        });
        budgetTop.addView(creditTap);

        View spacer = new View(this);
        budgetTop.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        List<String> limitedPkgs = packagesForCategory(FocusState.Category.LIMITED);
        LinearLayout stripWrap = row(this);
        if (limitedPkgs.isEmpty()) {
            TextView addHint = text(this, "＋ 添加受限应用", 12, BLUE, true);
            addHint.setBackground(shape(this, BLUE_SOFT, 10));
            addHint.setPadding(dp(this, 10), dp(this, 5), dp(this, 10), dp(this, 5));
            stripWrap.addView(addHint);
        } else {
            int showCount = Math.min(5, limitedPkgs.size());
            for (int i = 0; i < showCount; i++) {
                stripWrap.addView(appIcon(this, limitedPkgs.get(i), 26, 7));
                if (i + 1 < showCount) space(stripWrap, 4);
            }
            if (limitedPkgs.size() > 5) {
                space(stripWrap, 4);
                stripWrap.addView(text(this, "+" + (limitedPkgs.size() - 5), 11, MUTED, true));
            }
        }
        stripWrap.setOnClickListener(v -> {
            tapHaptic(v);
            ruleCategory = 1;
            openRules();
        });
        budgetTop.addView(stripWrap);
        budgetCard.addView(budgetTop);
        gap(budgetCard, 8);

        LinearLayout budgetSub = row(this);
        homeLimitedSub = text(this, layFlat
                ? "躺平模式 · 受限额度放开，今日暂停兑换"
                : "今日已使用 " + duration(day.limitedMs), 12, MUTED, false);
        weight(budgetSub, homeLimitedSub);
        resetHint = text(this, layFlat ? FocusState.resetLabel() + "恢复"
                : limitedPkgs.isEmpty() ? "尚未设置限制" : "共限制 " + limitedPkgs.size() + " 个应用",
                12, layFlat ? PURPLE : MUTED, layFlat);
        budgetSub.addView(resetHint);
        budgetCard.addView(budgetSub);
        budgetCard.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showBudgetDetailSheet(this, state, this::changed, () -> {
                ruleCategory = 1;
                openRules();
            });
        });
        pendingHint = text(this, "", 13, BLUE, true);
        pendingHint.setMinimumHeight(dp(this, 42));
        pendingHint.setGravity(Gravity.CENTER_VERTICAL);
        pendingHint.setOnClickListener(v -> {
            tapHaptic(v);
            if (state.redeemSummary(System.currentTimeMillis(), ZoneId.systemDefault()).totalMs() > 0)
                switchTab(REDEEM_PAGE);
            else confirmDisciplineStart(0, this::openStartedTimer);
        });
        budgetCard.addView(pendingHint);
        homeBudgetCard = budgetCard;
        content.addView(budgetCard);
        gap(content, 10);

        if (!guardState.equals("守护正常")) {
            LinearLayout warning = row(this);
            warning.setMinimumHeight(dp(this, 46));
            warning.setPadding(dp(this, 14), 0, dp(this, 14), 0);
            warning.setBackground(touch(this, AMBER_SOFT, 15));
            warning.addView(iconView(this, R.drawable.ic_shield, 18, AMBER));
            space(warning, 8);
            weight(warning, text(this, guardState, 13, INK, true));
            warning.addView(text(this, "检查守护 ›", 13, AMBER, true));
            warning.setOnClickListener(v -> openGuard());
            content.addView(warning);
            gap(content, 10);
        }
        backupHint = text(this, "上次备份失败，查看原因并重试 ›", 13, RED, true);
        backupHint.setMinimumHeight(dp(this, 46));
        backupHint.setGravity(Gravity.CENTER);
        backupHint.setVisibility(View.GONE);
        backupHint.setOnClickListener(v -> backupUi.showSettings(this::refreshSettings));
        content.addView(backupHint);

        // 4. 目的模式卡 (Purpose Mode)
        LinearLayout soberCard = surfaceCard();
        LinearLayout soberRow = row(this);
        soberRow.addView(iconBadge(this, R.drawable.ic_target, CYAN_SOFT, CYAN, 40, 20, 12));
        space(soberRow, 12);
        LinearLayout soberCopy = column(this);
        LinearLayout soberTitleLine = row(this);
        soberTitleLine.addView(text(this, "目的模式", 15, INK, true));
        space(soberTitleLine, 2);
        soberTitleLine.addView(infoIcon(this, "目的模式",
                "期间可用所选应用，仅按受限目标应用的实际使用扣费。"));
        space(soberTitleLine, 6);
        homeSoberBadge = text(this, "", 11, MUTED, true);
        homeSoberBadge.setPadding(dp(this, 8), dp(this, 3), dp(this, 8), dp(this, 3));
        soberTitleLine.addView(homeSoberBadge);
        soberCopy.addView(soberTitleLine);
        homeSoberSub = text(this, "", 12, MUTED, false);
        LinearLayout.LayoutParams soberSubLp = new LinearLayout.LayoutParams(-2, -2);
        soberSubLp.topMargin = dp(this, 3);
        soberCopy.addView(homeSoberSub, soberSubLp);
        weight(soberRow, soberCopy);

        homeSoberSwitch = new SwitchView(this, state.soberActive(now));
        homeSoberSwitch.setContentDescription("开关目的模式");
        homeSoberSwitch.setOnToggleListener(on -> {
            long t = System.currentTimeMillis();
            homeSoberSwitch.setChecked(state.soberActive(t), false);
            if (state.soberActive(t)) updateSoberTimer(t);
            else SoberModeUi.showSetup(this, state, this::soberChanged);
        });
        soberRow.addView(homeSoberSwitch);
        soberCard.addView(soberRow);
        soberCard.setOnClickListener(v -> homeSoberSwitch.performClick());
        content.addView(soberCard);
        gap(content, 10);

        // 5. 自律模式卡 (Home permanent entry without redeem button or accordion collapse)
        homeDisciplineCardView = homeDisciplineCard();
        content.addView(homeDisciplineCardView);
        gap(content, 12);

        updateHomeLive();
    }

    private void showVaultInfoDialog() {
        String chestNote = state.hasPendingIndulgentReward()
                ? " · 待领宝箱 " + state.pendingIndulgentRewards + " 个" : "";
        String cardSummary = "放纵卡 " + state.indulgentPasses + "/" + FocusState.MAX_INDULGENT_CARDS
                + " 张 · 躺平卡 " + state.layFlatCards + "/" + FocusState.MAX_LAY_FLAT_CARDS + " 张" + chestNote;
        String progressInfo = "正常模式自律进度 " + state.indulgentTrackProgressDays() + " / "
                + FocusState.INDULGENT_UNLOCK_DAYS + " 天（满 3 天解锁宝箱）";
        infoDialog(this, R.drawable.ic_info, BLUE_SOFT, BLUE,
                "时间储蓄罐 · " + shortMinutes(state.vaultMs) + " / " + state.vaultCapacityMinutes() + " 分钟",
                "储蓄罐内时长每日凌晨 04:00 不清零，当前上限 " + state.vaultCapacityMinutes()
                        + " 分钟（可在时间商店使用储蓄扩容卡提升至 " + FocusState.MAX_VAULT_MINUTES + " 分钟）。\n\n"
                        + cardSummary + "\n" + progressInfo,
                "知道了");
    }

    private void toggleVaultCardIntoPiggy() {
        if (homeVaultWrap == null || homeVaultCard == null || homePiggyBank == null) return;
        boolean collapse = !state.vaultCardCollapsed;
        state.vaultCardCollapsed = collapse;
        FocusStore.get(this).save();
        homePiggyBank.setVaultCollapsed(collapse);
        cancelVaultToggleAnimator();

        if (collapse) {
            tapHaptic(homePiggyBank);
            homePiggyBank.playDepositBurst();
        } else {
            tapHaptic(homePiggyBank);
            homePiggyBank.playWithdrawRipple();
        }

        if (RedeemUi.reducedMotion(this)) {
            homeVaultCard.setScaleX(1f);
            homeVaultCard.setScaleY(1f);
            homeVaultCard.setTranslationY(0f);
            homeVaultCard.setAlpha(1f);
            homeVaultWrap.getLayoutParams().height = LinearLayout.LayoutParams.WRAP_CONTENT;
            homeVaultWrap.setVisibility(collapse ? View.GONE : View.VISIBLE);
            homeVaultWrap.requestLayout();
            return;
        }

        int widthSpec = View.MeasureSpec.makeMeasureSpec(
                homeContentRoot != null && homeContentRoot.getWidth() > 0
                        ? Math.max(1, homeContentRoot.getWidth()
                                - homeContentRoot.getPaddingLeft() - homeContentRoot.getPaddingRight())
                        : Math.max(1, getResources().getDisplayMetrics().widthPixels - dp(this, 32)),
                View.MeasureSpec.EXACTLY);
        int hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        homeVaultCard.measure(widthSpec, hSpec);
        int fullH = Math.max(dp(this, 80), homeVaultCard.getMeasuredHeight() + homeVaultWrap.getPaddingBottom());

        int[] piggyLoc = new int[2];
        int[] wrapLoc = new int[2];
        homePiggyBank.getLocationInWindow(piggyLoc);
        homeVaultWrap.getLocationInWindow(wrapLoc);
        float dy = piggyLoc[0] != 0 || piggyLoc[1] != 0 || wrapLoc[0] != 0 || wrapLoc[1] != 0
                ? (piggyLoc[1] + homePiggyBank.getHeight() * 0.56f) - wrapLoc[1]
                : -dp(this, 96);
        if (dy > -dp(this, 40)) dy = -dp(this, 96);
        final float suckDy = dy;

        homeVaultWrap.setVisibility(View.VISIBLE);
        int curH = homeVaultWrap.getHeight() > 0 ? Math.min(fullH, homeVaultWrap.getHeight())
                : (collapse ? fullH : 0);
        final int fromH = collapse ? curH : 0;
        final int toH = collapse ? 0 : fullH;
        final float fromScale = collapse ? Math.max(0.14f, homeVaultCard.getScaleX()) : 0.14f;
        final float toScale = collapse ? 0.10f : 1f;
        final float fromTy = collapse ? homeVaultCard.getTranslationY() : suckDy;
        final float toTy = collapse ? suckDy : 0f;
        final float fromAlpha = collapse ? homeVaultCard.getAlpha() : 0f;
        final float toAlpha = collapse ? 0f : 1f;

        if (!collapse) {
            homeVaultWrap.getLayoutParams().height = fromH;
            homeVaultCard.setScaleX(fromScale);
            homeVaultCard.setScaleY(fromScale);
            homeVaultCard.setTranslationY(fromTy);
            homeVaultCard.setAlpha(fromAlpha);
            homeVaultWrap.requestLayout();
        }

        homeVaultCard.setPivotX(Math.max(1f, (homeVaultCard.getWidth() > 0
                ? homeVaultCard.getWidth() : homeVaultCard.getMeasuredWidth()) * 0.5f));
        homeVaultCard.setPivotY(0f);

        AccelerateInterpolator accel = new AccelerateInterpolator(1.4f);
        DecelerateInterpolator decel = new DecelerateInterpolator(1.6f);
        OvershootInterpolator pop = new OvershootInterpolator(1.1f);
        final boolean[] cancelled = {false};

        vaultToggleAnimator = ValueAnimator.ofFloat(0f, 1f);
        vaultToggleAnimator.setDuration(collapse ? 340L : 360L);
        vaultToggleAnimator.addUpdateListener(anim -> {
            if (homeVaultWrap == null || homeVaultCard == null) return;
            float f = (float) anim.getAnimatedValue();
            float k = collapse ? accel.getInterpolation(f) : decel.getInterpolation(f);
            float scK = collapse ? k : pop.getInterpolation(f);

            int nextH = Math.max(0, Math.min(fullH, Math.round(fromH + (toH - fromH) * k)));
            homeVaultWrap.getLayoutParams().height = nextH;
            homeVaultWrap.requestLayout();

            float sc = fromScale + (toScale - fromScale) * scK;
            homeVaultCard.setScaleX(sc);
            homeVaultCard.setScaleY(sc);
            homeVaultCard.setTranslationY(fromTy + (toTy - fromTy) * k);
            homeVaultCard.setAlpha(Math.max(0f, Math.min(1f, fromAlpha + (toAlpha - fromAlpha) * k)));
        });
        vaultToggleAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationCancel(Animator animation) {
                cancelled[0] = true;
            }

            @Override public void onAnimationEnd(Animator animation) {
                if (vaultToggleAnimator == animation) vaultToggleAnimator = null;
                if (cancelled[0] || homeVaultWrap == null || homeVaultCard == null) return;
                homeVaultCard.setScaleX(1f);
                homeVaultCard.setScaleY(1f);
                homeVaultCard.setTranslationY(0f);
                homeVaultCard.setAlpha(1f);
                homeVaultWrap.getLayoutParams().height = LinearLayout.LayoutParams.WRAP_CONTENT;
                homeVaultWrap.setVisibility(collapse ? View.GONE : View.VISIBLE);
                homeVaultWrap.requestLayout();
            }
        });
        vaultToggleAnimator.start();
    }

    // =========================================================================
    // TAB: 兑换 (Redeem & Time Earning)
    // =========================================================================
    // TAB 4: 兑换 (Time Voucher, 3D Pressable Buttons & Compact Accordions)
    // =========================================================================
    private void redeem() {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = FocusState.today();
        FocusState.Day day = state.days.getOrDefault(today.toString(), new FocusState.Day());
        FocusState.RedeemSummary summary = state.redeemSummary(now, zone);

        LinearLayout redeemHeader = row(this);
        TextView h = text(this, "兑换", 26, INK, true);
        if (Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        weight(redeemHeader, h);

        redeemHeaderTimerPill = text(this, "00:00", 12, INK_SUB, true);
        redeemHeaderTimerPill.setSingleLine(true);
        redeemHeaderTimerPill.setFontFeatureSettings("tnum");
        redeemHeaderTimerPill.setBackground(touchCard(this, SURFACE_SUBTLE, BORDER, 11));
        redeemHeaderTimerPill.setPadding(dp(this, 10), dp(this, 6), dp(this, 10), dp(this, 6));
        redeemHeaderTimerPill.setVisibility(View.GONE);
        redeemHeaderTimerPill.setOnClickListener(v -> {
            tapHaptic(v);
            openStartedTimer();
        });
        boolean layFlat = state.rateMode == FocusState.RateMode.LAY_FLAT;
        boolean indulgent = state.rateMode == FocusState.RateMode.INDULGENT;
        boolean chestReady = state.canClaimIndulgentReward();
        int pillBg = layFlat ? PURPLE_SOFT : (indulgent || chestReady) ? AMBER_SOFT : CARD;
        int pillStroke = layFlat ? PURPLE : (indulgent || chestReady) ? AMBER : BORDER;
        int pillTint = layFlat ? PURPLE : (indulgent || chestReady) ? AMBER : INK;
        int iconTint = layFlat ? PURPLE : (indulgent || chestReady) ? AMBER : INK_SUB;
        LinearLayout ratePill = row(this);
        ratePill.setBackground(touchCard(this, pillBg, pillStroke, 12));
        ratePill.setPadding(dp(this, 11), dp(this, 7), dp(this, 11), dp(this, 7));
        ratePill.addView(iconView(this, R.drawable.ic_tune, 14, iconTint));
        space(ratePill, 5);
        TextView ratePillTv = text(this, chestReady ? state.rateMode.label + " · 宝箱" : state.rateMode.label,
                12, pillTint, true);
        ratePillTv.setSingleLine(true);
        ratePill.addView(ratePillTv);
        ratePill.setMinimumHeight(dp(this, 34));
        ratePill.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showRateSettings(this, state, this::changed);
        });
        redeemHeader.addView(ratePill);
        space(redeemHeader, 8);
        redeemHeader.addView(pageSettingsButton(), dp(this, 38), dp(this, 38));
        pages.addView(redeemHeader);
        LinearLayout.LayoutParams timerPillParams = new LinearLayout.LayoutParams(-2, -2);
        timerPillParams.gravity = Gravity.END;
        timerPillParams.topMargin = dp(this, 8);
        pages.addView(redeemHeaderTimerPill, timerPillParams);
        gap(pages, 10);

        // Top Time Voucher card (#E6EEFC in light mode, ticket cutouts + dashed line + gold 3D button)
        RedeemUi.TicketCardLayout voucher = new RedeemUi.TicketCardLayout(this);
        voucher.setPadding(dp(this, 20), dp(this, 15), dp(this, 20), dp(this, 13));

        LinearLayout voucherTop = row(this);
        LinearLayout voucherLeft = column(this);
        voucherLeft.addView(text(this, "当前可兑换时间", 13, RedeemUi.voucherTitleInk(), true));
        gap(voucherLeft, 3);

        LinearLayout numRow = row(this);
        numRow.setGravity(Gravity.BOTTOM);
        long claimableMin = summary.totalMs() / FocusState.MINUTE;
        long earnedMin = day.exchangeEarnedMinutes();
        displayedVoucherClaimableMin = claimableMin;
        displayedVoucherEarnedMin = earnedMin;

        redeemVoucherAmountTv = text(this, String.valueOf(claimableMin), 36, RedeemUi.voucherBigInk(), true);
        redeemVoucherAmountTv.setFontFeatureSettings("tnum");
        redeemVoucherAmountTv.setIncludeFontPadding(false);
        numRow.addView(redeemVoucherAmountTv);
        space(numRow, 6);
        TextView unitTv = text(this, "分钟", 14, RedeemUi.voucherTitleInk(), true);
        unitTv.setPadding(0, 0, 0, dp(this, 4));
        numRow.addView(unitTv);
        voucherLeft.addView(numRow);
        gap(voucherLeft, 4);

        redeemVoucherEarnedTv = text(this, "今日已兑换 " + earnedMin + " 分钟", 12, RedeemUi.voucherSubInk(), false);
        redeemVoucherEarnedTv.setFontFeatureSettings("tnum");
        voucherLeft.addView(redeemVoucherEarnedTv);
        weight(voucherTop, voucherLeft);
        space(voucherTop, 12);

        redeemVoucherCoin = new RedeemUi.RedeemCoinView(this);
        voucherTop.addView(redeemVoucherCoin, dp(this, 74), dp(this, 74));
        voucher.addView(voucherTop);

        View perfSpacer = new View(this);
        perfSpacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        voucher.addView(perfSpacer, -1, dp(this, 20));
        voucher.setPerforationView(perfSpacer);

        redeemOneClickBtn = new RedeemUi.Pressable3DButton(this, 44, 14, 15, 16, true);
        redeemOneClickBtn.setActionListener(this::handleOneClickRedeem);
        voucher.addView(redeemOneClickBtn, -1, -2);
        gap(voucher, 8);

        redeemVoucherCaptionTv = text(this, "", 12, RedeemUi.voucherSubInk(), false);
        redeemVoucherCaptionTv.setGravity(Gravity.CENTER);
        voucher.addView(redeemVoucherCaptionTv, -1, -2);
        redeemVoucherGuideTarget = voucher;
        pages.addView(voucher);
        gap(pages, 13);
        pages.addView(redeemStoreCard());
        gap(pages, 13);

        LinearLayout sectionHead = row(this);
        weight(sectionHead, text(this, "时间获取", 17, INK, true));
        redeemToggleAllBtn = text(this, "全部展开", 13, MUTED, true);
        redeemToggleAllBtn.setSingleLine(true);
        redeemToggleAllBtn.setPadding(dp(this, 8), dp(this, 4), dp(this, 4), dp(this, 4));
        redeemToggleAllBtn.setOnClickListener(v -> toggleAllRedeemAccordions(v));
        sectionHead.addView(redeemToggleAllBtn);
        pages.addView(sectionHead);
        gap(pages, 8);

        redeemAccordions.clear();
        redeemCardBtns.clear();
        learningRedeemedLabel = null;
        wakeTopStatusLabel = null;
        wakeScheduleLabel = null;
        wakeWeekWrap = null;
        lastWakeWeekKey = null;
        restCard = null;
        redeemCardSubs.clear();

        if (!state.hiddenCards.contains("apps")) {
            View c = homeAppsCard(day);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = c;
            pages.addView(c);
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains("timer")) {
            View c = homeTimerCard(now, day);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = c;
            pages.addView(c);
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains(ScreenRest.KEY)) {
            restCard = new ScreenRestUi(this, state, this::openGuard, this::changed);
            var button = buildRedeemActionBtn(ScreenRest.KEY, () ->
                    handleSingleRedeemClaim(ScreenRest.KEY, redeemCardBtns.get(ScreenRest.KEY), state::claimRest, null));
            View card = wrapRedeemAccordionCard(ScreenRest.KEY, R.drawable.ic_moon, PURPLE_SOFT, PURPLE,
                    "息屏奖励", restCard.subtitle, button, restCard.body, null);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = card;
            pages.addView(card);
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains("sleep")) {
            View c = homeSleepCard(today);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = c;
            pages.addView(c);
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains("wake")) {
            pages.addView(earlyWakeCard(now, zone));
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains(AreaCheckIn.CARD_KEY)) {
            pages.addView(areaCheckInCard(now, zone));
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains("todos")) {
            View c = homeTodoCard(today, day);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = c;
            pages.addView(c);
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains("habits")) {
            View c = homeAbstinenceCard(now);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = c;
            pages.addView(c);
            gap(pages, 10);
        }
        if (!state.hiddenCards.contains("steps")) {
            View c = homeStepCard(today, day);
            if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = c;
            pages.addView(c);
            gap(pages, 10);
        }
        syncToggleAllLabel();

        LinearLayout manageBtn = row(this);
        manageBtn.setGravity(Gravity.CENTER);
        manageBtn.setBackground(touchCard(this, CARD, BORDER, 16));
        manageBtn.setMinimumHeight(dp(this, 48));
        manageBtn.addView(iconView(this, R.drawable.ic_settings, 16, INK_SUB));
        space(manageBtn, 7);
        manageBtn.addView(text(this, "兑换页管理", 14, INK, true));
        manageBtn.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showCardManager(this, state, this::changed);
        });
        if (redeemCardsGuideTarget == null) redeemCardsGuideTarget = manageBtn;
        pages.addView(manageBtn);

        updateHomeLive();
    }

    private void toggleAllRedeemAccordions(View v) {
        if (redeemAccordions.isEmpty()) return;
        tapHaptic(v);
        boolean allExpanded = true;
        for (RedeemUi.AccordionHandle h : redeemAccordions) {
            if (!h.expanded) {
                allExpanded = false;
                break;
            }
        }
        boolean target = !allExpanded;
        for (RedeemUi.AccordionHandle h : redeemAccordions) {
            h.setExpanded(target, true);
            if (target) state.expandedRedeemCards.add(h.key);
            else state.expandedRedeemCards.remove(h.key);
        }
        FocusStore.get(this).save();
        syncToggleAllLabel();
    }

    private void syncToggleAllLabel() {
        if (redeemToggleAllBtn == null) return;
        if (redeemAccordions.isEmpty()) {
            redeemToggleAllBtn.setVisibility(View.GONE);
            return;
        }
        redeemToggleAllBtn.setVisibility(View.VISIBLE);
        boolean allExpanded = true;
        for (RedeemUi.AccordionHandle h : redeemAccordions) {
            if (!h.expanded) {
                allExpanded = false;
                break;
            }
        }
        setTextIfChanged(redeemToggleAllBtn, allExpanded ? "全部收起" : "全部展开");
    }

    private RedeemUi.Pressable3DButton buildRedeemActionBtn(String key, Runnable action) {
        RedeemUi.Pressable3DButton btn = new RedeemUi.Pressable3DButton(this, 36, 11, 13, 8, false);
        btn.setActionListener(action);
        redeemCardBtns.put(key, btn);
        return btn;
    }

    private void handleOneClickRedeem() {
        if (redeemClaimInFlight) return;
        if (state.isLayFlat()) {
            haptic(redeemOneClickBtn, state.hapticFeedback, HapticKind.REJECT);
            toast("躺平模式当日无法兑换时间，" + FocusState.resetLabel() + "恢复");
            return;
        }
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        FocusState.RedeemSummary before = state.redeemSummary(now, zone);
        long beforeClaimableMin = before.totalMs() / FocusState.MINUTE;
        long beforeEarnedMin = state.day(FocusState.logicDate(now, zone).toString()).exchangeEarnedMinutes();

        FocusState.ClaimAllResult result = state.claimAllRedeemable(now, zone);
        if (result.totalMs() <= 0L) {
            haptic(redeemOneClickBtn, state.hapticFeedback, HapticKind.REJECT);
            toast("暂无可兑换时间，先完成正向行为吧");
            updateHomeLive();
            return;
        }
        List<RedeemUi.Pressable3DButton> hitBtns = new ArrayList<>();
        if (result.learningMs() > 0L && redeemCardBtns.containsKey("apps")) hitBtns.add(redeemCardBtns.get("apps"));
        if (result.timerMs() > 0L && redeemCardBtns.containsKey("timer")) hitBtns.add(redeemCardBtns.get("timer"));
        if (result.restMs() > 0L && redeemCardBtns.containsKey(ScreenRest.KEY)) hitBtns.add(redeemCardBtns.get(ScreenRest.KEY));
        if (result.sleepMs() > 0L && redeemCardBtns.containsKey("sleep")) hitBtns.add(redeemCardBtns.get("sleep"));
        if (result.wakeMs() > 0L && redeemCardBtns.containsKey("wake")) hitBtns.add(redeemCardBtns.get("wake"));
        if (result.areaMs() > 0L && redeemCardBtns.containsKey(AreaCheckIn.CARD_KEY)) {
            hitBtns.add(redeemCardBtns.get(AreaCheckIn.CARD_KEY));
        }
        if (result.todoMs() > 0L && redeemCardBtns.containsKey("todos")) hitBtns.add(redeemCardBtns.get("todos"));
        if (result.abstinenceMs() > 0L && redeemCardBtns.containsKey("habits")) hitBtns.add(redeemCardBtns.get("habits"));
        if (result.stepMs() > 0L && redeemCardBtns.containsKey("steps")) hitBtns.add(redeemCardBtns.get("steps"));
        if (redeemOneClickBtn != null) hitBtns.add(redeemOneClickBtn);

        playRedeemCelebration(redeemOneClickBtn, hitBtns, result.totalMs(),
                beforeClaimableMin, beforeEarnedMin, RedeemUi.goldBase(),
                "已一键兑换 +" + duration(result.totalMs()));
    }

    private void handleSingleRedeemClaim(String key, RedeemUi.Pressable3DButton btn,
                                          java.util.function.BiFunction<Long, ZoneId, Long> claimer,
                                          Runnable onEmptyOrBlocked) {
        if (redeemClaimInFlight) return;
        if (state.isLayFlat()) {
            haptic(btn, state.hapticFeedback, HapticKind.REJECT);
            toast("躺平模式当日无法兑换时间，" + FocusState.resetLabel() + "恢复");
            return;
        }
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        FocusState.RedeemSummary before = state.redeemSummary(now, zone);
        long beforeClaimableMin = before.totalMs() / FocusState.MINUTE;
        long beforeEarnedMin = state.day(FocusState.logicDate(now, zone).toString()).exchangeEarnedMinutes();

        long gained = claimer.apply(now, zone);
        if (gained <= 0L) {
            if (onEmptyOrBlocked != null) onEmptyOrBlocked.run();
            updateHomeLive();
            return;
        }
        List<RedeemUi.Pressable3DButton> hitBtns = new ArrayList<>();
        if (btn != null) hitBtns.add(btn);
        playRedeemCelebration(btn, hitBtns, gained, beforeClaimableMin, beforeEarnedMin,
                RedeemUi.blueFace(), "已兑换 +" + duration(gained));
    }

    private void playRedeemCelebration(View sourceView, List<RedeemUi.Pressable3DButton> hitBtns,
                                       long gainedMs, long beforeClaimableMin, long beforeEarnedMin,
                                       int burstColor, String fallbackToast) {
        TimerReceiver.changed(this);
        FocusService.syncNow();
        FocusWidget.refresh(this);
        haptic(sourceView, state.hapticFeedback, HapticKind.CONFIRM);

        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        FocusState.RedeemSummary after = state.redeemSummary(now, zone);
        long afterClaimableMin = after.totalMs() / FocusState.MINUTE;
        long afterEarnedMin = state.day(FocusState.logicDate(now, zone).toString()).exchangeEarnedMinutes();
        long gainedMin = Math.max(1L, gainedMs / FocusState.MINUTE);

        redeemClaimInFlight = true;
        for (RedeemUi.Pressable3DButton b : hitBtns) {
            if (b != null) b.applyState(RedeemUi.Pressable3DButton.Mode.SUCCESS, "✓ 已兑换");
        }
        if (redeemVoucherCaptionTv != null) {
            setTextIfChanged(redeemVoucherCaptionTv, after.readySourceCount() > 0
                    ? after.readySourceCount() + " 项正向行为已产生奖励"
                    : "奖励已存入今日可用时长 ✓");
        }

        boolean reduced = RedeemUi.reducedMotion(this);
        if (reduced) {
            displayedVoucherClaimableMin = afterClaimableMin;
            displayedVoucherEarnedMin = afterEarnedMin;
            setTextIfChanged(redeemVoucherAmountTv, String.valueOf(afterClaimableMin));
            setTextIfChanged(redeemVoucherEarnedTv, "今日已兑换 " + afterEarnedMin + " 分钟");
        } else {
            if (redeemAnimOverlay != null && sourceView != null && redeemVoucherCoin != null) {
                redeemAnimOverlay.playBurst(sourceView, redeemVoucherCoin, "+" + gainedMin + " 分钟",
                        burstColor, state.equippedRedeemEffect);
            }
            if (redeemNumberAnim != null) redeemNumberAnim.cancel();
            redeemNumberAnim = ValueAnimator.ofFloat(0f, 1f);
            redeemNumberAnim.setStartDelay(180);
            redeemNumberAnim.setDuration(420);
            redeemNumberAnim.setInterpolator(new DecelerateInterpolator());
            final boolean[] coinPopped = {false};
            redeemNumberAnim.addUpdateListener(anim -> {
                if (!coinPopped[0]) {
                    coinPopped[0] = true;
                    if (redeemVoucherCoin != null) redeemVoucherCoin.playPop();
                }
                float f = (float) anim.getAnimatedValue();
                long curClaimable = Math.round(beforeClaimableMin + (afterClaimableMin - beforeClaimableMin) * f);
                long curEarned = Math.round(beforeEarnedMin + (afterEarnedMin - beforeEarnedMin) * f);
                displayedVoucherClaimableMin = curClaimable;
                displayedVoucherEarnedMin = curEarned;
                setTextIfChanged(redeemVoucherAmountTv, String.valueOf(curClaimable));
                setTextIfChanged(redeemVoucherEarnedTv, "今日已兑换 " + curEarned + " 分钟");
            });
            redeemNumberAnim.start();
        }

        toast(fallbackToast);
        if (redeemSettleRunnable != null) main.removeCallbacks(redeemSettleRunnable);
        redeemSettleRunnable = () -> {
            redeemSettleRunnable = null;
            redeemClaimInFlight = false;
            if (!isDestroyed() && tab == REDEEM_PAGE) {
                redraw();
            }
        };
        main.postDelayed(redeemSettleRunnable, reduced ? 420L : 1100L);
    }

    private LinearLayout wrapRedeemAccordionCard(String key, int iconRes, int badgeBg, int badgeTint,
                                                 String title, TextView subView,
                                                 RedeemUi.Pressable3DButton actionBtn,
                                                 LinearLayout bodyContent, ImageView[] badgeIconOut) {
        LinearLayout card = column(this);
        card.setBackground(cardBg(this, CARD, BORDER, 16));
        card.setPadding(dp(this, 16), dp(this, 10), dp(this, 14), dp(this, 10));
        elevate(card, 1.5f);

        boolean expanded = state.expandedRedeemCards.contains(key);

        LinearLayout header = row(this);
        LinearLayout leftHit = row(this);
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(shape(this, badgeBg, 11));
        ImageView icon = iconView(this, iconRes, 18, badgeTint);
        if (badgeIconOut != null) badgeIconOut[0] = icon;
        badge.addView(icon, new FrameLayout.LayoutParams(dp(this, 18), dp(this, 18), Gravity.CENTER));
        leftHit.addView(badge, dp(this, 38), dp(this, 38));
        space(leftHit, 12);

        LinearLayout titles = column(this);
        LinearLayout titleLine = row(this);
        TextView titleTv = text(this, title, 16, INK, true);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleLine.addView(titleTv);
        space(titleLine, 5);
        ImageView chevron = iconView(this, R.drawable.ic_chevron_right, 15, MUTED);
        chevron.setRotation(expanded ? 270f : 90f);
        titleLine.addView(chevron);
        titles.addView(titleLine);

        if (subView != null) {
            subView.setSingleLine(true);
            subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            redeemCardSubs.put(key, subView);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.topMargin = dp(this, 3);
            titles.addView(subView, slp);
        }
        weight(leftHit, titles);
        weight(header, leftHit);

        space(header, 10);
        header.addView(actionBtn, dp(this, 90), -2);
        card.addView(header);

        LinearLayout bodyWrap = column(this);
        bodyWrap.setVisibility(expanded ? View.VISIBLE : View.GONE);
        bodyWrap.setAlpha(expanded ? 1f : 0f);
        gap(bodyWrap, 11);
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        bodyWrap.addView(divider, -1, dp(this, 1));
        gap(bodyWrap, 11);
        bodyWrap.addView(bodyContent, -1, -2);
        card.addView(bodyWrap);

        RedeemUi.AccordionHandle handle = new RedeemUi.AccordionHandle(key, bodyWrap, chevron, expanded);
        redeemAccordions.add(handle);

        leftHit.setOnClickListener(v -> {
            tapHaptic(v);
            boolean next = !handle.expanded;
            handle.setExpanded(next, true);
            if (next) state.expandedRedeemCards.add(key);
            else state.expandedRedeemCards.remove(key);
            FocusStore.get(this).save();
            syncToggleAllLabel();
        });
        return card;
    }

    private LinearLayout homeAppsCard(FocusState.Day day) {
        List<String> learning = packagesForCategory(FocusState.Category.LEARNING);
        String earnedTxt = day.learningEarnedMs > 0L
                ? " · 已兑 " + shortMinutes(day.learningEarnedMs) + " 分" : "";
        TextView sub = text(this, "今日学习 " + duration(day.learningMs) + earnedTxt, 12, MUTED, false);
        RedeemUi.Pressable3DButton btn = buildRedeemActionBtn("apps", () ->
                handleSingleRedeemClaim("apps", redeemCardBtns.get("apps"), state::claimLearning,
                        () -> toast("正向学习时长可兑换满 1 分钟后领取")));

        LinearLayout body = column(this);
        LinearLayout topInfo = row(this);
        weight(topInfo, titleWithInfo(this, "正向学习应用", 14, INK,
                "正向学习应用", "学习时长按使用时的倍率计入待兑换，可在这里手动领取。"));
        TextView learnEarnedTv = text(this, "已兑换 " + duration(day.learningEarnedMs), 12, MUTED, false);
        learningRedeemedLabel = learnEarnedTv;
        learnEarnedTv.setSingleLine(true);
        topInfo.addView(learnEarnedTv);
        body.addView(topInfo);
        gap(body, 10);

        LinearLayout bottom = row(this);
        android.widget.HorizontalScrollView iconsScroll = new android.widget.HorizontalScrollView(this);
        iconsScroll.setHorizontalScrollBarEnabled(false);
        iconsScroll.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && !learning.isEmpty()) swipeCandidate = false;
            return false;
        });
        LinearLayout iconsRow = row(this);
        int showCount = Math.min(5, learning.size());
        for (int i = 0; i < showCount; i++) {
            iconsRow.addView(appIcon(this, learning.get(i), 30, 8));
            space(iconsRow, 6);
        }
        FrameLayout addApp = iconBadge(this, R.drawable.ic_plus, SURFACE_SUBTLE, BLUE, 30, 15, 8);
        addApp.setBackground(cardBg(this, SURFACE_SUBTLE, BORDER, 8));
        addApp.setContentDescription("添加学习应用");
        addApp.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showAppPicker(this, state, true, this::changed);
        });
        iconsRow.addView(addApp);
        if (learning.isEmpty()) {
            space(iconsRow, 8);
            TextView choose = text(this, "选择学习应用，积累时长", 12, BLUE, false);
            choose.setOnClickListener(v -> addApp.performClick());
            iconsRow.addView(choose);
        }
        iconsScroll.addView(iconsRow);
        weight(bottom, iconsScroll);
        space(bottom, 8);

        TextView manageApps = pillButton(this, "管理应用", BLUE_SOFT, BLUE, 10, 34);
        manageApps.setPadding(dp(this, 12), 0, dp(this, 12), 0);
        manageApps.setOnClickListener(v -> {
            tapHaptic(v);
            ruleCategory = 0;
            openRules();
        });
        bottom.addView(manageApps);
        body.addView(bottom);

        return wrapRedeemAccordionCard("apps", R.drawable.ic_nav_rules, GREEN_SOFT, GREEN,
                "应用", sub, btn, body, null);
    }

    private LinearLayout homeDisciplineCard() {
        LinearLayout card = surfaceCard();

        LinearLayout head = row(this);
        FrameLayout iconBox = iconBadge(this, R.drawable.ic_phone_lock, BLUE_SOFT, BLUE, 40, 20, 12);
        homeTimerHeadIcon = (ImageView) iconBox.getChildAt(0);
        head.addView(iconBox);
        space(head, 12);

        weight(head, titleWithInfo(this, "自律模式", 15, INK,
                "自律模式", "除学习应用外全部锁定。正计时满 5 分钟可领，倒计时不可提前停止。"));

        homeTimerHomeStatus = text(this, "未开启", 11, MUTED, true);
        homeTimerHomeStatus.setSingleLine(true);
        homeTimerHomeStatus.setBackground(shape(this, SURFACE_SUBTLE, 8));
        homeTimerHomeStatus.setPadding(dp(this, 8), dp(this, 3), dp(this, 8), dp(this, 3));
        head.addView(homeTimerHomeStatus);
        card.addView(head);

        buildDisciplineControls(card, false);
        syncHomeTimerMode();
        return card;
    }

    private LinearLayout homeTimerCard(long now, FocusState.Day day) {
        homeTimerCollapsedSub = text(this, "", 12, MUTED, false);
        final RedeemUi.Pressable3DButton[] timerBtnRef = new RedeemUi.Pressable3DButton[1];
        timerBtnRef[0] = buildRedeemActionBtn("timer", () -> handleSingleRedeemClaim("timer", timerBtnRef[0],
                (curNow, zone) -> state.claimOffline(curNow, zone),
                () -> {
                    haptic(timerBtnRef[0], state.hapticFeedback, HapticKind.REJECT);
                    toast("累计自律需满 5 分钟且可兑换满 1 分钟才可领取");
                }));

        LinearLayout body = column(this);
        LinearLayout top = row(this);
        weight(top, text(this, "模式切换与统计", 14, INK, true));
        LinearLayout right = column(this);
        right.setGravity(Gravity.END);
        homeTimerReward = text(this, "", 12, INK, true);
        right.addView(homeTimerReward);
        homeTimerEarnedLabel = text(this, "", 11, MUTED, false);
        right.addView(homeTimerEarnedLabel);
        top.addView(right);
        body.addView(top);

        buildDisciplineControls(body, true);

        ImageView[] iconRef = new ImageView[1];
        LinearLayout card = wrapRedeemAccordionCard("timer", R.drawable.ic_timer, BLUE_SOFT, BLUE,
                "自律模式", homeTimerCollapsedSub, redeemCardBtns.get("timer"), body, iconRef);
        homeTimerHeadIcon = iconRef[0];
        syncHomeTimerMode();
        return card;
    }

    private void buildDisciplineControls(LinearLayout body, boolean showRedeemHint) {
        homeTimerSub = text(this, "", 12, MUTED, false);
        LinearLayout.LayoutParams timerSubLp = new LinearLayout.LayoutParams(-2, -2);
        timerSubLp.topMargin = dp(this, 3);
        body.addView(homeTimerSub, timerSubLp);
        gap(body, 10);

        // Idle controls (2 modes: 正计时 | 倒计时, updated in-place with zero redraw/flicker)
        homeTimerIdleRow = column(this);
        homeTimerSetup = column(this);
        body.addView(homeTimerSetup);

        homeTimerModeSwitchRow = row(this);
        homeTimerModeSwitchRow.setBackground(cardBg(this, SURFACE_SUBTLE, BORDER, 12));
        homeTimerModeSwitchRow.setPadding(dp(this, 3), dp(this, 3), dp(this, 3), dp(this, 3));
        homeTimerTabUp = text(this, "正计时", 12, INK, true);
        homeTimerTabUp.setSingleLine(true);
        homeTimerTabUp.setGravity(Gravity.CENTER);
        homeTimerTabUp.setMinHeight(dp(this, 32));
        homeTimerTabDown = text(this, "倒计时", 12, INK, true);
        homeTimerTabDown.setSingleLine(true);
        homeTimerTabDown.setGravity(Gravity.CENTER);
        homeTimerTabDown.setMinHeight(dp(this, 32));
        weight(homeTimerModeSwitchRow, homeTimerTabUp);
        space(homeTimerModeSwitchRow, 4);
        weight(homeTimerModeSwitchRow, homeTimerTabDown);
        homeTimerSetup.addView(homeTimerModeSwitchRow);
        gap(homeTimerSetup, 10);

        homeTimerTabUp.setOnClickListener(v -> {
            if (state.active() || state.offlineActive() || timerTabMode == 0) return;
            haptic(v, state.hapticFeedback, HapticKind.NAV);
            timerTabMode = 0;
            syncHomeTimerMode();
            updateHomeLive();
        });
        homeTimerTabDown.setOnClickListener(v -> {
            if (state.active() || state.offlineActive() || timerTabMode == 1) return;
            haptic(v, state.hapticFeedback, HapticKind.NAV);
            timerTabMode = 1;
            syncHomeTimerMode();
            updateHomeLive();
        });

        homeTimerPresetRow = row(this);
        int[] presets = {15, 25, 45};
        homeTimerPresetChips = new TextView[4];
        for (int i = 0; i < presets.length; i++) {
            int m = presets[i];
            TextView p = pillButton(this, m + "分", SURFACE_SUBTLE, INK_SUB, 10, 34);
            p.setSingleLine(true);
            p.setOnClickListener(v -> {
                tapHaptic(v);
                state.presetWork = m;
                TimerReceiver.changed(this);
                syncHomeTimerMode();
                updateHomeLive();
            });
            homeTimerPresetChips[i] = p;
            weight(homeTimerPresetRow, p);
            space(homeTimerPresetRow, 6);
        }
        TextView custom = pillButton(this, "自定义", SURFACE_SUBTLE, INK_SUB, 10, 34);
        custom.setSingleLine(true);
        custom.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.askNumberSheet(this, "倒计时时长（分钟）",
                    "1 到 180 分钟", state.presetWork, 1, 180, n -> {
                        state.presetWork = n;
                        TimerReceiver.changed(this);
                        syncHomeTimerMode();
                        updateHomeLive();
                    });
        });
        homeTimerPresetChips[3] = custom;
        weight(homeTimerPresetRow, custom);
        LinearLayout.LayoutParams presetLp = new LinearLayout.LayoutParams(-1, -2);
        presetLp.bottomMargin = dp(this, 10);
        homeTimerSetup.addView(homeTimerPresetRow, presetLp);

        LinearLayout startBar = row(this);
        homeTimerStartBtn = new RedeemUi.Pressable3DButton(this, 40, 12, 14, 8, R.drawable.ic_play);
        homeTimerStartBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "开启自律正计时");
        homeTimerStartBtn.setActionListener(() -> {
            tapHaptic(homeTimerStartBtn);
            confirmDisciplineStart(timerTabMode, this::openStartedTimer);
        });
        weight(startBar, homeTimerStartBtn);
        space(startBar, 8);

        FrameLayout expandBtn = iconBadge(this, R.drawable.ic_expand, BLUE_SOFT, BLUE, 44, 18, 12);
        expandBtn.setContentDescription("全屏自律表盘");
        expandBtn.setOnClickListener(v -> {
            tapHaptic(v);
            openStartedTimer();
        });
        startBar.addView(expandBtn);

        LinearLayout controls = column(this);
        homeTimerIdleRow.addView(startBar);

        // Running controls for 正计时
        homeTimerStopWatchRunRow = row(this);
        homeTimerPrimaryBtn = new RedeemUi.Pressable3DButton(this, 40, 12, 14, 8, R.drawable.ic_pause);
        homeTimerPrimaryBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "自律中");
        homeTimerPrimaryBtn.setActionListener(() -> {
            if (!state.offlineActive()) return;
            haptic(homeTimerPrimaryBtn, state.hapticFeedback, HapticKind.NAV);
            long t = System.currentTimeMillis();
            if (state.offlineRunning()) state.pauseOffline(t);
            else state.startOffline(t);
            changed();
        });

        RedeemUi.Pressable3DButton stopBtn = new RedeemUi.Pressable3DButton(this, 40, 12, 14, 8, R.drawable.ic_stop);
        stopBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "停止");
        stopBtn.setEnabledColors(RED, 0xff912c3d, ON_ACCENT);
        stopBtn.setActionListener(() -> {
            if (!state.offlineActive()) return;
            long elapsed = state.stopOffline(System.currentTimeMillis(), ZoneId.systemDefault());
            haptic(stopBtn, state.hapticFeedback, HapticKind.CONFIRM);
            changed();
            if (elapsed >= FocusState.MIN_OFFLINE_CLAIM_MS) {
                toast("自律正计时已结算 " + duration(elapsed));
            } else if (elapsed > 0L) {
                toast("已记录 " + duration(elapsed) + " 自律时长（满 5 分钟可兑换）");
            }
        });
        homeTimerStopWatchRunRow.addView(homeTimerPrimaryBtn, new LinearLayout.LayoutParams(0, -2, 1.45f));
        space(homeTimerStopWatchRunRow, 8);
        homeTimerStopWatchRunRow.addView(stopBtn, new LinearLayout.LayoutParams(0, -2, 0.90f));

        // Running controls for 倒计时 (locked: cannot stop early)
        homeTimerCountdownRunRow = row(this);
        homeTimerCountdownBtn = new RedeemUi.Pressable3DButton(this, 40, 12, 13, 8, R.drawable.ic_timer);
        homeTimerCountdownBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "进入全屏");
        homeTimerCountdownBtn.setActionListener(() -> {
            tapHaptic(homeTimerCountdownBtn);
            openStartedTimer();
        });
        homeTimerCountdownRunRow.addView(homeTimerCountdownBtn, -1, -2);
        controls.addView(homeTimerIdleRow);
        controls.addView(homeTimerStopWatchRunRow);
        controls.addView(homeTimerCountdownRunRow);
        body.addView(controls);
        if (showRedeemHint) {
            gap(body, 10);
            homeTimerRedeemHint = text(this, "", 12, MUTED, false);
            body.addView(homeTimerRedeemHint);
        }
    }

    void openStartedTimer() {
        if (liveTimerSheet != null && liveTimerSheet.isShowing()) return;
        liveTimerSheet = FocusSheets.showFocusTimer(this, state, this::changed);
    }

    private boolean disciplineTimerActive() {
        return state.offlineActive() || state.active();
    }

    private void updateDisciplineTimer(long now) {
        if (!resumed) return;
        if (liveTimerSheet != null && liveTimerSheet.isShowing()) {
            liveTimerSheet.refresh();
        } else if (disciplineTimerActive() && !state.isSleepLocked(now, ZoneId.systemDefault())
                && !state.soberActive(now)) {
            openStartedTimer();
        }
    }

    static String disciplineStopHint(int mode) {
        return mode == 0 ? "开始后可随时停止并结算" : "倒计时结束前不可停止";
    }

    static String disciplineCountdownRisk(int minutes) {
        ZoneId zone = ZoneId.systemDefault();
        String endsAt = RuleLockUi.formatUnlockTime(System.currentTimeMillis() + minutes * FocusState.MINUTE, zone);
        return "本次自律持续 " + minutes + " 分钟，预计于 " + endsAt
                + " 结束。开始后无法在松时内提前停止，请先确认计时期间需要的应用可以打开。";
    }

    void confirmDisciplineStart(int mode, Runnable onStarted) {
        if (timerConfirmation != null && timerConfirmation.isShowing()) return;
        TimerReceiver.advance(this, System.currentTimeMillis());
        if (state.active() || state.offlineActive() || state.soberActive(System.currentTimeMillis())) return;
        int minutes = state.presetWork;
        String action = mode == 0 ? "开启自律正计时" : "开启 " + minutes + " 分钟自律倒计时";
        LinearLayout sheetBody = column(this);
        DisciplineCategoryPicker categories = new DisciplineCategoryPicker(this, state);
        sheetBody.addView(categories, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView start = primaryButton(this, "确认开始");
        gap(sheetBody, 10);
        sheetBody.addView(start, -1, -2);
        Runnable startSession = () -> {
            long now = System.currentTimeMillis();
            TimerReceiver.advance(this, now);
            if (state.active() || state.offlineActive() || state.soberActive(now)) {
                timerConfirmation.dismiss();
                return;
            }
            haptic(start, state.hapticFeedback, HapticKind.CONFIRM);
            timerConfirmation.dismiss();
            setTimerTabMode(mode);
            if (mode == 0) state.startOffline(now, categories.selected());
            else state.start(minutes, 0, 1, now, categories.selected());
            changed();
            onStarted.run();
        };
        start.setOnClickListener(v -> {
            if (mode == 0) startSession.run();
            else OnboardingUi.showMascotPrompt(this, R.drawable.guide_mascot_cheer,
                    "确认开启自律倒计时？", disciplineCountdownRisk(minutes),
                    "再想想", "开始倒计时", startSession);
        });
        timerConfirmation = bottomSheet(this, "选择计时分类", action, sheetBody, false,
                "计时说明", disciplineStopHint(mode) + "。计时期间可用正向学习和全局白名单应用。");
        timerConfirmation.setOnDismissListener(dialog -> {
            if (timerConfirmation == dialog) timerConfirmation = null;
        });
    }

    private void syncHomeTimerMode() {
        if (homeTimerTabUp == null) return;
        int effectiveMode = state.offlineActive() ? 0 : state.active() ? 1 : timerTabMode;
        if (homeTimerHeadIcon != null) {
            homeTimerHeadIcon.setImageResource(effectiveMode == 0 ? R.drawable.ic_phone_lock : R.drawable.ic_timer);
        }
        homeTimerTabUp.setBackground(effectiveMode == 0 ? shape(this, CARD, 9) : null);
        homeTimerTabUp.setTextColor(effectiveMode == 0 ? BLUE : MUTED);
        elevate(homeTimerTabUp, effectiveMode == 0 ? 1.5f : 0f);
        homeTimerTabDown.setBackground(effectiveMode == 1 ? shape(this, CARD, 9) : null);
        homeTimerTabDown.setTextColor(effectiveMode == 1 ? BLUE : MUTED);
        elevate(homeTimerTabDown, effectiveMode == 1 ? 1.5f : 0f);

        if (homeTimerPresetRow != null) {
            int pVis = (!state.active() && !state.offlineActive() && effectiveMode == 1) ? View.VISIBLE : View.GONE;
            if (homeTimerPresetRow.getVisibility() != pVis) homeTimerPresetRow.setVisibility(pVis);
        }
        if (homeTimerPresetChips != null) {
            int[] presets = {15, 25, 45};
            boolean matchedPreset = false;
            for (int i = 0; i < presets.length; i++) {
                boolean active = state.presetWork == presets[i];
                if (active) matchedPreset = true;
                TextView p = homeTimerPresetChips[i];
                p.setBackground(active ? shape(this, BLUE_SOFT, 10) : touchCard(this, SURFACE_SUBTLE, BORDER, 10));
                p.setTextColor(active ? BLUE : INK_SUB);
            }
            TextView custom = homeTimerPresetChips[3];
            boolean customActive = !matchedPreset;
            custom.setText(customActive ? state.presetWork + "分" : "自定义");
            custom.setBackground(customActive ? shape(this, BLUE_SOFT, 10) : touchCard(this, SURFACE_SUBTLE, BORDER, 10));
            custom.setTextColor(customActive ? BLUE : INK_SUB);
        }
        if (homeTimerStartBtn != null) {
            homeTimerStartBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED,
                    effectiveMode == 0 ? "开启自律正计时" : "开启自律倒计时");
        }
    }

    private void handleDailySignIn(View view) {
        long tappedAt = System.currentTimeMillis();
        TimerReceiver.advance(this, tappedAt);
        if (state.signIn(tappedAt, ZoneId.systemDefault())) {
            haptic(view, state.hapticFeedback, HapticKind.CONFIRM);
            changed();
            toast("签到成功，已领取 10 分钟可用时长");
            if (view != null) {
                view.post(() -> {
                    View signInTarget = homeBudgetCard != null ? homeBudgetCard : homePiggyBank;
                    if (redeemAnimOverlay != null && view.isAttachedToWindow()
                            && signInTarget != null && signInTarget.isAttachedToWindow()) {
                        redeemAnimOverlay.playBurst(view, signInTarget, "+10 分钟",
                                GREEN, state.equippedRedeemEffect);
                    }
                });
            }
        } else {
            tapHaptic(view);
            CheckInUi.show(this, state);
        }
    }

    private LinearLayout redeemStoreCard() {
        boolean hasChest = state.canClaimIndulgentReward();

        LinearLayout card = column(this);
        card.setBackground(TimeShopUi.createStoreCardBg(this, 20));
        card.setClipToOutline(true);

        card.addView(TimeShopUi.createMiniAwning(this), -1, dp(this, 20));

        LinearLayout content = row(this);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(this, 15), dp(this, 11), dp(this, 15), dp(this, 13));
        if (state.gardenerCompanion) {
            content.addView(TimeShopUi.createMiniClerkBadge(this, state), dp(this, 46), dp(this, 46));
            space(content, 11);
            LinearLayout titleCol = column(this);
            titleCol.addView(text(this, "时间商店", 16, TimeShopUi.storeInkColor(), true));
            gap(titleCol, 2);
            TextView sub = text(this, hasChest ? "自律宝箱可开启" : "时光杂货铺 · 园丁营业中", 11, MUTED, false);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleCol.addView(sub);
            weight(content, titleCol);
        } else {
            content.addView(TimeShopUi.createCoinBadge(this), dp(this, 38), dp(this, 38));
            space(content, 11);
            weight(content, text(this, "时间商店", 16, TimeShopUi.storeInkColor(), true));
        }
        space(content, 8);

        RedeemUi.Pressable3DButton enterBtn = new RedeemUi.Pressable3DButton(this, 31, 11, 13, 10, false);
        enterBtn.applyState(hasChest ? RedeemUi.Pressable3DButton.Mode.GOLD_ENABLED
                : RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, hasChest ? "去开箱" : "进入商店");
        if (!hasChest) enterBtn.setEnabledColors(
                switch (colorTheme()) {
                    case FocusState.PALETTE_SAGE -> 0xff7fa47b;
                    case FocusState.PALETTE_SAKURA -> 0xffd67b96;
                    case FocusState.PALETTE_INDULGENT -> 0xffde7a22;
                    case FocusState.PALETTE_LAY_FLAT -> 0xff8368ee;
                    case FocusState.PALETTE_JOURNAL -> 0xffc17d47;
                    case FocusState.PALETTE_AURORA -> 0xff1ea1a4;
                    case FocusState.PALETTE_STUDY -> 0xffc9892e;
                    default -> 0xffa6bddc;
                },
                switch (colorTheme()) {
                    case FocusState.PALETTE_SAGE -> 0xff4e754d;
                    case FocusState.PALETTE_SAKURA -> 0xffa64d69;
                    case FocusState.PALETTE_INDULGENT -> 0xffad530b;
                    case FocusState.PALETTE_LAY_FLAT -> 0xff5a3fd1;
                    case FocusState.PALETTE_JOURNAL -> 0xff9b5d2e;
                    case FocusState.PALETTE_AURORA -> 0xff0d7477;
                    case FocusState.PALETTE_STUDY -> 0xff9b6318;
                    default -> 0xff718eb7;
                },
                switch (colorTheme()) {
                    case FocusState.PALETTE_SAGE -> 0xfff9f6ed;
                    case FocusState.PALETTE_SAKURA -> 0xfffffbf8;
                    case FocusState.PALETTE_INDULGENT -> 0xfffffdf8;
                    case FocusState.PALETTE_LAY_FLAT -> 0xfffdfcff;
                    case FocusState.PALETTE_JOURNAL -> 0xfffdfaf3;
                    case FocusState.PALETTE_AURORA -> 0xfff8fcfe;
                    case FocusState.PALETTE_STUDY -> 0xfffdfaf4;
                    default -> 0xfff8f5ec;
                });
        content.addView(enterBtn, dp(this, 100), -2);
        card.addView(content, -1, -2);

        View.OnClickListener openShop = v -> {
            tapHaptic(v);
            TimeShopUi.showTimeShopSheet(this, state, this::changed);
        };
        card.setOnClickListener(openShop);
        enterBtn.setActionListener(() -> openShop.onClick(enterBtn));
        return card;
    }

    private LinearLayout homeSleepCard(LocalDate today) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        boolean pendingReward = state.hasPendingEarlySleepReward(now, zone);
        boolean done = state.earlySleepChecked(today);
        boolean failed = state.earlySleepFailedOn(today);
        int streak = state.earlySleepStreak(today);

        int shownReward = pendingReward ? state.pendingEarlySleepRewardMinutes() : state.earlySleepRewardMinutes;
        String subTxt = failed ? "今日挑战失败 · 连续 " + streak + " 天"
                : pendingReward ? "昨晚达标 · 待领 +" + shownReward + "分"
                : "连续早睡 " + streak + " 天";
        TextView sub = text(this, subTxt, 12, MUTED, false);
        final RedeemUi.Pressable3DButton[] btnRef = new RedeemUi.Pressable3DButton[1];
        btnRef[0] = buildRedeemActionBtn("sleep", () -> handleSingleRedeemClaim("sleep", btnRef[0],
                (curNow, z) -> state.claimPendingEarlySleep(curNow, z), null));

        LinearLayout body = column(this);
        LinearLayout topInfo = row(this);
        weight(topInfo, titleWithInfo(this, "早睡打卡与锁机", 14, INK,
                "早睡挑战", "到点全屏锁机，坚持整夜后次日手动领奖；中途退出或改期耗 35 分且判失败。"));
        TextView sleepTopSt = text(this, pendingReward ? "待领 +" + shownReward + "分"
                : (done ? "已领 +" + state.earlySleepRewardMinutes + "分" : "达标 +" + state.earlySleepRewardMinutes + "分"),
                12, pendingReward ? GREEN : MUTED, pendingReward);
        sleepTopSt.setSingleLine(true);
        topInfo.addView(sleepTopSt);
        body.addView(topInfo);
        gap(body, 10);

        body.addView(FocusSheets.weekSleepStrip(this, state, today));
        gap(body, 10);

        LinearLayout sleepBtn = row(this);
        sleepBtn.setGravity(Gravity.CENTER);
        sleepBtn.setMinimumHeight(dp(this, 38));
        sleepBtn.setBackground(touchCard(this, SURFACE_SUBTLE, BORDER, 12));
        sleepBtn.setPadding(dp(this, 12), dp(this, 6), dp(this, 12), dp(this, 6));
        sleepBtn.addView(iconView(this, R.drawable.ic_clock, 15, INK_SUB));
        space(sleepBtn, 6);
        sleepBtn.addView(text(this, clock(state.sleepStart) + " - " + clock(state.sleepEnd), 13, INK, true));
        sleepBtn.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showEarlySleep(this, state, this::changed);
        });
        body.addView(sleepBtn, -1, -2);

        return wrapRedeemAccordionCard("sleep", R.drawable.ic_moon, PURPLE_SOFT, PURPLE,
                "早睡挑战", sub, btnRef[0], body, null);
    }

    private LinearLayout earlyWakeCard(long now, ZoneId zone) {
        LocalDate wakeToday = EarlyWakeChallenge.date(now, zone);
        TextView subtitle = text(this, EarlyWakeUi.cardSubtitle(state, now, zone), 12, MUTED, false);
        RedeemUi.Pressable3DButton btn = buildRedeemActionBtn("wake", () -> {
            long tapTime = System.currentTimeMillis();
            ZoneId tapZone = ZoneId.systemDefault();
            if (state.pendingEarlyWakeMs(tapTime, tapZone) > 0L && !state.isLayFlat()
                    && !state.isSleepLocked(tapTime, tapZone)) {
                handleSingleRedeemClaim("wake", redeemCardBtns.get("wake"), state::claimEarlyWake, null);
            } else {
                showEarlyWake();
            }
        });

        LinearLayout body = column(this);
        LinearLayout topInfo = row(this);
        weight(topInfo, titleWithInfo(this, "早起打卡与任务", 14, INK,
                "早起挑战", "可固定每日早起时间（" + EarlyWakeChallenge.targetRangeLabel()
                        + "），也可单独修改未来某一天；次日在 ±" + EarlyWakeChallenge.DEFAULT_MARGIN
                        + " 分钟窗口内打卡并 15 分钟内完成任务，即可手动领取 "
                        + EarlyWakeChallenge.REWARD_MINUTES + " 分钟奖励。"));
        boolean hasReward = state.pendingEarlyWakeMs(now, zone) > 0L;
        TextView wakeTopSt = text(this, EarlyWakeUi.cardRewardBadge(state, now, zone),
                12, hasReward ? GREEN : MUTED, hasReward);
        wakeTopSt.setSingleLine(true);
        wakeTopStatusLabel = wakeTopSt;
        topInfo.addView(wakeTopSt);
        body.addView(topInfo);
        gap(body, 10);

        wakeWeekWrap = column(this);
        lastWakeWeekKey = wakeWeekKey(now, zone, wakeToday);
        wakeWeekWrap.addView(EarlyWakeUi.weekWakeStrip(this, state, wakeToday, now));
        body.addView(wakeWeekWrap);
        gap(body, 10);

        LinearLayout wakeBtn = row(this);
        wakeBtn.setGravity(Gravity.CENTER);
        wakeBtn.setMinimumHeight(dp(this, 38));
        wakeBtn.setBackground(touchCard(this, SURFACE_SUBTLE, BORDER, 12));
        wakeBtn.setPadding(dp(this, 12), dp(this, 6), dp(this, 12), dp(this, 6));
        wakeBtn.addView(iconView(this, R.drawable.ic_clock, 15, INK_SUB));
        space(wakeBtn, 6);
        TextView schedLabel = text(this, EarlyWakeUi.cardScheduleLabel(state, now, zone), 13, INK, true);
        schedLabel.setSingleLine(true);
        schedLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        wakeScheduleLabel = schedLabel;
        wakeBtn.addView(schedLabel);
        wakeBtn.setOnClickListener(v -> {
            tapHaptic(v);
            showEarlyWake();
        });
        body.addView(wakeBtn, -1, -2);

        return wrapRedeemAccordionCard("wake", R.drawable.ic_sun, AMBER_SOFT, AMBER,
                "早起挑战", subtitle, btn, body, null);
    }

    private String wakeWeekKey(long now, ZoneId zone, LocalDate wakeToday) {
        var wakePlan = state.earlyWake.forAction(now, zone);
        var wakeTomorrow = state.earlyWake.on(wakeToday.plusDays(1));
        return wakeToday + "|" + (wakePlan == null ? "N" : wakePlan.status(now).name())
                + "|" + (wakeTomorrow != null);
    }

    private LinearLayout areaCheckInCard(long now, ZoneId zone) {
        String key = AreaCheckIn.CARD_KEY;
        TextView subtitle = text(this, AreaCheckInUi.caption(state, now, zone), 12, MUTED, false);
        RedeemUi.Pressable3DButton button = buildRedeemActionBtn(key, () -> {
            if (state.areaCheckIn.pendingMs() > 0L && !state.isLayFlat()) {
                handleSingleRedeemClaim(key, redeemCardBtns.get(key), state::claimAreaCheckIn, areaCheckInUi::show);
            } else {
                areaCheckInUi.show();
            }
        });
        LinearLayout content = column(this);
        TextView open = secondaryButton(this, "管理点位和打卡");
        open.setOnClickListener(v -> {
            tapHaptic(v);
            areaCheckInUi.show();
        });
        content.addView(open, -1, -2);
        return wrapRedeemAccordionCard(key, R.drawable.ic_target, CYAN_SOFT, CYAN,
                "区域打卡", subtitle, button, content, null);
    }

    private LinearLayout homeTodoCard(LocalDate today, FocusState.Day day) {
        long now = System.currentTimeMillis();
        int pendingCount = state.pendingTodoCount();

        TextView sub = text(this, pendingCount == 0 ? "暂无待完成任务" : pendingCount + " 项待完成任务",
                12, MUTED, false);
        final RedeemUi.Pressable3DButton[] btnRef = new RedeemUi.Pressable3DButton[1];
        btnRef[0] = buildRedeemActionBtn("todos", () -> handleSingleRedeemClaim("todos", btnRef[0],
                (curNow, z) -> state.claimTodos(curNow, z), null));

        LinearLayout body = column(this);
        LinearLayout topInfo = row(this);
        weight(topInfo, titleWithInfo(this, "待办清单", 14, INK,
                "待办清单", "每个有奖励待办固定 10 分钟，每日最多领取 3 个（共 30 分钟）；待办上限 99 个，超出 3 个不设奖励，支持每日待办；新建需等 3 小时冷静期。"));
        TextView todoEarnedTv = text(this, "已兑 " + duration(day.todoEarnedMs), 12, MUTED, false);
        todoEarnedTv.setSingleLine(true);
        topInfo.addView(todoEarnedTv);
        body.addView(topInfo);

        int shown = 0;
        for (var entry : state.todos.entrySet()) {
            FocusState.Todo todo = entry.getValue();
            if (shown >= 2 || todo.claimed) continue;
            if (shown == 0) gap(body, 10);
            String id = entry.getKey();
            boolean mature = state.todoMature(todo, now);
            LinearLayout tRow = row(this);
            tRow.setBackground(touchCard(this, SURFACE_SUBTLE, BORDER, 11));
            tRow.setPadding(dp(this, 10), dp(this, 8), dp(this, 10), dp(this, 8));
            FrameLayout box = new FrameLayout(this);
            box.setBackground(todo.done ? shape(this, GREEN, 9) : cardBg(this, CARD, mutedCircleBorder(), 9));
            if (todo.done) {
                box.addView(iconView(this, R.drawable.ic_check, 11, ON_ACCENT),
                        new FrameLayout.LayoutParams(dp(this, 11), dp(this, 11), Gravity.CENTER));
            }
            tRow.addView(box, dp(this, 18), dp(this, 18));
            space(tRow, 8);
            TextView tLabel = text(this, todo.title, 13, todo.done ? MUTED : INK, false);
            weight(tRow, tLabel);
            tRow.addView(text(this, mature ? "+" + todo.rewardMinutes + "分" : "冷静期",
                    11, mature ? BLUE : AMBER, true));
            tRow.setOnClickListener(v -> {
                haptic(v, state.hapticFeedback, HapticKind.NAV);
                boolean completing = !todo.done;
                float[] popXy = new float[2];
                boolean canPop = completing && redeemAnimOverlay != null && redeemAnimOverlay.centerOf(box, popXy);
                state.toggleTodo(id, today);
                changed();
                if (canPop && redeemAnimOverlay != null) {
                    redeemAnimOverlay.post(() -> {
                        if (redeemAnimOverlay != null && redeemAnimOverlay.isAttachedToWindow()) {
                            redeemAnimOverlay.playPopAtCoords(popXy[0], popXy[1], null, BLUE, state.equippedRedeemEffect);
                        }
                    });
                }
            });
            body.addView(tRow);
            gap(body, 6);
            shown++;
        }
        gap(body, shown == 0 ? 12 : 4);

        TextView viewAll = pillButton(this, "全部 / 添加", SURFACE_SUBTLE, INK, 12, 38);
        viewAll.setSingleLine(true);
        viewAll.setBackground(touchCard(this, SURFACE_SUBTLE, BORDER, 12));
        viewAll.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showTodos(this, state, this::changed);
        });
        body.addView(viewAll, -1, -2);

        return wrapRedeemAccordionCard("todos", R.drawable.ic_todo, AMBER_SOFT, AMBER,
                "待办", sub, btnRef[0], body, null);
    }

    private LinearLayout homeAbstinenceCard(long now) {
        int total = state.abstinences.size();
        FocusState.Abstinence primaryAbs = null;
        List<FocusState.Abstinence> preview = new ArrayList<>();
        for (FocusState.Abstinence a : state.abstinences.values()) {
            if (primaryAbs == null || (state.canClaimAbstinence(a, now) && !state.canClaimAbstinence(primaryAbs, now))) {
                primaryAbs = a;
            }
            if (preview.size() < 2) preview.add(a);
        }

        String absSub = primaryAbs == null ? "暂无进行中的戒断挑战"
                : primaryAbs.name + " · 已坚持 "
                + AbstinenceUi.formatSummaryDuration(state.abstinenceElapsedMs(primaryAbs, now));
        TextView sub = text(this, absSub, 12, MUTED, false);
        final RedeemUi.Pressable3DButton[] btnRef = new RedeemUi.Pressable3DButton[1];
        btnRef[0] = buildRedeemActionBtn("habits", () -> handleSingleRedeemClaim("habits", btnRef[0],
                (curNow, z) -> state.claimAllAbstinences(curNow, z), null));

        LinearLayout body = column(this);
        if (total == 0) {
            TextView addAbstain = secondaryButton(this, "+ 新建戒断挑战");
            addAbstain.setMinHeight(dp(this, 38));
            addAbstain.setOnClickListener(v -> {
                tapHaptic(v);
                FocusSheets.showAbstinenceEditor(this, state, null, null, this::changed);
            });
            body.addView(addAbstain, -1, -2);
        } else {
            for (int i = 0; i < preview.size(); i++) {
                FocusState.Abstinence a = preview.get(i);
                long elapsed = state.abstinenceElapsedMs(a, now);
                boolean reached = state.abstinenceReached(a, now);

                LinearLayout rowBox = row(this);
                rowBox.setBackground(touchCard(this, SURFACE_SUBTLE, BORDER, 12));
                rowBox.setPadding(dp(this, 12), dp(this, 9), dp(this, 10), dp(this, 9));

                LinearLayout infoCol = column(this);
                infoCol.addView(text(this, a.name, 13, INK, true));
                TextView clockTv = text(this,
                        formatAbstinenceElapsed(elapsed) + " / " + FocusSheets.formatAbstinenceTarget(a),
                        11, reached ? BLUE : MUTED, false);
                clockTv.setFontFeatureSettings("tnum");
                infoCol.addView(clockTv);
                weight(rowBox, infoCol);
                rowBox.setOnClickListener(v -> {
                    tapHaptic(v);
                    selectedAbstinenceId = a.id;
                    openedAbstinenceDetailId = a.id;
                    switchTab(ABSTINENCE_PAGE);
                });
                liveAbstinenceTickers.add(new AbstinenceTicker(a, clockTv));
                body.addView(rowBox);
                if (i + 1 < preview.size()) gap(body, 8);
            }
            gap(body, 10);
            TextView openPage = secondaryButton(this, "管理全部戒断");
            openPage.setMinHeight(dp(this, 36));
            openPage.setOnClickListener(v -> {
                tapHaptic(v);
                openedAbstinenceDetailId = null;
                switchTab(ABSTINENCE_PAGE);
            });
            body.addView(openPage, -1, -2);
        }
        return wrapRedeemAccordionCard("habits", R.drawable.ic_nav_abstain, BLUE_SOFT, BLUE,
                "戒断挑战", sub, btnRef[0], body, null);
    }

    private LinearLayout homeStepCard(LocalDate today, FocusState.Day day) {
        int units = state.claimableStepUnits(today);
        int rem = state.pendingStepsRemainder(today);
        boolean capped = state.remainingStepCapMs(today) < state.stepRewardMinutes * FocusState.MINUTE;

        TextView sub = text(this, "今日步行 " + String.format(Locale.US, "%,d", day.steps) + " 步",
                12, MUTED, false);
        final RedeemUi.Pressable3DButton[] btnRef = new RedeemUi.Pressable3DButton[1];
        btnRef[0] = buildRedeemActionBtn("steps", () -> handleSingleRedeemClaim("steps", btnRef[0],
                (curNow, z) -> state.claimSteps(curNow, z), null));

        LinearLayout body = column(this);
        LinearLayout topInfo = row(this);
        weight(topInfo, titleWithInfo(this, "每日计步兑换", 14, INK,
                "步数兑换", "每 " + state.stepsPerReward + " 步兑 " + state.stepRewardMinutes
                        + " 分钟，每日上限 " + state.stepDailyCapMinutes + " 分钟。"));
        TextView stepTopSt = text(this, capped ? "今日已达上限" : rem + " 步待兑", 12,
                capped ? MUTED : units > 0 ? BLUE : INK_SUB, true);
        stepTopSt.setSingleLine(true);
        topInfo.addView(stepTopSt);
        body.addView(topInfo);
        gap(body, 12);

        LinearLayout left = column(this);
        left.addView(text(this, "今日共步行", 12, MUTED, false));
        LinearLayout stepVal = row(this);
        stepVal.addView(text(this, String.valueOf(day.steps), 24, BLUE, true));
        space(stepVal, 4);
        stepVal.addView(text(this, "步", 13, BLUE, true));
        left.addView(stepVal);
        left.setOnClickListener(v -> {
            tapHaptic(v);
            liveStepsSheet = FocusSheets.showStepEditor(this, state, this::changed);
        });
        body.addView(left, -1, -2);

        return wrapRedeemAccordionCard("steps", R.drawable.ic_steps, CYAN_SOFT, CYAN,
                "步数", sub, btnRef[0], body, null);
    }

    private void updateHomeLive() {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        if (state.evaluateRuleLock(now, zone)) {
            TimerReceiver.changed(this);
            redraw();
            return;
        }
        boolean ruleLockActive = state.isRuleLockActive(now);
        long lockFp = state.ruleLock.stateFingerprint(now);
        if ((homeRuleLockBanner != null && !ruleLockActive)
                || ((tab == RULES_PAGE || settingsRules != null) && (rulesLockUntil != (ruleLockActive ? state.ruleLock.untilMs : 0L)
                        || rulesLockFingerprint != lockFp))) {
            redraw();
            return;
        }
        if (homeRuleLockCountdown != null) {
            setTextIfChanged(homeRuleLockCountdown, "剩 " + RuleLockUi.formatLiveCountdown(state.ruleLock.remainingMs(now)));
        }
        LocalDate today = FocusState.today();
        boolean activeCountdown = state.active();
        boolean activeStopwatch = state.offlineActive();
        boolean sober = state.soberActive(now);
        boolean layFlat = state.isLayFlat();
        FocusState.Day day = state.days.get(today.toString());

        if (homeVaultBig != null) {
            long capMs = Math.max(1L, state.vaultCapacityMs());
            float vaultRatio = Math.min(1f, (float) state.vaultMs / capMs);
            if (homePiggyBank != null) {
                homePiggyBank.setAppearance(state.equippedPiggySkin);
                homePiggyBank.setVaultCapacityMinutes(state.vaultCapacityMinutes());
                homePiggyBank.setProgress(vaultRatio, true);
                homePiggyBank.setVaultMinutes(state.vaultMs);
            }
            lastPiggyRatio = vaultRatio;

            setTextIfChanged(homeVaultBig, shortMinutes(state.vaultMs));
            if (layFlat) {
                long remReset = Math.max(0L, FocusState.nextResetMs(now, zone) - now);
                setTextIfChanged(homeCreditBig, formatHmsCountdown(remReset));
                setTextIfChanged(homeLimitedSub, "躺平模式 · 受限额度放开，今日暂停兑换");
            } else {
                setTextIfChanged(homeCreditBig, shortMinutes(state.creditMs));
                setTextIfChanged(homeLimitedSub, "今日已使用 " + duration(day == null ? 0 : day.limitedMs));
            }
        }

        if (pendingHint != null && (now >= nextBalanceCheck || nextBalanceCheck - now > 2500)) {
            nextBalanceCheck = now + 2500;
            long pending = state.redeemSummary(now, zone).totalMs();
            boolean showStart = state.creditMs == 0 && !layFlat && !state.active() && !state.offlineActive() && !sober;
            pendingHint.setVisibility(pending > 0 || showStart ? View.VISIBLE : View.GONE);
            setTextIfChanged(pendingHint, pending > 0 ? duration(pending) + " 待兑换    去领取 ›" : "开始自律正计时，赚取可用时长 ›");
            if (layFlat) setTextIfChanged(resetHint, FocusState.resetLabel(now, zone) + "恢复");
            boolean protectedState = FocusStore.get(this).protectedState();
            if (protectedState) setTextIfChanged(backupHint, "存档异常，当前操作不会保存，点击恢复备份 ›");
            backupHint.setVisibility(protectedState || SongshiBackup.lastFailed(this) ? View.VISIBLE : View.GONE);
        }

        if (homeSoberBadge != null) {
            if (sober) {
                setTextIfChanged(homeSoberBadge, "剩 " + SoberModeUi.clockText(state.soberRemaining(now)));
                if (!Boolean.TRUE.equals(lastSoberBadgeActive)) {
                    homeSoberBadge.setTextColor(CYAN);
                    homeSoberBadge.setBackground(shape(this, CYAN_SOFT, 8));
                    homeSoberSwitch.setChecked(true, true);
                    lastSoberBadgeActive = Boolean.TRUE;
                }
                setTextIfChanged(homeSoberSub, state.soberSummaryLabel());
                homeSoberSub.setVisibility(View.VISIBLE);
            } else {
                setTextIfChanged(homeSoberBadge, state.soberPausedMs > 0 ? "已暂停" : "未开启");
                if (!Boolean.FALSE.equals(lastSoberBadgeActive)) {
                    homeSoberBadge.setTextColor(MUTED);
                    homeSoberBadge.setBackground(shape(this, SURFACE_SUBTLE, 8));
                    homeSoberSwitch.setChecked(false, true);
                    lastSoberBadgeActive = Boolean.FALSE;
                }
                if (state.soberPausedMs > 0) {
                    setTextIfChanged(homeSoberSub, state.soberSummaryLabel() + " · 剩余 " + SoberModeUi.clockText(state.soberPausedMs));
                    homeSoberSub.setVisibility(View.VISIBLE);
                } else {
                    homeSoberSub.setVisibility(View.GONE);
                }
            }
        }

        if (abstinenceDashboard != null) abstinenceDashboard.update(now);
        if (abstinenceGardenHero != null) abstinenceGardenHero.update(now);
        for (AbstinenceUi.ActiveAbstinenceCard card : liveAbstinenceCards) card.update(now);
        for (AbstinenceTicker ticker : liveAbstinenceTickers) {
            setTextIfChanged(ticker.clockView(), formatAbstinenceElapsed(state.abstinenceElapsedMs(ticker.item(), now))
                    + " / " + FocusSheets.formatAbstinenceTarget(ticker.item()));
        }

        if (homeTimerIdleRow != null && homeTimerStopWatchRunRow != null && homeTimerCountdownRunRow != null) {
            boolean anyActive = activeCountdown || activeStopwatch;
            int idleVis = anyActive ? View.GONE : View.VISIBLE;
            int swVis = activeStopwatch ? View.VISIBLE : View.GONE;
            int cdVis = (!activeStopwatch && activeCountdown) ? View.VISIBLE : View.GONE;
            if (homeTimerSetup.getVisibility() != idleVis) {
                homeTimerSetup.setVisibility(idleVis);
                syncHomeTimerMode();
            }
            if (homeTimerIdleRow.getVisibility() != idleVis) homeTimerIdleRow.setVisibility(idleVis);
            if (homeTimerStopWatchRunRow.getVisibility() != swVis) homeTimerStopWatchRunRow.setVisibility(swVis);
            if (homeTimerCountdownRunRow.getVisibility() != cdVis) homeTimerCountdownRunRow.setVisibility(cdVis);

            if (activeStopwatch) {
                long elapsed = state.offlineElapsed(now);
                long claimable = state.claimableOfflineMs(now);
                if (homeTimerReward != null) {
                    setTextIfChanged(homeTimerReward, layFlat ? "今日暂停兑换" : shortMinutes(claimable) + " 分钟 可兑换");
                }
                if (homeTimerEarnedLabel != null) {
                    setTextIfChanged(homeTimerEarnedLabel, "已兑换 " + duration(day == null ? 0L : day.offlineEarnedMs));
                }
                boolean running = state.offlineRunning();
                if (!Boolean.valueOf(running).equals(lastStopwatchRunning)) {
                    homeTimerPrimaryBtn.setIcon(running ? R.drawable.ic_pause : R.drawable.ic_play);
                    lastStopwatchRunning = running;
                }
                homeTimerPrimaryBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, running
                        ? countdown(elapsed) + " 自律中"
                        : countdown(elapsed) + " 继续自律");
                setTextIfChanged(homeTimerSub, "今日共自律 " + duration((day == null ? 0L : day.offlineMs) + elapsed));
                if (homeTimerSub.getVisibility() != View.VISIBLE) homeTimerSub.setVisibility(View.VISIBLE);
                if (homeTimerCollapsedSub != null) {
                    setTextIfChanged(homeTimerCollapsedSub, (running ? "正计时进行中 · " : "正计时已暂停 · ") + countdown(elapsed));
                }
                if (homeTimerHomeStatus != null) {
                    setTextIfChanged(homeTimerHomeStatus, (running ? "正计时 " : "已暂停 ") + countdown(elapsed));
                    if (!Boolean.TRUE.equals(lastHomeTimerActive)) {
                        homeTimerHomeStatus.setTextColor(BLUE);
                        homeTimerHomeStatus.setBackground(shape(this, BLUE_SOFT, 8));
                        lastHomeTimerActive = Boolean.TRUE;
                    }
                }
            } else if (activeCountdown) {
                long rem = state.remaining(now);
                if (homeTimerReward != null) {
                    setTextIfChanged(homeTimerReward, layFlat ? "今日暂停兑换"
                            : shortMinutes(state.projectedCountdownRewardMs(ZoneId.systemDefault())) + " 分钟 预计奖励");
                }
                if (homeTimerEarnedLabel != null) {
                    setTextIfChanged(homeTimerEarnedLabel, "已兑换 " + duration(day == null ? 0L : day.focusEarnedMs));
                }
                homeTimerCountdownBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "自律倒计时还剩 " + countdown(rem) + " · 进入全屏");
                setTextIfChanged(homeTimerSub, "倒计时进行中 · 结束后自动结算");
                if (homeTimerSub.getVisibility() != View.VISIBLE) homeTimerSub.setVisibility(View.VISIBLE);
                if (homeTimerCollapsedSub != null) {
                    setTextIfChanged(homeTimerCollapsedSub, "倒计时进行中 · 剩 " + countdown(rem));
                }
                if (homeTimerHomeStatus != null) {
                    setTextIfChanged(homeTimerHomeStatus, "倒计时 " + countdown(rem));
                    if (!Boolean.TRUE.equals(lastHomeTimerActive)) {
                        homeTimerHomeStatus.setTextColor(BLUE);
                        homeTimerHomeStatus.setBackground(shape(this, BLUE_SOFT, 8));
                        lastHomeTimerActive = Boolean.TRUE;
                    }
                }
            } else if (timerTabMode == 0) {
                long claimable = state.claimableOfflineMs(now);
                if (homeTimerReward != null) {
                    setTextIfChanged(homeTimerReward, layFlat ? "今日暂停兑换"
                            : state.canClaimOffline(now) ? shortMinutes(claimable) + " 分可兑" : "满 5 分钟可兑");
                }
                if (homeTimerEarnedLabel != null) {
                    setTextIfChanged(homeTimerEarnedLabel, "已兑换 " + duration(day == null ? 0L : day.offlineEarnedMs));
                }
                if (homeTimerSub.getVisibility() != View.GONE) homeTimerSub.setVisibility(View.GONE);
                long totalDiscMs = (day == null ? 0L : (day.offlineMs + day.focusMs)) + state.offlineUnredeemedMs;
                if (homeTimerCollapsedSub != null) {
                    setTextIfChanged(homeTimerCollapsedSub, "累计自律 " + duration(totalDiscMs));
                }
                if (homeTimerHomeStatus != null) {
                    setTextIfChanged(homeTimerHomeStatus, totalDiscMs > 0L ? "今日 " + duration(totalDiscMs) : "未开启");
                    if (!Boolean.FALSE.equals(lastHomeTimerActive)) {
                        homeTimerHomeStatus.setTextColor(MUTED);
                        homeTimerHomeStatus.setBackground(shape(this, SURFACE_SUBTLE, 8));
                        lastHomeTimerActive = Boolean.FALSE;
                    }
                }
            } else {
                long expectedMs = state.convertByMode(state.presetWork * FocusState.MINUTE);
                if (homeTimerReward != null) {
                    setTextIfChanged(homeTimerReward, layFlat ? "今日暂停兑换" : "+" + shortMinutes(expectedMs) + " 分预计");
                }
                if (homeTimerEarnedLabel != null) {
                    setTextIfChanged(homeTimerEarnedLabel, "已兑换 " + duration(day == null ? 0L : day.focusEarnedMs));
                }
                if (homeTimerSub.getVisibility() != View.GONE) homeTimerSub.setVisibility(View.GONE);
                if (homeTimerCollapsedSub != null) {
                    setTextIfChanged(homeTimerCollapsedSub, "倒计时 " + state.presetWork + " 分钟 · 不可提前停");
                }
                if (homeTimerHomeStatus != null) {
                    long totalDiscMs = (day == null ? 0L : (day.offlineMs + day.focusMs)) + state.offlineUnredeemedMs;
                    setTextIfChanged(homeTimerHomeStatus, totalDiscMs > 0L ? "今日 " + duration(totalDiscMs) : "未开启");
                    if (!Boolean.FALSE.equals(lastHomeTimerActive)) {
                        homeTimerHomeStatus.setTextColor(MUTED);
                        homeTimerHomeStatus.setBackground(shape(this, SURFACE_SUBTLE, 8));
                        lastHomeTimerActive = Boolean.FALSE;
                    }
                }
            }
            if (homeTimerRedeemHint != null) {
                boolean countdownMode = !activeStopwatch && (activeCountdown || timerTabMode == 1);
                homeTimerRedeemHint.setVisibility(countdownMode ? View.GONE : View.VISIBLE);
                setTextIfChanged(homeTimerRedeemHint, layFlat ? "躺平中暂停兑换"
                        : state.canClaimOffline(now) ? "已满 5 分钟，可立即领取" : "满 5 分钟可兑换");
            }
        }

        if (redeemHeaderTimerPill != null) {
            if (activeCountdown) {
                setTextIfChanged(redeemHeaderTimerPill, countdown(state.remaining(now)));
                redeemHeaderTimerPill.setVisibility(View.VISIBLE);
            } else if (activeStopwatch) {
                setTextIfChanged(redeemHeaderTimerPill, countdown(state.offlineElapsed(now)));
                redeemHeaderTimerPill.setVisibility(View.VISIBLE);
            } else {
                redeemHeaderTimerPill.setVisibility(View.GONE);
            }
        }

        if (redeemVoucherAmountTv != null && !redeemClaimInFlight) {
            FocusState.RedeemSummary s = state.redeemSummary(now, zone);
            long claimableMin = s.totalMs() / FocusState.MINUTE;
            long earnedMin = day == null ? 0L : day.exchangeEarnedMinutes();
            if (claimableMin != displayedVoucherClaimableMin) {
                displayedVoucherClaimableMin = claimableMin;
                setTextIfChanged(redeemVoucherAmountTv, String.valueOf(claimableMin));
            }
            if (earnedMin != displayedVoucherEarnedMin) {
                displayedVoucherEarnedMin = earnedMin;
                setTextIfChanged(redeemVoucherEarnedTv, "今日已兑换 " + earnedMin + " 分钟");
            }
            if (redeemOneClickBtn != null) {
                if (layFlat) {
                    redeemOneClickBtn.applyState(RedeemUi.Pressable3DButton.Mode.GOLD_DISABLED, "躺平模式今日暂停兑换");
                } else if (claimableMin > 0L) {
                    redeemOneClickBtn.applyState(RedeemUi.Pressable3DButton.Mode.GOLD_ENABLED, "一键兑换 " + claimableMin + " 分钟");
                } else {
                    redeemOneClickBtn.applyState(RedeemUi.Pressable3DButton.Mode.GOLD_DISABLED, "暂无可兑换时间");
                }
            }
            if (redeemVoucherCaptionTv != null) {
                if (layFlat) {
                    setTextIfChanged(redeemVoucherCaptionTv, "躺平模式 · 受限额度放开，今日暂停兑换");
                    redeemVoucherCaptionTv.setVisibility(View.VISIBLE);
                } else if (s.readySourceCount() > 0) {
                    setTextIfChanged(redeemVoucherCaptionTv, s.readySourceCount() + " 项正向行为已产生奖励");
                    redeemVoucherCaptionTv.setVisibility(View.VISIBLE);
                } else {
                    redeemVoucherCaptionTv.setVisibility(View.GONE);
                }
            }
            syncRedeemCardButton("apps", s.learningMs(), layFlat && state.pendingLearningMs >= FocusState.MINUTE);
            FocusState.Day todayStats = state.day(today.toString());
            TextView appsSub = redeemCardSubs.get("apps");
            if (appsSub != null) setTextIfChanged(appsSub, "今日学习 " + duration(todayStats.learningMs)
                    + " · 已兑 " + shortMinutes(todayStats.learningEarnedMs) + " 分");
            if (learningRedeemedLabel != null) setTextIfChanged(learningRedeemedLabel,
                    "已兑换 " + duration(todayStats.learningEarnedMs));
            if (restCard != null) {
                restCard.refresh(now, zone);
                syncRedeemCardButton(ScreenRest.KEY, s.restMs(), layFlat);
            }
            syncRedeemCardButton("timer", s.timerMs(), layFlat && state.offlineUnredeemedMs >= FocusState.MIN_OFFLINE_CLAIM_MS);
            syncRedeemCardButton("sleep", s.sleepMs(), layFlat && state.hasPendingEarlySleepReward(now, zone));
            TextView areaSub = redeemCardSubs.get(AreaCheckIn.CARD_KEY);
            if (areaSub != null) setTextIfChanged(areaSub, AreaCheckInUi.caption(state, now, zone));
            RedeemUi.Pressable3DButton areaButton = redeemCardBtns.get(AreaCheckIn.CARD_KEY);
            if (areaButton != null) {
                areaButton.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED,
                        s.areaMs() > 0L ? "+" + shortMinutes(s.areaMs()) + " 分钟" : "查看点位");
            }
            TextView wakeSub = redeemCardSubs.get("wake");
            if (wakeSub != null) setTextIfChanged(wakeSub, EarlyWakeUi.cardSubtitle(state, now, zone));
            if (wakeTopStatusLabel != null) {
                boolean hasWakeReward = s.wakeMs() > 0L;
                setTextIfChanged(wakeTopStatusLabel, EarlyWakeUi.cardRewardBadge(state, now, zone));
                wakeTopStatusLabel.setTextColor(hasWakeReward ? GREEN : MUTED);
            }
            if (wakeScheduleLabel != null) {
                setTextIfChanged(wakeScheduleLabel, EarlyWakeUi.cardScheduleLabel(state, now, zone));
            }
            if (wakeWeekWrap != null) {
                LocalDate wakeToday = EarlyWakeChallenge.date(now, zone);
                String wakeKey = wakeWeekKey(now, zone, wakeToday);
                if (!wakeKey.equals(lastWakeWeekKey)) {
                    lastWakeWeekKey = wakeKey;
                    wakeWeekWrap.removeAllViews();
                    wakeWeekWrap.addView(EarlyWakeUi.weekWakeStrip(this, state, wakeToday, now));
                }
            }
            RedeemUi.Pressable3DButton wakeButton = redeemCardBtns.get("wake");
            if (wakeButton != null) {
                if (layFlat && state.pendingEarlyWakeMs(now, zone) > 0L) {
                    wakeButton.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_DISABLED, "今日暂停");
                } else if (s.wakeMs() > 0L) {
                    wakeButton.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED,
                            "+" + shortMinutes(s.wakeMs()) + " 分钟");
                } else {
                    String urgent = EarlyWakeUi.sleepLockEntry(state, now, zone);
                    if ("早起打卡".equals(urgent) || "继续任务".equals(urgent)) {
                        wakeButton.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, urgent);
                    } else {
                        wakeButton.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_DISABLED, "+0 分钟");
                    }
                }
            }
            syncRedeemCardButton("todos", s.todoMs(), layFlat && state.pendingTodoRewardMs(now, today) > 0L);
            syncRedeemCardButton("habits", s.abstinenceMs(), layFlat);
            syncRedeemCardButton("steps", s.stepMs(), layFlat && state.claimableStepUnits(today) > 0);

            TextView habSub = redeemCardSubs.get("habits");
            if (habSub != null && !state.abstinences.isEmpty()) {
                FocusState.Abstinence primaryAbs = null;
                for (FocusState.Abstinence a : state.abstinences.values()) {
                    if (primaryAbs == null || (state.canClaimAbstinence(a, now) && !state.canClaimAbstinence(primaryAbs, now))) {
                        primaryAbs = a;
                    }
                }
                if (primaryAbs != null) {
                    setTextIfChanged(habSub, primaryAbs.name + " · 已坚持 "
                            + AbstinenceUi.formatSummaryDuration(state.abstinenceElapsedMs(primaryAbs, now)));
                }
            }
        }
    }

    private void syncRedeemCardButton(String key, long rewardMs, boolean pausedByLayFlat) {
        RedeemUi.Pressable3DButton btn = redeemCardBtns.get(key);
        if (btn == null) return;
        long mins = rewardMs / FocusState.MINUTE;
        if (pausedByLayFlat && "habits".equals(key)) {
            boolean anyReached = false;
            long now = System.currentTimeMillis();
            for (FocusState.Abstinence a : state.abstinences.values()) {
                if (state.canClaimAbstinence(a, now)) {
                    anyReached = true;
                    break;
                }
            }
            if (!anyReached) pausedByLayFlat = false;
        }
        if (pausedByLayFlat) {
            btn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_DISABLED, "今日暂停");
        } else if (mins > 0L) {
            btn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "+" + mins + " 分钟");
        } else {
            btn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_DISABLED, "+0 分钟");
        }
    }

    // =========================================================================
    // TAB 1: 规则 (Apps & Rules)
    // =========================================================================
    private void showSettingsRules() {
        if (settingsRulesDialog != null && settingsRulesDialog.isShowing()) return;
        settingsRules = column(this);
        renderRules(settingsRules, true);
        settingsRulesDialog = settingsPage(this, "应用规则", settingsRules, "应用规则",
                "学习应用积累待兑换时长，所有受限应用共用今日可用时长。");
        settingsRulesDialog.setOnDismissListener(d -> {
            if (d != settingsRulesDialog) return;
            settingsRulesDialog = null;
            settingsRules = null;
            refreshSettings();
        });
    }

    private void rules() {
        renderRules(pages, false);
    }

    private void renderRules(LinearLayout pages, boolean nested) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        rulesLockUntil = state.isRuleLockActive(now) ? state.ruleLock.untilMs : 0L;
        rulesLockFingerprint = state.ruleLock.stateFingerprint(now);
        boolean enabled = lastAccessibilityEnabled;
        LinearLayout titleBox = column(this);
        if (nested) {
            pages.addView(titleBox);
        } else {
            LinearLayout head = row(this);
            FrameLayout back = topBarBtn(R.drawable.ic_chevron_right, INK,
                    "返回首页", this::backToParent);
            back.setScaleX(-1f);
            head.addView(back);
            space(head, 12);
            LinearLayout hRow = titleWithInfo(this, "应用规则", 26, INK,
                    "应用规则",
                    "学习应用积累待兑换时长，所有受限应用共用今日可用时长。");
            if (Build.VERSION.SDK_INT >= 28) hRow.getChildAt(0).setAccessibilityHeading(true);
            titleBox.addView(hRow);
            gap(titleBox, 4);
            weight(head, titleBox);
            pages.addView(head);
        }
        LinearLayout statusPill = row(this);
        statusPill.setBackground(shape(this, enabled ? GREEN_SOFT : AMBER_SOFT, 10));
        statusPill.setPadding(dp(this, 10), dp(this, 4), dp(this, 10), dp(this, 4));
        View dot = new View(this);
        dot.setBackground(shape(this, enabled ? GREEN : AMBER, 4));
        statusPill.addView(dot, dp(this, 6), dp(this, 6));
        space(statusPill, 6);
        statusPill.addView(text(this, enabled ? "应用监测已开启" : guardState + " · 检查", 11,
                enabled ? GREEN : AMBER, true));
        if (!enabled) statusPill.setOnClickListener(v -> {
            tapHaptic(v);
            accessibilityNotice();
        });
        titleBox.addView(statusPill, -2, -2);
        gap(pages, 16);

        int learningCount = 0;
        for (FocusState.Rule rule : state.rules.values()) {
            if (rule.category() == FocusState.Category.LEARNING) learningCount++;
        }
        int limitedCount = state.rules.size() - learningCount;

        LinearLayout summary = row(this);
        summary.addView(miniStatCard("正向学习", learningCount + " 个", GREEN_SOFT, GREEN, () -> {
            if (ruleCategory == 0) return;
            pendingSubTabDir = -1;
            ruleCategory = 0;
            redraw();
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        space(summary, 10);
        summary.addView(miniStatCard("受限管控", limitedCount + " 个", BLUE_SOFT, BLUE, () -> {
            if (ruleCategory == 1) return;
            pendingSubTabDir = 1;
            ruleCategory = 1;
            redraw();
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        pages.addView(summary);
        gap(pages, 14);

        View ruleTabs = segments(new String[]{"学习 " + learningCount, "限制 " + limitedCount},
                ruleCategory, idx -> {
                    if (idx == ruleCategory) return;
                    haptic(navBar, state.hapticFeedback, HapticKind.NAV);
                    pendingSubTabDir = Integer.compare(idx, ruleCategory);
                    ruleCategory = idx;
                    redraw();
                });
        if (!nested) rulesGuideTarget = ruleTabs;
        if (nested && !state.isGuideCompleted(FocusState.GUIDE_RULES)) {
            LinearLayout tip = column(this);
            tip.setBackground(shape(this, BLUE_SOFT, 14));
            tip.setPadding(dp(this, 14), dp(this, 12), dp(this, 14), dp(this, 8));
            tip.addView(text(this, "学习应用按使用时的比例累积待兑换时长。受限应用共用今日可用时长，用完后会被拦截。", 13, INK, false));
            TextView done = text(this, "我知道了", 14, BLUE, true);
            done.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            done.setMinimumHeight(dp(this, 40));
            done.setOnClickListener(v -> {
                state.markGuideCompleted(FocusState.GUIDE_RULES);
                FocusStore.get(this).save();
                tip.setVisibility(View.GONE);
            });
            tip.addView(done);
            pages.addView(tip);
            gap(pages, 8);
        }
        pages.addView(ruleTabs);
        gap(pages, 12);

        LinearLayout listSection = column(this);
        FocusState.Category category = ruleCategory == 0
                ? FocusState.Category.LEARNING : FocusState.Category.LIMITED;
        boolean found = false;
        for (var entry : state.rules.entrySet()) {
            if (entry.getValue().category() != category) continue;
            found = true;
            listSection.addView(ruleCard(entry.getKey(), entry.getValue()));
            gap(listSection, 10);
        }
        if (!found) {
            LinearLayout empty = surfaceCard();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.addView(text(this, ruleCategory == 0 ? "添加学习应用，积累待兑换时长" : "选一个想少用的应用，从这里开始", 14, INK, true));
            listSection.addView(empty);
            gap(listSection, 12);
        }

        TextView addRule = primaryButton(this, "添加应用规则");
        addRule.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showAppPicker(this, state, ruleCategory == 0, this::changed);
        });
        listSection.addView(addRule, -1, -2);
        gap(listSection, 8);
        TextView allowlist = secondaryButton(this, "全局白名单 · " + state.globalAllowlist.size() + " 个应用"
                + (state.canAddToGlobalAllowlist(now) ? "" : " · 禁止新增"));
        allowlist.setOnClickListener(v -> SoberModeUi.showGlobalAllowlist(this, state, this::changed));
        listSection.addView(allowlist, -1, -2);
        pages.addView(listSection);
        if (pendingSubTabDir != 0) {
            int dir = pendingSubTabDir;
            pendingSubTabDir = 0;
            animateContentEnter(listSection, dir, 20, 180L);
        }
        gap(pages, 22);

        pages.addView(text(this, "时段与兑换", 18, INK, true));
        gap(pages, 10);

        LinearLayout sleep = surfaceCard();
        LinearLayout sleepTop = row(this);
        ImageView sleepIcon = new ImageView(this);
        sleepIcon.setImageResource(R.drawable.mascot_sleep);
        sleepIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sleepTop.addView(sleepIcon, dp(this, 44), dp(this, 44));
        space(sleepTop, 12);
        LinearLayout sleepCopy = column(this);
        sleepCopy.addView(text(this, "睡眠时段", 16, INK, true));
        weight(sleepTop, sleepCopy);
        SwitchView sleepSw = new SwitchView(this, state.bedtime && !state.bedtimeSuspended(FocusState.today().toString()));
        sleepSw.setContentDescription("启用睡眠时段");
        sleepSw.setOnToggleListener(on -> {
            long tNow = System.currentTimeMillis();
            ZoneId tZone = ZoneId.systemDefault();
            if (on) {
                sleepSw.setChecked(false, false);
                FocusSheets.confirmEnableBedtime(this, state, () -> {
                    sleepSw.setChecked(true, true);
                    changed();
                });
                return;
            }
            sleepSw.setChecked(true, false);
            if (RuleLockUi.rejectIfLocked(this, state, RuleLock.Item.EARLY_SLEEP)) return;
            if (state.isLayFlat()) {
                FocusSheets.confirmSuspendBedtime(this, state, this::changed);
                return;
            }
            int cost = state.earlySleepConfigCostMinutes(true, state.earlySleepRewardMinutes,
                    state.earlySleepRewardMinutes, false);
            boolean forcePaid = state.isSleepLocked(tNow, tZone);
            FocusSheets.confirmPaidChange(this, state, "sleep_config", "放弃睡眠时段锁定",
                    "关闭后将解除睡眠时段全应用强制锁定，并判定今日早睡挑战失败", cost, forcePaid,
                    () -> !RuleLockUi.rejectIfLocked(this, state, RuleLock.Item.EARLY_SLEEP), () -> {
                        state.failEarlySleepByConfigChange(System.currentTimeMillis(),
                                ZoneId.systemDefault(), "关闭夜间强制锁定", true);
                        changed();
                    });
        });
        sleepTop.addView(sleepSw);
        sleepTop.setOnClickListener(v -> sleepSw.performClick());
        sleep.addView(sleepTop);
        gap(sleep, 12);

        sleep.addView(FocusSheets.sleepScheduleButton(this, state, this::changed), -1, -2);
        pages.addView(sleep);
        gap(pages, 12);

        boolean layFlatMode = state.rateMode == FocusState.RateMode.LAY_FLAT;
        boolean indulgentMode = state.rateMode == FocusState.RateMode.INDULGENT;

        LinearLayout rates = surfaceCard();
        LinearLayout rateHead = row(this);
        weight(rateHead, text(this, "时间获取模式", 16, INK, true));
        int chipColor = layFlatMode ? PURPLE : indulgentMode ? AMBER : BLUE;
        int chipBg = layFlatMode ? PURPLE_SOFT : indulgentMode ? AMBER_SOFT : BLUE_SOFT;
        TextView modeChip = text(this, state.rateMode.label, 12, chipColor, true);
        modeChip.setSingleLine(true);
        modeChip.setBackground(shape(this, chipBg, 9));
        modeChip.setPadding(dp(this, 10), dp(this, 4), dp(this, 10), dp(this, 4));
        rateHead.addView(modeChip);
        rates.addView(rateHead);
        gap(rates, 12);
        TextView switchBtn = secondaryButton(this, "切换获取模式");
        switchBtn.setSingleLine(true);
        switchBtn.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showRateSettings(this, state, this::changed);
        });
        rates.addView(switchBtn, -1, -2);
        pages.addView(rates);
        gap(pages, 12);
        pages.addView(ruleLockEntry(false, now, zone));
    }

    private LinearLayout ruleLockEntry(boolean home, long now, ZoneId zone) {
        boolean active = state.isRuleLockActive(now);
        LinearLayout banner = row(this);
        banner.setBackground(touchCard(this, active ? AMBER_SOFT : SURFACE_SUBTLE,
                active ? amberStroke() : BORDER, 16));
        banner.setPadding(dp(this, 12), dp(this, 10), dp(this, 12), dp(this, 10));
        banner.addView(iconBadge(this, R.drawable.ic_lock, active ? CARD : BLUE_SOFT, active ? AMBER : BLUE,
                32, 15, 11));
        space(banner, 9);
        LinearLayout copy = column(this);
        copy.addView(text(this, active ? "规则锁定生效中 · 已锁 " + state.ruleLock.lockedCount(now) + " 项"
                : "规则锁定", 13, INK, true));
        gap(copy, 2);
        copy.addView(text(this, active ? "解锁于 " + RuleLockUi.formatUnlockTime(state.ruleLock.untilMs, zone)
                : "选择到期前要锁定的规则", 11, MUTED, false));
        weight(banner, copy);
        space(banner, 5);
        if (home) {
            homeRuleLockCountdown = text(this, "剩 " + RuleLockUi.formatLiveCountdown(state.ruleLock.remainingMs(now)),
                    10, AMBER, true);
            homeRuleLockCountdown.setFontFeatureSettings("tnum");
            homeRuleLockCountdown.setBackground(shape(this, CARD, 8));
            homeRuleLockCountdown.setPadding(dp(this, 7), dp(this, 4), dp(this, 7), dp(this, 4));
            banner.addView(homeRuleLockCountdown);
        } else {
            banner.addView(iconView(this, R.drawable.ic_chevron_right, 16, MUTED));
        }
        banner.setFocusable(true);
        banner.setOnClickListener(v -> {
            tapHaptic(v);
            RuleLockUi.showLockModeSheet(this, state, this::changed, null);
        });
        return banner;
    }

    private LinearLayout ruleCard(String pkg, FocusState.Rule rule) {
        LinearLayout card = surfaceCard();
        LinearLayout line = row(this);
        line.addView(appIcon(this, pkg, 42, 11));
        space(line, 12);

        LinearLayout copy = column(this);
        TextView name = text(this, rule.label(), 15, INK, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(name);

        String todayStr = FocusState.today().toString();
        long used = state.used(pkg, todayStr);
        String detail = (rule.category() == FocusState.Category.LEARNING ? "今日学习 " : "今日已用 ")
                + duration(used);
        TextView detailTv = text(this, detail, 12, MUTED, false);
        detailTv.setSingleLine(true);
        detailTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(detailTv);
        weight(line, copy);

        TextView edit = pillButton(this, "编辑", BLUE_SOFT, BLUE, 10, 34);
        edit.setSingleLine(true);
        edit.setOnClickListener(v -> {
            tapHaptic(v);
            FocusSheets.showRuleEditor(this, state, pkg, rule.label(), this::changed);
        });
        line.addView(edit);
        card.addView(line);

        return card;
    }

    // =========================================================================
    // TAB 2: 戒断 (Focus Garden Unified Abstinence Tracker)
    // =========================================================================
    private void abstinence() {
        if (openedAbstinenceDetailId != null) {
            FocusState.Abstinence detail = state.abstinences.get(openedAbstinenceDetailId);
            if (detail != null) {
                selectedAbstinenceId = detail.id;
                if (!detail.id.equals(abstinenceDiaryProject)) {
                    abstinenceDiaryProject = detail.id;
                    abstinenceDiaryDate = LocalDate.now();
                }
                abstinenceDashboard = new AbstinenceUi.Dashboard(this, state, detail, abstinenceDiaryDate,
                        date -> abstinenceDiaryDate = date, this::changed, this::closeAbstinenceDetail);
                abstinenceGuideTarget = abstinenceDashboard.guideTarget();
                pages.addView(abstinenceDashboard, -1, -2);
                return;
            }
            openedAbstinenceDetailId = null;
        }

        LinearLayout absHeader = row(this);
        absHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView absTitle = text(this, "戒断", 26, INK, true);
        if (Build.VERSION.SDK_INT >= 28) absTitle.setAccessibilityHeading(true);
        weight(absHeader, absTitle);

        LinearLayout newPill = row(this);
        newPill.setGravity(Gravity.CENTER_VERTICAL);
        newPill.setBackground(touch(this, BLUE_SOFT, 12));
        newPill.setPadding(dp(this, 11), dp(this, 7), dp(this, 11), dp(this, 7));
        newPill.addView(iconView(this, R.drawable.ic_plus, 14, BLUE));
        space(newPill, 4);
        TextView newPillTv = text(this, "新建", 12, BLUE, true);
        newPillTv.setSingleLine(true);
        newPill.addView(newPillTv);
        newPill.setMinimumHeight(dp(this, 34));
        newPill.setOnClickListener(v -> {
            tapHaptic(v);
            if (!state.canAddAbstinence()) {
                toast("最多同时开启 " + FocusState.MAX_ACTIVE_ABSTINENCES + " 个戒断目标");
                return;
            }
            FocusSheets.showAbstinenceEditor(this, state, null, null, this::changed);
        });
        absHeader.addView(newPill);
        space(absHeader, 8);
        absHeader.addView(pageSettingsButton(), dp(this, 38), dp(this, 38));
        pages.addView(absHeader);
        gap(pages, 10);

        abstinenceGardenHero = new AbstinenceUi.GardenHeroCard(this, state, () -> {
            if (!state.canAddAbstinence()) {
                toast("最多同时开启 " + FocusState.MAX_ACTIVE_ABSTINENCES + " 个戒断目标");
                return;
            }
            FocusSheets.showAbstinenceEditor(this, state, null, null, this::changed);
        }, this::changed);
        pages.addView(abstinenceGardenHero, -1, -2);
        gap(pages, 14);

        if (state.abstinences.isEmpty()) {
            LinearLayout emptyCard = surfaceCard();
            emptyCard.setGravity(Gravity.CENTER_HORIZONTAL);
            emptyCard.setPadding(dp(this, 18), dp(this, 22), dp(this, 18), dp(this, 20));
            emptyCard.addView(new AbstinenceUi.EmptySeedIllustrationView(this), dp(this, 128), dp(this, 98));
            gap(emptyCard, 8);
            TextView emptyTitle = text(this, "改变，从一颗种子开始", 16, INK, true);
            emptyTitle.setGravity(Gravity.CENTER);
            emptyCard.addView(emptyTitle);
            gap(emptyCard, 4);
            TextView emptySub = text(this, "选择一个想要改变的习惯", 12.5f, MUTED, false);
            emptySub.setGravity(Gravity.CENTER);
            emptySub.setLineSpacing(dp(this, 2), 1.35f);
            emptyCard.addView(emptySub);
            gap(emptyCard, 16);

            TextView startChallengeBtn = primaryButton(this, "开启新的戒断挑战");
            startChallengeBtn.setMinHeight(dp(this, 44));
            startChallengeBtn.setOnClickListener(v -> {
                tapHaptic(v);
                AbstinenceUi.showAddChallengeSheet(this, state, this::startAbstinencePreset,
                        () -> FocusSheets.showAbstinenceEditor(this, state, null, null, this::changed));
            });
            abstinenceGuideTarget = startChallengeBtn;
            emptyCard.addView(startChallengeBtn, -1, -2);
            pages.addView(emptyCard, -1, -2);
        } else {
            LinearLayout secHead = row(this);
            secHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView secTitle = text(this, "我的戒断", 16, INK, true);
            if (Build.VERSION.SDK_INT >= 28) secTitle.setAccessibilityHeading(true);
            weight(secHead, secTitle);
            TextView countPill = text(this, "进行中 " + state.abstinences.size() + " / " + FocusState.MAX_ACTIVE_ABSTINENCES,
                    12, BLUE, true);
            countPill.setFontFeatureSettings("tnum");
            countPill.setSingleLine(true);
            countPill.setBackground(shape(this, BLUE_SOFT, 10));
            countPill.setPadding(dp(this, 10), dp(this, 4), dp(this, 10), dp(this, 4));
            secHead.addView(countPill);
            pages.addView(secHead);
            gap(pages, 10);

            for (FocusState.Abstinence item : state.abstinences.values()) {
                AbstinenceUi.ActiveAbstinenceCard card = new AbstinenceUi.ActiveAbstinenceCard(
                        this, state, item, picked -> openAbstinenceDetail(picked.id), this::changed);
                if (abstinenceGuideTarget == null) abstinenceGuideTarget = card;
                liveAbstinenceCards.add(card);
                pages.addView(card);
                gap(pages, 10);
            }
            gap(pages, 4);

            TextView addMoreBtn;
            if (state.canAddAbstinence()) {
                addMoreBtn = secondaryButton(this, "添加更多挑战");
                addMoreBtn.setMinHeight(dp(this, 44));
                addMoreBtn.setOnClickListener(v -> {
                    tapHaptic(v);
                    AbstinenceUi.showAddChallengeSheet(this, state, this::startAbstinencePreset,
                            () -> FocusSheets.showAbstinenceEditor(this, state, null, null, this::changed));
                });
            } else {
                addMoreBtn = pillButton(this,
                        "已达同时进行上限（" + state.abstinences.size() + "/" + FocusState.MAX_ACTIVE_ABSTINENCES + "）",
                        BLUE_DISABLED_BG, BLUE_DISABLED_TEXT, 14, 44);
                addMoreBtn.setEnabled(false);
            }
            pages.addView(addMoreBtn, -1, -2);
        }
    }

    private void openAbstinenceDetail(String id) {
        if (id == null || !state.abstinences.containsKey(id)) return;
        selectedAbstinenceId = id;
        openedAbstinenceDetailId = id;
        transitionStage(0, 1);
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    private void closeAbstinenceDetail() {
        openedAbstinenceDetailId = null;
        transitionStage(0, -1);
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    private void startAbstinencePreset(AbstinenceUi.ChallengePreset preset) {
        for (FocusState.Abstinence existing : state.abstinences.values()) {
            if (preset.name().equals(existing.name)) {
                toast("「" + preset.name() + "」已在进行中");
                openAbstinenceDetail(existing.id);
                return;
            }
        }
        if (!state.canAddAbstinence()) {
            toast("最多同时开启 " + FocusState.MAX_ACTIVE_ABSTINENCES + " 个戒断目标");
            return;
        }
        long now = System.currentTimeMillis();
        String newId = java.util.UUID.randomUUID().toString();
        state.addAbstinenceTracked(newId, preset.name(), now,
                preset.targetHours(), preset.rewardMinutes(), preset.subtitle(), 0.0,
                preset.iconIndex(), null, now, preset.treeSpecies());
        selectedAbstinenceId = newId;
        openedAbstinenceDetailId = null;
        changed();
        toast("已开启戒断「" + preset.name() + "」");
    }

    private void openPageSettings() {
        FocusState.Abstinence item = openedAbstinenceDetailId == null ? null
                : state.abstinences.get(openedAbstinenceDetailId);
        if (tab != ABSTINENCE_PAGE || item == null) {
            openSettings();
            return;
        }

        LinearLayout body = column(this);
        Dialog[] panel = {null};

        body.addView(FocusSheets.settingsSectionTitle(this, "当前项目 · " + item.name));
        gap(body, 6);
        LinearLayout projectGroup = FocusSheets.settingsGroupCard(this, CARD);
        projectGroup.addView(FocusSheets.groupedNavRow(this, R.drawable.ic_edit, BLUE_SOFT, BLUE,
                "编辑当前项目", null, null, 0, 0, null, () -> {
                    if (panel[0] != null) panel[0].dismiss();
                    FocusSheets.showAbstinenceEditor(this, state, item.id, item, this::changed);
                }));
        FocusSheets.addGroupDivider(projectGroup);
        projectGroup.addView(FocusSheets.groupedNavRow(this, R.drawable.ic_plus, GREEN_SOFT, GREEN,
                "新建戒断", null, null, 0, 0, null, () -> {
                    if (panel[0] != null) panel[0].dismiss();
                    if (!state.canAddAbstinence()) {
                        toast("最多同时开启 " + FocusState.MAX_ACTIVE_ABSTINENCES + " 个戒断目标");
                        return;
                    }
                    FocusSheets.showAbstinenceEditor(this, state, null, null, () -> {
                        for (String id : state.abstinences.keySet()) selectedAbstinenceId = id;
                        changed();
                        openAbstinenceDetail(selectedAbstinenceId);
                    });
                }));
        body.addView(projectGroup);

        if (state.abstinences.size() > 1) {
            gap(body, 14);
            body.addView(FocusSheets.settingsSectionTitle(this, "切换其他戒断"));
            gap(body, 6);
            LinearLayout switchGroup = FocusSheets.settingsGroupCard(this, CARD);
            boolean first = true;
            for (FocusState.Abstinence project : state.abstinences.values()) {
                if (project.id.equals(item.id)) continue;
                if (!first) FocusSheets.addGroupDivider(switchGroup);
                first = false;
                switchGroup.addView(FocusSheets.groupedNavRow(this,
                        0, 0, 0,
                        project.name, null, null, 0, 0, null, () -> {
                            if (panel[0] != null) panel[0].dismiss();
                            openAbstinenceDetail(project.id);
                        }));
            }
            body.addView(switchGroup);
        }

        gap(body, 14);
        body.addView(FocusSheets.settingsSectionTitle(this, "系统"));
        gap(body, 6);
        LinearLayout appGroup = FocusSheets.settingsGroupCard(this, CARD);
        appGroup.addView(FocusSheets.groupedNavRow(this, R.drawable.ic_settings, PURPLE_SOFT, PURPLE,
                "应用设置", null, null, 0, 0, null, () -> {
                    if (panel[0] != null) panel[0].dismiss();
                    openSettings();
                }));
        body.addView(appGroup);

        panel[0] = rightSheet(this, "戒断设置", body);
    }

    private static String formatAbstinenceElapsed(long elapsedMs) {
        long totalSec = Math.max(0L, elapsedMs / 1000L);
        long days = totalSec / 86400L;
        long hrs = (totalSec % 86400L) / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (days > 0L) {
            return String.format(Locale.ROOT, "%d 天 %02d:%02d:%02d", days, hrs, mins, secs);
        }
        return String.format(Locale.ROOT, "%02d:%02d:%02d", hrs, mins, secs);
    }

    private static String formatAbstinenceCompact(long ms) {
        long mins = Math.max(0L, ms / FocusState.MINUTE);
        long days = mins / (24L * 60L);
        long hrs = (mins % (24L * 60L)) / 60L;
        long remMins = mins % 60L;
        if (days > 0L) return days + " 天 " + hrs + " 小时";
        if (hrs > 0L) return hrs + " 小时 " + remMins + " 分钟";
        return Math.max(0L, ms / 1000L) < 60L ? (ms / 1000L) + " 秒" : remMins + " 分钟";
    }

    // =========================================================================
    // TAB 3: 洞察 (Insights & Timeline)
    // =========================================================================
    private void insights() {
        LinearLayout head = row(this);
        LinearLayout titleBox = row(this);
        TextView h = text(this, "洞察", 26, INK, true);
        if (Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        titleBox.addView(h);
        if (insightSample != null && insightsMode == 0) {
            space(titleBox, 10);
            TextView badge = pillButton(this, showingSample ? "示例数据" : "真实数据", BLUE_SOFT, BLUE, 10, 30);
            badge.setTextSize(12);
            badge.setOnClickListener(v -> {
                tapHaptic(v);
                showingSample = !showingSample;
                trendIndex = -1;
                redraw();
            });
            titleBox.addView(badge, -2, -2);
        }
        weight(head, titleBox);
        space(head, 8);
        head.addView(pageSettingsButton(), dp(this, 38), dp(this, 38));
        pages.addView(head);
        gap(pages, 14);

        View insightsTabs = segments(new String[]{"数据统计", "时间线"}, insightsMode, idx -> {
            if (idx == insightsMode) return;
            haptic(navBar, state.hapticFeedback, HapticKind.NAV);
            pendingSubTabDir = Integer.compare(idx, insightsMode);
            insightsMode = idx;
            redraw();
        });
        insightsGuideTarget = insightsTabs;
        pages.addView(insightsTabs);
        gap(pages, 14);

        LocalDate today = FocusState.today();
        LocalDate selected = today.minusDays(dayOffset);
        FocusState.Day selectedDay = state.days.getOrDefault(selected.toString(), new FocusState.Day());

        LinearLayout bodySection = column(this);
        if (insightsMode == 0) {
            insightsStats(bodySection, today, showingSample ? insightSample : state);
        } else {
            insightsTimeline(bodySection, today, selected, selectedDay);
        }
        pages.addView(bodySection);
        if (pendingSubTabDir != 0) {
            int dir = pendingSubTabDir;
            pendingSubTabDir = 0;
            animateContentEnter(bodySection, dir, 20, 180L);
        }
    }

    private LinearLayout guardSummary(long now) {
        ZoneId zone = ZoneId.systemDefault();
        long start = FocusState.logicDayStartMs(FocusState.logicDate(now, zone), zone);
        GuardHistory guard = state.guard;
        var summary = guard.summary(start, now);
        String ratio = summary.observed() == 0 ? "—" : String.format(Locale.ROOT, "%.1f%%",
                100.0 * summary.connected() / summary.observed());
        LinearLayout card = column(this);
        card.setPadding(dp(this, 16), dp(this, 14), dp(this, 16), dp(this, 14));
        card.setBackground(touchCard(this, CARD, BORDER, 18));
        LinearLayout head = row(this);
        weight(head, text(this, "今日守护完整率", 15, INK, true));
        head.addView(text(this, ratio, 17, BLUE, true));
        space(head, 6);
        head.addView(iconView(this, R.drawable.ic_chevron_right, 16, MUTED));
        card.addView(head);
        gap(card, 6);
        card.addView(text(this, "已观测 " + duration(summary.observed()) + " · 中断 "
                + summary.interruptions() + " 次 · " + duration(summary.interrupted()), 13, MUTED, false));
        card.setOnClickListener(v -> {
            LinearLayout list = column(this);
            list.addView(text(this, "每日 04:00 起，按已连接时长占可确认时长的比例统计。未运行、休眠漏采和状态不明的时间不参与计算。系统无法确认是谁关闭了开关。", 14, INK_SUB, false));
            gap(list, 10);
            list.addView(text(this, guard.strict ? "严格守护模式已开启" : "严格守护模式已关闭", 14, BLUE, true));
            list.addView(text(this, "今日确认超过宽限期的时长 " + duration(summary.excluded()), 13, MUTED, false));
            int rows = 0;
            for (int i = guard.spans.size() - 1; i >= 0 && rows < 50; i--) {
                var span = guard.spans.get(i);
                if (span.status() == GuardHistory.Status.CONNECTED) continue;
                String label = span.status() == GuardHistory.Status.OFF
                        ? "无障碍开关关闭" : "权限仍开启，服务断开";
                String from = Instant.ofEpochMilli(span.start()).atZone(zone).format(GUARD_TIME);
                String to = Instant.ofEpochMilli(span.end()).atZone(zone).format(GUARD_TIME);
                gap(list, 14);
                list.addView(text(this, label + " · " + duration(span.end() - span.start()), 14, INK, true));
                list.addView(text(this, from + " – " + to, 12, MUTED, false));
                list.addView(text(this, span.excludedFrom() > 0
                        ? "严格模式生效 " + duration(span.end() - span.excludedFrom()) : "未影响收益", 12, MUTED, false));
                rows++;
            }
            if (rows == 0) list.addView(text(this, "暂无守护中断记录", 14, MUTED, false));
            bottomSheet(this, "守护中断记录", "最近 31 天 · 最多显示 50 条", list);
        });
        return card;
    }

    private static final DateTimeFormatter GUARD_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT);

    private void insightsStats(LinearLayout target, LocalDate today, FocusState data) {
        long now = System.currentTimeMillis();
        if (data == state) {
            target.addView(guardSummary(now));
            gap(target, 12);
        }
        DisciplineInsights.populate(this, target, data, today, now, disciplinePeriod, customDisciplineRange, period -> {
            if (disciplinePeriod == period) return;
            trendIndex = -1;
            disciplinePeriod = period;
            redraw();
        }, () -> DisciplineInsights.chooseDates(this, today, customDisciplineRange, range -> {
            trendIndex = -1;
            customDisciplineRange = range;
            disciplinePeriod = DisciplineInsights.Period.CUSTOM;
            redraw();
        }));
        gap(target, 12);

        DisciplineInsights.Range range = DisciplineInsights.Range.of(disciplinePeriod, today, customDisciplineRange);
        var bars = InsightChart.bars(data, today, now, disciplinePeriod, range, trendMetric);
        var picked = trendIndex >= 0 && trendIndex < bars.size() ? bars.get(trendIndex) : null;
        DisciplineInsights.Range detailRange = picked == null ? range : picked.range();
        LinearLayout trend = surfaceCard();
        LinearLayout header = row(this);
        weight(header, text(this, disciplinePeriod == DisciplineInsights.Period.DAY ? "近 7 天对比" : "时间趋势", 16, INK, true));
        String detailLabel = picked != null ? detailRange.label() : switch (disciplinePeriod) {
            case DAY -> "今天";
            case WEEK -> "本周";
            case MONTH -> "本月";
            case YEAR -> "今年";
            case CUSTOM -> "所选时段";
        };
        long value = picked != null ? picked.value() : disciplinePeriod == DisciplineInsights.Period.DAY
                ? bars.get(bars.size() - 1).value() : bars.stream().mapToLong(InsightChart.Bar::value).sum();
        TextView summary = text(this, detailLabel + "  " + DisciplineInsights.compact(value), 13, trendMetric.color(), true);
        summary.setFontFeatureSettings("tnum");
        header.addView(summary, -2, -2);
        trend.addView(header);
        gap(trend, 10);

        LinearLayout metrics = row(this);
        for (InsightChart.Metric metric : InsightChart.Metric.values()) {
            boolean active = metric == trendMetric;
            TextView label = text(this, metric.label, 13, active ? metric.color() : MUTED, active);
            label.setGravity(Gravity.CENTER);
            label.setMinHeight(dp(this, 34));
            label.setSelected(active);
            if (active) label.setBackground(shape(this, (metric.color() & 0x00ffffff) | 0x20000000, 10));
            label.setOnClickListener(v -> {
                if (trendMetric == metric) return;
                tapHaptic(v);
                trendMetric = metric;
                redraw();
            });
            weight(metrics, label);
        }
        trend.addView(metrics);
        gap(trend, 12);

        long max = bars.stream().mapToLong(InsightChart.Bar::value).max().orElse(0);
        LinearLayout chart = row(this);
        for (int i = 0; i < bars.size(); i++) {
            int index = i;
            var bar = bars.get(i);
            boolean active = bar == picked;
            LinearLayout col = column(this);
            col.addView(new InsightChart(this, bar.value(), max, trendMetric.color(), active), -1, dp(this, 78));
            gap(col, 7);
            String axis = bars.size() > 8 && i % 2 != 0 && !active ? "" : bar.label();
            TextView date = text(this, axis, 11, active ? trendMetric.color() : MUTED, active);
            date.setSingleLine();
            date.setAutoSizeTextTypeUniformWithConfiguration(8, 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            date.setGravity(Gravity.CENTER);
            col.addView(date, -1, dp(this, 20));
            col.setSelected(active);
            col.setContentDescription(bar.range().label() + "，" + trendMetric.label + " " + duration(bar.value()));
            if (bar.future()) {
                col.setAlpha(0.4f);
                col.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            } else {
                col.setOnClickListener(v -> {
                    tapHaptic(v);
                    trendIndex = active ? -1 : index;
                    if (!showingSample && !active && bar.range().start().equals(bar.range().end())) {
                        long offset = today.toEpochDay() - bar.range().start().toEpochDay();
                        if (offset >= 0 && offset <= 6) dayOffset = (int) offset;
                    }
                    redraw();
                });
            }
            weight(chart, col);
        }
        trend.addView(chart);
        target.addView(trend);
        gap(target, 16);

        LinearLayout appHeader = row(this);
        weight(appHeader, text(this, "应用时长", 16, INK, true));
        appHeader.addView(text(this, detailRange.label(), 12, MUTED, false));
        target.addView(appHeader);
        gap(target, 10);

        Map<String, Long> usage = new LinkedHashMap<>();
        String start = detailRange.start().toString(), end = detailRange.end().toString();
        data.days.forEach((date, day) -> {
            if (date.compareTo(start) >= 0 && date.compareTo(end) <= 0)
                day.usage.forEach((pkg, time) -> usage.merge(pkg, time, Long::sum));
        });
        var entries = new ArrayList<>(usage.entrySet());
        entries.sort(java.util.Map.Entry.comparingByValue(Comparator.reverseOrder()));
        LinearLayout detail = surfaceCard();
        if (entries.isEmpty()) {
            detail.addView(text(this, "这段时间暂无应用使用记录", 13, MUTED, false));
        } else {
            long topUsage = Math.max(1L, entries.get(0).getValue());
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.get(i);
                FocusState.Rule rule = state.rules.get(entry.getKey());
                boolean isLearn = rule != null && rule.category() == FocusState.Category.LEARNING;

                LinearLayout r = row(this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(appIcon(this, entry.getKey(), 34, 9));
                space(r, 10);
                LinearLayout info = column(this);
                LinearLayout topLine = row(this);
                topLine.setGravity(Gravity.CENTER_VERTICAL);
                weight(topLine, text(this, rule == null ? resolveAppLabel(entry.getKey()) : rule.label(), 14, INK, true));
                if (rule != null) {
                    TextView cat = text(this, isLearn ? "学习" : "限制", 10, isLearn ? GREEN : BLUE, true);
                    cat.setBackground(shape(this, isLearn ? GREEN_SOFT : BLUE_SOFT, 6));
                    cat.setPadding(dp(this, 6), dp(this, 2), dp(this, 6), dp(this, 2));
                    topLine.addView(cat);
                    space(topLine, 6);
                }
                TextView durTv = text(this, duration(entry.getValue()), 13, INK, true);
                durTv.setFontFeatureSettings("tnum");
                topLine.addView(durTv);
                info.addView(topLine);
                gap(info, 5);
                CapsuleBar bar = new CapsuleBar(this);
                bar.setColors(LINE, isLearn ? GREEN : BLUE);
                bar.setProgress((float) entry.getValue() / topUsage);
                info.addView(bar, -1, dp(this, 4));
                weight(r, info);
                detail.addView(r);
                if (i + 1 < entries.size()) gap(detail, 12);
            }
        }
        target.addView(detail);
    }

    private void insightsTimeline(LinearLayout target, LocalDate today, LocalDate selected, FocusState.Day selectedDay) {
        LinearLayout dateNav = row(this);
        dateNav.setBackground(cardBg(this, CARD, BORDER, 16));
        dateNav.setPadding(dp(this, 10), dp(this, 8), dp(this, 10), dp(this, 8));

        boolean canPrev = dayOffset < 6;
        LinearLayout prevBtn = row(this);
        prevBtn.setGravity(Gravity.CENTER);
        prevBtn.setMinimumHeight(dp(this, 34));
        prevBtn.setPadding(dp(this, 10), dp(this, 6), dp(this, 12), dp(this, 6));
        prevBtn.setBackground(touch(this, SURFACE_SUBTLE, 10));
        prevBtn.setAlpha(canPrev ? 1f : 0.55f);
        prevBtn.setEnabled(canPrev);
        prevBtn.setFocusable(canPrev);
        ImageView prevIcon = iconView(this, R.drawable.ic_chevron_right, 14, canPrev ? INK : MUTED);
        prevIcon.setRotation(180f);
        prevBtn.addView(prevIcon);
        space(prevBtn, 3);
        TextView prevLabel = text(this, "前一天", 13, canPrev ? INK : MUTED, true);
        prevLabel.setSingleLine(true);
        prevBtn.addView(prevLabel);
        prevBtn.setContentDescription("前一天");
        prevBtn.setOnClickListener(v -> {
            if (dayOffset < 6) {
                tapHaptic(v);
                dayOffset++;
                redraw();
            }
        });

        TextView centerDate = text(this, selected.equals(today) ? "今天 · " + selected.format(DATE) : selected.format(DATE),
                14, INK, true);
        centerDate.setFontFeatureSettings("tnum");
        centerDate.setSingleLine(true);
        centerDate.setGravity(Gravity.CENTER);

        boolean canNext = dayOffset > 0;
        LinearLayout nextBtn = row(this);
        nextBtn.setGravity(Gravity.CENTER);
        nextBtn.setMinimumHeight(dp(this, 34));
        nextBtn.setPadding(dp(this, 12), dp(this, 6), dp(this, 10), dp(this, 6));
        nextBtn.setBackground(touch(this, SURFACE_SUBTLE, 10));
        nextBtn.setAlpha(canNext ? 1f : 0.55f);
        nextBtn.setEnabled(canNext);
        nextBtn.setFocusable(canNext);
        TextView nextLabel = text(this, "后一天", 13, canNext ? INK : MUTED, true);
        nextLabel.setSingleLine(true);
        nextBtn.addView(nextLabel);
        space(nextBtn, 3);
        nextBtn.addView(iconView(this, R.drawable.ic_chevron_right, 14, canNext ? INK : MUTED));
        nextBtn.setContentDescription("后一天");
        nextBtn.setOnClickListener(v -> {
            if (dayOffset > 0) {
                tapHaptic(v);
                dayOffset--;
                redraw();
            }
        });

        dateNav.addView(prevBtn);
        weight(dateNav, centerDate);
        dateNav.addView(nextBtn);
        target.addView(dateNav);
        gap(target, 12);

        LinearLayout stream = surfaceCard();
        if (selectedDay.events.isEmpty()) {
            stream.setGravity(Gravity.CENTER_HORIZONTAL);
            stream.setPadding(dp(this, 20), dp(this, 20), dp(this, 20), dp(this, 20));
            stream.addView(text(this, "当天暂无记录", 13.5f, MUTED, false));
        } else {
            for (int i = selectedDay.events.size() - 1; i >= 0; i--) {
                FocusState.Event ev = selectedDay.events.get(i);
                int accent = switch (ev.type()) {
                    case "FOCUS", "OFFLINE" -> BLUE;
                    case "SIGN_IN" -> GREEN;
                    case "HABIT" -> GREEN;
                    case "SLEEP", "SCREEN_REST", "DEBUG" -> PURPLE;
                    case "SOBER", "RESET" -> CYAN;
                    case "REWARD" -> AMBER;
                    case "VAULT", "CONFIG" -> INK_SUB;
                    default -> AMBER;
                };
                int soft = switch (ev.type()) {
                    case "FOCUS", "OFFLINE" -> BLUE_SOFT;
                    case "SIGN_IN" -> GREEN_SOFT;
                    case "HABIT" -> GREEN_SOFT;
                    case "SLEEP", "SCREEN_REST", "DEBUG" -> PURPLE_SOFT;
                    case "SOBER", "RESET" -> CYAN_SOFT;
                    case "REWARD" -> AMBER_SOFT;
                    case "VAULT", "CONFIG" -> SURFACE_SUBTLE;
                    default -> AMBER_SOFT;
                };

                LinearLayout row = row(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                View dot = new View(this);
                dot.setBackground(shape(this, accent, 5));
                row.addView(dot, dp(this, 8), dp(this, 8));
                space(row, 10);

                String hm = Instant.ofEpochMilli(ev.timeMs()).atZone(ZoneId.systemDefault()).toLocalTime().format(TIME_HM);
                TextView timeTv = text(this, hm, 12, MUTED, true);
                timeTv.setFontFeatureSettings("tnum");
                row.addView(timeTv);
                space(row, 10);

                LinearLayout copy = column(this);
                copy.addView(text(this, ev.title(), 14, INK, true));
                if (!ev.detail().isEmpty()) {
                    TextView detail = text(this, ev.detail(), 12, INK_SUB, false);
                    detail.setMaxLines(1);
                    detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    copy.addView(detail);
                    row.setMinimumHeight(dp(this, 50));
                    row.setOnClickListener(v -> infoDialog(this, R.drawable.ic_timeline, soft, accent, ev.title(),
                            Instant.ofEpochMilli(ev.timeMs()).atZone(ZoneId.systemDefault()).toLocalDate() + "  " + hm + (ev.deltaMs() == 0 ? "" : "\n" +
                            ("VAULT".equals(ev.type()) ? "可用时长变动 " : ev.deltaMs() > 0 ? "时间收入 " : "时间支出 ")
                            + (ev.deltaMs() > 0 ? "+" : "−") + FocusState.timeLabel(ev.deltaMs())) + "\n\n" + ev.detail(), "知道了"));
                }
                weight(row, copy);

                if (ev.deltaMs() != 0) {
                    boolean pos = ev.deltaMs() > 0;
                    TextView delta = text(this, (pos ? "+" : "-") + duration(Math.abs(ev.deltaMs())),
                            11, pos ? accent : INK_SUB, true);
                    delta.setFontFeatureSettings("tnum");
                    delta.setBackground(shape(this, soft, 8));
                    delta.setPadding(dp(this, 8), dp(this, 4), dp(this, 8), dp(this, 4));
                    row.addView(delta);
                }
                stream.addView(row);
                if (i > 0) {
                    gap(stream, 9);
                    View line = new View(this);
                    line.setBackgroundColor(LINE);
                    stream.addView(line, -1, dp(this, 1));
                    gap(stream, 9);
                }
            }
        }
        target.addView(stream);
    }

    // =========================================================================
    // Shared UI Helpers & System Actions
    // =========================================================================
    private LinearLayout surfaceCard() {
        LinearLayout card = column(this);
        card.setBackground(cardBg(this, CARD, BORDER, 20));
        card.setPadding(dp(this, 16), dp(this, 15), dp(this, 16), dp(this, 15));
        elevate(card, 1.5f);
        return card;
    }

    View pageSettingsButton() {
        View button = topBarBtn(R.drawable.ic_settings, INK, "设置", this::openPageSettings);
        elevate(button, 0);
        return button;
    }

    private FrameLayout topBarBtn(int iconRes, int tint, String desc, Runnable action) {
        int bg = (isDark() ? 0xe6000000 : 0xf2000000) | ((isDark() ? SURFACE_SUBTLE : CARD) & 0x00ffffff);
        FrameLayout btn = iconBadge(this, iconRes, bg, tint, 38, 19, 12);
        btn.setBackground(touchCard(this, bg, BORDER, 12));
        elevate(btn, 4);
        btn.setContentDescription(desc);
        btn.setOnClickListener(v -> {
            tapHaptic(v);
            action.run();
        });
        return btn;
    }

    private LinearLayout miniStatCard(String label, String value, int bg, int tint, Runnable onClick) {
        LinearLayout card = column(this);
        card.setBackground(touchCard(this, CARD, BORDER, 18));
        card.setPadding(dp(this, 14), dp(this, 12), dp(this, 14), dp(this, 12));
        elevate(card, 1.5f);
        TextView tag = text(this, label, 12, tint, true);
        tag.setBackground(shape(this, bg, 8));
        tag.setPadding(dp(this, 8), dp(this, 3), dp(this, 8), dp(this, 3));
        card.addView(tag, -2, -2);
        gap(card, 8);
        card.addView(text(this, value, 20, INK, true));
        card.setOnClickListener(v -> {
            tapHaptic(v);
            onClick.run();
        });
        return card;
    }

    private LinearLayout segments(String[] labels, int selected, java.util.function.IntConsumer listener) {
        LinearLayout options = row(this);
        options.setPadding(dp(this, 4), dp(this, 4), dp(this, 4), dp(this, 4));
        options.setBackground(cardBg(this, SURFACE_SUBTLE, BORDER, 15));
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean active = selected == i;
            TextView chip = text(this, labels[i], 13, active ? BLUE : MUTED, active);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(this, 36));
            chip.setSelected(active);
            if (active) {
                chip.setBackground(shape(this, CARD, 12));
                elevate(chip, 1.5f);
            }
            chip.setOnClickListener(v -> listener.accept(index));
            weight(options, chip);
            if (i + 1 < labels.length) space(options, 4);
        }
        return options;
    }

    private List<String> packagesForCategory(FocusState.Category category) {
        List<String> list = new ArrayList<>();
        for (var entry : state.rules.entrySet()) {
            if (entry.getValue().category() == category) list.add(entry.getKey());
        }
        return list;
    }

    static void setTextIfChanged(TextView view, String value) {
        if (view == null) return;
        String localized = AppLanguage.t(value);
        if (!localized.contentEquals(view.getText())) view.setText(localized);
    }

    void accessibilityNotice() {
        if (!canOpenAccessibilitySettings()) return;
        confirmDialog(this, R.drawable.ic_shield, BLUE_SOFT, BLUE,
                "启用前了解用途",
                getString(R.string.accessibility_description),
                "取消", "打开系统设置", false,
                () -> {
                    if (canOpenAccessibilitySettings()) startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                });
    }

    private boolean canOpenAccessibilitySettings() {
        return KeepAliveManager.allowGuardSettings(this, RuleLock.Item.ACCESSIBILITY,
                FocusService.isConnected() && KeepAliveManager.hasAccessibilityPermission(this));
    }

    private boolean canChangeKeepAliveWallpaper() {
        return KeepAliveManager.allowGuardSettings(this, RuleLock.Item.KEEP_ALIVE_WALLPAPER,
                KeepAliveManager.isLiveWallpaperActive(this));
    }

    private void launchWallpaperPicker() {
        if (!canChangeKeepAliveWallpaper()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*");
            startActivityForResult(intent, REQ_PICK_WALLPAPER);
        } catch (Exception e) {
            try {
                startActivityForResult(new Intent(Intent.ACTION_PICK).setType("image/*"), REQ_PICK_WALLPAPER);
            } catch (Exception ex) {
                KeepAliveManager.openLiveWallpaperChooser(this);
            }
        }
    }

    private void refreshSettings() {
        if (settingsMenu != null && !isFinishing() && !isDestroyed()) settingsMenu.refresh().run();
    }

    private void closeSettings() {
        if (settingsRulesDialog != null) settingsRulesDialog.dismiss();
        if (settingsMenu != null) settingsMenu.dialog().dismiss();
    }

    private void openGuard() {
        if (liveKeepAliveSheet != null && liveKeepAliveSheet.isShowing()) return;
        liveKeepAliveSheet = FocusSheets.showKeepAliveSheet(this, state, this::changed, this::launchWallpaperPicker, back -> {
            liveKeepAliveSheet = null;
            if (back) refreshSettings();
        });
    }

    private void openSettings() {
        if (settingsMenu != null && settingsMenu.dialog().isShowing()) return;
        settingsMenu = FocusSheets.showSettings(this, state,
                this::showSettingsRules,
                () -> RuleLockUi.showLockModeSheet(this, state, this::changed, this::refreshSettings),
                this::openGuard,
                this::changed,
                () -> FocusSheets.showRateSettings(this, state, this::changed, this::refreshSettings),
                this::pinWidget, this::addQuickTile,
                () -> backupUi.showSettings(this::refreshSettings),
                () -> FocusSheets.showDebugSheet(this, state, this::changed, this::refreshSettings),
                () -> FocusSheets.showFeedbackSheet(this, this::refreshSettings),
                () -> updatePanel.open(this::refreshSettings), this::refreshSettings);
        settingsMenu.dialog().setOnDismissListener(d -> {
            if (settingsMenu != null && settingsMenu.dialog() == d) settingsMenu = null;
        });
    }

    private void pinWidget() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (!manager.isRequestPinAppWidgetSupported()
                || !manager.requestPinAppWidget(new ComponentName(this, FocusWidget.class), null, null)) {
            toast("请在桌面长按，打开小组件列表添加「专注与结余」");
        }
    }

    private void addQuickTile() {
        if (Build.VERSION.SDK_INT >= 33) {
            getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                    new ComponentName(this, FocusTile.class), getString(R.string.focus_tile),
                    Icon.createWithResource(this, R.drawable.ic_tile), getMainExecutor(),
                    result -> {
                        if (result >= 1000) toast("请在快捷设置编辑页查找「松时」");
                    });
        } else {
            toast("请在快捷设置编辑页添加「松时」");
        }
    }

    private void changed() {
        TimerReceiver.changed(this);
        FocusService.refreshConnected();
        if (resumed) wakeSteps.sync(state);
        if (applyTheme(this, state.themeMode, state.effectiveColorTheme())) {
            render();
        } else {
            redraw();
        }
        long now = System.currentTimeMillis();
        updateDisciplineTimer(now);
        updateSleepLock(now);
        earlyWakeUi.refresh(now);
    }

    private void updateSleepProtection(long now) {
        if (disciplineTimerActive()) {
            hideSleepProtection();
            return;
        }
        if (!resumed || backupUi.blocksOtherPrompts() || isOnboardingActive()
                || hasPendingOnboardingForCurrentScreen()) return;
        if (earlyWakeUi.isShowing()) return;
        ZoneId zone = ZoneId.systemDefault();
        long key = state.sleepProtectionPromptKey(now, zone);
        if (key == 0L) {
            hideSleepProtection();
            return;
        }
        if (sleepProtectionPrompt != null && sleepProtectionPrompt.isShowing()) return;
        sleepProtectionPrompt = OnboardingUi.showSleepProtectionPrompt(this, action -> {
            if (state.sleepProtectionPromptKey(System.currentTimeMillis(), zone) != key) return;
            state.acknowledgedSleepProtectionEnd = key;
            getSystemService(android.app.NotificationManager.class).cancel(TimerReceiver.REST_NOTIFICATION_ID);
            if (action) state.enableBedtime(System.currentTimeMillis(), zone);
            changed();
        });
    }

    private void hideSleepProtection() {
        if (sleepProtectionPrompt == null) return;
        sleepProtectionPrompt.dismiss();
        sleepProtectionPrompt = null;
    }

    private void updateSleepLock(long now) {
        if (!resumed) return;
        ZoneId zone = ZoneId.systemDefault();
        boolean locked = state.isSleepLocked(now, zone);
        if (!locked) {
            if (sleepLockUi != null) {
                sleepLockUi.dismiss();
                sleepLockUi = null;
                if (sleepLockEndsAt > 0 && now >= sleepLockEndsAt && !disciplineTimerActive()) {
                    earlyWakeUi.afterSleepUnlock(now, zone);
                }
            }
            sleepLockEndsAt = 0L;
            return;
        }
        sleepLockEndsAt = state.currentSleepWindowEndMs(now, zone);
        if (soberTimer != null) {
            soberTimer.dismiss();
            soberTimer = null;
        }
        if (sleepLockUi != null && !sleepLockUi.isShowing()) {
            sleepLockUi = null;
        }
        if (sleepLockUi == null) {
            sleepLockUi = new SleepLockUi(this, state, this::changed);
        }
        sleepLockUi.update(now);
    }

    private static String formatHmsCountdown(long ms) {
        long sec = Math.max(0L, (ms + 999L) / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d:%02d", sec / 3600L, (sec % 3600L) / 60L, sec % 60L);
    }

    private String resolveAppLabel(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "已移除应用";
        try {
            PackageManager pm = getPackageManager();
            CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (label != null && label.length() > 0) return label.toString();
        } catch (PackageManager.NameNotFoundException ignored) {}
        return "已卸载应用";
    }

    private void soberChanged() {
        changed();
        FocusService.syncNow();
        updateSoberTimer(System.currentTimeMillis());
    }

    private void updateSoberTimer(long now) {
        if (!resumed) return;
        if (!state.soberActive(now)) {
            if (soberTimer != null) {
                soberTimer.dismiss();
                soberTimer = null;
            }
            return;
        }
        if (soberTimer != null && !soberTimer.isShowing()) {
            soberTimer = null;
        }
        if (soberTimer == null) {
            soberTimer = new SoberModeUi.Timer(this, state, () -> settleSober(true), () -> settleSober(false));
        }
        soberTimer.update(state.soberRemaining(now));
    }

    private void settleSober(boolean pause) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        boolean prepaid = state.soberStarted == 0;
        long refunded = pause ? state.pauseSober(now, zone) : state.stopSober(now, zone);
        soberChanged();
        if (prepaid && refunded > 0) toast("已退回 " + SoberModeUi.clockText(refunded));
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private boolean handleBackPress() {
        if (activeSpotlight != null) {
            activeSpotlight.dismiss();
            return true;
        }
        if (tab == ABSTINENCE_PAGE && openedAbstinenceDetailId != null) {
            closeAbstinenceDetail();
            return true;
        }
        if (tab != 0) {
            backToParent();
            return true;
        }
        return false;
    }

    private boolean isOnboardingActive() {
        return (quickSetup != null && quickSetup.isShowing()) || (liveDisclaimerDialog != null && liveDisclaimerDialog.isShowing())
                || (livePermissionWizard != null && livePermissionWizard.isShowing())
                || activeSpotlight != null;
    }

    private String currentPageGuideKey() {
        return switch (tab) {
            case REDEEM_PAGE -> FocusState.GUIDE_REDEEM;
            case ABSTINENCE_PAGE -> FocusState.GUIDE_ABSTINENCE;
            case INSIGHTS_PAGE -> FocusState.GUIDE_INSIGHTS;
            case RULES_PAGE -> FocusState.GUIDE_RULES;
            default -> FocusState.GUIDE_HOME;
        };
    }

    private boolean hasPendingOnboardingForCurrentScreen() {
        if (state == null) return false;
        if (!state.isGuideCompleted(FocusState.GUIDE_DISCLAIMER)) return true;
        if (!state.isGuideCompleted(FocusState.GUIDE_PERMS) || !state.isGuideCompleted(FocusState.GUIDE_QUICK)) return true;
        return !state.isGuideCompleted(currentPageGuideKey());
    }

    private void scheduleOnboardingCheck(long delayMs) {
        main.removeCallbacks(onboardingTrigger);
        main.postDelayed(onboardingTrigger, Math.max(0L, delayMs));
    }

    void resumeStartupPrompts() {
        scheduleOnboardingCheck(120L);
    }

    void onBackupRestored() {
        reloadingBackup = true;
        state = FocusStore.get(this).state;
        TimerReceiver.changed(this);
        FocusService.refreshConnected();
        recreate();
    }

    void returnToHome() {
        closeSettings();
        if (tab != 0) {
            activeSpotlightKey = null;
            activeSpotlightStep = 0;
            if (activeSpotlight != null) {
                activeSpotlight.dismissWithoutFinish();
                activeSpotlight = null;
            }
            tab = 0;
            render();
        } else if (scroll != null) {
            scroll.scrollTo(0, 0);
        }
        scheduleOnboardingCheck(140L);
    }

    void openOnboardingPermissionWizard() {
        closeSettings();
        if (state == null || isFinishing() || isDestroyed()) return;
        state.completedGuides.remove(FocusState.GUIDE_PERMS);
        FocusStore.get(this).save();
        if (activeSpotlight != null) {
            activeSpotlight.dismissWithoutFinish();
            activeSpotlight = null;
        }
        activeSpotlightKey = null;
        activeSpotlightStep = 0;
        scheduleOnboardingCheck(80L);
    }

    void replayOnboardingFromStart() {
        closeSettings();
        if (state == null || isFinishing() || isDestroyed()) return;
        state.resetAllGuides();
        state.markGuideCompleted(FocusState.GUIDE_DISCLAIMER);
        state.markGuideCompleted(FocusState.GUIDE_PERMS);
        FocusStore.get(this).save();
        activeSpotlightKey = null;
        activeSpotlightStep = 0;
        if (activeSpotlight != null) {
            activeSpotlight.dismissWithoutFinish();
            activeSpotlight = null;
        }
        if (tab != 0) {
            tab = 0;
            render();
        }
        scheduleOnboardingCheck(140L);
    }

    private void showQuickSetup() {
        LinearLayout options = column(this);
        String[] goals = {"少刷一会儿", "把学习换成休息时间", "规律作息", "戒掉一个习惯"};
        String[] next = {"选择受限应用", "选择学习应用", "查看早睡设置", "去树园看看"};
        int[] chosen = {-1};
        for (int i = 0; i < goals.length; i++) {
            int index = i;
            LinearLayout line = row(this);
            line.setMinimumHeight(dp(this, 58));
            line.setBackground(touch(this, SURFACE_SUBTLE, 14));
            line.setPadding(dp(this, 12), dp(this, 8), dp(this, 12), dp(this, 8));
            weight(line, text(this, goals[i], 14, INK, true));
            line.addView(text(this, next[i] + " ›", 12, BLUE, false));
            line.setOnClickListener(v -> { chosen[0] = index; quickSetup.dismiss(); });
            if (i > 0) gap(options, 8);
            options.addView(line);
        }
        quickSetup = cardDialog(this, R.drawable.ic_target, BLUE_SOFT, BLUE, "想先从哪里开始？",
                "选择一个目标，下一步由你确认。之后也可以在设置里重看引导。", options,
                "跳过，自由探索", null, false, true, null);
        quickSetup.setOnDismissListener(d -> {
            quickSetup = null;
            if (isFinishing() || isDestroyed() || isChangingConfigurations()) return;
            state.markGuideCompleted(FocusState.GUIDE_QUICK);
            if (state.setupStartedMs == 0 && !state.isGuideCompleted(FocusState.GUIDE_HOME)) state.setupStartedMs = System.currentTimeMillis();
            if (chosen[0] >= 0) state.markGuideCompleted(FocusState.GUIDE_HOME);
            FocusStore.get(this).save();
            switch (chosen[0]) {
                case 0, 1 -> {
                    ruleCategory = chosen[0] == 1 ? 0 : 1;
                    openRules();
                }
                case 2 -> FocusSheets.showEarlySleep(this, state, this::changed);
                case 3 -> switchTab(ABSTINENCE_PAGE);
                default -> scheduleOnboardingCheck(180);
            }
        });
    }

    private void maybeTriggerOnboarding() {
        if (!resumed || isFinishing() || isDestroyed() || state == null
                || isOnboardingActive() || windowHost == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if ((sleepLockUi != null && sleepLockUi.isShowing())
                || (soberTimer != null && soberTimer.isShowing())
                || (liveTimerSheet != null && liveTimerSheet.isShowing())
                || (timerConfirmation != null && timerConfirmation.isShowing())
                || state.isSleepLocked(now, ZoneId.systemDefault())
                || state.soberActive(now)) {
            return;
        }
        if (backupUi.offerInitialRestore()) return;

        if (!state.isGuideCompleted(FocusState.GUIDE_DISCLAIMER)) {
            liveDisclaimerDialog = OnboardingUi.showDisclaimerDialog(this, state, () -> {
                liveDisclaimerDialog = null;
                updatePanel.checkAutomatically();
                scheduleOnboardingCheck(160L);
            });
            return;
        }

        if (!state.isGuideCompleted(FocusState.GUIDE_PERMS)) {
            livePermissionWizard = OnboardingUi.showPermissionWizard(
                    this, state, this::launchWallpaperPicker, this::changed,
                    () -> {
                        livePermissionWizard = null;
                        scheduleOnboardingCheck(180L);
                    });
            return;
        }

        if (!state.isGuideCompleted(FocusState.GUIDE_QUICK)) {
            if (!state.isGuideCompleted(FocusState.GUIDE_HOME)) {
                showQuickSetup();
                return;
            }
            state.markGuideCompleted(FocusState.GUIDE_QUICK);
            FocusStore.get(this).save();
        }
        String pageKey = currentPageGuideKey();
        if (state.isGuideCompleted(pageKey)) return;

        List<OnboardingUi.GuideStep> steps = buildGuideStepsForCurrentTab(pageKey);
        if (steps.isEmpty()) return;

        int initialStep = pageKey.equals(activeSpotlightKey) ? activeSpotlightStep : 0;
        activeSpotlightKey = pageKey;
        activeSpotlight = OnboardingUi.SpotlightGuideView.show(windowHost, scroll, steps, initialStep, () -> {
            activeSpotlight = null;
            activeSpotlightKey = null;
            activeSpotlightStep = 0;
            state.markGuideCompleted(pageKey);
            FocusStore.get(this).save();
            if (Build.VERSION.SDK_INT >= 33) BackNavigation.update(this);
            if (updatePanel != null) updatePanel.presentWhenReady();
        });
        if (Build.VERSION.SDK_INT >= 33) BackNavigation.update(this);
    }

    private List<OnboardingUi.GuideStep> buildGuideStepsForCurrentTab(String pageKey) {
        List<OnboardingUi.GuideStep> steps = new ArrayList<>();
        switch (pageKey) {
            case FocusState.GUIDE_HOME -> {
                if (homeSignIn != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            homeSignIn,
                            R.drawable.guide_mascot_gift,
                            "领取每天摸鱼基金",
                            "点这里签个到，每天轻松领 10 分钟可用时长！凌晨 04:00 准时刷新，不领白不领哦～",
                            14, 3));
                }
                if (homeBudgetCard != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            homeBudgetCard,
                            R.drawable.guide_mascot_point,
                            "管理限制的应用",
                            "见面礼 60 分钟和 1 张躺平卡已到账！点这里添加你想限制的娱乐应用～",
                            20, 2));
                }
                if (homeDisciplineCardView != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            homeDisciplineCardView,
                            R.drawable.guide_mascot_study,
                            "赚取摸鱼时间",
                            "开启自律模式或者进行正向行为可赚取使用限制应用的时间哦！",
                            20, 2));
                }
                View vaultTarget = (!state.vaultCardCollapsed && homeVaultCard != null)
                        ? homeVaultCard : homePiggyBank;
                if (vaultTarget != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            vaultTarget,
                            R.drawable.guide_mascot_clock,
                            "存下多余的时间",
                            "今日用不完的时间可以存进储蓄罐，跨天不清零，想用时随时取出来～",
                            22, 2));
                }
            }
            case FocusState.GUIDE_REDEEM -> {
                if (redeemVoucherGuideTarget != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            redeemVoucherGuideTarget,
                            R.drawable.guide_mascot_cheer,
                            "一键领取赚到的时间",
                            "自律、学习、戒断攒下的奖励都会汇到这里，点按钮就能一键领进可用时长～",
                            22, 2));
                }
                if (redeemCardsGuideTarget != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            redeemCardsGuideTarget,
                            R.drawable.guide_mascot_idea,
                            "按需开启更多玩法",
                            "点击卡片就能展开使用，滑到底部还能随时开启早睡、待办和步数兑换哦！",
                            18, 2));
                }
            }
            case FocusState.GUIDE_ABSTINENCE -> {
                if (abstinenceGuideTarget != null) {
                    boolean empty = state.abstinences.isEmpty();
                    String title = empty ? "开始你的戒断挑战" : "戒断进度与果园";
                    String msg = empty
                            ? "点这里选个模板或自定义开启戒断挑战，坚持达标收获果实奖励～"
                            : "这里记录你的坚持进度与树园成长，点卡片可以查看详情或写下戒断日记哦～";
                    steps.add(new OnboardingUi.GuideStep(
                            abstinenceGuideTarget,
                            R.drawable.guide_mascot_calm,
                            title,
                            msg,
                            empty ? 16 : 20, 2));
                }
            }
            case FocusState.GUIDE_INSIGHTS -> {
                if (insightsGuideTarget != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            insightsGuideTarget,
                            R.drawable.guide_mascot_book,
                            "查看统计与时间线",
                            "「数据统计」可以按时段查看自律分类和收支趋势，「时间线」可以回看每笔时间的收支明细哦！",
                            15, 3));
                }
            }
            case FocusState.GUIDE_RULES -> {
                if (rulesGuideTarget != null) {
                    steps.add(new OnboardingUi.GuideStep(
                            rulesGuideTarget,
                            R.drawable.guide_mascot_think,
                            "分类管理应用规则",
                            "「学习」里的应用用过后可以手动兑换时间，「限制」里的应用共用今日余额，用完自动拦截～",
                            15, 3));
                }
            }
            default -> {}
        }
        return steps;
    }

    static void notifyDebugChanged(boolean recreateActivity, String navigate, String detailId) {
        if (!BuildConfig.DEBUG) return;
        MainActivity act = debugActiveActivity == null ? null : debugActiveActivity.get();
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        Runnable apply = () -> {
            if (act.isFinishing() || act.isDestroyed()) return;
            if (recreateActivity) {
                act.reloadingBackup = true;
                act.state = FocusStore.get(act).state;
                TimerReceiver.changed(act);
                FocusService.refreshConnected();
                act.recreate();
                return;
            }
            act.state = FocusStore.get(act).state;
            if (navigate != null && !navigate.isEmpty()) {
                act.applyDebugNavigation(navigate, detailId);
            }
            act.changed();
        };
        if (Looper.myLooper() == Looper.getMainLooper()) apply.run();
        else act.main.post(apply);
    }

    private void applyDebugNavigation(String page, String detailId) {
        if (page == null) return;
        switch (page) {
            case "home" -> {
                openedAbstinenceDetailId = null;
                if (tab != 0) switchTab(0);
            }
            case "redeem" -> {
                openedAbstinenceDetailId = null;
                if (tab != REDEEM_PAGE) switchTab(REDEEM_PAGE);
            }
            case "abstinence" -> {
                openedAbstinenceDetailId = null;
                if (tab != ABSTINENCE_PAGE) switchTab(ABSTINENCE_PAGE);
            }
            case "abstinence_detail" -> {
                if (detailId != null && state.abstinences.containsKey(detailId)) {
                    tab = ABSTINENCE_PAGE;
                    selectedAbstinenceId = detailId;
                    openedAbstinenceDetailId = detailId;
                    render();
                    if (scroll != null) scroll.scrollTo(0, 0);
                }
            }
            case "insights" -> {
                openedAbstinenceDetailId = null;
                if (tab != INSIGHTS_PAGE) switchTab(INSIGHTS_PAGE);
            }
            case "rules" -> {
                openedAbstinenceDetailId = null;
                if (tab != RULES_PAGE) openRules();
            }
            default -> {}
        }
    }
}
