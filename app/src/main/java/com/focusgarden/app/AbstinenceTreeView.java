package com.focusgarden.app;

import static com.focusgarden.app.GardenUi.dp;
import static com.focusgarden.app.GardenUi.isDark;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

import java.time.LocalTime;
import java.util.ArrayList;

/**
 * Interactive 2.5D layered diorama view for Abstinence growth stages and tap-to-harvest fruit.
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

    private static final float ROOT_Y_RATIO = 0.891f;
    private static final float ISLAND_SUMMIT_RATIO = 0.386f;
    private static final float[] STAGE_BOUNDS = {0f, 0.25f, 0.60f, 0.90f, 1.0f};
    private static final long BOUNCE_DURATION_MS = 360L;
    private static final long FRUIT_STAGGER_MS = 65L;
    private static final long FRUIT_FLY_DURATION_MS = 560L;
    private static final long BURST_TOTAL_DURATION_MS = 820L;
    private static final int FLUTTER_COUNT = 4;
    private static final int STAGE_MOTE_COUNT = 5;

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
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint nightTreePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint nightFruitPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint soilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tuftPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fruitGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader fruitGlowShader = new RadialGradient(
            0f, 0f, 1f, 0xFFFFD86B, 0x00FFD86B, Shader.TileMode.CLAMP);
    private final Paint fruitGuardedPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunbeamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint duskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint motePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Rect bgSrcRect = new Rect();
    private final RectF bgDstRect = new RectF();
    private final RectF islandDst = new RectF();
    private final RectF propDst = new RectF();
    private final RectF arcBox = new RectF();
    private final RectF treeRect = new RectF();
    private final RectF shadowRect = new RectF();
    private final RectF fruitDst = new RectF();
    private final RectF particleRect = new RectF();
    private final Path sunbeamPath = new Path();
    private final Path tuftPath = new Path();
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
    private float cachedHaloW;
    private float cachedHaloH;
    private boolean cachedHaloDark;
    private FruitState cachedHaloFruit;
    private Shader backdropShader;
    private float cachedArcW;
    private float cachedArcH;
    private Shader sunbeamShader;
    private Shader duskShader;
    private Shader arcShader;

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
        nightTreePaint.setColorFilter(new LightingColorFilter(0xFF9EBDC7, 0x000A141C));
        nightFruitPaint.setColorFilter(new LightingColorFilter(0xFFE2D8BE, 0x00121006));
        fruitGlowPaint.setShader(fruitGlowShader);
        fruitGuardedPaint.setAlpha(115);
        fruitGuardedPaint.setColorFilter(new LightingColorFilter(0xFFBFD4B8, 0x00182218));
        arcTrackPaint.setStyle(Paint.Style.STROKE);
        arcTrackPaint.setStrokeCap(Paint.Cap.ROUND);
        arcFillPaint.setStyle(Paint.Style.STROKE);
        arcFillPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < FLUTTER_COUNT; i++) {
            flutterLeaves[i] = new FlutterLeaf();
        }
    }

    void setScenicStyle(ScenicStyle style) {
        ScenicStyle resolved = style == null ? ScenicStyle.PLAIN : style;
        if (this.scenicStyle == resolved) return;
        this.scenicStyle = resolved;
        cachedHaloW = 0f;
        cachedArcW = 0f;
        invalidate();
        syncAnimationLoop();
    }

    void setStageVerticalInsets(int topInsetPx, int bottomOverlapPx) {
        if (this.stageTopInsetPx == topInsetPx && this.stageBottomOverlapPx == bottomOverlapPx) return;
        this.stageTopInsetPx = Math.max(0, topInsetPx);
        this.stageBottomOverlapPx = Math.max(0, bottomOverlapPx);
        cachedArcW = 0f;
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
                ? new int[]{0xFFFFFAEB, 0xFF7DD873, 0xFFF5F8E8, 0xFF9BE282}
                : new int[]{0xFF7DD873, 0xFF66C26D, 0xFF9BE282, 0xFF56AB68};
        float cx = treeRect.centerX();
        float topY = treeRect.top + treeRect.height() * (st <= 1 ? 0.46f : 0.30f);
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
            l.sizePx = dp(getContext(), st >= 3 && i % 2 == 0 ? 4.0f : 4.8f);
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

        int[] starColors = {0xFFFFD86B, species.accentColor(), 0xFFFFB74D, 0xFFFCE38A};
        int[] leafColors = {0xFF7BC96F, 0xFF56AB68, 0xFF9DE07A};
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
            p.sizePx = dp(getContext(), p.leaf ? 5.5f : 4.2f);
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
            Context ctx = getContext();
            float visTop = stageTopInsetPx + dp(ctx, 64);
            float visBot = Math.max(visTop + dp(ctx, 140), h - stageBottomOverlapPx - dp(ctx, 4));
            float visH = visBot - visTop;

            float iw = Math.min(w * 0.84f, visH * 1.12f);
            float ih = iw * (512f / 768f);
            float ix = (w - iw) * 0.5f;
            float iy = visBot - ih * 0.95f;
            islandDst.set(ix, iy, ix + iw, iy + ih);

            float islandGroundY = iy + ih * ISLAND_SUMMIT_RATIO;
            float availAbove = Math.max(dp(ctx, 84), islandGroundY - visTop);
            float drawSize = Math.min(
                    Math.min(w * 0.54f, visH * 0.68f),
                    availAbove / (ROOT_Y_RATIO - 0.08f));
            float left = (w - drawSize) * 0.5f;
            float top = islandGroundY - drawSize * ROOT_Y_RATIO;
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

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrameTickMs = System.currentTimeMillis();
        syncAnimationLoop();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeScheduledFrame();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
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

    @Override
    protected void onDraw(Canvas canvas) {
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

        boolean fullIsland = scenicStyle == ScenicStyle.ISLAND_STAGE;
        if (fullIsland) {
            drawScenicBackdrop(canvas, w, h, dark, stageIdx, groundY);
        } else if (scenicStyle == ScenicStyle.SPECIMEN_BADGE || onHero || !compact) {
            boolean ripeTint = scenicStyle == ScenicStyle.SPECIMEN_BADGE && fruitState == FruitState.RIPE;
            if (backdropShader == null || cachedHaloW != w || cachedHaloH != h
                    || cachedHaloDark != dark || (ripeTint && cachedHaloFruit != FruitState.RIPE)
                    || (!ripeTint && cachedHaloFruit == FruitState.RIPE)) {
                cachedHaloW = w;
                cachedHaloH = h;
                cachedHaloDark = dark;
                cachedHaloFruit = ripeTint ? FruitState.RIPE : FruitState.GROWING;
                int centerColor;
                if (onHero) {
                    centerColor = 0x26ffffff;
                } else if (scenicStyle == ScenicStyle.SPECIMEN_BADGE) {
                    centerColor = ripeTint
                            ? (dark ? 0x2AE8BC52 : 0x26F5C451)
                            : (dark ? 0x2268A372 : 0x1A63996A);
                } else {
                    centerColor = dark ? 0x1A6EB87A : 0x1E65A36E;
                }
                int edgeColor = centerColor & 0x00FFFFFF;
                float haloR = scenicStyle == ScenicStyle.SPECIMEN_BADGE
                        ? Math.min(w, h) * 0.45f : drawSize * 0.50f;
                float haloCy = scenicStyle == ScenicStyle.SPECIMEN_BADGE
                        ? h * 0.50f : treeRect.centerY() - drawSize * 0.03f;
                backdropShader = new RadialGradient(
                        cx, haloCy, Math.max(1f, haloR), centerColor, edgeColor, Shader.TileMode.CLAMP);
            }
            float haloR = scenicStyle == ScenicStyle.SPECIMEN_BADGE
                    ? Math.min(w, h) * 0.45f : drawSize * 0.50f;
            float haloCy = scenicStyle == ScenicStyle.SPECIMEN_BADGE
                    ? h * 0.50f : treeRect.centerY() - drawSize * 0.03f;
            haloPaint.setShader(backdropShader);
            canvas.drawCircle(cx, haloCy, haloR, haloPaint);
            haloPaint.setShader(null);
        }

        float pitRx = drawSize * (0.105f + stageIdx * 0.015f);
        float pitRy = drawSize * (0.026f + stageIdx * 0.004f);

        if (fullIsland) {
            OrchardSceneView.drawDirectionalCastShadow(canvas, shadowRect, shadowPaint, cx, groundY,
                    drawSize * (0.16f + stageIdx * 0.026f), drawSize * 0.032f, dark, false);
            OrchardSceneView.drawGroundSoilPit(canvas, shadowRect, soilPaint, cx, groundY, pitRx, pitRy, dark);
        } else {
            // Miniature 2-tone ACNH grassy hillock pad for overview cards & species specimen badges
            float moundRx = drawSize * (0.29f + stageIdx * 0.02f);
            float moundRy = drawSize * 0.068f;
            OrchardSceneView.drawDirectionalCastShadow(canvas, shadowRect, shadowPaint, cx, groundY + moundRy * 0.25f,
                    moundRx * 0.96f, moundRy * 0.85f, dark, onHero);
            soilPaint.setColor(onHero ? 0x664D9C56 : (dark ? 0xFF234D46 : 0xFF69B146));
            shadowRect.set(cx - moundRx, groundY - moundRy * 0.55f, cx + moundRx, groundY + moundRy * 0.95f);
            canvas.drawOval(shadowRect, soilPaint);
            soilPaint.setColor(onHero ? 0x8068BD6E : (dark ? 0xFF2F645B : 0xFF83C95B));
            shadowRect.set(cx - moundRx * 0.82f, groundY - moundRy * 0.48f, cx + moundRx * 0.72f, groundY + moundRy * 0.42f);
            canvas.drawOval(shadowRect, soilPaint);
            OrchardSceneView.drawGroundSoilPit(canvas, shadowRect, soilPaint, cx, groundY, pitRx, pitRy, dark);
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

        boolean nightHarmonic = dark && fullIsland;
        Paint activeTreePaint = nightHarmonic ? nightTreePaint : bitmapPaint;

        canvas.save();
        canvas.scale(intraScale * bounceScaleX, intraScale * bounceScaleY, cx, groundY);

        Bitmap treeBmp = TreeCatalog.bitmap(ctx, species.stageRes()[stageIdx]);
        if (treeBmp != null) {
            canvas.drawBitmap(treeBmp, null, treeRect, activeTreePaint);
        }

        boolean drawFruits = stageIdx == 3
                && (showcaseFruits || fruitState == FruitState.RIPE || fruitState == FruitState.GUARDED || bursting);
        if (drawFruits) {
            drawFruitLayer(canvas, drawSize, nightHarmonic);
        }

        canvas.restore();

        // Foreground grass tufts wrapping the front lip of the mulch pit on the same visual layer
        OrchardSceneView.drawForegroundGrassTufts(canvas, tuftPath, tuftPaint, cx, groundY, pitRx, pitRy, dark);

        if (bursting) {
            drawParticles(canvas);
        }
        if (flutterActive) {
            drawFlutterLeaves(canvas);
        }
    }

    private void drawScenicBackdrop(Canvas canvas, float w, float h, boolean dark, int stageIdx, float groundY) {
        Context ctx = getContext();
        Bitmap hill = TreeCatalog.orchardHill(ctx, dark);
        if (hill != null) {
            OrchardSceneView.computeCenterCropSrc(hill, w, h, bgSrcRect);
            bgDstRect.set(0f, 0f, w, h);
            canvas.drawBitmap(hill, bgSrcRect, bgDstRect, bitmapPaint);
        }

        if (cachedArcW != w || cachedArcH != h) {
            cachedArcW = w;
            cachedArcH = h;
            sunbeamShader = new LinearGradient(0f, 0f, w * 0.72f, h * 0.75f,
                    0x1EFFF4D2, 0x00FFF4D2, Shader.TileMode.CLAMP);
            duskShader = new LinearGradient(0f, 0f, 0f, h * 0.62f,
                    0x1FFF9C58, 0x00FF9C58, Shader.TileMode.CLAMP);
            sunbeamPaint.setShader(sunbeamShader);
            duskPaint.setShader(duskShader);

            float visTop = stageTopInsetPx + dp(ctx, 64);
            float arcR = Math.min(w * 0.27f, Math.max(dp(ctx, 48), (groundY - visTop) * 0.68f));
            float arcCx = w * 0.5f;
            float arcCy = groundY - arcR * 0.30f;
            arcBox.set(arcCx - arcR, arcCy - arcR, arcCx + arcR, arcCy + arcR);
            arcShader = new LinearGradient(arcBox.left, arcBox.bottom, arcBox.right, arcBox.top,
                    0xFF5FB86E, 0xFFE6B83A, Shader.TileMode.CLAMP);
            arcFillPaint.setShader(arcShader);
        }

        if (!dark) {
            float sway = (float) Math.sin(sceneTimeSec * 0.5) * w * 0.020f;
            sunbeamPath.reset();
            sunbeamPath.moveTo(0f, 0f);
            sunbeamPath.lineTo(w * 0.36f + sway, 0f);
            sunbeamPath.lineTo(w * 0.80f + sway, h * 0.78f);
            sunbeamPath.lineTo(w * 0.20f + sway, h * 0.85f);
            sunbeamPath.close();
            canvas.drawPath(sunbeamPath, sunbeamPaint);

            int hour = LocalTime.now().getHour();
            if (hour >= 17 && hour <= 19) {
                canvas.drawRect(0f, 0f, w, h * 0.62f, duskPaint);
            }
        }

        Paint propPaint = dark ? nightTreePaint : bitmapPaint;

        // Subtle morning halo progress arch
        float strokePx = dp(ctx, 4.5f);
        arcTrackPaint.setStrokeWidth(strokePx);
        arcTrackPaint.setColor(dark ? 0x38D4E6D6 : 0x48FFFFFF);
        arcFillPaint.setStrokeWidth(strokePx);
        canvas.drawArc(arcBox, 172f, 196f, false, arcTrackPaint);
        float sweep = Math.max(8f, 196f * Math.max(0f, Math.min(1f, stageProgressArc)));
        canvas.drawArc(arcBox, 172f, sweep, false, arcFillPaint);

        // Tight ground AO right beneath island caramel earth cup (`alpha bounds Y=[0.115..0.953]`)
        float iw = islandDst.width();
        float ih = islandDst.height();
        OrchardSceneView.drawDirectionalCastShadow(canvas, shadowRect, shadowPaint,
                islandDst.centerX(), islandDst.top + ih * 0.94f,
                iw * 0.30f, ih * 0.055f, dark, false);

        Bitmap islandBmp = TreeCatalog.islandStage(ctx);
        if (islandBmp != null) {
            canvas.drawBitmap(islandBmp, null, islandDst, dark ? nightTreePaint : bitmapPaint);
        }

        if (stageIdx <= 1) {
            float propSz = iw * 0.165f;
            float rimY = groundY + dp(ctx, 1);
            Bitmap can = TreeCatalog.propWateringCan(ctx);
            if (can != null) {
                float cxCan = islandDst.left + iw * 0.31f;
                OrchardSceneView.drawDirectionalCastShadow(canvas, shadowRect, shadowPaint, cxCan, rimY,
                        propSz * 0.34f, propSz * 0.07f, dark, false);
                propDst.set(cxCan - propSz * 0.5f, rimY - propSz * 0.88f, cxCan + propSz * 0.5f, rimY + propSz * 0.12f);
                canvas.drawBitmap(can, null, propDst, propPaint);
                OrchardSceneView.drawForegroundGrassTufts(canvas, tuftPath, tuftPaint, cxCan, rimY,
                        propSz * 0.26f, propSz * 0.05f, dark);
            }
            Bitmap sign = TreeCatalog.propSignpost(ctx);
            if (sign != null) {
                float cxSign = islandDst.left + iw * 0.69f;
                OrchardSceneView.drawGroundedSignpost(canvas, sign, propDst, shadowRect, tuftPath,
                        propPaint, shadowPaint, soilPaint, tuftPaint,
                        cxSign, rimY, propSz, dark);
            }
        }

        if (!RedeemUi.reducedMotion(ctx)) {
            for (int i = 0; i < STAGE_MOTE_COUNT; i++) {
                float mx = ((i * 0.14f + 0.08f + sceneTimeSec * (0.006f + (i % 3) * 0.002f)) % 1.02f) * w;
                float my = (0.18f + (i % 4) * 0.15f + (float) Math.sin(sceneTimeSec * 0.9 + i) * 0.02f) * h;
                float pulse = 0.45f + 0.55f * (float) Math.sin(sceneTimeSec * (dark ? 2.1f : 1.3f) + i * 1.1f);
                float r = dp(ctx, 2.0f + (i % 2) * 0.8f);
                if (dark) {
                    fruitGlowPaint.setAlpha((int) (135 * pulse));
                    canvas.save();
                    canvas.translate(mx, my);
                    canvas.scale(r * 3.0f, r * 3.0f);
                    canvas.drawCircle(0f, 0f, 1f, fruitGlowPaint);
                    canvas.restore();
                    motePaint.setColor(((int) (235 * pulse) << 24) | 0xFFEE88);
                    canvas.drawCircle(mx, my, r * 0.82f, motePaint);
                } else {
                    motePaint.setColor(((int) (90 * pulse) << 24) | 0xFFF7D6);
                    canvas.drawCircle(mx, my, r * 0.72f, motePaint);
                }
            }
        }
    }

    private void drawFlutterLeaves(Canvas canvas) {
        for (int i = 0; i < FLUTTER_COUNT; i++) {
            FlutterLeaf l = flutterLeaves[i];
            if (!l.active) continue;
            float life = l.ageSec / l.maxSec;
            int alpha = Math.max(0, Math.min(255, (int) (240f * (1f - life * life))));
            particlePaint.setColor((l.color & 0x00FFFFFF) | (alpha << 24));
            canvas.save();
            canvas.translate(l.x, l.y);
            canvas.rotate(l.rot);
            particleRect.set(-l.sizePx, -l.sizePx * 0.52f, l.sizePx, l.sizePx * 0.52f);
            canvas.drawOval(particleRect, particlePaint);
            canvas.restore();
        }
    }

    private void drawFruitLayer(Canvas canvas, float drawSize, boolean nightHarmonic) {
        Bitmap fruitBmp = TreeCatalog.bitmap(getContext(), species.fruitRes());
        if (fruitBmp == null) return;

        TreeCatalog.FruitAnchor[] anchors = species.anchors();
        long now = animTimeMs == 0L ? System.currentTimeMillis() : animTimeMs;
        float timeSec = (now % 60_000L) / 1000f;
        boolean reduced = RedeemUi.reducedMotion(getContext());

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
                if (localMs >= FRUIT_FLY_DURATION_MS) {
                    continue;
                }
                if (localMs > 0f) {
                    float t = localMs / (float) FRUIT_FLY_DURATION_MS;
                    float arcLift = drawSize * 0.24f * (float) Math.sin(t * Math.PI * 0.72f);
                    float driftX = (anchor.xRatio() - 0.5f) * drawSize * 0.48f * t;
                    offsetX = driftX;
                    offsetY = -arcLift - drawSize * 0.14f * t * t;
                    scale = t < 0.25f ? (1f + 0.18f * (t / 0.25f)) : Math.max(0.22f, 1.18f - 0.96f * ((t - 0.25f) / 0.75f));
                    rot += (i % 2 == 0 ? 18f : -18f) * t;
                    alpha = Math.max(0, Math.min(255, (int) (255f * (1f - Math.pow(t, 1.7)))));
                }
            } else if (!showcaseMode && fruitState == FruitState.RIPE && !reduced) {
                float wave = (float) Math.sin(timeSec * 2.8 + i * 0.7);
                float pulse = 0.5f + 0.5f * wave;
                scale = 1f + 0.04f * pulse;
                rot += 2.4f * (float) Math.sin(timeSec * 2.2 + i * 1.1);

                float glowR = baseSize * (0.78f + 0.10f * pulse);
                int glowAlpha = (int) (0x55 * (0.65f + 0.35f * pulse));
                fruitGlowPaint.setAlpha(glowAlpha);
                canvas.save();
                canvas.translate(fx, fy);
                canvas.scale(glowR, glowR);
                canvas.drawCircle(0f, 0f, 1f, fruitGlowPaint);
                canvas.restore();
            }

            float half = (baseSize * scale) * 0.5f;
            float cx = fx + offsetX;
            float cy = fy + offsetY;
            fruitDst.set(cx - half, cy - half, cx + half, cy + half);

            canvas.save();
            canvas.rotate(rot, cx, cy);
            Paint paint;
            if (!bursting && fruitState == FruitState.GUARDED) {
                paint = fruitGuardedPaint;
            } else if (nightHarmonic) {
                nightFruitPaint.setAlpha(alpha);
                paint = nightFruitPaint;
            } else {
                bitmapPaint.setAlpha(alpha);
                paint = bitmapPaint;
            }
            canvas.drawBitmap(fruitBmp, null, fruitDst, paint);
            bitmapPaint.setAlpha(255);
            nightFruitPaint.setAlpha(255);
            canvas.restore();
        }
    }

    private void drawParticles(Canvas canvas) {
        long now = animTimeMs == 0L ? System.currentTimeMillis() : animTimeMs;
        float gravity = Math.max(1f, treeRect.height()) * 0.65f;
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            float localMs = (now - burstStartMs) - p.delayMs;
            if (localMs <= 0f || localMs >= 640f) continue;
            float t = localMs / 1000f;
            float life = localMs / 640f;
            float px = p.x0 + p.vx * t;
            float py = p.y0 + p.vy * t + 0.5f * gravity * t * t;
            int alpha = Math.max(0, Math.min(255, (int) (255f * (1f - life * life))));

            particlePaint.setColor((p.color & 0x00FFFFFF) | (alpha << 24));
            canvas.save();
            canvas.translate(px, py);
            canvas.rotate(p.rot0 + p.rotSpeed * t);
            if (p.leaf) {
                particleRect.set(-p.sizePx, -p.sizePx * 0.52f, p.sizePx, p.sizePx * 0.52f);
                canvas.drawOval(particleRect, particlePaint);
            } else {
                canvas.drawCircle(0f, 0f, p.sizePx * (1f - 0.3f * life), particlePaint);
            }
            canvas.restore();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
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
