package com.focusgarden.app;

import java.util.ArrayList;
import java.util.List;

/** Only adjacent observations in this process can establish an interval. */
final class GuardHistory {
    enum Status { CONNECTED, DISCONNECTED, OFF, UNKNOWN }
    record Span(long start, long end, Status status, long excludedFrom) {}
    record Summary(long observed, long connected, long interrupted, int interruptions, long excluded) {}
    final List<Span> spans = new ArrayList<>();
    Runnable beforeSettlement = () -> {};
    boolean strict;
    private long last, elapsed, offSince;
    private boolean wasStrict;
    Status status = Status.UNKNOWN;

    boolean observe(long now, long monotonic, Status next) {
        long delta = now - last;
        long ticks = monotonic - elapsed;
        boolean continuous = last > 0 && delta >= 0 && ticks >= 0 && ticks <= 45_000
                && Math.abs(delta - ticks) <= 2_000;
        boolean changed = last > 0 && (next != status || wasStrict != strict);
        if (!continuous || next != Status.OFF || status != Status.OFF || strict != wasStrict)
            offSince = next == Status.OFF ? now : 0;
        if (continuous && delta > 0 && status == next && next != Status.UNKNOWN) {
            long exclude = strict && wasStrict && next == Status.OFF && now > offSince + 60_000
                    ? Math.max(last, offSince + 60_000) : 0;
            int i = spans.size() - 1;
            Span prev = i < 0 ? null : spans.get(i);
            if (prev != null && prev.end == last && prev.status == next
                    && (prev.excludedFrom == 0 || exclude != 0)) {
                if (prev.excludedFrom == 0 && exclude != 0) changed = true;
                spans.set(i, new Span(prev.start, now, next, prev.excludedFrom != 0 ? prev.excludedFrom : exclude));
            } else if (prev == null || last >= prev.end) {
                spans.add(new Span(last, now, next, exclude));
                changed |= next != Status.CONNECTED && continuous && prev == null;
            }
            while (!spans.isEmpty() && (spans.size() > 1024 || spans.get(0).end < now - 31L * 86400000))
                spans.remove(0);
        }
        last = now;
        elapsed = monotonic;
        status = next;
        wasStrict = strict;
        return changed;
    }

    boolean paused() {
        return strict && status == Status.OFF && offSince > 0 && last >= offSince + 60_000;
    }

    boolean interrupted(long start, long end) {
        for (int i = spans.size() - 1; i >= 0; i--) {
            Span s = spans.get(i);
            if (s.end <= start) break;
            if (s.excludedFrom > 0 && s.excludedFrom < end) return true;
        }
        return false;
    }

    Summary summary(long start, long end) {
        long ok = 0, down = 0, excluded = 0, lastDown = -1;
        int count = 0;
        for (Span s : spans) {
            long a = Math.max(start, s.start), b = Math.min(end, s.end);
            if (a >= b) continue;
            if (s.status == Status.CONNECTED) ok += b - a;
            else {
                if (lastDown != a) count++;
                down += b - a;
                lastDown = b;
                if (s.excludedFrom > 0) excluded += Math.max(0, b - Math.max(a, s.excludedFrom));
            }
        }
        return new Summary(ok + down, ok, down, count, excluded);
    }
}
