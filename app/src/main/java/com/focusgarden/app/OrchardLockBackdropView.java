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

    private static final float[][] APPLE_OFFSETS = {
            {0.095f, 0.135f, 1.05f},
            {0.225f, 0.255f, 0.95f},
            {0.295f, 0.435f, 0.92f},
            {0.045f, 0.465f, 0.98f}
    };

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
    private Bitmap grainBitmap;
    private final RectF grainSrc = new RectF();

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
        boolean darkSky = !pal.lightBars;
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
        drawAppleTree(canvas, w, sceneT, sceneB, bandH, pal, lineW, tSec);

        // 6. Continuous bottom meadow spanning seamlessly behind icons, quote & pebble buttons
        float meadowEdgeY = sceneB - bandH * 0.025f;
        drawBottomMeadow(canvas, w, h, meadowEdgeY, bandH, pal, lineW);

        // 7. Lantern & gardener companion (respects FocusState.gardenerCompanion)
        boolean showGardener = state != null && state.gardenerCompanion;
        float lanternX = showGardener ? w * 0.468f : w * 0.520f;
        float lanternY = meadowEdgeY - bandH * 0.048f;
        float glowScale = mode == Mode.SLEEP ? 0.46f : 1.0f;
        drawLantern(canvas, w, lanternX, lanternY, bandH, pal, lineW, tSec, glowScale);

        if (showGardener) {
            drawGardener(canvas, w, sceneT, meadowEdgeY + bandH * 0.022f, bandH, pal, lineW, tSec);
        }

        // 8. Foreground grassy transition details (daisies, tufts, pebbles) + bottom flank tufts
        drawMeadowDetails(canvas, w, h, meadowEdgeY, bandH, pal, lineW, showGardener);

        // 9. Atmospheric motion accents (fireflies / butterflies / autumn leaves)
        drawAtmosphereAccents(canvas, w, sceneT, sceneB, bandH, pal, tSec, lineW);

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
        float step = 22f * dp;
        float dotR = 1.05f * dp;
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

        // Low-contrast static paper grain tiled softly
        if (grainBitmap == null) {
            grainBitmap = buildGrainBitmap();
        }
        if (grainBitmap != null) {
            grainSrc.set(0f, 0f, w, h);
            fill.setAlpha(18);
            int gw = grainBitmap.getWidth();
            int gh = grainBitmap.getHeight();
            for (int y = 0; y < h; y += gh) {
                for (int x = 0; x < w; x += gw) {
                    canvas.drawBitmap(grainBitmap, x, y, fill);
                }
            }
            fill.setAlpha(255);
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
        path.cubicTo(w * 0.73f, midY - bandH * 0.05f, w * 0.87f, midY - bandH * 0.01f, w * 0.74f, midY + bandH * 0.12f);
        path.cubicTo(w * 0.67f, midY + bandH * 0.18f, w * 0.85f, sceneB - bandH * 0.24f, w * 0.90f, sceneB - bandH * 0.14f);
        path.lineTo(w * 1.04f, sceneB - bandH * 0.08f);
        path.cubicTo(w * 0.94f, sceneB - bandH * 0.24f, w * 0.79f, midY + bandH * 0.14f, w * 0.83f, midY + bandH * 0.04f);
        path.cubicTo(w * 0.92f, midY - bandH * 0.04f, w * 0.79f, midY - bandH * 0.07f, w * 0.80f, midY - bandH * 0.135f);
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

    private void drawAppleTree(Canvas canvas, int w, float sceneT, float sceneB,
                               float bandH, OrchardLockTime.Palette pal, float lineW, float tSec) {
        float sway = (!OrchardLockTime.isDarkPhase(currentPhase) && !RedeemUi.reducedMotion(getContext()))
                ? (float) Math.sin(tSec * 0.85f) * 0.65f : 0f;
        float treeBaseY = sceneB - bandH * 0.04f;
        float crownTopY = sceneT + 14f * dp + bandH * 0.04f;
        float crownW = w * 0.35f;
        float crownH = Math.max(78f * dp, (treeBaseY - crownTopY) * 0.56f);
        float branchJoinY = crownTopY + crownH * 0.88f;

        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);

        // Trunk & stout right-extending branch anchored cleanly on meadow
        path.reset();
        path.moveTo(-8f, treeBaseY + 14f * dp);
        path.cubicTo(w * 0.03f, treeBaseY - bandH * 0.05f, w * 0.062f, treeBaseY - bandH * 0.24f, w * 0.058f, crownTopY + crownH * 0.68f);
        path.lineTo(w * 0.145f, crownTopY + crownH * 0.66f);
        path.cubicTo(w * 0.138f, branchJoinY - bandH * 0.03f, w * 0.195f, branchJoinY + 2f * dp, w * 0.268f, branchJoinY - 6f * dp);
        path.lineTo(w * 0.262f, branchJoinY + 7f * dp);
        path.cubicTo(w * 0.190f, branchJoinY + 16f * dp, w * 0.130f, branchJoinY + 24f * dp, w * 0.168f, treeBaseY + 14f * dp);
        path.close();
        fill.setColor(pal.treeTrunk);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Subtle bark grooves
        stroke.setStrokeWidth(lineW * 0.72f);
        canvas.drawLine(w * 0.088f, treeBaseY - bandH * 0.06f, w * 0.090f, treeBaseY - bandH * 0.22f, stroke);
        canvas.drawLine(w * 0.118f, treeBaseY - bandH * 0.02f, w * 0.114f, treeBaseY - bandH * 0.15f, stroke);
        stroke.setStrokeWidth(lineW);

        // Hanging wooden birdhouse clearly below the right branch in the open gap
        float bhX = w * 0.215f;
        float branchBottomY = branchJoinY + 9f * dp;
        float bhTop = branchBottomY + 12f * dp;
        float bhSwing = (!RedeemUi.reducedMotion(getContext())) ? (float) Math.sin(tSec * 1.15f) * 1.3f : 0f;
        canvas.save();
        canvas.rotate(bhSwing, bhX, branchBottomY);
        canvas.drawLine(bhX, branchBottomY - 2f * dp, bhX, bhTop, stroke);
        rect.set(bhX - 11f * dp, bhTop + 5f * dp, bhX + 11f * dp, bhTop + 26f * dp);
        fill.setColor(0xFFCBB288);
        canvas.drawRect(rect, fill);
        canvas.drawRect(rect, stroke);
        path.reset();
        path.moveTo(bhX - 15f * dp, bhTop + 7f * dp);
        path.lineTo(bhX, bhTop - 2f * dp);
        path.lineTo(bhX + 15f * dp, bhTop + 7f * dp);
        path.close();
        fill.setColor(0xFF9C7B5C);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);
        fill.setColor(pal.ink);
        canvas.drawCircle(bhX, bhTop + 14f * dp, 3.6f * dp, fill);
        canvas.drawLine(bhX, bhTop + 20f * dp, bhX + 6f * dp, bhTop + 20f * dp, stroke);
        canvas.restore();

        // Unified scalloped cloud-like canopy (no hard inner blob strokes!)
        canvas.save();
        canvas.rotate(sway, w * 0.12f, crownTopY + crownH * 0.72f);
        buildScallopedCanopy(path, -14f * dp, crownTopY + crownH * 0.43f, crownW, crownH * 0.47f);
        fill.setColor(pal.foliageMain);
        canvas.drawPath(path, fill);

        // Soft un-stroked shadow & sunlit highlight layers clipped inside canopy
        canvas.save();
        canvas.clipPath(path);
        fill.setColor(pal.foliageDark);
        canvas.drawOval(-24f * dp, crownTopY + crownH * 0.56f, crownW * 1.06f, crownTopY + crownH * 1.08f, fill);
        canvas.drawOval(crownW * 0.46f, crownTopY + crownH * 0.46f, crownW * 1.12f, crownTopY + crownH * 0.96f, fill);
        fill.setColor(pal.foliageLight);
        canvas.drawOval(-16f * dp, crownTopY - crownH * 0.08f, crownW * 0.72f, crownTopY + crownH * 0.48f, fill);
        canvas.drawOval(crownW * 0.36f, crownTopY + crownH * 0.08f, crownW * 0.92f, crownTopY + crownH * 0.54f, fill);
        // Subtle organic leaf cluster accent ticks
        stroke.setColor((pal.ink & 0x00FFFFFF) | 0x48000000);
        stroke.setStrokeWidth(lineW * 0.78f);
        subRect.set(w * 0.14f, crownTopY + crownH * 0.24f, w * 0.21f, crownTopY + crownH * 0.36f);
        canvas.drawArc(subRect, 15f, 125f, false, stroke);
        subRect.set(w * 0.05f, crownTopY + crownH * 0.44f, w * 0.12f, crownTopY + crownH * 0.55f);
        canvas.drawArc(subRect, 30f, 115f, false, stroke);
        subRect.set(w * 0.23f, crownTopY + crownH * 0.52f, w * 0.29f, crownTopY + crownH * 0.62f);
        canvas.drawArc(subRect, 20f, 120f, false, stroke);
        canvas.restore();

        // Single crisp outer ink contour around entire canopy
        stroke.setColor(pal.ink);
        stroke.setStrokeWidth(lineW);
        canvas.drawPath(path, stroke);

        // Red apples balanced across the crown
        for (float[] a : APPLE_OFFSETS) {
            float ax = w * a[0];
            float ay = crownTopY + crownH * (a[1] + 0.10f);
            float ar = 7.4f * dp * a[2];
            drawApple(canvas, ax, ay, ar, pal.ink, lineW * 0.85f);
        }
        canvas.restore();
    }

    private void buildScallopedCanopy(Path out, float leftX, float cy, float width, float ry) {
        out.reset();
        float rightX = leftX + width;
        float topY = cy - ry;
        float botY = cy + ry;
        out.moveTo(leftX, botY * 0.99f);
        out.lineTo(leftX, topY + ry * 0.18f);
        // Top scalloped cloud edge
        out.quadTo(leftX + width * 0.12f, topY - ry * 0.28f, leftX + width * 0.28f, topY - ry * 0.08f);
        out.quadTo(leftX + width * 0.48f, topY - ry * 0.34f, leftX + width * 0.66f, topY - ry * 0.04f);
        out.quadTo(leftX + width * 0.85f, topY - ry * 0.14f, rightX * 0.92f, topY + ry * 0.26f);
        // Right rounded scalloped edge
        out.quadTo(rightX * 1.12f, topY + ry * 0.56f, rightX * 0.98f, cy + ry * 0.08f);
        out.quadTo(rightX * 1.10f, cy + ry * 0.48f, rightX * 0.92f, botY - ry * 0.22f);
        // Bottom scalloped underside
        out.quadTo(leftX + width * 0.78f, botY + ry * 0.16f, leftX + width * 0.60f, botY - ry * 0.04f);
        out.quadTo(leftX + width * 0.42f, botY + ry * 0.18f, leftX + width * 0.22f, botY - ry * 0.02f);
        out.quadTo(leftX + width * 0.08f, botY + ry * 0.12f, leftX, botY * 0.99f);
        out.close();
    }

    private void drawFoliageBlob(Canvas canvas, float cx, float cy, float rx, float ry,
                                 int fillColor, int inkColor, float sw) {
        path.reset();
        int lobes = 9;
        for (int i = 0; i <= lobes; i++) {
            double ang = (Math.PI * 2.0 * i) / lobes;
            float px = cx + (float) Math.cos(ang) * rx;
            float py = cy + (float) Math.sin(ang) * ry;
            if (i == 0) {
                path.moveTo(px, py);
            } else {
                double mid = (Math.PI * 2.0 * (i - 0.5)) / lobes;
                float mx = cx + (float) Math.cos(mid) * rx * 1.18f;
                float my = cy + (float) Math.sin(mid) * ry * 1.18f;
                path.quadTo(mx, my, px, py);
            }
        }
        path.close();
        fill.setColor(fillColor);
        canvas.drawPath(path, fill);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(sw);
        canvas.drawPath(path, stroke);
    }

    private void drawApple(Canvas canvas, float cx, float cy, float r, int inkColor, float sw) {
        // Stem
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(1f, 1.3f * dp));
        canvas.drawLine(cx, cy - r * 0.75f, cx + r * 0.16f, cy - r * 1.45f, stroke);
        // Tiny leaf
        path.reset();
        path.moveTo(cx + r * 0.1f, cy - r * 1.05f);
        path.quadTo(cx + r * 0.85f, cy - r * 1.55f, cx + r * 0.95f, cy - r * 0.85f);
        path.quadTo(cx + r * 0.45f, cy - r * 0.65f, cx + r * 0.1f, cy - r * 1.05f);
        path.close();
        fill.setColor(0xFF7DA363);
        canvas.drawPath(path, fill);
        stroke.setStrokeWidth(sw * 0.8f);
        canvas.drawPath(path, stroke);
        // Apple body
        fill.setColor(0xFFD66451);
        canvas.drawCircle(cx, cy, r, fill);
        canvas.drawCircle(cx, cy, r, stroke);
        // Warm highlight speck
        fill.setColor(0x99FFE7DC);
        canvas.drawOval(cx - r * 0.52f, cy - r * 0.52f, cx - r * 0.12f, cy - r * 0.10f, fill);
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
            float glowR = lh * 2.75f * pulse;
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
            glowPaint.setAlpha(Math.min(255, Math.round(255f * glowStrength)));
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

    private void drawGardener(Canvas canvas, int w, float sceneT, float footY, float bandH,
                              OrchardLockTime.Palette pal, float lineW, float tSec) {
        String id = state != null ? state.orchardGardener : FocusState.GARDENER_DORO;
        boolean useRest = mode == Mode.SLEEP || resting;
        boolean blinking = !useRest && SystemClock.uptimeMillis() < blinkEndMs;
        Bitmap sprite = OrchardDoroArt.companion(getContext(), id, false, useRest, blinking);
        if (sprite == null) return;

        float s = Math.min(w * 0.34f, bandH * 0.72f);
        float cx = w * 0.695f;
        float breath = (mode == Mode.SLEEP && !RedeemUi.reducedMotion(getContext()))
                ? (float) Math.sin(tSec * 1.15f) * 0.012f : 0f;

        // Ground shadow oval anchoring feet onto meadow
        fill.setColor(pal.lightBars ? 0x2A324136 : 0x4C000000);
        rect.set(cx - s * 0.34f, footY - s * 0.06f, cx + s * 0.34f, footY + s * 0.05f);
        canvas.drawOval(rect, fill);

        canvas.save();
        canvas.translate(cx, footY);
        canvas.scale(1f - breath * 0.5f, 1f + breath);

        if (mode == Mode.SLEEP) {
            spritePaint.setColorFilter(SLEEP_DIM_TINT);
        } else if (currentPhase == OrchardLockTime.Phase.NIGHT) {
            spritePaint.setColorFilter(NIGHT_TINT);
        } else if (currentPhase == OrchardLockTime.Phase.DUSK) {
            spritePaint.setColorFilter(DUSK_TINT);
        } else {
            spritePaint.setColorFilter(null);
        }
        rect.set(-s * 0.50f, -s * 0.925f, s * 0.50f, s * 0.075f);
        canvas.drawBitmap(sprite, null, rect, spritePaint);
        spritePaint.setColorFilter(null);

        // Mode-specific foreground companion props (never cover eyes/face!)
        if (mode == Mode.FOCUS) {
            if (!useRest) {
                drawOpenStorybook(canvas, s, pal.ink, lineW, tSec);
            } else {
                drawClosedBookBeside(canvas, s, pal.ink, lineW);
            }
        } else if (mode == Mode.PURPOSE) {
            drawFoldedMap(canvas, s, pal.ink, lineW);
        } else {
            drawCozyBlanket(canvas, s, pal.ink, lineW);
        }
        canvas.restore();
    }

    private void drawOpenStorybook(Canvas canvas, float s, int inkColor, float lineW, float tSec) {
        float bx = 0f;
        float by = -s * 0.19f;
        float bw = s * 0.21f;
        float bh = s * 0.18f;
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(1f, lineW * 0.88f));

        canvas.save();
        canvas.rotate(-4f, bx, by);

        // Hardcover outer back rim
        path.reset();
        path.moveTo(bx, by + bh * 0.56f);
        path.lineTo(bx - bw * 0.98f, by + bh * 0.34f);
        path.lineTo(bx - bw * 0.84f, by - bh * 0.52f);
        path.lineTo(bx, by - bh * 0.32f);
        path.lineTo(bx + bw * 0.84f, by - bh * 0.52f);
        path.lineTo(bx + bw * 0.98f, by + bh * 0.34f);
        path.close();
        fill.setColor(0xFFCBBBA0);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Left cream page
        path.reset();
        path.moveTo(bx, by + bh * 0.45f);
        path.quadTo(bx - bw * 0.46f, by + bh * 0.54f, bx - bw * 0.92f, by + bh * 0.25f);
        path.lineTo(bx - bw * 0.78f, by - bh * 0.48f);
        path.quadTo(bx - bw * 0.40f, by - bh * 0.25f, bx, by - bh * 0.34f);
        path.close();
        fill.setColor(0xFFFAF0D7);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Right cream page
        path.reset();
        path.moveTo(bx, by + bh * 0.45f);
        path.quadTo(bx + bw * 0.46f, by + bh * 0.54f, bx + bw * 0.92f, by + bh * 0.25f);
        path.lineTo(bx + bw * 0.78f, by - bh * 0.48f);
        path.quadTo(bx + bw * 0.40f, by - bh * 0.25f, bx, by - bh * 0.34f);
        path.close();
        fill.setColor(0xFFF3E4C2);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Cute whale emblem on outer right cover
        fill.setColor(0xFF6B8FB4);
        canvas.drawOval(bx + bw * 0.16f, by - bh * 0.08f, bx + bw * 0.62f, by + bh * 0.22f, fill);
        canvas.drawLine(bx + bw * 0.59f, by + bh * 0.08f, bx + bw * 0.72f, by - bh * 0.04f, stroke);

        // Subtle periodic page flip every ~30s while running
        if (running && !RedeemUi.reducedMotion(getContext())) {
            long flipPhase = elapsedMs % PAGE_FLIP_CYCLE_MS;
            if (flipPhase > PAGE_FLIP_CYCLE_MS - PAGE_FLIP_DURATION_MS) {
                float p = (flipPhase - (PAGE_FLIP_CYCLE_MS - PAGE_FLIP_DURATION_MS)) / (float) PAGE_FLIP_DURATION_MS;
                float foldX = bx + (float) Math.cos(p * Math.PI) * bw * 0.76f;
                float liftY = -(float) Math.sin(p * Math.PI) * bh * 0.36f;
                path.reset();
                path.moveTo(bx, by + bh * 0.45f);
                path.lineTo(foldX, by + bh * 0.22f + liftY);
                path.lineTo(foldX * 0.92f, by - bh * 0.46f + liftY);
                path.lineTo(bx, by - bh * 0.34f);
                path.close();
                fill.setColor(0xFFFFF8E8);
                canvas.drawPath(path, fill);
                canvas.drawPath(path, stroke);
            }
        }

        // Tiny cream hand ovals holding left/right edges
        fill.setColor(0xFFFCEFE4);
        canvas.drawOval(bx - bw * 1.02f, by - bh * 0.06f, bx - bw * 0.76f, by + bh * 0.20f, fill);
        canvas.drawOval(bx - bw * 1.02f, by - bh * 0.06f, bx - bw * 0.76f, by + bh * 0.20f, stroke);
        canvas.drawOval(bx + bw * 0.76f, by - bh * 0.06f, bx + bw * 1.02f, by + bh * 0.20f, fill);
        canvas.drawOval(bx + bw * 0.76f, by - bh * 0.06f, bx + bw * 1.02f, by + bh * 0.20f, stroke);

        canvas.restore();
    }

    private void drawClosedBookBeside(Canvas canvas, float s, int inkColor, float lineW) {
        float bx = -s * 0.44f;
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

    private void drawCozyBlanket(Canvas canvas, float s, int inkColor, float lineW) {
        float by = -s * 0.145f;
        float bw = s * 0.29f;
        float bh = s * 0.16f;
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(Math.max(1f, lineW * 0.9f));

        // Cozy draped blanket body tucked across lap & knees
        path.reset();
        path.moveTo(-bw, by + bh * 0.65f);
        path.cubicTo(-bw * 1.06f, by - bh * 0.10f, -bw * 0.48f, by - bh * 0.56f, 0f, by - bh * 0.46f);
        path.cubicTo(bw * 0.48f, by - bh * 0.56f, bw * 1.06f, by - bh * 0.10f, bw, by + bh * 0.65f);
        path.quadTo(0f, by + bh * 0.84f, -bw, by + bh * 0.65f);
        path.close();
        fill.setColor(0xFFC9B5A4);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Soft folded cream quilt collar along top rim
        path.reset();
        path.moveTo(-bw * 0.84f, by - bh * 0.16f);
        path.quadTo(0f, by - bh * 0.52f, bw * 0.84f, by - bh * 0.16f);
        path.quadTo(0f, by - bh * 0.24f, -bw * 0.84f, by - bh * 0.16f);
        path.close();
        fill.setColor(0xFFE7DACB);
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);

        // Gentle knitted stripe & stitch accent
        stroke.setColor(0x88836C5A);
        stroke.setStrokeWidth(2.0f * dp);
        path.reset();
        path.moveTo(-bw * 0.80f, by + bh * 0.26f);
        path.quadTo(0f, by + bh * 0.44f, bw * 0.80f, by + bh * 0.26f);
        canvas.drawPath(path, stroke);
        stroke.setColor(inkColor);
        stroke.setStrokeWidth(lineW);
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

        // Little white daisies with yellow centers along foreground ridge
        for (float[] d : DAISY_SPECS) {
            drawDaisy(canvas, w * d[0], meadowEdgeY + (d[1] - 0.94f) * bandH * 0.8f, 4.8f * dp * d[2], pal.ink);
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
