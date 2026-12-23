package com.focusgarden.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Japanese journal / flat ink-outline sketch illustration engine for the Abstinence orchard,
 * 6 tree species across 4 growth stages, 6 fruits, empty-pot sketch, and leaf particles.
 * Zero bitmap dependencies; reusable UI-thread Paint/Path/RectF state avoids per-frame churn.
 */
final class JournalOrchardArt {
    private static final int LIGHT_INK = 0xFF4A3F35;
    private static final int LIGHT_INK_SOFT = 0xFF7B6F63;
    private static final int DARK_INK = 0xFF141D1B;
    private static final int DARK_INK_SOFT = 0xFF263832;

    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint STROKE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint DASH_STROKE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint DOT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final Path SUB_PATH = new Path();
    private static final RectF RECT = new RectF();
    private static final RectF SUB_RECT = new RectF();
    private static final DashPathEffect GUARD_DASH = new DashPathEffect(new float[]{8f, 6f}, 0f);

    static {
        FILL.setStyle(Paint.Style.FILL);
        STROKE.setStyle(Paint.Style.STROKE);
        STROKE.setStrokeCap(Paint.Cap.ROUND);
        STROKE.setStrokeJoin(Paint.Join.ROUND);
        DASH_STROKE.setStyle(Paint.Style.STROKE);
        DASH_STROKE.setStrokeCap(Paint.Cap.ROUND);
        DASH_STROKE.setPathEffect(GUARD_DASH);
        DOT.setStyle(Paint.Style.FILL);
    }

    private JournalOrchardArt() {}

    static int inkColor(boolean dark) {
        return dark ? DARK_INK : LIGHT_INK;
    }

    static int softInkColor(boolean dark) {
        return dark ? DARK_INK_SOFT : LIGHT_INK_SOFT;
    }

    private static int applyAlpha(int color, int alpha) {
        int a = ((color >>> 24) & 0xFF) * Math.max(0, Math.min(255, alpha)) / 255;
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static float strokeWidthFor(float refSize, float ratio, float minPx, float maxPx) {
        return Math.max(minPx, Math.min(maxPx, refSize * ratio));
    }

    static void drawOrchardBackdrop(Canvas canvas, float w, float h, boolean dark,
                                    float timeSec, boolean reducedMotion) {
        if (w <= 0f || h <= 0f) return;
        int ink = inkColor(dark);
        int softInk = softInkColor(dark);
        float sw = strokeWidthFor(h, 0.0085f, 2.0f, 4.2f);

        // 1. Flat pastel stationery sky wash blended with active theme paper
        FILL.setColor(dark
                ? AbstinenceUi.nookBlend(0xFF141E22, GardenUi.PAPER, 0.35f)
                : AbstinenceUi.nookBlend(0xFFF6F8F2, GardenUi.PAPER, 0.32f));
        canvas.drawRect(0f, 0f, w, h, FILL);

        // 2. Subtle notebook dot-grid across sky area
        drawDotGrid(canvas, w, h * 0.72f, dark);

        // 3. Hand-drawn sun / gliding birds (day) or crescent moon, stars & drifting cloud (night)
        float t = reducedMotion ? 0f : timeSec;
        if (dark) {
            int celestialInk = 0xFF2B342E;
            drawCrescentMoon(canvas, w * 0.14f, h * 0.28f, Math.min(w, h) * 0.082f, celestialInk, sw * 0.78f);
            float nightCloudX = (w * 0.72f + t * 2.2f) % (w * 1.18f) - w * 0.09f;
            drawCloud(canvas, nightCloudX, h * 0.28f, h * 0.072f, true, 0xFF1A2524, sw * 0.58f);
            drawTinyStar(canvas, w * 0.26f, h * 0.21f, h * 0.018f, 0xFFF6DF8D, celestialInk, sw * 0.44f);
            drawTinyStar(canvas, w * 0.39f, h * 0.31f, h * 0.012f, 0xFFEDE8D5, celestialInk, sw * 0.40f);
            drawTinyStar(canvas, w * 0.52f, h * 0.16f, h * 0.015f, 0xFFEDE8D5, celestialInk, sw * 0.42f);
            drawTinyStar(canvas, w * 0.66f, h * 0.22f, h * 0.013f, 0xFFEDE8D5, celestialInk, sw * 0.40f);
            drawTinyStar(canvas, w * 0.87f, h * 0.21f, h * 0.018f, 0xFFF6DF8D, celestialInk, sw * 0.44f);
        } else {
            drawHandSun(canvas, w * 0.86f, h * 0.26f, Math.min(w, h) * 0.082f, ink, sw * 0.85f, t);
            float c1x = (w * 0.22f + t * 5.0f) % (w * 1.18f) - w * 0.09f;
            float c2x = (w * 0.58f + t * 3.2f) % (w * 1.22f) - w * 0.11f;
            drawCloud(canvas, c1x, h * 0.26f, h * 0.090f, false, ink, sw * 0.76f);
            drawCloud(canvas, c2x, h * 0.19f, h * 0.068f, false, ink, sw * 0.70f);
            drawMiniBird(canvas, w * 0.40f + (float) Math.sin(t * 0.7f) * 4f, h * 0.21f, h * 0.022f, softInk, sw * 0.62f);
            drawMiniBird(canvas, w * 0.45f + (float) Math.sin(t * 0.7f + 0.8f) * 3f, h * 0.25f, h * 0.018f, softInk, sw * 0.58f);
        }

        // 4. Back rolling hill
        PATH.reset();
        PATH.moveTo(-sw, h + sw);
        PATH.lineTo(-sw, h * 0.65f);
        PATH.cubicTo(w * 0.22f, h * 0.53f, w * 0.42f, h * 0.66f, w * 0.64f, h * 0.58f);
        PATH.cubicTo(w * 0.80f, h * 0.52f, w * 0.93f, h * 0.56f, w + sw, h * 0.61f);
        PATH.lineTo(w + sw, h + sw);
        PATH.close();
        FILL.setColor(dark ? 0xFF233831 : 0xFFDCEFD2);
        canvas.drawPath(PATH, FILL);

        STROKE.setColor(softInk);
        STROKE.setStrokeWidth(sw * 0.78f);
        PATH.reset();
        PATH.moveTo(-sw, h * 0.65f);
        PATH.cubicTo(w * 0.22f, h * 0.53f, w * 0.42f, h * 0.66f, w * 0.64f, h * 0.58f);
        PATH.cubicTo(w * 0.80f, h * 0.52f, w * 0.93f, h * 0.56f, w + sw, h * 0.61f);
        canvas.drawPath(PATH, STROKE);

        // 5. Back-ridge storytelling elements: hedges, wooden fence, tiny cottage
        drawHedgeBush(canvas, w * 0.045f, h * 0.645f, h * 0.068f, dark, ink, sw * 0.68f);
        drawMiniFence(canvas, w * 0.088f, h * 0.625f, h * 0.066f, dark, ink, sw * 0.66f);
        drawMiniCottage(canvas, w * 0.895f, h * 0.598f, h * 0.145f, dark, ink, sw * 0.66f);
        drawHedgeBush(canvas, w * 0.96f, h * 0.620f, h * 0.062f, dark, ink, sw * 0.66f);

        // 6. Front meadow hill
        PATH.reset();
        PATH.moveTo(-sw, h + sw);
        PATH.lineTo(-sw, h * 0.74f);
        PATH.cubicTo(w * 0.28f, h * 0.65f, w * 0.62f, h * 0.73f, w + sw, h * 0.68f);
        PATH.lineTo(w + sw, h + sw);
        PATH.close();
        FILL.setColor(dark ? 0xFF2D493F : 0xFFC8E5BA);
        canvas.drawPath(PATH, FILL);

        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.92f);
        PATH.reset();
        PATH.moveTo(-sw, h * 0.74f);
        PATH.cubicTo(w * 0.28f, h * 0.65f, w * 0.62f, h * 0.73f, w + sw, h * 0.68f);
        canvas.drawPath(PATH, STROKE);

        // 7. Foreground journal elements: birdhouse, pebble footpath, mushrooms, daisies, grass & fireflies
        int grassInk = dark ? 0x6684AD92 : softInk;
        drawBirdhouse(canvas, w * 0.078f, h * 0.805f, h * 0.125f, dark, ink, sw * 0.64f);
        drawSteppingStones(canvas, w * 0.145f, h * 0.905f, h * 0.052f, dark, ink, sw * 0.62f);
        drawMiniMushroom(canvas, w * 0.045f, h * 0.885f, h * 0.044f, dark, ink, sw * 0.56f);
        drawMiniMushroom(canvas, w * 0.925f, h * 0.868f, h * 0.040f, dark, ink, sw * 0.54f);
        drawGrassTicks(canvas, w * 0.115f, h * 0.79f, h * 0.030f, grassInk, sw * 0.62f);
        drawGrassTicks(canvas, w * 0.49f, h * 0.78f, h * 0.025f, grassInk, sw * 0.56f);
        drawGrassTicks(canvas, w * 0.86f, h * 0.84f, h * 0.034f, grassInk, sw * 0.64f);
        drawGrassTicks(canvas, w * 0.77f, h * 0.74f, h * 0.026f, grassInk, sw * 0.58f);
        drawDaisy(canvas, w * 0.23f, h * 0.80f, h * 0.023f, dark, ink, sw * 0.54f);
        drawDaisy(canvas, w * 0.49f, h * 0.93f, h * 0.020f, dark, ink, sw * 0.50f);
        drawDaisy(canvas, w * 0.84f, h * 0.79f, h * 0.024f, dark, ink, sw * 0.54f);
        drawDaisy(canvas, w * 0.90f, h * 0.91f, h * 0.020f, dark, ink, sw * 0.50f);
        if (dark) {
            float fp1 = 0.5f + 0.5f * (float) Math.sin(t * 2.1f);
            float fp2 = 0.5f + 0.5f * (float) Math.sin(t * 1.7f + 1.8f);
            float fp3 = 0.5f + 0.5f * (float) Math.sin(t * 2.4f + 3.2f);
            drawFirefly(canvas, w * 0.13f, h * 0.73f - fp1 * 4f, h * 0.008f, fp1);
            drawFirefly(canvas, w * 0.56f, h * 0.77f - fp2 * 4f, h * 0.007f, fp2);
            drawFirefly(canvas, w * 0.82f, h * 0.71f - fp3 * 4f, h * 0.008f, fp3);
        }
    }

    static void drawEmptyGardenSpot(Canvas canvas, float w, float h, boolean dark) {
        int ink = inkColor(dark);
        float sw = strokeWidthFor(h, 0.009f, 2.0f, 3.8f);
        float cx = w * 0.50f;
        float gy = h * 0.845f;
        float rx = h * 0.125f;
        float ry = h * 0.036f;

        // Tilled earth oval patch
        RECT.set(cx - rx, gy - ry, cx + rx, gy + ry);
        FILL.setColor(dark ? 0xFF6B533F : 0xFFE6C8A2);
        canvas.drawOval(RECT, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.88f);
        canvas.drawOval(RECT, STROKE);

        // Little soil texture dashes
        DOT.setColor(dark ? 0xFF3E3024 : 0xFFB89268);
        canvas.drawCircle(cx - rx * 0.45f, gy + ry * 0.10f, sw * 0.72f, DOT);
        canvas.drawCircle(cx + rx * 0.42f, gy + ry * 0.18f, sw * 0.65f, DOT);
        canvas.drawCircle(cx + rx * 0.12f, gy + ry * 0.42f, sw * 0.55f, DOT);

        // Plump tucked seed waiting to sprout
        canvas.save();
        canvas.rotate(-16f, cx, gy - ry * 0.28f);
        RECT.set(cx - h * 0.034f, gy - ry * 0.95f, cx + h * 0.034f, gy + ry * 0.30f);
        FILL.setColor(dark ? 0xFFB88850 : 0xFFD9A668);
        canvas.drawOval(RECT, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.82f);
        canvas.drawOval(RECT, STROKE);
        FILL.setColor(0xBBFFFBF0);
        RECT.set(cx - h * 0.015f, gy - ry * 0.72f, cx - h * 0.002f, gy - ry * 0.42f);
        canvas.drawOval(RECT, FILL);
        canvas.restore();

        // Tiny grass sprout curl next to seed
        STROKE.setColor(dark ? 0xFF81C784 : 0xFF63A658);
        STROKE.setStrokeWidth(sw * 0.82f);
        PATH.reset();
        PATH.moveTo(cx + h * 0.035f, gy - ry * 0.15f);
        PATH.quadTo(cx + h * 0.048f, gy - ry * 1.4f, cx + h * 0.068f, gy - ry * 1.6f);
        canvas.drawPath(PATH, STROKE);

        drawWateringCan(canvas, cx - h * 0.24f, gy + ry * 0.18f, h * 0.21f, dark, ink, sw * 0.80f);
        drawSignpost(canvas, cx + h * 0.23f, gy + ry * 0.12f, h * 0.24f, dark, ink, sw * 0.80f);
    }

    static void drawIslandStageBackdrop(Canvas canvas, float w, float h, float cx, float groundY,
                                        float archRadius, float progressArc, int stageIdx,
                                        boolean dark, float timeSec, boolean reducedMotion) {
        if (w <= 0f || h <= 0f) return;
        int ink = inkColor(dark);
        int softInk = softInkColor(dark);
        float sw = strokeWidthFor(Math.min(w, h), 0.0085f, 2.0f, 3.8f);
        float t = reducedMotion ? 0f : timeSec;

        // 1. Clean pastel stationery paper sky wash + dot-grid blended with active theme
        FILL.setColor(dark
                ? AbstinenceUi.nookBlend(0xFF141E22, GardenUi.PAPER, 0.35f)
                : AbstinenceUi.nookBlend(0xFFF6F8F2, GardenUi.PAPER, 0.32f));
        canvas.drawRect(0f, 0f, w, h, FILL);
        drawDotGrid(canvas, w, h * 0.86f, dark);

        // 2. Ambient sun/moon/clouds/stars
        if (dark) {
            int celestialInk = 0xFF2B342E;
            drawCrescentMoon(canvas, w * 0.13f, h * 0.22f, Math.min(w, h) * 0.088f, celestialInk, sw * 0.76f);
            drawTinyStar(canvas, w * 0.24f, h * 0.16f, h * 0.022f, 0xFFF6DF8D, celestialInk, sw * 0.44f);
            drawTinyStar(canvas, w * 0.84f, h * 0.24f, h * 0.020f, 0xFFF6DF8D, celestialInk, sw * 0.44f);
            drawTinyStar(canvas, w * 0.76f, h * 0.14f, h * 0.015f, 0xFFEDE8D5, celestialInk, sw * 0.40f);
        } else {
            drawHandSun(canvas, w * 0.14f, h * 0.22f, Math.min(w, h) * 0.082f, ink, sw * 0.82f, t);
            float c1x = (w * 0.78f + t * 4.5f) % (w * 1.15f) - w * 0.08f;
            drawCloud(canvas, c1x, h * 0.30f, h * 0.090f, false, ink, sw * 0.75f);
        }

        // 3. Soft distant horizon line for gentle notebook grounding
        STROKE.setColor(dark ? 0x249EB8AA : 0x224A3F35);
        STROKE.setStrokeWidth(sw * 0.65f);
        PATH.reset();
        PATH.moveTo(w * 0.06f, groundY + h * 0.04f);
        PATH.quadTo(w * 0.50f, groundY + h * 0.01f, w * 0.94f, groundY + h * 0.04f);
        canvas.drawPath(PATH, STROKE);

        // 4. Flat clean progress arch framing the tree (theme-aligned)
        float arcCy = groundY - archRadius * 0.20f;
        RECT.set(cx - archRadius, arcCy - archRadius, cx + archRadius, arcCy + archRadius);
        STROKE.setStrokeWidth(sw * 1.45f);
        STROKE.setColor(dark ? 0x22C8D8CE : 0x224A3F35);
        canvas.drawArc(RECT, 175f, 190f, false, STROKE);
        float sweep = Math.max(6f, 190f * Math.max(0f, Math.min(1f, progressArc)));
        STROKE.setColor(GardenUi.BLUE);
        canvas.drawArc(RECT, 175f, sweep, false, STROKE);

        // 5. Hand-drawn pastel grassy hillock mound
        float rx = Math.min(w * 0.34f, archRadius * 1.15f);
        float ry = h * 0.092f;
        PATH.reset();
        PATH.moveTo(cx - rx, groundY + ry * 0.48f);
        PATH.quadTo(cx, groundY - ry * 1.18f, cx + rx, groundY + ry * 0.48f);
        PATH.quadTo(cx, groundY + ry * 0.92f, cx - rx, groundY + ry * 0.48f);
        PATH.close();
        FILL.setColor(dark ? 0xFF2E4B40 : 0xFFCBE7BE);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.92f);
        canvas.drawPath(PATH, STROKE);

        // Inner soil collar under root
        RECT.set(cx - rx * 0.30f, groundY - ry * 0.16f, cx + rx * 0.30f, groundY + ry * 0.22f);
        FILL.setColor(dark ? 0xFF6B533F : 0xFFE3C49E);
        canvas.drawOval(RECT, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.72f);
        canvas.drawOval(RECT, STROKE);

        // Cute grass ticks & tiny daisy on mound
        int grassInk = dark ? 0x6684AD92 : softInk;
        drawGrassTicks(canvas, cx - rx * 0.56f, groundY + ry * 0.14f, h * 0.032f, grassInk, sw * 0.65f);
        drawGrassTicks(canvas, cx + rx * 0.56f, groundY + ry * 0.16f, h * 0.030f, grassInk, sw * 0.62f);
        drawDaisy(canvas, cx + rx * 0.44f, groundY + ry * 0.38f, h * 0.025f, dark, ink, sw * 0.55f);

        if (stageIdx <= 1) {
            drawWateringCan(canvas, cx - rx * 0.64f, groundY + ry * 0.20f, h * 0.22f, dark, ink, sw * 0.78f);
            drawSignpost(canvas, cx + rx * 0.64f, groundY + ry * 0.18f, h * 0.23f, dark, ink, sw * 0.78f);
        }
    }

    static void drawSpecimenMound(Canvas canvas, float cx, float groundY, float rx, float ry, boolean dark) {
        int ink = inkColor(dark);
        float sw = strokeWidthFor(rx * 2f, 0.030f, 1.4f, 2.8f);
        RECT.set(cx - rx, groundY - ry * 0.55f, cx + rx, groundY + ry * 0.90f);
        FILL.setColor(dark ? 0xFF335246 : 0xFFCDE8BF);
        canvas.drawOval(RECT, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawOval(RECT, STROKE);

        int grassInk = dark ? 0x6684AD92 : softInkColor(dark);
        drawGrassTicks(canvas, cx - rx * 0.52f, groundY + ry * 0.15f, Math.max(4f, ry * 0.95f),
                grassInk, sw * 0.75f);
        drawGrassTicks(canvas, cx + rx * 0.48f, groundY + ry * 0.10f, Math.max(3.5f, ry * 0.85f),
                grassInk, sw * 0.72f);
    }

    static void drawTree(Canvas canvas, TreeCatalog.Species species, int stageIdx,
                         float left, float top, float size, boolean dark) {
        if (size <= 2f) return;
        String id = species == null ? "apple" : species.id();
        int ink = inkColor(dark);
        float sw = strokeWidthFor(size, 0.019f, 1.4f, 3.8f);
        float cx = left + size * 0.50f;
        float gy = top + size * 0.89f;

        if (stageIdx <= 0) {
            drawStage0Sprout(canvas, cx, gy, size, id, dark, ink, sw);
        } else if (stageIdx == 1) {
            drawStage1Sapling(canvas, cx, gy, size, id, dark, ink, sw);
        } else {
            drawStage2Or3MatureTree(canvas, left, top, size, id, stageIdx >= 3, dark, ink, sw);
        }
    }

    private static int canopyFill(String id, boolean dark) {
        return switch (id) {
            case "lemon" -> dark ? 0xFF568560 : 0xFFBCE0A2;
            case "peach" -> dark ? 0xFF518061 : 0xFFB0DBA5;
            case "orange" -> dark ? 0xFF487553 : 0xFF9CD08B;
            case "cherry" -> dark ? 0xFF507E5F : 0xFFAAD89E;
            case "pear" -> dark ? 0xFF537B59 : 0xFFB2D796;
            default -> dark ? 0xFF4C7C59 : 0xFFA6D693;
        };
    }

    private static int canopyShade(String id, boolean dark) {
        return switch (id) {
            case "lemon" -> dark ? 0xFF426B4B : 0xFFA3CC85;
            case "peach" -> dark ? 0xFF3E684D : 0xFF96C78B;
            case "orange" -> dark ? 0xFF375D41 : 0xFF83B972;
            case "cherry" -> dark ? 0xFF3D664B : 0xFF90C384;
            case "pear" -> dark ? 0xFF406346 : 0xFF98C27C;
            default -> dark ? 0xFF3B6447 : 0xFF8CBE79;
        };
    }

    private static int canopyHighlight(boolean dark) {
        return dark ? 0x20EBF8EE : 0x52FFFDF4;
    }

    private static int trunkFill(String id, boolean dark) {
        return switch (id) {
            case "lemon" -> dark ? 0xFF8C7761 : 0xFFD9C3A3;
            case "pear" -> dark ? 0xFF836D57 : 0xFFC7A882;
            default -> dark ? 0xFF86664E : 0xFFC99E76;
        };
    }

    private static int blossomFill(String id, boolean dark) {
        return switch (id) {
            case "peach" -> dark ? 0xFFD496A9 : 0xFFFAD7E1;
            case "cherry" -> dark ? 0xFFE3B9C5 : 0xFFFFF1F5;
            case "lemon" -> dark ? 0xFFE8E2B0 : 0xFFFFFCE0;
            default -> dark ? 0xFFE6EBDF : 0xFFFFFDF7;
        };
    }

    private static void drawStage0Sprout(Canvas canvas, float cx, float gy, float s,
                                         String id, boolean dark, int ink, float sw) {
        // Tiny soil pebble mound
        RECT.set(cx - s * 0.13f, gy - s * 0.036f, cx + s * 0.13f, gy + s * 0.025f);
        FILL.setColor(dark ? 0xFF6B533F : 0xFFE3C49E);
        canvas.drawOval(RECT, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.88f);
        canvas.drawOval(RECT, STROKE);

        // Curved tender stem
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 1.15f);
        PATH.reset();
        PATH.moveTo(cx, gy - s * 0.01f);
        PATH.quadTo(cx - s * 0.02f, gy - s * 0.14f, cx + s * 0.01f, gy - s * 0.23f);
        canvas.drawPath(PATH, STROKE);

        int leafCol = canopyFill(id, dark);
        drawFlatLeaf(canvas, cx + s * 0.01f, gy - s * 0.22f, s * 0.15f, -32f, leafCol, ink, sw * 0.90f);
        drawFlatLeaf(canvas, cx - s * 0.005f, gy - s * 0.18f, s * 0.125f, -148f, canopyShade(id, dark), ink, sw * 0.90f);
    }

    private static void drawStage1Sapling(Canvas canvas, float cx, float gy, float s,
                                          String id, boolean dark, int ink, float sw) {
        // Slender tapered trunk
        PATH.reset();
        PATH.moveTo(cx - s * 0.042f, gy);
        PATH.quadTo(cx - s * 0.026f, gy - s * 0.22f, cx - s * 0.018f, gy - s * 0.36f);
        PATH.lineTo(cx + s * 0.018f, gy - s * 0.36f);
        PATH.quadTo(cx + s * 0.026f, gy - s * 0.22f, cx + s * 0.042f, gy);
        PATH.close();
        FILL.setColor(trunkFill(id, dark));
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.95f);
        canvas.drawPath(PATH, STROKE);

        // Small side twig
        STROKE.setStrokeWidth(sw * 0.85f);
        canvas.drawLine(cx + s * 0.01f, gy - s * 0.22f, cx + s * 0.095f, gy - s * 0.31f, STROKE);

        // Fluffy small sapling crown (3 overlapping flat pastel ovals + ink contour)
        int mainFill = canopyFill(id, dark);
        int shade = canopyShade(id, dark);
        float cy = gy - s * 0.45f;

        PATH.reset();
        PATH.addCircle(cx - s * 0.085f, cy + s * 0.025f, s * 0.115f, Path.Direction.CW);
        PATH.addCircle(cx + s * 0.090f, cy + s * 0.020f, s * 0.110f, Path.Direction.CW);
        PATH.addCircle(cx, cy - s * 0.055f, s * 0.135f, Path.Direction.CW);
        FILL.setColor(mainFill);
        canvas.drawPath(PATH, FILL);

        // Subtle flat shade crescent on lower-right
        canvas.save();
        canvas.clipPath(PATH);
        FILL.setColor(shade);
        canvas.drawCircle(cx + s * 0.06f, cy + s * 0.12f, s * 0.17f, FILL);
        FILL.setColor(canopyHighlight(dark));
        canvas.drawCircle(cx - s * 0.055f, cy - s * 0.10f, s * 0.075f, FILL);
        canvas.restore();

        // Outer crisp hand-drawn silhouette around cluster
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.95f);
        PATH.reset();
        PATH.moveTo(cx - s * 0.085f, cy + s * 0.135f);
        PATH.cubicTo(cx - s * 0.225f, cy + s * 0.125f, cx - s * 0.230f, cy - s * 0.075f, cx - s * 0.115f, cy - s * 0.10f);
        PATH.cubicTo(cx - s * 0.085f, cy - s * 0.225f, cx + s * 0.090f, cy - s * 0.220f, cx + s * 0.115f, cy - s * 0.10f);
        PATH.cubicTo(cx + s * 0.225f, cy - s * 0.075f, cx + s * 0.225f, cy + s * 0.125f, cx + s * 0.085f, cy + s * 0.135f);
        PATH.quadTo(cx, cy + s * 0.16f, cx - s * 0.085f, cy + s * 0.135f);
        canvas.drawPath(PATH, STROKE);

        // Tiny leaf texture mark
        drawLeafVMark(canvas, cx - s * 0.045f, cy - s * 0.03f, s * 0.035f, ink, sw * 0.65f);
        drawFlatLeaf(canvas, cx + s * 0.105f, gy - s * 0.30f, s * 0.085f, -24f, mainFill, ink, sw * 0.78f);
    }

    private static void drawStage2Or3MatureTree(Canvas canvas, float left, float top, float s,
                                                String id, boolean blooming, boolean dark,
                                                int ink, float sw) {
        float cx = left + s * 0.50f;
        float gy = top + s * 0.89f;
        float trunkTopY = top + s * 0.54f;

        // 1. Trunk with subtle organic taper & root flare
        float botHalf = switch (id) {
            case "pear", "lemon" -> s * 0.068f;
            case "cherry" -> s * 0.076f;
            default -> s * 0.082f;
        };
        float topHalf = botHalf * 0.54f;
        PATH.reset();
        PATH.moveTo(cx - botHalf, gy);
        PATH.quadTo(cx - botHalf * 0.58f, (gy + trunkTopY) * 0.52f, cx - topHalf, trunkTopY);
        PATH.lineTo(cx + topHalf, trunkTopY);
        PATH.quadTo(cx + botHalf * 0.58f, (gy + trunkTopY) * 0.52f, cx + botHalf, gy);
        PATH.close();
        FILL.setColor(trunkFill(id, dark));
        canvas.drawPath(PATH, FILL);

        // Subtle flat bark shadow strip on right edge of trunk
        SUB_PATH.reset();
        SUB_PATH.moveTo(cx + topHalf * 0.25f, trunkTopY);
        SUB_PATH.lineTo(cx + topHalf, trunkTopY);
        SUB_PATH.quadTo(cx + botHalf * 0.58f, (gy + trunkTopY) * 0.52f, cx + botHalf, gy);
        SUB_PATH.lineTo(cx + botHalf * 0.30f, gy);
        SUB_PATH.close();
        FILL.setColor(dark ? 0x26000000 : 0x1A5B4028);
        canvas.drawPath(SUB_PATH, FILL);

        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 1.02f);
        canvas.drawPath(PATH, STROKE);

        // Cute hand-drawn bark dashes
        STROKE.setStrokeWidth(sw * 0.62f);
        float bY1 = top + s * 0.72f;
        float bY2 = top + s * 0.80f;
        canvas.drawLine(cx - botHalf * 0.30f, bY1, cx - botHalf * 0.30f, bY1 + s * 0.048f, STROKE);
        canvas.drawLine(cx + botHalf * 0.26f, bY2 - s * 0.025f, cx + botHalf * 0.26f, bY2 + s * 0.015f, STROKE);

        // 2. Species-specific flat-outline canopy silhouette
        buildCanopyPath(PATH, left, top, s, id);
        FILL.setColor(canopyFill(id, dark));
        canvas.drawPath(PATH, FILL);

        // Flat shade band + warm top-left highlight inside canopy clip
        canvas.save();
        canvas.clipPath(PATH);
        FILL.setColor(canopyShade(id, dark));
        canvas.drawCircle(cx + s * 0.08f, top + s * 0.60f, s * 0.32f, FILL);
        FILL.setColor(canopyHighlight(dark));
        canvas.drawCircle(cx - s * 0.13f, top + s * 0.22f, s * 0.15f, FILL);
        canvas.restore();

        // Crisp outer ink outline
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 1.05f);
        canvas.drawPath(PATH, STROKE);

        // Inner small Y-branch peek near lower crown
        STROKE.setStrokeWidth(sw * 0.78f);
        canvas.drawLine(cx, top + s * 0.56f, cx - s * 0.06f, top + s * 0.49f, STROKE);
        canvas.drawLine(cx, top + s * 0.54f, cx + s * 0.065f, top + s * 0.48f, STROKE);

        // 3. Hand-drawn minimalist foliage sketch marks
        drawLeafVMark(canvas, cx - s * 0.14f, top + s * 0.27f, s * 0.036f, ink, sw * 0.62f);
        drawLeafVMark(canvas, cx + s * 0.12f, top + s * 0.25f, s * 0.034f, ink, sw * 0.60f);
        drawLeafVMark(canvas, cx - s * 0.02f, top + s * 0.44f, s * 0.036f, ink, sw * 0.62f);

        // 4. Delicate 5-petal blossoms in stage 3
        if (blooming) {
            int bFill = blossomFill(id, dark);
            float br = s * 0.031f;
            drawFivePetalBlossom(canvas, cx - s * 0.18f, top + s * 0.25f, br, bFill, ink, sw * 0.50f);
            drawFivePetalBlossom(canvas, cx + s * 0.19f, top + s * 0.26f, br * 0.92f, bFill, ink, sw * 0.48f);
            drawFivePetalBlossom(canvas, cx + s * 0.02f, top + s * 0.16f, br * 0.88f, bFill, ink, sw * 0.48f);
            drawFivePetalBlossom(canvas, cx - s * 0.09f, top + s * 0.48f, br * 0.82f, bFill, ink, sw * 0.46f);
            drawFivePetalBlossom(canvas, cx + s * 0.16f, top + s * 0.45f, br * 0.85f, bFill, ink, sw * 0.46f);
        }
    }

    private static void buildCanopyPath(Path out, float left, float top, float s, String id) {
        float cx = left + s * 0.50f;
        out.reset();
        switch (id) {
            case "lemon" -> {
                // Scalloped fresh mint-lime cloud
                out.moveTo(cx - s * 0.16f, top + s * 0.54f);
                out.cubicTo(cx - s * 0.34f, top + s * 0.53f, cx - s * 0.36f, top + s * 0.31f, cx - s * 0.23f, top + s * 0.26f);
                out.cubicTo(cx - s * 0.24f, top + s * 0.12f, cx - s * 0.06f, top + s * 0.08f, cx, top + s * 0.13f);
                out.cubicTo(cx + s * 0.07f, top + s * 0.07f, cx + s * 0.25f, top + s * 0.12f, cx + s * 0.24f, top + s * 0.26f);
                out.cubicTo(cx + s * 0.36f, top + s * 0.32f, cx + s * 0.34f, top + s * 0.53f, cx + s * 0.16f, top + s * 0.54f);
                out.quadTo(cx, top + s * 0.59f, cx - s * 0.16f, top + s * 0.54f);
                out.close();
            }
            case "peach" -> {
                // Wide soft billowing cloud
                out.moveTo(cx - s * 0.19f, top + s * 0.53f);
                out.cubicTo(cx - s * 0.36f, top + s * 0.51f, cx - s * 0.38f, top + s * 0.28f, cx - s * 0.21f, top + s * 0.24f);
                out.cubicTo(cx - s * 0.15f, top + s * 0.11f, cx + s * 0.15f, top + s * 0.11f, cx + s * 0.21f, top + s * 0.24f);
                out.cubicTo(cx + s * 0.38f, top + s * 0.28f, cx + s * 0.36f, top + s * 0.51f, cx + s * 0.19f, top + s * 0.53f);
                out.quadTo(cx, top + s * 0.57f, cx - s * 0.19f, top + s * 0.53f);
                out.close();
            }
            case "orange" -> {
                // Compact round sunny dome
                RECT.set(cx - s * 0.28f, top + s * 0.12f, cx + s * 0.28f, top + s * 0.58f);
                out.addOval(RECT, Path.Direction.CW);
            }
            case "cherry" -> {
                // Graceful wide airy crown
                out.moveTo(cx - s * 0.22f, top + s * 0.50f);
                out.cubicTo(cx - s * 0.38f, top + s * 0.45f, cx - s * 0.37f, top + s * 0.24f, cx - s * 0.20f, top + s * 0.22f);
                out.cubicTo(cx - s * 0.12f, top + s * 0.10f, cx + s * 0.12f, top + s * 0.10f, cx + s * 0.20f, top + s * 0.22f);
                out.cubicTo(cx + s * 0.37f, top + s * 0.24f, cx + s * 0.38f, top + s * 0.45f, cx + s * 0.22f, top + s * 0.50f);
                out.quadTo(cx, top + s * 0.55f, cx - s * 0.22f, top + s * 0.50f);
                out.close();
            }
            case "pear" -> {
                // Tall gentle teardrop/oval crown
                out.moveTo(cx, top + s * 0.08f);
                out.cubicTo(cx + s * 0.20f, top + s * 0.10f, cx + s * 0.29f, top + s * 0.35f, cx + s * 0.22f, top + s * 0.51f);
                out.cubicTo(cx + s * 0.16f, top + s * 0.59f, cx - s * 0.16f, top + s * 0.59f, cx - s * 0.22f, top + s * 0.51f);
                out.cubicTo(cx - s * 0.29f, top + s * 0.35f, cx - s * 0.20f, top + s * 0.10f, cx, top + s * 0.08f);
                out.close();
            }
            default -> {
                // Classic fluffy rounded apple cloud
                out.moveTo(cx - s * 0.18f, top + s * 0.54f);
                out.cubicTo(cx - s * 0.34f, top + s * 0.52f, cx - s * 0.36f, top + s * 0.29f, cx - s * 0.22f, top + s * 0.24f);
                out.cubicTo(cx - s * 0.17f, top + s * 0.10f, cx - s * 0.03f, top + s * 0.08f, cx, top + s * 0.12f);
                out.cubicTo(cx + s * 0.05f, top + s * 0.07f, cx + s * 0.19f, top + s * 0.11f, cx + s * 0.22f, top + s * 0.24f);
                out.cubicTo(cx + s * 0.36f, top + s * 0.29f, cx + s * 0.34f, top + s * 0.52f, cx + s * 0.18f, top + s * 0.54f);
                out.quadTo(cx, top + s * 0.58f, cx - s * 0.18f, top + s * 0.54f);
                out.close();
            }
        }
    }

    static void drawFruit(Canvas canvas, TreeCatalog.Species species, float cx, float cy,
                          float size, float rotDeg, boolean dark, boolean guarded, int alpha) {
        if (size <= 2f || alpha <= 0) return;
        String id = species == null ? "apple" : species.id();
        int effAlpha = guarded ? (alpha * 135 / 255) : alpha;
        int ink = applyAlpha(inkColor(dark), effAlpha);
        float sw = strokeWidthFor(size, 0.072f, 1.15f, 2.8f);
        float r = size * 0.42f;

        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);

        if (guarded) {
            DASH_STROKE.setColor(applyAlpha(dark ? 0xFFBDE0C6 : 0xFF6BA67A, Math.min(220, alpha)));
            DASH_STROKE.setStrokeWidth(Math.max(1.2f, sw * 0.85f));
            canvas.drawCircle(0f, 0f, size * 0.54f, DASH_STROKE);
        }

        switch (id) {
            case "lemon" -> {
                PATH.reset();
                PATH.moveTo(-r * 1.15f, 0f);
                PATH.cubicTo(-r * 0.90f, -r * 0.86f, r * 0.90f, -r * 0.86f, r * 1.15f, 0f);
                PATH.cubicTo(r * 0.90f, r * 0.86f, -r * 0.90f, r * 0.86f, -r * 1.15f, 0f);
                PATH.close();
                FILL.setColor(applyAlpha(0xFFF6DC6B, effAlpha));
                canvas.drawPath(PATH, FILL);
                STROKE.setColor(ink);
                STROKE.setStrokeWidth(sw);
                canvas.drawPath(PATH, STROKE);
                drawFruitLeaf(canvas, r * 0.25f, -r * 0.65f, r * 0.52f, -28f, effAlpha, ink, sw * 0.72f);
                drawShineArc(canvas, -r * 0.30f, -r * 0.25f, r * 0.38f, effAlpha);
            }
            case "peach" -> {
                PATH.reset();
                PATH.moveTo(0f, r * 0.92f);
                PATH.cubicTo(-r * 1.05f, r * 0.58f, -r * 1.05f, -r * 0.68f, -r * 0.12f, -r * 0.72f);
                PATH.quadTo(0f, -r * 0.92f, r * 0.12f, -r * 0.72f);
                PATH.cubicTo(r * 1.05f, -r * 0.68f, r * 1.05f, r * 0.58f, 0f, r * 0.92f);
                PATH.close();
                FILL.setColor(applyAlpha(0xFFF6A5B8, effAlpha));
                canvas.drawPath(PATH, FILL);
                FILL.setColor(applyAlpha(0x99FFF2E8, effAlpha));
                RECT.set(-r * 0.45f, -r * 0.58f, r * 0.28f, r * 0.20f);
                canvas.drawOval(RECT, FILL);
                STROKE.setColor(ink);
                STROKE.setStrokeWidth(sw);
                canvas.drawPath(PATH, STROKE);
                // Cleft line
                STROKE.setStrokeWidth(sw * 0.72f);
                PATH.reset();
                PATH.moveTo(0f, -r * 0.68f);
                PATH.quadTo(r * 0.22f, -r * 0.12f, 0f, r * 0.36f);
                canvas.drawPath(PATH, STROKE);
                drawFruitLeaf(canvas, r * 0.18f, -r * 0.76f, r * 0.52f, -22f, effAlpha, ink, sw * 0.72f);
            }
            case "orange" -> {
                RECT.set(-r * 0.95f, -r * 0.84f, r * 0.95f, r * 0.86f);
                FILL.setColor(applyAlpha(0xFFF6AE5B, effAlpha));
                canvas.drawOval(RECT, FILL);
                STROKE.setColor(ink);
                STROKE.setStrokeWidth(sw);
                canvas.drawOval(RECT, STROKE);
                drawFruitLeaf(canvas, r * 0.12f, -r * 0.82f, r * 0.48f, -24f, effAlpha, ink, sw * 0.70f);
                drawShineArc(canvas, -r * 0.36f, -r * 0.28f, r * 0.32f, effAlpha);
                DOT.setColor(applyAlpha(0xFFBA6D28, effAlpha));
                canvas.drawCircle(r * 0.35f, r * 0.18f, Math.max(1f, sw * 0.42f), DOT);
                canvas.drawCircle(r * 0.18f, r * 0.42f, Math.max(1f, sw * 0.38f), DOT);
            }
            case "cherry" -> {
                // Curved twin stems
                STROKE.setColor(ink);
                STROKE.setStrokeWidth(sw * 0.88f);
                PATH.reset();
                PATH.moveTo(-r * 0.46f, r * 0.18f);
                PATH.quadTo(-r * 0.22f, -r * 0.55f, r * 0.08f, -r * 0.88f);
                PATH.quadTo(r * 0.28f, -r * 0.48f, r * 0.48f, r * 0.22f);
                canvas.drawPath(PATH, STROKE);
                drawFruitLeaf(canvas, r * 0.10f, -r * 0.82f, r * 0.46f, -18f, effAlpha, ink, sw * 0.68f);

                // Left & right ruby cherries
                FILL.setColor(applyAlpha(0xFFE9647D, effAlpha));
                canvas.drawCircle(-r * 0.46f, r * 0.32f, r * 0.48f, FILL);
                canvas.drawCircle(r * 0.46f, r * 0.36f, r * 0.46f, FILL);
                STROKE.setStrokeWidth(sw * 0.92f);
                canvas.drawCircle(-r * 0.46f, r * 0.32f, r * 0.48f, STROKE);
                canvas.drawCircle(r * 0.46f, r * 0.36f, r * 0.46f, STROKE);
                DOT.setColor(applyAlpha(0xDDFFF5F7, effAlpha));
                canvas.drawCircle(-r * 0.60f, r * 0.16f, Math.max(1.2f, r * 0.12f), DOT);
                canvas.drawCircle(r * 0.32f, r * 0.20f, Math.max(1.2f, r * 0.11f), DOT);
            }
            case "pear" -> {
                PATH.reset();
                PATH.moveTo(0f, -r * 0.92f);
                PATH.cubicTo(r * 0.42f, -r * 0.88f, r * 0.42f, -r * 0.34f, r * 0.68f, -r * 0.02f);
                PATH.cubicTo(r * 0.96f, r * 0.36f, r * 0.72f, r * 0.96f, 0f, r * 0.96f);
                PATH.cubicTo(-r * 0.72f, r * 0.96f, -r * 0.96f, r * 0.36f, -r * 0.68f, -r * 0.02f);
                PATH.cubicTo(-r * 0.42f, -r * 0.34f, -r * 0.42f, -r * 0.88f, 0f, -r * 0.92f);
                PATH.close();
                FILL.setColor(applyAlpha(0xFFEAD26C, effAlpha));
                canvas.drawPath(PATH, FILL);
                STROKE.setColor(ink);
                STROKE.setStrokeWidth(sw);
                canvas.drawPath(PATH, STROKE);
                // Stem
                canvas.drawLine(0f, -r * 0.90f, r * 0.10f, -r * 1.15f, STROKE);
                drawFruitLeaf(canvas, r * 0.12f, -r * 0.96f, r * 0.44f, -26f, effAlpha, ink, sw * 0.68f);
                drawShineArc(canvas, -r * 0.32f, r * 0.24f, r * 0.28f, effAlpha);
                DOT.setColor(applyAlpha(0xFF9F842B, effAlpha));
                canvas.drawCircle(r * 0.28f, r * 0.42f, Math.max(1f, sw * 0.38f), DOT);
                canvas.drawCircle(r * 0.14f, r * 0.62f, Math.max(1f, sw * 0.34f), DOT);
            }
            default -> {
                // Dimpled coral-red apple
                PATH.reset();
                PATH.moveTo(0f, -r * 0.62f);
                PATH.cubicTo(r * 0.56f, -r * 1.02f, r * 1.06f, -r * 0.35f, r * 0.86f, r * 0.38f);
                PATH.cubicTo(r * 0.68f, r * 0.96f, r * 0.22f, r * 0.98f, 0f, r * 0.82f);
                PATH.cubicTo(-r * 0.22f, r * 0.98f, -r * 0.68f, r * 0.96f, -r * 0.86f, r * 0.38f);
                PATH.cubicTo(-r * 1.06f, -r * 0.35f, -r * 0.56f, -r * 1.02f, 0f, -r * 0.62f);
                PATH.close();
                FILL.setColor(applyAlpha(0xFFEF7774, effAlpha));
                canvas.drawPath(PATH, FILL);
                STROKE.setColor(ink);
                STROKE.setStrokeWidth(sw);
                canvas.drawPath(PATH, STROKE);
                canvas.drawLine(0f, -r * 0.62f, r * 0.08f, -r * 1.05f, STROKE);
                drawFruitLeaf(canvas, r * 0.08f, -r * 0.82f, r * 0.46f, -24f, effAlpha, ink, sw * 0.70f);
                drawShineArc(canvas, -r * 0.36f, -r * 0.20f, r * 0.32f, effAlpha);
            }
        }
        canvas.restore();
    }

    static void drawEmptyPotIllustration(Canvas canvas, float w, float h, boolean dark) {
        if (w <= 0f || h <= 0f) return;
        float s = Math.min(w / 124f, h / 96f);
        float cx = w * 0.50f;
        int ink = inkColor(dark);
        float sw = Math.max(1.5f, 1.85f * s);

        // Soft pastel paper halo circle behind pot
        FILL.setColor(dark ? 0x1A6EB87A : 0x55DCEFD2);
        canvas.drawCircle(cx, h * 0.50f, Math.min(w, h) * 0.43f, FILL);

        float potTop = h * 0.56f;
        float potBot = h * 0.85f;
        float topHw = 23f * s;
        float botHw = 16f * s;

        // Flat ground shadow ellipse
        RECT.set(cx - botHw * 1.35f, potBot - 3f * s, cx + botHw * 1.35f, potBot + 4.5f * s);
        FILL.setColor(dark ? 0x33000000 : 0x184A3F35);
        canvas.drawOval(RECT, FILL);

        // Soil mound
        RECT.set(cx - topHw * 0.84f, potTop - 4.5f * s, cx + topHw * 0.84f, potTop + 4f * s);
        FILL.setColor(dark ? 0xFF6B533F : 0xFFB89268);
        canvas.drawOval(RECT, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.88f);
        canvas.drawOval(RECT, STROKE);

        // Emerging cute flat-outline sprout
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        PATH.reset();
        PATH.moveTo(cx, potTop - 1f * s);
        PATH.quadTo(cx - 2f * s, potTop - 14f * s, cx, potTop - 22f * s);
        canvas.drawPath(PATH, STROKE);
        int leafFill = dark ? 0xFF5C9467 : 0xFFA6D693;
        drawFlatLeaf(canvas, cx, potTop - 21f * s, 14f * s, -34f, leafFill, ink, sw * 0.85f);
        drawFlatLeaf(canvas, cx, potTop - 18f * s, 11.5f * s, -146f, leafFill, ink, sw * 0.85f);

        // Terracotta pot body
        PATH.reset();
        PATH.moveTo(cx - topHw, potTop);
        PATH.lineTo(cx + topHw, potTop);
        PATH.lineTo(cx + botHw + 1.5f * s, potBot - 4f * s);
        PATH.quadTo(cx + botHw, potBot, cx + botHw - 4f * s, potBot);
        PATH.lineTo(cx - botHw + 4f * s, potBot);
        PATH.quadTo(cx - botHw, potBot, cx - botHw - 1.5f * s, potBot - 4f * s);
        PATH.close();
        FILL.setColor(dark ? 0xFF996E52 : 0xFFE5B48A);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawPath(PATH, STROKE);

        // Pot rim lip
        RECT.set(cx - topHw - 3f * s, potTop - 2f * s, cx + topHw + 3f * s, potTop + 6f * s);
        FILL.setColor(dark ? 0xFFAE7F60 : 0xFFF0C9A4);
        canvas.drawRoundRect(RECT, 3.5f * s, 3.5f * s, FILL);
        canvas.drawRoundRect(RECT, 3.5f * s, 3.5f * s, STROKE);

        // Tiny hand-drawn sparkles
        int sparkInk = dark ? 0xFF2B342E : ink;
        drawTinyStar(canvas, cx - 26f * s, potTop - 20f * s, 5.2f * s, 0xFFF6DF8D, sparkInk, sw * 0.56f);
        drawTinyStar(canvas, cx + 25f * s, potTop - 25f * s, 4.4f * s, 0xFFF6DF8D, sparkInk, sw * 0.52f);
    }

    static void drawLeafParticle(Canvas canvas, float x, float y, float sizePx,
                                 float rotDeg, int fillColor, boolean dark, int alpha) {
        if (alpha <= 0 || sizePx <= 0.5f) return;
        int ink = applyAlpha(inkColor(dark), alpha);
        int fill = applyAlpha(fillColor, alpha);
        float sw = Math.max(0.85f, sizePx * 0.22f);

        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(rotDeg);
        PATH.reset();
        PATH.moveTo(-sizePx, 0f);
        PATH.quadTo(0f, -sizePx * 0.92f, sizePx, 0f);
        PATH.quadTo(0f, sizePx * 0.92f, -sizePx, 0f);
        PATH.close();
        FILL.setColor(fill);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawPath(PATH, STROKE);
        canvas.drawLine(-sizePx * 0.6f, 0f, sizePx * 0.55f, 0f, STROKE);
        canvas.restore();
    }

    // -------------------------------------------------------------------------
    // Internal hand-drawn vector primitives
    // -------------------------------------------------------------------------
    private static void drawDotGrid(Canvas canvas, float w, float maxY, boolean dark) {
        float step = Math.max(22f, Math.min(36f, w / 20f));
        DOT.setColor(dark ? 0x14B8CFC0 : 0x124A3F35);
        float r = Math.max(1.2f, step * 0.048f);
        for (float y = step * 0.7f; y < maxY; y += step) {
            for (float x = step * 0.7f; x < w; x += step) {
                canvas.drawCircle(x, y, r, DOT);
            }
        }
    }

    private static void drawHandSun(Canvas canvas, float cx, float cy, float r,
                                    int ink, float sw, float timeSec) {
        FILL.setColor(0xFFFDE69B);
        canvas.drawCircle(cx, cy, r, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawCircle(cx, cy, r, STROKE);

        float rot = timeSec * 0.14f;
        for (int i = 0; i < 8; i++) {
            double ang = rot + i * Math.PI * 0.25;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            canvas.drawLine(cx + cos * r * 1.32f, cy + sin * r * 1.32f,
                    cx + cos * r * 1.66f, cy + sin * r * 1.66f, STROKE);
        }
    }

    private static void drawCrescentMoon(Canvas canvas, float cx, float cy, float r, int ink, float sw) {
        PATH.reset();
        RECT.set(cx - r, cy - r, cx + r, cy + r);
        PATH.addArc(RECT, 45f, 270f);
        float innerR = r * 0.78f;
        PATH.quadTo(cx - r * 0.10f, cy - r * 0.12f, cx + (float) Math.cos(Math.toRadians(45)) * r,
                cy + (float) Math.sin(Math.toRadians(45)) * r);
        PATH.close();
        FILL.setColor(0xFFF6E3A6);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawPath(PATH, STROKE);
    }

    static void drawTinyStar(Canvas canvas, float cx, float cy, float r, int fill, int ink, float sw) {
        float inner = r * 0.34f;
        PATH.reset();
        PATH.moveTo(cx, cy - r);
        PATH.lineTo(cx + inner, cy - inner);
        PATH.lineTo(cx + r, cy);
        PATH.lineTo(cx + inner, cy + inner);
        PATH.lineTo(cx, cy + r);
        PATH.lineTo(cx - inner, cy + inner);
        PATH.lineTo(cx - r, cy);
        PATH.lineTo(cx - inner, cy - inner);
        PATH.close();
        FILL.setColor(fill);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(Math.max(0.8f, sw));
        canvas.drawPath(PATH, STROKE);
    }

    private static void drawCloud(Canvas canvas, float cx, float cy, float h,
                                  boolean dark, int ink, float sw) {
        float r1 = h * 0.42f;
        float r2 = h * 0.56f;
        float r3 = h * 0.38f;
        PATH.reset();
        PATH.moveTo(cx - r1 * 1.65f, cy + r1 * 0.65f);
        PATH.cubicTo(cx - r1 * 2.1f, cy + r1 * 0.65f, cx - r1 * 2.1f, cy - r1 * 0.55f, cx - r1 * 0.9f, cy - r1 * 0.45f);
        PATH.cubicTo(cx - r2 * 0.65f, cy - r2 * 1.25f, cx + r2 * 0.72f, cy - r2 * 1.20f, cx + r2 * 0.80f, cy - r3 * 0.38f);
        PATH.cubicTo(cx + r3 * 2.0f, cy - r3 * 0.42f, cx + r3 * 2.0f, cy + r1 * 0.65f, cx + r3 * 1.55f, cy + r1 * 0.65f);
        PATH.close();
        FILL.setColor(dark ? 0xFF283742 : 0xFFFFFDF8);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawPath(PATH, STROKE);
    }

    private static void drawMiniFence(Canvas canvas, float x, float baseY, float h,
                                      boolean dark, int ink, float sw) {
        float gap = h * 0.65f;
        float postW = h * 0.22f;
        FILL.setColor(dark ? 0xFF87715B : 0xFFEEDAC0);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        // Horizontal rails
        RECT.set(x - postW, baseY - h * 0.68f, x + gap * 2f + postW, baseY - h * 0.54f);
        canvas.drawRect(RECT, FILL);
        canvas.drawRect(RECT, STROKE);
        RECT.set(x - postW, baseY - h * 0.34f, x + gap * 2f + postW, baseY - h * 0.20f);
        canvas.drawRect(RECT, FILL);
        canvas.drawRect(RECT, STROKE);
        // 3 vertical posts
        for (int i = 0; i < 3; i++) {
            float px = x + i * gap;
            RECT.set(px - postW * 0.5f, baseY - h, px + postW * 0.5f, baseY);
            canvas.drawRoundRect(RECT, postW * 0.25f, postW * 0.25f, FILL);
            canvas.drawRoundRect(RECT, postW * 0.25f, postW * 0.25f, STROKE);
        }
    }

    private static void drawSteppingStones(Canvas canvas, float x, float y, float size,
                                           boolean dark, int ink, float sw) {
        FILL.setColor(dark ? 0xFF5C6E67 : 0xFFEFECE1);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        RECT.set(x - size * 0.55f, y - size * 0.22f, x + size * 0.55f, y + size * 0.22f);
        canvas.drawOval(RECT, FILL);
        canvas.drawOval(RECT, STROKE);
        RECT.set(x + size * 0.72f, y - size * 0.42f, x + size * 1.48f, y - size * 0.08f);
        canvas.drawOval(RECT, FILL);
        canvas.drawOval(RECT, STROKE);
        RECT.set(x + size * 1.40f, y - size * 0.72f, x + size * 2.02f, y - size * 0.46f);
        canvas.drawOval(RECT, FILL);
        canvas.drawOval(RECT, STROKE);
    }

    private static void drawMiniCottage(Canvas canvas, float cx, float baseY, float h,
                                        boolean dark, int ink, float sw) {
        float bw = h * 0.78f;
        float bh = h * 0.46f;
        float wallTop = baseY - bh;
        // Cottage walls
        RECT.set(cx - bw * 0.5f, wallTop, cx + bw * 0.5f, baseY);
        FILL.setColor(dark ? 0xFF6B655B : 0xFFFFF8EC);
        canvas.drawRoundRect(RECT, h * 0.04f, h * 0.04f, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawRoundRect(RECT, h * 0.04f, h * 0.04f, STROKE);

        // Chimney
        RECT.set(cx + bw * 0.16f, wallTop - h * 0.34f, cx + bw * 0.32f, wallTop - h * 0.05f);
        FILL.setColor(dark ? 0xFF7D5D4E : 0xFFD99A82);
        canvas.drawRect(RECT, FILL);
        canvas.drawRect(RECT, STROKE);

        // Pitched terracotta roof
        PATH.reset();
        PATH.moveTo(cx - bw * 0.62f, wallTop + h * 0.04f);
        PATH.lineTo(cx, wallTop - h * 0.36f);
        PATH.lineTo(cx + bw * 0.62f, wallTop + h * 0.04f);
        PATH.close();
        FILL.setColor(dark ? 0xFF8C5A4C : 0xFFE39E84);
        canvas.drawPath(PATH, FILL);
        canvas.drawPath(PATH, STROKE);

        // Arched wooden door
        float dw = bw * 0.24f;
        float dh = bh * 0.56f;
        RECT.set(cx - dw * 0.95f, baseY - dh, cx + dw * 0.05f, baseY);
        FILL.setColor(dark ? 0xFF5A4535 : 0xFFCDA07A);
        canvas.drawRoundRect(RECT, dw * 0.3f, dw * 0.3f, FILL);
        canvas.drawRoundRect(RECT, dw * 0.3f, dw * 0.3f, STROKE);

        // Warm lit window (night) / sky glass pane (day)
        float ws = bh * 0.34f;
        RECT.set(cx + bw * 0.12f, wallTop + bh * 0.24f, cx + bw * 0.12f + ws, wallTop + bh * 0.24f + ws);
        FILL.setColor(dark ? 0xFFF6D97A : 0xFFC5E5F0);
        canvas.drawRoundRect(RECT, ws * 0.18f, ws * 0.18f, FILL);
        canvas.drawRoundRect(RECT, ws * 0.18f, ws * 0.18f, STROKE);
    }

    private static void drawHedgeBush(Canvas canvas, float cx, float baseY, float size,
                                      boolean dark, int ink, float sw) {
        int fill = dark ? 0xFF39614B : 0xFFB4DAA0;
        PATH.reset();
        PATH.addCircle(cx - size * 0.42f, baseY - size * 0.28f, size * 0.32f, Path.Direction.CW);
        PATH.addCircle(cx, baseY - size * 0.42f, size * 0.42f, Path.Direction.CW);
        PATH.addCircle(cx + size * 0.42f, baseY - size * 0.26f, size * 0.30f, Path.Direction.CW);
        FILL.setColor(fill);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        PATH.reset();
        PATH.moveTo(cx - size * 0.72f, baseY - size * 0.06f);
        PATH.cubicTo(cx - size * 0.80f, baseY - size * 0.56f, cx - size * 0.38f, baseY - size * 0.66f, cx - size * 0.26f, baseY - size * 0.60f);
        PATH.cubicTo(cx - size * 0.12f, baseY - size * 0.90f, cx + size * 0.24f, baseY - size * 0.88f, cx + size * 0.34f, baseY - size * 0.54f);
        PATH.cubicTo(cx + size * 0.62f, baseY - size * 0.56f, cx + size * 0.78f, baseY - size * 0.30f, cx + size * 0.70f, baseY - size * 0.06f);
        PATH.close();
        canvas.drawPath(PATH, FILL);
        canvas.drawPath(PATH, STROKE);
    }

    private static void drawBirdhouse(Canvas canvas, float cx, float baseY, float h,
                                      boolean dark, int ink, float sw) {
        float pw = h * 0.09f;
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        // Post
        RECT.set(cx - pw * 0.5f, baseY - h * 0.62f, cx + pw * 0.5f, baseY);
        FILL.setColor(dark ? 0xFF755D49 : 0xFFD9B996);
        canvas.drawRect(RECT, FILL);
        canvas.drawRect(RECT, STROKE);
        // Little house body
        float bw = h * 0.34f;
        float bh = h * 0.30f;
        float top = baseY - h * 0.90f;
        RECT.set(cx - bw * 0.5f, top, cx + bw * 0.5f, top + bh);
        FILL.setColor(dark ? 0xFF7F8F7D : 0xFFF7EEDB);
        canvas.drawRoundRect(RECT, bw * 0.12f, bw * 0.12f, FILL);
        canvas.drawRoundRect(RECT, bw * 0.12f, bw * 0.12f, STROKE);
        // Roof
        PATH.reset();
        PATH.moveTo(cx - bw * 0.68f, top + bh * 0.12f);
        PATH.lineTo(cx, top - bh * 0.44f);
        PATH.lineTo(cx + bw * 0.68f, top + bh * 0.12f);
        PATH.close();
        FILL.setColor(dark ? 0xFF8C5D4F : 0xFFE39E84);
        canvas.drawPath(PATH, FILL);
        canvas.drawPath(PATH, STROKE);
        // Entry hole
        DOT.setColor(ink);
        canvas.drawCircle(cx, top + bh * 0.48f, bw * 0.16f, DOT);
    }

    private static void drawMiniMushroom(Canvas canvas, float cx, float baseY, float h,
                                         boolean dark, int ink, float sw) {
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        // Stem
        RECT.set(cx - h * 0.18f, baseY - h * 0.48f, cx + h * 0.18f, baseY);
        FILL.setColor(dark ? 0xFFC5B9A5 : 0xFFFFF7E8);
        canvas.drawRoundRect(RECT, h * 0.10f, h * 0.10f, FILL);
        canvas.drawRoundRect(RECT, h * 0.10f, h * 0.10f, STROKE);
        // Cap dome
        PATH.reset();
        RECT.set(cx - h * 0.46f, baseY - h * 0.92f, cx + h * 0.46f, baseY - h * 0.24f);
        PATH.addArc(RECT, 180f, 180f);
        PATH.close();
        FILL.setColor(dark ? 0xFFB86A5C : 0xFFEC8474);
        canvas.drawPath(PATH, FILL);
        canvas.drawPath(PATH, STROKE);
        // Cream dots
        DOT.setColor(0xFFFFF7E8);
        canvas.drawCircle(cx - h * 0.18f, baseY - h * 0.66f, Math.max(1f, h * 0.08f), DOT);
        canvas.drawCircle(cx + h * 0.18f, baseY - h * 0.62f, Math.max(1f, h * 0.07f), DOT);
    }

    private static void drawMiniBird(Canvas canvas, float cx, float cy, float size, int color, float sw) {
        STROKE.setColor(color);
        STROKE.setStrokeWidth(Math.max(1f, sw));
        PATH.reset();
        PATH.moveTo(cx - size, cy + size * 0.15f);
        PATH.quadTo(cx - size * 0.45f, cy - size * 0.55f, cx, cy + size * 0.10f);
        PATH.quadTo(cx + size * 0.45f, cy - size * 0.55f, cx + size, cy + size * 0.15f);
        canvas.drawPath(PATH, STROKE);
    }

    private static void drawFirefly(Canvas canvas, float cx, float cy, float r, float pulse) {
        DOT.setColor((Math.round(70 + 110 * pulse) << 24) | 0xFFF3A8);
        canvas.drawCircle(cx, cy, r * (2.2f + pulse), DOT);
        DOT.setColor((Math.round(180 + 70 * pulse) << 24) | 0xFFFFE5);
        canvas.drawCircle(cx, cy, Math.max(1.5f, r), DOT);
    }

    static void drawGrassTicks(Canvas canvas, float cx, float baseY, float h, int color, float sw) {
        STROKE.setColor(color);
        STROKE.setStrokeWidth(Math.max(1f, sw));
        canvas.drawLine(cx, baseY, cx - h * 0.42f, baseY - h * 0.78f, STROKE);
        canvas.drawLine(cx, baseY, cx + h * 0.05f, baseY - h, STROKE);
        canvas.drawLine(cx, baseY, cx + h * 0.48f, baseY - h * 0.72f, STROKE);
    }

    private static void drawDaisy(Canvas canvas, float cx, float cy, float r,
                                  boolean dark, int ink, float sw) {
        drawFivePetalBlossom(canvas, cx, cy, r, dark ? 0xFFDFE6DA : 0xFFFFFDF8, ink, sw);
    }

    private static void drawFivePetalBlossom(Canvas canvas, float cx, float cy, float r,
                                             int petalFill, int ink, float sw) {
        FILL.setColor(petalFill);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(Math.max(0.8f, sw));
        float pr = r * 0.46f;
        float dist = r * 0.54f;
        for (int i = 0; i < 5; i++) {
            double ang = -Math.PI * 0.5 + i * Math.PI * 2.0 / 5.0;
            float px = cx + (float) Math.cos(ang) * dist;
            float py = cy + (float) Math.sin(ang) * dist;
            canvas.drawCircle(px, py, pr, FILL);
            canvas.drawCircle(px, py, pr, STROKE);
        }
        FILL.setColor(0xFFF6D468);
        canvas.drawCircle(cx, cy, r * 0.34f, FILL);
    }

    private static void drawWateringCan(Canvas canvas, float cx, float baseY, float size,
                                        boolean dark, int ink, float sw) {
        float bw = size * 0.46f;
        float bh = size * 0.42f;
        float topY = baseY - bh;
        // Handle arch
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.95f);
        PATH.reset();
        PATH.moveTo(cx - bw * 0.45f, topY + bh * 0.16f);
        PATH.cubicTo(cx - bw * 0.98f, topY + bh * 0.05f, cx - bw * 0.98f, baseY - bh * 0.12f,
                cx - bw * 0.45f, baseY - bh * 0.18f);
        canvas.drawPath(PATH, STROKE);
        // Spout
        PATH.reset();
        PATH.moveTo(cx + bw * 0.40f, baseY - bh * 0.25f);
        PATH.lineTo(cx + bw * 0.95f, topY - bh * 0.14f);
        PATH.lineTo(cx + bw * 0.85f, topY - bh * 0.26f);
        PATH.lineTo(cx + bw * 0.34f, baseY - bh * 0.48f);
        PATH.close();
        FILL.setColor(dark ? 0xFF6294A4 : 0xFFAAD8E6);
        canvas.drawPath(PATH, FILL);
        canvas.drawPath(PATH, STROKE);
        // Can body
        RECT.set(cx - bw * 0.48f, topY, cx + bw * 0.48f, baseY);
        canvas.drawRoundRect(RECT, bh * 0.18f, bh * 0.18f, FILL);
        canvas.drawRoundRect(RECT, bh * 0.18f, bh * 0.18f, STROKE);
    }

    private static void drawSignpost(Canvas canvas, float cx, float baseY, float size,
                                     boolean dark, int ink, float sw) {
        float pw = size * 0.14f;
        FILL.setColor(dark ? 0xFF82664F : 0xFFDAB68F);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw * 0.85f);
        RECT.set(cx - pw * 0.5f, baseY - size * 0.72f, cx + pw * 0.5f, baseY);
        canvas.drawRect(RECT, FILL);
        canvas.drawRect(RECT, STROKE);
        RECT.set(cx - size * 0.34f, baseY - size * 0.74f, cx + size * 0.34f, baseY - size * 0.44f);
        FILL.setColor(dark ? 0xFF96785E : 0xFFF3DEC1);
        canvas.drawRoundRect(RECT, size * 0.06f, size * 0.06f, FILL);
        canvas.drawRoundRect(RECT, size * 0.06f, size * 0.06f, STROKE);
        // Tiny ink lines mimicking memo text
        STROKE.setStrokeWidth(sw * 0.55f);
        canvas.drawLine(cx - size * 0.19f, baseY - size * 0.62f, cx + size * 0.18f, baseY - size * 0.62f, STROKE);
        canvas.drawLine(cx - size * 0.19f, baseY - size * 0.54f, cx + size * 0.10f, baseY - size * 0.54f, STROKE);
    }

    private static void drawFlatLeaf(Canvas canvas, float bx, float by, float len, float angleDeg,
                                     int fill, int ink, float sw) {
        canvas.save();
        canvas.translate(bx, by);
        canvas.rotate(angleDeg);
        PATH.reset();
        PATH.moveTo(0f, 0f);
        PATH.quadTo(len * 0.50f, -len * 0.44f, len, 0f);
        PATH.quadTo(len * 0.50f, len * 0.44f, 0f, 0f);
        PATH.close();
        FILL.setColor(fill);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(sw);
        canvas.drawPath(PATH, STROKE);
        canvas.drawLine(len * 0.10f, 0f, len * 0.72f, 0f, STROKE);
        canvas.restore();
    }

    private static void drawLeafVMark(Canvas canvas, float cx, float cy, float size, int ink, float sw) {
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(Math.max(0.9f, sw));
        PATH.reset();
        PATH.moveTo(cx - size, cy + size * 0.25f);
        PATH.quadTo(cx - size * 0.45f, cy - size * 0.50f, cx, cy + size * 0.18f);
        PATH.quadTo(cx + size * 0.45f, cy - size * 0.50f, cx + size, cy + size * 0.25f);
        canvas.drawPath(PATH, STROKE);
    }

    private static void drawFruitLeaf(Canvas canvas, float bx, float by, float len,
                                      float angleDeg, int alpha, int ink, float sw) {
        drawFlatLeaf(canvas, bx, by, len, angleDeg, applyAlpha(0xFF81C77B, alpha), ink, sw);
    }

    private static void drawShineArc(Canvas canvas, float cx, float cy, float r, int alpha) {
        STROKE.setColor(applyAlpha(0xDDFFFDF5, alpha));
        STROKE.setStrokeWidth(Math.max(1f, r * 0.34f));
        SUB_RECT.set(cx - r, cy - r, cx + r, cy + r);
        canvas.drawArc(SUB_RECT, 200f, 70f, false, STROKE);
    }

    // -------------------------------------------------------------------------
    // Lightweight helper views replacing bitmap icons & thumbnails
    // -------------------------------------------------------------------------
    static final class FruitIconView extends View {
        private TreeCatalog.Species species;

        FruitIconView(Context context, TreeCatalog.Species species) {
            super(context);
            this.species = species == null ? TreeCatalog.APPLE : species;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setSpecies(TreeCatalog.Species species) {
            TreeCatalog.Species resolved = species == null ? TreeCatalog.APPLE : species;
            if (this.species != resolved) {
                this.species = resolved;
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            drawFruit(canvas, species, w * 0.5f, h * 0.52f, Math.min(w, h) * 0.88f,
                    0f, GardenUi.isDark(), false, 255);
        }
    }

    static final class StageThumbView extends View {
        private final TreeCatalog.Species species;
        private final int stageIdx;

        StageThumbView(Context context, TreeCatalog.Species species, int stageIdx) {
            super(context);
            this.species = species == null ? TreeCatalog.APPLE : species;
            this.stageIdx = Math.max(0, Math.min(3, stageIdx));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float sz = Math.min(w, h) * 0.94f;
            float left = (w - sz) * 0.5f;
            float top = (h - sz) * 0.5f;
            boolean dark = GardenUi.isDark();
            drawTree(canvas, species, stageIdx, left, top, sz, dark);
            if (stageIdx == 3) {
                for (TreeCatalog.FruitAnchor a : species.anchors()) {
                    drawFruit(canvas, species, left + a.xRatio() * sz, top + a.yRatio() * sz,
                            sz * a.scale(), a.rotDeg(), dark, false, 255);
                }
            }
        }
    }
}
