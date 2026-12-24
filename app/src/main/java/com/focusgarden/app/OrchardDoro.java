package com.focusgarden.app;

import java.util.List;

/**
 * Pure-Java autonomous movement, action state machine, spring/pendulum physics,
 * 4-phase trot gait, and particle pools for Gardener Doro inside the Abstinence orchard.
 */
final class OrchardDoro {
    enum Action { IDLE, WALKING, WATERING, HAPPY, RESTING, CARRIED, ADMIRE }

    record TreeSpot(float xRatio, float groundYRatio, boolean ripe) {}

    static final class WaterDrop {
        boolean active;
        boolean splashed;
        float lx;
        float ly;
        float vx;
        float vy;
        float age;
        float maxAge;
        float splashAge;
        float size;
    }

    static final class EmoteParticle {
        boolean active;
        int kind; // 0 = heart, 1 = sparkle, 2 = zzz
        float lx;
        float ly;
        float vx;
        float vy;
        float age;
        float maxAge;
        float scale;
    }

    static final class DustPuff {
        boolean active;
        float xRatio;
        float yRatio;
        float vxRatio;
        float vyRatio;
        float age;
        float maxAge;
        float sizeRatio;
    }

    static final float MIN_X = 0.12f;
    static final float MAX_X = 0.88f;
    static final float MIN_Y = 0.74f;
    static final float MAX_Y = 0.93f;
    static final float EMPTY_SPOT_X = 0.50f;
    static final float EMPTY_SPOT_Y = 0.845f;
    static final float BODY_PIVOT_Y = -0.24f;
    private static final float FRONT_STRIDE = 0.36f;

    static final float TAP_RIPPLE_MAX_AGE = 0.55f;
    static final int WATER_POOL_SIZE = 12;
    static final int EMOTE_POOL_SIZE = 6;
    static final int DUST_POOL_SIZE = 8;

    private static final float WALK_SPEED = 0.14f;
    private static final float WALK_MIN_SPEED = 0.045f;
    private static final float TURN_SPEED = 13f;
    private static final float SPRING_K = 140f;
    private static final float SPRING_DAMP = 11f;
    private static final float DROP_GRAVITY = 1.9f;
    private static final float HAPPY_HOP_RATE = 2.2f;
    private static final float REST_EMOTE_INTERVAL = 1.35f;
    private static final float ADMIRE_EMOTE_INTERVAL = 0.85f;
    private static final float BLINK_DURATION = 0.14f;

    final WaterDrop[] waterDrops = new WaterDrop[WATER_POOL_SIZE];
    final EmoteParticle[] emotes = new EmoteParticle[EMOTE_POOL_SIZE];
    final DustPuff[] dustPuffs = new DustPuff[DUST_POOL_SIZE];

    enum Gardener { DORO, PHOEBE, FISH, XIAOSI }
    Gardener gardener = Gardener.DORO;
    boolean nightMode;

    boolean frontFacing() {
        return gardener != Gardener.DORO;
    }

    float xRatio = 0.24f;
    float yRatio = 0.87f;
    boolean facingRight = true;
    float facingScale = 1f; // +1 = right, -1 = left (eased smoothly for 3D-card turning)

    float targetXRatio = 0.24f;
    float targetYRatio = 0.87f;
    int targetTreeIndex = -1; // -1 = none, -2 = empty seed plot, >= 0 = planted tree index
    boolean arriveWater;
    boolean arriveHappy;
    boolean arriveAdmire;

    Action action = Action.IDLE;
    float stateTimer;
    float stateDuration = 1.6f;
    float animTime;

    // 4-phase trot gait & velocity easing
    float currentSpeed;
    float gaitPhase; // [0..1)
    private int lastGaitContact = -1;

    // Blinking & idle glance
    float blinkTimer = 2.8f;
    float blinkProgress; // 0 = open, 1 = closed
    private boolean idleGlanced;

    // Carried lift, gravity drop landing & pendulum swing
    float liftAmount;
    float dropHeight;
    float dropVel;
    float dragSwingAngle;
    float dragSwingVel;

    // Damped harmonic squash-and-stretch spring
    float squashPos;
    float squashVel;

    // Discrete parabolic happy hop tracking
    private int lastHappyHopCount;

    // Tap-target ripple marker
    boolean tapRippleActive;
    float tapRippleX;
    float tapRippleY;
    float tapRippleAge;

    // Watering rhythm
    private float waterEmitTimer;
    private float wateringDistance = 0.10f;
    private boolean lastPourDip;
    private float restEmoteTimer;
    private float admireEmoteTimer;
    private long rng;

    OrchardDoro() {
        this(System.nanoTime() ^ 0x9E3779B97F4A7C15L);
    }

    OrchardDoro(long seed) {
        this.rng = seed == 0L ? 0x5DEECE66DL : seed;
        for (int i = 0; i < WATER_POOL_SIZE; i++) waterDrops[i] = new WaterDrop();
        for (int i = 0; i < EMOTE_POOL_SIZE; i++) emotes[i] = new EmoteParticle();
        for (int i = 0; i < DUST_POOL_SIZE; i++) dustPuffs[i] = new DustPuff();
        this.blinkTimer = 2.6f + nextFloat() * 1.8f;
    }

    private float nextFloat() {
        rng = rng * 6364136223846793005L + 1442695040888963407L;
        return ((rng >>> 40) & 0xFFFFFF) / (float) (1 << 24);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    int wateringTreeIndex() {
        return action == Action.WATERING && !(frontFacing() && dropHeight > 0f) ? targetTreeIndex : -1;
    }

    boolean isBlinking() {
        return blinkProgress > 0.45f;
    }

    boolean isPourDip() {
        return action == Action.WATERING && (frontFacing() ? pourAmount() > 0.55f : Math.sin(stateTimer * 3.4f) > 0.05f);
    }

    private float pourAmount() {
        // Two pours with a short pause to let the last drops land before moving on.
        float settle = gardener == Gardener.FISH || gardener == Gardener.XIAOSI ? 0.48f : 0.25f;
        float t = Math.min(1f, stateTimer / (stateDuration - settle));
        return 0.5f - 0.5f * (float) Math.cos(4 * Math.PI * t);
    }

    private float happyPhase() {
        if (!frontFacing()) return stateTimer * HAPPY_HOP_RATE;
        // Anticipation, a high leap, a shorter rebound and a grounded finish.
        float t = stateTimer / stateDuration;
        return clamp((t - 0.07f) / 0.40f, 0f, 1f) + clamp((t - 0.54f) / 0.30f, 0f, 1f);
    }

    boolean anticipatingJump() {
        return frontFacing() && action == Action.HAPPY && happyPhase() == 0f;
    }

    /**
     * 4-phase natural trot gait index:
     * 0 = walk_1 (stride A), 1 = idle (contact A), 2 = walk_2 (stride B), 3 = idle (contact B).
     */
    int walkFrameIndex() {
        float stride = frontFacing() ? FRONT_STRIDE : 0.30f;
        if (gaitPhase < stride) return 0;
        if (gaitPhase < 0.50f) return 1;
        if (gaitPhase < 0.50f + stride) return 2;
        return 3;
    }

    void impulseSquash(float vel) {
        squashVel = clamp(squashVel + vel, -8.5f, 8.5f);
    }

    float depthScale() {
        float t = clamp((yRatio - MIN_Y) / (MAX_Y - MIN_Y), 0f, 1f);
        return 0.86f + t * (1.04f - 0.86f);
    }

    float drawSize(float viewH) {
        return viewH * 0.40f * depthScale();
    }

    void setSceneSize(float width, float height) {
        // The spout and stream reach about half a sprite. Sprites scale with height, paths with width.
        if (width > 0f) wateringDistance = clamp((gardener == Gardener.FISH ? 0.22f : 0.20f) * height / width, 0.04f, 0.18f);
    }

    /**
     * Smooth horizontal flip factor for Canvas.scale(x, 1).
     * Sprites are authored facing LEFT (+1), so facing right maps to -1.
     * Magnitude is clamped >= 0.08 so the matrix never degenerates to zero.
     */
    float renderFlipX() {
        float raw = -facingScale;
        // Front-facing characters need less foreshortening.
        if (frontFacing()) return Math.copySign(0.82f + 0.18f * raw * raw, raw);
        if (Math.abs(raw) < 0.08f) {
            return raw < 0f ? -0.08f : 0.08f;
        }
        return raw;
    }

    float turnBounce() {
        float absF = Math.abs(facingScale);
        if (frontFacing()) return (1f - absF * absF) * 0.025f;
        if (absF >= 0.92f) return 0f;
        return (1f - absF / 0.92f) * 0.055f;
    }

    float hopOffsetUnits() {
        float base = switch (action) {
            case WALKING -> {
                if (frontFacing()) {
                    float p = Math.min(1f, (gaitPhase % 0.5f) / FRONT_STRIDE);
                    yield 4f * p * (1f - p) * 0.035f * (currentSpeed / WALK_SPEED);
                }
                if (gaitPhase < 0.35f) {
                    float p = gaitPhase / 0.35f;
                    yield 4f * p * (1f - p) * 0.050f;
                }
                if (gaitPhase >= 0.50f && gaitPhase < 0.85f) {
                    float p = (gaitPhase - 0.50f) / 0.35f;
                    yield 4f * p * (1f - p) * 0.050f;
                }
                yield 0f;
            }
            case HAPPY -> {
                float phase = happyPhase();
                float p = phase % 1f;
                float height = frontFacing() ? (phase < 1f ? 0.18f : 0.095f) : 0.16f;
                yield 4f * p * (1f - p) * height;
            }
            case CARRIED -> liftAmount * 0.16f;
            default -> 0f;
        };
        return base + Math.max(0f, dropHeight) + turnBounce();
    }

    float renderTiltDeg() {
        if (frontFacing()) {
            if (dropHeight > 0f) return dragSwingAngle * (dropHeight / 0.16f);
            switch (action) {
                case WALKING: return (float) Math.sin(gaitPhase * Math.PI * 2) * 2.2f * (currentSpeed / WALK_SPEED);
                case WATERING: return -8f * pourAmount();
                case HAPPY: return (float) Math.sin(happyPhase() * Math.PI) * 6f;
            }
        }
        return switch (action) {
            case WALKING -> (float) Math.sin(gaitPhase * Math.PI * 2.0) * 3.4f;
            case WATERING -> -2.8f - (isPourDip() ? 4.2f : 0f) + (float) Math.sin(stateTimer * 3.4f) * 2.2f;
            case CARRIED -> clamp(dragSwingAngle, -18f, 18f) + (float) Math.sin(animTime * 9.5f) * 2.6f;
            case HAPPY -> (float) Math.sin(stateTimer * HAPPY_HOP_RATE * Math.PI * 2.0) * 4.2f;
            default -> 0f;
        };
    }

    float scaleX() {
        if (frontFacing() && action == Action.WALKING) return 1f;
        return clamp(1f + squashPos * 0.38f, 0.84f, 1.18f);
    }

    float scaleY() {
        if (frontFacing() && action == Action.WALKING) return 1f;
        return clamp(1f - squashPos * 0.35f, 0.84f, 1.18f);
    }

    void update(float dt, List<TreeSpot> trees, boolean reducedMotion) {
        xRatio = clamp(xRatio, MIN_X, MAX_X);
        yRatio = clamp(yRatio, MIN_Y, MAX_Y);
        if (reducedMotion) {
            facingScale = facingRight ? 1f : -1f;
            tapRippleActive = false;
            return;
        }

        float safeDt = clamp(dt, 0f, 0.05f);
        if (safeDt <= 0f) return;

        animTime += safeDt;
        if (!frontFacing() || dropHeight <= 0f) stateTimer += safeDt;

        // Smooth 3D-card horizontal turning
        float targetFacing = facingRight ? 1f : -1f;
        if (facingScale < targetFacing) {
            facingScale = Math.min(targetFacing, facingScale + TURN_SPEED * safeDt);
        } else if (facingScale > targetFacing) {
            facingScale = Math.max(targetFacing, facingScale - TURN_SPEED * safeDt);
        }

        // Damped harmonic squash-and-stretch spring (sub-stepped for frame-rate stability)
        int subSteps = safeDt > 0.02f ? 2 : 1;
        float subDt = safeDt / subSteps;
        for (int s = 0; s < subSteps; s++) {
            float springAcc = -SPRING_K * squashPos - SPRING_DAMP * squashVel;
            squashVel += springAcc * subDt;
            squashPos = clamp(squashPos + squashVel * subDt, -0.55f, 0.55f);
        }
        if (Math.abs(squashPos) < 0.001f && Math.abs(squashVel) < 0.005f) {
            squashPos = 0f;
            squashVel = 0f;
        }

        // Carried lift smoothing
        float liftTarget = action == Action.CARRIED ? 1f : 0f;
        liftAmount += (liftTarget - liftAmount) * Math.min(1f, safeDt * 12f);

        // Gravity drop-landing after release
        if (dropHeight > 0f && action != Action.CARRIED) {
            dropVel += DROP_GRAVITY * safeDt;
            dropHeight -= dropVel * safeDt;
            if (dropHeight <= 0f) {
                dropHeight = 0f;
                dropVel = 0f;
                impulseSquash(frontFacing() ? 2.8f : 4.2f);
                if (frontFacing() && action == Action.HAPPY) burstEmotes(3);
                spawnDustPuff(xRatio - 0.032f, yRatio + 0.006f);
                spawnDustPuff(xRatio + 0.032f, yRatio + 0.006f);
            }
        }

        // Drag pendulum spring physics
        float swingAcc = -95f * dragSwingAngle - 7.5f * dragSwingVel;
        dragSwingVel += swingAcc * safeDt;
        dragSwingAngle = clamp(dragSwingAngle + dragSwingVel * safeDt, -20f, 20f);
        if (action != Action.CARRIED && Math.abs(dragSwingAngle) < 0.05f && Math.abs(dragSwingVel) < 0.1f) {
            dragSwingAngle = 0f;
            dragSwingVel = 0f;
        }

        // Eye blink cycle
        blinkTimer -= safeDt;
        if (blinkTimer <= 0f) {
            float intoBlink = -blinkTimer;
            if (intoBlink >= BLINK_DURATION) {
                blinkProgress = 0f;
                blinkTimer = 2.6f + nextFloat() * 2.2f;
            } else {
                float p = intoBlink / BLINK_DURATION;
                blinkProgress = (float) Math.sin(p * Math.PI);
            }
        } else {
            blinkProgress = 0f;
        }

        // Tap-target ripple marker
        if (tapRippleActive) {
            tapRippleAge += safeDt;
            if (tapRippleAge >= TAP_RIPPLE_MAX_AGE) {
                tapRippleActive = false;
            }
        }

        // Advance active particle pools
        advanceWaterDrops(safeDt);
        advanceEmotes(safeDt);
        advanceDustPuffs(safeDt);

        List<TreeSpot> safeTrees = trees == null ? List.of() : trees;

        switch (action) {
            case IDLE -> {
                currentSpeed = 0f;
                // Gentle mid-idle curious glance around
                if (!idleGlanced && stateDuration > 1.8f && stateTimer > stateDuration * 0.52f) {
                    idleGlanced = true;
                    if (nextFloat() < 0.55f) facingRight = !facingRight;
                }
                if (stateTimer >= stateDuration) {
                    chooseNextBehavior(safeTrees);
                }
            }
            case WALKING -> updateWalking(safeDt, safeTrees);
            case WATERING -> {
                currentSpeed = 0f;
                updateWatering(safeDt, safeTrees);
            }
            case HAPPY -> {
                currentSpeed = 0f;
                int hopCount = (int) happyPhase();
                if (hopCount > lastHappyHopCount) {
                    lastHappyHopCount = hopCount;
                    impulseSquash(frontFacing() ? (hopCount == 1 ? 2.7f : 1.6f) : 3.6f);
                    spawnDustPuff(xRatio - 0.025f, yRatio + 0.005f);
                    spawnDustPuff(xRatio + 0.025f, yRatio + 0.005f);
                }
                if (stateTimer >= stateDuration) {
                    enterIdle(1.2f + nextFloat() * 1.0f);
                }
            }
            case ADMIRE -> {
                currentSpeed = 0f;
                if (targetTreeIndex >= 0 && targetTreeIndex < safeTrees.size()) {
                    facingRight = safeTrees.get(targetTreeIndex).xRatio() > xRatio;
                }
                admireEmoteTimer += safeDt;
                if (admireEmoteTimer >= ADMIRE_EMOTE_INTERVAL) {
                    admireEmoteTimer = 0f;
                    spawnEmote(1,
                            (facingRight ? 0.16f : -0.16f) + (nextFloat() - 0.5f) * 0.14f,
                            -0.90f,
                            (nextFloat() - 0.5f) * 0.09f,
                            -0.36f - nextFloat() * 0.10f,
                            0.85f + nextFloat() * 0.25f,
                            1.15f);
                }
                if (stateTimer >= stateDuration) {
                    if (nextFloat() < 0.55f) startHappy(1.1f);
                    else enterIdle(1.2f + nextFloat() * 1.0f);
                }
            }
            case RESTING -> {
                currentSpeed = 0f;
                restEmoteTimer += safeDt;
                if (restEmoteTimer >= REST_EMOTE_INTERVAL) {
                    restEmoteTimer = 0f;
                    spawnEmote(nextFloat() < 0.72f ? 2 : 1,
                            0.08f + (nextFloat() - 0.5f) * 0.14f,
                            -0.84f,
                            0.06f + nextFloat() * 0.05f,
                            -0.28f - nextFloat() * 0.08f,
                            0.88f + nextFloat() * 0.25f,
                            1.5f);
                }
                if (stateTimer >= stateDuration) {
                    impulseSquash(-2.4f);
                    enterIdle(nightMode ? (1.0f + nextFloat() * 0.8f) : (1.4f + nextFloat() * 1.0f));
                }
            }
            case CARRIED -> {
                currentSpeed = 0f;
                // Pendulum swing handled above
            }
        }
    }

    private void startResting(float duration) {
        stopPour();
        action = Action.RESTING;
        stateTimer = 0f;
        stateDuration = duration;
        restEmoteTimer = 0.35f;
        targetTreeIndex = -1;
        arriveWater = false;
        arriveHappy = false;
        arriveAdmire = false;
        restOnArrival = false;
        currentSpeed = 0f;
        impulseSquash(0.75f);
    }

    void settleForNight() {
        if (action == Action.IDLE) {
            startResting(12.0f + nextFloat() * 8.0f);
        }
    }

    private void chooseNextBehavior(List<TreeSpot> trees) {
        if (nightMode) {
            float roll = nextFloat();
            if (roll < 0.68f) {
                startResting(12.0f + nextFloat() * 8.0f);
            } else {
                float tx = xRatio;
                float ty = yRatio;
                for (int attempt = 0; attempt < 6; attempt++) {
                    float candX = MIN_X + nextFloat() * (MAX_X - MIN_X);
                    float candY = MIN_Y + nextFloat() * (MAX_Y - MIN_Y);
                    double d = Math.hypot(candX - xRatio, candY - yRatio);
                    tx = candX;
                    ty = candY;
                    if (d >= 0.12 && d <= 0.36) break;
                }
                targetXRatio = tx;
                targetYRatio = ty;
                targetTreeIndex = -1;
                arriveWater = false;
                arriveHappy = false;
                arriveAdmire = false;
                restOnArrival = nextFloat() < 0.50f;
                enterWalking();
            }
            return;
        }
        float roll = nextFloat();
        if (roll < 0.20f) {
            if (trees.isEmpty()) {
                planStandBesideSpot(-2, EMPTY_SPOT_X, EMPTY_SPOT_Y, true, false, false);
            } else {
                int idx = Math.min(trees.size() - 1, (int) (nextFloat() * trees.size()));
                TreeSpot spot = trees.get(idx);
                boolean admire = spot.ripe() && nextFloat() < 0.65f;
                planStandBesideSpot(idx, spot.xRatio(), spot.groundYRatio(), !admire, false, admire);
            }
            enterWalking();
        } else if (roll < 0.55f) {
            float tx = xRatio;
            float ty = yRatio;
            for (int attempt = 0; attempt < 6; attempt++) {
                float candX = MIN_X + nextFloat() * (MAX_X - MIN_X);
                float candY = MIN_Y + nextFloat() * (MAX_Y - MIN_Y);
                float dx = candX - xRatio;
                float dy = candY - yRatio;
                tx = candX;
                ty = candY;
                if (Math.hypot(dx, dy) >= 0.15f) break;
            }
            targetXRatio = tx;
            targetYRatio = ty;
            targetTreeIndex = -1;
            arriveWater = false;
            arriveHappy = false;
            arriveAdmire = false;
            enterWalking();
        } else if (roll < 0.80f && !trees.isEmpty()) {
            int idx = Math.min(trees.size() - 1, (int) (nextFloat() * trees.size()));
            TreeSpot spot = trees.get(idx);
            planStandBesideSpot(idx, spot.xRatio(), spot.groundYRatio(), false, false, true);
            enterWalking();
        } else {
            startResting(3.4f + nextFloat() * 1.4f);
        }
    }

    private void planStandBesideSpot(int treeIdx, float spotX, float spotY,
                                     boolean water, boolean happy, boolean admire) {
        float side = xRatio <= spotX ? -1f : 1f;
        float distance = frontFacing() && water ? wateringDistance : 0.14f;
        float standX = clamp(spotX + side * distance, MIN_X, MAX_X);
        if (Math.abs(standX - spotX) < Math.min(0.08f, distance * 0.8f)) {
            standX = clamp(spotX - side * distance, MIN_X, MAX_X);
        }
        float standY = clamp(spotY + (frontFacing() && water ? 0.005f : 0.015f), MIN_Y, MAX_Y);
        targetXRatio = standX;
        targetYRatio = standY;
        targetTreeIndex = treeIdx;
        arriveWater = water;
        arriveHappy = happy;
        arriveAdmire = admire;
    }

    private void enterIdle(float duration) {
        action = Action.IDLE;
        stateTimer = 0f;
        stateDuration = duration;
        targetTreeIndex = -1;
        arriveWater = false;
        arriveHappy = false;
        arriveAdmire = false;
        idleGlanced = false;
    }

    private void enterWalking() {
        stopPour();
        if (frontFacing() && action != Action.WALKING) gaitPhase = 0f;
        action = Action.WALKING;
        stateTimer = 0f;
        stateDuration = 12f;
        lastGaitContact = -1;
        impulseSquash(-0.45f);
    }

    private void updateWalking(float dt, List<TreeSpot> trees) {
        float dx = targetXRatio - xRatio;
        float dy = targetYRatio - yRatio;
        float dist = (float) Math.hypot(dx, dy);
        if (dist < (frontFacing() ? 0.003f : 0.012f)) {
            xRatio = clamp(targetXRatio, MIN_X, MAX_X);
            yRatio = clamp(targetYRatio, MIN_Y, MAX_Y);
            currentSpeed = 0f;
            if (restOnArrival) {
                restOnArrival = false;
                nap();
            } else if (arriveWater) {
                faceTargetSpot(trees);
                startWatering(3.4f + nextFloat() * 1.2f);
            } else if (arriveAdmire) {
                faceTargetSpot(trees);
                startAdmire(2.2f + nextFloat() * 0.8f);
            } else if (arriveHappy) {
                if (targetTreeIndex != -1) faceTargetSpot(trees);
                startHappy(1.5f + nextFloat() * 0.4f);
            } else {
                impulseSquash(0.42f);
                enterIdle(nightMode ? (1.2f + nextFloat() * 1.0f) : (1.6f + nextFloat() * 1.2f));
            }
            return;
        }
        if (Math.abs(dx) > 0.004f) facingRight = dx >= 0f;

        // Smooth acceleration at departure and deceleration approaching destination
        float desiredSpeed = dist < 0.08f
                ? WALK_MIN_SPEED + (WALK_SPEED - WALK_MIN_SPEED) * (dist / 0.08f)
                : WALK_SPEED;
        float accelRate = desiredSpeed > currentSpeed ? 0.55f : 0.70f;
        currentSpeed += clamp(desiredSpeed - currentSpeed, -accelRate * dt, accelRate * dt);
        currentSpeed = Math.max(WALK_MIN_SPEED * 0.7f, currentSpeed);

        float step = currentSpeed * dt;
        if (step >= dist) {
            xRatio = clamp(targetXRatio, MIN_X, MAX_X);
            yRatio = clamp(targetYRatio, MIN_Y, MAX_Y);
        } else {
            float ratio = step / dist;
            float ny = yRatio + dy * ratio * 0.85f;
            xRatio = clamp(xRatio + dx * ratio, MIN_X, MAX_X);
            yRatio = clamp(ny, MIN_Y, MAX_Y);
        }

        // Advance 4-phase gait proportionally to speed
        float cadence = frontFacing() ? 1.65f : 2.15f;
        gaitPhase = (gaitPhase + (currentSpeed / WALK_SPEED) * cadence * dt) % 1f;
        int frame = walkFrameIndex();
        int contact = frame == 1 || frame == 3 ? frame : 0;
        if (contact != 0 && contact != lastGaitContact) {
            lastGaitContact = contact;
            if (!frontFacing()) impulseSquash(1.1f);
            spawnDustPuff(xRatio + (facingRight ? -0.028f : 0.028f), yRatio + 0.004f);
        } else if (contact == 0) {
            lastGaitContact = 0;
        }
    }

    private void faceTargetSpot(List<TreeSpot> trees) {
        if (targetTreeIndex == -2) {
            facingRight = EMPTY_SPOT_X > xRatio;
        } else if (targetTreeIndex >= 0 && targetTreeIndex < trees.size()) {
            facingRight = trees.get(targetTreeIndex).xRatio() > xRatio;
        }
    }

    private void startWatering(float duration) {
        action = Action.WATERING;
        stateTimer = 0f;
        stateDuration = duration;
        waterEmitTimer = 0.08f;
        lastPourDip = false;
        arriveWater = false;
        arriveHappy = false;
        arriveAdmire = false;
        impulseSquash(0.55f);
    }

    private void startAdmire(float duration) {
        action = Action.ADMIRE;
        stateTimer = 0f;
        stateDuration = duration;
        admireEmoteTimer = 0.3f;
        arriveWater = false;
        arriveHappy = false;
        arriveAdmire = false;
        impulseSquash(-0.5f);
    }

    private void startHappy(float duration) {
        restOnArrival = false;
        stopPour();
        action = Action.HAPPY;
        stateTimer = 0f;
        stateDuration = duration;
        lastHappyHopCount = 0;
        arriveWater = false;
        arriveHappy = false;
        arriveAdmire = false;
        if (!frontFacing() || dropHeight <= 0f) {
            impulseSquash(frontFacing() ? 2.2f : -3.0f);
            burstEmotes(3);
        }
    }

    private void stopPour() {
        // Drops use local coordinates, so don't carry them away on an interruption.
        if (frontFacing() && action == Action.WATERING) {
            for (WaterDrop drop : waterDrops) drop.active = false;
        }
    }

    private void updateWatering(float dt, List<TreeSpot> trees) {
        if (targetTreeIndex >= 0 && targetTreeIndex < trees.size()) {
            facingRight = trees.get(targetTreeIndex).xRatio() > xRatio;
        } else if (targetTreeIndex == -2) {
            facingRight = EMPTY_SPOT_X > xRatio;
        }

        boolean dip = isPourDip();
        if (dip && !lastPourDip) {
            // Rhythmic 2-drop burst when leaning into a pour
            spawnWaterDrop(true);
            spawnWaterDrop(true);
            impulseSquash(0.28f);
        }
        lastPourDip = dip;

        waterEmitTimer = frontFacing() && !dip ? 0f : waterEmitTimer + dt;
        float interval = frontFacing() ? 0.09f : (dip ? 0.11f : 0.22f);
        if (waterEmitTimer >= interval) {
            waterEmitTimer = 0f;
            spawnWaterDrop(dip);
        }

        if (stateTimer >= stateDuration) {
            spawnEmote(nextFloat() < 0.6f ? 0 : 1,
                    (nextFloat() - 0.5f) * 0.24f,
                    -0.96f,
                    (nextFloat() - 0.5f) * 0.14f,
                    -0.42f - nextFloat() * 0.12f,
                    0.95f,
                    1.1f);
            if (nextFloat() < 0.55f) {
                startHappy(1.05f);
            } else {
                enterIdle(1.5f + nextFloat() * 1.1f);
            }
        }
    }

    private void spawnWaterDrop(boolean dipping) {
        for (int i = 0; i < WATER_POOL_SIZE; i++) {
            WaterDrop d = waterDrops[i];
            if (d.active) continue;
            d.active = true;
            d.splashed = false;
            if (frontFacing()) {
                // Tipped spout relative to the feet in each character’s source frame.
                // Drops share the sprite's scale and mirror, but not its rotation.
                float x = switch (gardener) {
                    case FISH -> -58.7f / 320f;
                    case XIAOSI -> -80.4f / 320f;
                    default -> -90f / 320f;
                };
                float y = (switch (gardener) {
                    case FISH -> -76.9f / 320f;
                    case XIAOSI -> -68.0f / 320f;
                    default -> -43f / 320f;
                }) - BODY_PIVOT_Y;
                double angle = Math.toRadians(renderTiltDeg());
                float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
                d.lx = x * cos - y * sin;
                d.ly = BODY_PIVOT_Y + x * sin + y * cos;
            } else {
                float tiltOffsetX = dipping ? -0.022f : 0f;
                float tiltOffsetY = dipping ? 0.024f : 0f;
                d.lx = -0.259f + tiltOffsetX + (nextFloat() - 0.5f) * 0.024f;
                d.ly = -0.247f + tiltOffsetY + (nextFloat() - 0.5f) * 0.024f;
            }
            d.vx = (dipping ? -0.40f : -0.30f) - nextFloat() * 0.22f;
            d.vy = -0.14f + nextFloat() * 0.15f;
            d.age = 0f;
            d.maxAge = 0.78f;
            d.splashAge = 0f;
            d.size = (dipping ? 0.024f : 0.019f) + nextFloat() * 0.009f;
            return;
        }
    }

    private void advanceWaterDrops(float dt) {
        for (int i = 0; i < WATER_POOL_SIZE; i++) {
            WaterDrop d = waterDrops[i];
            if (!d.active) continue;
            d.age += dt;
            if (!d.splashed) {
                d.vy += 2.35f * dt;
                d.lx += d.vx * dt;
                d.ly += d.vy * dt;
                if (d.ly >= 0.02f) {
                    d.ly = 0.02f;
                    d.splashed = true;
                    d.splashAge = 0f;
                    if (nextFloat() < 0.22f) {
                        spawnEmote(1,
                                facingRight ? -d.lx : d.lx,
                                -0.10f,
                                (nextFloat() - 0.5f) * 0.10f,
                                -0.30f - nextFloat() * 0.10f,
                                0.58f,
                                0.65f);
                    }
                } else if (d.age >= d.maxAge) {
                    d.active = false;
                }
            } else {
                d.splashAge += dt;
                if (d.splashAge >= 0.26f) {
                    d.active = false;
                }
            }
        }
    }

    private void burstEmotes(int count) {
        for (int i = 0; i < count; i++) {
            int kind = i % 2 == 0 ? 0 : 1;
            float lx = (i - (count - 1) * 0.5f) * 0.26f + (nextFloat() - 0.5f) * 0.08f;
            float ly = -0.92f - nextFloat() * 0.12f;
            float vx = (lx * 0.4f) + (nextFloat() - 0.5f) * 0.08f;
            float vy = -0.46f - nextFloat() * 0.16f;
            spawnEmote(kind, lx, ly, vx, vy, 0.85f + nextFloat() * 0.30f, 1.05f + nextFloat() * 0.30f);
        }
    }

    private void spawnEmote(int kind, float lx, float ly, float vx, float vy,
                            float scale, float maxAge) {
        for (int i = 0; i < EMOTE_POOL_SIZE; i++) {
            EmoteParticle e = emotes[i];
            if (e.active) continue;
            e.active = true;
            e.kind = kind;
            e.lx = lx;
            e.ly = ly;
            e.vx = vx;
            e.vy = vy;
            e.age = 0f;
            e.maxAge = maxAge;
            e.scale = scale;
            return;
        }
    }

    private void advanceEmotes(float dt) {
        for (int i = 0; i < EMOTE_POOL_SIZE; i++) {
            EmoteParticle e = emotes[i];
            if (!e.active) continue;
            e.age += dt;
            if (e.age >= e.maxAge) {
                e.active = false;
                continue;
            }
            e.lx += e.vx * dt;
            e.ly += e.vy * dt;
        }
    }

    private void spawnDustPuff(float xr, float yr) {
        for (int i = 0; i < DUST_POOL_SIZE; i++) {
            DustPuff p = dustPuffs[i];
            if (p.active) continue;
            p.active = true;
            p.xRatio = clamp(xr, 0.02f, 0.98f);
            p.yRatio = clamp(yr, 0.65f, 0.98f);
            p.vxRatio = (facingRight ? -0.022f : 0.022f) + (nextFloat() - 0.5f) * 0.012f;
            p.vyRatio = -0.018f - nextFloat() * 0.012f;
            p.age = 0f;
            p.maxAge = 0.52f;
            p.sizeRatio = 0.015f + nextFloat() * 0.008f;
            return;
        }
    }

    private void advanceDustPuffs(float dt) {
        for (int i = 0; i < DUST_POOL_SIZE; i++) {
            DustPuff p = dustPuffs[i];
            if (!p.active) continue;
            p.age += dt;
            if (p.age >= p.maxAge) {
                p.active = false;
                continue;
            }
            p.xRatio += p.vxRatio * dt;
            p.yRatio += p.vyRatio * dt;
        }
    }

    boolean hitTest(float px, float py, float viewW, float viewH) {
        if (viewW <= 0f || viewH <= 0f) return false;
        float s = drawSize(viewH);
        float cx = xRatio * viewW;
        float cy = yRatio * viewH - s * 0.45f;
        float r = Math.max(s * 0.56f, 36f);
        float dx = px - cx;
        float dy = py - cy;
        return dx * dx + dy * dy <= r * r;
    }

    private boolean restOnArrival;

    void welcomeBack(List<TreeSpot> trees) {
        if (action == Action.CARRIED) return;
        stopPour();
        if (trees.isEmpty()) {
            nap();
            return;
        }
        TreeSpot spot = trees.get(0);
        planStandBesideSpot(0, spot.xRatio(), spot.groundYRatio(), false, false, false);
        restOnArrival = true;
        enterWalking();
    }

    private void nap() {
        action = Action.RESTING;
        stateTimer = 0f;
        stateDuration = nightMode ? (12.0f + nextFloat() * 8.0f) : 5.5f;
        restEmoteTimer = 0.8f;
        currentSpeed = 0f;
    }

    void greetAt(float x, float y) {
        stopPour();
        targetXRatio = clamp(x, MIN_X, MAX_X);
        targetYRatio = clamp(y, MIN_Y, MAX_Y);
        targetTreeIndex = -1;
        arriveWater = arriveAdmire = restOnArrival = false;
        arriveHappy = true;
        enterWalking();
    }

    void celebrateStreak() {
        if (action == Action.CARRIED) return;
        startHappy(2.8f);
        burstEmotes(5);
    }

    void triggerHappy() {
        startHappy(1.6f);
    }

    void startDrag() {
        restOnArrival = false;
        stopPour();
        action = Action.CARRIED;
        targetTreeIndex = -1;
        arriveWater = false;
        arriveHappy = false;
        arriveAdmire = false;
        dropHeight = 0f;
        dropVel = 0f;
        stateTimer = 0f;
        stateDuration = 60f;
        impulseSquash(-1.0f);
    }

    void dragTo(float px, float py, float viewW, float viewH) {
        if (viewW <= 0f || viewH <= 0f) return;
        float newX = clamp(px / viewW, MIN_X, MAX_X);
        float newY = clamp(py / viewH, MIN_Y, MAX_Y);
        float dx = newX - xRatio;
        if (Math.abs(dx) > 0.003f) facingRight = dx >= 0f;
        dragSwingVel = clamp(dragSwingVel - dx * 210f, -140f, 140f);
        xRatio = newX;
        yRatio = newY;
    }

    void endDrag(List<TreeSpot> trees) {
        endDrag(trees, false);
    }

    void endDrag(List<TreeSpot> trees, boolean reducedMotion) {
        // Release from current lift height so gravity carries Doro down with a landing bounce
        dropHeight = reducedMotion ? 0f : Math.max(0.06f, liftAmount * 0.16f);
        dropVel = 0f;
        List<TreeSpot> safeTrees = trees == null ? List.of() : trees;
        if (safeTrees.isEmpty()) {
            float dist = (float) Math.hypot(xRatio - EMPTY_SPOT_X, yRatio - EMPTY_SPOT_Y);
            if (dist <= 0.18f) {
                targetTreeIndex = -2;
                facingRight = EMPTY_SPOT_X > xRatio;
                startWatering(3.6f);
                return;
            }
        } else {
            int nearest = -1;
            float bestDist = 0.18f;
            for (int i = 0; i < safeTrees.size(); i++) {
                TreeSpot sp = safeTrees.get(i);
                float d = (float) Math.hypot(xRatio - sp.xRatio(), yRatio - sp.groundYRatio());
                if (d <= bestDist) {
                    bestDist = d;
                    nearest = i;
                }
            }
            if (nearest >= 0) {
                targetTreeIndex = nearest;
                facingRight = safeTrees.get(nearest).xRatio() > xRatio;
                startWatering(3.6f);
                return;
            }
        }
        startHappy(1.25f);
    }

    void commandGoTo(float px, float py, float viewW, float viewH,
                     List<TreeSpot> trees, boolean reducedMotion) {
        if (viewW <= 0f || viewH <= 0f) return;
        restOnArrival = false;
        float tx = clamp(px / viewW, MIN_X, MAX_X);
        float ty = clamp(py / viewH, MIN_Y, MAX_Y);
        float rawX = px / viewW;
        float rawY = py / viewH;
        List<TreeSpot> safeTrees = trees == null ? List.of() : trees;

        int hitTree = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < safeTrees.size(); i++) {
            TreeSpot sp = safeTrees.get(i);
            float dx = Math.abs(rawX - sp.xRatio());
            float dyAbove = sp.groundYRatio() - rawY;
            if (dx <= 0.13f && dyAbove >= -0.04f && dyAbove <= 0.38f && dx < bestDist) {
                bestDist = dx;
                hitTree = i;
            }
        }

        if (hitTree >= 0) {
            TreeSpot sp = safeTrees.get(hitTree);
            planStandBesideSpot(hitTree, sp.xRatio(), sp.groundYRatio(), true, false, false);
        } else if (safeTrees.isEmpty()
                && Math.abs(rawX - EMPTY_SPOT_X) <= 0.16f
                && Math.abs(rawY - EMPTY_SPOT_Y) <= 0.12f) {
            planStandBesideSpot(-2, EMPTY_SPOT_X, EMPTY_SPOT_Y, true, false, false);
        } else {
            targetXRatio = tx;
            targetYRatio = ty;
            targetTreeIndex = -1;
            arriveWater = false;
            arriveHappy = true;
            arriveAdmire = false;
        }

        if (reducedMotion) {
            xRatio = clamp(targetXRatio, MIN_X, MAX_X);
            yRatio = clamp(targetYRatio, MIN_Y, MAX_Y);
            facingScale = facingRight ? 1f : -1f;
            tapRippleActive = false;
            if (restOnArrival) {
                restOnArrival = false;
                nap();
            } else if (arriveWater) {
                faceTargetSpot(safeTrees);
                startWatering(3.6f);
            } else {
                enterIdle(1.6f);
            }
            return;
        }

        tapRippleActive = true;
        tapRippleX = targetXRatio;
        tapRippleY = targetYRatio;
        tapRippleAge = 0f;
        enterWalking();
    }
}
