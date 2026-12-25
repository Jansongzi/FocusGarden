package com.focusgarden.app;

import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;

/** Main-thread observations only. No wake locks, no inferred downtime across process death. */
final class GuardMonitor implements Runnable {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FocusStore store;
    private final Context context;
    private long savedAt;

    GuardMonitor(FocusStore store, Context context) {
        this.store = store;
        this.context = context;
        handler.post(this);
        try {
            context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false,
                    new android.database.ContentObserver(handler) {
                        @Override public void onChange(boolean selfChange) { GuardMonitor.this.run(); }
                    });
        } catch (SecurityException unavailable) {
            // Polling still works on devices that restrict observers.
        }
    }

    private GuardHistory.Status read() {
        if (FocusService.isConnected()) return GuardHistory.Status.CONNECTED;
        try {
            String enabled = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return GuardHistory.Status.UNKNOWN;
            ComponentName self = new ComponentName(context, FocusService.class);
            TextUtils.SimpleStringSplitter names = new TextUtils.SimpleStringSplitter(':');
            names.setString(enabled);
            for (String name : names)
                if (self.equals(ComponentName.unflattenFromString(name))) return GuardHistory.Status.DISCONNECTED;
            return KeepAliveManager.hasAccessibilityPermission(context)
                    ? GuardHistory.Status.UNKNOWN : GuardHistory.Status.OFF;
        } catch (RuntimeException unavailable) {
            return GuardHistory.Status.UNKNOWN;
        }
    }

    // Sample the last fraction of a timer without saving in the middle of a state transaction.
    void sampleForSettlement() {
        GuardHistory guard = store.state.guard;
        if (guard.strict && guard.status == GuardHistory.Status.OFF)
            guard.observe(System.currentTimeMillis(), SystemClock.elapsedRealtime(), read());
    }

    @Override public void run() {
        handler.removeCallbacks(this);
        long ticks = SystemClock.elapsedRealtime();
        GuardHistory guard = store.state.guard;
        boolean changed = guard.observe(System.currentTimeMillis(), ticks, read());
        if (changed || (guard.paused() && ticks - savedAt >= 300_000)) {
            store.save();
            savedAt = ticks;
        }
        handler.postDelayed(this, 15_000);
    }
}
