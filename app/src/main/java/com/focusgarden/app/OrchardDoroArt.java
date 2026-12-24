package com.focusgarden.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Renders the 10-frame high-fidelity Gardener Doro WebP sprite set with 4-phase trot gait,
 * pixel-locked natural blinking, smooth 3D-card horizontal turning, spring squash-and-stretch,
 * drag pendulum swing, rhythmic pouring tilt, dark-mode moonlight tinting, live water droplets,
 * tap-target meadow ripple, dust puffs, and upright heart/star/z emotes. Zero per-frame allocations.
 */
final class OrchardDoroArt {
    private static final Paint SPRITE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint STROKE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint DOT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TEXT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final RectF RECT = new RectF();
    private static final RectF SUB_RECT = new RectF();

    private static final LightingColorFilter NIGHT_FILTER =
            new LightingColorFilter(0xFFD6DDD8, 0x000A1010);

    private static final class SpriteSet {
        Bitmap idle;
        Bitmap blink;
        Bitmap walk1;
        Bitmap walk2;
        Bitmap water;
        Bitmap water2;
        Bitmap happy;
        Bitmap rest;
        Bitmap carried;
        boolean loaded;
    }

    private static final SpriteSet DORO_SET = new SpriteSet();
    private static final SpriteSet FISH_SET = new SpriteSet();
    private static final SpriteSet PHOEBE_SET = new SpriteSet();
    private static final SpriteSet XIAOSI_SET = new SpriteSet();

    static {
        FILL.setStyle(Paint.Style.FILL);
        STROKE.setStyle(Paint.Style.STROKE);
        STROKE.setStrokeCap(Paint.Cap.ROUND);
        STROKE.setStrokeJoin(Paint.Join.ROUND);
        DOT.setStyle(Paint.Style.FILL);
        TEXT.setStyle(Paint.Style.FILL);
        TEXT.setTextAlign(Paint.Align.CENTER);
        TEXT.setFakeBoldText(true);
    }

    private OrchardDoroArt() {}

    private static void ensureBitmaps(Context context, SpriteSet set) {
        if (context == null) return;
        if (set.loaded) return;
        set.loaded = true;
        Context app = context.getApplicationContext();
        var res = app.getResources();
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        boolean fish = set == FISH_SET;
        boolean phoebe = set == PHOEBE_SET;
        boolean xiaosi = set == XIAOSI_SET;
        set.idle = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_idle : fish ? R.drawable.fish_idle : phoebe ? R.drawable.phoebe_idle : R.drawable.doro_idle, opts);
        set.blink = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_blink : fish ? R.drawable.fish_blink : phoebe ? R.drawable.phoebe_blink : R.drawable.doro_blink, opts);
        opts.inMutable = phoebe;
        set.walk1 = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_walk_1 : fish ? R.drawable.fish_walk_1 : phoebe ? R.drawable.phoebe_walk_1 : R.drawable.doro_walk_1, opts);
        set.walk2 = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_walk_2 : fish ? R.drawable.fish_walk_2 : phoebe ? R.drawable.phoebe_walk_2 : R.drawable.doro_walk_2, opts);
        opts.inMutable = false;
        if (phoebe) alignWalkFrames(set);
        set.water = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_water : fish ? R.drawable.fish_water : phoebe ? R.drawable.phoebe_water : R.drawable.doro_water, opts);
        set.water2 = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_water_2 : fish ? R.drawable.fish_water_2 : phoebe ? R.drawable.phoebe_water_2 : R.drawable.doro_water_2, opts);
        set.happy = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_happy : fish ? R.drawable.fish_happy : phoebe ? R.drawable.phoebe_happy : R.drawable.doro_happy, opts);
        set.rest = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_rest : fish ? R.drawable.fish_rest : phoebe ? R.drawable.phoebe_rest : R.drawable.doro_rest, opts);
        set.carried = BitmapFactory.decodeResource(res,
                xiaosi ? R.drawable.xiaosi_carried : fish ? R.drawable.fish_carried : phoebe ? R.drawable.phoebe_carried : R.drawable.doro_carried, opts);
    }

    private static void alignWalkFrames(SpriteSet set) {
        // The two authored strides have different eyes from the contact pose.
        // Copy through the chin once at load time, keeping the original arms and feet.
        int width = set.idle.getWidth();
        int rows = set.idle.getHeight() * 190 / 320;
        int[] head = new int[width * rows];
        set.idle.getPixels(head, 0, width, 0, 0, width, rows);
        set.walk1.setPixels(head, 0, width, 0, 0, width, rows);
        set.walk2.setPixels(head, 0, width, 0, 0, width, rows);
    }

    private static Bitmap pickSprite(OrchardDoro doro, SpriteSet set) {
        if (doro.frontFacing() && doro.dropHeight > 0f) return set.carried;
        Bitmap chosen = switch (doro.action) {
            case WALKING -> switch (doro.walkFrameIndex()) {
                case 0 -> set.walk1;
                case 2 -> set.walk2;
                default -> !doro.frontFacing() && doro.isBlinking() ? set.blink : set.idle;
            };
            case CARRIED -> set.carried != null ? set.carried : set.walk1;
            case WATERING -> doro.isPourDip() && set.water2 != null ? set.water2 : set.water;
            case HAPPY -> doro.anticipatingJump() ? set.blink : set.happy;
            case RESTING -> set.rest;
            case ADMIRE, IDLE -> doro.isBlinking() && set.blink != null ? set.blink : set.idle;
        };
        return chosen != null ? chosen : set.idle;
    }

    private static int applyAlpha(int color, int alpha) {
        int a = ((color >>> 24) & 0xFF) * Math.max(0, Math.min(255, alpha)) / 255;
        return (a << 24) | (color & 0x00FFFFFF);
    }

    static void drawTapRipple(Canvas canvas, OrchardDoro doro, float viewW, float viewH, boolean dark) {
        if (!doro.tapRippleActive || viewW <= 0f || viewH <= 0f) return;
        float p = Math.min(1f, doro.tapRippleAge / OrchardDoro.TAP_RIPPLE_MAX_AGE);
        float ease = 1f - (1f - p) * (1f - p);
        int alpha = Math.max(0, Math.min(255, (int) (185f * (1f - p))));
        float cx = doro.tapRippleX * viewW;
        float cy = doro.tapRippleY * viewH;
        float rx = viewH * (0.045f + ease * 0.11f);
        float ry = rx * 0.28f;
        int col = dark ? 0xFFAEE2BF : 0xFFFFFDF4;
        STROKE.setColor(applyAlpha(col, alpha));
        STROKE.setStrokeWidth(Math.max(1.6f, viewH * 0.008f * (1f - p * 0.4f)));
        RECT.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawOval(RECT, STROKE);
        if (p < 0.7f) {
            float p2 = p / 0.7f;
            float rx2 = viewH * (0.020f + p2 * 0.055f);
            float ry2 = rx2 * 0.28f;
            STROKE.setColor(applyAlpha(col, (int) (alpha * 0.65f)));
            STROKE.setStrokeWidth(Math.max(1.1f, viewH * 0.005f));
            RECT.set(cx - rx2, cy - ry2, cx + rx2, cy + ry2);
            canvas.drawOval(RECT, STROKE);
        }
    }

    static void drawDustPuffs(Canvas canvas, OrchardDoro doro, float viewW, float viewH, boolean dark) {
        if (viewW <= 0f || viewH <= 0f) return;
        int col = dark ? 0xFFA2BDAE : 0xFFEFE9DC;
        int ink = JournalOrchardArt.softInkColor(dark);
        float sw = Math.max(1.0f, viewH * 0.005f);
        for (int i = 0; i < OrchardDoro.DUST_POOL_SIZE; i++) {
            OrchardDoro.DustPuff p = doro.dustPuffs[i];
            if (!p.active) continue;
            float life = p.age / p.maxAge;
            int alpha = Math.max(0, Math.min(255, (int) (190f * (1f - life))));
            float px = p.xRatio * viewW;
            float py = p.yRatio * viewH;
            float r = p.sizeRatio * viewH * (0.75f + life * 0.6f);
            FILL.setColor(applyAlpha(col, alpha));
            canvas.drawCircle(px, py, r, FILL);
            STROKE.setColor(applyAlpha(ink, alpha / 2));
            STROKE.setStrokeWidth(sw);
            canvas.drawCircle(px, py, r, STROKE);
        }
    }

    static OrchardDoro.Gardener gardener(String id) {
        return switch (id) {
            case FocusState.GARDENER_PHOEBE -> OrchardDoro.Gardener.PHOEBE;
            case FocusState.GARDENER_FISH -> OrchardDoro.Gardener.FISH;
            case FocusState.GARDENER_XIAOSI -> OrchardDoro.Gardener.XIAOSI;
            default -> OrchardDoro.Gardener.DORO;
        };
    }

    private static SpriteSet sprites(Context context, OrchardDoro.Gardener gardener) {
        SpriteSet set = switch (gardener) {
            case DORO -> DORO_SET;
            case PHOEBE -> PHOEBE_SET;
            case FISH -> FISH_SET;
            case XIAOSI -> XIAOSI_SET;
        };
        ensureBitmaps(context, set);
        return set;
    }

    static Bitmap companion(Context context, String id, boolean happy, boolean resting, boolean blink) {
        SpriteSet set = sprites(context, gardener(id));
        Bitmap pose = happy ? set.happy : resting ? set.rest : blink ? set.blink : set.idle;
        return pose != null ? pose : set.idle;
    }

    static void drawDoro(Context context, Canvas canvas, OrchardDoro doro,
                         float viewW, float viewH, boolean dark) {
        if (viewW <= 0f || viewH <= 0f) return;
        Bitmap sprite = pickSprite(doro, sprites(context, doro.gardener));
        if (sprite == null) return;

        float s = doro.drawSize(viewH);
        float cx = doro.xRatio * viewW;
        float gy = doro.yRatio * viewH;
        float sw = Math.max(1.2f, Math.min(2.6f, s * 0.018f));
        int ink = JournalOrchardArt.inkColor(dark);
        int dropCol = dark ? 0xFF76B8E5 : 0xFF85C8F2;

        // 1. Soft pastel ground shadow oval (shrinks & softens with hop/drop/carry height)
        float hop = doro.hopOffsetUnits();
        float shadowFactor = Math.max(0.55f, 1f - Math.max(0f, hop) * 1.6f);
        float shadowWide = doro.action == OrchardDoro.Action.RESTING ? 0.34f : 0.28f;
        float srx = s * shadowWide * shadowFactor;
        float sry = s * 0.056f * shadowFactor;
        RECT.set(cx - srx, gy - sry * 0.45f, cx + srx, gy + sry * 0.85f);
        int shadowAlpha = Math.max(22, (int) ((dark ? 66f : 38f) * shadowFactor));
        FILL.setColor((shadowAlpha << 24) | (dark ? 0x000000 : 0x4A3F35));
        canvas.drawOval(RECT, FILL);

        // Only the seated resting pose breathes.
        float breath = doro.action == OrchardDoro.Action.RESTING
                ? (float) Math.sin(doro.animTime * 1.4f) * 0.024f : 0f;
        float sx = doro.scaleX() * (1f - breath * 0.5f);
        float sy = doro.scaleY() * (1f + breath);
        float tiltDeg = doro.renderTiltDeg();
        float flipX = doro.renderFlipX();

        // 3. Draw smoothly turned horizontally mirrored sprite (authored facing LEFT) with feet at y = 0.925
        canvas.save();
        canvas.translate(cx, gy);
        canvas.scale(flipX, 1f);
        canvas.translate(0f, -hop * s);
        canvas.scale(sx, sy);

        canvas.save();
        float pivotY = doro.action == OrchardDoro.Action.CARRIED ? -s * 0.68f : s * OrchardDoro.BODY_PIVOT_Y;
        // Sway around the eye line instead of swinging the face from side to side.
        if (doro.frontFacing() && doro.action == OrchardDoro.Action.WALKING) pivotY = -s * 0.43f;
        canvas.rotate(tiltDeg, 0f, pivotY);
        SPRITE_PAINT.setColorFilter(dark ? NIGHT_FILTER : null);
        RECT.set(-s * 0.50f, -s * 0.925f, s * 0.50f, s * 0.075f);
        canvas.drawBitmap(sprite, null, RECT, SPRITE_PAINT);
        canvas.restore();

        // 4. Live animated water droplets & double splash arcs aligned to exact nozzle coordinates
        if (doro.action == OrchardDoro.Action.WATERING || hasActiveWater(doro)) {
            drawWaterDrops(canvas, doro, s, dropCol, ink, sw * 0.62f);
        }

        canvas.restore();

        // 5. Upright world-space emotes (hearts, golden stars, sleep z) — NEVER mirrored!
        drawEmotes(canvas, doro, cx, gy - hop * s, s, dark, ink, sw * 0.72f);
    }

    private static boolean hasActiveWater(OrchardDoro doro) {
        for (int i = 0; i < OrchardDoro.WATER_POOL_SIZE; i++) {
            if (doro.waterDrops[i].active) return true;
        }
        return false;
    }

    private static void drawWaterDrops(Canvas canvas, OrchardDoro doro, float s,
                                       int dropCol, int ink, float sw) {
        STROKE.setStrokeWidth(Math.max(0.8f, sw));
        for (int i = 0; i < OrchardDoro.WATER_POOL_SIZE; i++) {
            OrchardDoro.WaterDrop d = doro.waterDrops[i];
            if (!d.active) continue;
            float px = d.lx * s;
            float py = d.ly * s;
            if (!d.splashed) {
                float r = d.size * s;
                FILL.setColor(applyAlpha(dropCol, 232));
                PATH.reset();
                PATH.moveTo(px, py - r * 1.40f);
                PATH.quadTo(px + r * 0.95f, py + r * 0.2f, px, py + r * 0.95f);
                PATH.quadTo(px - r * 0.95f, py + r * 0.2f, px, py - r * 1.40f);
                PATH.close();
                canvas.drawPath(PATH, FILL);
                STROKE.setColor(applyAlpha(ink, 165));
                canvas.drawPath(PATH, STROKE);
                DOT.setColor(0xDDFFFFFF);
                canvas.drawCircle(px - r * 0.24f, py + r * 0.05f, Math.max(0.9f, r * 0.26f), DOT);
            } else {
                float p = d.splashAge / 0.26f;
                int alpha = Math.max(0, Math.min(255, (int) (215f * (1f - p))));
                float spread = s * (0.022f + p * 0.072f);
                STROKE.setColor(applyAlpha(dropCol, alpha));
                SUB_RECT.set(px - spread, py - spread * 0.34f, px + spread, py + spread * 0.24f);
                canvas.drawArc(SUB_RECT, 200f, 140f, false, STROKE);
                if (p < 0.72f) {
                    float sp2 = spread * 0.56f;
                    STROKE.setColor(applyAlpha(dropCol, (int) (alpha * 0.7f)));
                    SUB_RECT.set(px - sp2, py - sp2 * 0.45f, px + sp2, py + sp2 * 0.20f);
                    canvas.drawArc(SUB_RECT, 195f, 150f, false, STROKE);
                }
            }
        }
    }

    private static void drawEmotes(Canvas canvas, OrchardDoro doro, float cx, float groundY,
                                   float s, boolean dark, int ink, float sw) {
        int heartCol = dark ? 0xFFE38FA8 : 0xFFF797B2;
        int sparkCol = dark ? 0xFFF3D478 : 0xFFF8CF5A;
        int zCol = dark ? 0xFFC5D5CB : 0xFF7B6F63;
        for (int i = 0; i < OrchardDoro.EMOTE_POOL_SIZE; i++) {
            OrchardDoro.EmoteParticle e = doro.emotes[i];
            if (!e.active) continue;
            float life = e.age / e.maxAge;
            int alpha = Math.max(0, Math.min(255, (int) (245f * (1f - life * life))));
            float ex = cx + e.lx * s;
            float ey = groundY + e.ly * s;
            float er = s * 0.062f * e.scale * (0.85f + 0.25f * (float) Math.sin(life * Math.PI));
            if (e.kind == 0) {
                drawHeart(canvas, ex, ey, er, applyAlpha(heartCol, alpha), applyAlpha(ink, alpha), sw);
            } else if (e.kind == 1) {
                JournalOrchardArt.drawTinyStar(canvas, ex, ey, er * 0.92f,
                        applyAlpha(sparkCol, alpha), applyAlpha(ink, alpha), sw);
            } else {
                TEXT.setColor(applyAlpha(zCol, alpha));
                TEXT.setTextSize(Math.max(10f, er * 1.9f));
                canvas.drawText("z", ex, ey, TEXT);
            }
        }
    }

    private static void drawHeart(Canvas canvas, float cx, float cy, float r,
                                  int fill, int ink, float sw) {
        PATH.reset();
        PATH.moveTo(cx, cy + r * 0.72f);
        PATH.cubicTo(cx - r * 1.15f, cy + r * 0.05f, cx - r * 0.95f, cy - r * 0.95f, cx, cy - r * 0.30f);
        PATH.cubicTo(cx + r * 0.95f, cy - r * 0.95f, cx + r * 1.15f, cy + r * 0.05f, cx, cy + r * 0.72f);
        PATH.close();
        FILL.setColor(fill);
        canvas.drawPath(PATH, FILL);
        STROKE.setColor(ink);
        STROKE.setStrokeWidth(Math.max(0.9f, sw));
        canvas.drawPath(PATH, STROKE);
    }
}
