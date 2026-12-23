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

import java.util.ArrayList;

/**
 * Interactive Japanese journal / flat ink-outline tree stage view for Abstinence growth stages
 * and tap-to-harvest fruit animations.
 */
final class AbstinenceTreeView extends View {
    enum FruitState {
        GROWING,
        GUARDED,
        RIPE,
        HARVESTED
    }

    enum ScenicStyle {
        PLAIN,
        SPECIMEN_BADGE,
        ISLAND_STAGE
    }

    interface HarvestHandler {
        boolean onHarvestRequested(AbstinenceTreeView view);
    }

    private static final float ROOT_Y_RATIO = 0.89f;
    private static final float[] STAGE_BOUNDS = {0f, 0.25f, 0.60f, 0.90f, 1.0f};
    private static final long BOUNCE_DURATION_MS = 360L;
    private static final long FRUIT_STAGGER_MS = 65L;
    private static final long FRUIT_FLY_DURATION_MS = 560L;
    private static final long BURST_TOTAL_DURATION_MS = 820L;
    private static final int FLUTTER_COUNT = 4;
    private static final int STAGE_MOTE_COUNT = 4;

    private static final class Particle {
        float x0;
        float y0;
        float vx;
        float vy;
        float sizePx;
        float rot0;
        float rotSpeed;
        float delayMs;
        boolean leaf;
        int color;
    }

    private static final class FlutterLeaf {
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

    private final boolean onHero;
    private final boolean compact;
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fruitGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint motePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF treeRect = new RectF();
    private final ArrayList<Particle> particles = new ArrayList<>();
    private final FlutterLeaf[] flutterLeaves = new FlutterLeaf[FLUTTER_COUNT];

    private ScenicStyle scenicStyle = ScenicStyle.PLAIN;
    private float stageProgressArc;
    private int stageTopInsetPx;
    private int stageBottomOverlapPx;
    private TreeCatalog.Species species = TreeCatalog.APPLE;
    private float progress;
    private FruitState fruitState = FruitState.GROWING;
    private boolean showcaseMode;
    private int showcaseStageIdx;
    private boolean showcaseFruits;

    private boolean hasPendingState;
    private String pendingSpeciesId;
    private float pendingProgress;
    private FruitState pendingFruitState = FruitState.GROWING;

    private HarvestHandler harvestHandler;
    private Runnable tapFallback;

    private boolean downInside;
    private boolean frameScheduled;
    private long lastFrameTickMs;
    private float sceneTimeSec;
    private long bounceStartMs;
    private boolean bounceActive;
    private long burstStartMs;
    private boolean bursting;
    private boolean flutterActive;
    private Runnable burstOnFinished;
    private long animTimeMs;

    private final Choreographer.FrameCallback frameCallback = frameTimeNanos -> {
        frameScheduled = false;
        if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
        animTimeMs = System.currentTimeMillis();
        float dt = lastFrameTickMs == 0L ? 0.016f
                : Math.min(0.05f, Math.max(0.001f, (animTimeMs - lastFrameTickMs) / 1000f));
        lastFrameTickMs = animTimeMs;
        sceneTimeSec += dt;
        if (bounceActive && animTimeMs - bounceStartMs >= BOUNCE_DURATION_MS) {
            bounceActive = false;
        }
        if (flutterActive) {
            advanceFlutterLeaves(dt);
        }
        if (bursting && animTimeMs - burstStartMs >= BURST_TOTAL_DURATION_MS) {
            finishBurst();
        }
        invalidate();
        syncAnimationLoop();
    };

    AbstinenceTreeView(Context context, boolean onHero, boolean compact) {
        super(context);
        this.onHero = onHero;
        this.compact = compact;
        setWillNotDraw(false);
        haloPaint.setStyle(Paint.Style.FILL);
        fruitGlowPaint.setStyle(Paint.Style.FILL);
        particlePaint.setStyle(Paint.Style.FILL);
        motePaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < FLUTTER_COUNT; i++) {
            flutterLeaves[i] = new FlutterLeaf();
        }
    }

    void setScenicStyle(ScenicStyle style) {
        ScenicStyle resolved = style == null ? ScenicStyle.PLAIN : style;
        if (this.scenicStyle == resolved) return;
        this.scenicStyle = resolved;
        invalidate();
        syncAnimationLoop();
    }

    void setStageVerticalInsets(int topInsetPx, int bottomOverlapPx) {
        if (this.stageTopInsetPx == topInsetPx && this.stageBottomOverlapPx == bottomOverlapPx) return;
        this.stageTopInsetPx = Math.max(0, topInsetPx);
        this.stageBottomOverlapPx = Math.max(0, bottomOverlapPx);
        invalidate();
    }

    void setStageProgressArc(float progress) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        if (Math.abs(this.stageProgressArc - clamped) < 0.002f) return;
        this.stageProgressArc = clamped;
        invalidate();
    }

    void setTree(String speciesId, float progress, FruitState state) {
        FruitState safeState = state == null ? FruitState.GROWING : state;
        float safeProgress = Math.max(0f, Math.min(1f, progress));
        if (bursting) {
            hasPendingState = true;
            pendingSpeciesId = speciesId;
            pendingProgress = safeProgress;
            pendingFruitState = safeState;
            return;
        }
        TreeCatalog.Species targetSpecies = TreeCatalog.of(speciesId);
        if (!showcaseMode && targetSpecies == species && Math.abs(this.progress - safeProgress) < 0.002f
                && this.fruitState == safeState) {
            return;
        }
        this.showcaseMode = false;
        this.species = targetSpecies;
        this.progress = safeProgress;
        this.fruitState = safeState;
        invalidate();
        syncAnimationLoop();
    }

    void setShowcase(String speciesId, int stageIdx, boolean showFruits) {
        TreeCatalog.Species targetSpecies = TreeCatalog.of(speciesId);
        int clampedStage = Math.max(0, Math.min(3, stageIdx));
        if (showcaseMode && targetSpecies == species && showcaseStageIdx == clampedStage
                && showcaseFruits == showFruits) {
            return;
        }
        this.showcaseMode = true;
        this.species = targetSpecies;
        this.showcaseStageIdx = clampedStage;
        this.showcaseFruits = showFruits;
        this.progress = clampedStage == 3 ? 1f : STAGE_BOUNDS[clampedStage];
        this.fruitState = showFruits ? FruitState.RIPE : FruitState.GROWING;
        invalidate();
        syncAnimationLoop();
    }

    boolean isBursting() {
        return bursting;
    }

    void setHarvestHandler(HarvestHandler handler) {
        this.harvestHandler = handler;
    }

    void setTapFallback(Runnable fallback) {
        this.tapFallback = fallback;
    }

    void playTapBounce() {
        if (RedeemUi.reducedMotion(getContext())) return;
        bounceStartMs = System.currentTimeMillis();
        bounceActive = true;
        animTimeMs = bounceStartMs;
        syncAnimationLoop();
    }

    void playLeafFlutter() {
        playTapBounce();
        if (RedeemUi.reducedMotion(getContext())) return;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        computeTreeRect(w, h);
        int st = activeStageIdx();
        int[] leafPalette = st >= 3
                ? new int[]{0xFFFFF1F5, 0xFFA6D693, 0xFFBCE0A2, 0xFFFAD7E1}
                : new int[]{0xFFA6D693, 0xFFBCE0A2, 0xFF9CD08B, 0xFF8CBE79};
        float cx = treeRect.centerX();
        float topY = treeRect.top + treeRect.height() * (st <= 1 ? 0.48f : 0.30f);
        float spread = treeRect.width() * (st <= 1 ? 0.14f : 0.28f);
        for (int i = 0; i < FLUTTER_COUNT; i++) {
            FlutterLeaf l = flutterLeaves[i];
            l.active = true;
            l.x = cx + (i - 1.5f) * spread * 0.45f;
            l.y = topY + (i % 2) * dp(getContext(), 6);
            l.vx = dp(getContext(), (i % 2 == 0 ? 18f : -14f) + i * 3f);
            l.vy = dp(getContext(), 28f + (i % 3) * 8f);
            l.rot = (i * 55f) % 360f;
            l.rotSpeed = (i % 2 == 0 ? 150f : -140f);
            l.ageSec = 0f;
            l.maxSec = 1.25f + (i % 2) * 0.25f;
            l.sizePx = dp(getContext(), st >= 3 && i % 2 == 0 ? 4.4f : 5.2f);
            l.color = leafPalette[i % leafPalette.length];
        }
        flutterActive = true;
        lastFrameTickMs = System.currentTimeMillis();
        syncAnimationLoop();
    }

    private void advanceFlutterLeaves(float dt) {
        boolean any = false;
        for (int i = 0; i < FLUTTER_COUNT; i++) {
            FlutterLeaf l = flutterLeaves[i];
            if (!l.active) continue;
            l.ageSec += dt;
            if (l.ageSec >= l.maxSec) {
                l.active = false;
                continue;
            }
            any = true;
            l.x += (l.vx + (float) Math.sin(l.ageSec * 6.0 + i) * 14f) * dt;
            l.y += l.vy * dt;
            l.rot += l.rotSpeed * dt;
        }
        flutterActive = any;
    }

    void startHarvestBurst(Runnable onFinished) {
        if (bursting) return;
        if (RedeemUi.reducedMotion(getContext())) {
            this.showcaseMode = false;
            this.fruitState = FruitState.HARVESTED;
            this.progress = 1f;
            invalidate();
            syncAnimationLoop();
            if (onFinished != null) post(onFinished);
            return;
        }
        bursting = true;
        burstStartMs = System.currentTimeMillis();
        bounceStartMs = burstStartMs;
        bounceActive = true;
        burstOnFinished = onFinished;
        animTimeMs = burstStartMs;
        seedBurstParticles();
        invalidate();
        syncAnimationLoop();
    }

    private void finishBurst() {
        bursting = false;
        particles.clear();
        Runnable done = burstOnFinished;
        burstOnFinished = null;
        if (hasPendingState) {
            hasPendingState = false;
            showcaseMode = false;
            species = TreeCatalog.of(pendingSpeciesId);
            progress = pendingProgress;
            fruitState = pendingFruitState;
        } else {
            showcaseMode = false;
            fruitState = FruitState.HARVESTED;
            progress = 1f;
        }
        if (done != null) {
            post(done);
        }
    }

    private void seedBurstParticles() {
        particles.clear();
        computeTreeRect(getWidth(), getHeight());
        TreeCatalog.FruitAnchor[] anchors = species.anchors();
        float drawSize = treeRect.width();
        if (drawSize <= 0f || anchors.length == 0) return;

        int[] starColors = {0xFFF6DC6B, species.accentColor(), 0xFFFAD7E1, 0xFFFFE69A};
        int[] leafColors = {0xFFA6D693, 0xFFBCE0A2, 0xFF9CD08B};
        for (int i = 0; i < 14; i++) {
            TreeCatalog.FruitAnchor a = anchors[i % anchors.length];
            Particle p = new Particle();
            p.x0 = treeRect.left + a.xRatio() * drawSize;
            p.y0 = treeRect.top + a.yRatio() * drawSize;
            double angle = -Math.PI * 0.88 + (i * 0.21) + ((i % 3) - 1) * 0.25;
            float speed = drawSize * (0.28f + 0.06f * (i % 4));
            p.vx = (float) Math.cos(angle) * speed * (i % 2 == 0 ? 0.85f : -0.85f);
            p.vy = -Math.abs((float) Math.sin(angle)) * speed - drawSize * 0.20f;
            p.leaf = (i % 3 == 1);
            p.sizePx = dp(getContext(), p.leaf ? 5.8f : 4.6f);
            p.rot0 = (i * 37f) % 360f;
            p.rotSpeed = (i % 2 == 0 ? 220f : -200f);
            p.delayMs = (i % anchors.length) * (FRUIT_STAGGER_MS * 0.75f);
            p.color = p.leaf ? leafColors[i % leafColors.length] : starColors[i % starColors.length];
            particles.add(p);
        }
    }

    private int activeStageIdx() {
        return showcaseMode ? showcaseStageIdx : TreeCatalog.stageIndexForProgress(progress);
    }

    private void computeTreeRect(float w, float h) {
        if (w <= 0f || h <= 0f) {
            treeRect.setEmpty();
            return;
        }
        if (scenicStyle == ScenicStyle.ISLAND_STAGE) {
            float groundY = h * 0.83f;
            float drawSize = Math.min(w * 0.56f, h * 0.74f);
            float left = (w - drawSize) * 0.5f;
            float top = groundY - drawSize * ROOT_Y_RATIO;
            treeRect.set(left, top, left + drawSize, top + drawSize);
            return;
        }
        float padRatio = (scenicStyle == ScenicStyle.SPECIMEN_BADGE || compact) ? 0.03f : 0.04f;
        float padX = w * padRatio;
        float padY = h * padRatio;
        float availW = Math.max(1f, w - padX * 2f);
        float availH = Math.max(1f, h - padY * 2f);
        float drawSize = Math.min(availW, availH) * 0.92f;
        float left = (w - drawSize) * 0.5f;
        float top = padY + (availH - drawSize) * 0.30f;
        treeRect.set(left, top, left + drawSize, top + drawSize);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrameTickMs = System.currentTimeMillis();
        syncAnimationLoop();
    }

    @Override protected void onDetachedFromWindow() {
        removeScheduledFrame();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) {
            removeScheduledFrame();
        } else {
            lastFrameTickMs = System.currentTimeMillis();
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
        boolean scenicAmbient = scenicStyle == ScenicStyle.ISLAND_STAGE && !showcaseMode;
        boolean shouldRun = isAttachedToWindow()
                && getVisibility() == VISIBLE
                && !RedeemUi.reducedMotion(getContext())
                && (bursting || bounceActive || flutterActive || scenicAmbient
                || (!showcaseMode && fruitState == FruitState.RIPE));
        if (shouldRun && !frameScheduled) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        } else if (!shouldRun && frameScheduled) {
            removeScheduledFrame();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        computeTreeRect(w, h);
        float drawSize = treeRect.width();
        float cx = treeRect.centerX();
        float groundY = treeRect.top + treeRect.height() * ROOT_Y_RATIO;
        int stageIdx = activeStageIdx();
        boolean dark = isDark();
        Context ctx = getContext();
        boolean reduced = RedeemUi.reducedMotion(ctx);

        if (scenicStyle == ScenicStyle.ISLAND_STAGE) {
            float archR = Math.min(w * 0.28f, h * 0.44f);
            JournalOrchardArt.drawIslandStageBackdrop(canvas, w, h, cx, groundY,
                    archR, stageProgressArc, stageIdx, dark, sceneTimeSec, reduced);
            drawAmbientMotes(canvas, w, h, dark, reduced);
        } else if (scenicStyle == ScenicStyle.SPECIMEN_BADGE || onHero || !compact) {
            boolean ripeTint = scenicStyle == ScenicStyle.SPECIMEN_BADGE && fruitState == FruitState.RIPE;
            int circleColor;
            if (onHero) {
                circleColor = 0x24FFFFFF;
            } else if (ripeTint) {
                circleColor = dark ? 0x2AE8BC52 : 0x33F9DF8B;
            } else {
                circleColor = dark
                        ? AbstinenceUi.nookBlend(GardenUi.SURFACE_SUBTLE, GardenUi.GREEN, 0.10f)
                        : 0x33DCEFD2;
            }
            float haloR = scenicStyle == ScenicStyle.SPECIMEN_BADGE
                    ? Math.min(w, h) * 0.43f : drawSize * 0.46f;
            float haloCy = scenicStyle == ScenicStyle.SPECIMEN_BADGE
                    ? h * 0.50f : treeRect.centerY();
            haloPaint.setColor(circleColor);
            canvas.drawCircle(cx, haloCy, haloR, haloPaint);

            float moundRx = drawSize * (0.28f + stageIdx * 0.02f);
            float moundRy = drawSize * 0.068f;
            JournalOrchardArt.drawSpecimenMound(canvas, cx, groundY, moundRx, moundRy, dark);
        }

        // Stage micro-scale + spring canopy bounce pivoted at (cx, groundY)
        float intraScale = 1f;
        if (!showcaseMode && stageIdx < 3) {
            float lo = STAGE_BOUNDS[stageIdx];
            float hi = STAGE_BOUNDS[stageIdx + 1];
            float intraFrac = Math.max(0f, Math.min(1f, (progress - lo) / Math.max(0.001f, hi - lo)));
            intraScale = 0.95f + 0.05f * intraFrac;
        }

        float bounceScaleX = 1f;
        float bounceScaleY = 1f;
        if (bounceActive) {
            long elapsedBounce = Math.max(0L, animTimeMs - bounceStartMs);
            float t = Math.min(1f, elapsedBounce / (float) BOUNCE_DURATION_MS);
            float squash = (float) (-Math.sin(t * Math.PI * 2.2) * Math.exp(-3.2 * t) * 0.075);
            bounceScaleY = 1f + squash;
            bounceScaleX = 1f - squash * 0.55f;
        }

        canvas.save();
        canvas.scale(intraScale * bounceScaleX, intraScale * bounceScaleY, cx, groundY);
        JournalOrchardArt.drawTree(canvas, species, stageIdx, treeRect.left, treeRect.top, drawSize, dark);

        boolean drawFruits = stageIdx == 3
                && (showcaseFruits || fruitState == FruitState.RIPE || fruitState == FruitState.GUARDED || bursting);
        if (drawFruits) {
            drawFruitLayer(canvas, drawSize, dark, reduced);
        }
        canvas.restore();

        if (bursting) {
            drawParticles(canvas, dark);
        }
        if (flutterActive) {
            drawFlutterLeaves(canvas, dark);
        }
    }

    private void drawAmbientMotes(Canvas canvas, float w, float h, boolean dark, boolean reduced) {
        if (reduced) return;
        int ink = JournalOrchardArt.inkColor(dark);
        for (int i = 0; i < STAGE_MOTE_COUNT; i++) {
            float mx = ((i * 0.21f + 0.12f + sceneTimeSec * (0.005f + (i % 2) * 0.002f)) % 0.98f) * w;
            float my = (0.20f + (i % 3) * 0.18f + (float) Math.sin(sceneTimeSec * 0.9 + i) * 0.02f) * h;
            float pulse = 0.45f + 0.55f * (float) Math.sin(sceneTimeSec * (dark ? 2.0f : 1.3f) + i * 1.1f);
            float r = dp(getContext(), 2.2f + (i % 2) * 0.8f);
            if (dark) {
                JournalOrchardArt.drawTinyStar(canvas, mx, my, r * (0.9f + 0.35f * pulse),
                        ((int) (190 * pulse) << 24) | 0xFFF3A8,
                        0x44141D1B, 0.8f);
            } else {
                motePaint.setColor(((int) (110 * pulse) << 24) | 0xE8C864);
                canvas.drawCircle(mx, my, r * 0.65f, motePaint);
            }
        }
    }

    private void drawFlutterLeaves(Canvas canvas, boolean dark) {
        for (int i = 0; i < FLUTTER_COUNT; i++) {
            FlutterLeaf l = flutterLeaves[i];
            if (!l.active) continue;
            float life = l.ageSec / l.maxSec;
            int alpha = Math.max(0, Math.min(255, (int) (240f * (1f - life * life))));
            JournalOrchardArt.drawLeafParticle(canvas, l.x, l.y, l.sizePx, l.rot, l.color, dark, alpha);
        }
    }

    private void drawFruitLayer(Canvas canvas, float drawSize, boolean dark, boolean reduced) {
        TreeCatalog.FruitAnchor[] anchors = species.anchors();
        long now = animTimeMs == 0L ? System.currentTimeMillis() : animTimeMs;
        float timeSec = (now % 60_000L) / 1000f;

        for (int i = 0; i < anchors.length; i++) {
            TreeCatalog.FruitAnchor anchor = anchors[i];
            float fx = treeRect.left + anchor.xRatio() * drawSize;
            float fy = treeRect.top + anchor.yRatio() * drawSize;
            float baseSize = drawSize * anchor.scale();

            float scale = 1f;
            float rot = anchor.rotDeg();
            float offsetX = 0f;
            float offsetY = 0f;
            int alpha = 255;

            if (bursting) {
                float localMs = (now - burstStartMs) - (i * FRUIT_STAGGER_MS);
                if (localMs >= FRUIT_FLY_DURATION_MS) continue;
                if (localMs > 0f) {
                    float t = localMs / (float) FRUIT_FLY_DURATION_MS;
                    float arcLift = drawSize * 0.24f * (float) Math.sin(t * Math.PI * 0.72f);
                    float driftX = (anchor.xRatio() - 0.5f) * drawSize * 0.48f * t;
                    offsetX = driftX;
                    offsetY = -arcLift - drawSize * 0.14f * t * t;
                    scale = t < 0.25f ? (1f + 0.18f * (t / 0.25f))
                            : Math.max(0.22f, 1.18f - 0.96f * ((t - 0.25f) / 0.75f));
                    rot += (i % 2 == 0 ? 18f : -18f) * t;
                    alpha = Math.max(0, Math.min(255, (int) (255f * (1f - Math.pow(t, 1.7)))));
                }
            } else if (!showcaseMode && fruitState == FruitState.RIPE && !reduced) {
                float wave = (float) Math.sin(timeSec * 2.8 + i * 0.7);
                float pulse = 0.5f + 0.5f * wave;
                scale = 1f + 0.045f * pulse;
                rot += 2.4f * (float) Math.sin(timeSec * 2.2 + i * 1.1);

                fruitGlowPaint.setColor(((int) (46 + 38 * pulse) << 24) | 0xFFE58A);
                canvas.drawCircle(fx, fy, baseSize * (0.60f + 0.09f * pulse), fruitGlowPaint);
            }

            boolean guarded = !bursting && fruitState == FruitState.GUARDED;
            JournalOrchardArt.drawFruit(canvas, species, fx + offsetX, fy + offsetY,
                    baseSize * scale, rot, dark, guarded, alpha);
        }
    }

    private void drawParticles(Canvas canvas, boolean dark) {
        long now = animTimeMs == 0L ? System.currentTimeMillis() : animTimeMs;
        float gravity = Math.max(1f, treeRect.height()) * 0.65f;
        int ink = JournalOrchardArt.inkColor(dark);
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            float localMs = (now - burstStartMs) - p.delayMs;
            if (localMs <= 0f || localMs >= 640f) continue;
            float t = localMs / 1000f;
            float life = localMs / 640f;
            float px = p.x0 + p.vx * t;
            float py = p.y0 + p.vy * t + 0.5f * gravity * t * t;
            int alpha = Math.max(0, Math.min(255, (int) (255f * (1f - life * life))));

            if (p.leaf) {
                JournalOrchardArt.drawLeafParticle(canvas, px, py, p.sizePx,
                        p.rot0 + p.rotSpeed * t, p.color, dark, alpha);
            } else {
                JournalOrchardArt.drawTinyStar(canvas, px, py, p.sizePx * (1f - 0.25f * life),
                        (alpha << 24) | (p.color & 0x00FFFFFF),
                        (alpha << 24) | (ink & 0x00FFFFFF), 1.0f);
            }
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        boolean ripeInteractive = !showcaseMode && !bursting && fruitState == FruitState.RIPE && harvestHandler != null;
        boolean interactive = ripeInteractive || tapFallback != null;
        if (!interactive) return false;

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downInside = true;
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float x = event.getX();
            float y = event.getY();
            downInside = x >= 0f && x <= getWidth() && y >= 0f && y <= getHeight();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            downInside = false;
            return false;
        }
        if (action == MotionEvent.ACTION_UP) {
            boolean wasInside = downInside;
            downInside = false;
            float x = event.getX();
            float y = event.getY();
            if (!wasInside || x < 0f || x > getWidth() || y < 0f || y > getHeight()) {
                return false;
            }
            if (ripeInteractive && hitFruitOrCanopy(x, y)) {
                boolean accepted = harvestHandler.onHarvestRequested(this);
                if (!accepted) {
                    playTapBounce();
                }
                return true;
            }
            if (tapFallback != null) {
                playTapBounce();
                tapFallback.run();
                return true;
            }
        }
        return false;
    }

    private boolean hitFruitOrCanopy(float x, float y) {
        if (compact) return true;
        computeTreeRect(getWidth(), getHeight());
        float drawSize = treeRect.width();
        if (drawSize <= 0f) return true;
        TreeCatalog.FruitAnchor[] anchors = species.anchors();
        float minRadius = dp(getContext(), 28);
        for (int i = 0; i < anchors.length; i++) {
            TreeCatalog.FruitAnchor a = anchors[i];
            float fx = treeRect.left + a.xRatio() * drawSize;
            float fy = treeRect.top + a.yRatio() * drawSize;
            float r = Math.max(drawSize * a.scale() * 0.85f, minRadius);
            float dx = x - fx;
            float dy = y - fy;
            if (dx * dx + dy * dy <= r * r) {
                return true;
            }
        }
        return y <= treeRect.top + treeRect.height() * 0.72f;
    }
}
