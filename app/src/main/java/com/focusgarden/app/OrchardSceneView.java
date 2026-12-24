package com.focusgarden.app;

import static com.focusgarden.app.GardenUi.dp;
import static com.focusgarden.app.GardenUi.isDark;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Japanese journal / flat ink-outline sketch orchard panorama view rendering live active
 * abstinence saplings/trees with gentle sway, twinkling night stars, and breeze leaf particles.
 */
final class OrchardSceneView extends View {
    record PlantedTree(String speciesId, float progress, AbstinenceTreeView.FruitState fruitState,
                       boolean harvestedPermanent) {}

    private record Slot(float xRatio, float groundYRatio, float heightScale) {}

    private static final class PlacedSlot {
        float xRatio;
        float groundYRatio;
        float heightScale;
        TreeCatalog.Species species;
        int stageIdx;
        boolean showFruits;
        boolean ripe;
        boolean guarded;
        float swayPhase;
    }

    private static final class AtmosphericMote {
        float xRatio;
        float yRatio;
        float speedX;
        float driftAmpY;
        float phase;
        float sizeDp;
    }

    private static final class BreezeLeaf {
        boolean active;
        float x;
        float y;
        float vx;
        float vy;
        float rot;
        float rotSpeed;
        float ageSec;
        float maxSec;
        float sizePx;
        int color;
    }

    private static final float ROOT_Y_RATIO = 0.89f;

    private static final Slot[] SLOTS_1 = {
            new Slot(0.50f, 0.88f, 0.65f)
    };

    private static final Slot[] SLOTS_2 = {
            new Slot(0.34f, 0.89f, 0.60f),
            new Slot(0.66f, 0.88f, 0.59f)
    };

    private static final Slot[] SLOTS_3 = {
            new Slot(0.50f, 0.72f, 0.45f),
            new Slot(0.33f, 0.89f, 0.58f),
            new Slot(0.67f, 0.89f, 0.58f)
    };

    private static final Slot[] SLOTS_4 = {
            new Slot(0.24f, 0.73f, 0.45f),
            new Slot(0.76f, 0.73f, 0.45f),
            new Slot(0.35f, 0.89f, 0.57f),
            new Slot(0.65f, 0.89f, 0.57f)
    };

    private static final Slot[] SLOTS_5 = {
            new Slot(0.20f, 0.73f, 0.44f),
            new Slot(0.50f, 0.71f, 0.45f),
            new Slot(0.80f, 0.73f, 0.44f),
            new Slot(0.35f, 0.89f, 0.56f),
            new Slot(0.65f, 0.89f, 0.56f)
    };

    private static final Comparator<PlacedSlot> BY_DEPTH =
            (a, b) -> Float.compare(a.groundYRatio, b.groundYRatio);

    private static final int MOTE_COUNT = 5;
    private static final int BREEZE_COUNT = 6;

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint motePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shadowRect = new RectF();

    private final List<PlacedSlot> placed = new ArrayList<>();
    private final List<OrchardDoro.TreeSpot> doroTreeSpots = new ArrayList<>();
    private final List<PlantedTree> lastActiveSnapshot = new ArrayList<>();
    private final AtmosphericMote[] motes = new AtmosphericMote[MOTE_COUNT];
    private final BreezeLeaf[] breezeLeaves = new BreezeLeaf[BREEZE_COUNT];
    private static OrchardDoro sharedGardener;
    private static float sharedSceneTimeSec;

    private boolean useSharedGardener;
    private OrchardDoro doro;

    private int lastTotalHarvested = -1;
    private Runnable onTap;
    private boolean downInside;
    private float downX;
    private float downY;
    private boolean touchOnDoro;
    private boolean draggingDoro;
    private final int touchSlop;

    private OrchardDoro guest;
    private float guestAge;
    private boolean met;
    private boolean duetUnlocked;
    private long nextSkyCheck;
    private int hour;
    private static long nextVisitMs;

    private void beginVisit(long now) {
        if (!useSharedGardener || RedeemUi.reducedMotion(getContext())) return;
        var state = FocusStore.get(getContext()).state;
        var prefs = getContext().getSharedPreferences("orchard_visits", Context.MODE_PRIVATE);
        long prior = prefs.getLong("last", now);
        duetUnlocked = state.bestDisciplinedStreak() >= 3;
        boolean finished = state.totalDisciplineSessions > prefs.getInt("sessions", 0);
        if (now < nextVisitMs && !finished) return;
        var today = java.time.LocalDate.now();
        boolean slept = state.earlySleepWakeDates.contains(today.toString())
                && !today.toString().equals(prefs.getString("morning", ""));
        var save = prefs.edit().putLong("last", now).putInt("sessions", state.totalDisciplineSessions);
        if (slept) save.putString("morning", today.toString());
        save.apply();
        nextVisitMs = now + 30000;
        if (finished) doro.triggerHappy();
        else if (now - prior > 6 * 3600000L && !slept) {
            doro.welcomeBack(doroTreeSpots);
            return;
        }
        if (slept || (finished && duetUnlocked)) {
            inviteFriend(slept);
            nextFriendlyVisit = sceneTimeSec + 95f;
        }
    }

    private void inviteFriend(boolean morning) {
        guest = new OrchardDoro();
        OrchardDoro.Gardener[] all = OrchardDoro.Gardener.values();
        int step = 1 + ((morning ? 0 : 1) + Math.abs((int) sceneTimeSec)) % (all.length - 1);
        guest.gardener = all[(doro.gardener.ordinal() + step) % all.length];
        guest.setSceneSize(getWidth(), getHeight());
        float side = doro.xRatio < 0.5f ? 1f : -1f;
        guest.xRatio = side > 0 ? OrchardDoro.MAX_X : OrchardDoro.MIN_X;
        guest.yRatio = doro.yRatio;
        guest.greetAt(doro.xRatio + side * 0.24f, doro.yRatio);
        guestAge = 0;
        met = false;
    }

    private void updateFriend(float dt, boolean reduced) {
        if (reduced || draggingDoro) {
            guest = null;
            return;
        }
        if (guest == null) {
            if (useSharedGardener && sceneTimeSec > 5f && sceneTimeSec >= nextFriendlyVisit
                    && doro.action == OrchardDoro.Action.IDLE) {
                nextFriendlyVisit = sceneTimeSec + 95f;
                inviteFriend(((int)sceneTimeSec & 1) == 0);
            }
            return;
        }
        guestAge += dt;
        guest.update(dt, java.util.Collections.emptyList(), false);
        if (!met && guest.action == OrchardDoro.Action.HAPPY) {
            met = true;
            doro.facingRight = guest.xRatio > doro.xRatio;
            guest.facingRight = !doro.facingRight;
            if (duetUnlocked) {
                guest.celebrateStreak();
                doro.celebrateStreak();
            } else doro.triggerHappy();
            guestAge = duetUnlocked ? 4f : 5f;
        }
        if (guestAge > 7f) guest = null;
    }

    private static float nextFriendlyVisit = 45f;
    private boolean frameScheduled;
    private long lastTickMs;
    private float sceneTimeSec;

    private final Choreographer.FrameCallback frameCallback = frameTimeNanos -> {
        frameScheduled = false;
        if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
        long now = System.currentTimeMillis();
        float elapsed = lastTickMs == 0L ? 0.016f : Math.max(0.001f, (now - lastTickMs) / 1000f);
        float dt = Math.min(0.05f, elapsed);
        lastTickMs = now;
        sceneTimeSec += dt;
        if (useSharedGardener) sharedSceneTimeSec = sceneTimeSec;
        advanceBreezeLeaves(dt);
        // Preserve step timing on slower displays without taking large physics steps.
        float motionDt = doro.frontFacing() ? Math.min(0.15f, elapsed) : dt;
        int steps = (int) Math.ceil(motionDt / 0.05f);
        boolean reduced = RedeemUi.reducedMotion(getContext());
        doro.nightMode = isNightTime(now);
        for (int i = 0; i < steps; i++) {
            doro.update(motionDt / steps, doroTreeSpots, reduced);
            updateFriend(motionDt / steps, reduced);
        }
        invalidate();
        syncAnimationLoop();
    };

    OrchardSceneView(Context context) {
        this(context, false);
    }

    OrchardSceneView(Context context, boolean useSharedGardener) {
        super(context);
        this.useSharedGardener = useSharedGardener;
        if (useSharedGardener) {
            if (sharedGardener == null) sharedGardener = new OrchardDoro();
            doro = sharedGardener;
            sceneTimeSec = sharedSceneTimeSec;
        } else {
            doro = new OrchardDoro();
        }
        doro.nightMode = isNightTime(System.currentTimeMillis());
        if (doro.nightMode && doro.action == OrchardDoro.Action.IDLE) {
            doro.settleForNight();
        }
        setWillNotDraw(false);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        shadowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.FILL);
        motePaint.setStyle(Paint.Style.FILL);

        for (int i = 0; i < MOTE_COUNT; i++) {
            AtmosphericMote m = new AtmosphericMote();
            m.xRatio = (i * 0.17f + 0.08f) % 0.92f;
            m.yRatio = 0.22f + ((i * 29) % 44) * 0.01f;
            m.speedX = 0.005f + (i % 3) * 0.0025f;
            m.driftAmpY = 0.015f + (i % 4) * 0.004f;
            m.phase = i * 0.9f;
            m.sizeDp = 1.9f + (i % 3) * 0.7f;
            motes[i] = m;
        }
        for (int i = 0; i < BREEZE_COUNT; i++) {
            breezeLeaves[i] = new BreezeLeaf();
        }
    }

    void setOnTap(Runnable listener) {
        this.onTap = listener;
    }

    void setGardener(String id, boolean greet) {
        OrchardDoro.Gardener gardener = OrchardDoroArt.gardener(id);
        if (gardener == doro.gardener) return;
        // Keep the spot, but don't inherit the previous gardener's pose or particles.
        OrchardDoro next = new OrchardDoro();
        next.gardener = gardener;
        next.setSceneSize(getWidth(), getHeight());
        next.xRatio = doro.xRatio;
        next.yRatio = doro.yRatio;
        next.facingRight = doro.facingRight;
        next.facingScale = next.facingRight ? 1f : -1f;
        next.nightMode = isNightTime(System.currentTimeMillis());
        doro = next;
        if (useSharedGardener) sharedGardener = next;
        if (next.nightMode && !greet) {
            next.settleForNight();
        } else if (next.frontFacing() && greet && !RedeemUi.reducedMotion(getContext())) {
            doro.triggerHappy();
        }
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        doro.setSceneSize(w, h);
    }

    void setOrchard(List<PlantedTree> activeTrees, Map<String, Integer> harvestedCounts) {
        List<PlantedTree> safeActive = activeTrees == null ? List.of() : activeTrees;
        if (lastTotalHarvested >= 0 && safeActive.equals(lastActiveSnapshot)) {
            return;
        }
        lastTotalHarvested = 0;
        lastActiveSnapshot.clear();
        lastActiveSnapshot.addAll(safeActive);

        int visibleCount = Math.min(safeActive.size(), FocusState.MAX_ACTIVE_ABSTINENCES);
        placed.clear();
        if (visibleCount > 0) {
            Slot[] slots = switch (visibleCount) {
                case 1 -> SLOTS_1;
                case 2 -> SLOTS_2;
                case 3 -> SLOTS_3;
                case 4 -> SLOTS_4;
                default -> SLOTS_5;
            };
            for (int i = 0; i < visibleCount; i++) {
                PlantedTree t = safeActive.get(i);
                Slot slot = slots[i];
                PlacedSlot p = new PlacedSlot();
                p.xRatio = slot.xRatio();
                p.groundYRatio = slot.groundYRatio();
                p.heightScale = slot.heightScale();
                p.species = TreeCatalog.of(t.speciesId());
                p.stageIdx = TreeCatalog.stageIndexForProgress(t.progress());
                boolean full = p.stageIdx == 3;
                p.ripe = full && t.fruitState() == AbstinenceTreeView.FruitState.RIPE;
                p.guarded = full && t.fruitState() == AbstinenceTreeView.FruitState.GUARDED;
                p.showFruits = full && (p.ripe || p.guarded);
                p.swayPhase = i * 1.1f;
                placed.add(p);
            }
            placed.sort(BY_DEPTH);
        }
        doroTreeSpots.clear();
        for (int i = 0; i < placed.size(); i++) {
            PlacedSlot p = placed.get(i);
            doroTreeSpots.add(new OrchardDoro.TreeSpot(p.xRatio, p.groundYRatio, p.ripe));
        }
        invalidate();
        syncAnimationLoop();
    }

    void playBreezeBurst() {
        if (RedeemUi.reducedMotion(getContext())) return;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        int[] leafColors = {0xFFA6D693, 0xFFBCE0A2, 0xFFFAD7E1, 0xFF9CD08B};
        for (int i = 0; i < BREEZE_COUNT; i++) {
            BreezeLeaf l = breezeLeaves[i];
            l.active = true;
            l.x = w * (0.26f + 0.56f * ((i * 0.29f) % 1f));
            l.y = h * (0.34f + 0.26f * ((i % 3) * 0.5f));
            l.vx = dp(getContext(), 28f + (i % 3) * 14f);
            l.vy = dp(getContext(), 12f + (i % 2) * 8f);
            l.rot = (i * 42f) % 360f;
            l.rotSpeed = (i % 2 == 0 ? 110f : -95f);
            l.ageSec = 0f;
            l.maxSec = 1.45f + (i % 3) * 0.25f;
            l.sizePx = dp(getContext(), i % 3 == 2 ? 4.4f : 5.2f);
            l.color = leafColors[i % leafColors.length];
        }
        syncAnimationLoop();
    }

    private void advanceBreezeLeaves(float dt) {
        for (int i = 0; i < BREEZE_COUNT; i++) {
            BreezeLeaf l = breezeLeaves[i];
            if (!l.active) continue;
            l.ageSec += dt;
            if (l.ageSec >= l.maxSec) {
                l.active = false;
                continue;
            }
            l.x += l.vx * dt;
            l.y += (l.vy + (float) Math.sin(l.ageSec * 4.5) * 16f) * dt;
            l.rot += l.rotSpeed * dt;
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (useSharedGardener && sharedGardener != null && doro != sharedGardener) {
            doro = sharedGardener;
            doro.setSceneSize(getWidth(), getHeight());
        }
        lastTickMs = System.currentTimeMillis();
        post(() -> {
            if (isAttachedToWindow()) beginVisit(System.currentTimeMillis());
        });
        syncAnimationLoop();
    }

    @Override protected void onDetachedFromWindow() {
        if (draggingDoro) {
            draggingDoro = false;
            touchOnDoro = false;
            doro.endDrag(doroTreeSpots);
        }
        removeScheduledFrame();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) {
            removeScheduledFrame();
        } else {
            lastTickMs = System.currentTimeMillis();
            syncAnimationLoop();
        }
    }

    private void removeScheduledFrame() {
        if (frameScheduled) {
            Choreographer.getInstance().removeFrameCallback(frameCallback);
            frameScheduled = false;
        }
    }

    private void syncAnimationLoop() {
        boolean shouldRun = isAttachedToWindow()
                && getVisibility() == VISIBLE
                && !RedeemUi.reducedMotion(getContext());
        if (shouldRun && !frameScheduled) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        } else if (!shouldRun && frameScheduled) {
            removeScheduledFrame();
        }
    }

    private boolean isNightTime(long wallNow) {
        if (wallNow >= nextSkyCheck || wallNow < nextSkyCheck - 60000) {
            nextSkyCheck = wallNow + 60000;
            hour = java.time.LocalTime.now().getHour();
        }
        return hour < 6 || hour >= 19;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        boolean dark = isNightTime(System.currentTimeMillis());
        boolean reduced = RedeemUi.reducedMotion(getContext());

        // 1. Japanese journal flat-outline meadow backdrop
        JournalOrchardArt.drawOrchardBackdrop(canvas, w, h, dark, sceneTimeSec, reduced);

        if (hour >= 6 && hour < 9) canvas.drawColor(0x19ffce81);
        else if (hour >= 17 && hour < 19) canvas.drawColor(0x35ff9363);
        else if (isDark() && !dark) canvas.drawColor(0x35203440);

        // 2. Empty seed plot vignette when no active abstinence exists
        if (placed.isEmpty()) {
            JournalOrchardArt.drawEmptyGardenSpot(canvas, w, h, dark);
        }

        // 2.5. Meadow tap-target ripple & dust puffs trailing behind Doro
        OrchardDoroArt.drawTapRipple(canvas, doro, w, h, dark);
        OrchardDoroArt.drawDustPuffs(canvas, doro, w, h, dark);

        // 3. Depth-sorted hand-drawn flat-outline trees, fruits & Gardener Doro
        boolean doroDrawn = false;
        int wateredIdx = doro.wateringTreeIndex();
        for (int i = 0; i < placed.size(); i++) {
            PlacedSlot slot = placed.get(i);
            if (!doroDrawn && doro.yRatio < slot.groundYRatio) {
                OrchardDoroArt.drawDoro(getContext(), canvas, doro, w, h, dark);
                doroDrawn = true;
            }
            drawPlantedTree(canvas, w, h, slot, dark, reduced, i == wateredIdx);
        }
        if (!doroDrawn) {
            OrchardDoroArt.drawDoro(getContext(), canvas, doro, w, h, dark);
        }

        if (guest != null && !reduced) {
            int alpha = (int) (255 * Math.min(1f, Math.max(0f, Math.min(guestAge, 7f - guestAge) * 3)));
            int saved = alpha == 255 ? -1 : canvas.saveLayerAlpha(0, 0, w, h, alpha);
            OrchardDoroArt.drawDoro(getContext(), canvas, guest, w, h, dark);
            if (saved >= 0) canvas.restoreToCount(saved);
        }

        // 4. Subtle drifting pollen dots (day) / twinkling stars (night) & breeze leaves
        drawMotes(canvas, w, h, dark, reduced);
        drawBreezeLeaves(canvas, dark);
    }

    private void drawPlantedTree(Canvas canvas, float w, float h, PlacedSlot slot,
                                 boolean dark, boolean reduced, boolean beingWatered) {
        float drawSize = h * slot.heightScale;
        float cx = w * slot.xRatio;
        float groundY = h * slot.groundYRatio;
        float swayDeg = reduced ? 0f : (float) Math.sin(sceneTimeSec * 1.25 + slot.swayPhase) * 1.0f;
        if (beingWatered && !reduced) {
            swayDeg += (float) Math.sin(sceneTimeSec * 7.5f) * 1.4f;
        }

        // Flat pastel ground shadow oval beneath tree root
        float srx = drawSize * (0.16f + slot.stageIdx * 0.032f);
        float sry = drawSize * 0.036f;
        shadowRect.set(cx - srx, groundY - sry * 0.45f, cx + srx, groundY + sry * 0.85f);
        shadowPaint.setColor(dark ? 0x33000000 : 0x1E4A3F35);
        canvas.drawOval(shadowRect, shadowPaint);

        float left = cx - drawSize * 0.5f;
        float top = groundY - drawSize * ROOT_Y_RATIO;

        canvas.save();
        canvas.rotate(swayDeg, cx, groundY);
        JournalOrchardArt.drawTree(canvas, slot.species, slot.stageIdx, left, top, drawSize, dark);

        if (slot.showFruits) {
            TreeCatalog.FruitAnchor[] anchors = slot.species.anchors();
            for (int i = 0; i < anchors.length; i++) {
                TreeCatalog.FruitAnchor a = anchors[i];
                float fx = left + a.xRatio() * drawSize;
                float fy = top + a.yRatio() * drawSize;
                float fSize = drawSize * a.scale();
                if (slot.ripe && !reduced) {
                    float pulse = 0.5f + 0.5f * (float) Math.sin(sceneTimeSec * 2.8 + i * 0.8);
                    glowPaint.setColor(((int) (46 + 38 * pulse) << 24) | 0xFFE58A);
                    canvas.drawCircle(fx, fy, fSize * (0.58f + 0.08f * pulse), glowPaint);
                }
                JournalOrchardArt.drawFruit(canvas, slot.species, fx, fy, fSize,
                        a.rotDeg(), dark, slot.guarded, 255);
            }
        }
        canvas.restore();

        if (beingWatered && !reduced) {
            for (int i = 0; i < 3; i++) {
                float p = (sceneTimeSec * 1.4f + i * 0.33f) % 1f;
                float mx = cx + (i - 1) * drawSize * 0.16f;
                float my = groundY - drawSize * (0.12f + p * 0.42f);
                int alpha = Math.max(0, Math.min(255, (int) (185f * (1f - p))));
                motePaint.setColor((alpha << 24) | 0x85C8F2);
                canvas.drawCircle(mx, my, Math.max(2f, drawSize * 0.022f * (1f - p * 0.4f)), motePaint);
            }
        }

        // Tiny grass ticks hugging the trunk base
        JournalOrchardArt.drawGrassTicks(canvas, cx - srx * 0.72f, groundY + sry * 0.35f,
                Math.max(4f, drawSize * 0.048f), JournalOrchardArt.softInkColor(dark),
                Math.max(1.2f, drawSize * 0.011f));
    }

    private void drawMotes(Canvas canvas, float w, float h, boolean dark, boolean reduced) {
        if (reduced) return;
        int ink = JournalOrchardArt.inkColor(dark);
        for (int i = 0; i < MOTE_COUNT; i++) {
            AtmosphericMote m = motes[i];
            float mx = ((m.xRatio + sceneTimeSec * m.speedX) % 1.04f) * w;
            float my = (m.yRatio + (float) Math.sin(sceneTimeSec * 0.9 + m.phase) * m.driftAmpY) * h;
            float r = dp(getContext(), m.sizeDp);
            float pulse = 0.45f + 0.55f * (float) Math.sin(sceneTimeSec * (dark ? 2.1f : 1.3f) + m.phase * 1.2f);
            if (dark) {
                JournalOrchardArt.drawTinyStar(canvas, mx, my, r * (0.9f + 0.35f * pulse),
                        ((int) (210 * pulse) << 24) | 0xFFF3A8,
                        ((int) (180 * pulse) << 24) | (ink & 0x00FFFFFF), 1.0f);
            } else {
                motePaint.setColor(((int) (120 * pulse) << 24) | 0xE8C864);
                canvas.drawCircle(mx, my, r * 0.65f, motePaint);
            }
        }
    }

    private void drawBreezeLeaves(Canvas canvas, boolean dark) {
        for (int i = 0; i < BREEZE_COUNT; i++) {
            BreezeLeaf l = breezeLeaves[i];
            if (!l.active) continue;
            float life = l.ageSec / l.maxSec;
            int alpha = Math.max(0, Math.min(255, (int) (240f * (1f - life * life))));
            JournalOrchardArt.drawLeafParticle(canvas, l.x, l.y, l.sizePx, l.rot, l.color, dark, alpha);
        }
    }

    private boolean hitsAnyTree(float x, float y, float w, float h) {
        if (w <= 0f || h <= 0f) return false;
        float rx = x / w;
        float ry = y / h;
        for (int i = 0; i < placed.size(); i++) {
            PlacedSlot p = placed.get(i);
            float dx = Math.abs(rx - p.xRatio);
            float dyAbove = p.groundYRatio - ry;
            if (dx <= 0.13f && dyAbove >= -0.04f && dyAbove <= 0.38f) {
                return true;
            }
        }
        return placed.isEmpty()
                && Math.abs(rx - OrchardDoro.EMPTY_SPOT_X) <= 0.16f
                && Math.abs(ry - OrchardDoro.EMPTY_SPOT_Y) <= 0.12f;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        float w = getWidth();
        float h = getHeight();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            downY = y;
            downInside = true;
            draggingDoro = false;
            touchOnDoro = doro.hitTest(x, y, w, h);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (touchOnDoro) {
                if (!draggingDoro && Math.hypot(x - downX, y - downY) > touchSlop) {
                    draggingDoro = true;
                    doro.startDrag();
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (draggingDoro) {
                    doro.dragTo(x, y, w, h);
                    invalidate();
                    return true;
                }
            }
            downInside = x >= 0f && x <= w && y >= 0f && y <= h;
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            if (draggingDoro) {
                doro.endDrag(doroTreeSpots, RedeemUi.reducedMotion(getContext()));
                draggingDoro = false;
                invalidate();
            }
            downInside = false;
            touchOnDoro = false;
            return false;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (draggingDoro) {
                doro.endDrag(doroTreeSpots, RedeemUi.reducedMotion(getContext()));
                draggingDoro = false;
                touchOnDoro = false;
                downInside = false;
                GardenUi.tapHaptic(this);
                invalidate();
                return true;
            }
            boolean ok = downInside && x >= 0f && x <= w && y >= 0f && y <= h;
            boolean wasOnDoro = touchOnDoro;
            downInside = false;
            touchOnDoro = false;
            if (ok) {
                if (wasOnDoro) {
                    doro.triggerHappy();
                    playBreezeBurst();
                    GardenUi.tapHaptic(this);
                    invalidate();
                    return true;
                }
                boolean treeHit = hitsAnyTree(x, y, w, h);
                if (y >= h * 0.58f || treeHit) {
                    doro.commandGoTo(x, y, w, h, doroTreeSpots, RedeemUi.reducedMotion(getContext()));
                    if (treeHit) playBreezeBurst();
                    GardenUi.tapHaptic(this);
                    invalidate();
                    return true;
                }
                playBreezeBurst();
                if (onTap != null) onTap.run();
                return true;
            }
        }
        return false;
    }
}
