package com.focusgarden.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * Shared full-screen hand-illustrated orchard backdrop for Focus, Purpose, and Early Sleep lock
 * pages. Renders dynamic DAWN / DAY / DUSK / NIGHT scenes with zero per-frame allocations,
 * respects FocusState.orchardGardener and FocusState.gardenerCompanion, and stays strictly
 * non-interactive.
 */
final class OrchardLockBackdropView extends View {
    enum Mode { FOCUS, PURPOSE, SLEEP }

    private static final long FRAME_INTERVAL_MS = 42L;
    private static final long PHASE_FADE_MS = 900L;
    private static final long TIME_CHECK_INTERVAL_MS = 30_000L;
    private static final long PAGE_FLIP_CYCLE_MS = 30_000L;
    private static final long PAGE_FLIP_DURATION_MS = 950L;

    private static final LightingColorFilter NIGHT_TINT =
            new LightingColorFilter(0xFFD5DED9, 0x000A1111);
    private static final LightingColorFilter DUSK_TINT =
            new LightingColorFilter(0xFFF3E2D0, 0x000A0602);
    private static final LightingColorFilter SLEEP_DIM_TINT =
            new LightingColorFilter(0xFFBFCBC8, 0x0005090B);

    private static final float[][] STAR_SPECS = {
            {0.31f, 0.065f, 1.0f, 0.2f},
            {0.68f, 0.095f, 0.85f, 1.9f},
            {0.26f, 0.175f, 0.72f, 3.4f},
            {0.21f, 0.265f, 0.76f, 0.9f},
            {0.915f, 0.265f, 0.80f, 2.7f},
            {0.76f, 0.145f, 0.65f, 4.1f},
            {0.11f, 0.315f, 0.58f, 5.0f},
            {0.84f, 0.335f, 0.58f, 1.3f}
    };

    private static final float[][] FIREFLY_SPECS = {
            {0.38f, 0.72f, 0.0f, 0.9f},
            {0.44f, 0.66f, 1.7f, 0.75f},
            {0.52f, 0.75f, 3.1f, 0.85f},
            {0.41f, 0.52f, 4.2f, 0.65f},
            {0.56f, 0.58f, 2.4f, 0.70f},
            {0.78f, 0.64f, 5.0f, 0.60f},
            {0.30f, 0.80f, 0.8f, 0.70f}
    };

    private final OrchardAppleTree tree = new OrchardAppleTree();
    private final Paint paper = new Paint();
    private int poseId;
    private Bitmap pose;

    private static final float[][] DAISY_SPECS = {
            {0.075f, 0.93f, 0.95f},
            {0.135f, 0.96f, 0.72f},
            {0.26f, 0.95f, 0.78f},
            {0.36f, 0.945f, 0.66f},
            {0.58f, 0.97f, 0.62f},
            {0.855f, 0.95f, 0.82f},
            {0.915f, 0.905f, 0.95f},
            {0.96f, 0.96f, 0.74f}
    };

    private final FocusState state;
    private final Mode mode;
    private final float dp;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spritePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint erasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path subPath = new Path();
    private final RectF rect = new RectF();
    private final RectF subRect = new RectF();

    private OrchardLockTime.Phase currentPhase;
    private OrchardLockTime.Palette fromPalette;
    private OrchardLockTime.Palette targetPalette;
    private OrchardLockTime.Palette activePalette;
    private long fadeStartMs;
    private boolean fading;
    private long lastTimeCheckMs;

    private float sceneTopPx = -1f;
    private float sceneBottomPx = -1f;
    private float headerBottomPx = -1f;
    private boolean running = true;
    private boolean resting;
    private boolean dimmed;
    private long elapsedMs;
    private Runnable onPaletteChanged;

    private boolean windowFocused = true;
    private boolean ticking;
    private long animStartMs = SystemClock.uptimeMillis();
    private long nextBlinkMs = SystemClock.uptimeMillis() + 5600L;
    private long blinkEndMs;

    private int cachedW;
    private int cachedH;
    private int cachedSkyTop;
    private int cachedSkyBottom;
    private float cachedSkyBottomY;
    private Shader skyShader;
    private float cachedLanternX = -1f;
    private float cachedLanternY = -1f;
    private float cachedLanternR = -1f;
    private Shader lanternShader;
    private float cachedSunX = -1f;
    private float cachedSunY = -1f;
    private float cachedSunR = -1f;
    private int cachedSunColor;
    private Shader sunShader;
    private long elapsedSampleAt = SystemClock.uptimeMillis();

    private final Runnable frameTick = new Runnable() {
        @Override public void run() {
            ticking = false;
            if (!shouldAnimate()) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastTimeCheckMs >= TIME_CHECK_INTERVAL_MS) {
                refreshTime();
            }
            if (fading) {
                float p = Math.min(1f, (now - fadeStartMs) / (float) PHASE_FADE_MS);
                activePalette = OrchardLockTime.blend(fromPalette, targetPalette, p);
                if (p >= 1f) {
                    fading = false;
                    activePalette = targetPalette;
                }
                if (onPaletteChanged != null) onPaletteChanged.run();
            }
            if (now >= nextBlinkMs) {
                blinkEndMs = now + 150L;
                long jitter = 5200L + ((now * 31L) % 3600L);
                nextBlinkMs = now + jitter;
            }
            invalidate();
            scheduleFrame();
        }
    };

    OrchardLockBackdropView(Context context, FocusState state, Mode mode) {
        super(context);
        this.state = state;
        this.mode = mode;
        this.dp = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        erasePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));

        currentPhase = OrchardLockTime.currentPhase();
        targetPalette = OrchardLockTime.paletteFor(currentPhase);
        fromPalette = targetPalette;
        activePalette = targetPalette;
        lastTimeCheckMs = SystemClock.uptimeMillis();
    }

    void setOnPaletteChanged(Runnable callback) {
        this.onPaletteChanged = callback;
    }

    OrchardLockTime.Palette palette() {
        return activePalette;
    }

    OrchardLockTime.Phase phase() {
        return currentPhase;
    }

    void setHeaderBottom(float px) {
        if (Math.abs(headerBottomPx - px) > 1f) {
            headerBottomPx = px;
            invalidate();
        }
    }

    void setSceneBand(float topPx, float bottomPx) {
        if (Math.abs(sceneTopPx - topPx) > 1f || Math.abs(sceneBottomPx - bottomPx) > 1f) {
            sceneTopPx = topPx;
            sceneBottomPx = bottomPx;
            invalidate();
        }
    }

    void setModeState(boolean running, boolean resting, long elapsedMs) {
        boolean changed = this.running != running || this.resting != resting;
        this.running = running;
        this.resting = resting;
        if (this.elapsedMs != elapsedMs || changed) elapsedSampleAt = SystemClock.uptimeMillis();
        this.elapsedMs = elapsedMs;
        if (changed) invalidate();
    }

    void setDimmed(boolean dimmed) {
        if (this.dimmed != dimmed) {
            this.dimmed = dimmed;
            invalidate();
        }
    }

    void refreshTime() {
        long now = SystemClock.uptimeMillis();
        lastTimeCheckMs = now;
        OrchardLockTime.Phase next = OrchardLockTime.currentPhase();
        if (next == currentPhase) return;
        currentPhase = next;
        OrchardLockTime.Palette nextPalette = OrchardLockTime.paletteFor(next);
        boolean animate = !RedeemUi.reducedMotion(getContext()) && isAttachedToWindow() && getVisibility() == VISIBLE;
        if (animate) {
            fromPalette = activePalette;
            targetPalette = nextPalette;
            fadeStartMs = now;
            fading = true;
            scheduleFrame();
        } else {
            fading = false;
            fromPalette = nextPalette;
            targetPalette = nextPalette;
            activePalette = nextPalette;
            if (onPaletteChanged != null) onPaletteChanged.run();
            invalidate();
        }
    }

    private boolean shouldAnimate() {
        return isAttachedToWindow() && getVisibility() == VISIBLE && windowFocused
                && !RedeemUi.reducedMotion(getContext());
    }

    private void scheduleFrame() {
        if (!ticking && shouldAnimate()) {
            ticking = true;
            postDelayed(frameTick, FRAME_INTERVAL_MS);
        }
    }

    private void stopFrames() {
        if (ticking) {
            ticking = false;
            removeCallbacks(frameTick);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refreshTime();
        scheduleFrame();
    }

    @Override protected void onDetachedFromWindow() {
        stopFrames();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            refreshTime();
            scheduleFrame();
        } else {
            stopFrames();
        }
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        this.windowFocused = hasWindowFocus;
        if (hasWindowFocus) {
            refreshTime();
            scheduleFrame();
        } else {
            stopFrames();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        OrchardLockTime.Palette pal = activePalette;
        float tSec = RedeemUi.reducedMotion(getContext())
                ? 0f : (SystemClock.uptimeMillis() - animStartMs) / 1000f;
        float lineW = Math.max(1.0f, 1.35f * dp);

        float headerB = headerBottomPx > 0f ? headerBottomPx : h * 0.095f;
        float sceneT = sceneTopPx > 0f ? sceneTopPx : h * 0.355f;
        float sceneB = sceneBottomPx > sceneT + 20f * dp ? sceneBottomPx : h * 0.640f;
        float bandH = Math.max(96f * dp, sceneB - sceneT);

        // 1. Sky gradient + subtle paper dot matrix + light static grain
        drawSky(canvas, w, h, sceneB + 28f * dp, pal);

        // 2. Celestial elements (kept clear of header & centered clock)
        drawCelestial(canvas, w, headerB, sceneT, pal, tSec, lineW);

        // 3. Distant rolling hills + ridge cypress silhouettes
        float farTop = sceneT + bandH * 0.25f;
        drawHillsAndPath(canvas, w, sceneT, sceneB, bandH, farTop, pal, lineW);

        // 4. Midground bushes & foreground sage grass slope
        drawForegroundSlope(canvas, w, sceneT, sceneB, bandH, pal, lineW);

        // 5. Left apple tree & hanging wooden birdhouse (never collides with clock/reward text)
        tree.draw(canvas, w, bandH * .97f, sceneB - bandH * .025f, pal,
                (float) Math.sin(tSec * .8f) * .75f);

        // 6. Continuous bottom meadow spanning seamlessly behind icons, quote & pebble buttons
        float meadowEdgeY = sceneB - bandH * 0.025f;
        drawBottomMeadow(canvas, w, h, meadowEdgeY, bandH, pal, lineW);

        // 7. Lantern & gardener companion (respects FocusState.gardenerCompanion)
        boolean showGardener = state != null && state.gardenerCompanion;
        float lanternX = showGardener ? w * 0.435f : w * 0.520f;
        float lanternY = meadowEdgeY - bandH * 0.048f;
        float glowScale = mode == Mode.SLEEP ? 0.46f : 1.0f;
        if (currentPhase == OrchardLockTime.Phase.DAY) {
            drawBasket(canvas, lanternX, lanternY, Math.min(38 * dp, bandH * .21f), pal, lineW);
        } else {
            drawLantern(canvas, w, lanternX, lanternY, bandH, pal, lineW, tSec, glowScale);
        }

        if (showGardener) {
            drawGardener(canvas, w, meadowEdgeY - bandH * 0.035f, bandH, pal, lineW, tSec);
        }

        // 8. Foreground grassy transition details (daisies, tufts, pebbles) + bottom flank tufts
        drawMeadowDetails(canvas, w, h, meadowEdgeY, bandH, pal, lineW, showGardener);

        // 9. Atmospheric motion accents (fireflies / butterflies / autumn leaves)
        drawAtmosphereAccents(canvas, w, sceneT, sceneB, bandH, pal, tSec, lineW);

        // One tiled pass over all landscape layers. Text and controls stay sharp.
        if (paper.getShader() == null) {
            paper.setShader(new android.graphics.BitmapShader(buildGrainBitmap(),
                    Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            paper.setAlpha(36);
        }
        canvas.drawRect(0, 0, w, h, paper);

        // 10. Sleep mode eye-comfort dimming veil over artwork only (foreground UI stays legible)
        if (dimmed) {
            fill.setShader(null);
            fill.setColor(0x8E000000);
            canvas.drawRect(0f, 0f, w, h, fill);
        }
    }

    private void drawSky(Canvas canvas, int w, int h, float skyBottomY, OrchardLockTime.Palette pal) {
        if (w != cachedW || h != cachedH || pal.skyTop != cachedSkyTop
                || pal.skyBottom != cachedSkyBottom || Math.abs(skyBottomY - cachedSkyBottomY) > 4f) {
            cachedW = w;
            cachedH = h;
            cachedSkyTop = pal.skyTop;
            cachedSkyBottom = pal.skyBottom;
            cachedSkyBottomY = skyBottomY;
            skyShader = new LinearGradient(0f, 0f, 0f, skyBottomY,
                    new int[]{pal.skyTop, pal.skyBottom}, null, Shader.TileMode.CLAMP);
        }
        fill.setShader(skyShader);
        canvas.drawRect(0f, 0f, w, h, fill);
        fill.setShader(null);

        // Subtle evenly spaced dot matrix in the sky area
        float step = 15f * dp;
        float dotR = .7f * dp;
        dotPaint.setColor(pal.dotColor);
        int rows = (int) Math.ceil(skyBottomY / step);
        int cols = (int) Math.ceil(w / step);
        for (int r = 0; r < rows; r++) {
            float y = r * step + 10f * dp;
            float offset = (r & 1) == 0 ? 0f : step * 0.5f;
            for (int c = 0; c <= cols; c++) {
                float x = c * step + offset;
                canvas.drawCircle(x, y, dotR, dotPaint);
            }
        }

    }

    private Bitmap buildGrainBitmap() {
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int[] px = new int[size * size];
        int seed = 1337;
        for (int i = 0; i < px.length; i++) {
            seed = seed * 1664525 + 1013904223;
            int v = (seed >>> 24) & 0xFF;
            if (v > 180) px[i] = 0x55FFFFFF;
            else if (v < 60) px[i] = 0x44000000;
        }
        bmp.setPixels(px, 0, size, 0, 0, size, size);
        return bmp;
    }

    private void drawCelestial(Canvas canvas, int w, float headerB, float sceneT,
                               OrchardLockTime.Palette pal, float tSec, float lineW) {
        float moonY = Math.max(headerB + 26f * dp, Math.min(sceneT * 0.44f, headerB + 48f * dp));
        float cloudDrift = (float) Math.sin(tSec * 0.16f) * 6f * dp;
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);

        if (currentPhase == OrchardLockTime.Phase.NIGHT) {
            // Crescent moon top-left (using non-destructive path subtraction)
            float mx = w * 0.125f;
            float mr = Math.min(w * 0.068f, 27f * dp);
            path.reset();
            path.addCircle(mx, moonY, mr, Path.Direction.CW);
            subPath.reset();
            subPath.addCircle(mx + mr * 0.44f, moonY - mr * 0.22f, mr * 0.84f, Path.Direction.CW);
            path.op(subPath, Path.Op.DIFFERENCE);
            fill.setColor(pal.celestialFill);
            canvas.drawPath(path, fill);
            canvas.drawPath(path, stroke);

            // Drifting inked slate cloud top-right
            drawCloud(canvas, w * 0.86f + cloudDrift, moonY + 14f * dp, 24f * dp, pal.cloudFill, pal.ink, lineW);

            // 4-point twinkling golden stars on left & right sides (away from center clock)
            for (float[] s : STAR_SPECS) {
                float sx = w * s[0];
                float sy = Math.max(headerB + 6f * dp, s[1] * (sceneT * 2.1f));
                if (sy > sceneT + 10f * dp) continue;
                float twinkle = 0.72f + 0.28f * (float) Math.sin(tSec * 1.4f + s[3]);
                drawFourPointStar(canvas, sx, sy, 5.2f * dp * s[2] * twinkle,
                        pal.celestialFill, pal.ink, lineW * 0.75f);
            }
        } else if (currentPhase == OrchardLockTime.Phase.DAY) {
            float sx = w * 0.14f;
            float sr = Math.min(w * 0.065f, 25f * dp);
            drawSunGlow(canvas, sx, moonY, sr * 2.6f, 0x44FFE58F);
            canvas.save();
            canvas.translate(sx, moonY);
            stroke.setColor(0xffb37b37);
            for (int i = 0; i < 12; i++) {
                canvas.rotate(30);
                canvas.drawLine(0, sr * 1.18f, 0, sr * (i % 2 == 0 ? 1.46f : 1.34f), stroke);
            }
            canvas.restore();
            stroke.setColor(pal.ink);
            float flight = (float) Math.sin(tSec * .38f) * 10 * dp;
            drawTinyBird(canvas, w * .61f + flight, moonY - 5 * dp, 7 * dp, pal.ink);
            drawTinyBird(canvas, w * .67f + flight, moonY - 12 * dp, 5 * dp, pal.ink);
            fill.setColor(pal.celestialFill);
            canvas.drawCircle(sx, moonY, sr, fill);
            canvas.drawCircle(sx, moonY, sr, stroke);
            drawCloud(canvas, w * 0.84f + cloudDrift, moonY + 12f * dp, 26f * dp, pal.cloudFill, pal.ink, lineW);
            drawCloud(canvas, w * 0.15f - cloudDrift * 0.6f, moonY + 54f * dp, 16f * dp, pal.cloudFill, pal.ink, lineW * 0.9f);
        } else if (currentPhase == OrchardLockTime.Phase.DAWN) {
            float sx = w * 0.85f;
            float sy = sceneT + 56f * dp;
            float sr = Math.min(w * 0.065f, 25f * dp);
            drawSunGlow(canvas, sx, sy, sr * 2.8f, 0x55FFD19A);
            fill.setColor(pal.celestialFill);
            canvas.drawCircle(sx, sy, sr, fill);
            canvas.drawCircle(sx, sy, sr, stroke);
            drawCloud(canvas, w * 0.18f + cloudDrift, moonY + 14f * dp, 22f * dp, pal.cloudFill, pal.ink, lineW);
            drawTinyBird(canvas, w * 0.67f + (float) Math.sin(tSec * 0.5f) * 8f * dp, moonY + 18f * dp, 7f * dp, pal.ink);
            drawTinyBird(canvas, w * 0.74f + (float) Math.sin(tSec * 0.5f + 0.8f) * 8f * dp, moonY + 4f * dp, 5.5f * dp, pal.ink);
        } else {
            // DUSK
            float sx = w * 0.17f;
            float sy = moonY + 16f * dp;
            float sr = Math.min(w * 0.072f, 28f * dp);
            drawSunGlow(canvas, sx, sy, sr * 2.8f, 0x55FFBE7A);
            fill.setColor(pal.celestialFill);
            canvas.drawCircle(sx, sy, sr, fill);
            canvas.drawCircle(sx, sy, sr, stroke);
            drawCloud(canvas, w * 0.84f + cloudDrift, moonY + 10f * dp, 25f * dp, pal.cloudFill, pal.ink, lineW);
            drawFourPointStar(canvas, w * 0.72f, headerB + 16f * dp, 4.2f * dp, 0xFFFFE7B0, pal.ink, lineW * 0.7f);
        }
    }

    private void drawSunGlow(Canvas canvas, float cx, float cy, float r, int innerColor) {
        if (Math.abs(cx - cachedSunX) > 1f || Math.abs(cy - cachedSunY) > 1f
                || Math.abs(r - cachedSunR) > 1f || innerColor != cachedSunColor) {
            cachedSunX = cx;
            cachedSunY = cy;
            cachedSunR = r;
            cachedSunColor = innerColor;
            sunShader = new RadialGradient(cx, cy, r,
                    new int[]{innerColor, innerColor & 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        }
        glowPaint.setShader(sunShader);
        canvas.drawCircle(cx, cy, r, glowPaint);
        glowPaint.setShader(null);
    }

    private void drawCloud(Canvas canvas, float cx, float cy, float r, int fillColor, int inkColor, float lineW) {
        path.reset();
        path.moveTo(cx - r * 1.45f, cy + r * 0.34f);
        path.quadTo(cx - r * 1.65f, cy - r * 0.06f, cx - r * 1.15f, cy - r * 0.18f);
        path.quadTo(cx - r * 0.92f, cy - r * 0.62f, cx - r * 0.35f, cy - r * 0.50f);
        path.quadTo(cx + r * 0.10f, cy - r * 0.92f, cx + r * 0.65f, cy - r * 0.42f);
        path.quadTo(cx + r * 1.12f, cy - r * 0.48f, cx + r * 1.25f, cy - r * 0.04f);
        path.quadTo(cx + r * 1.55f, cy + r * 0.14f, cx + r * 1.22f, cy + r * 0.34f);
        path.close();
        fill.setColor(fillColor);
        canvas.drawPath(path, fill);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(lineW);
        canvas.drawPath(path, stroke);
    }

    private void drawFourPointStar(Canvas canvas, float cx, float cy, float r,
                                   int fillColor, int inkColor, float sw) {
        path.reset();
        path.moveTo(cx, cy - r);
        path.quadTo(cx + r * 0.18f, cy - r * 0.18f, cx + r, cy);
        path.quadTo(cx + r * 0.18f, cy + r * 0.18f, cx, cy + r);
        path.quadTo(cx - r * 0.18f, cy + r * 0.18f, cx - r, cy);
        path.quadTo(cx - r * 0.18f, cy - r * 0.18f, cx, cy - r);
        path.close();
        fill.setColor(fillColor);
        canvas.drawPath(path, fill);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(sw);
        canvas.drawPath(path, stroke);
    }

    private void drawTinyBird(Canvas canvas, float cx, float cy, float s, int inkColor) {
        path.reset();
        path.moveTo(cx - s, cy);
        path.quadTo(cx - s * 0.45f, cy - s * 0.55f, cx, cy);
        path.quadTo(cx + s * 0.45f, cy - s * 0.55f, cx + s, cy);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(1f, 1.2f * dp));
        canvas.drawPath(path, stroke);
    }

    private void drawHillsAndPath(Canvas canvas, int w, float sceneT, float sceneB,
                                  float bandH, float farTop, OrchardLockTime.Palette pal, float lineW) {
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);

        // Far hill ridge (subtle rolling curve spanning behind tree to right edge)
        path.reset();
        path.moveTo(-4f, sceneB + 20f * dp);
        path.lineTo(-4f, farTop + bandH * 0.18f);
        path.cubicTo(w * 0.25f, farTop + bandH * 0.26f, w * 0.42f, farTop + bandH * 0.14f, w * 0.58f, farTop + bandH * 0.08f);
        path.cubicTo(w * 0.74f, farTop + bandH * 0.01f, w * 0.88f, farTop - bandH * 0.06f, w + 4f, farTop - bandH * 0.02f);
        path.lineTo(w + 4f, sceneB + 20f * dp);
        path.close();
        fill.setColor(pal.farHill);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Dark ridge cypress clusters like target-night.png
        drawCypressCluster(canvas, w * 0.50f, farTop + bandH * 0.12f, 26f * dp, pal.foliageDark, pal.ink, lineW * 0.9f);
        drawCypressCluster(canvas, w * 0.535f, farTop + bandH * 0.11f, 21f * dp, pal.foliageMain, pal.ink, lineW * 0.85f);
        drawCypressCluster(canvas, w * 0.815f, farTop + bandH * 0.01f, 34f * dp, pal.foliageDark, pal.ink, lineW * 0.9f);
        drawCypressCluster(canvas, w * 0.855f, farTop - bandH * 0.01f, 38f * dp, pal.foliageMain, pal.ink, lineW * 0.9f);
        drawCypressCluster(canvas, w * 0.91f, farTop + bandH * 0.01f, 30f * dp, pal.foliageDark, pal.ink, lineW * 0.9f);

        // Short field marks follow the ridge, fading into the distant grass.
        stroke.setColor(OrchardLockTime.lerpColor(pal.farHill, pal.ink, .36f));
        for (int i = 0; i < 17; i++) {
            float x = w * (.38f + i * .038f);
            float y = farTop + bandH * (.22f - .31f * (x / w - .38f) + .013f * (i * 7 % 5));
            canvas.drawLine(x, y, x + w * .016f, y - bandH * .005f, stroke);
        }
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);

        // Mid rolling hill / bushes contour
        float midY = sceneT + bandH * 0.47f;
        path.reset();
        path.moveTo(-4f, sceneB + 20f * dp);
        path.lineTo(-4f, midY + bandH * 0.04f);
        path.cubicTo(w * 0.28f, midY - bandH * 0.02f, w * 0.48f, midY + bandH * 0.06f, w * 0.65f, midY - bandH * 0.09f);
        path.cubicTo(w * 0.80f, midY - bandH * 0.17f, w * 0.92f, midY - bandH * 0.12f, w + 4f, midY - bandH * 0.14f);
        path.lineTo(w + 4f, sceneB + 20f * dp);
        path.close();
        fill.setColor(pal.midBush);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Winding beige dirt footpath curving gracefully in an S-bend from right edge to far ridge
        path.reset();
        path.moveTo(w * 0.77f, midY - bandH * 0.135f);
        path.cubicTo(w * 0.71f, midY - bandH * 0.04f, w * 0.93f, midY - bandH * 0.03f, w * 0.80f, midY + bandH * 0.12f);
        path.cubicTo(w * 0.73f, midY + bandH * 0.20f, w * 0.85f, sceneB - bandH * 0.24f, w * 0.90f, sceneB - bandH * 0.14f);
        path.lineTo(w * 1.04f, sceneB - bandH * 0.08f);
        path.cubicTo(w * 0.94f, sceneB - bandH * 0.24f, w * 0.82f, midY + bandH * 0.16f, w * 0.88f, midY + bandH * 0.06f);
        path.cubicTo(w * 0.95f, midY - bandH * 0.04f, w * 0.77f, midY - bandH * 0.07f, w * 0.80f, midY - bandH * 0.135f);
        path.close();
        fill.setColor(pal.pathFill);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Purpose mode wooden directional signpost beside footpath
        if (mode == Mode.PURPOSE) {
            drawSignpost(canvas, w * 0.875f, midY + bandH * 0.05f, bandH, pal, lineW);
        }
    }

    private void drawCypressCluster(Canvas canvas, float cx, float baseY, float h,
                                    int fillColor, int inkColor, float sw) {
        float w = h * 0.24f;
        path.reset();
        path.moveTo(cx, baseY - h);
        path.cubicTo(cx + w * 0.9f, baseY - h * 0.55f, cx + w, baseY - h * 0.12f, cx + w * 0.45f, baseY);
        path.lineTo(cx - w * 0.45f, baseY);
        path.cubicTo(cx - w, baseY - h * 0.12f, cx - w * 0.9f, baseY - h * 0.55f, cx, baseY - h);
        path.close();
        fill.setColor(fillColor);
        canvas.drawPath(path, fill);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(sw);
        canvas.drawPath(path, stroke);
    }

    private void drawSignpost(Canvas canvas, float x, float baseY, float bandH,
                              OrchardLockTime.Palette pal, float lineW) {
        float postH = Math.min(48f * dp, bandH * 0.24f);
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);
        // Post
        rect.set(x - 2.6f * dp, baseY - postH, x + 2.6f * dp, baseY);
        fill.setColor(pal.treeTrunk);
        canvas.drawRect(rect, fill);
        canvas.drawRect(rect, stroke);
        // Arrow plank pointing right-up
        path.reset();
        float py = baseY - postH * 0.72f;
        path.moveTo(x - 12f * dp, py - 5f * dp);
        path.lineTo(x + 14f * dp, py - 7f * dp);
        path.lineTo(x + 21f * dp, py - 1f * dp);
        path.lineTo(x + 14f * dp, py + 5f * dp);
        path.lineTo(x - 12f * dp, py + 4f * dp);
        path.close();
        fill.setColor(0xFFCBB48A);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);
    }

    private void drawForegroundSlope(Canvas canvas, int w, float sceneT, float sceneB,
                                     float bandH, OrchardLockTime.Palette pal, float lineW) {
        float slopeTop = sceneT + bandH * 0.62f;
        path.reset();
        path.moveTo(-4f, sceneB + 32f * dp);
        path.lineTo(-4f, slopeTop);
        path.cubicTo(w * 0.24f, slopeTop - bandH * 0.04f, w * 0.42f, slopeTop + bandH * 0.03f, w * 0.60f, slopeTop - bandH * 0.03f);
        path.cubicTo(w * 0.76f, slopeTop - bandH * 0.09f, w * 0.90f, slopeTop - bandH * 0.02f, w + 4f, slopeTop - bandH * 0.05f);
        path.lineTo(w + 4f, sceneB + 32f * dp);
        path.close();
        fill.setColor(pal.nearHill);
        canvas.drawPath(path, fill);
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);
        canvas.drawPath(path, stroke);

        // Soft background bush mounds tucked under the right horizon & left tree base
        drawBushMound(canvas, w * 0.42f, slopeTop + bandH * 0.01f, 38f * dp, 21f * dp, pal.foliageMain, pal.ink, lineW * 0.9f);
        drawBushMound(canvas, w * 0.28f, slopeTop + bandH * 0.02f, 34f * dp, 18f * dp, pal.foliageDark, pal.ink, lineW * 0.9f);
    }

    private void drawBushMound(Canvas canvas, float cx, float baseY, float rx, float ry,
                               int fillColor, int inkColor, float sw) {
        path.reset();
        path.moveTo(cx - rx, baseY);
        path.cubicTo(cx - rx * 1.02f, baseY - ry * 0.95f, cx - rx * 0.35f, baseY - ry * 1.25f, cx - rx * 0.05f, baseY - ry * 0.92f);
        path.cubicTo(cx + rx * 0.25f, baseY - ry * 1.32f, cx + rx * 0.96f, baseY - ry * 0.95f, cx + rx, baseY);
        path.close();
        fill.setColor(fillColor);
        canvas.drawPath(path, fill);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(sw);
        canvas.drawPath(path, stroke);
    }

    private void drawBasket(Canvas c, float x, float y, float size, OrchardLockTime.Palette pal, float line) {
        c.save();
        c.translate(x, y);
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(line);
        fill.setColor(0x37333222);
        c.drawOval(-.54f*size, -.10f*size, .54f*size, .07f*size, fill);
        rect.set(-size*.31f, -size*.84f, size*.31f, -size*.05f);
        c.drawArc(rect, 180, 180, false, stroke);
        for (int i = -1; i <= 1; i++) {
            float stem = i * size * .28f;
            c.drawLine(0, -size*.25f, stem, -size*.53f, stroke);
            drawDaisy(c, stem, -size*(i == 0 ? .64f : .51f), .15f*size, pal.ink);
        }
        fill.setColor(0xffd59a5b);
        rect.set(-.45f*size, -.4f*size, .45f*size, 0);
        c.drawRoundRect(rect, size*.13f, size*.13f, fill);
        c.drawRoundRect(rect, size*.13f, size*.13f, stroke);
        stroke.setColor(0xff99633e);
        for (int i = -2; i <= 2; i++) {
            c.drawLine(size*(i*.15f-.04f), -size*.08f, size*(i*.15f+.04f), -size*.3f, stroke);
        }
        c.restore();
    }

    private void drawBottomMeadow(Canvas canvas, int w, int h, float meadowEdgeY,
                                  float bandH, OrchardLockTime.Palette pal, float lineW) {
        path.reset();
        path.moveTo(-4f, h + 4f);
        path.lineTo(-4f, meadowEdgeY + 6f * dp);
        path.cubicTo(w * 0.18f, meadowEdgeY - 8f * dp, w * 0.38f, meadowEdgeY + 13f * dp, w * 0.56f, meadowEdgeY + 6f * dp);
        path.cubicTo(w * 0.74f, meadowEdgeY - 1f * dp, w * 0.88f, meadowEdgeY + 10f * dp, w + 4f, meadowEdgeY + 1f * dp);
        path.lineTo(w + 4f, h + 4f);
        path.close();
        fill.setColor(pal.bottomMeadow);
        canvas.drawPath(path, fill);
        stroke.setColor((pal.ink & 0x00FFFFFF) | 0x36000000);
        stroke.setStrokeWidth(lineW * 1.1f);
        canvas.drawPath(path, stroke);
    }

    private void drawLantern(Canvas canvas, int w, float cx, float baseY, float bandH,
                             OrchardLockTime.Palette pal, float lineW, float tSec, float glowScale) {
        float lh = Math.min(48f * dp, bandH * 0.25f);
        float lw = lh * 0.62f;
        float glowStrength = pal.lanternGlow * glowScale;
        float pulse = (!RedeemUi.reducedMotion(getContext())) ? (1f + 0.04f * (float) Math.sin(tSec * 2.4f)) : 1f;

        // Warm radial glow illuminating nearby grass & gardener
        if (glowStrength > 0.03f) {
            float glowR = lh * 2.45f;
            float gy = baseY - lh * 0.45f;
            if (Math.abs(cx - cachedLanternX) > 1f || Math.abs(gy - cachedLanternY) > 1f
                    || Math.abs(glowR - cachedLanternR) > 2f) {
                cachedLanternX = cx;
                cachedLanternY = gy;
                cachedLanternR = glowR;
                lanternShader = new RadialGradient(cx, gy, glowR,
                        new int[]{0xB0FCE08A, 0x3EF5C15E, 0x00F4BE5E},
                        new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);
            }
            glowPaint.setShader(lanternShader);
            glowPaint.setAlpha(Math.min(255, Math.round(245f * glowStrength * pulse)));
            canvas.drawCircle(cx, gy, glowR, glowPaint);
            glowPaint.setShader(null);
            glowPaint.setAlpha(255);
        }

        // Ground shadow
        fill.setColor(0x36000000);
        rect.set(cx - lw * 0.62f, baseY - 3f * dp, cx + lw * 0.62f, baseY + 3.5f * dp);
        canvas.drawOval(rect, fill);

        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);

        // Top carrying handle arc
        rect.set(cx - lw * 0.34f, baseY - lh * 1.18f, cx + lw * 0.34f, baseY - lh * 0.72f);
        canvas.drawArc(rect, 180f, 180f, false, stroke);

        // Glass chamber
        rect.set(cx - lw * 0.42f, baseY - lh * 0.76f, cx + lw * 0.42f, baseY - lh * 0.14f);
        fill.setColor(glowStrength > 0.2f ? 0xFFFCE293 : 0xFFE9E2CC);
        canvas.drawRoundRect(rect, 5f * dp, 5f * dp, fill);
        canvas.drawRoundRect(rect, 5f * dp, 5f * dp, stroke);

        // Inner bright flame diamond
        float fy = baseY - lh * 0.44f;
        fill.setColor(glowStrength > 0.2f ? 0xFFFFF8DE : 0xFFDCD3B8);
        canvas.drawOval(cx - lw * 0.16f, fy - lh * 0.14f, cx + lw * 0.16f, fy + lh * 0.12f, fill);

        // Vertical cage bars
        canvas.drawLine(cx - lw * 0.19f, baseY - lh * 0.76f, cx - lw * 0.19f, baseY - lh * 0.14f, stroke);
        canvas.drawLine(cx + lw * 0.19f, baseY - lh * 0.76f, cx + lw * 0.19f, baseY - lh * 0.14f, stroke);

        // Metal cap & stepped base
        path.reset();
        path.moveTo(cx - lw * 0.56f, baseY - lh * 0.74f);
        path.lineTo(cx, baseY - lh * 0.96f);
        path.lineTo(cx + lw * 0.56f, baseY - lh * 0.74f);
        path.close();
        fill.setColor(0xFF4F5552);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        rect.set(cx - lw * 0.54f, baseY - lh * 0.16f, cx + lw * 0.54f, baseY);
        fill.setColor(0xFF4F5552);
        canvas.drawRoundRect(rect, 3f * dp, 3f * dp, fill);
        canvas.drawRoundRect(rect, 3f * dp, 3f * dp, stroke);
    }

    private Bitmap seatedPose(String id, boolean sleeping) {
        int resource = switch (OrchardDoroArt.gardener(id)) {
            case DORO -> sleeping ? R.drawable.doro_sleep : R.drawable.doro_read;
            case PHOEBE -> sleeping ? R.drawable.phoebe_sleep : R.drawable.phoebe_read;
            case FISH -> sleeping ? R.drawable.fish_sleep : R.drawable.fish_read;
            case XIAOSI -> sleeping ? R.drawable.xiaosi_sleep : R.drawable.xiaosi_read;
        };
        if (poseId != resource) {
            pose = android.graphics.BitmapFactory.decodeResource(getResources(), resource);
            poseId = resource;
        }
        return pose;
    }

    private void drawGardener(Canvas canvas, int w, float footY, float bandH,
                              OrchardLockTime.Palette pal, float lineW, float tSec) {
        String id = state.orchardGardener;
        boolean sleep = mode == Mode.SLEEP;
        boolean reading = mode == Mode.FOCUS && !resting;
        boolean blink = SystemClock.uptimeMillis() < blinkEndMs;
        Bitmap sprite = sleep || reading ? seatedPose(id, sleep)
                : OrchardDoroArt.companion(getContext(), id, false, resting, blink);
        if (sprite == null) return;
        float s = Math.min(w * (sleep ? .43f : .415f), bandH * .78f);
        float cx = w * .695f;
        float breath = (float) Math.sin(tSec * (sleep ? 1.15f : 1.55f)) * (sleep ? .012f : .005f);
        fill.setColor(pal.lightBars ? 0x38324136 : 0x50000000);
        canvas.drawOval(cx - s*.44f, footY - s*.07f, cx + s*.44f, footY + s*.035f, fill);
        canvas.save();
        canvas.translate(cx, footY);
        canvas.scale(1f - breath * .5f, 1f + breath);
        if (sleep && currentPhase == OrchardLockTime.Phase.NIGHT) spritePaint.setColorFilter(SLEEP_DIM_TINT);
        else if (currentPhase == OrchardLockTime.Phase.NIGHT) spritePaint.setColorFilter(NIGHT_TINT);
        else if (currentPhase == OrchardLockTime.Phase.DUSK) spritePaint.setColorFilter(DUSK_TINT);
        float heel = sleep || reading ? .92f : .925f;
        rect.set(-s*.50f, -s*heel, s*.50f, s*(1-heel));
        canvas.drawBitmap(sprite, null, rect, spritePaint);
        spritePaint.setColorFilter(null);
        if (reading && running && !RedeemUi.reducedMotion(getContext())) {
            long elapsed = elapsedMs + Math.max(0L, SystemClock.uptimeMillis() - elapsedSampleAt);
            long left = PAGE_FLIP_CYCLE_MS - elapsed % PAGE_FLIP_CYCLE_MS;
            if (left < PAGE_FLIP_DURATION_MS) drawPage(canvas, s, 1f - left / (float) PAGE_FLIP_DURATION_MS);
        } else if (mode == Mode.FOCUS && resting) {
            drawClosedBookBeside(canvas, s, pal.ink, lineW);
        } else if (mode == Mode.PURPOSE) {
            drawFoldedMap(canvas, s, pal.ink, lineW);
        }
        canvas.restore();
        if (!pal.lightBars && lanternShader != null) {
            glowPaint.setShader(lanternShader);
            glowPaint.setAlpha(sleep ? 65 : 115);
            canvas.drawCircle(cachedLanternX, cachedLanternY, cachedLanternR, glowPaint);
            glowPaint.setShader(null);
            glowPaint.setAlpha(255);
        }
    }

    private void drawPage(Canvas c, float s, float progress) {
        float lift = (float) Math.sin(Math.PI * progress);
        float edge = (float) Math.cos(Math.PI * progress) * s * .14f;
        c.save();
        c.translate(-s*.045f, -s*.315f);
        path.rewind();
        path.moveTo(0,0);
        path.quadTo(edge*.6f,-s*.085f*lift,edge,-s*.13f*lift);
        path.lineTo(edge,-s*.09f*lift);
        path.quadTo(edge*.5f,-s*.015f,0,s*.02f);
        fill.setColor(0xffffefd1);
        fill.setAlpha((int)(lift*255));
        c.drawPath(path,fill);
        fill.setAlpha(255);
        c.restore();
    }

    private void drawClosedBookBeside(Canvas canvas, float s, int inkColor, float lineW) {
        float bx = s * 0.38f;
        float by = -s * 0.06f;
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(1f, lineW * 0.85f));
        rect.set(bx - s * 0.14f, by - s * 0.06f, bx + s * 0.14f, by + s * 0.06f);
        fill.setColor(0xFF9EB4C8);
        canvas.drawRoundRect(rect, 3f * dp, 3f * dp, fill);
        canvas.drawRoundRect(rect, 3f * dp, 3f * dp, stroke);
        canvas.drawLine(bx - s * 0.10f, by + s * 0.01f, bx + s * 0.10f, by + s * 0.01f, stroke);
    }

    private void drawFoldedMap(Canvas canvas, float s, int inkColor, float lineW) {
        float mx = 0f;
        float my = -s * 0.22f;
        float mw = s * 0.27f;
        float mh = s * 0.17f;
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(1f, lineW * 0.9f));

        rect.set(mx - mw, my - mh * 0.55f, mx + mw, my + mh * 0.55f);
        fill.setColor(0xFFF6E8C8);
        canvas.drawRoundRect(rect, 4f * dp, 4f * dp, fill);
        canvas.drawRoundRect(rect, 4f * dp, 4f * dp, stroke);
        // Accordion fold lines
        canvas.drawLine(mx - mw * 0.34f, my - mh * 0.55f, mx - mw * 0.34f, my + mh * 0.55f, stroke);
        canvas.drawLine(mx + mw * 0.34f, my - mh * 0.55f, mx + mw * 0.34f, my + mh * 0.55f, stroke);
        // Dotted trail & destination pin
        stroke.setColor(0xFFC45B46);
        path.reset();
        path.moveTo(mx - mw * 0.65f, my + mh * 0.22f);
        path.cubicTo(mx - mw * 0.2f, my - mh * 0.25f, mx + mw * 0.2f, my + mh * 0.28f, mx + mw * 0.58f, my - mh * 0.16f);
        canvas.drawPath(path, stroke);
        fill.setColor(0xFFD65E4A);
        canvas.drawCircle(mx + mw * 0.58f, my - mh * 0.18f, 3.2f * dp, fill);
        stroke.setColor(inkColor);
    }

    private void drawMeadowDetails(Canvas canvas, int w, int h, float meadowEdgeY,
                                   float bandH, OrchardLockTime.Palette pal, float lineW,
                                   boolean showGardener) {
        // Inked grass blades near tree roots, lantern & foreground ridge transition
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(Math.max(1f, lineW * 0.8f));
        drawGrassTuft(canvas, w * 0.055f, meadowEdgeY + 5f * dp, 9f * dp, pal.foliageDark, pal.ink);
        drawGrassTuft(canvas, w * 0.145f, meadowEdgeY + 4f * dp, 10f * dp, pal.foliageMain, pal.ink);
        drawGrassTuft(canvas, w * 0.22f, meadowEdgeY + 2f * dp, 8f * dp, pal.foliageDark, pal.ink);
        drawGrassTuft(canvas, w * 0.30f, meadowEdgeY + 6f * dp, 11f * dp, pal.foliageMain, pal.ink);
        drawGrassTuft(canvas, w * 0.38f, meadowEdgeY + 1f * dp, 7f * dp, pal.foliageDark, pal.ink);
        if (showGardener) {
            drawGrassTuft(canvas, w * 0.80f, meadowEdgeY + 7f * dp, 9f * dp, pal.foliageMain, pal.ink);
        }
        drawGrassTuft(canvas, w * 0.89f, meadowEdgeY + 4f * dp, 8f * dp, pal.foliageDark, pal.ink);

        // Scatter short grass along the contour, with a second row behind the flowers.
        for (int i = 0; i < 47; i++) {
            float u = (i + .25f) / 47f;
            float y = meadowEdgeY + ((i * 29 % 11) - 6) * dp;
            stroke.setColor((i % 4 == 0 ? pal.foliageLight : pal.foliageDark));
            canvas.drawLine(w * u, y, w * u + (i % 5 - 2) * dp, y - (2 + i % 5) * dp, stroke);
        }

        // Little white daisies with yellow centers along foreground ridge
        for (float[] d : DAISY_SPECS) {
            drawDaisy(canvas, w * d[0], meadowEdgeY + (d[1] - 0.94f) * bandH * 0.8f, 6.5f * dp * d[2], pal.ink);
        }

        // Subtle dark-green hand-drawn tufts flanking bottom pebble buttons (matches target-night.png)
        int flankInk = (pal.ink & 0x00FFFFFF) | 0x45000000;
        drawMinimalTuft(canvas, w * 0.14f, h - 78f * dp, 14f * dp, flankInk);
        drawMinimalTuft(canvas, w * 0.20f, h - 68f * dp, 10f * dp, flankInk);
        drawMinimalTuft(canvas, w * 0.82f, h - 74f * dp, 13f * dp, flankInk);
        drawMinimalTuft(canvas, w * 0.88f, h - 64f * dp, 9f * dp, flankInk);
    }

    private void drawGrassTuft(Canvas canvas, float cx, float baseY, float h, int fillColor, int inkColor) {
        path.reset();
        path.moveTo(cx - h * 0.8f, baseY);
        path.lineTo(cx - h * 0.45f, baseY - h * 0.72f);
        path.lineTo(cx - h * 0.1f, baseY - h * 0.15f);
        path.lineTo(cx + h * 0.08f, baseY - h);
        path.lineTo(cx + h * 0.36f, baseY - h * 0.22f);
        path.lineTo(cx + h * 0.78f, baseY - h * 0.65f);
        path.lineTo(cx + h * 0.82f, baseY);
        path.close();
        fill.setColor(fillColor);
        canvas.drawPath(path, fill);
        stroke.setColor(inkColor);
        canvas.drawPath(path, stroke);
    }

    private void drawMinimalTuft(Canvas canvas, float cx, float baseY, float size, int color) {
        stroke.setColor(color);
        stroke.setStrokeWidth(Math.max(1f, 1.3f * dp));
        canvas.drawLine(cx - size * 0.45f, baseY, cx - size * 0.8f, baseY - size * 0.65f, stroke);
        canvas.drawLine(cx, baseY, cx - size * 0.05f, baseY - size * 0.9f, stroke);
        canvas.drawLine(cx + size * 0.4f, baseY, cx + size * 0.78f, baseY - size * 0.60f, stroke);
    }

    private void drawDaisy(Canvas canvas, float cx, float cy, float r, int inkColor) {
        fill.setColor(0xFFFAF6EB);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(0.8f, 0.9f * dp));
        for (int i = 0; i < 5; i++) {
            double ang = (Math.PI * 2.0 * i) / 5.0;
            float px = cx + (float) Math.cos(ang) * r * 0.85f;
            float py = cy + (float) Math.sin(ang) * r * 0.85f;
            canvas.drawCircle(px, py, r * 0.56f, fill);
            canvas.drawCircle(px, py, r * 0.56f, stroke);
        }
        fill.setColor(0xFFF3C65F);
        canvas.drawCircle(cx, cy, r * 0.48f, fill);
    }

    private void drawAtmosphereAccents(Canvas canvas, int w, float sceneT, float sceneB,
                                       float bandH, OrchardLockTime.Palette pal, float tSec, float lineW) {
        if (RedeemUi.reducedMotion(getContext())) return;
        if (OrchardLockTime.isDarkPhase(currentPhase)) {
            // Soft warm fireflies drifting gently around lantern & meadow
            for (float[] f : FIREFLY_SPECS) {
                float alpha = 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(tSec * 1.6f + f[2]));
                float fx = w * f[0] + (float) Math.sin(tSec * 0.55f + f[2]) * 10f * dp;
                float fy = sceneT + bandH * f[1] + (float) Math.cos(tSec * 0.48f + f[2]) * 6f * dp;
                int a = Math.round(alpha * 220f);
                fill.setColor((a << 24) | 0x00FBE28E);
                canvas.drawCircle(fx, fy, 2.5f * dp * f[3], fill);
                fill.setColor(((a / 3) << 24) | 0x00FBE28E);
                canvas.drawCircle(fx, fy, 6.2f * dp * f[3], fill);
            }
        } else if (currentPhase == OrchardLockTime.Phase.DAY) {
            // Tiny fluttering daytime butterflies
            for (int i = 0; i < 2; i++) {
                float p = tSec * 0.42f + i * 2.7f;
                float bx = w * (0.44f + i * 0.16f) + (float) Math.sin(p) * 18f * dp;
                float by = sceneT + bandH * (0.42f + i * 0.14f) + (float) Math.cos(p * 1.3f) * 8f * dp;
                float wing = Math.abs((float) Math.sin(tSec * 8.0f + i)) * 4.5f * dp;
                fill.setColor(i == 0 ? 0xFFFCE28A : 0xFFF4B6A4);
                canvas.drawOval(bx - wing - 1.2f * dp, by - 3f * dp, bx, by + 3f * dp, fill);
                canvas.drawOval(bx, by - 3f * dp, bx + wing + 1.2f * dp, by + 3f * dp, fill);
            }
        } else if (currentPhase == OrchardLockTime.Phase.DUSK) {
            // Sparse drifting leaves at dusk
            for (int i = 0; i < 3; i++) {
                float p = (tSec * 0.14f + i * 0.34f) % 1f;
                float lx = w * (0.28f + i * 0.24f) + (float) Math.sin(p * Math.PI * 2f) * 14f * dp;
                float ly = sceneT + p * bandH * 0.85f;
                fill.setColor(i == 1 ? 0xFFD98A54 : 0xFFB8744A);
                canvas.drawOval(lx - 4f * dp, ly - 2f * dp, lx + 4f * dp, ly + 2f * dp, fill);
            }
        }
    }
}
