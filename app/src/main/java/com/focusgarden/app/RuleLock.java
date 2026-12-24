package com.focusgarden.app;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

final class RuleLock {
    static final int MIN_DAYS = 1;
    static final int MAX_DAYS = 90;
    static final int MAX_CUSTOM_SCHEMES = 20;
    static final int THINKING_SECONDS = 30;
    static final long DAY_MS = 24L * 60 * FocusState.MINUTE;

    enum Group {
        APPS("应用管控"), ECONOMY("时间与模式"), CHALLENGES("作息与挑战"), GUARD("防绕过守护");

        final String label;

        Group(String label) {
            this.label = label;
        }
    }

    enum Item {
        LIMITED_APPS(Group.APPS, "受限应用名单", "禁止移除受限应用或转为学习应用（仍可新增）", false),
        LEARNING_APPS(Group.APPS, "正向学习应用", "禁止新增学习应用，防止临时刷时长", false),
        GLOBAL_ALLOWLIST(Group.APPS, "全局白名单", "禁止向白名单新增免控应用", false),
        RATE_MODE(Group.ECONOMY, "常规获取模式", "禁止切换为更宽松的兑换倍率", false),
        SPECIAL_MODES(Group.ECONOMY, "放纵与躺平卡", "锁定期间不可激活放纵或躺平模式（可继续囤卡）", false),
        DAILY_CAPS(Group.ECONOMY, "每日获取上限", "禁止调高待办、戒断、步数上限或放宽息屏奖励", false),
        SCREEN_REST(Group.ECONOMY, "息屏奖励", "禁止重新开启、提高收益或放宽息屏上限", false),
        STEP_CONFIG(Group.ECONOMY, "步数兑换比例", "禁止降低步数门槛或提高单次奖励", false),
        VAULT_WITHDRAW(Group.ECONOMY, "时间储蓄罐提取", "只存不取，禁止将储蓄罐余额提取到可用时长", false),
        EARLY_SLEEP(Group.CHALLENGES, "早睡与夜间锁机", "禁止关闭睡眠锁定、改作息，以及夜间付费退出/延后", true),
        ABSTINENCE(Group.CHALLENGES, "戒断挑战配置", "禁止删除项目、缩减目标/提奖或解绑拦截应用", false),
        AREA_POINTS(Group.CHALLENGES, "区域打卡点", "禁止修改打卡点位置、扩大半径或删除点位", false),
        DEVICE_ADMIN(Group.GUARD, "防冲动卸载保护", "已开启防卸载时禁止在应用内关闭", true),
        SETTINGS_GUARD(Group.GUARD, "自律防关闭设置", "禁止关闭防设置开关，并禁用 30 秒临时放行", true),
        KEEP_ALIVE(Group.GUARD, "后台保活辅助", "已开启悬浮小球、常驻守护通知或隐藏最近任务时禁止关闭", false),
        ACCESSIBILITY(Group.GUARD, "无障碍服务", "服务运行时锁住松时内的无障碍设置入口", false),
        USAGE_ACCESS(Group.GUARD, "使用量统计权限", "授权后锁住松时内的使用量设置入口", false),
        OVERLAY_PERMISSION(Group.GUARD, "悬浮窗权限", "授权后锁住松时内的悬浮窗设置入口", false),
        NOTIFICATION_PERMISSION(Group.GUARD, "通知权限", "启用后锁住松时内的通知设置入口", false),
        BATTERY_EXEMPTION(Group.GUARD, "关闭省电优化", "取得省电豁免后锁住松时内的相关设置入口", false),
        KEEP_ALIVE_WALLPAPER(Group.GUARD, "保活壁纸", "启用后锁住松时内的壁纸更换入口", false);

        final Group group;
        final String label;
        final String subtitle;
        final boolean highRisk;

        Item(Group group, String label, String subtitle, boolean highRisk) {
            this.group = group;
            this.label = label;
            this.subtitle = subtitle;
            this.highRisk = highRisk;
        }

        static Item fromName(String name) {
            if (name == null) return null;
            try {
                return valueOf(name);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        boolean hasSystemRecovery() {
            return switch (this) {
                case ACCESSIBILITY, USAGE_ACCESS, OVERLAY_PERMISSION, NOTIFICATION_PERMISSION,
                        BATTERY_EXEMPTION, KEEP_ALIVE_WALLPAPER -> true;
                default -> false;
            };
        }
    }

    enum Preset {
        GENTLE("防手滑", "3 天 · 5 项", 3,
                Set.of(Item.LIMITED_APPS, Item.LEARNING_APPS, Item.GLOBAL_ALLOWLIST, Item.RATE_MODE, Item.DAILY_CAPS)),
        SPRINT("冲刺自律", "7 天 · 10 项", 7,
                Set.of(Item.LIMITED_APPS, Item.LEARNING_APPS, Item.GLOBAL_ALLOWLIST, Item.RATE_MODE,
                        Item.SPECIAL_MODES, Item.DAILY_CAPS, Item.STEP_CONFIG, Item.EARLY_SLEEP,
                        Item.ABSTINENCE, Item.DEVICE_ADMIN)),
        STRICT("全项严守", "14 天 · 全项", 14, EnumSet.allOf(Item.class));

        final String title;
        final String subtitle;
        final int defaultDays;
        final Set<Item> defaultItems;

        Preset(String title, String subtitle, int defaultDays, Set<Item> defaultItems) {
            this.title = title;
            this.subtitle = subtitle;
            this.defaultDays = defaultDays;
            this.defaultItems = Collections.unmodifiableSet(EnumSet.copyOf(defaultItems));
        }
    }

    record CustomScheme(String id, String name, int defaultDays, Map<Item, Integer> itemDays) {
        CustomScheme {
            id = id == null ? "" : id.trim();
            name = name == null ? "" : name.trim();
            if (name.length() > 24) name = name.substring(0, 24);
            defaultDays = clampDays(defaultDays);
            EnumMap<Item, Integer> clean = new EnumMap<>(Item.class);
            if (itemDays != null) {
                for (Map.Entry<Item, Integer> entry : itemDays.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) continue;
                    clean.put(entry.getKey(), clampDays(entry.getValue()));
                }
            }
            itemDays = Collections.unmodifiableMap(clean);
        }

        int minDays() {
            int min = MAX_DAYS;
            for (int d : itemDays.values()) min = Math.min(min, d);
            return itemDays.isEmpty() ? defaultDays : min;
        }

        int maxDays() {
            int max = MIN_DAYS;
            for (int d : itemDays.values()) max = Math.max(max, d);
            return itemDays.isEmpty() ? defaultDays : max;
        }

        String summary() {
            int min = minDays();
            int max = maxDays();
            String range = min == max ? (min + " 天") : (min + "–" + max + " 天");
            return itemDays.size() + " 项 · " + range;
        }
    }

    long startedAtMs;
    long untilMs;
    int totalDays;
    final EnumSet<Item> lockedItems = EnumSet.noneOf(Item.class);
    final EnumMap<Item, Long> itemStartedAtMs = new EnumMap<>(Item.class);
    final EnumMap<Item, Long> itemUntilMs = new EnumMap<>(Item.class);

    boolean isActive(long now) {
        for (long deadline : itemUntilMs.values()) {
            if (deadline > now) return true;
        }
        return false;
    }

    boolean isLocked(Item item, long now) {
        if (item == null) return false;
        Long deadline = itemUntilMs.get(item);
        return deadline != null && deadline > now;
    }

    long untilMs(Item item, long now) {
        return isLocked(item, now) ? itemUntilMs.get(item) : 0L;
    }

    long startedAtMs(Item item, long now) {
        if (!isLocked(item, now)) return 0L;
        Long start = itemStartedAtMs.get(item);
        return start != null && start > 0L ? start : startedAtMs;
    }

    long remainingMs(long now) {
        return isActive(now) ? Math.max(0L, untilMs - now) : 0L;
    }

    long remainingMs(Item item, long now) {
        return isLocked(item, now) ? Math.max(0L, itemUntilMs.get(item) - now) : 0L;
    }

    long nextExpiryMs(long now) {
        long earliest = 0L;
        for (long deadline : itemUntilMs.values()) {
            if (deadline > now && (earliest == 0L || deadline < earliest)) {
                earliest = deadline;
            }
        }
        return earliest;
    }

    boolean hasMixedDeadlines(long now) {
        long min = Long.MAX_VALUE;
        long max = 0L;
        for (long deadline : itemUntilMs.values()) {
            if (deadline > now) {
                if (deadline < min) min = deadline;
                if (deadline > max) max = deadline;
            }
        }
        return max > 0L && (max - min) > FocusState.MINUTE;
    }

    float progress(long now) {
        if (!isActive(now)) return 0f;
        if (untilMs <= startedAtMs) return 1f;
        return Math.max(0f, Math.min(1f, (float) (now - startedAtMs) / (untilMs - startedAtMs)));
    }

    Set<Item> items() {
        return Collections.unmodifiableSet(EnumSet.copyOf(lockedItems));
    }

    Set<Item> activeItems(long now) {
        EnumSet<Item> active = EnumSet.noneOf(Item.class);
        for (Map.Entry<Item, Long> entry : itemUntilMs.entrySet()) {
            if (entry.getValue() > now) active.add(entry.getKey());
        }
        return Collections.unmodifiableSet(active);
    }

    int lockedCount(long now) {
        int count = 0;
        for (long deadline : itemUntilMs.values()) {
            if (deadline > now) count++;
        }
        return count;
    }

    long stateFingerprint(long now) {
        if (!isActive(now)) return 0L;
        long hash = 17L;
        for (Item item : Item.values()) {
            Long deadline = itemUntilMs.get(item);
            if (deadline != null && deadline > now) {
                hash = hash * 31L + (item.ordinal() + 1);
                hash = hash * 31L + deadline;
            }
        }
        return hash == 0L ? 1L : hash;
    }

    int remainingExtendableDays() {
        return Math.max(0, MAX_DAYS - totalDays);
    }

    int remainingExtendableDays(Item item, long now) {
        if (!isLocked(item, now)) return MAX_DAYS;
        long start = startedAtMs(item, now);
        long cur = itemUntilMs.get(item);
        long maxUntil = start <= Long.MAX_VALUE - MAX_DAYS * DAY_MS
                ? start + MAX_DAYS * DAY_MS : Long.MAX_VALUE;
        return (int) Math.max(0L, Math.min(MAX_DAYS, (maxUntil - cur) / DAY_MS));
    }

    boolean activate(Collection<Item> items, int days, long now) {
        if (days < MIN_DAYS || days > MAX_DAYS) return false;
        EnumSet<Item> selected = validItems(items);
        if (selected.isEmpty()) return false;
        EnumMap<Item, Integer> map = new EnumMap<>(Item.class);
        for (Item item : selected) map.put(item, days);
        return activate(map, now);
    }

    boolean activate(Map<Item, Integer> itemDays, long now) {
        if (now <= 0L || isActive(now) || itemDays == null || itemDays.isEmpty()) return false;
        EnumMap<Item, Long> starts = new EnumMap<>(Item.class);
        EnumMap<Item, Long> deadlines = new EnumMap<>(Item.class);
        int maxDays = 0;
        long maxUntil = 0L;
        for (Map.Entry<Item, Integer> entry : itemDays.entrySet()) {
            Item item = entry.getKey();
            Integer daysObj = entry.getValue();
            if (item == null) continue;
            if (daysObj == null || daysObj < MIN_DAYS || daysObj > MAX_DAYS
                    || now > Long.MAX_VALUE - daysObj * DAY_MS) {
                return false;
            }
            int d = daysObj;
            long deadline = now + d * DAY_MS;
            starts.put(item, now);
            deadlines.put(item, deadline);
            if (d > maxDays) maxDays = d;
            if (deadline > maxUntil) maxUntil = deadline;
        }
        if (deadlines.isEmpty()) return false;
        restorePerItem(now, maxUntil, maxDays, starts, deadlines);
        return true;
    }

    boolean strengthen(Collection<Item> addItems, int extraDays, long now) {
        if (!isActive(now) || extraDays < 0 || extraDays > remainingExtendableDays()
                || untilMs > Long.MAX_VALUE - extraDays * DAY_MS) return false;
        EnumSet<Item> added = validItems(addItems);
        for (Item item : Item.values()) {
            if (isLocked(item, now)) added.remove(item);
        }
        if (extraDays == 0 && added.isEmpty()) return false;

        long deltaMs = extraDays * DAY_MS;
        long newGlobalUntil = untilMs + deltaMs;
        if (extraDays > 0) {
            for (Item item : Item.values()) {
                Long cur = itemUntilMs.get(item);
                if (cur != null && cur > now) {
                    if (cur > Long.MAX_VALUE - deltaMs) return false;
                    itemUntilMs.put(item, cur + deltaMs);
                }
            }
        }
        for (Item item : added) {
            itemStartedAtMs.put(item, now);
            itemUntilMs.put(item, newGlobalUntil);
        }
        totalDays += extraDays;
        untilMs = newGlobalUntil;
        lockedItems.clear();
        for (Map.Entry<Item, Long> entry : itemUntilMs.entrySet()) {
            if (entry.getValue() > now) lockedItems.add(entry.getKey());
        }
        return true;
    }

    boolean appendItems(Map<Item, Integer> itemDays, long now) {
        if (now <= 0L || !isActive(now) || itemDays == null || itemDays.isEmpty()) return false;
        pruneExpiredEntries(now);
        if (itemUntilMs.isEmpty()) {
            clearForDebug();
            return false;
        }
        EnumMap<Item, Integer> valid = new EnumMap<>(Item.class);
        for (Map.Entry<Item, Integer> entry : itemDays.entrySet()) {
            Item item = entry.getKey();
            Integer daysObj = entry.getValue();
            if (item == null) continue;
            if (daysObj == null || daysObj < MIN_DAYS || daysObj > MAX_DAYS
                    || now > Long.MAX_VALUE - daysObj * DAY_MS) {
                return false;
            }
            valid.put(item, daysObj);
        }
        if (valid.isEmpty()) return false;

        boolean changed = false;
        for (Map.Entry<Item, Integer> entry : valid.entrySet()) {
            Item item = entry.getKey();
            long candidateUntil = now + entry.getValue() * DAY_MS;
            if (!isLocked(item, now)) {
                itemStartedAtMs.put(item, now);
                itemUntilMs.put(item, candidateUntil);
                changed = true;
            } else {
                long curUntil = itemUntilMs.get(item);
                long itemStart = startedAtMs(item, now);
                long capUntil = itemStart <= Long.MAX_VALUE - MAX_DAYS * DAY_MS
                        ? itemStart + MAX_DAYS * DAY_MS : Long.MAX_VALUE;
                long target = Math.min(candidateUntil, capUntil);
                if (target > curUntil) {
                    itemUntilMs.put(item, target);
                    changed = true;
                }
            }
        }
        if (!changed) return false;
        recomputeSummaryFromMaps();
        return true;
    }

    boolean extendItems(Map<Item, Integer> extraDaysByItem, long now) {
        if (now <= 0L || !isActive(now) || extraDaysByItem == null || extraDaysByItem.isEmpty()) return false;
        EnumMap<Item, Long> additions = new EnumMap<>(Item.class);
        for (Map.Entry<Item, Integer> entry : extraDaysByItem.entrySet()) {
            Item item = entry.getKey();
            Integer extraObj = entry.getValue();
            if (item == null || extraObj == null || !isLocked(item, now)) return false;
            int extra = extraObj;
            if (extra < 1 || extra > remainingExtendableDays(item, now)) return false;
            long cur = itemUntilMs.get(item);
            if (cur > Long.MAX_VALUE - extra * DAY_MS) return false;
            additions.put(item, extra * DAY_MS);
        }
        if (additions.isEmpty()) return false;
        for (Map.Entry<Item, Long> entry : additions.entrySet()) {
            Item item = entry.getKey();
            itemUntilMs.put(item, itemUntilMs.get(item) + entry.getValue());
        }
        recomputeSummaryFromMaps();
        return true;
    }

    boolean expireIfNeeded(long now) {
        boolean removed = pruneExpiredEntries(now);
        if (!removed) {
            if (untilMs <= 0L || now < untilMs) return false;
            clearForDebug();
            return true;
        }
        if (itemUntilMs.isEmpty()) {
            clearForDebug();
        } else {
            recomputeSummaryFromMaps();
        }
        return true;
    }

    void clearForDebug() {
        restore(0L, 0L, 0, Set.of());
    }

    void restore(long startedAtMs, long untilMs, int totalDays, Collection<Item> items) {
        EnumSet<Item> restored = validItems(items);
        this.startedAtMs = startedAtMs;
        this.untilMs = untilMs;
        this.totalDays = totalDays;
        lockedItems.clear();
        itemStartedAtMs.clear();
        itemUntilMs.clear();
        lockedItems.addAll(restored);
        if (untilMs > 0L) {
            for (Item item : restored) {
                itemStartedAtMs.put(item, startedAtMs);
                itemUntilMs.put(item, untilMs);
            }
        }
    }

    void restorePerItem(long startedAtMs, long untilMs, int totalDays,
                        Map<Item, Long> starts, Map<Item, Long> deadlines) {
        this.startedAtMs = startedAtMs;
        this.untilMs = untilMs;
        this.totalDays = totalDays;
        lockedItems.clear();
        itemStartedAtMs.clear();
        itemUntilMs.clear();
        if (deadlines != null) {
            for (Map.Entry<Item, Long> entry : deadlines.entrySet()) {
                Item item = entry.getKey();
                Long deadline = entry.getValue();
                if (item == null || deadline == null || deadline <= 0L) continue;
                Long start = starts != null ? starts.get(item) : null;
                itemStartedAtMs.put(item, start != null && start > 0L ? start : startedAtMs);
                itemUntilMs.put(item, deadline);
                lockedItems.add(item);
            }
        }
        if (!itemUntilMs.isEmpty()) {
            recomputeSummaryFromMaps();
            if (totalDays > this.totalDays && totalDays <= MAX_DAYS) this.totalDays = totalDays;
        }
    }

    private boolean pruneExpiredEntries(long now) {
        boolean removed = false;
        var it = itemUntilMs.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (entry.getValue() <= now) {
                itemStartedAtMs.remove(entry.getKey());
                it.remove();
                removed = true;
            }
        }
        return removed;
    }

    private void recomputeSummaryFromMaps() {
        lockedItems.clear();
        long minStart = Long.MAX_VALUE;
        long maxUntil = 0L;
        for (Map.Entry<Item, Long> entry : itemUntilMs.entrySet()) {
            Item item = entry.getKey();
            long deadline = entry.getValue();
            if (deadline <= 0L) continue;
            lockedItems.add(item);
            long start = itemStartedAtMs.getOrDefault(item, startedAtMs);
            if (start > 0L && start < minStart) minStart = start;
            if (deadline > maxUntil) maxUntil = deadline;
        }
        if (lockedItems.isEmpty()) {
            startedAtMs = 0L;
            untilMs = 0L;
            totalDays = 0;
            return;
        }
        startedAtMs = minStart == Long.MAX_VALUE ? 0L : minStart;
        untilMs = maxUntil;
        int spanDays = startedAtMs > 0L && untilMs > startedAtMs
                ? (int) Math.ceil((untilMs - startedAtMs) / (double) DAY_MS)
                : MIN_DAYS;
        totalDays = Math.min(MAX_DAYS, Math.max(MIN_DAYS, spanDays));
    }

    static int clampDays(int days) {
        return Math.max(MIN_DAYS, Math.min(MAX_DAYS, days));
    }

    private static EnumSet<Item> validItems(Collection<Item> items) {
        EnumSet<Item> result = EnumSet.noneOf(Item.class);
        if (items != null) {
            for (Item item : items) {
                if (item != null) result.add(item);
            }
        }
        return result;
    }
}
