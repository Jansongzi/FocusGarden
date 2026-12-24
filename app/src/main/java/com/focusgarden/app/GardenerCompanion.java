package com.focusgarden.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Shares the orchard's artwork, never its simulation or reward state. */
final class GardenerCompanion extends View {
    enum Scene { STUDY, SHOP }

    private final FocusState state;
    private final Scene scene;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds = new RectF();
    private final Path page = new Path();
    private boolean active, resting, blink, visible, greeted;
    private int books;
    private long celebration, turn, lastPage;
    private final Runnable wake = this::scheduleBlink;
    private final Runnable closeEyes = () -> {
        blink = true;
        invalidate();
        postDelayed(wake, 135);
    };

    GardenerCompanion(Context context, FocusState state, Scene scene) {
        super(context);
        this.scene = scene;
        this.state = state;
        setContentDescription(AppLanguage.t(switch (scene) {
            case STUDY -> "陪读园丁";
            case SHOP -> "园丁店员";
        }));
        if (scene != Scene.STUDY) setOnClickListener(v -> {
            GardenUi.tapHaptic(v);
            celebrate();
        });
    }

    void study(boolean running, boolean rest, long elapsed) {
        int count = (int) Math.min(3, elapsed / (15 * FocusState.MINUTE));
        long index = elapsed / 30000;
        if (running && !rest && (!active || resting || index != lastPage)) {
            turn = SystemClock.uptimeMillis();
        } else if (running == active && resting == rest && count == books) return;
        active = running;
        resting = rest;
        lastPage = index;
        books = count;
        invalidate();
    }

    void celebrate() {
        celebration = SystemClock.uptimeMillis();
        invalidate();
        postInvalidateDelayed(950);
    }

    private void scheduleBlink() {
        removeCallbacks(closeEyes);
        removeCallbacks(wake);
        blink = false;
        invalidate();
        if (visible && hasWindowFocus() && !RedeemUi.reducedMotion(getContext())) {
            postDelayed(closeEyes, 4800);
        }
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible = isVisible;
        scheduleBlink();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        scheduleBlink();
        if (focus && scene == Scene.SHOP && !greeted) {
            greeted = true;
            celebrate();
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(closeEyes);
        removeCallbacks(wake);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        long now = SystemClock.uptimeMillis();
        boolean motion = !RedeemUi.reducedMotion(getContext()) && hasWindowFocus();
        boolean happy = celebration > 0 && now - celebration < 920;
        boolean reading = scene == Scene.STUDY && active && !resting;
        float jump = happy && motion ? (float) Math.sin(Math.PI * Math.min(1, (now - celebration) / 520f)) : 0;
        float flip = reading && motion && turn > 0 ? Math.min(1, (now - turn) / 720f) : 1;
        if (motion && (happy || flip < 1)) postInvalidateOnAnimation();

        float unit = Math.min(getWidth(), getHeight()) / 100f;
        c.save();
        c.translate(getWidth() * .5f, getHeight() - 100 * unit);
        c.scale(unit, unit);
        paint.setColor(0x2643382d);
        c.drawOval(-35, 84, 35, 92, paint);
        float size = 88;
        float feet = 88 - jump * 11;
        Bitmap sprite = OrchardDoroArt.companion(getContext(), state.orchardGardener, happy, resting, blink);
        if (sprite != null) {
            bounds.set(-size / 2, feet - size * .925f, size / 2, feet + size * .075f);
            paint.setColor(0xffffffff);
            c.drawBitmap(sprite, null, bounds, paint);
        }
        if (scene == Scene.SHOP) counter(c, happy);
        if (scene == Scene.STUDY) book(c, flip);
        if (happy) {
            star(c, 36, 26 - jump * 8, 8);
            star(c, -37, 42 - jump * 10, 5);
        }
        c.restore();
    }

    private void box(Canvas c, float x, float y, float w, float h, float radius, int color) {
        paint.setColor(color);
        c.drawRoundRect(x, y, x + w, y + h, radius, radius, paint);
    }

    private void star(Canvas c, float x, float y, float r) {
        page.reset();
        page.moveTo(x, y - r);
        page.quadTo(x + 1, y - 1, x + r * .8f, y);
        page.quadTo(x + 1, y + 1, x, y + r);
        page.quadTo(x - 1, y + 1, x - r * .8f, y);
        page.quadTo(x - 1, y - 1, x, y - r);
        paint.setColor(0xffffb832);
        c.drawPath(page, paint);
    }

    private void counter(Canvas c, boolean gift) {
        box(c, -42, 77, 84, 15, 4, 0xffa87552);
        box(c, -39, 80, 78, 9, 2, 0xffd89d68);
        box(c, -46, 72, 92, 8, 4, 0xff976341);
        box(c, -46, 71, 92, 6, 3, 0xffffd79a);
        if (gift) {
            box(c, 17, 56, 21, 18, 2, 0xffde7466);
            box(c, 15, 55, 25, 6, 2, 0xffff9781);
            box(c, 25, 55, 5, 19, 1, 0xffffe5a1);
        } else {
            box(c, 26, 59, 4, 7, 2, 0xff986439);
            box(c, 20, 62, 16, 10, 6, 0xfff4b84f);
            box(c, 18, 70, 20, 4, 2, 0xff775344);
        }
    }

    private void book(Canvas c, float flip) {
        for (int i = 0; i < books; i++) {
            float top = 82 - i * 8;
            box(c, 34, top, 27, 8, 2, i == 1 ? 0xffdd8b6d : 0xff76b7a6);
            box(c, 37, top + 2, 24, 4, 1, 0xffffefd3);
        }
        for (int side = -1; side <= 1; side += 2) {
            c.save();
            c.translate(0, 72);
            c.scale(side, 1);
            c.rotate(-9);
            box(c, -2, 0, 34, 22, 3, 0xff447b72);
            box(c, 0, -1, 30, 20, 2, 0xff9bd1b8);
            box(c, 0, -3, 29, 18, 2, 0xfffff3d7);
            for (int i = 0; i < 3; i++) box(c, 5, 1 + 4 * i, i == 2 ? 13 : 19, 1.5f, 1, 0xffc9b59b);
            c.restore();
        }
        if (flip < 1) {
            float edge = 29 * (float) Math.cos(Math.PI * flip);
            float lift = 12 * (float) Math.sin(Math.PI * flip);
            page.reset();
            page.moveTo(0, 69);
            page.lineTo(edge, 65 - lift);
            page.lineTo(edge, 83 - lift);
            page.lineTo(0, 87);
            paint.setColor(0xfffffcef);
            c.drawPath(page, paint);
        }
        box(c, -2, 73, 4, 19, 1, 0xffda745e);
    }
}
