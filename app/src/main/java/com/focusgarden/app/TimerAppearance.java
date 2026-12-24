package com.focusgarden.app;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;

/**
 * Legacy compatibility shim for old timer wallpaper fields and backup archives.
 * Focus, Purpose, and Early Sleep lock screens now use {@link OrchardLockBackdropView};
 * timer wallpapers are no longer selected, imported, rotated, or rendered.
 */
final class TimerAppearance {
    enum Mode {
        FOCUS("focus_timer_background.png"),
        PURPOSE("purpose_timer_background.png"),
        SLEEP("sleep_lock_background.png");

        final String fileName;

        Mode(String fileName) {
            this.fileName = fileName;
        }

        private String settingsName(Context context, File images) {
            return "timer_background_" + name() + (images.equals(context.getFilesDir()) ? "" : "_" + images.getName());
        }

        boolean hasCustom(File images) {
            return new File(images, fileName).isFile();
        }
    }

    private TimerAppearance() {}

    /** Emits disabled rotation metadata so older clients can still read new backups. */
    static JSONObject backupRotation(Context context, File images) throws JSONException {
        JSONObject rotations = new JSONObject();
        for (Mode mode : Mode.values()) {
            rotations.put(mode.name(), new JSONObject()
                    .put("enabled", false)
                    .put("order", ""));
        }
        return rotations;
    }

    /** Safely accepts missing or partial legacy timerRotation metadata during restore. */
    static void stageRotation(Context context, File images, JSONObject rotations) throws IOException, JSONException {
        if (rotations == null) return;
        for (Mode mode : Mode.values()) {
            JSONObject config = rotations.optJSONObject(mode.name());
            if (config == null) continue;
            boolean enabled = config.optBoolean("enabled", false);
            String order = config.optString("order", "");
            if (!context.getSharedPreferences(mode.settingsName(context, images), Context.MODE_PRIVATE)
                    .edit().putBoolean("enabled", enabled).putString("order", order).commit()) {
                throw new IOException("Cannot store timer background options");
            }
        }
    }

    static void discardRotation(Context context, File images) {
        for (Mode mode : Mode.values()) context.deleteSharedPreferences(mode.settingsName(context, images));
    }
}
