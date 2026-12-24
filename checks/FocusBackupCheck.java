package com.focusgarden.app;

import org.json.JSONObject;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;

import static com.focusgarden.app.FocusState.MINUTE;

final class FocusBackupCheck {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final long RESET = Instant.parse("2026-11-27T04:00:00+08:00").toEpochMilli();

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("songshi-backup-check");
        try {
            checkRoundTrip(dir);
            checkPausedStopwatchRoundTrip(dir);
            checkRuleLockRoundTrip(dir);
            checkInvalidArchive(dir);
        } finally {
            try (var paths = Files.walk(dir)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        System.out.println("PASS: backup round trip, balances, 04:00, reward deduplication, custom images, inactive locks and RuleLock restore protection");
    }

    private static void checkRoundTrip(Path dir) throws Exception {
        var state = new FocusState();
        state.applyFreshInstallDefaults(RESET - 2 * MINUTE, ZONE);
        state.vaultMs = 12 * MINUTE;
        equal(true, state.signIn(RESET - MINUTE, ZONE));
        var fix = new AreaCheckIn.Fix(30, 120, 8, 30000, false);
        var point = state.areaCheckIn.savePoint(null, "图书馆", 100, fix, 30000);
        equal(AreaCheckIn.Result.FIRST_REWARD, state.checkInArea(point, fix, 30000, RESET - 2, ZONE));
        equal(15 * MINUTE, state.claimAreaCheckIn(RESET - 1, ZONE));
        String previousDate = FocusState.date(RESET - 1, ZONE);
        state.disciplinedDays.add(previousDate);
        state.setOrchardGardener(FocusState.GARDENER_XIAOSI);
        state.gardenerCompanion = false;
        var beforeReset = FocusStore.encode(state);
        beforeReset.remove("gardenerCompanion");
        beforeReset.getJSONObject("days").getJSONObject(previousDate).remove("indulgentEligibleEarnedMs");
        equal(true, state.signIn(RESET, ZONE));
        equal(AreaCheckIn.Result.FIRST_REWARD, state.checkInArea(point, fix, 30000, RESET, ZONE));
        var pendingArea = FocusStore.encode(state);
        equal(15 * MINUTE, state.claimAreaCheckIn(RESET + 1, ZONE));
        var plan = new EarlyWakeChallenge.Plan(LocalDate.of(2026, 11, 27), ZONE, 240,
                EarlyWakeChallenge.DEFAULT_MARGIN, EarlyWakeChallenge.Task.WALK, "");
        plan.checkedInAt = RESET;
        plan.completedAt = RESET + 1;
        plan.steps = 40;
        plan.stepBoot = 88;
        plan.stepCounter = 1234;
        plan.stepTimestamp = 9876;
        state.earlyWake.restore(plan);
        long wake = state.claimEarlyWake(RESET + 2, ZONE);
        equal(true, wake > 0);
        state.earlySleepDays.add("2026-11-26");

        state.phaseEnd = RESET + MINUTE;
        state.offlineStartMs = RESET + 1;
        state.offlineUnredeemedMs = 7 * MINUTE;
        state.soberStarted = RESET + 1;
        state.soberUntil = RESET + MINUTE;
        state.soberApps.put("test.example", "目的应用");
        state.bedtime = true;
        state.sleepTargetEndMs = RESET + MINUTE;
        equal(true, state.soberActive(RESET + 6));
        equal(true, state.isSleepLocked(RESET + 6, ZONE));
        equal(true, state.isDisciplineLocked(RESET + 6));
        String scene = "ba2047c0-9cd1-4716-8679-f169d32f9725";
        equal(true, state.putCustomBlockAppearance(
                new FocusState.BlockAppearance(scene, false, 55, 100, 30, "专注")));
        equal(true, state.setBlockAppearanceEnabled(scene, true));
        String backgroundId = "custom_0123456789abcdef0123456789abcdef";
        state.setFocusTimerBackgroundId(backgroundId);
        state.setPurposeTimerBackgroundId(backgroundId);
        state.setSleepLockBackgroundId(backgroundId);
        var photoPaths = List.of("restriction_image_" + scene + ".png", "restriction_image.png",
                "focus_timer_background.png", "keepalive_wallpaper.jpg",
                "focus_backgrounds/" + backgroundId + ".png", "purpose_backgrounds/" + backgroundId + ".png",
                "sleep_backgrounds/" + backgroundId + ".png");
        Path images = Files.createDirectory(dir.resolve("original"));
        int pixel = 0xff742c08;
        for (String path : photoPaths) {
            Path target = images.resolve(path);
            Files.createDirectories(target.getParent());
            var img = new BufferedImage(8, 10, BufferedImage.TYPE_INT_RGB);
            img.setRGB(0, 0, pixel++);
            ImageIO.write(img, path.endsWith(".jpg") ? "jpg" : "png", target.toFile());
        }
        Files.writeString(images.resolve("cached-text"), "not a backup asset");
        Path bundle = dir.resolve("test.songshi-backup");
        String currentDate = FocusState.date(RESET, ZONE);
        state.day(currentDate).indulgentEligibleEarnedMs = 25 * MINUTE;
        String json = new JSONObject().put("format", 1).put("capturedAt", RESET + 5)
                .put("state", FocusStore.encode(state)).toString();
        SongshiBackupArchive.write(bundle.toFile(), json, images.toFile());
        Path restoredImages = Files.createDirectory(dir.resolve("restored"));
        equal(json, SongshiBackupArchive.read(bundle.toFile(), restoredImages.toFile()));
        for (String photo : photoPaths) {
            equal(true, Arrays.equals(Files.readAllBytes(images.resolve(photo)), Files.readAllBytes(restoredImages.resolve(photo))));
        }
        equal(false, Files.exists(restoredImages.resolve("cached-text")));

        FocusState restored = FocusStore.decodeBackup(new JSONObject(json).getJSONObject("state"), restoredImages.toFile());
        equal(false, restored.gardenerCompanion);
        equal(FocusState.GARDENER_XIAOSI, restored.orchardGardener);
        FocusBackupRestore.prepare(restored, RESET + 6, ZONE);
        equal(state.creditMs, restored.creditMs);
        equal(25 * MINUTE, restored.day(currentDate).indulgentEligibleEarnedMs);
        equal(12 * MINUTE, restored.vaultMs);
        equal(7 * MINUTE, restored.offlineUnredeemedMs);
        equal(false, restored.signIn(RESET + 7, ZONE));
        equal(0L, restored.claimAreaCheckIn(RESET + 7, ZONE));
        equal(0L, restored.claimEarlyWake(RESET + 7, ZONE));
        equal(AreaCheckIn.Result.ALREADY_CHECKED_IN,
                restored.checkInArea(restored.areaCheckIn.point(point.id()), fix, 30000, RESET + 7, ZONE));
        var secondPoint = restored.areaCheckIn.savePoint(null, "自习室", 100, fix, 30000);
        equal(AreaCheckIn.Result.REWARDED,
                restored.checkInArea(secondPoint, fix, 30000, RESET + 8, ZONE));
        equal(15 * MINUTE, restored.claimAreaCheckIn(RESET + 9, ZONE));
        equal(true, FocusBackupRestore.rollsBackRewards(restored,
                FocusStore.decodeBackup(new JSONObject(json).getJSONObject("state"), restoredImages.toFile()),
                RESET + 5, 0));
        equal(false, restored.isDisciplineLocked(RESET + 7));
        equal(false, restored.soberActive(RESET + 7));
        equal(false, restored.isSleepLocked(RESET + 7, ZONE));
        equal(false, restored.bedtime);
        equal(-1, restored.earlyWake.on(plan.day).stepBoot);
        equal(backgroundId, restored.focusTimerBackgroundId);
        equal(backgroundId, restored.purposeTimerBackgroundId);
        equal(backgroundId, restored.sleepLockBackgroundId);
        equal(true, restored.enabledBlockAppearances.contains(scene));

        // Backup metadata missing timerRotation must still parse safely and preserve legacy state.
        JSONObject withoutRotation = new JSONObject(json);
        withoutRotation.remove("timerRotation");
        equal(true, withoutRotation.optJSONObject("timerRotation") == null);
        FocusState noRotRestored = FocusStore.decodeBackup(withoutRotation.getJSONObject("state"), restoredImages.toFile());
        equal(backgroundId, noRotRestored.focusTimerBackgroundId);
        equal(backgroundId, noRotRestored.purposeTimerBackgroundId);
        equal(backgroundId, noRotRestored.sleepLockBackgroundId);

        var older = FocusStore.decodeBackup(beforeReset, images.toFile());
        equal(true, older.gardenerCompanion);
        equal(FocusState.INDULGENT_DAILY_GOAL_MS, older.day(previousDate).indulgentEligibleEarnedMs);
        equal(state.disciplinedProgress, older.disciplinedProgress);
        var fresh = new FocusState();
        fresh.applyFreshInstallDefaults(RESET + 6, ZONE);
        equal(false, FocusBackupRestore.rollsBackRewards(fresh, older, RESET - 1, 0));
        FocusBackupRestore.prepare(older, RESET + 6, ZONE);
        equal(0L, older.creditMs);
        equal(12 * MINUTE, older.vaultMs);
        equal(0L, older.claimAreaCheckIn(RESET + 7, ZONE));
        equal(true, older.signIn(RESET + 8, ZONE));
        equal(false, older.signIn(RESET + 9, ZONE));
        equal(true, FocusBackupRestore.rollsBackRewards(restored, older, RESET - 1, 0));
        equal(false, FocusBackupRestore.rollsBackRewards(restored, restored, RESET + 5, RESET + 5));
        equal(true, FocusBackupRestore.rollsBackRewards(restored, restored, RESET + 5, RESET + 6));
        var spentAfterBackup = FocusStore.decodeBackup(new JSONObject(json).getJSONObject("state"), restoredImages.toFile());
        spentAfterBackup.day(FocusState.date(RESET, ZONE)).spentMs += MINUTE;
        equal(true, FocusBackupRestore.rollsBackRewards(spentAfterBackup, restored, RESET + 5, 0));
        var pending = FocusStore.decodeBackup(pendingArea, images.toFile());
        equal(true, FocusBackupRestore.rollsBackRewards(restored, pending, RESET, 0));
        FocusBackupRestore.prepare(pending, RESET + 6, ZONE);
        equal(15 * MINUTE, pending.claimAreaCheckIn(RESET + 7, ZONE));
        equal(0L, pending.claimAreaCheckIn(RESET + 8, ZONE));
    }

    private static void checkPausedStopwatchRoundTrip(Path dir) throws Exception {
        var state = new FocusState();
        long noon = RESET + 8 * 60 * MINUTE;
        state.applyFreshInstallDefaults(noon, ZONE);
        state.startOffline(noon);
        state.pauseOffline(noon + 15 * MINUTE, ZONE);
        var legacy = FocusStore.encode(state);
        legacy.remove("offlineSessionPaused");
        equal(true, FocusStore.decodeBackup(legacy, dir.toFile()).offlinePaused());

        equal(7 * MINUTE, state.claimOffline(noon + 15 * MINUTE, ZONE));
        var restored = FocusStore.decodeBackup(FocusStore.encode(state), dir.toFile());
        equal(true, restored.offlinePaused());
        FocusBackupRestore.prepare(restored, noon + 16 * MINUTE, ZONE);
        equal(false, restored.offlineActive());
    }

    private static void checkRuleLockRoundTrip(Path dir) throws Exception {
        var state = new FocusState();
        state.applyFreshInstallDefaults(RESET, ZONE);
        var locked = List.of(RuleLock.Item.EARLY_SLEEP, RuleLock.Item.SETTINGS_GUARD);
        equal(true, state.activateRuleLock(locked, 3, RESET, ZONE));
        equal(true, state.strengthenRuleLock(List.of(RuleLock.Item.DAILY_CAPS, RuleLock.Item.USAGE_ACCESS),
                4, RESET + MINUTE, ZONE));
        var json = new JSONObject(FocusStore.encode(state).toString());
        var lock = json.getJSONObject("ruleLock");
        lock.getJSONArray("items").put("UNKNOWN_FUTURE_RULE");
        state.sleepTargetEndMs = RESET + 23 * 60 * MINUTE;
        json.put("sleepTargetEndMs", state.sleepTargetEndMs);
        FocusState restored = FocusStore.decodeBackup(json, dir.toFile());
        equal(state.ruleLock.items(), restored.ruleLock.items());
        equal(RESET, restored.ruleLock.startedAtMs);
        equal(RESET + 7 * RuleLock.DAY_MS, restored.ruleLock.untilMs);
        equal(7, restored.ruleLock.totalDays);
        equal(true, restored.guardSettingsDuringFocus);
        equal(false, restored.canOpenGuardSettings(RuleLock.Item.USAGE_ACCESS, true, RESET + MINUTE));
        equal(true, restored.canOpenGuardSettings(RuleLock.Item.USAGE_ACCESS, false, RESET + MINUTE));
        FocusBackupRestore.prepare(restored, RESET + MINUTE, ZONE);
        equal(true, restored.bedtime);
        equal(state.sleepTargetEndMs, restored.sleepTargetEndMs);

        json.remove("ruleLock");
        var older = FocusStore.decodeBackup(json, dir.toFile());
        equal(false, older.isRuleLockActive(RESET));
        equal(0L, older.ruleLock.untilMs);
        equal(false, FocusBackupRestore.canRestore(state, older, RESET, 0, RESET));
        equal(false, FocusBackupRestore.canRestore(state, restored, RESET, 0, RESET + MINUTE));
        equal(true, FocusBackupRestore.canRestore(state, older, RESET, 0, state.ruleLock.untilMs));

        long expire = restored.ruleLock.untilMs;
        FocusBackupRestore.prepare(restored, expire, ZONE);
        equal(false, restored.isRuleLockActive(expire));
        equal(0L, restored.ruleLock.untilMs);
        equal(false, restored.bedtime);
        equal(0L, restored.sleepTargetEndMs);

        // Abstinence tree species, stageStartedMs & harvestedTrees round-trip
        var treeState = new FocusState();
        treeState.applyFreshInstallDefaults(RESET, ZONE);
        long tStart = RESET - 24L * 60L * MINUTE;
        treeState.addAbstinenceTracked("tr1", "戒短视频", tStart, 24, 15, "专注", 0.0, 1, null, tStart, "lemon");
        equal(15L * MINUTE, treeState.claimAbstinence("tr1", RESET, ZONE));
        equal(72, treeState.advanceAbstinenceStage("tr1", "apple", RESET + MINUTE, ZONE));
        FocusState treeRestored = FocusStore.decodeBackup(FocusStore.encode(treeState), dir.toFile());
        FocusState.Abstinence trRestored = treeRestored.abstinences.get("tr1");
        equal("apple", trRestored.resolvedTreeSpecies());
        equal(RESET + MINUTE, trRestored.stageStartedMs);
        equal(1, treeRestored.totalHarvestedTrees());
        equal(1, treeRestored.harvestedTrees.getOrDefault("lemon", 0));
    }

    private static void checkInvalidArchive(Path dir) throws Exception {
        Path invalid = dir.resolve("invalid.songshi-backup");
        try (var zip = new ZipOutputStream(Files.newOutputStream(invalid))) {
            zip.putNextEntry(new ZipEntry("images/../../outside.png"));
            zip.write(1);
        }
        rejects(invalid, Files.createDirectory(dir.resolve("quarantine")));
        equal(false, Files.exists(dir.resolve("outside.png")));
        byte[] proper = Files.readAllBytes(dir.resolve("test.songshi-backup"));
        Files.write(invalid, Arrays.copyOf(proper, proper.length - 12));
        rejects(invalid, dir.resolve("quarantine"));
    }

    private static void rejects(Path zip, Path directory) throws Exception {
        try {
            SongshiBackupArchive.read(zip.toFile(), directory.toFile());
            throw new AssertionError("Accepted invalid backup");
        } catch (IOException expected) { }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
