package com.focusgarden.app;

import java.time.ZonedDateTime;

/**
 * Pure-Java time-of-day phase and color palette engine for the unified orchard lock screens
 * (Focus, Purpose, and Early Sleep). Aligned with the orchard's 06:00 / 19:00 day-night boundary
 * and independent of the 04:00 business-day reset.
 */
final class OrchardLockTime {
    enum Phase {
        DAWN,   // 06:00 - 07:59
        DAY,    // 08:00 - 16:59
        DUSK,   // 17:00 - 18:59
        NIGHT   // 19:00 - 05:59
    }

    static final class Palette {
        final int skyTop;
        final int skyBottom;
        final int dotColor;
        final int farHill;
        final int midBush;
        final int nearHill;
        final int bottomMeadow;
        final int pathFill;
        final int treeTrunk;
        final int foliageDark;
        final int foliageMain;
        final int foliageLight;
        final int ink;
        final int textPrimary;
        final int textSecondary;
        final int pebblePause;
        final int pebbleStop;
        final int pebbleIcon;
        final int controlFill;
        final int controlStroke;
        final int tabSelectedFill;
        final int cloudFill;
        final int celestialFill;
        final boolean lightBars;
        final float lanternGlow;

        Palette(int skyTop, int skyBottom, int dotColor, int farHill, int midBush, int nearHill,
                int bottomMeadow, int pathFill, int treeTrunk, int foliageDark, int foliageMain,
                int foliageLight, int ink, int textPrimary, int textSecondary, int pebblePause,
                int pebbleStop, int pebbleIcon, int controlFill, int controlStroke,
                int tabSelectedFill, int cloudFill, int celestialFill,
                boolean lightBars, float lanternGlow) {
            this.skyTop = skyTop;
            this.skyBottom = skyBottom;
            this.dotColor = dotColor;
            this.farHill = farHill;
            this.midBush = midBush;
            this.nearHill = nearHill;
            this.bottomMeadow = bottomMeadow;
            this.pathFill = pathFill;
            this.treeTrunk = treeTrunk;
            this.foliageDark = foliageDark;
            this.foliageMain = foliageMain;
            this.foliageLight = foliageLight;
            this.ink = ink;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.pebblePause = pebblePause;
            this.pebbleStop = pebbleStop;
            this.pebbleIcon = pebbleIcon;
            this.controlFill = controlFill;
            this.controlStroke = controlStroke;
            this.tabSelectedFill = tabSelectedFill;
            this.cloudFill = cloudFill;
            this.celestialFill = celestialFill;
            this.lightBars = lightBars;
            this.lanternGlow = lanternGlow;
        }
    }

    static final int DAWN_START_MIN = 6 * 60;
    static final int DAY_START_MIN = 8 * 60;
    static final int DUSK_START_MIN = 17 * 60;
    static final int NIGHT_START_MIN = 19 * 60;

    /** Debug-only minute-of-day override (0..1439); -1 uses real device local time. */
    static volatile int debugMinuteOfDay = -1;

    static final Palette NIGHT_PALETTE = new Palette(
            0xFF1F363C, 0xFF284347, 0x1AFFF4D6,
            0xFF47605B, 0xFF567060, 0xFF7B8E67,
            0xFF29443F, 0xFFC2B996, 0xFF83684F,
            0xFF4F664C, 0xFF6A835B, 0xFF859D6A,
            0xFF24211C, 0xFFFFF2D5, 0xFFE8E6CC,
            0xFFFAE6C5, 0xFFF4BFAE, 0xFF29251F,
            0x36FFFFFF, 0x55FFF2D5, 0x4DFBF0D5,
            0xFF687E7D, 0xFFFBE2A2, false, 1.0f
    );

    static final Palette DAY_PALETTE = new Palette(
            0xFFCAE7E8, 0xFFDFF2EE, 0x1A3D5F5B,
            0xFF9AC3B0, 0xFFADCFA7, 0xFFC3DDA0,
            0xFFD6E8C2, 0xFFE3D8B5, 0xFF9A7757,
            0xFF5E8859, 0xFF7EA769, 0xFF9DC37D,
            0xFF2E382E, 0xFF203E37, 0xFF38534A,
            0xFFFFEFC9, 0xFFF6C2B0, 0xFF29251F,
            0x96FFFFFF, 0x48203E37, 0xCCFFFFFF,
            0xFFF9FCF9, 0xFFFCE28A, true, 0.08f
    );

    static final Palette DAWN_PALETTE = new Palette(
            0xFFC8D7DA, 0xFFF6DFCA, 0x184F4E56,
            0xFF8DAFA9, 0xFFA2C2A6, 0xFFC4D7A2,
            0xFFD8E2C1, 0xFFE5D8B6, 0xFF967456,
            0xFF5C7E58, 0xFF7B9D67, 0xFF9ABA7A,
            0xFF2D302A, 0xFF233834, 0xFF3F534C,
            0xFFFFEECE, 0xFFF5C1AE, 0xFF29251F,
            0x8FFFFFFF, 0x44233834, 0xCCFFF8EC,
            0xFFFCF3E8, 0xFFFFD097, true, 0.35f
    );

    static final Palette DUSK_PALETTE = new Palette(
            0xFF475765, 0xFFD49A7B, 0x1CFFEED2,
            0xFF6E756B, 0xFF7D8164, 0xFF9E9869,
            0xFF394E43, 0xFFD3BE93, 0xFF866349,
            0xFF526646, 0xFF6E8151, 0xFF91985E,
            0xFF27221E, 0xFFFFF3DC, 0xFFF0E4C8,
            0xFFFAE6C5, 0xFFF4BFAE, 0xFF29251F,
            0x3DFFFFFF, 0x60FFF2D5, 0x52FFF0D4,
            0xFFC99D8C, 0xFFFFBE7A, false, 0.78f
    );

    private OrchardLockTime() {}

    static int currentMinuteOfDay() {
        int override = debugMinuteOfDay;
        if (override >= 0 && override < 1440) return override;
        ZonedDateTime now = ZonedDateTime.now();
        return now.getHour() * 60 + now.getMinute();
    }

    static Phase currentPhase() {
        return phaseForMinute(currentMinuteOfDay());
    }

    static Phase phaseForMinute(int minuteOfDay) {
        int m = Math.floorMod(minuteOfDay, 1440);
        if (m >= DAWN_START_MIN && m < DAY_START_MIN) return Phase.DAWN;
        if (m >= DAY_START_MIN && m < DUSK_START_MIN) return Phase.DAY;
        if (m >= DUSK_START_MIN && m < NIGHT_START_MIN) return Phase.DUSK;
        return Phase.NIGHT;
    }

    static Palette paletteFor(Phase phase) {
        return switch (phase) {
            case DAWN -> DAWN_PALETTE;
            case DAY -> DAY_PALETTE;
            case DUSK -> DUSK_PALETTE;
            case NIGHT -> NIGHT_PALETTE;
        };
    }

    static Palette blend(Palette a, Palette b, float rawT) {
        float t = Math.max(0f, Math.min(1f, rawT));
        if (t <= 0.001f) return a;
        if (t >= 0.999f) return b;
        return new Palette(
                lerpColor(a.skyTop, b.skyTop, t),
                lerpColor(a.skyBottom, b.skyBottom, t),
                lerpColor(a.dotColor, b.dotColor, t),
                lerpColor(a.farHill, b.farHill, t),
                lerpColor(a.midBush, b.midBush, t),
                lerpColor(a.nearHill, b.nearHill, t),
                lerpColor(a.bottomMeadow, b.bottomMeadow, t),
                lerpColor(a.pathFill, b.pathFill, t),
                lerpColor(a.treeTrunk, b.treeTrunk, t),
                lerpColor(a.foliageDark, b.foliageDark, t),
                lerpColor(a.foliageMain, b.foliageMain, t),
                lerpColor(a.foliageLight, b.foliageLight, t),
                lerpColor(a.ink, b.ink, t),
                lerpColor(a.textPrimary, b.textPrimary, t),
                lerpColor(a.textSecondary, b.textSecondary, t),
                lerpColor(a.pebblePause, b.pebblePause, t),
                lerpColor(a.pebbleStop, b.pebbleStop, t),
                lerpColor(a.pebbleIcon, b.pebbleIcon, t),
                lerpColor(a.controlFill, b.controlFill, t),
                lerpColor(a.controlStroke, b.controlStroke, t),
                lerpColor(a.tabSelectedFill, b.tabSelectedFill, t),
                lerpColor(a.cloudFill, b.cloudFill, t),
                lerpColor(a.celestialFill, b.celestialFill, t),
                t < 0.5f ? a.lightBars : b.lightBars,
                a.lanternGlow + (b.lanternGlow - a.lanternGlow) * t
        );
    }

    static int lerpColor(int c1, int c2, float t) {
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static boolean isDarkPhase(Phase phase) {
        return phase == Phase.NIGHT || phase == Phase.DUSK;
    }
}
