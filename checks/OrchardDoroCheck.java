package com.focusgarden.app;

import java.util.List;

final class OrchardDoroCheck {
    public static void main(String[] args) {
        checkStandingAndSteps();
        checkBoundsAndClamping();
        checkAutonomousCycleWithTrees();
        checkAutonomousEmptyGarden();
        checkHappyAndReducedMotion();
        checkGoToTreeAndMeadow();
        checkDragAndRelease();
        checkSmoothTurnAndSpringAndGait();
        checkAdmirePourAndTapRipple();
        checkNightModeBehavior();
        checkLockTimeBoundaries();
        for (int fps : new int[]{20, 60, 120}) {
            checkFrontFacing(1f / fps, OrchardDoro.Gardener.PHOEBE);
            checkFrontFacing(1f / fps, OrchardDoro.Gardener.FISH);
            checkFrontFacing(1f / fps, OrchardDoro.Gardener.XIAOSI);
        }
        System.out.println("PASS: OrchardDoro movement, physics, particles and gardener gait, hops and pours");
    }

    private static void checkStandingAndSteps() {
        OrchardDoro p = new OrchardDoro(42L);
        for (OrchardDoro.Gardener gardener : OrchardDoro.Gardener.values()) {
            p.gardener = gardener;
            for (OrchardDoro.Action action : List.of(OrchardDoro.Action.IDLE, OrchardDoro.Action.ADMIRE)) {
                p.action = action;
                for (int i = 0; i < 180; i++) {
                    p.stateTimer = i / 60f;
                    equal(0f, p.renderTiltDeg());
                    equal(0f, p.hopOffsetUnits());
                }
            }
        }
        OrchardDoro phoebe = new OrchardDoro(42L);
        phoebe.gardener = OrchardDoro.Gardener.PHOEBE;
        p.gardener = OrchardDoro.Gardener.FISH;
        p.commandGoTo(820, 340, 1000, 400, List.of(), false);
        phoebe.commandGoTo(820, 340, 1000, 400, List.of(), false);
        for (int i = 0; i < 180; i++) {
            p.update(1f / 60f, List.of(), false);
            phoebe.update(1f / 60f, List.of(), false);
            equal(phoebe.walkFrameIndex(), p.walkFrameIndex());
            equal(phoebe.hopOffsetUnits(), p.hopOffsetUnits());
            equal(phoebe.renderTiltDeg(), p.renderTiltDeg());
        }
    }

    private static void checkFrontFacing(float dt, OrchardDoro.Gardener gardener) {
        OrchardDoro p = new OrchardDoro(43L);
        p.gardener = gardener;
        boolean fish = gardener == OrchardDoro.Gardener.FISH;
        p.xRatio = 0.8f;
        p.commandGoTo(150f, 340f, 1000f, 400f, List.of(), false);
        boolean[] frames = new boolean[4];
        for (int i = 0; i < 8 / dt && p.action == OrchardDoro.Action.WALKING; i++) {
            p.update(dt, List.of(), false);
            assertTrue(Math.abs(p.renderFlipX()) >= 0.82f, "turn should keep hat width");
            if (p.action == OrchardDoro.Action.WALKING) {
                equal(1f, p.scaleX());
                equal(1f, p.scaleY());
            }
            frames[p.walkFrameIndex()] = true;
        }
        for (boolean seen : frames) assertTrue(seen, "both strides and contacts should play");
        equal(OrchardDoro.Action.HAPPY, p.action);
        float[] peaks = new float[2];
        int landings = 0;
        float previous = 0f;
        for (int i = 0; i < 3 / dt && p.action == OrchardDoro.Action.HAPPY; i++) {
            p.update(dt, List.of(), false);
            float height = p.hopOffsetUnits();
            if (height > 0f) {
                assertTrue(landings < 2, "unexpected third jump");
                peaks[landings] = Math.max(peaks[landings], height);
            } else if (previous > 0f) {
                equal(OrchardDoro.Action.HAPPY, p.action);
                landings++;
            }
            previous = height;
        }
        equal(2, landings);
        assertTrue(peaks[0] > peaks[1] && peaks[1] > 0.08f, "shorter rebound");

        p.startDrag();
        p.dragTo(400f, 340f, 1000f, 400f);
        for (int i = 0; i < 0.5f / dt; i++) p.update(dt, List.of(), false);
        p.endDrag(List.of());
        int pours = 0;
        boolean pouring = false;
        for (int i = 0; i < 5 / dt && p.action == OrchardDoro.Action.WATERING; i++) {
            p.update(dt, List.of(), false);
            if (p.dropHeight > 0f) {
                equal(0f, p.stateTimer);
                equal(-1, p.wateringTreeIndex());
            }
            boolean emitted = false;
            for (OrchardDoro.WaterDrop drop : p.waterDrops) {
                if (!drop.active || drop.age > 0f) continue;
                assertTrue(p.dropHeight == 0f && p.isPourDip(), "pour only after landing and tipping");
                float expectedLx = switch (gardener) {
                    case FISH -> 0.1824f;
                    case XIAOSI -> 0.2468f;
                    default -> 0.267f;
                };
                float expectedLy = switch (gardener) {
                    case FISH -> 0.2204f;
                    case XIAOSI -> 0.1854f;
                    default -> 0.103f;
                };
                assertTrue(Math.abs(drop.lx + expectedLx) < 0.01f && Math.abs(drop.ly + expectedLy) < 0.015f,
                        "drop should leave the tilted spout");
                emitted = true;
            }
            if (!pouring && emitted) pours++;
            pouring = p.isPourDip();
        }
        equal(2, pours);
        for (OrchardDoro.WaterDrop drop : p.waterDrops) assertTrue(!drop.active, "finish splashes before leaving");
        p.startDrag();
        p.endDrag(List.of(), true);
        equal(0f, p.dropHeight);
        p.update(dt, List.of(), true);
        equal(0f, p.stateTimer);
        for (int height : new int[]{440, 572}) {
            p.setSceneSize(968, height);
            p.commandGoTo(484f, height * OrchardDoro.EMPTY_SPOT_Y, 968, height, List.of(), true);
            float reach = Math.abs(p.xRatio - OrchardDoro.EMPTY_SPOT_X) * 968;
            assertTrue(Math.abs(reach - p.drawSize(height) * (fish ? 0.55f : 0.5f)) < height * 0.02f,
                    "water should reach soil in both gallery and garden");
        }
    }

    private static void checkBoundsAndClamping() {
        OrchardDoro doro = new OrchardDoro(1234L);
        assertTrue(inBounds(doro), "initial position in bounds");
        doro.dragTo(-500f, -500f, 1000f, 400f);
        equal(OrchardDoro.MIN_X, doro.xRatio);
        equal(OrchardDoro.MIN_Y, doro.yRatio);
        doro.dragTo(5000f, 5000f, 1000f, 400f);
        equal(OrchardDoro.MAX_X, doro.xRatio);
        equal(OrchardDoro.MAX_Y, doro.yRatio);
    }

    private static void checkAutonomousCycleWithTrees() {
        OrchardDoro doro = new OrchardDoro(42L);
        List<OrchardDoro.TreeSpot> trees = List.of(
                new OrchardDoro.TreeSpot(0.50f, 0.72f, false),
                new OrchardDoro.TreeSpot(0.33f, 0.89f, true),
                new OrchardDoro.TreeSpot(0.67f, 0.89f, false)
        );
        boolean sawWalk = false;
        boolean sawWater = false;
        boolean sawWaterDrop = false;
        boolean sawHappy = false;
        boolean sawEmote = false;
        for (int step = 0; step < 10800; step++) { // 180s at ~60fps
            doro.update(1f / 60f, trees, false);
            assertTrue(inBounds(doro), "autonomous position in bounds at step " + step);
            if (doro.action == OrchardDoro.Action.WALKING) sawWalk = true;
            if (doro.action == OrchardDoro.Action.WATERING && doro.wateringTreeIndex() >= 0) sawWater = true;
            if (doro.action == OrchardDoro.Action.HAPPY) sawHappy = true;
            for (OrchardDoro.WaterDrop d : doro.waterDrops) {
                if (d.active) sawWaterDrop = true;
            }
            for (OrchardDoro.EmoteParticle e : doro.emotes) {
                if (e.active) sawEmote = true;
            }
        }
        assertTrue(sawWalk, "should autonomously walk");
        assertTrue(sawWater, "should autonomously water a planted tree");
        assertTrue(sawWaterDrop, "watering should emit water drops");
        assertTrue(sawHappy, "should enter happy state");
        assertTrue(sawEmote, "should emit emote particles");
    }

    private static void checkAutonomousEmptyGarden() {
        OrchardDoro doro = new OrchardDoro(999L);
        boolean sawEmptyWater = false;
        for (int step = 0; step < 7200; step++) { // 120s
            doro.update(1f / 60f, List.of(), false);
            assertTrue(inBounds(doro), "empty orchard position in bounds");
            if (doro.action == OrchardDoro.Action.WATERING && doro.wateringTreeIndex() == -2) {
                sawEmptyWater = true;
                break;
            }
        }
        assertTrue(sawEmptyWater, "should autonomously water empty seed plot");
    }

    private static void checkHappyAndReducedMotion() {
        OrchardDoro doro = new OrchardDoro(7L);
        doro.triggerHappy();
        equal(OrchardDoro.Action.HAPPY, doro.action);
        int activeEmotes = 0;
        for (OrchardDoro.EmoteParticle e : doro.emotes) if (e.active) activeEmotes++;
        assertTrue(activeEmotes >= 3, "triggerHappy should burst emotes");

        float prevX = doro.xRatio;
        float prevY = doro.yRatio;
        doro.update(0.016f, List.of(), true);
        equal(prevX, doro.xRatio);
        equal(prevY, doro.yRatio);
        equal(0f, doro.animTime);

        // commandGoTo with reducedMotion jumps immediately to target
        List<OrchardDoro.TreeSpot> trees = List.of(new OrchardDoro.TreeSpot(0.67f, 0.89f, false));
        doro.commandGoTo(670f, 310f, 1000f, 400f, trees, true);
        equal(OrchardDoro.Action.WATERING, doro.action);
        equal(0, doro.wateringTreeIndex());
    }

    private static void checkGoToTreeAndMeadow() {
        OrchardDoro doro = new OrchardDoro(17L);
        List<OrchardDoro.TreeSpot> trees = List.of(new OrchardDoro.TreeSpot(0.66f, 0.88f, false));
        doro.commandGoTo(660f, 300f, 1000f, 400f, trees, false);
        equal(OrchardDoro.Action.WALKING, doro.action);
        for (int step = 0; step < 600; step++) {
            doro.update(1f / 60f, trees, false);
            if (doro.action == OrchardDoro.Action.WATERING) break;
        }
        equal(OrchardDoro.Action.WATERING, doro.action);
        equal(0, doro.wateringTreeIndex());
        assertTrue(doro.facingRight, "should face right toward tree at 0.66");

        doro.commandGoTo(200f, 340f, 1000f, 400f, trees, false);
        equal(OrchardDoro.Action.WALKING, doro.action);
        for (int step = 0; step < 600; step++) {
            doro.update(1f / 60f, trees, false);
            if (doro.action == OrchardDoro.Action.HAPPY) break;
        }
        equal(OrchardDoro.Action.HAPPY, doro.action);
    }

    private static void checkDragAndRelease() {
        OrchardDoro doro = new OrchardDoro(55L);
        List<OrchardDoro.TreeSpot> trees = List.of(new OrchardDoro.TreeSpot(0.50f, 0.88f, false));
        doro.startDrag();
        equal(OrchardDoro.Action.CARRIED, doro.action);
        doro.dragTo(420f, 352f, 1000f, 400f);
        assertTrue(doro.facingRight, "dragged right should face right");
        doro.endDrag(trees);
        equal(OrchardDoro.Action.WATERING, doro.action);
        equal(0, doro.wateringTreeIndex());
        assertTrue(doro.facingRight, "released left of tree should face right");

        doro.startDrag();
        doro.dragTo(150f, 360f, 1000f, 400f);
        doro.endDrag(trees);
        equal(OrchardDoro.Action.HAPPY, doro.action);
    }

    private static void checkSmoothTurnAndSpringAndGait() {
        OrchardDoro doro = new OrchardDoro(101L);
        doro.facingRight = true;
        doro.facingScale = 1f;
        // Flip left and confirm gradual 3D-card turn & non-degenerate renderFlipX
        doro.facingRight = false;
        boolean sawMidTurn = false;
        for (int i = 0; i < 40; i++) {
            doro.update(1f / 60f, List.of(), false);
            float flip = doro.renderFlipX();
            assertTrue(Math.abs(flip) >= 0.08f, "renderFlipX must never degenerate to 0");
            if (Math.abs(doro.facingScale) < 0.85f) sawMidTurn = true;
        }
        assertTrue(sawMidTurn, "facingScale should ease smoothly across 0");
        assertTrue(doro.facingScale <= -0.99f, "facingScale should finish facing left");

        // Damped harmonic squash spring settles cleanly back to ~1.0 scale
        doro.impulseSquash(2.5f);
        doro.update(0.05f, List.of(), false);
        assertTrue(Math.abs(doro.scaleX() - 1f) > 0.01f, "squash spring should visibly deform");
        for (int i = 0; i < 90; i++) doro.update(1f / 60f, List.of(), false);
        assertTrue(Math.abs(doro.scaleX() - 1f) < 0.02f && Math.abs(doro.scaleY() - 1f) < 0.02f,
                "squash spring should settle back near 1.0");

        // 4-phase trot gait visits all 4 frame indices and spawns dust puffs on paw contact
        doro.commandGoTo(820f, 340f, 1000f, 400f, List.of(), false);
        boolean[] seen = new boolean[4];
        boolean sawDust = false;
        for (int i = 0; i < 240; i++) {
            doro.update(1f / 60f, List.of(), false);
            if (doro.action == OrchardDoro.Action.WALKING) seen[doro.walkFrameIndex()] = true;
            for (OrchardDoro.DustPuff p : doro.dustPuffs) if (p.active) sawDust = true;
        }
        assertTrue(seen[0] && seen[1] && seen[2] && seen[3], "4-phase gait must visit frames 0,1,2,3");
        assertTrue(sawDust, "paw contact must spawn dust puffs");

        // Gravity drop landing after drag release
        doro.startDrag();
        for (int i = 0; i < 30; i++) doro.update(1f / 60f, List.of(), false);
        doro.dragTo(700f, 340f, 1000f, 400f);
        assertTrue(Math.abs(doro.dragSwingVel) > 0.1f, "dragging should excite pendulum swing velocity");
        doro.endDrag(List.of());
        assertTrue(doro.dropHeight > 0.05f, "endDrag should start gravity drop from lift height");
        for (int i = 0; i < 60; i++) doro.update(1f / 60f, List.of(), false);
        equal(0f, doro.dropHeight);
    }

    private static void checkAdmirePourAndTapRipple() {
        OrchardDoro doro = new OrchardDoro(202L);
        List<OrchardDoro.TreeSpot> trees = List.of(new OrchardDoro.TreeSpot(0.50f, 0.88f, true));
        // Tap-target ripple lifecycle
        doro.commandGoTo(500f, 300f, 1000f, 400f, trees, false);
        assertTrue(doro.tapRippleActive, "commandGoTo should activate tap ripple");
        for (int i = 0; i < 60; i++) doro.update(1f / 60f, trees, false);
        assertTrue(!doro.tapRippleActive, "tap ripple should expire after max age");

        // Reach watering and confirm isPourDip() oscillates
        boolean sawDipFalse = false;
        boolean sawDipTrue = false;
        boolean sawAdmire = false;
        for (int i = 0; i < 3600; i++) {
            doro.update(1f / 60f, trees, false);
            if (doro.action == OrchardDoro.Action.WATERING) {
                if (doro.isPourDip()) sawDipTrue = true;
                else sawDipFalse = true;
            }
            if (doro.action == OrchardDoro.Action.ADMIRE) sawAdmire = true;
        }
        assertTrue(sawDipTrue && sawDipFalse, "watering should alternate between normal and dip pour frames");
        assertTrue(sawAdmire, "ripe tree orchard should autonomously trigger ADMIRE state");
    }

    private static void checkNightModeBehavior() {
        List<OrchardDoro.TreeSpot> trees = List.of(
                new OrchardDoro.TreeSpot(0.50f, 0.72f, false),
                new OrchardDoro.TreeSpot(0.33f, 0.89f, true),
                new OrchardDoro.TreeSpot(0.67f, 0.89f, false)
        );
        for (OrchardDoro.Gardener gardener : OrchardDoro.Gardener.values()) {
            for (List<OrchardDoro.TreeSpot> sceneTrees : List.of(trees, List.<OrchardDoro.TreeSpot>of())) {
                OrchardDoro d = new OrchardDoro(77L + gardener.ordinal());
                d.gardener = gardener;
                d.nightMode = true;
                d.settleForNight();
                int restSteps = 0;
                int walkSteps = 0;
                int waterSteps = 0;
                int total = 18000; // 300s at 60fps
                for (int i = 0; i < total; i++) {
                    d.update(1f / 60f, sceneTrees, false);
                    assertTrue(inBounds(d), "night position in bounds for " + gardener);
                    if (d.action == OrchardDoro.Action.RESTING) restSteps++;
                    else if (d.action == OrchardDoro.Action.WALKING) walkSteps++;
                    else if (d.action == OrchardDoro.Action.WATERING) waterSteps++;
                }
                assertTrue(restSteps / (float) total > 0.65f,
                        "expected >65% resting at night for " + gardener + ", got " + (restSteps / (float) total));
                assertTrue(walkSteps > 0 && walkSteps / (float) total < 0.25f,
                        "expected occasional strolling at night for " + gardener + ", got " + (walkSteps / (float) total));
                equal(0, waterSteps);
            }
        }
        // Explicit user tap on a tree still allows watering at night.
        OrchardDoro d = new OrchardDoro(91L);
        d.nightMode = true;
        d.commandGoTo(500f, 280f, 1000f, 400f, trees, true);
        equal(OrchardDoro.Action.WATERING, d.action);
        equal(0, d.wateringTreeIndex());
    }

    private static void checkLockTimeBoundaries() {
        equal(OrchardLockTime.Phase.NIGHT, OrchardLockTime.phaseForMinute(0));
        equal(OrchardLockTime.Phase.NIGHT, OrchardLockTime.phaseForMinute(5 * 60 + 59));
        equal(OrchardLockTime.Phase.DAWN, OrchardLockTime.phaseForMinute(6 * 60));
        equal(OrchardLockTime.Phase.DAWN, OrchardLockTime.phaseForMinute(7 * 60 + 59));
        equal(OrchardLockTime.Phase.DAY, OrchardLockTime.phaseForMinute(8 * 60));
        equal(OrchardLockTime.Phase.DAY, OrchardLockTime.phaseForMinute(16 * 60 + 59));
        equal(OrchardLockTime.Phase.DUSK, OrchardLockTime.phaseForMinute(17 * 60));
        equal(OrchardLockTime.Phase.DUSK, OrchardLockTime.phaseForMinute(18 * 60 + 59));
        equal(OrchardLockTime.Phase.NIGHT, OrchardLockTime.phaseForMinute(19 * 60));
        equal(OrchardLockTime.Phase.NIGHT, OrchardLockTime.phaseForMinute(23 * 60 + 59));
        // Negative / overflow wraparound
        equal(OrchardLockTime.Phase.NIGHT, OrchardLockTime.phaseForMinute(-1));
        equal(OrchardLockTime.Phase.NIGHT, OrchardLockTime.phaseForMinute(1440));
        // Blend endpoints & lightBars flip
        equal(OrchardLockTime.NIGHT_PALETTE.skyTop,
                OrchardLockTime.blend(OrchardLockTime.NIGHT_PALETTE, OrchardLockTime.DAY_PALETTE, 0f).skyTop);
        equal(OrchardLockTime.DAY_PALETTE.skyTop,
                OrchardLockTime.blend(OrchardLockTime.NIGHT_PALETTE, OrchardLockTime.DAY_PALETTE, 1f).skyTop);
        equal(false, OrchardLockTime.blend(OrchardLockTime.NIGHT_PALETTE, OrchardLockTime.DAY_PALETTE, 0.25f).lightBars);
        equal(true, OrchardLockTime.blend(OrchardLockTime.NIGHT_PALETTE, OrchardLockTime.DAY_PALETTE, 0.75f).lightBars);
        assertTrue(OrchardLockTime.NIGHT_PALETTE.lanternGlow > OrchardLockTime.DAY_PALETTE.lanternGlow,
                "night lantern should glow brighter than day");
    }

    private static boolean inBounds(OrchardDoro d) {
        return d.xRatio >= OrchardDoro.MIN_X && d.xRatio <= OrchardDoro.MAX_X
                && d.yRatio >= OrchardDoro.MIN_Y && d.yRatio <= OrchardDoro.MAX_Y;
    }

    private static void assertTrue(boolean cond, String message) {
        if (!cond) throw new AssertionError(message);
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("expected " + expected + " but got " + actual);
        }
    }
}
