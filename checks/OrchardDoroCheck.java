package com.focusgarden.app;

import java.util.List;

final class OrchardDoroCheck {
    public static void main(String[] args) {
        checkBoundsAndClamping();
        checkAutonomousCycleWithTrees();
        checkAutonomousEmptyGarden();
        checkHappyAndReducedMotion();
        checkGoToTreeAndMeadow();
        checkDragAndRelease();
        checkSmoothTurnAndSpringAndGait();
        checkAdmirePourAndTapRipple();
        System.out.println("PASS: OrchardDoro bounds, 4-phase gait, spring/pendulum physics, smooth turn, admire/water/ripple and particles");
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
