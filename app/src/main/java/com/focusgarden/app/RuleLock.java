package com.focusgarden.app;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

final class RuleLock {
    static final int MIN_DAYS = 1;
    static final int MAX_DAYS = 90;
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
        DAILY_CAPS(Group.ECONOMY, "每日获取上限", "禁止调高待办、戒断与步数每日上限", false),
        STEP_CONFIG(Group.ECONOMY, "步数兑换比例", "禁止降低步数门槛或提高单次奖励", false),
        VAULT_WITHDRAW(Group.ECONOMY, "时间储蓄罐提取", "只存不取，禁止将储蓄罐余额提取到可用时长", false),
        EARLY_SLEEP(Group.CHALLENGES, "早睡与夜间锁机", "禁止关闭睡眠锁定、改作息，以及夜间付费退出/延后", true),
        ABSTINENCE(Group.CHALLENGES, "戒断挑战配置", "禁止删除项目、缩减目标/提奖或解绑拦截应用", false),
        AREA_POINTS(Group.CHALLENGES, "区域打卡点", "禁止修改打卡点位置、扩大半径或删除点位", false),
        DEVICE_ADMIN(Group.GUARD, "防冲动卸载保护", "已开启防卸载时禁止在应用内关闭", true),
        SETTINGS_GUARD(Group.GUARD, "自律防关闭设置", "禁止关闭防设置开关，并禁用 30 秒临时放行", true),
        KEEP_ALIVE(Group.GUARD, "后台保活辅助", "已开启悬浮小球或隐藏最近任务时禁止关闭", false),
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

    long startedAtMs;
    long untilMs;
    int totalDays;
    final EnumSet<Item> lockedItems = EnumSet.noneOf(Item.class);

    boolean isActive(long now) {
        return untilMs > now && !lockedItems.isEmpty();
    }

    boolean isLocked(Item item, long now) {
        return item != null && isActive(now) && lockedItems.contains(item);
    }

    long remainingMs(long now) {
        return isActive(now) ? Math.max(0L, untilMs - now) : 0L;
    }

    float progress(long now) {
        if (!isActive(now)) return 0f;
        if (untilMs <= startedAtMs) return 1f;
        return Math.max(0f, Math.min(1f, (float) (now - startedAtMs) / (untilMs - startedAtMs)));
    }

    Set<Item> items() {
        return Collections.unmodifiableSet(EnumSet.copyOf(lockedItems));
    }

    int lockedCount(long now) {
        return isActive(now) ? lockedItems.size() : 0;
    }

    int remainingExtendableDays() {
        return Math.max(0, MAX_DAYS - totalDays);
    }

    boolean activate(Collection<Item> items, int days, long now) {
        if (now <= 0L || isActive(now) || days < MIN_DAYS || days > MAX_DAYS
                || now > Long.MAX_VALUE - days * DAY_MS) return false;
        EnumSet<Item> selected = validItems(items);
        if (selected.isEmpty()) return false;
        restore(now, now + days * DAY_MS, days, selected);
        return true;
    }

    boolean strengthen(Collection<Item> addItems, int extraDays, long now) {
        if (!isActive(now) || extraDays < 0 || extraDays > remainingExtendableDays()
                || untilMs > Long.MAX_VALUE - extraDays * DAY_MS) return false;
        EnumSet<Item> added = validItems(addItems);
        added.removeAll(lockedItems);
        if (extraDays == 0 && added.isEmpty()) return false;
        totalDays += extraDays;
        untilMs += extraDays * DAY_MS;
        lockedItems.addAll(added);
        return true;
    }

    boolean expireIfNeeded(long now) {
        if (untilMs <= 0L || now < untilMs) return false;
        clearForDebug();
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
        lockedItems.addAll(restored);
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
