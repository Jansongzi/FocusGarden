package com.focusgarden.app;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.focusgarden.app.GardenUi.*;

final class TimerScene {
    static final int TITLE = 0xFFFFF2D5;
    static final int SECONDARY = 0xFFE8E6CC;
    static final int WARNING = 0xFFF4BFAE;
    static final int CONTROL = 0x36FFFFFF;
    static final int STROKE = 0x55FFF2D5;

    private final Context context;
    final OrchardLockBackdropView backdrop;
    private final FrameLayout stage;
    final LinearLayout layout;
    private final List<TextView> primaryTexts = new ArrayList<>();
    private final List<TextView> secondaryTexts = new ArrayList<>();
    private final List<ImageView> tintedIcons = new ArrayList<>();
    private final List<Action> pebbleActions = new ArrayList<>();
    private final int[] rootLoc = new int[2];
    private final int[] childLoc = new int[2];
    private Window hostWindow;
    private Runnable onPaletteChanged;

    TimerScene(Context context, FocusState state, OrchardLockBackdropView.Mode mode) {
        this.context = context;
        stage = new FrameLayout(context);
        backdrop = new OrchardLockBackdropView(context, state, mode);
        stage.setBackgroundColor(backdrop.palette().skyTop);
        stage.addView(backdrop, -1, -1);

        int gutter = dp(context, 20);
        int top = dp(context, 14);
        int bottom = dp(context, 14);
        layout = column(context);
        layout.setPadding(gutter, top, gutter, bottom);
        layout.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(gutter + safe.left, top + safe.top, gutter + safe.right, bottom + safe.bottom);
            } else {
                view.setPadding(gutter + insets.getSystemWindowInsetLeft(), top + insets.getSystemWindowInsetTop(),
                        gutter + insets.getSystemWindowInsetRight(), bottom + insets.getSystemWindowInsetBottom());
            }
            if (hostWindow != null) applyBarAppearance(hostWindow, palette().lightBars);
            return insets;
        });
        stage.addView(layout, -1, -1);

        backdrop.setOnPaletteChanged(this::syncPalette);
    }

    OrchardLockTime.Palette palette() {
        return backdrop.palette();
    }

    void setOnPaletteChanged(Runnable callback) {
        this.onPaletteChanged = callback;
    }

    void refreshTime() {
        backdrop.refreshTime();
        syncPalette();
    }

    <T extends TextView> T trackPrimary(T view) {
        primaryTexts.add(view);
        view.setTextColor(palette().textPrimary);
        return view;
    }

    <T extends TextView> T trackSecondary(T view) {
        secondaryTexts.add(view);
        view.setTextColor(palette().textSecondary);
        return view;
    }

    ImageView trackIcon(ImageView view) {
        tintedIcons.add(view);
        view.setColorFilter(palette().textSecondary);
        return view;
    }

    Action trackAction(Action action) {
        pebbleActions.add(action);
        action.applyPalette(palette());
        return action;
    }

    void syncPalette() {
        OrchardLockTime.Palette pal = palette();
        stage.setBackgroundColor(pal.skyTop);
        for (TextView tv : primaryTexts) tv.setTextColor(pal.textPrimary);
        for (TextView tv : secondaryTexts) tv.setTextColor(pal.textSecondary);
        for (ImageView iv : tintedIcons) iv.setColorFilter(pal.textSecondary);
        for (Action a : pebbleActions) a.applyPalette(pal);
        if (hostWindow != null) {
            hostWindow.setBackgroundDrawable(new ColorDrawable(pal.skyTop));
            applyBarAppearance(hostWindow, pal.lightBars);
        }
        if (onPaletteChanged != null) onPaletteChanged.run();
    }

    private Runnable headerAnchorUpdater;

    void attachHeaderAnchor(View... anchors) {
        Runnable update = () -> {
            if (!stage.isAttachedToWindow()) return;
            stage.getLocationInWindow(rootLoc);
            float maxBottom = 0f;
            for (View anchor : anchors) {
                if (anchor == null || !anchor.isAttachedToWindow() || anchor.getVisibility() != View.VISIBLE || anchor.getHeight() <= 0) {
                    continue;
                }
                anchor.getLocationInWindow(childLoc);
                maxBottom = Math.max(maxBottom, childLoc[1] - rootLoc[1] + anchor.getHeight());
            }
            if (maxBottom > 0f) backdrop.setHeaderBottom(maxBottom);
        };
        headerAnchorUpdater = update;
        for (View anchor : anchors) {
            if (anchor != null) anchor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> update.run());
        }
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> update.run());
        stage.post(update);
    }

    void refreshHeaderAnchor() {
        if (headerAnchorUpdater != null) stage.post(headerAnchorUpdater);
    }

    void attachSceneAnchor(View anchor, ScrollView scroll) {
        Runnable update = () -> {
            if (!stage.isAttachedToWindow() || !anchor.isAttachedToWindow() || anchor.getHeight() <= 0) return;
            stage.getLocationInWindow(rootLoc);
            anchor.getLocationInWindow(childLoc);
            float top = childLoc[1] - rootLoc[1];
            float bottom = top + anchor.getHeight();
            backdrop.setSceneBand(top, bottom);
        };
        anchor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> update.run());
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> update.run());
        if (scroll != null) {
            scroll.getViewTreeObserver().addOnScrollChangedListener(update::run);
        }
        anchor.post(update);
    }

    View createSceneSpacer(int minDp) {
        View spacer = new View(context);
        spacer.setMinimumHeight(dp(context, minDp));
        spacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return spacer;
    }

    void show(Dialog dialog) {
        dialog.setContentView(stage);
        Window window = dialog.getWindow();
        this.hostWindow = window;
        if (window != null) {
            OrchardLockTime.Palette pal = palette();
            window.setBackgroundDrawable(new ColorDrawable(pal.skyTop));
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 29) {
                window.setNavigationBarContrastEnforced(false);
                window.setStatusBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            } else {
                View decor = window.getDecorView();
                decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            window.setWindowAnimations(R.style.Animation_FocusGarden_FullScreen);
        }
        dialog.show();
        if (window != null) {
            window.setLayout(-1, -1);
            applyBarAppearance(window, palette().lightBars);
        }
        layout.requestApplyInsets();
        syncPalette();
        stage.post(() -> {
            if (hostWindow != null) applyBarAppearance(hostWindow, palette().lightBars);
            refreshHeaderAnchor();
        });
    }

    static void applyBarAppearance(Window window, boolean lightBars) {
        if (window == null) return;
        View decor = window.getDecorView();
        int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags = decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(lightBars ? (flags | lightFlags) : (flags & ~lightFlags));
        if (Build.VERSION.SDK_INT >= 30) {
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(lightBars ? mask : 0, mask);
            }
            WindowInsetsController viewCtrl = decor.getWindowInsetsController();
            if (viewCtrl != null && viewCtrl != controller) {
                viewCtrl.setSystemBarsAppearance(lightBars ? mask : 0, mask);
            }
        }
    }

    LinearLayout centerBody() {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = column(context);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, dp(context, 12), 0, dp(context, 12));
        scroll.addView(body, -1, -2);
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return body;
    }

    static TextView caption(Context context, String label, int size) {
        TextView view = text(context, label, size, SECONDARY, false);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    static TextView clock(Context context, boolean light) {
        TextView clock = text(context, "", 84, TITLE, false);
        Typeface rounded = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        clock.setTypeface(rounded);
        clock.setIncludeFontPadding(false);
        clock.setFontFeatureSettings("tnum");
        clock.setLetterSpacing(0.02f);
        clock.setGravity(Gravity.CENTER);
        clock.setMaxLines(1);
        clock.setAutoSizeTextTypeUniformWithConfiguration(24, 91, 1, TypedValue.COMPLEX_UNIT_SP);
        return clock;
    }

    LinearLayout lockStatus(String label) {
        LinearLayout status = row(context);
        status.setGravity(Gravity.CENTER_VERTICAL);
        ImageView lockIcon = trackIcon(iconView(context, R.drawable.ic_lock, 14, palette().textSecondary));
        status.addView(lockIcon);
        space(status, 6);
        status.addView(trackSecondary(text(context, label, 13, palette().textSecondary, false)));
        return status;
    }

    static LinearLayout lockStatus(Context context, String label) {
        LinearLayout status = row(context);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.addView(iconView(context, R.drawable.ic_lock, 14, SECONDARY));
        space(status, 6);
        status.addView(text(context, label, 13, SECONDARY, false));
        return status;
    }

    static LinearLayout appShortcuts(Context context, Map<String, String> packages, String label, String empty,
                                     int titleColor, int labelColor, Consumer<String> onLaunch) {
        LinearLayout section = column(context);
        TextView header = caption(context, label, 14);
        header.setTextColor(titleColor);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        section.addView(header, -1, -2);
        gap(section, 10);
        if (packages.isEmpty()) {
            TextView emptyView = caption(context, empty, 12);
            emptyView.setTextColor(labelColor);
            section.addView(emptyView, -1, -2);
            return section;
        }

        if (packages.size() <= 5) {
            LinearLayout strip = row(context);
            strip.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            for (var entry : packages.entrySet()) {
                LinearLayout tile = buildAppTile(context, entry.getKey(), entry.getValue(), labelColor, onLaunch);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                strip.addView(tile, lp);
            }
            section.addView(strip, -1, -2);
        } else {
            HorizontalScrollView scroller = new HorizontalScrollView(context);
            scroller.setFillViewport(true);
            scroller.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = row(context);
            strip.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            for (var entry : packages.entrySet()) {
                LinearLayout tile = buildAppTile(context, entry.getKey(), entry.getValue(), labelColor, onLaunch);
                strip.addView(tile, dp(context, 72), -2);
            }
            scroller.addView(strip, -2, -2);
            section.addView(scroller, -1, -2);
        }
        return section;
    }

    static LinearLayout appShortcuts(Context context, Map<String, String> packages, String label, String empty,
                                     int titleColor, int labelColor, int expandBg, int expandStroke,
                                     int maxVisible, Runnable onExpand, Consumer<String> onLaunch) {
        if (onExpand == null || maxVisible <= 0 || packages.size() <= maxVisible) {
            return appShortcuts(context, packages, label, empty, titleColor, labelColor, onLaunch);
        }
        LinearLayout section = column(context);
        TextView header = caption(context, label, 14);
        header.setTextColor(titleColor);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        section.addView(header, -1, -2);
        gap(section, 10);

        LinearLayout strip = row(context);
        strip.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        int shown = 0;
        for (var entry : packages.entrySet()) {
            if (shown >= maxVisible) break;
            LinearLayout tile = buildAppTile(context, entry.getKey(), entry.getValue(), labelColor, onLaunch);
            strip.addView(tile, new LinearLayout.LayoutParams(0, -2, 1f));
            shown++;
        }
        LinearLayout expandTile = buildExpandTile(context, titleColor, labelColor, expandBg, expandStroke, onExpand);
        strip.addView(expandTile, new LinearLayout.LayoutParams(0, -2, 1f));
        section.addView(strip, -1, -2);
        return section;
    }

    private static LinearLayout buildExpandTile(Context context, int titleColor, int labelColor,
                                                int expandBg, int expandStroke, Runnable onExpand) {
        LinearLayout tile = column(context);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setBackground(touch(context, Color.TRANSPARENT, 12));
        tile.setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4));
        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(cardBg(context, expandBg, expandStroke, 12));
        ImageView icon = iconView(context, R.drawable.ic_expand, 20, titleColor);
        iconBox.addView(icon, new FrameLayout.LayoutParams(dp(context, 20), dp(context, 20), Gravity.CENTER));
        tile.addView(iconBox, dp(context, 44), dp(context, 44));
        gap(tile, 6);
        TextView title = caption(context, "展开全部", 11);
        title.setTextColor(labelColor);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(title, -1, -2);
        markButton(tile, "展开全部正向应用");
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.setOnClickListener(v -> {
            tapHaptic(v);
            onExpand.run();
        });
        return tile;
    }

    private static LinearLayout buildAppTile(Context context, String pkg, String appName,
                                             int labelColor, Consumer<String> onLaunch) {
        LinearLayout tile = column(context);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setBackground(touch(context, Color.TRANSPARENT, 12));
        tile.setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4));
        tile.addView(appIcon(context, pkg, 44, 12));
        gap(tile, 6);
        TextView title = caption(context, appName, 11);
        title.setTextColor(labelColor);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(title, -1, -2);
        markButton(tile, "打开" + appName);
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.setOnClickListener(v -> {
            tapHaptic(v);
            onLaunch.accept(pkg);
        });
        return tile;
    }

    static LinearLayout appShortcuts(Context context, Map<String, String> packages, String label, String empty,
                                     Consumer<String> onLaunch) {
        return appShortcuts(context, packages, label, empty, TITLE, SECONDARY, onLaunch);
    }

    static void markButton(View view, String label) {
        view.setContentDescription(label);
        view.setFocusable(true);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }

    /** Organic hand-drawn inked pebble button matching target-night.png. */
    static final class Action extends LinearLayout {
        private final boolean destructive;
        private final PebbleView pebble;
        private final TextView label;
        private int iconId;
        private int fillColor;
        private int inkColor;
        private int iconColor;

        Action(Context context, int icon, String caption, boolean destructive) {
            super(context);
            this.destructive = destructive;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setMinimumHeight(dp(context, 48));
            setBackground(null);
            setClickable(true);

            OrchardLockTime.Palette pal = OrchardLockTime.NIGHT_PALETTE;
            fillColor = destructive ? pal.pebbleStop : pal.pebblePause;
            inkColor = pal.ink;
            iconColor = pal.pebbleIcon;

            pebble = new PebbleView(context, destructive);
            pebble.setDuplicateParentStateEnabled(true);
            addView(pebble, dp(context, 66), dp(context, 50));
            gap(this, 6);

            label = text(context, "", 13, pal.textPrimary, false);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(2);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(label, -1, -2);
            update(icon, caption);
            applyPalette(pal);
        }

        void applyPalette(OrchardLockTime.Palette pal) {
            fillColor = destructive ? pal.pebbleStop : pal.pebblePause;
            inkColor = pal.ink;
            iconColor = pal.pebbleIcon;
            pebble.setColors(fillColor, inkColor, iconColor);
            label.setTextColor(pal.textPrimary);
        }

        void update(int icon, String caption) {
            if (iconId != icon) {
                iconId = icon;
                pebble.setIcon(icon);
            }
            if (!caption.contentEquals(label.getText())) {
                label.setText(caption);
                markButton(this, caption);
            }
        }
    }

    private static final class PebbleView extends View {
        private final boolean destructive;
        private final float dp;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pebblePath = new Path();
        private int fillColor = 0xFFFAE6C5;
        private int inkColor = 0xFF29251F;
        private int iconColor = 0xFF29251F;
        private Drawable iconDrawable;
        private boolean pressed;

        PebbleView(Context context, boolean destructive) {
            super(context);
            this.destructive = destructive;
            this.dp = getResources().getDisplayMetrics().density;
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(1.6f * dp);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setColors(int fill, int ink, int icon) {
            this.fillColor = fill;
            this.inkColor = ink;
            this.iconColor = icon;
            if (iconDrawable != null) iconDrawable.setTint(iconColor);
            invalidate();
        }

        void setIcon(int iconRes) {
            iconDrawable = getContext().getDrawable(iconRes);
            if (iconDrawable != null) {
                iconDrawable = iconDrawable.mutate();
                iconDrawable.setTint(iconColor);
            }
            invalidate();
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            boolean nowPressed = isPressed();
            if (nowPressed != pressed) {
                pressed = nowPressed;
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float pad = 2.5f * dp;
            float cx = w * 0.5f;
            float cy = h * 0.52f;
            float rx = w * 0.5f - pad;
            float ry = h * 0.5f - pad;

            // Organic rounded pebble contour (slightly flat base, soft asymmetric dome)
            pebblePath.reset();
            if (!destructive) {
                pebblePath.moveTo(cx - rx * 0.88f, cy + ry * 0.48f);
                pebblePath.cubicTo(cx - rx * 1.06f, cy - ry * 0.12f, cx - rx * 0.65f, cy - ry * 1.02f, cx - rx * 0.04f, cy - ry * 0.96f);
                pebblePath.cubicTo(cx + rx * 0.62f, cy - ry * 0.94f, cx + rx * 1.05f, cy - ry * 0.18f, cx + rx * 0.90f, cy + ry * 0.46f);
                pebblePath.cubicTo(cx + rx * 0.72f, cy + ry * 0.92f, cx - rx * 0.66f, cy + ry * 0.94f, cx - rx * 0.88f, cy + ry * 0.48f);
            } else {
                pebblePath.moveTo(cx - rx * 0.90f, cy + ry * 0.42f);
                pebblePath.cubicTo(cx - rx * 1.04f, cy - ry * 0.24f, cx - rx * 0.55f, cy - ry * 0.98f, cx + rx * 0.06f, cy - ry * 0.98f);
                pebblePath.cubicTo(cx + rx * 0.70f, cy - ry * 0.94f, cx + rx * 1.06f, cy - ry * 0.16f, cx + rx * 0.86f, cy + ry * 0.48f);
                pebblePath.cubicTo(cx + rx * 0.64f, cy + ry * 0.94f, cx - rx * 0.70f, cy + ry * 0.92f, cx - rx * 0.90f, cy + ry * 0.42f);
            }
            pebblePath.close();

            int drawFill = pressed ? OrchardLockTime.lerpColor(fillColor, 0xFF000000, 0.12f) : fillColor;
            fillPaint.setColor(drawFill);
            canvas.drawPath(pebblePath, fillPaint);
            strokePaint.setColor(inkColor);
            canvas.drawPath(pebblePath, strokePaint);
            strokePaint.setColor(0x553c2618);
            canvas.drawLine(cx - .71f * rx, cy + .12f * ry, cx - .62f * rx, cy + .34f * ry, strokePaint);
            canvas.drawLine(cx - .56f * rx, cy + .41f * ry, cx - .50f * rx, cy + .47f * ry, strokePaint);
            canvas.drawLine(cx + .71f * rx, cy + .08f * ry, cx + .66f * rx, cy + .22f * ry, strokePaint);

            if (iconDrawable != null) {
                int half = Math.round(10.5f * dp);
                int ix = Math.round(cx);
                int iy = Math.round(cy - 0.5f * dp);
                iconDrawable.setBounds(ix - half, iy - half, ix + half, iy + half);
                iconDrawable.draw(canvas);
            }
        }
    }
}
