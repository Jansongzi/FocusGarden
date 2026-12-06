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
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Full-bleed Studio Ghibli-inspired hillside orchard scene view that plants
 * live active abstinence saplings/trees alongside permanently harvested orchard trees,
 * rendered with daytime sunbeams, dusk glow, nocturnal fireflies, and interactive breeze leaves.
 */
final class OrchardSceneView extends View {
    record PlantedTree(String speciesId, float progress, AbstinenceTreeView.FruitState fruitState,
                       boolean harvestedPermanent) {}

    private record Slot(float xRatio, float groundYRatio, float heightScale, boolean foreground) {}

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

    private static final float ROOT_Y_RATIO = 0.891f;
    private static final float SIGN_ROOT_RATIO = 0.844f;

    private static final Slot[] SLOTS_1 = {
            new Slot(0.50f, 0.84f, 0.56f, true)
    };

    private static final Slot[] SLOTS_2 = {
            new Slot(0.36f, 0.83f, 0.50f, true),
            new Slot(0.64f, 0.79f, 0.48f, true)
    };

    private static final Slot[] SLOTS_3 = {
            new Slot(0.50f, 0.72f, 0.45f, false),
            new Slot(0.31f, 0.84f, 0.49f, true),
            new Slot(0.69f, 0.83f, 0.48f, true)
    };

    private static final Comparator<PlacedSlot> BY_DEPTH =
            (a, b) -> Float.compare(a.groundYRatio, b.groundYRatio);

    private static final int MOTE_COUNT = 5;
    private static final int BREEZE_COUNT = 6;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint treePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint nightTreePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint nightFruitPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunbeamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint duskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint soilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tuftPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint motePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint leafPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static final Shader UNIT_DAY_SHADOW_SHADER = new RadialGradient(
            0f, 0f, 1f,
            new int[]{0x4416451E, 0x2416451E, 0x0016451E},
            new float[]{0f, 0.56f, 1f},
            Shader.TileMode.CLAMP);
    private static final Shader UNIT_HERO_SHADOW_SHADER = new RadialGradient(
            0f, 0f, 1f,
            new int[]{0x380E2B1A, 0x1D0E2B1A, 0x000E2B1A},
            new float[]{0f, 0.56f, 1f},
            Shader.TileMode.CLAMP);
    private static final Shader UNIT_NIGHT_SHADOW_SHADER = new RadialGradient(
            0f, 0f, 1f,
            new int[]{0x7404101A, 0x4204101A, 0x0004101A},
            new float[]{0f, 0.56f, 1f},
            Shader.TileMode.CLAMP);
    private static final Shader UNIT_SOIL_DAY_SHADER = new RadialGradient(
            0f, 0f, 1f,
            new int[]{0xDD6C4B2C, 0x998E6942, 0x008E6942},
            new float[]{0f, 0.56f, 1f},
            Shader.TileMode.CLAMP);
    private static final Shader UNIT_SOIL_NIGHT_SHADER = new RadialGradient(
            0f, 0f, 1f,
            new int[]{0xDD28221B, 0x993D342A, 0x003D342A},
            new float[]{0f, 0.56f, 1f},
            Shader.TileMode.CLAMP);

    private final Shader unitGlowShader = new RadialGradient(
            0f, 0f, 1f, 0xFFFFE57F, 0x00FFE57F, Shader.TileMode.CLAMP);

    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF treeDst = new RectF();
    private final RectF fruitDst = new RectF();
    private final RectF propDst = new RectF();
    private final RectF shadowRect = new RectF();
    private final RectF leafRect = new RectF();
    private final Path beamPath = new Path();
    private final Path tuftPath = new Path();

    private final List<PlacedSlot> placed = new ArrayList<>();
    private final List<PlantedTree> lastActiveSnapshot = new ArrayList<>();
    private final AtmosphericMote[] motes = new AtmosphericMote[MOTE_COUNT];
    private final BreezeLeaf[] breezeLeaves = new BreezeLeaf[BREEZE_COUNT];

    private int lastTotalHarvested = -1;
    private int activeCount;
    private int harvestedTotal;
    private Runnable onTap;
    private boolean downInside;

    private float cachedBeamW;
    private float cachedBeamH;
    private Shader sunbeamShader;
    private Shader duskShader;

    private boolean frameScheduled;
    private long lastTickMs;
    private float sceneTimeSec;

    private final Choreographer.FrameCallback frameCallback = frameTimeNanos -> {
        frameScheduled = false;
        if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
        long now = System.currentTimeMillis();
        float dt = lastTickMs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastTickMs) / 1000f));
        lastTickMs = now;
        sceneTimeSec += dt;
        advanceBreezeLeaves(dt);
        invalidate();
        syncAnimationLoop();
    };

    OrchardSceneView(Context context) {
        super(context);
        setWillNotDraw(false);
        nightTreePaint.setColorFilter(new LightingColorFilter(0xFF9EBDC7, 0x000A141C));
        nightFruitPaint.setColorFilter(new LightingColorFilter(0xFFE2D8BE, 0x00121006));
        glowPaint.setShader(unitGlowShader);

        for (int i = 0; i < MOTE_COUNT; i++) {
            AtmosphericMote m = new AtmosphericMote();
            m.xRatio = (i * 0.11f + 0.07f) % 0.94f;
            m.yRatio = 0.24f + ((i * 37) % 58) * 0.01f;
            m.speedX = 0.006f + (i % 3) * 0.003f;
            m.driftAmpY = 0.018f + (i % 4) * 0.005f;
            m.phase = i * 0.85f;
            m.sizeDp = 1.9f + (i % 3) * 0.9f;
            motes[i] = m;
        }
        for (int i = 0; i < BREEZE_COUNT; i++) {
            breezeLeaves[i] = new BreezeLeaf();
        }
    }

    void setOnTap(Runnable listener) {
        this.onTap = listener;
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
        activeCount = visibleCount;
        harvestedTotal = 0;

        placed.clear();
        if (visibleCount > 0) {
            Slot[] slots = visibleCount == 1 ? SLOTS_1 : (visibleCount == 2 ? SLOTS_2 : SLOTS_3);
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
        invalidate();
        syncAnimationLoop();
    }

    void playBreezeBurst() {
        if (RedeemUi.reducedMotion(getContext())) return;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        int[] leafColors = {0xFF7ED974, 0xFF9EE484, 0xFFFFF8DF, 0xFF66C26D};
        for (int i = 0; i < BREEZE_COUNT; i++) {
            BreezeLeaf l = breezeLeaves[i];
            l.active = true;
            l.x = w * (0.28f + 0.56f * ((i * 0.29f) % 1f));
            l.y = h * (0.36f + 0.24f * ((i % 3) * 0.5f));
            l.vx = dp(getContext(), 28f + (i % 3) * 14f);
            l.vy = dp(getContext(), 12f + (i % 2) * 8f);
            l.rot = (i * 42f) % 360f;
            l.rotSpeed = (i % 2 == 0 ? 110f : -95f);
            l.ageSec = 0f;
            l.maxSec = 1.45f + (i % 3) * 0.25f;
            l.sizePx = dp(getContext(), i % 3 == 2 ? 3.8f : 4.6f);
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

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastTickMs = System.currentTimeMillis();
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

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        boolean dark = isDark();
        Context ctx = getContext();

        // 1. Center-cropped ACNH Day / Moonlit Night meadow hillside backdrop
        Bitmap hill = TreeCatalog.orchardHill(ctx, dark);
        if (hill != null) {
            computeCenterCropSrc(hill, w, h, srcRect);
            dstRect.set(0f, 0f, w, h);
            canvas.drawBitmap(hill, srcRect, dstRect, bgPaint);
        }

        // 2. Dynamic daytime sunbeams, dusk peach tint, or night soft atmospheric veil
        drawAtmosphereOverlay(canvas, w, h, dark);

        // 3. Empty orchard story vignette (props are already baked coherently into the cozy cottage courtyard)
        if (placed.isEmpty()) {
            drawEmptyGardenSpot(canvas, w, h, dark);
        }

        // 4. Depth-sorted planted 3D clay trees
        Paint activeTreePaint = dark ? nightTreePaint : treePaint;
        Paint activeFruitPaint = dark ? nightFruitPaint : treePaint;
        boolean reduced = RedeemUi.reducedMotion(ctx);
        for (int i = 0; i < placed.size(); i++) {
            PlacedSlot slot = placed.get(i);
            drawPlantedTree(canvas, w, h, slot, dark, activeTreePaint, activeFruitPaint, reduced);
        }

        // 5. Drifting pollen (day) or glowing fireflies (night) & touch breeze leaves
        drawMotes(canvas, w, h, dark);
        drawBreezeLeaves(canvas);
    }

    private void drawAtmosphereOverlay(Canvas canvas, float w, float h, boolean dark) {
        if (w != cachedBeamW || h != cachedBeamH) {
            cachedBeamW = w;
            cachedBeamH = h;
            sunbeamShader = new LinearGradient(0f, 0f, w * 0.72f, h * 0.78f,
                    0x1EFFF4D2, 0x00FFF4D2, Shader.TileMode.CLAMP);
            duskShader = new LinearGradient(0f, 0f, 0f, h * 0.65f,
                    0x1FFF9C58, 0x00FF9C58, Shader.TileMode.CLAMP);
            sunbeamPaint.setShader(sunbeamShader);
            duskPaint.setShader(duskShader);
        }
        if (!dark) {
            float sway = (float) Math.sin(sceneTimeSec * 0.45) * w * 0.020f;
            beamPath.reset();
            beamPath.moveTo(0f, 0f);
            beamPath.lineTo(w * 0.38f + sway, 0f);
            beamPath.lineTo(w * 0.82f + sway, h * 0.82f);
            beamPath.lineTo(w * 0.22f + sway, h * 0.88f);
            beamPath.close();
            canvas.drawPath(beamPath, sunbeamPaint);

            int hour = LocalTime.now().getHour();
            if (hour >= 17 && hour <= 19) {
                canvas.drawRect(0f, 0f, w, h * 0.65f, duskPaint);
            }
        }
    }

    private void drawEmptyGardenSpot(Canvas canvas, float w, float h, boolean dark) {
        // Cozy ACNH tilled seed-planting plot on the center clearing lawn
        float cx = w * 0.50f;
        float cy = h * 0.815f;
        float rx = h * 0.068f;
        float ry = h * 0.022f;
        drawDirectionalCastShadow(canvas, shadowRect, shadowPaint, cx, cy, rx * 1.12f, ry * 1.08f, dark, false);
        drawGroundSoilPit(canvas, shadowRect, soilPaint, cx, cy, rx, ry, dark);
        // Plump golden-caramel seed tucked in center mulch, ready to sprout
        soilPaint.setColor(dark ? 0xFFB88850 : 0xFFD9A668);
        shadowRect.set(cx - rx * 0.19f, cy - ry * 0.34f, cx + rx * 0.19f, cy + ry * 0.22f);
        canvas.drawOval(shadowRect, soilPaint);
        soilPaint.setColor(dark ? 0x55FFFBEB : 0x88FFFBEB);
        shadowRect.set(cx - rx * 0.09f, cy - ry * 0.24f, cx + rx * 0.03f, cy - ry * 0.06f);
        canvas.drawOval(shadowRect, soilPaint);
        drawForegroundGrassTufts(canvas, tuftPath, tuftPaint, cx, cy, rx * 0.54f, ry * 0.62f, dark);
    }

    private void drawPlantedTree(Canvas canvas, float w, float h, PlacedSlot slot, boolean dark,
                                 Paint activeTreePaint, Paint activeFruitPaint, boolean reduced) {
        Context ctx = getContext();
        float drawSize = h * slot.heightScale;
        float cx = w * slot.xRatio;
        float groundY = h * slot.groundYRatio;
        float swayDeg = reduced ? 0f : (float) Math.sin(sceneTimeSec * 1.3 + slot.swayPhase) * 1.1f;

        float pitRx = drawSize * (0.10f + slot.stageIdx * 0.015f);
        float pitRy = drawSize * (0.025f + slot.stageIdx * 0.004f);

        // 1. Directional upper-left cast shadow & trunk base ambient occlusion
        drawDirectionalCastShadow(canvas, shadowRect, shadowPaint, cx, groundY,
                drawSize * (0.16f + slot.stageIdx * 0.026f), drawSize * 0.032f, dark, false);

        // 2. Tilled soil collar & darker mulch pit on the ACNH grass plane
        drawGroundSoilPit(canvas, shadowRect, soilPaint, cx, groundY, pitRx, pitRy, dark);

        float left = cx - drawSize * 0.5f;
        // Seat the bare-root bark bottom cleanly inside the dark soil pit center
        float top = groundY + pitRy * 0.14f - drawSize * ROOT_Y_RATIO;
        treeDst.set(left, top, left + drawSize, top + drawSize);

        // 3. Bare-root trunk + matte leaves + anchored fruits
        canvas.save();
        canvas.rotate(swayDeg, cx, groundY);
        Bitmap treeBmp = TreeCatalog.bitmap(ctx, slot.species.stageRes()[slot.stageIdx]);
        if (treeBmp != null) {
            canvas.drawBitmap(treeBmp, null, treeDst, activeTreePaint);
        }

        if (slot.showFruits) {
            Bitmap fruitBmp = TreeCatalog.bitmap(ctx, slot.species.fruitRes());
            if (fruitBmp != null) {
                TreeCatalog.FruitAnchor[] anchors = slot.species.anchors();
                for (int i = 0; i < anchors.length; i++) {
                    TreeCatalog.FruitAnchor a = anchors[i];
                    float fx = left + a.xRatio() * drawSize;
                    float fy = top + a.yRatio() * drawSize;
                    float fSize = drawSize * a.scale();
                    if (slot.ripe && !reduced) {
                        float pulse = 0.5f + 0.5f * (float) Math.sin(sceneTimeSec * 2.8 + i * 0.8);
                        float glowR = fSize * (0.76f + 0.12f * pulse);
                        glowPaint.setAlpha((int) (0x4D * (0.65f + 0.35f * pulse)));
                        canvas.save();
                        canvas.translate(fx, fy);
                        canvas.scale(glowR, glowR);
                        canvas.drawCircle(0f, 0f, 1f, glowPaint);
                        canvas.restore();
                    }
                    float half = fSize * 0.5f;
                    fruitDst.set(fx - half, fy - half, fx + half, fy + half);
                    canvas.save();
                    canvas.rotate(a.rotDeg(), fx, fy);
                    if (slot.guarded) activeFruitPaint.setAlpha(135);
                    canvas.drawBitmap(fruitBmp, null, fruitDst, activeFruitPaint);
                    activeFruitPaint.setAlpha(255);
                    canvas.restore();
                }
            }
        }
        canvas.restore();

        // 4. Foreground grass blades hugging the front soil edge
        drawForegroundGrassTufts(canvas, tuftPath, tuftPaint, cx, groundY, pitRx, pitRy, dark);
    }

    /** Soft upper-left cast shadow plus tight contact occlusion around the root base. */
    static void drawDirectionalCastShadow(Canvas canvas, RectF rect, Paint paint,
                                          float cx, float groundY, float rx, float ry,
                                          boolean dark, boolean softOnHero) {
        Shader sh = softOnHero ? UNIT_HERO_SHADOW_SHADER : (dark ? UNIT_NIGHT_SHADOW_SHADER : UNIT_DAY_SHADOW_SHADER);
        paint.setShader(sh);
        drawSoftRadialEllipse(canvas, paint, cx + rx * 0.24f, groundY + ry * 0.28f, rx * 1.04f, ry * 0.88f);
        drawSoftRadialEllipse(canvas, paint, cx + rx * 0.02f, groundY + ry * 0.10f, rx * 0.56f, ry * 0.56f);
        paint.setShader(null);
    }

    /** Feathered warm tilled earth rim + dark inner mulch fading softly into grass. */
    static void drawGroundSoilPit(Canvas canvas, RectF rect, Paint paint,
                                  float cx, float groundY, float pitRx, float pitRy, boolean dark) {
        paint.setShader(dark ? UNIT_SOIL_NIGHT_SHADER : UNIT_SOIL_DAY_SHADER);
        drawSoftRadialEllipse(canvas, paint, cx, groundY + pitRy * 0.12f, pitRx * 1.18f, pitRy * 1.06f);
        paint.setShader(null);
    }

    private static void drawSoftRadialEllipse(Canvas canvas, Paint paint,
                                              float cx, float cy, float rx, float ry) {
        if (rx <= 0.5f || ry <= 0.5f) return;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(rx, ry);
        canvas.drawCircle(0f, 0f, 1f, paint);
        canvas.restore();
    }

    /** Crisp 2-tone ACNH foreground grass tufts wrapping the front lip of the planting pit. */
    static void drawForegroundGrassTufts(Canvas canvas, Path path, Paint paint,
                                         float cx, float groundY, float pitRx, float pitRy, boolean dark) {
        float h = Math.max(pitRy * 2.1f, pitRx * 0.36f);
        float spread = pitRx * 0.74f;
        float lipY = groundY + pitRy * 0.52f;

        // Back shadow blade tone
        paint.setColor(dark ? 0xFF1F4240 : 0xFF4F8E31);
        drawGrassCluster(canvas, path, paint, cx - spread * 0.86f, lipY, h * 0.85f, -0.35f);
        drawGrassCluster(canvas, path, paint, cx + spread * 0.82f, lipY - pitRy * 0.08f, h * 0.82f, 0.32f);

        // Front sunlit blade tone
        paint.setColor(dark ? 0xFF2B5A56 : 0xFF68AD42);
        drawGrassCluster(canvas, path, paint, cx - spread * 0.70f, lipY + pitRy * 0.08f, h, -0.18f);
        drawGrassCluster(canvas, path, paint, cx + spread * 0.66f, lipY + pitRy * 0.06f, h * 0.94f, 0.16f);
        drawGrassCluster(canvas, path, paint, cx - pitRx * 0.10f, lipY + pitRy * 0.24f, h * 0.66f, 0.05f);
    }

    private static void drawGrassCluster(Canvas canvas, Path path, Paint paint,
                                         float bx, float by, float size, float lean) {
        float tipX = bx + size * (0.28f + lean * 0.55f);
        float tipY = by - size;
        path.reset();
        path.moveTo(bx - size * 0.28f, by);
        path.quadTo(bx - size * 0.08f + lean * size * 0.35f, by - size * 0.64f, tipX, tipY);
        path.quadTo(bx + size * 0.22f, by - size * 0.36f, bx + size * 0.32f, by);
        path.close();
        canvas.drawPath(path, paint);
    }

    /** Plants the wooden signpost stake into the grass with directional shadow, mulch collar & front tufts. */
    static void drawGroundedSignpost(Canvas canvas, Bitmap sign, RectF propDst, RectF shadowRect, Path tuftPath,
                                     Paint propPaint, Paint shadowPaint, Paint soilPaint, Paint tuftPaint,
                                     float cx, float gy, float propSz, boolean dark) {
        drawDirectionalCastShadow(canvas, shadowRect, shadowPaint, cx, gy,
                propSz * 0.24f, propSz * 0.06f, dark, false);
        float pitRx = propSz * 0.13f;
        float pitRy = propSz * 0.036f;
        drawGroundSoilPit(canvas, shadowRect, soilPaint, cx, gy, pitRx, pitRy, dark);
        propDst.set(cx - propSz * 0.50f, gy - propSz * SIGN_ROOT_RATIO,
                cx + propSz * 0.50f, gy + propSz * (1f - SIGN_ROOT_RATIO));
        canvas.drawBitmap(sign, null, propDst, propPaint);
        drawForegroundGrassTufts(canvas, tuftPath, tuftPaint, cx, gy, pitRx * 1.15f, pitRy * 1.1f, dark);
    }

    private void drawMotes(Canvas canvas, float w, float h, boolean dark) {
        if (RedeemUi.reducedMotion(getContext())) return;
        for (int i = 0; i < MOTE_COUNT; i++) {
            AtmosphericMote m = motes[i];
            float mx = ((m.xRatio + sceneTimeSec * m.speedX) % 1.04f) * w;
            float my = (m.yRatio + (float) Math.sin(sceneTimeSec * 0.9 + m.phase) * m.driftAmpY) * h;
            float r = dp(getContext(), m.sizeDp);
            float pulse = 0.45f + 0.55f * (float) Math.sin(sceneTimeSec * (dark ? 2.1f : 1.4f) + m.phase * 1.3f);
            if (dark) {
                // Warm golden firefly + halo
                glowPaint.setAlpha((int) (130 * pulse));
                canvas.save();
                canvas.translate(mx, my);
                canvas.scale(r * 3.1f, r * 3.1f);
                canvas.drawCircle(0f, 0f, 1f, glowPaint);
                canvas.restore();

                motePaint.setColor(((int) (235 * pulse) << 24) | 0xFFEE88);
                canvas.drawCircle(mx, my, r * 0.85f, motePaint);
            } else {
                // Soft sunlit pollen dust mote
                motePaint.setColor(((int) (95 * pulse) << 24) | 0xFFF7D6);
                canvas.drawCircle(mx, my, r * 0.72f, motePaint);
            }
        }
    }

    private void drawBreezeLeaves(Canvas canvas) {
        for (int i = 0; i < BREEZE_COUNT; i++) {
            BreezeLeaf l = breezeLeaves[i];
            if (!l.active) continue;
            float life = l.ageSec / l.maxSec;
            int alpha = Math.max(0, Math.min(255, (int) (235f * (1f - life * life))));
            leafPaint.setColor((l.color & 0x00FFFFFF) | (alpha << 24));
            canvas.save();
            canvas.translate(l.x, l.y);
            canvas.rotate(l.rot);
            leafRect.set(-l.sizePx, -l.sizePx * 0.52f, l.sizePx, l.sizePx * 0.52f);
            canvas.drawOval(leafRect, leafPaint);
            canvas.restore();
        }
    }

    static void computeCenterCropSrc(Bitmap bmp, float targetW, float targetH, Rect out) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        float srcRatio = bw / (float) bh;
        float dstRatio = targetW / targetH;
        if (dstRatio > srcRatio) {
            int cropH = Math.max(1, Math.round(bw / dstRatio));
            // Frame morning sky/moon, cottage roof, bistro string lights, flower cart & center lawn cleanly
            int top = Math.max(0, Math.round((bh - cropH) * 0.62f));
            out.set(0, top, bw, Math.min(bh, top + cropH));
        } else {
            int cropW = Math.max(1, Math.round(bh * dstRatio));
            int left = Math.max(0, (bw - cropW) / 2);
            out.set(left, 0, Math.min(bw, left + cropW), bh);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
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
            boolean ok = downInside && event.getX() >= 0f && event.getX() <= getWidth()
                    && event.getY() >= 0f && event.getY() <= getHeight();
            downInside = false;
            if (ok) {
                playBreezeBurst();
                if (onTap != null) onTap.run();
                return true;
            }
        }
        return false;
    }
}
