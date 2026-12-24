package com.focusgarden.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.zip.CRC32;

/** The legacy full JSON stays readable. Counters live in a different XML file so
 * SharedPreferences doesn't rewrite the full history for every tick. */
final class LocalSnapshots {
    private final SharedPreferences base, counters;
    private final SharedPreferences[] copies;
    private static final long ROTATION = 30 * FocusState.MINUTE;

    LocalSnapshots(Context context, SharedPreferences base) {
        this.base = base;
        counters = context.getSharedPreferences("focus_counters", Context.MODE_PRIVATE);
        copies = new SharedPreferences[3];
        for (int i = 0; i < copies.length; i++) {
            copies[i] = context.getSharedPreferences("focus_copy_" + i, Context.MODE_PRIVATE);
        }
    }

    record Entry(String json, String id, long time, String images, long restored) {
        SharedPreferences.Editor write(SharedPreferences.Editor edit) {
            return edit.putString("state", json).putString("revision", id)
                    .putLong("crc", checksum(json)).putLong("state_saved_at", time)
                    .putString("image_generation", images).putLong("last_restored_capture", restored);
        }

        JSONObject parse() throws JSONException {
            if (json == null) throw new JSONException("Missing state");
            JSONObject root = new JSONObject(json);
            // Pre-onboarding builds can lack firstSeenMs, and older builds lack vaultMs.
            if (!root.has("credit") && root.optLong("firstSeenMs") <= 0)
                throw new JSONException("Unrecognized state");
            if (root.has("credit") && root.getLong("credit") < 0
                    || root.has("vaultMs") && root.getLong("vaultMs") < 0)
                throw new JSONException("Invalid balance");
            // Both maps exist even in the v1.2 format. Reject truncated JSON
            // that happens to contain a balance but has lost the user's history.
            root.getJSONObject("days");
            root.getJSONObject("rules");
            if (!id.isEmpty()) {
                root.getLong("credit");
                root.getLong("vaultMs");
            }
            return root;
        }
    }

    private static long checksum(String json) {
        CRC32 crc = new CRC32();
        crc.update(json.getBytes(StandardCharsets.UTF_8));
        return crc.getValue();
    }

    static Entry read(SharedPreferences prefs) throws JSONException {
        Map<String, ?> values = prefs.getAll();
        String json = (String) values.get("state");
        String id = values.get("revision") instanceof String s ? s : "";
        if (json == null || ((!id.isEmpty() || values.containsKey("crc"))
                && !Long.valueOf(checksum(json)).equals(values.get("crc"))))
            throw new JSONException("Missing or damaged state");
        return new Entry(json, id, values.get("state_saved_at") instanceof Long t ? t : 0,
                values.get("image_generation") instanceof String dir ? dir : "",
                values.get("last_restored_capture") instanceof Long capture ? capture : 0);
    }

    boolean fresh(Context context) {
        if (base.contains("state") || base.contains("revision") || base.contains("state_saved_at")
                || counters.contains("revision")) return false;
        for (var copy : copies) if (copy.contains("state")) return false;
        // An unreadable legacy XML file can appear as empty preferences on Android.
        var dir = new java.io.File(context.getDataDir(), "shared_prefs");
        return !new java.io.File(dir, "focus_garden.xml").exists()
                && !new java.io.File(dir, "focus_garden.xml.bak").exists();
    }

    private static long sequence(SharedPreferences prefs) {
        return prefs.getAll().get("sequence") instanceof Long n ? n : 0;
    }

    SharedPreferences[] newestFirst() {
        var sorted = copies.clone();
        java.util.Arrays.sort(sorted, java.util.Comparator.comparingLong(LocalSnapshots::sequence).reversed());
        return sorted;
    }

    // Keep a recent mirror and two older checkpoints. Pin the pre-upgrade copy
    // in its own slot before the first write in the new format.
    boolean mirror(Entry entry, boolean rotate) {
        var sorted = newestFirst();
        var latest = sorted[0];
        var metadata = latest.getAll();
        long start = metadata.get("started") instanceof Long t ? t : 0;
        boolean next = rotate || !latest.contains("state") || entry.time < start
                || entry.time - start >= ROTATION
                || !(metadata.get("revision") instanceof String id) || id.isEmpty();
        var target = next ? sorted[sorted.length - 1] : latest;
        var edit = entry.write(target.edit().clear()).putLong("started", next ? entry.time : start)
                .putLong("sequence", sequence(latest) + 1);
        if (entry.id.isEmpty()) return edit.commit(); // Migration must preserve the legacy file first.
        edit.apply();
        return true;
    }

    Entry create(String json, long now) {
        return new Entry(json, UUID.randomUUID().toString(), now,
                base.getString("image_generation", ""), base.getLong("last_restored_capture", 0));
    }

    void saveCounters(String json, long now) {
        counters.edit().putString("revision", base.getString("revision", ""))
                .putString("patch", json).putLong("crc", checksum(json)).putLong("time", now).apply();
    }

    // Absolute values, never deltas. A full save or restore invalidates older patches.
    long merge(Entry entry, JSONObject root) throws JSONException {
        Map<String, ?> data = counters.getAll();
        if (entry.id.isEmpty() || !entry.id.equals(data.get("revision"))) return entry.time;
        String raw = (String) data.get("patch");
        if (raw == null || !Long.valueOf(checksum(raw)).equals(data.get("crc")))
            throw new JSONException("Damaged counters");
        JSONObject patch = new JSONObject(raw);
        String date = patch.getString("lastResetDate");
        if (!date.equals(root.getString("lastResetDate"))) throw new JSONException("Wrong counter date");
        JSONObject days = root.getJSONObject("days");
        if (patch.has("day")) days.put(date, patch.getJSONObject("day"));
        patch.remove("day");
        if (patch.optBoolean("disciplinedToday")) {
            var dates = root.getJSONArray("disciplinedDays");
            boolean found = false;
            for (int i = 0; i < dates.length(); i++) found |= date.equals(dates.getString(i));
            if (!found) dates.put(date);
            patch.remove("disciplinedToday");
        }
        if (patch.has("wakePlan")) {
            JSONObject plan = patch.getJSONObject("wakePlan");
            var plans = root.getJSONArray("earlyWake");
            int index = 0;
            while (index < plans.length() && !plans.getJSONObject(index).getString("day")
                    .equals(plan.getString("day"))) index++;
            plans.put(index, plan);
            patch.remove("wakePlan");
        }
        for (var keys = patch.keys(); keys.hasNext();) {
            String key = keys.next();
            root.put(key, patch.get(key));
        }
        return (long) data.get("time");
    }
}
