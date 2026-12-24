package com.focusgarden.app;

import static com.focusgarden.app.GardenUi.*;
import static com.focusgarden.app.MainActivity.setTextIfChanged;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class AbstinenceUi {
    static final int[] MILESTONE_DAYS = {1, 3, 7, 14, 30, 60, 90, 180, 270, 365};
    static final String[] TRIGGER_TAGS = {"熬夜", "无聊", "压力焦虑", "顺手刷手机", "独处", "情绪低落"};
    static final String[] GARDEN_STAGE_NAMES = {"种子", "嫩芽", "幼苗", "绿植", "开花"};
    static final int[] GARDEN_STAGE_DAYS = {0, 1, 3, 7, 30};

    record ChallengePreset(String name, String subtitle, int targetHours, int rewardMinutes,
                           int iconIndex, String treeSpecies) {}

    static final ChallengePreset[] PRIMARY_PRESETS = {
            new ChallengePreset("戒熬夜刷手机", "把夜晚留给休息", 24, 10, 2, "lemon"),
            new ChallengePreset("戒刷短视频", "找回专注力", 24, 10, 10, "orange"),
            new ChallengePreset("戒奶茶甜饮", "减少额外糖分摄入", 72, 15, 8, "peach"),
            new ChallengePreset("戒游戏冲动", "掌握娱乐节奏", 24, 15, 9, "apple")
    };

    static final ChallengePreset[] MORE_PRESETS = {
            new ChallengePreset("戒外卖夜宵", "轻盈入睡，照顾好胃", 24, 10, 12, "pear"),
            new ChallengePreset("戒过度网购", "把钱留给真正热爱的事", 72, 15, 11, "cherry"),
            new ChallengePreset("戒久坐不动", "起身活动，保持好状态", 24, 10, 18, "lemon"),
            new ChallengePreset("戒碳酸甜饮", "多喝温水，身体更清爽", 72, 15, 14, "apple")
    };

    static final ChallengePreset[] ALL_PRESETS = {
            PRIMARY_PRESETS[0], PRIMARY_PRESETS[1], PRIMARY_PRESETS[2], PRIMARY_PRESETS[3],
            MORE_PRESETS[0], MORE_PRESETS[1], MORE_PRESETS[2], MORE_PRESETS[3]
    };

    private static final DateTimeFormatter STARTED_FMT =
            DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE);

    private static final int[] ICONS = {
            R.drawable.ic_nav_abstain,
            R.drawable.ic_phone_lock,
            R.drawable.ic_moon,
            R.drawable.ic_flame,
            R.drawable.ic_target,
            R.drawable.ic_shield,
            R.drawable.ic_snowflake,
            R.drawable.ic_hourglass,
            R.drawable.ic_abstain_boba,
            R.drawable.ic_abstain_gamepad,
            R.drawable.ic_abstain_video,
            R.drawable.ic_abstain_bag,
            R.drawable.ic_abstain_food,
            R.drawable.ic_abstain_coffee,
            R.drawable.ic_abstain_soda,
            R.drawable.ic_abstain_smoke,
            R.drawable.ic_abstain_drink,
            R.drawable.ic_abstain_candy,
            R.drawable.ic_abstain_chair,
            R.drawable.ic_abstain_heart
    };

    private AbstinenceUi() {}

    static int iconCount() {
        return ICONS.length;
    }

    static int iconForIndex(int idx) {
        int safe = Math.floorMod(idx, ICONS.length);
        return ICONS[safe];
    }

    static int badgeBg(int idx) {
        return switch (Math.floorMod(idx, ICONS.length)) {
            case 0, 6, 14 -> CYAN_SOFT;
            case 2, 9, 16 -> PURPLE_SOFT;
            case 3, 7, 12, 13 -> AMBER_SOFT;
            case 5, 18 -> GREEN_SOFT;
            case 8, 11, 15, 17, 19 -> RED_SOFT;
            default -> BLUE_SOFT;
        };
    }

    static int badgeTint(int idx) {
        return switch (Math.floorMod(idx, ICONS.length)) {
            case 0, 6, 14 -> CYAN;
            case 2, 9, 16 -> PURPLE;
            case 3, 7, 12, 13 -> AMBER;
            case 5, 18 -> GREEN;
            case 8, 11, 15, 17, 19 -> RED;
            default -> BLUE;
        };
    }

    static int heroTopColor() {
        return heroStart();
    }

    static int heroBottomColor() {
        return heroEnd();
    }

    static int heroSubColor() {
        return heroSub();
    }

    static int heroMintColor() {
        return heroAccent();
    }

    static int diarySoftBg() {
        return isDark() ? 0xff1e3323 : 0xffeaf6ea;
    }

    static int diaryStroke() {
        return isDark() ? 0xff34593c : 0xffc2e0c4;
    }

    static int diaryTint() {
        return isDark() ? 0xff7dd38c : 0xff2f7d3e;
    }

    static int heroPanelBg() {
        if (colorTheme() == FocusState.PALETTE_SAGE) {
            return isDark() ? 0xFF223027 : 0xFF6D8C6D;
        }
        return isDark()
                ? nookBlend(CARD, heroEnd(), 0.36f)
                : nookBlend(heroStart(), heroEnd(), 0.45f);
    }

    static int heroPrimaryInk() {
        return isDark() ? 0xFFEEF4EE : 0xFFFFFFFF;
    }

    static int heroSecondaryInk() {
        return isDark() ? 0xFFB0C2B3 : 0xFFE4EFE3;
    }

    static int heroOrchardBtnFill() {
        return isDark() ? 0xFF2D3F33 : 0xFFE4EDE3;
    }

    static int heroOrchardBtnInk() {
        return isDark() ? 0xFFD6E5D7 : (isSageTheme() ? 0xFF355336 : BLUE);
    }

    static int heroDiaryBtnFill() {
        return isDark() ? 0xFF304336 : 0xFFF7F9F4;
    }

    static int heroDiaryBtnInk() {
        return isDark() ? 0xFFE6F0E7 : (isSageTheme() ? 0xFF3D5C3E : BLUE);
    }

    static String gardenStageHint(int cumulativeDays) {
        int safeDays = Math.max(0, cumulativeDays);
        int stage = FocusState.abstinenceGardenStageForDays(safeDays);
        return switch (stage) {
            case 4 -> "开花阶段 · 树园已盛放";
            case 3 -> "绿植阶段 · 距开花还差 " + (30 - safeDays) + " 天";
            case 2 -> "幼苗阶段 · 距绿植还差 " + (7 - safeDays) + " 天";
            case 1 -> "嫩芽阶段 · 距幼苗还差 " + (3 - safeDays) + " 天";
            default -> "种子阶段 · 累计 1 天萌芽";
        };
    }

    static int nextMilestoneDays(long elapsedMs) {
        long days = Math.max(0L, elapsedMs) / 86_400_000L;
        for (int milestone : MILESTONE_DAYS) {
            if (milestone > days) return milestone;
        }
        return -1;
    }

    static float milestoneProgress(long elapsedMs) {
        long safeElapsed = Math.max(0L, elapsedMs);
        long prevMs = 0L;
        for (int milestone : MILESTONE_DAYS) {
            long nextMs = milestone * 86_400_000L;
            if (safeElapsed < nextMs) {
                return Math.max(0f, Math.min(1f, (float) (safeElapsed - prevMs) / Math.max(1L, nextMs - prevMs)));
            }
            prevMs = nextMs;
        }
        return 1f;
    }

    static String formatSummaryDuration(long ms) {
        long mins = Math.max(0L, ms / 60_000L);
        if (mins < 60L) return mins + "m";
        long hrs = mins / 60L;
        long remMin = mins % 60L;
        if (hrs < 24L) {
            return remMin > 0L ? hrs + "h" + remMin + "m" : hrs + "h";
        }
        long days = hrs / 24L;
        long remHrs = hrs % 24L;
        return remHrs > 0L ? days + "d" + remHrs + "h" : days + "d";
    }

    static String formatStartedAt(long ms) {
        return STARTED_FMT.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()));
    }

    static AbstinenceTreeView.FruitState fruitStateFor(FocusState state, FocusState.Abstinence item, long now) {
        if (state == null || item == null) return AbstinenceTreeView.FruitState.GROWING;
        if (state.abstinenceElapsedMs(item, now) < state.abstinenceTargetMs(item)) {
            return AbstinenceTreeView.FruitState.GROWING;
        }
        if (item.rewardClaimed) return AbstinenceTreeView.FruitState.HARVESTED;
        if (state.abstinenceGuardRemainingMs(item, now) > 0L) {
            return AbstinenceTreeView.FruitState.GUARDED;
        }
        return AbstinenceTreeView.FruitState.RIPE;
    }

    static boolean triggerHarvest(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                  AbstinenceTreeView treeView, Runnable onChanged) {
        long curNow = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        View hView = treeView != null ? treeView : activity.getWindow().getDecorView();
        if (state.abstinenceElapsedMs(item, curNow) < state.abstinenceTargetMs(item) || item.rewardClaimed) {
            return false;
        }
        long guardRem = state.abstinenceGuardRemainingMs(item, curNow);
        if (guardRem > 0L) {
            haptic(hView, state.hapticFeedback, HapticKind.REJECT);
            Toast.makeText(activity, "护盾保护中，还剩 " + formatSummaryDuration(guardRem) + " 后可采摘",
                    Toast.LENGTH_SHORT).show();
            return false;
        }
        TreeCatalog.Species sp = TreeCatalog.of(item.resolvedTreeSpecies());
        String rewardText;
        if (!item.customReward.isEmpty()) {
            if (!state.claimCustomAbstinenceReward(item.id, curNow, zone)) return false;
            rewardText = "奖励 · " + item.customReward;
        } else {
            if (state.isLayFlat()) {
                haptic(hView, state.hapticFeedback, HapticKind.REJECT);
                Toast.makeText(activity, "躺平模式当日无法兑换时间，" + FocusState.resetLabel() + " 恢复",
                        Toast.LENGTH_SHORT).show();
                return false;
            }
            if (state.remainingHabitCapMs(FocusState.logicDate(curNow, zone)) <= 0L) {
                haptic(hView, state.hapticFeedback, HapticKind.REJECT);
                Toast.makeText(activity, "今日戒断额度已满，" + FocusState.resetLabel() + "可采摘",
                        Toast.LENGTH_SHORT).show();
                return false;
            }
            long gained = state.claimAbstinence(item.id, curNow, zone);
            if (gained <= 0L) return false;
            rewardText = "+" + (gained / FocusState.MINUTE) + " 分钟可用时长";
        }
        FocusStore.get(activity).save();
        haptic(hView, state.hapticFeedback, HapticKind.CONFIRM);
        Runnable afterBurst = () -> {
            if (onChanged != null) onChanged.run();
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                showHarvestCelebrationModal(activity, state, item, sp, rewardText, onChanged);
            }
        };
        if (treeView != null) {
            treeView.startHarvestBurst(afterBurst);
        } else {
            afterBurst.run();
        }
        return true;
    }

    static void showHarvestCelebrationModal(MainActivity activity, FocusState state,
                                            FocusState.Abstinence item, TreeCatalog.Species sp,
                                            String rewardText, Runnable onChanged) {
        Dialog dialog = CardCraftUi.createOverlayDialog(activity);
        boolean reduced = RedeemUi.reducedMotion(activity);
        float density = activity.getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(activity);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.setBackgroundColor(isDark() ? 0xb8080c14 : 0x7a122033);

        LinearLayout card = column(activity);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(cardBg(activity, CARD, BORDER, 24));
        card.setPadding(dp(activity, 22), dp(activity, 18), dp(activity, 22), dp(activity, 20));
        elevate(card, 12);

        LinearLayout topBar = row(activity);
        topBar.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView skipBtn = text(activity, "跳过", 12, MUTED, true);
        skipBtn.setBackground(touchCard(activity, SURFACE_SUBTLE, BORDER, 10));
        skipBtn.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        topBar.addView(skipBtn);
        card.addView(topBar, -1, -2);

        TextView kicker = text(activity, "✦ 戒断丰收 ✦", 13, GREEN, true);
        kicker.setGravity(Gravity.CENTER);
        card.addView(kicker);
        gap(card, 4);

        TextView headline = text(activity, "「" + item.name + "」目标达成", 20, INK, true);
        headline.setGravity(Gravity.CENTER);
        headline.setMaxLines(2);
        headline.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(headline);
        gap(card, 6);

        TextView streakChip = text(activity,
                "已坚持 " + FocusSheets.formatAbstinenceTarget(item) + " · 第 " + Math.max(1, item.completedCount) + " 次收获",
                11.5f, GREEN, true);
        streakChip.setBackground(cardBg(activity, GREEN_SOFT, greenStroke(), 99));
        streakChip.setPadding(dp(activity, 11), dp(activity, 3), dp(activity, 11), dp(activity, 3));
        card.addView(streakChip, -2, -2);
        gap(card, 6);

        FrameLayout stage = new FrameLayout(activity);
        stage.setClipChildren(false);
        stage.setClipToPadding(false);

        HarvestCelebrationCanvasView burst = new HarvestCelebrationCanvasView(activity, sp.accentColor());
        stage.addView(burst, new FrameLayout.LayoutParams(-1, -1));

        JournalOrchardArt.FruitIconView fruitOrb = new JournalOrchardArt.FruitIconView(activity, sp);
        stage.addView(fruitOrb, new FrameLayout.LayoutParams(dp(activity, 76), dp(activity, 76), Gravity.CENTER));

        HarvestTrophyCardView trophyCard = new HarvestTrophyCardView(activity, sp);
        trophyCard.setCameraDistance(9000f * density);
        trophyCard.setShowBack(true);
        trophyCard.setAlpha(0f);
        stage.addView(trophyCard, new FrameLayout.LayoutParams(dp(activity, 138), dp(activity, 176), Gravity.CENTER));

        card.addView(stage, new LinearLayout.LayoutParams(dp(activity, 260), dp(activity, 214)));
        gap(card, 6);

        LinearLayout footer = column(activity);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView rewardName = text(activity, sp.fruitName() + " × 1", 19, INK, true);
        rewardName.setGravity(Gravity.CENTER);
        footer.addView(rewardName);
        gap(footer, 6);

        TextView rewardPill = text(activity, rewardText, 13, GREEN, true);
        rewardPill.setBackground(cardBg(activity, GREEN_SOFT, greenStroke(), 99));
        rewardPill.setPadding(dp(activity, 14), dp(activity, 4), dp(activity, 14), dp(activity, 4));
        footer.addView(rewardPill, -2, -2);
        gap(footer, 8);

        TextView motto = text(activity,
                "已收录至果园图鉴 · 累计收获 " + state.totalHarvestedTrees() + " 棵",
                12, MUTED, false);
        motto.setGravity(Gravity.CENTER);
        motto.setLineSpacing(dp(activity, 1), 1.25f);
        footer.addView(motto);
        gap(footer, 14);

        TextView claimBtn = primaryButton(activity, "收下丰收");
        footer.addView(claimBtn, -1, -2);
        gap(footer, 8);

        TextView nextStageBtn = secondaryButton(activity, "种下下一阶段树苗 ›");
        footer.addView(nextStageBtn, -1, -2);

        card.addView(footer, -1, -2);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        cardLp.leftMargin = dp(activity, 24);
        cardLp.rightMargin = dp(activity, 24);
        root.addView(card, cardLp);
        dialog.setContentView(root);
        CardCraftUi.setupOverlayWindow(dialog);

        final ValueAnimator[] activeAnim = {null};
        final boolean[] settled = {false};
        final boolean[] burstHapticDone = {false};

        Runnable settleImmediate = () -> {
            if (activeAnim[0] != null) {
                activeAnim[0].cancel();
                activeAnim[0] = null;
            }
            settled[0] = true;
            burst.setProgress(0.68f);
            fruitOrb.setAlpha(0f);
            fruitOrb.setVisibility(View.GONE);
            trophyCard.setAlpha(1f);
            trophyCard.setScaleX(1f);
            trophyCard.setScaleY(1f);
            trophyCard.setTranslationY(0f);
            trophyCard.setRotationY(0f);
            trophyCard.setShowBack(false);
            trophyCard.setSheenProgress(-1f);
            footer.setAlpha(1f);
            claimBtn.setEnabled(true);
            nextStageBtn.setEnabled(true);
            skipBtn.setVisibility(View.INVISIBLE);
        };

        if (reduced) {
            settleImmediate.run();
        } else {
            footer.setAlpha(0f);
            claimBtn.setEnabled(false);
            nextStageBtn.setEnabled(false);
            haptic(root, state.hapticFeedback, HapticKind.NAV);

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(1150L);
            anim.addUpdateListener(a -> {
                float p = (float) a.getAnimatedValue();
                burst.setProgress(p);
                if (p < 0.30f) {
                    float w = (float) Math.sin(p / 0.30f * Math.PI * 5.0) * 8f;
                    float sc = 0.88f + 0.24f * (p / 0.30f);
                    fruitOrb.setRotation(w);
                    fruitOrb.setScaleX(sc);
                    fruitOrb.setScaleY(sc);
                } else {
                    if (!burstHapticDone[0]) {
                        burstHapticDone[0] = true;
                        haptic(root, state.hapticFeedback, HapticKind.CONFIRM);
                    }
                    float cf = Math.min(1f, (p - 0.30f) / 0.16f);
                    fruitOrb.setAlpha(1f - cf);
                    fruitOrb.setScaleX(1.12f + 0.30f * cf);
                    fruitOrb.setScaleY(1.12f + 0.30f * cf);
                    if (cf >= 1f) fruitOrb.setVisibility(View.GONE);
                }

                if (p >= 0.32f && p <= 0.82f) {
                    float f = (p - 0.32f) / 0.50f;
                    float eased = (float) (1.0 - Math.pow(1.0 - f, 2.2));
                    trophyCard.setAlpha(Math.min(1f, f * 3.2f));
                    trophyCard.setTranslationY(dp(activity, 52) * (1f - eased));
                    float sc = 0.34f + 0.66f * eased;
                    trophyCard.setScaleX(sc);
                    trophyCard.setScaleY(sc);
                    float rotY = 180f * (1f - eased);
                    trophyCard.setRotationY(rotY);
                    trophyCard.setShowBack(rotY > 90f);
                } else if (p > 0.82f) {
                    trophyCard.setAlpha(1f);
                    trophyCard.setTranslationY(0f);
                    trophyCard.setScaleX(1f);
                    trophyCard.setScaleY(1f);
                    trophyCard.setRotationY(0f);
                    trophyCard.setShowBack(false);
                }

                if (p >= 0.80f) {
                    float ff = (p - 0.80f) / 0.20f;
                    trophyCard.setSheenProgress(ff);
                    footer.setAlpha(ff);
                }
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (!settled[0]) {
                        settleImmediate.run();
                    }
                }
            });
            activeAnim[0] = anim;
            anim.start();
        }

        skipBtn.setOnClickListener(v -> {
            tapHaptic(v);
            settleImmediate.run();
        });

        claimBtn.setOnClickListener(v -> {
            if (!settled[0]) settleImmediate.run();
            haptic(v, state.hapticFeedback, HapticKind.CONFIRM);
            if (dialog.isShowing()) dialog.dismiss();
        });

        nextStageBtn.setOnClickListener(v -> {
            if (!settled[0]) settleImmediate.run();
            tapHaptic(v);
            if (dialog.isShowing()) dialog.dismiss();
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                showPlantNextStageSheet(activity, state, item, onChanged);
            }
        });

        dialog.setOnDismissListener(d -> {
            if (activeAnim[0] != null) {
                activeAnim[0].cancel();
                activeAnim[0] = null;
            }
        });
        dialog.show();
    }

    static void showPlantNextStageSheet(MainActivity activity, FocusState state,
                                          FocusState.Abstinence item, Runnable onChanged) {
        int nextStage = FocusState.nextAbstinenceStageHours(item.targetHours);
        boolean isUpgrade = nextStage > item.targetHours;
        String[] chosen = {FocusState.defaultTreeSpeciesForHours(nextStage)};
        LinearLayout body = column(activity);
        Dialog[] sheetRef = {null};

        TextView plantBtn = primaryButton(activity, "");
        Runnable syncBtn = () -> plantBtn.setText("种下" + TreeCatalog.of(chosen[0]).name());
        syncBtn.run();

        body.addView(FocusSheets.buildTreeSpeciesPicker(activity, chosen, nextStage, syncBtn));
        gap(body, 14);
        plantBtn.setOnClickListener(v -> {
            tapHaptic(v);
            int updated = state.advanceAbstinenceStage(item.id, chosen[0],
                    System.currentTimeMillis(), ZoneId.systemDefault());
            if (sheetRef[0] != null) sheetRef[0].dismiss();
            if (onChanged != null) onChanged.run();
            Toast.makeText(activity, isUpgrade
                    ? "已种下" + TreeCatalog.of(chosen[0]).name() + " · 进阶至 " + FocusSheets.formatAbstinenceTarget(updated)
                    : "已种下新一轮 " + TreeCatalog.of(chosen[0]).name(), Toast.LENGTH_SHORT).show();
        });
        body.addView(plantBtn, -1, -2);
        String subtitle = "保留当前连胜 · " + (isUpgrade
                ? "进阶至 " + FocusSheets.formatAbstinenceTarget(nextStage)
                : "开启新一轮挑战");
        sheetRef[0] = bottomSheet(activity, "种下下一阶段树苗", subtitle, body);
    }

    static GradientDrawable sheetDrawerBg(Context context) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(PAPER);
        float r = dp(context, 28);
        gd.setCornerRadii(new float[]{r, r, r, r, 0f, 0f, 0f, 0f});
        return gd;
    }

    static int nookBlend(int c1, int c2, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int a1 = (c1 >>> 24) & 0xff, r1 = (c1 >>> 16) & 0xff, g1 = (c1 >>> 8) & 0xff, b1 = c1 & 0xff;
        int a2 = (c2 >>> 24) & 0xff, r2 = (c2 >>> 16) & 0xff, g2 = (c2 >>> 8) & 0xff, b2 = c2 & 0xff;
        int a = Math.round(a1 + (a2 - a1) * clamped);
        int r = Math.round(r1 + (r2 - r1) * clamped);
        int g = Math.round(g1 + (g2 - g1) * clamped);
        int b = Math.round(b1 + (b2 - b1) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static int nookPaperColor() {
        return CARD;
    }

    static int nookSubtleColor() {
        return SURFACE_SUBTLE;
    }

    static int nookRimColor(int baseStroke, int tint) {
        return tint != 0 ? nookBlend(baseStroke, tint, isDark() ? 0.30f : 0.24f) : baseStroke;
    }

    static int nookLipColor(int baseStroke, int tint) {
        return tint != 0 ? tint : baseStroke;
    }

    /** Clean Home/Redeem-aligned flat rounded card surface (1dp border, no chunky bottom lip). */
    static Drawable nookCardDrawable(Context context, int fillColor, int rimColor, int lipColor,
                                     int radiusDp, float lipDp, boolean clickable) {
        int stroke = rimColor != 0 ? rimColor : BORDER;
        return clickable
                ? touchCard(context, fillColor, stroke, radiusDp)
                : cardBg(context, fillColor, stroke, radiusDp);
    }

    static Drawable nookCard(Context context, int radiusDp, boolean clickable) {
        return clickable
                ? touchCard(context, CARD, BORDER, radiusDp)
                : cardBg(context, CARD, BORDER, radiusDp);
    }

    static Drawable nookRipeCard(Context context, int radiusDp) {
        int fill = nookBlend(CARD, AMBER_SOFT, isDark() ? 0.32f : 0.45f);
        return touchCard(context, fill, AMBER, radiusDp);
    }

    static Drawable nookSubtleAlcove(Context context, int radiusDp) {
        return cardBg(context, SURFACE_SUBTLE, BORDER, radiusDp);
    }

    static Drawable softTagPill(Context context, int fillColor, int strokeColor, int radiusDp) {
        return strokeColor == 0
                ? shape(context, fillColor, radiusDp)
                : cardBg(context, fillColor, strokeColor, radiusDp);
    }

    static LinearLayout nookTactileButton(Context context, String title, int icon,
                                            int fill, int ink, int stroke, int lipColor,
                                            int radiusDp, int minHeightDp, Runnable action) {
        LinearLayout btn = row(context);
        btn.setGravity(Gravity.CENTER);
        btn.setMinimumHeight(dp(context, minHeightDp));
        btn.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 9));
        btn.setBackground(nookCardDrawable(context, fill, stroke, lipColor, radiusDp, 2.5f, true));
        if (icon != 0) {
            btn.addView(iconView(context, icon, 15, ink));
            space(btn, 6);
        }
        TextView label = text(context, title, 13, ink, true);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        btn.addView(label);
        btn.setFocusable(true);
        btn.setContentDescription(title);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        btn.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        btn.setOnClickListener(v -> {
            tapHaptic(v);
            if (action != null) action.run();
        });
        return btn;
    }

    static LinearLayout sectionAccentHeading(Context context, String title, String subtitle) {
        LinearLayout line = row(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = text(context, title, 16, INK, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        line.addView(heading);
        if (subtitle != null && !subtitle.isEmpty()) {
            space(line, 10);
            TextView detail = text(context, subtitle, 12, MUTED, false);
            detail.setGravity(Gravity.END);
            weight(line, detail);
        }
        return line;
    }

    /** Clean flat theme-aligned capsule progress bar matching Home and Redeem pages. */
    static final class GardenProgressBar extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final RectF fillBox = new RectF();

        private float progress;
        private int startColor;
        private int endColor;

        GardenProgressBar(Context context) {
            super(context);
            startColor = GREEN;
            endColor = GREEN;
        }

        void setPalette(int start, int end) {
            if (startColor != start || endColor != end) {
                startColor = start;
                endColor = end;
                invalidate();
            }
        }

        void setProgress(float value) {
            float clamped = Math.max(0f, Math.min(1f, value));
            if (Math.abs(progress - clamped) > 0.001f) {
                progress = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float r = h * 0.5f;

            trackPaint.setColor(LINE);
            box.set(0f, 0f, w, h);
            canvas.drawRoundRect(box, r, r, trackPaint);

            if (progress <= 0.002f) return;
            float fillW = Math.max(h, w * progress);
            fillPaint.setColor(startColor);
            fillBox.set(0f, 0f, Math.min(w, fillW), h);
            canvas.drawRoundRect(fillBox, r, r, fillPaint);
        }
    }

    static int frostedPillBg() {
        return (isDark() ? 0xEB000000 : 0xF2000000) | (CARD & 0x00FFFFFF);
    }

    static Drawable frostedPillDrawable(Context context, int radiusDp) {
        return touchCard(context, frostedPillBg(), BORDER, radiusDp);
    }

    static final class Dashboard extends LinearLayout {
        private final MainActivity activity;
        private final FocusState state;
        private final FocusState.Abstinence item;
        private final Runnable onChanged;
        private final AbstinenceTreeView treeView;
        private final TextView stagePctChip;
        private final TextView speciesStageTv;
        private final LinearLayout harvestActionSlot;
        private final TextView days;
        private final TextView clock;
        private final TextView remaining;
        private final TextView progress;
        private final TextView longest;
        private final TextView saving;
        private final View guideGoalCard;
        private AbstinenceTreeView.FruitState lastBannerState;
        private String lastGuardText = "";

        Dashboard(MainActivity activity, FocusState state, FocusState.Abstinence item, LocalDate date,
                  Consumer<LocalDate> onSelectedDate, Runnable onChanged, Runnable onBack) {
            super(activity);
            this.activity = activity;
            this.state = state;
            this.item = item;
            this.onChanged = onChanged;
            setOrientation(VERTICAL);

            String target = "目标 " + FocusSheets.formatAbstinenceTarget(item);
            String stageLabel = String.format(Locale.ROOT, "第 %02d 阶段 · %s", item.completedCount + 1, target);

            LinearLayout header = row(activity);
            header.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout backBtn = new FrameLayout(activity);
            backBtn.setBackground(touch(activity, SURFACE_SUBTLE, 12));
            ImageView backIcon = iconView(activity, R.drawable.ic_chevron_right, 16, INK);
            backIcon.setRotation(180f);
            backBtn.addView(backIcon, new FrameLayout.LayoutParams(dp(activity, 16), dp(activity, 16), Gravity.CENTER));
            backBtn.setContentDescription("返回戒断树园");
            backBtn.setFocusable(true);
            backBtn.setOnClickListener(v -> {
                tapHaptic(v);
                if (onBack != null) onBack.run();
            });
            header.addView(backBtn, dp(activity, 38), dp(activity, 38));
            space(header, 10);

            LinearLayout titleCol = column(activity);
            TextView name = text(activity, item.name, 20, INK, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            if (Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
            titleCol.addView(name, -1, -2);
            TextView stageSub = text(activity, stageLabel, 12, MUTED, false);
            stageSub.setSingleLine(true);
            stageSub.setEllipsize(TextUtils.TruncateAt.END);
            titleCol.addView(stageSub, -1, -2);
            weight(header, titleCol);
            space(header, 8);

            TextView editBtn = pillButton(activity, "编辑", BLUE_SOFT, BLUE, 12, 38);
            editBtn.setBackground(touch(activity, BLUE_SOFT, 12));
            editBtn.setPadding(dp(activity, 12), 0, dp(activity, 12), 0);
            editBtn.setTextSize(13);
            editBtn.setSingleLine(true);
            editBtn.setOnClickListener(v -> {
                tapHaptic(v);
                FocusSheets.showAbstinenceEditor(activity, state, item.id, item, onChanged);
            });
            header.addView(editBtn, -2, dp(activity, 38));
            space(header, 8);
            header.addView(activity.pageSettingsButton(), dp(activity, 38), dp(activity, 38));
            addView(header, -1, -2);
            gap(this, 12);

            LinearLayout heroGoalCard = column(activity);
            heroGoalCard.setBackground(cardBg(activity, CARD, BORDER, 20));
            heroGoalCard.setClipToOutline(true);
            heroGoalCard.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(activity, themeCardRadius(20)));
                }
            });
            elevate(heroGoalCard, 1.5f);

            FrameLayout stageBox = new FrameLayout(activity);
            treeView = new AbstinenceTreeView(activity, false, false);
            treeView.setScenicStyle(AbstinenceTreeView.ScenicStyle.ISLAND_STAGE);
            treeView.setHarvestHandler(v -> triggerHarvest(activity, state, item, v, onChanged));
            treeView.setTapFallback(() -> {
                treeView.playLeafFlutter();
                long curNow = System.currentTimeMillis();
                AbstinenceTreeView.FruitState fState = fruitStateFor(state, item, curNow);
                if (fState == AbstinenceTreeView.FruitState.GUARDED) {
                    long remGuard = state.abstinenceGuardRemainingMs(item, curNow);
                    Toast.makeText(activity, "护盾保护中，还剩 " + formatSummaryDuration(remGuard) + " 后可采摘",
                            Toast.LENGTH_SHORT).show();
                } else if (fState == AbstinenceTreeView.FruitState.HARVESTED) {
                    showPlantNextStageSheet(activity, state, item, onChanged);
                }
            });
            stageBox.addView(treeView, new FrameLayout.LayoutParams(-1, -1));

            stagePctChip = text(activity, "0%", 11.5f, INK, true);
            stagePctChip.setFontFeatureSettings("tnum");
            stagePctChip.setBackground(touch(activity, frostedPillBg(), 99));
            stagePctChip.setPadding(dp(activity, 11), dp(activity, 5), dp(activity, 11), dp(activity, 5));
            FrameLayout.LayoutParams pctLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            pctLp.topMargin = dp(activity, 12);
            pctLp.rightMargin = dp(activity, 12);
            stageBox.addView(stagePctChip, pctLp);
            heroGoalCard.addView(stageBox, -1, dp(activity, 210));
            divider(heroGoalCard);

            LinearLayout goal = column(activity);
            goal.setPadding(dp(activity, 16), dp(activity, 16), dp(activity, 16), dp(activity, 16));

            speciesStageTv = text(activity, "", 12, BLUE, true);
            speciesStageTv.setBackground(shape(activity, BLUE_SOFT, 99));
            speciesStageTv.setPadding(dp(activity, 12), dp(activity, 4), dp(activity, 12), dp(activity, 4));
            speciesStageTv.setSingleLine(true);
            LayoutParams spParams = new LayoutParams(-2, -2);
            spParams.gravity = Gravity.CENTER_HORIZONTAL;
            goal.addView(speciesStageTv, spParams);
            gap(goal, 10);

            LinearLayout durationLine = row(activity);
            durationLine.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            TextView streakTag = text(activity, "已坚持", 12, MUTED, false);
            streakTag.setPadding(0, 0, dp(activity, 6), dp(activity, 4));
            durationLine.addView(streakTag);
            days = number(activity, "", 38, INK);
            days.setIncludeFontPadding(false);
            durationLine.addView(days);
            space(durationLine, 4);
            TextView dayUnit = text(activity, "天", 16, INK, true);
            dayUnit.setPadding(0, 0, dp(activity, 10), dp(activity, 4));
            durationLine.addView(dayUnit);
            clock = number(activity, "", 20, INK_SUB);
            clock.setPadding(0, 0, 0, dp(activity, 3));
            durationLine.addView(clock);
            goal.addView(durationLine, -1, -2);
            gap(goal, 3);

            TextView startedCaption = text(activity, "始于 " + formatStartedAt(item.startedMs), 11.5f, MUTED, false);
            startedCaption.setGravity(Gravity.CENTER);
            goal.addView(startedCaption, -1, -2);
            gap(goal, 10);

            harvestActionSlot = column(activity);
            harvestActionSlot.setVisibility(GONE);
            goal.addView(harvestActionSlot, -1, -2);
            gap(goal, 4);

            TextView reason = iconLabel(activity, item.reason.isEmpty() ? "记住为何开始，专注当下。" : item.reason,
                    R.drawable.ic_target, INK_SUB, 13);
            reason.setTypeface(Typeface.DEFAULT);
            reason.setGravity(Gravity.CENTER);
            reason.setBackground(shape(activity, SURFACE_SUBTLE, 10));
            reason.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
            reason.setOnClickListener(v -> {
                tapHaptic(v);
                showReasonDialog(activity, item, onChanged);
            });
            goal.addView(reason, -2, -2);
            ((LayoutParams) reason.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
            gap(goal, 12);
            divider(goal);
            gap(goal, 10);

            LinearLayout deadline = row(activity);
            weight(deadline, iconLabel(activity, "距离目标", R.drawable.ic_clock, MUTED, 13));
            remaining = number(activity, "", 18, INK);
            remaining.setGravity(Gravity.END);
            deadline.addView(remaining);
            goal.addView(deadline);
            gap(goal, 13);

            LinearLayout stats = row(activity);
            stats.setGravity(Gravity.TOP);
            stats.setPadding(dp(activity, 6), dp(activity, 11), dp(activity, 6), dp(activity, 11));
            stats.setBackground(shape(activity, SURFACE_SUBTLE, 14));
            progress = addStat(stats, "阶段完成度", INK, true);
            longest = addStat(stats, "历史最长", INK, true);
            addStat(stats, "本阶奖励", BLUE, false).setText(item.rewardLabel());
            goal.addView(stats);

            saving = item.dailySavingYuan > 0.001 ? text(activity, "", 12, MUTED, false) : null;
            if (saving != null) {
                gap(goal, 6);
                goal.addView(saving);
            }
            gap(goal, 12);

            goal.addView(solidActionButton(activity, "日记与趋势", R.drawable.ic_timeline,
                    diarySoftBg(), diaryTint(), diaryTint(),
                    () -> showDiaryAndTrends(activity, state, item, true, onChanged)), -1, -2);
            heroGoalCard.addView(goal, -1, -2);
            guideGoalCard = heroGoalCard;
            addView(heroGoalCard, -1, -2);
            gap(this, 12);

            addView(dashboardLink(activity, "查看目标与成就", null, R.drawable.ic_target,
                    () -> showAchievements(activity, state, item, onChanged)));
            gap(this, 16);
            addView(sectionHeading(activity, "日记", null));
            gap(this, 10);
            addView(new DiaryCalendar(activity, state, item, date, onSelectedDate, onChanged));
            gap(this, 10);
            addView(dashboardLink(activity, "查看全部日记", null, R.drawable.ic_timeline,
                    () -> showDiaryAndTrends(activity, state, item, false, onChanged)));
            update(System.currentTimeMillis());
        }

        View guideTarget() {
            return guideGoalCard;
        }

        private void syncHarvestActionSlot(AbstinenceTreeView.FruitState fState, long guardRem) {
            String guardText = fState == AbstinenceTreeView.FruitState.GUARDED
                    ? formatSummaryDuration(guardRem) : "";
            if (lastBannerState == fState && guardText.equals(lastGuardText)) return;
            lastBannerState = fState;
            lastGuardText = guardText;
            harvestActionSlot.removeAllViews();

            if (fState == AbstinenceTreeView.FruitState.RIPE) {
                LinearLayout bannerBtn = solidActionButton(activity,
                        "果实成熟啦！点击采摘 " + item.rewardLabel(),
                        R.drawable.ic_gift, AMBER_SOFT, AMBER, AMBER,
                        () -> triggerHarvest(activity, state, item, treeView, onChanged));
                bannerBtn.setMinimumHeight(dp(activity, 44));
                harvestActionSlot.addView(bannerBtn, -1, -2);
                gap(harvestActionSlot, 6);
                harvestActionSlot.setVisibility(VISIBLE);
            } else if (fState == AbstinenceTreeView.FruitState.GUARDED) {
                TextView banner = text(activity,
                        "护盾保护中 · 剩余 " + guardText + " 后可采摘",
                        12.5f, AMBER, true);
                banner.setGravity(Gravity.CENTER);
                banner.setBackground(shape(activity, AMBER_SOFT, 12));
                banner.setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 9));
                harvestActionSlot.addView(banner, -1, -2);
                gap(harvestActionSlot, 6);
                harvestActionSlot.setVisibility(VISIBLE);
            } else if (fState == AbstinenceTreeView.FruitState.HARVESTED) {
                TextView plantNextBtn = primaryButton(activity, "种下下一阶段树苗");
                plantNextBtn.setMinHeight(dp(activity, 44));
                plantNextBtn.setOnClickListener(v -> {
                    tapHaptic(v);
                    showPlantNextStageSheet(activity, state, item, onChanged);
                });
                harvestActionSlot.addView(plantNextBtn, -1, -2);
                gap(harvestActionSlot, 6);
                harvestActionSlot.setVisibility(VISIBLE);
            } else {
                harvestActionSlot.setVisibility(GONE);
            }
        }

        void update(long now) {
            long elapsed = state.abstinenceElapsedMs(item, now);
            long target = state.abstinenceTargetMs(item);
            float stageProgress = state.abstinenceStageProgress(item, now);
            AbstinenceTreeView.FruitState fState = fruitStateFor(state, item, now);
            long guardRem = state.abstinenceGuardRemainingMs(item, now);

            treeView.setStageProgressArc(stageProgress);
            treeView.setTree(item.resolvedTreeSpecies(), stageProgress, fState);
            setTextIfChanged(stagePctChip, fState == AbstinenceTreeView.FruitState.RIPE ? "可采摘"
                    : fState == AbstinenceTreeView.FruitState.GUARDED ? "护盾中"
                    : fState == AbstinenceTreeView.FruitState.HARVESTED ? "已丰收"
                    : String.format(Locale.ROOT, "%.0f%%", stageProgress * 100f));
            setTextIfChanged(speciesStageTv,
                    TreeCatalog.stageCaption(TreeCatalog.of(item.resolvedTreeSpecies()), stageProgress, fState));
            syncHarvestActionSlot(fState, guardRem);

            setTextIfChanged(days, Long.toString(elapsed / 86_400_000L));
            setTextIfChanged(clock, timeOfDay(elapsed / 1000L));
            long secondsLeft = (Math.max(0L, target - elapsed) + 999) / 1000;
            long daysLeft = secondsLeft / 86_400L;
            setTextIfChanged(remaining, secondsLeft == 0 ? "已达目标"
                    : (daysLeft > 0 ? daysLeft + "天 " : "") + timeOfDay(secondsLeft));
            setTextIfChanged(progress, String.format(Locale.ROOT, "%.1f%%", stageProgress * 100f));
            long best = Math.max(item.longestMs, elapsed);
            long bestDays = best / 86_400_000L;
            long bestHours = best / 3_600_000L;
            setTextIfChanged(longest, bestDays > 0 ? bestDays + "天" + bestHours % 24 + "时"
                    : bestHours > 0 ? bestHours + "小时" : best / 60_000L + "分钟");
            if (saving != null) {
                setTextIfChanged(saving, String.format(Locale.ROOT, "预计节省 ¥%.2f",
                        elapsed / 86_400_000.0 * item.dailySavingYuan));
            }
        }
    }

    private static String timeOfDay(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600 % 24, seconds / 60 % 60, seconds % 60);
    }

    private static LinearLayout dashboardCard(Context context) {
        LinearLayout card = column(context);
        card.setBackground(nookCard(context, 24, false));
        card.setPadding(dp(context, 17), dp(context, 17), dp(context, 17), dp(context, 20));
        elevate(card, 2f);
        return card;
    }

    private static LinearLayout sectionHeading(Context context, String title, String subtitle) {
        return sectionAccentHeading(context, title, subtitle);
    }

    private static TextView number(Context context, String label, int size, int color) {
        TextView value = text(context, label, size, color, true);
        value.setFontFeatureSettings("tnum");
        return value;
    }

    private static TextView addStat(LinearLayout stats, String label, int color, boolean separator) {
        Context context = stats.getContext();
        LinearLayout tile = column(context);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(context, 3), 0, dp(context, 3), 0);
        TextView caption = text(context, label, 11, MUTED, false);
        caption.setGravity(Gravity.CENTER);
        tile.addView(caption);
        gap(tile, 5);
        TextView value = number(context, "", 15, color);
        value.setGravity(Gravity.CENTER);
        tile.addView(value);
        weight(stats, tile);
        if (separator) {
            View rule = new View(context);
            rule.setBackgroundColor(BORDER);
            stats.addView(rule, dp(context, 1), dp(context, 38));
        }
        return value;
    }

    private static void divider(LinearLayout container) {
        View rule = new View(container.getContext());
        rule.setBackgroundColor(BORDER);
        container.addView(rule, -1, dp(container.getContext(), 1));
    }

    private static TextView iconLabel(Context context, String label, int icon, int color, int size) {
        TextView view = text(context, label, size, color, true);
        addLabelIcon(view, icon, color);
        return view;
    }

    private static void addLabelIcon(TextView view, int icon, int tint) {
        var drawable = view.getContext().getDrawable(icon).mutate();
        drawable.setTint(tint);
        int size = dp(view.getContext(), 16);
        drawable.setBounds(0, 0, size, size);
        view.setCompoundDrawablesRelative(drawable, null, null, null);
        view.setCompoundDrawablePadding(dp(view.getContext(), 6));
    }

    private static LinearLayout dashboardAction(Context context, String title, int icon,
                                                int fill, int ink, int stroke, Runnable action) {
        boolean solidFill = ((ink >>> 24) == 0xFF) && (ink & 0x00FFFFFF) == 0x00FFFFFF;
        int lip = solidFill ? nookBlend(fill, 0xFF000000, 0.28f)
                : nookLipColor(stroke != 0 ? stroke : BORDER, ink == INK ? GREEN : ink);
        int rim = solidFill ? nookBlend(fill, 0xFFFFFFFF, 0.16f)
                : nookRimColor(stroke != 0 ? stroke : BORDER, ink == INK ? 0 : ink);
        return nookTactileButton(context, title, icon, fill, ink, rim, lip, 14, 44, action);
    }

    private static LinearLayout solidActionButton(
            Context context, String title, int icon,
            int fill, int iconTint, int textColor, Runnable action) {
        LinearLayout btn = row(context);
        btn.setGravity(Gravity.CENTER);
        btn.setMinimumHeight(dp(context, 40));
        btn.setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9));
        btn.setBackground(touch(context, fill, 12));
        if (icon != 0) {
            btn.addView(iconView(context, icon, 15, iconTint));
            space(btn, 6);
        }
        TextView label = text(context, title, 13, textColor, true);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        btn.addView(label);
        btn.setFocusable(true);
        btn.setContentDescription(title);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        btn.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        btn.setOnClickListener(v -> {
            tapHaptic(v);
            if (action != null) action.run();
        });
        return btn;
    }

    static void pickAbstinenceAndRun(MainActivity activity, FocusState state,
                                     String sheetTitle, Runnable onEmpty,
                                     Consumer<FocusState.Abstinence> onPicked) {
        if (state == null || state.abstinences.isEmpty()) {
            if (onEmpty != null) onEmpty.run();
            return;
        }
        if (state.abstinences.size() == 1) {
            onPicked.accept(state.abstinences.values().iterator().next());
            return;
        }
        LinearLayout body = column(activity);
        Dialog[] sheetRef = {null};
        long now = System.currentTimeMillis();
        for (FocusState.Abstinence a : state.abstinences.values()) {
            LinearLayout rowItem = row(activity);
            rowItem.setGravity(Gravity.CENTER_VERTICAL);
            rowItem.setBackground(touch(activity, SURFACE_SUBTLE, 14));
            rowItem.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
            LinearLayout info = column(activity);
            TextView nameTv = text(activity, a.name, 14.5f, INK, true);
            nameTv.setSingleLine(true);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(nameTv);
            gap(info, 2);
            info.addView(text(activity, "已坚持 " + formatSummaryDuration(state.abstinenceElapsedMs(a, now)),
                    11.5f, MUTED, false));
            weight(rowItem, info);
            space(rowItem, 8);
            rowItem.addView(iconView(activity, R.drawable.ic_chevron_right, 14, MUTED));
            rowItem.setOnClickListener(v -> {
                tapHaptic(v);
                if (sheetRef[0] != null) sheetRef[0].dismiss();
                onPicked.accept(a);
            });
            body.addView(rowItem, -1, -2);
            gap(body, 8);
        }
        sheetRef[0] = bottomSheet(activity, sheetTitle, null, body);
    }

    private static LinearLayout dashboardLink(Context context, String title, String caption,
                                              int icon, Runnable action) {
        LinearLayout link = row(context);
        link.setGravity(Gravity.CENTER_VERTICAL);
        link.setBackground(touchCard(context, CARD, BORDER, 16));
        link.setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 14));
        elevate(link, 1f);
        link.addView(iconBadge(context, icon, SURFACE_SUBTLE, BLUE, 34, 17, 10));
        space(link, 11);
        LinearLayout label = column(context);
        label.addView(text(context, title, 15, INK, true));
        if (caption != null && !caption.isEmpty()) {
            gap(label, 3);
            label.addView(text(context, caption, 12, MUTED, false));
        }
        weight(link, label);
        space(link, 8);
        link.addView(iconView(context, R.drawable.ic_chevron_right, 14, MUTED));
        link.setFocusable(true);
        link.setOnClickListener(v -> {
            tapHaptic(v);
            action.run();
        });
        return link;
    }

    private static void showAchievements(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                         Runnable onChanged) {
        LinearLayout body = column(activity);
        refreshAchievements(activity, state, item, body, onChanged);
        bottomSheet(activity, "目标与成就", item.name, body);
    }

    private static void refreshAchievements(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                            LinearLayout body, Runnable onChanged) {
        body.removeAllViews();
        long now = System.currentTimeMillis();
        renderRewardsTab(activity, state, item, now, ZoneId.systemDefault(), state.abstinenceElapsedMs(item, now),
                body, () -> {
                    onChanged.run();
                    refreshAchievements(activity, state, item, body, onChanged);
                });
    }

    private static void showDiaryAndTrends(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                           boolean trendsFirst, Runnable onChanged) {
        LinearLayout body = column(activity);
        LinearLayout tabs = row(activity);
        tabs.setBackground(nookSubtleAlcove(activity, 16));
        tabs.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));
        LinearLayout content = column(activity);
        body.addView(tabs, -1, -2);
        gap(body, 14);
        body.addView(content, -1, -2);

        boolean[] initialized = {false};
        boolean[] lastTrends = {trendsFirst};
        Consumer<Boolean> render = trends -> {
            content.removeAllViews();
            for (int i = 0; i < tabs.getChildCount(); i++) {
                TextView tab = (TextView) tabs.getChildAt(i);
                boolean selected = (i == 1) == trends;
                tab.setSelected(selected);
                tab.setTextColor(selected ? BLUE : INK_SUB);
                tab.setBackground(selected
                        ? nookCardDrawable(activity, nookPaperColor(), nookRimColor(BORDER, BLUE),
                        nookLipColor(BORDER, BLUE), 12, 2f, true)
                        : null);
            }
            if (trends) {
                long now = System.currentTimeMillis();
                renderTrendsTab(activity, state, item, now, ZoneId.systemDefault(), state.abstinenceElapsedMs(item, now), content);
            } else {
                renderDiaryList(activity, state, item, content, onChanged);
            }
            if (initialized[0]) {
                animateContentEnter(content, trends ? 1 : -1, 16, 170L);
            }
            initialized[0] = true;
            lastTrends[0] = trends;
        };

        for (String name : new String[]{"全部日记", "趋势"}) {
            TextView tab = pillButton(activity, name, CARD, INK_SUB, 12, 38);
            tab.setOnClickListener(v -> {
                boolean targetTrends = "趋势".equals(name);
                if (lastTrends[0] == targetTrends) return;
                tapHaptic(v);
                render.accept(targetTrends);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            if (tabs.getChildCount() == 1) params.setMarginStart(dp(activity, 6));
            tabs.addView(tab, params);
        }
        render.accept(trendsFirst);
        bottomSheet(activity, "日记与趋势", item.name, body);
    }

    private static void renderDiaryList(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                        LinearLayout content, Runnable onChanged) {
        content.removeAllViews();
        TreeSet<String> dates = new TreeSet<>(Comparator.reverseOrder());
        dates.addAll(item.diaryNotes.keySet());
        dates.addAll(item.diaryTriggers.keySet());
        dates.addAll(item.relapseDates);
        if (dates.isEmpty()) {
            content.addView(text(activity, "暂无日记", 14, MUTED, false));
        }
        for (String key : dates) {
            LocalDate date;
            try {
                date = LocalDate.parse(key);
            } catch (DateTimeParseException ignored) {
                continue;
            }
            if (date.isAfter(LocalDate.now())) continue;
            String status = item.relapseDates.contains(key) ? " · 破戒" : "";
            String trigger = item.diaryTriggers.getOrDefault(key, "");
            if (!trigger.isEmpty()) status += " · " + trigger;
            LinearLayout entry = dashboardLink(activity, date + status, item.diaryNotes.getOrDefault(key, "查看当天记录"),
                    R.drawable.ic_timeline, () -> showDateDiaryDialog(activity, state, item, date, () -> {
                        onChanged.run();
                        renderDiaryList(activity, state, item, content, onChanged);
                    }));
            content.addView(entry);
            gap(content, 8);
        }
    }

    private static void renderTrendsTab(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                        long now, ZoneId zone, long elapsed, LinearLayout content) {
        long best = Math.max(item.longestMs, elapsed);
        int clean30 = state.abstinenceCleanDaysLast30(item, now, zone);

        // 2x2 KPI Grid
        LinearLayout row1 = row(activity);
        row1.addView(statTile(activity, "当前连胜", formatSummaryDuration(elapsed), BLUE),
                new LinearLayout.LayoutParams(0, -2, 1f));
        space(row1, 10);
        row1.addView(statTile(activity, "历史最长", formatSummaryDuration(best), CYAN),
                new LinearLayout.LayoutParams(0, -2, 1f));
        content.addView(row1);
        gap(content, 10);

        LinearLayout row2 = row(activity);
        row2.addView(statTile(activity, "近 30 天清醒", clean30 + " 天", GREEN),
                new LinearLayout.LayoutParams(0, -2, 1f));
        space(row2, 10);
        row2.addView(statTile(activity, "破戒记录", item.relapseCount + " 次", item.relapseCount > 0 ? RED : MUTED),
                new LinearLayout.LayoutParams(0, -2, 1f));
        content.addView(row2);
        gap(content, 12);

        // Multi-cycle Duration Chart
        LinearLayout chartCard = column(activity);
        chartCard.setBackground(nookCard(activity, 20, false));
        chartCard.setPadding(dp(activity, 16), dp(activity, 15), dp(activity, 16), dp(activity, 17));
        LinearLayout chHead = row(activity);
        weight(chHead, sectionAccentHeading(activity, "各轮坚持趋势", "目标 " + FocusSheets.formatAbstinenceTarget(item)));
        chartCard.addView(chHead);
        gap(chartCard, 10);
        AbstinenceTrendChartView chartView = new AbstinenceTrendChartView(
                activity, item.runs, elapsed, state.abstinenceTargetMs(item));
        chartCard.addView(chartView, -1, dp(activity, 168));
        content.addView(chartCard);
        gap(content, 12);

        // Trigger Attribution Distribution
        Map<String, Integer> triggerCounts = new LinkedHashMap<>();
        for (FocusState.AbstinenceRun run : item.runs) {
            if (run.relapsed() && run.triggerTag() != null && !run.triggerTag().isEmpty()) {
                triggerCounts.put(run.triggerTag(), triggerCounts.getOrDefault(run.triggerTag(), 0) + 1);
            }
        }
        for (Map.Entry<String, String> entry : item.diaryTriggers.entrySet()) {
            // Avoid double counting exact run tags only if runs already empty; keep merged cleanly:
            String tag = entry.getValue();
            if (tag != null && !tag.isEmpty() && item.runs.isEmpty()) {
                triggerCounts.put(tag, triggerCounts.getOrDefault(tag, 0) + 1);
            }
        }

        LinearLayout trigCard = column(activity);
        trigCard.setBackground(nookCard(activity, 20, false));
        trigCard.setPadding(dp(activity, 16), dp(activity, 15), dp(activity, 16), dp(activity, 17));
        trigCard.addView(sectionAccentHeading(activity, "常见复发诱因", null));
        gap(trigCard, 10);
        if (triggerCounts.isEmpty()) {
            trigCard.addView(text(activity, "暂无破戒记录", 13, MUTED, false));
        } else {
            List<Map.Entry<String, Integer>> sorted = new ArrayList<>(triggerCounts.entrySet());
            sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            int totalTrig = 0;
            for (var e : sorted) totalTrig += e.getValue();
            for (int i = 0; i < sorted.size(); i++) {
                var e = sorted.get(i);
                LinearLayout line = column(activity);
                LinearLayout top = row(activity);
                weight(top, text(activity, e.getKey(), 13, INK, true));
                int pct = totalTrig <= 0 ? 0 : Math.round(e.getValue() * 100f / totalTrig);
                top.addView(text(activity, e.getValue() + " 次 (" + pct + "%)", 12, MUTED, false));
                line.addView(top);
                gap(line, 5);
                GardenProgressBar bar = new GardenProgressBar(activity);
                bar.setPalette(i == 0 ? AMBER : BLUE, i == 0 ? RED : CYAN);
                bar.setProgress(totalTrig <= 0 ? 0f : (float) e.getValue() / totalTrig);
                line.addView(bar, -1, dp(activity, 8));
                trigCard.addView(line);
                if (i + 1 < sorted.size()) gap(trigCard, 10);
            }
        }
        content.addView(trigCard);
        gap(content, 12);

        // Recent Cycle Log
        if (!item.runs.isEmpty()) {
            LinearLayout logCard = column(activity);
            logCard.setBackground(nookCard(activity, 20, false));
            logCard.setPadding(dp(activity, 16), dp(activity, 15), dp(activity, 16), dp(activity, 17));
            logCard.addView(sectionAccentHeading(activity, "最近轮次档案", null));
            gap(logCard, 10);
            int startIdx = Math.max(0, item.runs.size() - 5);
            for (int i = item.runs.size() - 1; i >= startIdx; i--) {
                FocusState.AbstinenceRun r = item.runs.get(i);
                LinearLayout itemRow = row(activity);
                itemRow.setBackground(nookSubtleAlcove(activity, 14));
                itemRow.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
                LinearLayout info = column(activity);
                info.addView(text(activity, "坚持 " + formatSummaryDuration(r.durationMs())
                        + (r.triggerTag().isEmpty() ? "" : " · " + r.triggerTag()), 13, INK, true));
                if (!r.note().isEmpty()) {
                    gap(info, 2);
                    info.addView(text(activity, r.note(), 12, MUTED, false));
                }
                weight(itemRow, info);
                space(itemRow, 8);
                TextView statusTag = text(activity, r.relapsed() ? "破戒" : "完成", 11,
                        r.relapsed() ? RED : GREEN, true);
                statusTag.setBackground(softTagPill(activity,
                        r.relapsed() ? RED_SOFT : GREEN_SOFT,
                        r.relapsed() ? redStroke() : greenStroke(), 9));
                statusTag.setPadding(dp(activity, 9), dp(activity, 3), dp(activity, 9), dp(activity, 3));
                itemRow.addView(statusTag, -2, -2);
                logCard.addView(itemRow);
                if (i > startIdx) gap(logCard, 8);
            }
            content.addView(logCard);
        }
    }

    private static void renderRewardsTab(MainActivity activity, FocusState state, FocusState.Abstinence item,
                                         long now, ZoneId zone, long elapsed, LinearLayout content, Runnable syncData) {
        boolean reached = state.abstinenceReached(item, now);
        boolean canClaim = state.canClaimAbstinence(item, now);
        long guardRem = state.abstinenceGuardRemainingMs(item, now);
        long capLeft = state.remainingHabitCapMs(FocusState.logicDate(now, zone));
        int nextStage = FocusState.nextAbstinenceStageHours(item.targetHours);

        LinearLayout rewCard = column(activity);
        rewCard.setBackground(nookCard(activity, 22, false));
        rewCard.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 19));

        LinearLayout rHead = row(activity);
        rHead.addView(iconBadge(activity, R.drawable.ic_gift, BLUE_SOFT, BLUE, 42, 20, 14));
        space(rHead, 12);
        LinearLayout rInfo = column(activity);
        rInfo.addView(text(activity, "阶段激励结算", 16, INK, true));
        gap(rInfo, 2);
        rInfo.addView(text(activity, "当前目标 " + FocusSheets.formatAbstinenceTarget(item)
                + " · 奖励 " + item.rewardLabel(), 12, MUTED, false));
        weight(rHead, rInfo);
        rewCard.addView(rHead);
        gap(rewCard, 12);

        if (item.customReward.isEmpty()) {
            LinearLayout statRow = row(activity);
            statRow.addView(statTile(activity, "累计实得", item.totalEarnedMinutes + " 分钟", BLUE),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            space(statRow, 10);
            statRow.addView(statTile(activity, "今日额度剩余",
                            (capLeft / FocusState.MINUTE) + "/" + state.habitDailyCapMinutes + " 分",
                            capLeft > 0L ? GREEN : AMBER),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            rewCard.addView(statRow);
            gap(rewCard, 12);
        }

        if (guardRem > 0L) {
            TextView guardTip = text(activity, "防回溯护盾生效中（剩 " + formatSummaryDuration(guardRem) + "），期满后可正常领取。",
                    12, AMBER, true);
            guardTip.setBackground(softTagPill(activity, AMBER_SOFT, nookRimColor(BORDER, AMBER), 12));
            guardTip.setPadding(dp(activity, 10), dp(activity, 7), dp(activity, 10), dp(activity, 7));
            rewCard.addView(guardTip, -1, -2);
            gap(rewCard, 10);
        }

        if (canClaim && !item.customReward.isEmpty()) {
            LinearLayout claim = dashboardAction(activity, "标记奖励已领取", R.drawable.ic_check,
                    BLUE, 0xffffffff, blueStroke(), () -> triggerHarvest(activity, state, item, null, syncData));
            rewCard.addView(claim, -1, -2);
        } else if (canClaim) {
            boolean blocked = state.isLayFlat() || capLeft <= 0L;
            String btnText = state.isLayFlat() ? "躺平模式今日暂停"
                    : capLeft <= 0L ? "今日戒断额度已满（" + FocusState.resetLabel() + "可领）"
                    : "立即领取 +" + Math.min(item.rewardMinutes, (int) (capLeft / FocusState.MINUTE)) + " 分钟";
            LinearLayout claimBtn = nookTactileButton(activity, btnText, R.drawable.ic_gift,
                    blocked ? nookSubtleColor() : GREEN,
                    blocked ? MUTED : 0xffffffff,
                    blocked ? BORDER : greenStroke(),
                    blocked ? nookLipColor(BORDER, 0) : nookBlend(GREEN, 0xFF000000, 0.28f),
                    14, 44, () -> triggerHarvest(activity, state, item, null, syncData));
            rewCard.addView(claimBtn, -1, -2);
        } else if (reached && guardRem <= 0L) {
            String btnLbl = nextStage > item.targetHours
                    ? "种下下一阶段树苗（" + FocusSheets.formatAbstinenceTarget(nextStage) + "）"
                    : "已达最高阶，种下新一轮树苗";
            LinearLayout advBtn = dashboardAction(activity, btnLbl, R.drawable.ic_nav_abstain,
                    BLUE, 0xffffffff, blueStroke(), () -> showPlantNextStageSheet(activity, state, item, syncData));
            rewCard.addView(advBtn, -1, -2);
        } else {
            long rem = Math.max(0L, state.abstinenceTargetMs(item) - elapsed);
            LinearLayout hintBtn = nookTactileButton(activity, "距离达标领奖还剩 " + formatSummaryDuration(rem),
                    R.drawable.ic_clock, nookSubtleColor(), MUTED, BORDER, nookLipColor(BORDER, 0),
                    14, 42, () -> Toast.makeText(activity, "保持坚持即可解锁本阶奖励，不会丢失当前连胜",
                            Toast.LENGTH_SHORT).show());
            rewCard.addView(hintBtn, -1, -2);
        }
        content.addView(rewCard);
        gap(content, 14);

        // Single canonical home for Milestone Grid
        content.addView(buildMilestonesCard(activity, item, elapsed));
    }

    private static final class DiaryCalendar extends LinearLayout {
        private final MainActivity activity;
        private final FocusState state;
        private final FocusState.Abstinence item;
        private final Consumer<LocalDate> onSelectedDate;
        private final Runnable onChanged;
        private LocalDate selected;
        private YearMonth shownMonth;
        private int pendingMonthDir;

        DiaryCalendar(MainActivity activity, FocusState state, FocusState.Abstinence item, LocalDate date,
                      Consumer<LocalDate> onSelectedDate, Runnable onChanged) {
            super(activity);
            this.activity = activity;
            this.state = state;
            this.item = item;
            this.onSelectedDate = onSelectedDate;
            this.onChanged = onChanged;
            selected = date == null || date.isAfter(LocalDate.now()) ? LocalDate.now() : date;
            shownMonth = YearMonth.from(selected);
            setOrientation(VERTICAL);
            setBackground(nookCard(activity, 24, false));
            setPadding(dp(activity, 15), dp(activity, 15), dp(activity, 15), dp(activity, 17));
            elevate(this, 2f);
            render();
        }

        private void render() {
            removeAllViews();
            LocalDate today = LocalDate.now();
            LocalDate firstTrackedDay = state.abstinenceFirstTrackedDay(item, ZoneId.systemDefault());
            LinearLayout month = row(activity);
            month.addView(monthButton("‹", "上个月", shownMonth.minusMonths(1), true, -1), dp(activity, 34), -2);
            TextView title = text(activity, shownMonth.getYear() + "年" + shownMonth.getMonthValue() + "月", 16, INK, true);
            title.setGravity(Gravity.CENTER);
            weight(month, title);
            month.addView(monthButton("›", "下个月", shownMonth.plusMonths(1), shownMonth.isBefore(YearMonth.from(today)), 1),
                    dp(activity, 34), -2);
            addView(month);
            gap(this, 12);

            LinearLayout weekdayRow = row(activity);
            for (String weekday : new String[]{"一", "二", "三", "四", "五", "六", "日"}) {
                TextView name = text(activity, weekday, 12, MUTED, false);
                name.setGravity(Gravity.CENTER);
                weight(weekdayRow, name);
            }
            addView(weekdayRow);
            gap(this, 5);

            LinearLayout monthGrid = column(activity);
            LocalDate first = shownMonth.atDay(1);
            LocalDate firstCell = first.minusDays(first.getDayOfWeek().getValue() - 1L);
            for (int week = 0; week < 6; week++) {
                LinearLayout line = row(activity);
                for (int day = 0; day < 7; day++) {
                    LocalDate date = firstCell.plusDays(week * 7L + day);
                    String key = date.toString();
                    boolean dimmed = !YearMonth.from(date).equals(shownMonth) || date.isAfter(today);
                    boolean relapse = !dimmed && item.relapseDates.contains(key);
                    boolean hasDiary = !dimmed && (item.diaryNotes.containsKey(key) || item.diaryTriggers.containsKey(key));
                    boolean clean = !dimmed && !relapse && firstTrackedDay != null && !date.isBefore(firstTrackedDay);
                    boolean active = date.equals(selected);
                    CalendarDayView cell = new CalendarDayView(activity, date.getDayOfMonth(), relapse,
                            hasDiary, clean, active, dimmed);
                    if (!dimmed) {
                        cell.setContentDescription(formatDay(date) + (relapse ? "，已记录破戒" : (clean ? "，坚持" : ""))
                                + (hasDiary ? "，有日记" : ""));
                        cell.setSelected(active);
                        cell.setFocusable(true);
                        cell.setOnClickListener(v -> {
                            tapHaptic(v);
                            select(date);
                        });
                    } else {
                        cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    }
                    line.addView(cell, new LayoutParams(0, dp(activity, 43), 1f));
                }
                monthGrid.addView(line);
            }
            addView(monthGrid);
            if (pendingMonthDir != 0) {
                int dir = pendingMonthDir;
                pendingMonthDir = 0;
                animateContentEnter(monthGrid, dir, 18, 170L);
            }
            gap(this, 10);

            LinearLayout legend = row(activity);
            String[] labels = {"坚持", "选中", "破戒", "未记录"};
            int[] colors = {isDark() ? BLUE_SOFT : switch (colorTheme()) {
                case FocusState.PALETTE_SAGE -> 0xffa7c4a1;
                case FocusState.PALETTE_SAKURA -> 0xffe6a8bc;
                case FocusState.PALETTE_INDULGENT -> 0xfff0b881;
                case FocusState.PALETTE_LAY_FLAT -> 0xffb8a7f5;
                default -> 0xffadc7f4;
            }, BLUE, RED, LINE};
            for (int i = 0; i < labels.length; i++) {
                LinearLayout item = row(activity);
                item.setGravity(Gravity.CENTER);
                View dot = new View(activity);
                dot.setBackground(shape(activity, colors[i], 5));
                item.addView(dot, dp(activity, 7), dp(activity, 7));
                space(item, 4);
                item.addView(text(activity, labels[i], 11, MUTED, false));
                weight(legend, item);
            }
            addView(legend);
            gap(this, 12);
            divider(this);
            gap(this, 11);

            String key = selected.toString();
            String note = item.diaryNotes.getOrDefault(key, "");
            String trigger = item.diaryTriggers.getOrDefault(key, "");
            boolean hasRecord = !note.isEmpty() || !trigger.isEmpty() || item.relapseDates.contains(key);
            String status = !note.isEmpty() ? "已有日记" : hasRecord ? "已有记录" : "暂无日记";

            TextView statusTv = text(activity, formatDay(selected) + " · " + status, 13, INK, true);
            addView(statusTv, -1, -2);

            if (!note.isEmpty() || !trigger.isEmpty()) {
                gap(this, 6);
                TextView preview = text(activity, note.isEmpty() ? "诱因 · " + trigger : note, 12.5f, INK_SUB, false);
                preview.setBackground(shape(activity, SURFACE_SUBTLE, 10));
                preview.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
                preview.setMaxLines(2);
                preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                addView(preview, -1, -2);
            }

            gap(this, 10);
            if (item.relapseDates.contains(key) || selected.isBefore(today)) {
                LinearLayout actionRow = row(activity);
                weight(actionRow, solidActionButton(activity, hasRecord ? "编辑日记" : "写日记",
                        R.drawable.ic_edit, BLUE_SOFT, BLUE, BLUE,
                        () -> showDateDiaryDialog(activity, state, item, selected, onChanged)));
                space(actionRow, 10);
                weight(actionRow, solidActionButton(activity, "管理破戒记录",
                        R.drawable.ic_tune, SURFACE_SUBTLE, INK_SUB, INK,
                        () -> showRelapseDiaryDialog(activity, state, item, selected, onChanged)));
                addView(actionRow, -1, -2);
            } else {
                addView(solidActionButton(activity, hasRecord ? "编辑日记" : "写日记",
                        R.drawable.ic_edit, BLUE_SOFT, BLUE, BLUE,
                        () -> showDateDiaryDialog(activity, state, item, selected, onChanged)), -1, -2);
            }

            gap(this, 10);
            LinearLayout reset = solidActionButton(activity, "记录破戒并重置计时", R.drawable.ic_clock,
                    isDark() ? 0xff9e303e : 0xffd4424e, ON_ACCENT, ON_ACCENT,
                    () -> showRecordRelapseDialog(activity, state, item, () -> {
                        onSelectedDate.accept(LocalDate.now());
                        onChanged.run();
                    }));
            reset.setMinimumHeight(dp(activity, 42));
            addView(reset, -1, -2);
        }

        private TextView monthButton(String arrow, String description, YearMonth month, boolean enabled, int dir) {
            TextView button = pillButton(activity, arrow, SURFACE_SUBTLE, enabled ? INK_SUB : MUTED, 10, 34);
            button.setBackground(touch(activity, SURFACE_SUBTLE, 10));
            button.setAlpha(enabled ? 1f : 0.55f);
            button.setContentDescription(description);
            button.setTextSize(20);
            button.setPadding(0, 0, 0, dp(activity, 1));
            button.setEnabled(enabled);
            button.setOnClickListener(v -> {
                if (!enabled) return;
                tapHaptic(v);
                pendingMonthDir = dir;
                LocalDate today = LocalDate.now();
                select(month.equals(YearMonth.from(today)) ? today : month.atDay(Math.min(selected.getDayOfMonth(), month.lengthOfMonth())));
            });
            return button;
        }

        void refresh() {
            render();
        }

        private void select(LocalDate date) {
            selected = date;
            shownMonth = YearMonth.from(date);
            onSelectedDate.accept(date);
            render();
        }
    }

    private static String formatDay(LocalDate date) {
        return date.getMonthValue() + "月" + date.getDayOfMonth() + "日";
    }

    private static LinearLayout buildMilestonesCard(Context context, FocusState.Abstinence item, long elapsed) {
        LinearLayout card = column(context);
        card.setBackground(nookCard(context, 22, false));
        card.setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 19));

        long bestDays = TimeUnit.MILLISECONDS.toDays(Math.max(item.longestMs, elapsed));
        int unlocked = 0;
        for (int d : MILESTONE_DAYS) if (bestDays >= d) unlocked++;

        LinearLayout header = row(context);
        weight(header, sectionAccentHeading(context, "戒断里程碑", null));
        TextView badge = text(context, unlocked + "/" + MILESTONE_DAYS.length + " 已解锁",
                11.5f, BLUE, true);
        badge.setFontFeatureSettings("tnum");
        badge.setBackground(softTagPill(context, BLUE_SOFT, blueStroke(), 10));
        badge.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        header.addView(badge, -2, -2);
        card.addView(header);
        gap(card, 12);

        String nextLabel = unlocked < MILESTONE_DAYS.length
                ? "差" + (MILESTONE_DAYS[unlocked] - bestDays) + "天" : "";
        for (int r = 0; r < 2; r++) {
            LinearLayout gridRow = row(context);
            for (int c = 0; c < 5; c++) {
                int idx = r * 5 + c;
                int dayVal = MILESTONE_DAYS[idx];
                gridRow.addView(milestoneTile(context, dayVal, idx < unlocked, idx == unlocked, nextLabel),
                        new LinearLayout.LayoutParams(0, -2, 1f));
                if (c < 4) space(gridRow, 6);
            }
            card.addView(gridRow);
            if (r == 0) gap(card, 8);
        }
        return card;
    }

    private static LinearLayout milestoneTile(Context context, int days, boolean reached,
                                              boolean isNext, String nextLabel) {
        LinearLayout tile = column(context);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(context, 80));
        tile.setPadding(dp(context, 4), dp(context, 10), dp(context, 4), dp(context, 12));
        tile.setBackground(reached
                ? nookCardDrawable(context, BLUE_SOFT, blueStroke(), nookLipColor(BORDER, BLUE), 14, 2f, false)
                : isNext
                ? nookCardDrawable(context, nookPaperColor(), cyanStroke(), nookLipColor(BORDER, CYAN), 14, 2f, false)
                : nookSubtleAlcove(context, 14));
        int iconRes = reached ? R.drawable.ic_check_circle : (isNext ? R.drawable.ic_flame : R.drawable.ic_lock);
        int tint = reached ? 0 : (isNext ? CYAN : MUTED);
        tile.addView(iconView(context, iconRes, 22, tint));
        gap(tile, 5);
        TextView numTv = text(context, days + " 天", 12, reached ? BLUE : (isNext ? INK : MUTED), true);
        numTv.setGravity(Gravity.CENTER);
        tile.addView(numTv);
        TextView nextTv = text(context, nextLabel, 10, CYAN, true);
        nextTv.setGravity(Gravity.CENTER);
        nextTv.setVisibility(isNext ? View.VISIBLE : View.INVISIBLE);
        tile.addView(nextTv);
        return tile;
    }

    private static LinearLayout statTile(Context context, String label, String value, int tint) {
        LinearLayout tile = column(context);
        tile.setBackground(nookCard(context, 18, false));
        tile.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 14));
        tile.addView(text(context, label, 12, MUTED, false));
        gap(tile, 4);
        TextView v = text(context, value, 19, tint, true);
        v.setFontFeatureSettings("tnum");
        tile.addView(v);
        return tile;
    }

    private static void showReasonDialog(MainActivity activity, FocusState.Abstinence item, Runnable onSaved) {
        LinearLayout body = column(activity);
        EditText input = styledInput(activity, "例如：睡好觉，把精力留给重要的人和事",
                item.reason, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setSingleLine(false);
        input.setMinLines(3);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        body.addView(input, -1, -2);
        cardDialog(activity, R.drawable.ic_edit, BLUE_SOFT, BLUE,
                "想改变的理由", "写一句真正能拉住自己的话。", body,
                "取消", "保存", false, true, () -> {
                    item.reason = input.getText().toString().trim();
                    onSaved.run();
                });
    }

    private static LinearLayout buildTriggerSelector(Context context, String[] chosen) {
        LinearLayout box = column(context);
        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            box.removeAllViews();
            for (int r = 0; r < 2; r++) {
                LinearLayout rowView = row(context);
                for (int c = 0; c < 3; c++) {
                    String tag = TRIGGER_TAGS[r * 3 + c];
                    boolean active = tag.equals(chosen[0]);
                    TextView chip = pillButton(context, tag, active ? AMBER_SOFT : SURFACE_SUBTLE,
                            active ? AMBER : INK_SUB, 10, 32);
                    chip.setBackground(touchCard(context, active ? AMBER_SOFT : SURFACE_SUBTLE,
                            active ? amberStroke() : BORDER, 10));
                    chip.setTextSize(12);
                    chip.setOnClickListener(v -> {
                        tapHaptic(v);
                        chosen[0] = active ? "" : tag;
                        rebuild[0].run();
                    });
                    rowView.addView(chip, new LinearLayout.LayoutParams(0, -2, 1f));
                    if (c < 2) space(rowView, 6);
                }
                box.addView(rowView);
                if (r == 0) gap(box, 6);
            }
        };
        rebuild[0].run();
        return box;
    }

    private static void showRecordRelapseDialog(MainActivity activity, FocusState state,
                                                FocusState.Abstinence item, Runnable onSaved) {
        LinearLayout body = column(activity);
        body.addView(text(activity, "这次主要是什么触发了破戒？（选填）", 12, INK_SUB, true));
        gap(body, 6);
        final String[] chosenTrigger = {""};
        body.addView(buildTriggerSelector(activity, chosenTrigger));
        gap(body, 10);

        EditText noteInput = styledInput(activity, "记下当时的场景或感受，方便下次避开（选填）",
                "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        noteInput.setSingleLine(false);
        noteInput.setMinLines(2);
        noteInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        body.addView(noteInput, -1, -2);

        cardDialog(activity, R.drawable.ic_close, RED_SOFT, RED,
                "记录本次破戒",
                "别自责，诚实记录才能看清诱因。\n确认后将保存本轮时长并从现在重新计时。",
                body, "再坚持一下", "确认记录并重计", true, true, () -> {
                    state.resetAbstinence(item.id, System.currentTimeMillis(), ZoneId.systemDefault(),
                            true, noteInput.getText().toString().trim(), chosenTrigger[0]);
                    onSaved.run();
                    Toast.makeText(activity, "已记录复盘并开启全新一轮", Toast.LENGTH_SHORT).show();
                });
    }

    private static void showDateDiaryDialog(MainActivity activity, FocusState state,
                                            FocusState.Abstinence item, LocalDate date, Runnable onSaved) {
        String key = date.toString();
        LinearLayout body = column(activity);
        EditText noteInput = styledInput(activity, "记下当天的心情、进展或收获",
                item.diaryNotes.getOrDefault(key, ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        noteInput.setSingleLine(false);
        noteInput.setMinLines(3);
        noteInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        body.addView(noteInput, -1, -2);
        cardDialog(activity, R.drawable.ic_edit, BLUE_SOFT, BLUE, formatDay(date) + " · 戒断日记",
                null, body, "取消", "保存", false, true, () -> {
                    state.setAbstinenceCalendarRecord(item.id, date, item.relapseDates.contains(key),
                            noteInput.getText().toString().trim(), item.diaryTriggers.getOrDefault(key, ""),
                            System.currentTimeMillis(), ZoneId.systemDefault());
                    onSaved.run();
                });
    }

    private static void showRelapseDiaryDialog(MainActivity activity, FocusState state,
                                               FocusState.Abstinence item, LocalDate date, Runnable onSaved) {
        String key = date.toString();
        boolean initRelapsed = item.relapseDates.contains(key);
        boolean[] relapsed = {initRelapsed};
        String[] chosenTrigger = {item.diaryTriggers.getOrDefault(key, "")};
        String initNote = item.diaryNotes.getOrDefault(key, "");

        LinearLayout body = column(activity);
        TextView statusChip = pillButton(activity, "", SURFACE_SUBTLE, INK, 12, 38);
        Runnable syncChip = () -> {
            if (relapsed[0]) {
                statusChip.setText("当天状态：已记为破戒（点击改为清醒）");
                statusChip.setTextColor(RED);
                statusChip.setBackground(touchCard(activity, RED_SOFT, redStroke(), 12));
            } else {
                statusChip.setText("当天状态：保持清醒（点击记为破戒）");
                statusChip.setTextColor(GREEN);
                statusChip.setBackground(touchCard(activity, GREEN_SOFT, greenStroke(), 12));
            }
        };
        syncChip.run();
        statusChip.setOnClickListener(v -> {
            tapHaptic(v);
            relapsed[0] = !relapsed[0];
            syncChip.run();
        });
        body.addView(statusChip, -1, -2);
        gap(body, 10);

        body.addView(text(activity, "触发诱因（选填）", 12, INK_SUB, true));
        gap(body, 6);
        body.addView(buildTriggerSelector(activity, chosenTrigger));
        gap(body, 10);

        EditText noteInput = styledInput(activity, "记录这一天的反思或收获（选填）",
                initNote, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        noteInput.setSingleLine(false);
        noteInput.setMinLines(3);
        noteInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        body.addView(noteInput, -1, -2);

        String subNote = initRelapsed && key.equals(item.previousStartedForDate)
                ? "取消破戒可自动恢复当日误触前的连胜计时。"
                : "随时补充情绪与复盘笔记。";

        cardDialog(activity, R.drawable.ic_edit, BLUE_SOFT, BLUE,
                formatDay(date) + " · 管理破戒记录",
                subNote, body, "取消", "保存", false, true, () -> {
                    state.setAbstinenceCalendarRecord(item.id, date, relapsed[0],
                            noteInput.getText().toString().trim(), chosenTrigger[0],
                            System.currentTimeMillis(), ZoneId.systemDefault());
                    onSaved.run();
                });
    }

    static void showDiarySheet(MainActivity activity, FocusState state, FocusState.Abstinence item, Runnable onChanged) {
        LinearLayout body = column(activity);
        final LocalDate[] selectedDate = {LocalDate.now()};
        final DiaryCalendar[] calRef = {null};
        Runnable sync = () -> {
            if (calRef[0] != null) calRef[0].refresh();
            onChanged.run();
        };
        calRef[0] = new DiaryCalendar(activity, state, item, selectedDate[0],
                d -> selectedDate[0] = d, sync);
        body.addView(calRef[0]);
        gap(body, 10);
        body.addView(dashboardLink(activity, "查看全部日记与趋势", null,
                R.drawable.ic_timeline, () -> showDiaryAndTrends(activity, state, item, false, sync)));
        bottomSheet(activity, "戒断日记", item.name, body);
    }

    static void showAddChallengeSheet(MainActivity activity, FocusState state,
                                      Consumer<ChallengePreset> onStartPreset, Runnable onCustom) {
        if (!state.canAddAbstinence()) {
            Toast.makeText(activity, "最多同时开启 " + FocusState.MAX_ACTIVE_ABSTINENCES + " 个戒断目标",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout body = column(activity);
        Dialog[] sheetRef = {null};
        body.addView(buildPresetGrid(activity, state, ALL_PRESETS, preset -> {
            boolean alreadyActive = false;
            for (FocusState.Abstinence existing : state.abstinences.values()) {
                if (preset.name().equals(existing.name)) {
                    alreadyActive = true;
                    break;
                }
            }
            if (alreadyActive) {
                if (sheetRef[0] != null) sheetRef[0].dismiss();
                onStartPreset.accept(preset);
                return;
            }
            String message = "目标时长：" + (preset.targetHours() / 24) + " 天 · 达成奖励：+" + preset.rewardMinutes() + " 分钟"
                    + "\n\n开启后将立即开始计时；若关联拦截应用，戒断期间将被完全拦截禁止打开。";
            if (state.isRuleLocked(RuleLock.Item.ABSTINENCE, System.currentTimeMillis())) {
                message += "\n\n当前「戒断挑战配置」处于锁定模式，开启后锁定期内不可删除。";
            }
            confirmDialog(activity, R.drawable.ic_nav_abstain, BLUE_SOFT, BLUE,
                    "确认开启戒断「" + preset.name() + "」？",
                    message,
                    "再想想", "确认开启", false, () -> {
                        if (sheetRef[0] != null) sheetRef[0].dismiss();
                        onStartPreset.accept(preset);
                    });
        }));
        gap(body, 14);
        TextView customBtn = primaryButton(activity, "自定义戒断挑战");
        customBtn.setMinHeight(dp(activity, 44));
        customBtn.setOnClickListener(v -> {
            tapHaptic(v);
            if (sheetRef[0] != null) sheetRef[0].dismiss();
            onCustom.run();
        });
        body.addView(customBtn, -1, -2);
        sheetRef[0] = bottomSheet(activity, "开启一个新挑战", null, body);
    }

    private static List<OrchardSceneView.PlantedTree> buildOrchardSnapshot(FocusState state, long now) {
        List<OrchardSceneView.PlantedTree> list = new ArrayList<>();
        if (state == null) return list;
        for (FocusState.Abstinence a : state.abstinences.values()) {
            float rawP = state.abstinenceStageProgress(a, now);
            // Quantize stageProgress subtly (5% steps) so 1s clock ticks never trigger unnecessary orchard re-sorts
            float qProg = Math.min(1f, (float) Math.floor(rawP * 20f) / 20f);
            list.add(new OrchardSceneView.PlantedTree(
                    a.resolvedTreeSpecies(),
                    qProg,
                    fruitStateFor(state, a, now),
                    a.rewardClaimed
            ));
        }
        return list;
    }

    private static void showGardenGrowthDialog(MainActivity activity, FocusState state, long now,
                                               OrchardSceneView orchardView) {
        int totalTrees = state.totalHarvestedTrees();
        String ruleNote = "每达成一个阶段即可收获果实并永久收录至果园图鉴；树林仅展示当前进行中的目标（最多 "
                + FocusState.MAX_ACTIVE_ABSTINENCES + " 棵），已收获记录永不消失。";
        LinearLayout body = column(activity);

        FrameLayout panoramaWrap = new FrameLayout(activity);
        panoramaWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(activity, themeCardRadius(18)));
            }
        });
        panoramaWrap.setClipToOutline(true);
        panoramaWrap.setForeground(cardBg(activity, 0x00000000, BORDER, 18));
        elevate(panoramaWrap, 1.5f);
        OrchardSceneView orchardPreview = new OrchardSceneView(activity);
        orchardPreview.setGardener(state.orchardGardener, false);
        orchardPreview.setOrchard(buildOrchardSnapshot(state, now), state.harvestedTrees);
        panoramaWrap.addView(orchardPreview, new FrameLayout.LayoutParams(-1, -1));
        body.addView(panoramaWrap, -1, dp(activity, 168));
        gap(body, 14);

        body.addView(sectionAccentHeading(activity, "果园小园丁", null));
        gap(body, 8);
        LinearLayout gardenerGrid = column(activity);
        String[] gIds = {FocusState.GARDENER_DORO, FocusState.GARDENER_PHOEBE,
                FocusState.GARDENER_FISH, FocusState.GARDENER_XIAOSI};
        String[] gNames = {"Doro", "菲比啾比", "小肥鱼", "小祀"};
        int[] gIcons = {R.drawable.doro_idle, R.drawable.phoebe_idle,
                R.drawable.fish_idle, R.drawable.xiaosi_idle};
        Runnable[] refreshGardeners = new Runnable[1];
        LinearLayout[] gCards = new LinearLayout[gIds.length];
        TextView[] gBadges = new TextView[gIds.length];
        for (int r = 0; r < 2; r++) {
            LinearLayout gardenerRow = row(activity);
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                LinearLayout card = column(activity);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
                ImageView avatar = new ImageView(activity);
                avatar.setImageResource(gIcons[idx]);
                avatar.setScaleType(ImageView.ScaleType.FIT_CENTER);
                card.addView(avatar, dp(activity, 48), dp(activity, 48));
                gap(card, 3);
                TextView name = text(activity, gNames[idx], 14, INK, true);
                name.setGravity(Gravity.CENTER);
                card.addView(name, -1, -2);
                gap(card, 3);
                TextView pill = text(activity, "", 10.5f, MUTED, true);
                pill.setPadding(dp(activity, 7), dp(activity, 2), dp(activity, 7), dp(activity, 2));
                card.addView(pill, -2, -2);
                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    tapHaptic(v);
                    if (!gIds[idx].equals(state.orchardGardener)) {
                        state.setOrchardGardener(gIds[idx]);
                        orchardView.setGardener(state.orchardGardener, false);
                        orchardPreview.setGardener(state.orchardGardener, true);
                        refreshGardeners[0].run();
                        FocusStore.get(activity).save();
                    }
                });
                gCards[idx] = card;
                gBadges[idx] = pill;
                gardenerRow.addView(card, new LinearLayout.LayoutParams(0, -2, 1f));
                if (c == 0) space(gardenerRow, 8);
            }
            gardenerGrid.addView(gardenerRow, -1, -2);
            if (r == 0) gap(gardenerGrid, 8);
        }
        refreshGardeners[0] = () -> {
            for (int i = 0; i < gIds.length; i++) {
                boolean active = gIds[i].equals(state.orchardGardener);
                gCards[i].setBackground(cardBg(activity, active ? BLUE_SOFT : CARD,
                        active ? BLUE : BORDER, 16));
                gBadges[i].setText(active ? "使用中" : "点击切换");
                gBadges[i].setTextColor(active ? ON_ACCENT : MUTED);
                gBadges[i].setBackground(shape(activity, active ? BLUE : SURFACE_SUBTLE, 8));
            }
        };
        refreshGardeners[0].run();
        body.addView(gardenerGrid, -1, -2);
        gap(body, 14);

        body.addView(sectionAccentHeading(activity, "果树图鉴与收获", null));
        gap(body, 10);
        LinearLayout speciesGrid = column(activity);
        TreeCatalog.Species[] catalog = TreeCatalog.ALL;
        for (int rowStart = 0; rowStart < catalog.length; rowStart += 2) {
            EqualHeightRow speciesRow = new EqualHeightRow(activity);
            for (int c = 0; c < 2; c++) {
                int sIdx = rowStart + c;
                if (sIdx >= catalog.length) {
                    speciesRow.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));
                    continue;
                }
                TreeCatalog.Species sp = catalog[sIdx];
                int count = state.harvestedTrees.getOrDefault(sp.id(), 0);
                LinearLayout card = column(activity);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setBackground(cardBg(activity, CARD, BORDER, 16));
                card.setPadding(dp(activity, 10), dp(activity, 12), dp(activity, 10), dp(activity, 12));

                AbstinenceTreeView preview = new AbstinenceTreeView(activity, false, true);
                preview.setScenicStyle(AbstinenceTreeView.ScenicStyle.SPECIMEN_BADGE);
                preview.setShowcase(sp.id(), 3, true);
                if (count == 0) preview.setAlpha(0.68f);
                card.addView(preview, dp(activity, 68), dp(activity, 68));
                gap(card, 6);

                TextView spName = text(activity, sp.name(), 14, INK, true);
                spName.setGravity(Gravity.CENTER);
                card.addView(spName);
                gap(card, 4);

                TextView badge = text(activity, count > 0 ? "已收获 " + count + " 棵" : "待首次采摘",
                        11, count > 0 ? BLUE : MUTED, true);
                badge.setBackground(shape(activity, count > 0 ? BLUE_SOFT : SURFACE_SUBTLE, 8));
                badge.setPadding(dp(activity, 8), dp(activity, 2), dp(activity, 8), dp(activity, 2));
                card.addView(badge, -2, -2);
                gap(card, 8);

                LinearLayout thumbRow = row(activity);
                thumbRow.setGravity(Gravity.CENTER);
                thumbRow.setBackground(shape(activity, SURFACE_SUBTLE, 10));
                thumbRow.setPadding(dp(activity, 6), dp(activity, 4), dp(activity, 6), dp(activity, 4));
                int thumbPx = dp(activity, 24);
                for (int st = 0; st < sp.stageRes().length; st++) {
                    thumbRow.addView(new JournalOrchardArt.StageThumbView(activity, sp, st), thumbPx, thumbPx);
                    if (st + 1 < sp.stageRes().length) space(thumbRow, 3);
                }
                card.addView(thumbRow, -2, -2);

                speciesRow.addView(card, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                if (c == 0) space(speciesRow, 10);
            }
            speciesGrid.addView(speciesRow, -1, -2);
            if (rowStart + 2 < catalog.length) gap(speciesGrid, 10);
        }
        body.addView(speciesGrid, -1, -2);

        bottomSheet(activity, "我的戒断果园", "已收获 " + totalTrees + " 棵果树", body,
                true, "果园说明", ruleNote);
    }

    static final class EqualHeightRow extends LinearLayout {
        EqualHeightRow(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.TOP);
            setBaselineAligned(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            int maxH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() != GONE && child instanceof LinearLayout) {
                    maxH = Math.max(maxH, child.getMeasuredHeight());
                }
            }
            if (maxH <= 0) return;
            boolean changed = false;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() != GONE && child instanceof LinearLayout
                        && child.getMeasuredHeight() != maxH) {
                    child.measure(
                            MeasureSpec.makeMeasureSpec(child.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY));
                    changed = true;
                }
            }
            if (changed) {
                setMeasuredDimension(getMeasuredWidth(), maxH + getPaddingTop() + getPaddingBottom());
            }
        }
    }

    static LinearLayout buildPresetGrid(MainActivity activity, FocusState state, ChallengePreset[] presets,
                                        Consumer<ChallengePreset> onPick) {
        LinearLayout grid = column(activity);
        for (int i = 0; i < presets.length; i += 2) {
            EqualHeightRow rowBox = new EqualHeightRow(activity);
            for (int c = 0; c < 2; c++) {
                int idx = i + c;
                if (idx >= presets.length) {
                    View spacer = new View(activity);
                    rowBox.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
                    break;
                }
                ChallengePreset preset = presets[idx];
                boolean alreadyActive = false;
                for (FocusState.Abstinence existing : state.abstinences.values()) {
                    if (preset.name().equals(existing.name)) {
                        alreadyActive = true;
                        break;
                    }
                }

                LinearLayout card = column(activity);
                card.setMinimumHeight(dp(activity, 90));
                card.setBackground(nookCard(activity, 20, true));
                card.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
                elevate(card, 2f);

                LinearLayout topRow = row(activity);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView titleTv = text(activity, preset.name(), 15, INK, true);
                titleTv.setSingleLine(true);
                titleTv.setEllipsize(TextUtils.TruncateAt.END);
                weight(topRow, titleTv);
                space(topRow, 6);

                TextView badge = text(activity, alreadyActive ? "进行中" : ("+" + preset.rewardMinutes() + " 分"),
                        11, alreadyActive ? BLUE : INK_SUB, true);
                badge.setFontFeatureSettings("tnum");
                badge.setSingleLine(true);
                badge.setBackground(shape(activity, alreadyActive ? BLUE_SOFT : SURFACE_SUBTLE, 8));
                badge.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
                topRow.addView(badge, -2, -2);
                card.addView(topRow);
                gap(card, 6);

                TextView subTv = text(activity, preset.subtitle(), 12, MUTED, false);
                subTv.setMaxLines(2);
                subTv.setEllipsize(TextUtils.TruncateAt.END);
                subTv.setLineSpacing(dp(activity, 1), 1.2f);
                card.addView(subTv);

                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    tapHaptic(v);
                    onPick.accept(preset);
                });

                rowBox.addView(card, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                if (c == 0) space(rowBox, 10);
            }
            grid.addView(rowBox, -1, -2);
            if (i + 2 < presets.length) gap(grid, 10);
        }
        return grid;
    }

    /** Bespoke Japanese-journal woven harvest fruit basket emblem for the Abstinence hero card. */
    static final class HarvestEmblemView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Path star = new Path();
        private final RectF rect = new RectF();
        private float cachedW = -1f;
        private Shader basketShader;

        HarvestEmblemView(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void playPop() {
            if (RedeemUi.reducedMotion(getContext())) return;
            animate().cancel();
            setScaleX(1f);
            setScaleY(1f);
            animate().scaleX(1.14f).scaleY(1.14f).setDuration(140)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(220)
                            .setInterpolator(new OvershootInterpolator(1.8f)).start())
                    .start();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float m = Math.min(w, h);
            if (m <= 0f) return;

            float cx = w * 0.50f;
            float cy = h * 0.50f;
            int ink = 0xff3d2e22;
            float sw = Math.max(1.3f, m * 0.025f);

            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            // 1. Soft translucent halo matching Redeem's floating emblem craft
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x26ffffff);
            canvas.drawCircle(cx, cy, m * 0.45f, paint);
            paint.setColor(0x16fffdf4);
            canvas.drawCircle(cx, cy, m * 0.36f, paint);

            // 2. Soft ground shadow beneath basket base
            rect.set(cx - m * 0.24f, cy + m * 0.25f, cx + m * 0.24f, cy + m * 0.32f);
            paint.setColor(0x28000000);
            canvas.drawOval(rect, paint);

            // 3. Curved honey-rattan basket handle arch (behind fruits)
            rect.set(cx - m * 0.23f, cy - m * 0.30f, cx + m * 0.23f, cy + m * 0.14f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw * 3.1f);
            paint.setColor(ink);
            canvas.drawArc(rect, 190f, 160f, false, paint);
            paint.setStrokeWidth(sw * 1.9f);
            paint.setColor(0xffd9ad73);
            canvas.drawArc(rect, 190f, 160f, false, paint);

            // 4. Fresh green orchard leaves peeking behind fruits
            drawLeaf(canvas, cx - m * 0.20f, cy - m * 0.08f, m * 0.16f, -138f, 0xff6fb865, ink, sw * 0.85f);
            drawLeaf(canvas, cx + m * 0.20f, cy - m * 0.09f, m * 0.15f, -38f, 0xff8fd182, ink, sw * 0.85f);

            // 5. Center-back sunny lemon / golden pear
            float ly = cy - m * 0.12f;
            float lr = m * 0.115f;
            path.reset();
            path.moveTo(cx, ly - lr * 1.02f);
            path.cubicTo(cx + lr * 0.92f, ly - lr * 0.72f, cx + lr * 1.02f, ly + lr * 0.72f, cx, ly + lr * 0.96f);
            path.cubicTo(cx - lr * 1.02f, ly + lr * 0.72f, cx - lr * 0.92f, ly - lr * 0.72f, cx, ly - lr * 1.02f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xfff7dc6a);
            canvas.drawPath(path, paint);
            paint.setColor(0xffe8c24a);
            canvas.drawCircle(cx + lr * 0.25f, ly + lr * 0.25f, lr * 0.50f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw * 0.90f);
            paint.setColor(ink);
            canvas.drawPath(path, paint);
            paint.setColor(0xddfffdf5);
            paint.setStrokeWidth(sw * 0.75f);
            rect.set(cx - lr * 0.52f, ly - lr * 0.56f, cx - lr * 0.08f, ly - lr * 0.12f);
            canvas.drawArc(rect, 195f, 70f, false, paint);

            // 6. Left-front coral-red apple
            float ax = cx - m * 0.125f;
            float ay = cy - m * 0.025f;
            float ar = m * 0.122f;
            path.reset();
            path.moveTo(ax, ay - ar * 0.58f);
            path.cubicTo(ax + ar * 0.54f, ay - ar * 1.00f, ax + ar * 1.04f, ay - ar * 0.30f, ax + ar * 0.84f, ay + ar * 0.42f);
            path.cubicTo(ax + ar * 0.66f, ay + ar * 0.96f, ax + ar * 0.18f, ay + ar * 0.98f, ax, ay + ar * 0.82f);
            path.cubicTo(ax - ar * 0.18f, ay + ar * 0.98f, ax - ar * 0.66f, ay + ar * 0.96f, ax - ar * 0.84f, ay + ar * 0.42f);
            path.cubicTo(ax - ar * 1.04f, ay - ar * 0.30f, ax - ar * 0.54f, ay - ar * 1.00f, ax, ay - ar * 0.58f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffef746f);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw * 0.95f);
            paint.setColor(ink);
            canvas.drawPath(path, paint);
            canvas.drawLine(ax, ay - ar * 0.60f, ax + ar * 0.08f, ay - ar * 1.02f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xeefff5f4);
            canvas.drawCircle(ax - ar * 0.36f, ay - ar * 0.18f, Math.max(1.2f, ar * 0.16f), paint);

            // 7. Right-front blush honey peach
            float px = cx + m * 0.125f;
            float py = cy - m * 0.020f;
            float pr = m * 0.118f;
            path.reset();
            path.moveTo(px, py + pr * 0.90f);
            path.cubicTo(px - pr * 1.04f, py + pr * 0.56f, px - pr * 1.04f, py - pr * 0.66f, px - pr * 0.12f, py - pr * 0.72f);
            path.quadTo(px, py - pr * 0.92f, px + pr * 0.12f, py - pr * 0.72f);
            path.cubicTo(px + pr * 1.04f, py - pr * 0.66f, px + pr * 1.04f, py + pr * 0.56f, px, py + pr * 0.90f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xfff7a4b8);
            canvas.drawPath(path, paint);
            paint.setColor(0x99fff2e8);
            rect.set(px - pr * 0.44f, py - pr * 0.56f, px + pr * 0.26f, py + pr * 0.18f);
            canvas.drawOval(rect, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw * 0.92f);
            paint.setColor(ink);
            canvas.drawPath(path, paint);
            paint.setStrokeWidth(sw * 0.68f);
            path.reset();
            path.moveTo(px, py - pr * 0.64f);
            path.quadTo(px + pr * 0.20f, py - pr * 0.12f, px, py + pr * 0.34f);
            canvas.drawPath(path, paint);

            // 8. Woven rattan harvest basket body
            float bTop = cy + m * 0.025f;
            float bBot = cy + m * 0.285f;
            float topHw = m * 0.265f;
            float botHw = m * 0.195f;
            path.reset();
            path.moveTo(cx - topHw, bTop);
            path.lineTo(cx + topHw, bTop);
            path.lineTo(cx + botHw + m * 0.02f, bBot - m * 0.045f);
            path.quadTo(cx + botHw, bBot, cx + botHw - m * 0.05f, bBot);
            path.lineTo(cx - botHw + m * 0.05f, bBot);
            path.quadTo(cx - botHw, bBot, cx - botHw - m * 0.02f, bBot - m * 0.045f);
            path.close();

            if (Math.abs(w - cachedW) > 0.5f) {
                cachedW = w;
                basketShader = new LinearGradient(cx, bTop, cx, bBot,
                        0xfff2d2a2, 0xffd9ac72, Shader.TileMode.CLAMP);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(basketShader);
            canvas.drawPath(path, paint);
            paint.setShader(null);

            // Delicate horizontal & diagonal woven lines clipped inside basket
            canvas.save();
            canvas.clipPath(path);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw * 0.62f);
            paint.setColor(0xaa9c6f3b);
            float midY = (bTop + bBot) * 0.52f;
            canvas.drawLine(cx - topHw, midY, cx + topHw, midY, paint);
            canvas.drawLine(cx - topHw, midY + m * 0.068f, cx + topHw, midY + m * 0.068f, paint);
            for (int i = -3; i <= 3; i++) {
                float sx = cx + i * m * 0.075f;
                canvas.drawLine(sx - m * 0.03f, bTop + m * 0.02f, sx + m * 0.035f, bBot, paint);
                canvas.drawLine(sx + m * 0.03f, bTop + m * 0.02f, sx - m * 0.035f, bBot, paint);
            }
            canvas.restore();

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw);
            paint.setColor(ink);
            canvas.drawPath(path, paint);

            // Rolled woven rim lip across top of basket
            rect.set(cx - topHw - m * 0.022f, bTop - m * 0.034f, cx + topHw + m * 0.022f, bTop + m * 0.034f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xfff7ddb4);
            canvas.drawRoundRect(rect, m * 0.030f, m * 0.030f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw);
            paint.setColor(ink);
            canvas.drawRoundRect(rect, m * 0.030f, m * 0.030f, paint);

            // 9. Signature 4-point sparkles
            drawSparkle(canvas, cx + m * 0.36f, cy - m * 0.28f, dp(getContext(), 5.0f), 0xfffff0a6);
            drawSparkle(canvas, cx - m * 0.36f, cy + m * 0.26f, dp(getContext(), 4.0f), 0xccffffff);
        }

        private void drawLeaf(Canvas canvas, float bx, float by, float len, float angleDeg,
                              int fill, int ink, float sw) {
            canvas.save();
            canvas.translate(bx, by);
            canvas.rotate(angleDeg);
            path.reset();
            path.moveTo(0f, 0f);
            path.quadTo(len * 0.50f, -len * 0.44f, len, 0f);
            path.quadTo(len * 0.50f, len * 0.44f, 0f, 0f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw);
            paint.setColor(ink);
            canvas.drawPath(path, paint);
            canvas.drawLine(len * 0.12f, 0f, len * 0.72f, 0f, paint);
            canvas.restore();
        }

        private void drawSparkle(Canvas canvas, float sx, float sy, float r, int color) {
            star.reset();
            star.moveTo(sx, sy - r);
            star.quadTo(sx, sy, sx + r, sy);
            star.quadTo(sx, sy, sx, sy + r);
            star.quadTo(sx, sy, sx - r, sy);
            star.quadTo(sx, sy, sx, sy - r);
            star.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawPath(star, paint);
        }
    }

    static final class GardenHeroCard extends LinearLayout {
        private final FocusState state;
        private final OrchardSceneView orchardView;
        private final TextView successCountTv;
        private final HarvestEmblemView emblemView;

        GardenHeroCard(MainActivity activity, FocusState state, Runnable onCreateNew, Runnable onChanged) {
            super(activity);
            this.state = state;
            setOrientation(VERTICAL);
            setClipChildren(false);
            setClipToPadding(false);

            // Part A: standalone enlarged orchard illustration (matching Home's standalone hero graphic)
            FrameLayout orchardWrap = new FrameLayout(activity);
            orchardWrap.setBackground(cardBg(activity, isDark() ? 0xFF141E22 : 0xFFF6F8F2,
                    isDark() ? BORDER : 0, 22));
            orchardWrap.setClipToOutline(true);
            orchardWrap.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(activity, themeCardRadius(22)));
                }
            });
            elevate(orchardWrap, 1.5f);
            orchardView = new OrchardSceneView(activity, true);
            orchardView.setContentDescription("手账小树园全景，小园丁正在巡逻照料果树，可点击或拖动小园丁互动，点击天空查看果园图鉴");
            orchardView.setOnTap(() -> showGardenGrowthDialog(activity, state, System.currentTimeMillis(), orchardView));
            orchardWrap.addView(orchardView, new FrameLayout.LayoutParams(-1, -1));
            addView(orchardWrap, -1, dp(activity, 218));

            gap(this, 12);

            // Part B: standalone hero panel unified with Home's vaultCard (gradient, sizing, spacing & 3D button pair)
            LinearLayout panel = column(activity);
            panel.setBackground(gradientBg(activity, heroStart(), heroEnd(), 22));
            panel.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 16));
            elevate(panel, 5);

            LinearLayout topRow = row(activity);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout statCol = column(activity);
            LinearLayout countLine = row(activity);
            countLine.setGravity(Gravity.BOTTOM);
            successCountTv = text(activity, "0", 34, ON_ACCENT, true);
            successCountTv.setFontFeatureSettings("tnum");
            successCountTv.setIncludeFontPadding(false);
            countLine.addView(successCountTv);
            space(countLine, 6);
            TextView unitTv = text(activity, "次果实", 13, heroSub(), true);
            unitTv.setPadding(0, 0, 0, dp(activity, 4));
            countLine.addView(unitTv);
            statCol.addView(countLine, -1, -2);
            gap(statCol, 2);
            statCol.addView(text(activity, "已累计成功收获，继续坚持", 12, heroSub(), false));
            weight(topRow, statCol);
            space(topRow, 10);

            emblemView = new HarvestEmblemView(activity);
            emblemView.setContentDescription("查看果园图鉴");
            emblemView.setOnClickListener(v -> {
                tapHaptic(v);
                emblemView.playPop();
                orchardView.playBreezeBurst();
                showGardenGrowthDialog(activity, state, System.currentTimeMillis(), orchardView);
            });
            topRow.addView(emblemView, dp(activity, 62), dp(activity, 62));
            panel.addView(topRow, -1, -2);
            gap(panel, 14);

            // Button pair matching Home's 存入 10 分 / 提取 10 分 colors & dimensions
            int theme = colorTheme();
            int rightInk = switch (theme) {
                case FocusState.PALETTE_SAGE -> 0xff4e754d;
                case FocusState.PALETTE_SAKURA -> 0xffa64d69;
                case FocusState.PALETTE_INDULGENT -> 0xffad530b;
                case FocusState.PALETTE_LAY_FLAT -> 0xff5b3fd6;
                case FocusState.PALETTE_JOURNAL -> 0xff9b5d2e;
                case FocusState.PALETTE_AURORA -> 0xff0e8a8c;
                case FocusState.PALETTE_STUDY -> 0xffb47824;
                default -> BLUE;
            };
            RedeemUi.Pressable3DButton orchardBtn = new RedeemUi.Pressable3DButton(
                    activity, 38, 13, 13, 8, R.drawable.ic_nav_abstain);
            orchardBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "果园图鉴");
            orchardBtn.setEnabledColors(
                    switch (theme) {
                        case FocusState.PALETTE_SAGE -> 0xff94b48d;
                        case FocusState.PALETTE_SAKURA -> 0xffcb6f8a;
                        case FocusState.PALETTE_INDULGENT -> 0xffd16d16;
                        case FocusState.PALETTE_LAY_FLAT -> 0xff7659ea;
                        case FocusState.PALETTE_JOURNAL -> 0xffc17d47;
                        case FocusState.PALETTE_AURORA -> 0xff1ea1a4;
                        case FocusState.PALETTE_STUDY -> 0xffc9892e;
                        default -> 0xff397ce8;
                    },
                    switch (theme) {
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
            orchardBtn.setActionListener(() -> {
                tapHaptic(orchardBtn);
                emblemView.playPop();
                orchardView.playBreezeBurst();
                showGardenGrowthDialog(activity, state, System.currentTimeMillis(), orchardView);
            });

            RedeemUi.Pressable3DButton diaryBtn = new RedeemUi.Pressable3DButton(
                    activity, 38, 13, 13, 8, R.drawable.ic_edit);
            diaryBtn.applyState(RedeemUi.Pressable3DButton.Mode.BLUE_ENABLED, "写日记");
            diaryBtn.setEnabledColors(ON_ACCENT,
                    switch (theme) {
                        case FocusState.PALETTE_SAGE -> 0xffc2d6b6;
                        case FocusState.PALETTE_SAKURA -> 0xffe8b7c6;
                        case FocusState.PALETTE_INDULGENT -> 0xfff0c8a0;
                        case FocusState.PALETTE_LAY_FLAT -> 0xffb6a7f2;
                        case FocusState.PALETTE_JOURNAL -> 0xffe3ceb5;
                        case FocusState.PALETTE_AURORA -> 0xffb4e0e2;
                        case FocusState.PALETTE_STUDY -> 0xffe6d2b0;
                        default -> 0xff9cb9eb;
                    },
                    rightInk);
            diaryBtn.setActionListener(() -> {
                tapHaptic(diaryBtn);
                pickAbstinenceAndRun(activity, state, "选择要写日记的目标", onCreateNew,
                        picked -> showDiarySheet(activity, state, picked, onChanged));
            });

            LinearLayout actionRow = row(activity);
            weight(actionRow, orchardBtn);
            space(actionRow, 10);
            weight(actionRow, diaryBtn);
            panel.addView(actionRow, -1, -2);

            addView(panel, -1, -2);
            update(System.currentTimeMillis());
        }

        void update(long now) {
            setTextIfChanged(successCountTv, String.valueOf(state.totalAbstinenceSuccessCount()));
            orchardView.setGardener(state.orchardGardener, false);
            orchardView.setOrchard(buildOrchardSnapshot(state, now), state.harvestedTrees);
        }
    }

    static final class ActiveAbstinenceCard extends LinearLayout {
        private final MainActivity activity;
        private final FocusState state;
        private final FocusState.Abstinence item;
        private final Runnable onChanged;
        private final AbstinenceTreeView treeView;
        private final TextView metaTv;
        private final GardenProgressBar progressBar;
        private final TextView primaryNumTv;
        private final TextView primaryUnitTv;
        private final TextView subTimeTv;
        private final TextView claimChip;
        private AbstinenceTreeView.FruitState currentFruitState = AbstinenceTreeView.FruitState.GROWING;
        private Boolean lastRipeSurface;

        ActiveAbstinenceCard(MainActivity activity, FocusState state, FocusState.Abstinence item,
                             Consumer<FocusState.Abstinence> onOpenDetail, Runnable onChanged) {
            super(activity);
            this.activity = activity;
            this.state = state;
            this.item = item;
            this.onChanged = onChanged;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setBackground(nookCard(activity, 18, true));
            setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 14), dp(activity, 12));
            elevate(this, 1.5f);
            setFocusable(true);
            setOnClickListener(v -> {
                tapHaptic(v);
                onOpenDetail.accept(item);
            });

            // Left: compact tree specimen badge (tap-to-harvest when ripe)
            treeView = new AbstinenceTreeView(activity, false, true);
            treeView.setScenicStyle(AbstinenceTreeView.ScenicStyle.SPECIMEN_BADGE);
            treeView.setHarvestHandler(v -> triggerHarvest(activity, state, item, v, onChanged));
            addView(treeView, dp(activity, 58), dp(activity, 60));
            space(this, 12);

            // Middle: title + concise subtitle + sleek 4dp progress bar
            LinearLayout midCol = column(activity);
            TextView nameTv = text(activity, item.name, 15.5f, INK, true);
            nameTv.setSingleLine(true);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            midCol.addView(nameTv, -1, -2);
            gap(midCol, 3);

            metaTv = text(activity, "", 11.5f, MUTED, false);
            metaTv.setSingleLine(true);
            metaTv.setEllipsize(TextUtils.TruncateAt.END);
            midCol.addView(metaTv, -1, -2);
            gap(midCol, 8);

            progressBar = new GardenProgressBar(activity);
            midCol.addView(progressBar, -1, dp(activity, 4));
            weight(this, midCol);
            space(this, 12);

            // Right: big tabular streak number + unit / compact solid action chip
            LinearLayout rightCol = column(activity);
            rightCol.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

            LinearLayout numRow = row(activity);
            numRow.setGravity(Gravity.BOTTOM | Gravity.END);
            primaryNumTv = number(activity, "0", 26, INK);
            primaryNumTv.setIncludeFontPadding(false);
            numRow.addView(primaryNumTv);
            space(numRow, 2);
            primaryUnitTv = text(activity, "秒", 12, INK_SUB, true);
            primaryUnitTv.setPadding(0, 0, 0, dp(activity, 3));
            numRow.addView(primaryUnitTv);
            rightCol.addView(numRow, -2, -2);
            gap(rightCol, 3);

            subTimeTv = text(activity, "", 11, MUTED, false);
            subTimeTv.setFontFeatureSettings("tnum");
            subTimeTv.setSingleLine(true);
            rightCol.addView(subTimeTv, -2, -2);

            claimChip = text(activity, "种下一棵", 10.5f, BLUE, true);
            claimChip.setSingleLine(true);
            claimChip.setBackground(touch(activity, BLUE_SOFT, 8));
            claimChip.setPadding(dp(activity, 9), dp(activity, 3), dp(activity, 9), dp(activity, 3));
            claimChip.setVisibility(GONE);
            claimChip.setOnClickListener(v -> {
                if (currentFruitState == AbstinenceTreeView.FruitState.HARVESTED) {
                    tapHaptic(v);
                    showPlantNextStageSheet(activity, state, item, onChanged);
                } else {
                    triggerHarvest(activity, state, item, treeView, onChanged);
                }
            });
            rightCol.addView(claimChip, -2, -2);
            addView(rightCol, -2, -2);

            update(System.currentTimeMillis());
        }

        void update(long now) {
            long elapsed = state.abstinenceElapsedMs(item, now);
            long totalSec = Math.max(0L, elapsed / 1000L);
            if (totalSec >= 86_400L) {
                long d = totalSec / 86_400L;
                long h = (totalSec % 86_400L) / 3_600L;
                setTextIfChanged(primaryNumTv, String.valueOf(d));
                setTextIfChanged(primaryUnitTv, "天");
                setTextIfChanged(subTimeTv, h + " 小时");
            } else if (totalSec >= 3_600L) {
                long h = totalSec / 3_600L;
                long m = (totalSec % 3_600L) / 60L;
                setTextIfChanged(primaryNumTv, String.valueOf(h));
                setTextIfChanged(primaryUnitTv, "小时");
                setTextIfChanged(subTimeTv, m + " 分钟");
            } else if (totalSec >= 60L) {
                long m = totalSec / 60L;
                long s = totalSec % 60L;
                setTextIfChanged(primaryNumTv, String.valueOf(m));
                setTextIfChanged(primaryUnitTv, "分");
                setTextIfChanged(subTimeTv, s + " 秒");
            } else {
                setTextIfChanged(primaryNumTv, String.valueOf(totalSec));
                setTextIfChanged(primaryUnitTv, "秒");
                setTextIfChanged(subTimeTv, "刚开始");
            }

            float stageProgress = state.abstinenceStageProgress(item, now);
            AbstinenceTreeView.FruitState fState = fruitStateFor(state, item, now);
            currentFruitState = fState;
            treeView.setTree(item.resolvedTreeSpecies(), stageProgress, fState);
            progressBar.setProgress(stageProgress);

            boolean ripeVisual = fState == AbstinenceTreeView.FruitState.RIPE && !state.isLayFlat();
            if (lastRipeSurface == null || lastRipeSurface != ripeVisual) {
                lastRipeSurface = ripeVisual;
                setBackground(ripeVisual ? nookRipeCard(activity, 18) : nookCard(activity, 18, true));
                setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 14), dp(activity, 12));
                progressBar.setPalette(ripeVisual ? AMBER : BLUE, ripeVisual ? AMBER : BLUE);
            }

            String spName = TreeCatalog.of(item.resolvedTreeSpecies()).name();
            long guardRem = state.abstinenceGuardRemainingMs(item, now);
            if (ripeVisual) {
                setTextIfChanged(metaTv, "果实已成熟 · 点击采摘");
                metaTv.setTextColor(AMBER);
                claimChip.setText("采摘");
                claimChip.setTextColor(ON_ACCENT);
                claimChip.setBackground(touch(activity, AMBER, 8));
                claimChip.setVisibility(VISIBLE);
                subTimeTv.setVisibility(GONE);
            } else if (fState == AbstinenceTreeView.FruitState.HARVESTED) {
                setTextIfChanged(metaTv, spName + " · 本阶已丰收");
                metaTv.setTextColor(MUTED);
                claimChip.setText("种下一棵");
                claimChip.setTextColor(BLUE);
                claimChip.setBackground(touch(activity, BLUE_SOFT, 8));
                claimChip.setVisibility(VISIBLE);
                subTimeTv.setVisibility(GONE);
            } else if (guardRem > 0L) {
                setTextIfChanged(metaTv, "护盾剩 " + formatSummaryDuration(guardRem) + " · 奖励 " + item.rewardLabel());
                metaTv.setTextColor(AMBER);
                claimChip.setVisibility(GONE);
                subTimeTv.setVisibility(VISIBLE);
            } else {
                setTextIfChanged(metaTv, spName + " · 奖励 " + item.rewardLabel());
                metaTv.setTextColor(MUTED);
                claimChip.setVisibility(GONE);
                subTimeTv.setVisibility(VISIBLE);
            }
        }
    }

    static final class GardenPlantView extends View {
        private final boolean onHero;
        private int stage;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF oval = new RectF();
        private Shader potShader;
        private float cachedW;
        private float cachedH;

        GardenPlantView(Context context, boolean onHero, int stage) {
            super(context);
            this.onHero = onHero;
            this.stage = Math.max(0, Math.min(4, stage));
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setStage(int nextStage) {
            int clamped = Math.max(0, Math.min(4, nextStage));
            if (clamped != stage) {
                stage = clamped;
                invalidate();
            }
        }

        void playTapBounce() {
            if (RedeemUi.reducedMotion(getContext())) return;
            animate().cancel();
            setScaleX(1f);
            setScaleY(1f);
            animate().scaleX(1.09f).scaleY(1.09f).setDuration(130)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(220)
                            .setInterpolator(new OvershootInterpolator(2.0f)).start())
                    .start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float s = Math.min(w / 96f, h / 104f);
            float cx = w * 0.5f;

            // Soft circular halo behind bonsai/pot
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            if (onHero) {
                paint.setColor(0x20ffffff);
                canvas.drawCircle(cx, h * 0.49f, Math.min(w, h) * 0.46f, paint);
                paint.setColor(0x16ffffff);
                canvas.drawCircle(cx, h * 0.49f, Math.min(w, h) * 0.34f, paint);
            } else {
                paint.setColor(BLUE_SOFT);
                canvas.drawCircle(cx, h * 0.49f, Math.min(w, h) * 0.44f, paint);
            }

            float potTop = h * 0.67f;
            float potBot = h * 0.89f;
            float potTopHw = w * 0.24f;
            float potBotHw = w * 0.165f;

            // Soft ground shadow
            paint.setColor(isDark() ? 0x2e000000 : 0x22000000);
            oval.set(cx - potBotHw * 1.18f, potBot - 3.5f * s, cx + potBotHw * 1.18f, potBot + 4.5f * s);
            canvas.drawOval(oval, paint);

            // Soil & moss pebbles
            float soilY = potTop - 1f * s;
            paint.setColor(0xff614338);
            oval.set(cx - potTopHw * 0.88f, soilY - 4.5f * s, cx + potTopHw * 0.88f, soilY + 4.5f * s);
            canvas.drawOval(oval, paint);
            paint.setColor(0xff81c784);
            canvas.drawCircle(cx - potTopHw * 0.44f, soilY - 0.5f * s, 2.6f * s, paint);
            paint.setColor(0xffa7d99c);
            canvas.drawCircle(cx + potTopHw * 0.38f, soilY, 2.1f * s, paint);

            // Growth stages (0=种子, 1=嫩芽, 2=幼苗, 3=绿植, 4=开花)
            switch (stage) {
                case 0 -> drawSeedStage(canvas, cx, soilY, s);
                case 1 -> drawSproutStage(canvas, cx, soilY, s);
                case 2 -> drawSeedlingStage(canvas, cx, soilY, s);
                case 3 -> drawPlantStage(canvas, cx, soilY, s, false);
                default -> drawPlantStage(canvas, cx, soilY, s, true);
            }

            // Light-skeuomorphic terracotta pot (3-stop gradient + rim highlight)
            if (potShader == null || cachedW != w || cachedH != h) {
                cachedW = w;
                cachedH = h;
                potShader = new LinearGradient(cx - potTopHw, potTop, cx + potTopHw, potTop,
                        new int[]{0xfff5e2ce, 0xffe2b68f, 0xffc99268},
                        new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            }
            path.reset();
            path.moveTo(cx - potTopHw, potTop);
            path.lineTo(cx + potTopHw, potTop);
            path.lineTo(cx + potBotHw + 2f * s, potBot - 5f * s);
            path.quadTo(cx + potBotHw, potBot, cx + potBotHw - 5f * s, potBot);
            path.lineTo(cx - potBotHw + 5f * s, potBot);
            path.quadTo(cx - potBotHw, potBot, cx - potBotHw - 2f * s, potBot - 5f * s);
            path.close();

            paint.setShader(potShader);
            canvas.drawPath(path, paint);
            paint.setShader(null);

            strokePaint.setColor(0xffb57f57);
            strokePaint.setStrokeWidth(Math.max(1.2f, 1.35f * s));
            canvas.drawPath(path, strokePaint);

            // Subtle under-rim shadow
            paint.setColor(0x1f5c3517);
            oval.set(cx - potTopHw + 1.5f * s, potTop + 4f * s, cx + potTopHw - 1.5f * s, potTop + 8f * s);
            canvas.drawRect(oval, paint);

            // Pot rim
            oval.set(cx - potTopHw - 3f * s, potTop - 2.5f * s, cx + potTopHw + 3f * s, potTop + 5.5f * s);
            paint.setColor(0xfffaede0);
            canvas.drawRoundRect(oval, 3.8f * s, 3.8f * s, paint);
            canvas.drawRoundRect(oval, 3.8f * s, 3.8f * s, strokePaint);

            strokePaint.setColor(0x70ffffff);
            strokePaint.setStrokeWidth(Math.max(1f, 1.1f * s));
            canvas.drawLine(cx - potTopHw + 2f * s, potTop - 0.8f * s, cx + potTopHw - 2f * s, potTop - 0.8f * s, strokePaint);
        }

        private void drawSeedStage(Canvas canvas, float cx, float soilY, float s) {
            paint.setStyle(Paint.Style.FILL);
            // Plump glossy seed nestled in soil
            canvas.save();
            canvas.rotate(-10f, cx, soilY - 4f * s);
            paint.setColor(0xffc99254);
            oval.set(cx - 8f * s, soilY - 12f * s, cx + 8f * s, soilY + 1.5f * s);
            canvas.drawOval(oval, paint);
            paint.setColor(0xffdfb377);
            oval.set(cx - 6f * s, soilY - 10.5f * s, cx + 4.5f * s, soilY - 1.5f * s);
            canvas.drawOval(oval, paint);
            paint.setColor(0x99fffbeb);
            oval.set(cx - 3.5f * s, soilY - 9f * s, cx + 0.5f * s, soilY - 5.5f * s);
            canvas.drawOval(oval, paint);
            canvas.restore();

            // Tiny hopeful sprout peek
            strokePaint.setColor(0xffa7e896);
            strokePaint.setStrokeWidth(Math.max(1.5f, 2.0f * s));
            path.reset();
            path.moveTo(cx + 0.5f * s, soilY - 11f * s);
            path.quadTo(cx + 3f * s, soilY - 17f * s, cx + 7f * s, soilY - 18.5f * s);
            canvas.drawPath(path, strokePaint);

            // Morning dewdrops
            paint.setColor(0xaa7dd3fc);
            canvas.drawCircle(cx - 12f * s, soilY - 22f * s, 2.3f * s, paint);
            paint.setColor(0x88bae6fd);
            canvas.drawCircle(cx + 14f * s, soilY - 26f * s, 1.8f * s, paint);
            paint.setColor(0xd8ffffff);
            canvas.drawCircle(cx - 12.6f * s, soilY - 22.6f * s, 0.8f * s, paint);
        }

        private void drawSproutStage(Canvas canvas, float cx, float soilY, float s) {
            float topY = soilY - 22f * s;
            strokePaint.setColor(0xff55b669);
            strokePaint.setStrokeWidth(Math.max(2f, 2.8f * s));
            path.reset();
            path.moveTo(cx, soilY);
            path.quadTo(cx - 2.5f * s, (soilY + topY) * 0.5f, cx, topY);
            canvas.drawPath(path, strokePaint);

            drawTeardropLeaf(canvas, cx - 1f * s, topY + 2f * s, 15.5f * s, 8.2f * s, -36f, 0xff7ed684);
            drawTeardropLeaf(canvas, cx + 1f * s, topY + 2.5f * s, 14f * s, 7.5f * s, 34f, 0xffa8e69a);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xd0e0f2fe);
            canvas.drawCircle(cx - 7.5f * s, topY - 4.5f * s, 1.8f * s, paint);
        }

        private void drawSeedlingStage(Canvas canvas, float cx, float soilY, float s) {
            float topY = soilY - 34f * s;
            float tipX = cx + 1.5f * s;
            strokePaint.setColor(0xff479f5a);
            strokePaint.setStrokeWidth(Math.max(2.2f, 3.2f * s));
            path.reset();
            path.moveTo(cx, soilY);
            path.cubicTo(cx - 4f * s, soilY - 12f * s, cx + 4f * s, soilY - 23f * s, tipX, topY);
            canvas.drawPath(path, strokePaint);

            drawTeardropLeaf(canvas, cx - 0.5f * s, soilY - 14f * s, 17f * s, 8.8f * s, -42f, 0xff4eb267);
            drawTeardropLeaf(canvas, cx + 0.5f * s, soilY - 17f * s, 16f * s, 8.2f * s, 40f, 0xff68c978);
            drawTeardropLeaf(canvas, tipX - 0.5f * s, topY + 5f * s, 14.5f * s, 7.6f * s, -28f, 0xff7ed985);
            drawTeardropLeaf(canvas, tipX + 0.5f * s, topY + 5.5f * s, 14f * s, 7.4f * s, 30f, 0xffa5e6a1);

            // Tender center bud
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffd9f99d);
            oval.set(tipX - 2.6f * s, topY - 5.5f * s, tipX + 2.6f * s, topY + 1f * s);
            canvas.drawOval(oval, paint);
        }

        private void drawPlantStage(Canvas canvas, float cx, float soilY, float s, boolean bloom) {
            float trunkH = (bloom ? 40f : 38f) * s;
            float topX = cx + 1.5f * s;
            float topY = soilY - trunkH;

            // Warm woody trunk + branches
            strokePaint.setColor(0xff6d4c41);
            strokePaint.setStrokeWidth(Math.max(2.6f, 4.4f * s));
            path.reset();
            path.moveTo(cx, soilY);
            path.cubicTo(cx - 5f * s, soilY - trunkH * 0.38f, cx + 5f * s, soilY - trunkH * 0.72f, topX, topY + 6f * s);
            canvas.drawPath(path, strokePaint);

            strokePaint.setStrokeWidth(Math.max(1.6f, 2.4f * s));
            float lx = cx - 15f * s;
            float ly = soilY - trunkH * 0.60f;
            canvas.drawLine(cx - 1.5f * s, soilY - trunkH * 0.48f, lx, ly, strokePaint);

            float rx = cx + 15f * s;
            float ry = soilY - trunkH * 0.68f;
            canvas.drawLine(cx + 1.5f * s, soilY - trunkH * 0.56f, rx, ry, strokePaint);

            // Layered sculpted canopy clusters
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff3d9b58);
            oval.set(lx - 14f * s, ly - 10f * s, lx + 14f * s, ly + 9f * s);
            canvas.drawOval(oval, paint);

            paint.setColor(0xff52b76a);
            oval.set(rx - 13.5f * s, ry - 9.5f * s, rx + 13.5f * s, ry + 9f * s);
            canvas.drawOval(oval, paint);

            paint.setColor(0xff68c978);
            oval.set(topX - 18f * s, topY - 10f * s, topX + 18f * s, topY + 12f * s);
            canvas.drawOval(oval, paint);

            paint.setColor(0xffa5e6a1);
            oval.set(topX - 12f * s, topY - 12f * s, topX + 11f * s, topY + 3f * s);
            canvas.drawOval(oval, paint);

            paint.setColor(0x44ffffff);
            oval.set(topX - 7f * s, topY - 9.5f * s, topX + 3f * s, topY - 4f * s);
            canvas.drawOval(oval, paint);

            if (bloom) {
                drawBlossom(canvas, topX - 10f * s, topY - 4f * s, 4.4f * s, 0xfffffaf4);
                drawBlossom(canvas, topX + 9.5f * s, topY - 2f * s, 4.1f * s, 0xffffdbe9);
                drawBlossom(canvas, topX, topY - 10.5f * s, 4.2f * s, 0xfffffaf4);
                drawBlossom(canvas, lx - 3f * s, ly - 3f * s, 3.8f * s, 0xffffdbe9);
                drawBlossom(canvas, rx + 3f * s, ry - 2f * s, 3.7f * s, 0xfffffaf4);

                paint.setColor(0xd8fffbeb);
                drawSparkle(canvas, cx - 22f * s, topY - 11f * s, 3.2f * s);
                drawSparkle(canvas, cx + 23f * s, topY - 6f * s, 2.6f * s);
            }
        }

        private void drawTeardropLeaf(Canvas canvas, float ax, float ay, float len, float wid, float deg, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.save();
            canvas.translate(ax, ay);
            canvas.rotate(deg);
            float dir = deg < 0 ? -1f : 1f;
            path.reset();
            path.moveTo(0f, 0f);
            path.quadTo(dir * len * 0.55f, -wid * 0.78f, dir * len, -wid * 0.15f);
            path.quadTo(dir * len * 0.55f, wid * 0.72f, 0f, 0f);
            path.close();
            canvas.drawPath(path, paint);

            strokePaint.setColor(0x55ffffff);
            strokePaint.setStrokeWidth(Math.max(0.8f, wid * 0.12f));
            canvas.drawLine(dir * len * 0.14f, -wid * 0.04f, dir * len * 0.68f, -wid * 0.11f, strokePaint);
            canvas.restore();
        }

        private void drawBlossom(Canvas canvas, float bx, float by, float r, int petalColor) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(petalColor);
            for (int i = 0; i < 5; i++) {
                double a = Math.toRadians(i * 72.0 - 90.0);
                float px = bx + (float) Math.cos(a) * r * 0.72f;
                float py = by + (float) Math.sin(a) * r * 0.72f;
                canvas.drawCircle(px, py, r * 0.52f, paint);
            }
            paint.setColor(0xfff5b942);
            canvas.drawCircle(bx, by, r * 0.42f, paint);
        }

        private void drawSparkle(Canvas canvas, float sx, float sy, float r) {
            path.reset();
            path.moveTo(sx, sy - r);
            path.quadTo(sx, sy, sx + r, sy);
            path.quadTo(sx, sy, sx, sy + r);
            path.quadTo(sx, sy, sx - r, sy);
            path.quadTo(sx, sy, sx, sy - r);
            path.close();
            canvas.drawPath(path, paint);
        }
    }

    static final class EmptySeedIllustrationView extends View {
        EmptySeedIllustrationView(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            JournalOrchardArt.drawEmptyPotIllustration(canvas, getWidth(), getHeight(), isDark());
        }
    }

    private static final class GoalRing extends View {
        private float progress;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();

        GoalRing(Context context) {
            super(context);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        void update(float value) {
            if (progress != value) {
                progress = value;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = Math.min(getWidth(), getHeight());
            float stroke = size * .055f;
            float pad = stroke * .5f + 1;
            arc.set(pad, pad, getWidth() - pad, getHeight() - pad);
            paint.setStrokeWidth(stroke);
            paint.setColor(isDark() ? LINE : switch (colorTheme()) {
                case FocusState.PALETTE_SAGE -> 0xffdfebcb;
                case FocusState.PALETTE_SAKURA -> 0xfff8dce6;
                case FocusState.PALETTE_INDULGENT -> 0xfffce9d4;
                case FocusState.PALETTE_LAY_FLAT -> 0xffeae4ff;
                default -> 0xffe4ebf7;
            });
            canvas.drawOval(arc, paint);
            if (progress > 0f) {
                paint.setColor(BLUE);
                canvas.drawArc(arc, -90f, 360f * progress, false, paint);
            }
        }
    }

    static final class AbstinenceTrendChartView extends View {
        private final List<FocusState.AbstinenceRun> recentRuns = new ArrayList<>();
        private final long currentElapsedMs;
        private final long targetMs;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint refPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        AbstinenceTrendChartView(Context context, List<FocusState.AbstinenceRun> runs,
                                 long currentElapsedMs, long targetMs) {
            super(context);
            if (runs != null) {
                int start = Math.max(0, runs.size() - 6);
                for (int i = start; i < runs.size(); i++) {
                    recentRuns.add(runs.get(i));
                }
            }
            this.currentElapsedMs = Math.max(0L, currentElapsedMs);
            this.targetMs = Math.max(FocusState.MINUTE, targetMs);

            refPaint.setStyle(Paint.Style.STROKE);
            refPaint.setStrokeWidth(dpF(context, 1.2f));
            refPaint.setColor(isDark() ? 0x6664b5f6 : 0x661a6bff);
            refPaint.setPathEffect(new DashPathEffect(new float[]{dpF(context, 5), dpF(context, 4)}, 0f));

            textPaint.setTextSize(dpF(context, 10));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(MUTED);

            labelPaint.setTextSize(dpF(context, 11));
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setColor(INK_SUB);
        }

        private static float dpF(Context c, float dpVal) {
            return dpVal * c.getResources().getDisplayMetrics().density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            int count = recentRuns.size() + 1;
            long maxMs = Math.max(targetMs, currentElapsedMs);
            for (FocusState.AbstinenceRun r : recentRuns) {
                maxMs = Math.max(maxMs, r.durationMs());
            }
            if (maxMs <= 0L) maxMs = 3600_000L;

            float topPad = dpF(getContext(), 20);
            float bottomPad = dpF(getContext(), 24);
            float chartH = Math.max(20f, h - topPad - bottomPad);
            float baselineY = topPad + chartH;

            // Target dashed line
            float targetY = baselineY - chartH * Math.min(1f, (float) targetMs / maxMs);
            canvas.drawLine(0f, targetY, w, targetY, refPaint);

            float colSlot = w / Math.max(count, 4);
            float barW = Math.min(colSlot * 0.46f, dpF(getContext(), 28));
            float startX = (w - colSlot * count) * 0.5f;

            for (int i = 0; i < count; i++) {
                boolean isCurrent = (i == count - 1);
                long dur = isCurrent ? currentElapsedMs : recentRuns.get(i).durationMs();
                boolean relapsed = !isCurrent && recentRuns.get(i).relapsed();

                float ratio = Math.min(1f, (float) dur / maxMs);
                float barH = Math.max(dpF(getContext(), 6), chartH * ratio);
                float cx = startX + colSlot * (i + 0.5f);
                float left = cx - barW * 0.5f;
                float top = baselineY - barH;

                if (isCurrent) {
                    barPaint.setShader(new LinearGradient(left, top, left, baselineY,
                            BLUE, CYAN, Shader.TileMode.CLAMP));
                } else {
                    barPaint.setShader(null);
                    barPaint.setColor(relapsed ? AMBER : GREEN);
                }

                rect.set(left, top, left + barW, baselineY);
                float rad = Math.min(barW * 0.35f, dpF(getContext(), 8));
                canvas.drawRoundRect(rect, rad, rad, barPaint);

                canvas.drawText(formatSummaryDuration(dur), cx, top - dpF(getContext(), 5), textPaint);
                labelPaint.setColor(isCurrent ? BLUE : MUTED);
                labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, isCurrent ? Typeface.BOLD : Typeface.NORMAL));
                canvas.drawText(isCurrent ? AppLanguage.t("当前") : "R" + (i + 1), cx, baselineY + dpF(getContext(), 15), labelPaint);
            }
        }
    }

    static final class CalendarDayView extends View {
        private final int dayNum;
        private final boolean relapsed;
        private final boolean hasDiary;
        private final boolean cleanDay;
        private final boolean selected;
        private final boolean future;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        CalendarDayView(Context context, int dayNum, boolean relapsed, boolean hasDiary,
                        boolean cleanDay, boolean selected, boolean future) {
            super(context);
            this.dayNum = dayNum;
            this.relapsed = relapsed;
            this.hasDiary = hasDiary;
            this.cleanDay = cleanDay;
            this.selected = selected;
            this.future = future;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float pad = Math.min(w, h) * 0.08f;
            float side = Math.min(w, h) - pad * 2f;
            float left = (w - side) * 0.5f;
            float top = (h - side) * 0.5f;
            float rad = side * 0.28f;
            rect.set(left, top, left + side, top + side);

            fillPaint.setStyle(Paint.Style.FILL);
            if (selected) {
                fillPaint.setColor(BLUE);
                canvas.drawRoundRect(rect, rad, rad, fillPaint);
            } else if (relapsed) {
                fillPaint.setColor(RED_SOFT);
                canvas.drawRoundRect(rect, rad, rad, fillPaint);
            } else if (cleanDay) {
                fillPaint.setColor(BLUE_SOFT);
                canvas.drawRoundRect(rect, rad, rad, fillPaint);
            }

            if (relapsed && !selected) {
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth(Math.max(1.5f, side * 0.045f));
                strokePaint.setColor(RED);
                canvas.drawRoundRect(rect, rad, rad, strokePaint);
            }

            textPaint.setTextSize(side * 0.40f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT,
                    (selected || relapsed || cleanDay) ? Typeface.BOLD : Typeface.NORMAL));
            int futureColor = isDark() ? MUTED : switch (colorTheme()) {
                case FocusState.PALETTE_SAGE -> 0xffa7b5a5;
                case FocusState.PALETTE_SAKURA -> 0xffbca5ae;
                case FocusState.PALETTE_INDULGENT -> 0xffbda896;
                case FocusState.PALETTE_LAY_FLAT -> 0xffaba3c4;
                default -> 0xffaeb9c7;
            };
            textPaint.setColor(selected ? ON_ACCENT : future ? futureColor
                    : relapsed ? RED : cleanDay ? BLUE : INK);
            float textY = h * 0.5f + textPaint.getTextSize() * 0.34f;
            canvas.drawText(String.valueOf(dayNum), w * 0.5f, textY, textPaint);

            // Corner red relapse badge instead of big cross over day number
            if (relapsed) {
                float br = side * 0.19f;
                float bx = left + side - br * 0.55f;
                float by = top + br * 0.55f;
                badgePaint.setColor(RED);
                canvas.drawCircle(bx, by, br, badgePaint);

                float arm = br * 0.46f;
                crossPaint.setStyle(Paint.Style.STROKE);
                crossPaint.setStrokeCap(Paint.Cap.ROUND);
                crossPaint.setStrokeWidth(Math.max(1.4f, side * 0.042f));
                crossPaint.setColor(ON_ACCENT);
                canvas.drawLine(bx - arm, by - arm, bx + arm, by + arm, crossPaint);
                canvas.drawLine(bx + arm, by - arm, bx - arm, by + arm, crossPaint);
            }

            if (selected || hasDiary) {
                fillPaint.setColor(selected ? ON_ACCENT : relapsed ? RED : CYAN);
                canvas.drawCircle(w * 0.5f, top + side - side * 0.13f, Math.max(2f, side * 0.065f), fillPaint);
            }
        }
    }

    private static final class HarvestCelebrationCanvasView extends View {
        private final int accentColor;
        private float progress;
        private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path rayPath = new Path();
        private final Path starPath = new Path();

        private final float[] angles = new float[28];
        private final float[] dists = new float[28];
        private final float[] sizes = new float[28];
        private final int[] colors = new int[28];

        HarvestCelebrationCanvasView(Context context, int accentColor) {
            super(context);
            this.accentColor = accentColor;
            Random rnd = new Random(20261206L);
            int[] palette = {
                    0xffffe38f,
                    0xfff4c24d,
                    0xfffff6d6,
                    (0xff000000 | (accentColor & 0x00ffffff)),
                    0xff8ae08a
            };
            for (int i = 0; i < angles.length; i++) {
                angles[i] = (float) ((Math.PI * 2.0 * i) / angles.length + (rnd.nextFloat() - 0.5f) * 0.24f);
                dists[i] = dp(context, 62 + rnd.nextInt(80));
                sizes[i] = dp(context, 3 + rnd.nextInt(5));
                colors[i] = palette[i % palette.length];
            }
        }

        void setProgress(float p) {
            progress = Math.max(0f, Math.min(1f, p));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;

            if (progress < 0.34f) {
                float k = progress / 0.34f;
                float glowR = dp(getContext(), 34 + 34 * k);
                int cMid = (Math.round(0x68 * k) << 24) | 0xffe478;
                haloPaint.setShader(new RadialGradient(cx, cy, glowR,
                        new int[]{cMid, 0x00ffe478}, null, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, glowR, haloPaint);
                return;
            }

            float t = Math.min(1f, (progress - 0.20f) / 0.80f);
            float haloR = dp(getContext(), 72 + 64 * Math.min(1f, t * 1.35f));
            int accentGlow = (0x36 << 24) | (accentColor & 0x00ffffff);
            haloPaint.setShader(new RadialGradient(cx, cy, haloR,
                    new int[]{0x78f4c450, accentGlow, 0x00f4c450},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, haloR, haloPaint);

            // Subtle golden sunburst wedges behind the card
            float rayFade = t < 0.75f ? 1f : Math.max(0f, (1f - t) / 0.25f);
            float rayOuter = dp(getContext(), 116);
            float rayInner = dp(getContext(), 22);
            rayPaint.setShader(new RadialGradient(cx, cy, rayOuter,
                    new int[]{(Math.round(0x46 * rayFade) << 24) | 0xffe588, 0x00ffe588},
                    null, Shader.TileMode.CLAMP));
            float rotOffset = t * 0.32f;
            for (int r = 0; r < 12; r++) {
                float a0 = rotOffset + (float) (r * Math.PI * 2.0 / 12.0);
                float a1 = a0 + 0.14f;
                rayPath.reset();
                rayPath.moveTo(cx + (float) Math.cos(a0) * rayInner, cy + (float) Math.sin(a0) * rayInner);
                rayPath.lineTo(cx + (float) Math.cos(a0 - 0.04f) * rayOuter, cy + (float) Math.sin(a0 - 0.04f) * rayOuter);
                rayPath.lineTo(cx + (float) Math.cos(a1 + 0.04f) * rayOuter, cy + (float) Math.sin(a1 + 0.04f) * rayOuter);
                rayPath.lineTo(cx + (float) Math.cos(a1) * rayInner, cy + (float) Math.sin(a1) * rayInner);
                rayPath.close();
                canvas.drawPath(rayPath, rayPaint);
            }

            float move = (float) (1.0 - Math.pow(1.0 - t, 2.2));
            float alpha = t < 0.74f ? 1f : Math.max(0f, (1f - t) / 0.26f);
            for (int i = 0; i < angles.length; i++) {
                float px = cx + (float) Math.cos(angles[i]) * dists[i] * move;
                float py = cy + (float) Math.sin(angles[i]) * dists[i] * move;
                int c = colors[i];
                int a = Math.round(((c >>> 24) & 0xff) * alpha);
                sparkPaint.setColor((a << 24) | (c & 0x00ffffff));
                float sz = sizes[i] * (0.6f + 0.4f * (1f - t * 0.5f));
                if (i % 3 == 0) {
                    buildFourPointStar(starPath, px, py, sz * 1.35f);
                    canvas.drawPath(starPath, sparkPaint);
                } else {
                    canvas.drawCircle(px, py, sz * 0.52f, sparkPaint);
                }
            }
        }

        private static void buildFourPointStar(Path p, float cx, float cy, float r) {
            float inner = r * 0.34f;
            p.reset();
            p.moveTo(cx, cy - r);
            p.lineTo(cx + inner, cy - inner);
            p.lineTo(cx + r, cy);
            p.lineTo(cx + inner, cy + inner);
            p.lineTo(cx, cy + r);
            p.lineTo(cx - inner, cy + inner);
            p.lineTo(cx - r, cy);
            p.lineTo(cx - inner, cy - inner);
            p.close();
        }
    }

    private static final class HarvestTrophyCardView extends View {
        private final TreeCatalog.Species species;
        private boolean showBack;
        private float sheenProgress = -1f;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dashRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cardRect = new RectF();
        private final RectF innerRect = new RectF();
        private final RectF bannerRect = new RectF();
        private final Path clipPath = new Path();
        private final Path emblemPath = new Path();

        HarvestTrophyCardView(Context context, TreeCatalog.Species species) {
            super(context);
            this.species = species;
            rimPaint.setStyle(Paint.Style.STROKE);
            dashRimPaint.setStyle(Paint.Style.STROKE);
            dashRimPaint.setPathEffect(new DashPathEffect(new float[]{dp(context, 4), dp(context, 3)}, 0f));
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            subPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            subPaint.setLetterSpacing(0.14f);
        }

        void setShowBack(boolean showBack) {
            if (this.showBack != showBack) {
                this.showBack = showBack;
                invalidate();
            }
        }

        void setSheenProgress(float progress) {
            this.sheenProgress = progress;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            Context ctx = getContext();
            boolean dark = isDark();
            int ink = JournalOrchardArt.inkColor(dark);
            int paper = dark ? 0xFF212B27 : 0xFFFCF9F0;
            int softFill = dark ? 0xFF293731 : 0xFFEFF5E9;
            int frameColor = dark ? BORDER : ink;
            int dashColor = dark ? nookBlend(BORDER, MUTED, 0.45f) : JournalOrchardArt.softInkColor(false);
            float inset = dp(ctx, 2);
            float radius = dp(ctx, 18);
            float innerInset = dp(ctx, 8);
            float innerRadius = dp(ctx, 13);
            cardRect.set(inset, inset, w - inset, h - inset);
            innerRect.set(innerInset, innerInset, w - innerInset, h - innerInset);

            fillPaint.setColor(paper);
            canvas.drawRoundRect(cardRect, radius, radius, fillPaint);

            rimPaint.setStrokeWidth(dp(ctx, 1.5f));
            rimPaint.setColor(frameColor);
            canvas.drawRoundRect(cardRect, radius, radius, rimPaint);

            dashRimPaint.setStrokeWidth(dp(ctx, 1.0f));
            dashRimPaint.setColor(dashColor);
            canvas.drawRoundRect(innerRect, innerRadius, innerRadius, dashRimPaint);

            if (showBack) {
                float cx = cardRect.centerX();
                float cy = cardRect.centerY();
                float dw = dp(ctx, 22);
                float dh = dp(ctx, 28);
                emblemPath.reset();
                emblemPath.moveTo(cx, cy - dh);
                emblemPath.lineTo(cx + dw, cy);
                emblemPath.lineTo(cx, cy + dh);
                emblemPath.lineTo(cx - dw, cy);
                emblemPath.close();
                fillPaint.setColor(softFill);
                canvas.drawPath(emblemPath, fillPaint);
                rimPaint.setStrokeWidth(dp(ctx, 1.4f));
                rimPaint.setColor(frameColor);
                canvas.drawPath(emblemPath, rimPaint);

                subPaint.setColor(dark ? INK_SUB : ink);
                subPaint.setTextSize(dp(ctx, 9));
                canvas.drawText("ORCHARD", cx, cy + dp(ctx, 3.5f), subPaint);
                return;
            }

            // Soft circular stationery stamp backing behind tree
            float spotCx = cardRect.centerX();
            float spotCy = cardRect.top + cardRect.height() * 0.44f;
            float spotR = cardRect.width() * 0.36f;
            fillPaint.setColor(softFill);
            canvas.drawCircle(spotCx, spotCy, spotR, fillPaint);

            subPaint.setColor(dark ? MUTED : JournalOrchardArt.softInkColor(false));
            subPaint.setTextSize(dp(ctx, 9));
            canvas.drawText("HARVEST", cardRect.centerX(), cardRect.top + dp(ctx, 22), subPaint);

            float treeSz = Math.min(cardRect.width() * 0.72f, cardRect.height() * 0.52f);
            float tLeft = cardRect.centerX() - treeSz * 0.5f;
            float tTop = cardRect.top + dp(ctx, 25);
            JournalOrchardArt.drawTree(canvas, species, 3, tLeft, tTop, treeSz, dark);
            for (TreeCatalog.FruitAnchor a : species.anchors()) {
                JournalOrchardArt.drawFruit(canvas, species,
                        tLeft + a.xRatio() * treeSz, tTop + a.yRatio() * treeSz,
                        treeSz * a.scale(), a.rotDeg(), dark, false, 255);
            }

            // Flat-outline botanical stamp banner
            float banW = cardRect.width() - dp(ctx, 24);
            float banH = dp(ctx, 30);
            float banLeft = cardRect.centerX() - banW * 0.5f;
            float banTop = cardRect.bottom - dp(ctx, 15) - banH;
            bannerRect.set(banLeft, banTop, banLeft + banW, banTop + banH);
            badgePaint.setColor(nookBlend(paper, species.accentColor(), dark ? 0.25f : 0.20f));
            canvas.drawRoundRect(bannerRect, dp(ctx, 10), dp(ctx, 10), badgePaint);
            rimPaint.setStrokeWidth(dp(ctx, 1.2f));
            rimPaint.setColor(frameColor);
            canvas.drawRoundRect(bannerRect, dp(ctx, 10), dp(ctx, 10), rimPaint);

            JournalOrchardArt.drawFruit(canvas, species,
                    banLeft + dp(ctx, 18), bannerRect.centerY(), dp(ctx, 18),
                    0f, dark, false, 255);

            labelPaint.setColor(dark ? INK : ink);
            labelPaint.setTextSize(dp(ctx, 13.5f));
            canvas.drawText(species.fruitName(),
                    bannerRect.centerX() + dp(ctx, 8),
                    bannerRect.centerY() + dp(ctx, 4.8f),
                    labelPaint);

            if (sheenProgress >= 0f && sheenProgress <= 1f) {
                clipPath.reset();
                clipPath.addRoundRect(cardRect, radius, radius, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clipPath);
                float sweepW = w * 0.42f;
                float sx = -sweepW + (w + sweepW * 2.2f) * sheenProgress;
                sheenPaint.setShader(new LinearGradient(sx - sweepW, 0, sx + sweepW, h * 0.55f,
                        new int[]{0x00ffffff, 0x4affffff, 0x00ffffff},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRect(cardRect, sheenPaint);
                canvas.restore();
            }
        }
    }
}
