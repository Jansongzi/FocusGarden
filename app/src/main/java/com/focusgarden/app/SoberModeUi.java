package com.focusgarden.app;

import android.app.Dialog;
import android.content.Intent;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import static com.focusgarden.app.GardenUi.*;

final class SoberModeUi {
    private SoberModeUi() {}

    static void showSetup(MainActivity activity, FocusState state, Runnable onChanged) {
        if (state.soberPausedMs > 0) {
            showPaused(activity, state, onChanged);
            return;
        }
        if (!canStart(activity, state)) return;

        LinearLayout body = column(activity);
        body.addView(text(activity, "可支配 " + duration(state.totalSpendableMs()), 15, INK, true));
        gap(body, 14);
        body.addView(text(activity, "目的应用", 13, INK_SUB, true));
        gap(body, 8);

        final Map<String, String> chosen = new LinkedHashMap<>();
        LinearLayout chosenPreview = row(activity);
        chosenPreview.setPadding(0, 0, 0, dp(activity, 8));
        chosenPreview.setVisibility(View.GONE);
        TextView appBtn = secondaryButton(activity, "选择目的应用（可多选）");

        Runnable refreshChosenUi = () -> {
            if (chosen.isEmpty()) {
                chosenPreview.setVisibility(View.GONE);
                appBtn.setText("选择目的应用（可多选）");
            } else {
                chosenPreview.removeAllViews();
                HorizontalScrollView scroller = new HorizontalScrollView(activity);
                scroller.setHorizontalScrollBarEnabled(false);
                LinearLayout icons = row(activity);
                for (String pkg : chosen.keySet()) {
                    icons.addView(appIcon(activity, pkg, 30, 8));
                    space(icons, 6);
                }
                scroller.addView(icons);
                chosenPreview.addView(scroller, new LinearLayout.LayoutParams(-1, -2));
                chosenPreview.setVisibility(View.VISIBLE);
                appBtn.setText("已选 " + chosen.size() + " 个应用 · 点击修改");
            }
        };

        appBtn.setOnClickListener(v -> {
            tapHaptic(v);
            pickApps(activity, "选择目的应用", false, chosen, pkg -> false, picked -> {
                chosen.clear();
                chosen.putAll(picked);
                refreshChosenUi.run();
                return true;
            });
        });
        body.addView(chosenPreview);
        body.addView(appBtn, -1, -2);
        gap(body, 14);

        body.addView(text(activity, "使用时长（分钟）", 13, INK_SUB, true));
        gap(body, 8);
        String defaultMin = "10";
        EditText minutes = styledInput(activity, "1–" + FocusState.MAX_SOBER_MINUTES, defaultMin, InputType.TYPE_CLASS_NUMBER);
        minutes.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        body.addView(minutes, -1, -2);
        gap(body, 14);
        TextView start = primaryButton(activity, "开启目的模式");
        body.addView(start, -1, -2);

        Dialog sheet = bottomSheet(activity, "开启目的模式", null, body, true,
                "目的模式",
                "期间可用所选应用，全局白名单不生效，仅按受限目标应用的实际使用扣费。开始后可在计时页暂停或结束。");
        start.setOnClickListener(v -> {
            if (chosen.isEmpty()) {
                message(activity, "请先选择至少一个目的应用");
                return;
            }
            int count;
            try {
                count = Integer.parseInt(minutes.getText().toString().trim());
            } catch (NumberFormatException e) {
                count = 0;
            }
            if (count < 1 || count > FocusState.MAX_SOBER_MINUTES) {
                minutes.setError("请输入 1 到 " + FocusState.MAX_SOBER_MINUTES + " 分钟");
                return;
            }
            if (!canStart(activity, state)) return;
            Map<String, String> launchableApps = new LinkedHashMap<>();
            for (var entry : chosen.entrySet()) {
                if (activity.getPackageManager().getLaunchIntentForPackage(entry.getKey()) != null) {
                    launchableApps.put(entry.getKey(), entry.getValue());
                }
            }
            if (launchableApps.isEmpty()) {
                message(activity, "所选应用当前无法打开");
                return;
            }
            if (!state.startSober(launchableApps, count, System.currentTimeMillis(), ZoneId.systemDefault())) {
                message(activity, "可支配时间不足");
                return;
            }
            haptic(v, state.hapticFeedback, HapticKind.CONFIRM);
            sheet.dismiss();
            onChanged.run();
        });
    }

    private static boolean canStart(MainActivity activity, FocusState state) {
        if (!state.canStartSober(System.currentTimeMillis(), ZoneId.systemDefault())) {
            message(activity, "请先结束自律计时或等待睡眠时段结束");
            return false;
        }
        if (!FocusService.isConnected()) {
            activity.accessibilityNotice();
            return false;
        }
        return true;
    }

    private static void showPaused(MainActivity activity, FocusState state, Runnable onChanged) {
        LinearLayout body = column(activity);
        if (!state.soberApps.isEmpty()) {
            HorizontalScrollView scroller = new HorizontalScrollView(activity);
            scroller.setHorizontalScrollBarEnabled(false);
            LinearLayout icons = row(activity);
            for (String pkg : state.soberApps.keySet()) {
                icons.addView(appIcon(activity, pkg, 32, 9));
                space(icons, 6);
            }
            scroller.addView(icons);
            body.addView(scroller);
            gap(body, 10);
        }
        body.addView(text(activity, state.soberSummaryLabel() + " · 剩余 " + clockText(state.soberPausedMs), 15, INK, true));
        gap(body, 16);
        TextView resume = primaryButton(activity, "继续目的模式");
        body.addView(resume, -1, -2);
        gap(body, 8);
        TextView finish = secondaryButton(activity, "结束目的模式");
        body.addView(finish, -1, -2);
        Dialog sheet = bottomSheet(activity, "目的模式已暂停", null, body, true,
                "目的模式",
                "继续后按受限目标应用的实际使用扣费。");
        resume.setOnClickListener(v -> {
            if (!canStart(activity, state)) return;
            if (!hasAnyLaunchablePurposeApp(activity, state)) {
                message(activity, "所选目的应用已不可用");
                return;
            }
            if (!state.resumeSober(System.currentTimeMillis(), ZoneId.systemDefault())) {
                message(activity, "可支配时间不足");
                return;
            }
            haptic(v, state.hapticFeedback, HapticKind.CONFIRM);
            sheet.dismiss();
            onChanged.run();
        });
        finish.setOnClickListener(v -> {
            haptic(v, state.hapticFeedback, HapticKind.NAV);
            state.stopSober(System.currentTimeMillis(), ZoneId.systemDefault());
            sheet.dismiss();
            onChanged.run();
        });
    }

    private static boolean hasAnyLaunchablePurposeApp(MainActivity activity, FocusState state) {
        if (!state.soberApps.isEmpty()) {
            for (String pkg : state.soberApps.keySet()) {
                if (activity.getPackageManager().getLaunchIntentForPackage(pkg) != null) return true;
            }
            return false;
        }
        return !state.soberPackage.isEmpty()
                && activity.getPackageManager().getLaunchIntentForPackage(state.soberPackage) != null;
    }

    static void showGlobalAllowlist(MainActivity activity, FocusState state, Runnable onChanged) {
        Map<String, String> existing = new LinkedHashMap<>();
        for (String pkg : state.globalAllowlist) {
            if (!state.isLimitedPackage(pkg)) existing.put(pkg, pkg);
        }
        pickApps(activity, "全局白名单", true, existing, state::isLimitedPackage, picked -> {
            if (!state.setGlobalAllowlist(picked.keySet(), System.currentTimeMillis())) {
                RuleLockUi.showLockedNotice(activity, state, RuleLock.Item.GLOBAL_ALLOWLIST);
                return false;
            }
            onChanged.run();
            return true;
        });
    }

    private static void pickApps(MainActivity activity, String title, boolean allowEmpty,
                                 Map<String, String> initialSelected,
                                 Predicate<String> disabled,
                                 Predicate<Map<String, String>> onPicked) {
        List<AppCatalog.Entry> apps = AppCatalog.launchable(activity);
        if (apps.isEmpty()) {
            message(activity, "未找到可用应用");
            return;
        }
        Map<String, String> selected = new LinkedHashMap<>();
        for (AppCatalog.Entry e : apps) {
            if (!disabled.test(e.pkg()) && initialSelected.containsKey(e.pkg())) {
                selected.put(e.pkg(), e.label());
            }
        }

        List<AppCatalog.Entry> filtered = new ArrayList<>(apps);
        LinearLayout body = column(activity);
        EditText search = styledInput(activity, "搜索应用名称", "", InputType.TYPE_CLASS_TEXT);
        body.addView(search, -1, -2);
        gap(body, 10);

        ListView list = new ListView(activity);
        list.setDivider(null);
        list.setDividerHeight(dp(activity, 8));
        list.setVerticalScrollBarEnabled(false);

        BaseAdapter adapter = new BaseAdapter() {
            @Override public boolean areAllItemsEnabled() { return false; }
            @Override public boolean isEnabled(int position) {
                return !disabled.test(getItem(position).pkg());
            }
            @Override public int getCount() { return filtered.size(); }
            @Override public AppCatalog.Entry getItem(int position) { return filtered.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override public View getView(int position, View view, ViewGroup parent) {
                AppCatalog.Entry entry = getItem(position);
                boolean isDisabled = disabled.test(entry.pkg());
                boolean checked = !isDisabled && selected.containsKey(entry.pkg());
                LinearLayout row = row(activity);
                row.setBackground(touchCard(activity, checked ? BLUE_SOFT : SURFACE_SUBTLE,
                        checked ? BLUE : BORDER, 14));
                row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
                row.addView(appIcon(activity, entry.pkg(), 38, 10));
                space(row, 12);
                if (isDisabled) {
                    LinearLayout info = column(activity);
                    info.addView(text(activity, entry.label(), 15, INK, true));
                    info.addView(text(activity, "当前：受限管控 · 不可加入白名单", 11, MUTED, false));
                    weight(row, info);
                } else {
                    TextView name = text(activity, entry.label(), 15, INK, true);
                    weight(row, name);
                }
                space(row, 10);
                if (checked) {
                    row.addView(iconBadge(activity, R.drawable.ic_check, BLUE, ON_ACCENT, 24, 14, 7));
                } else {
                    FrameLayout box = new FrameLayout(activity);
                    box.setBackground(cardBg(activity, CARD, BORDER, 7));
                    row.addView(box, dp(activity, 24), dp(activity, 24));
                }
                row.setAlpha(isDisabled ? 0.48f : 1f);
                return row;
            }
        };
        list.setAdapter(adapter);
        body.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView empty = text(activity, "未找到匹配的应用", 13, MUTED, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(activity, 24), 0, dp(activity, 24));
        body.addView(empty);
        list.setEmptyView(empty);
        gap(body, 12);

        TextView confirm = primaryButton(activity, "");
        Runnable refreshConfirm = () -> {
            if (!allowEmpty && selected.isEmpty()) {
                confirm.setText("请勾选至少一个应用");
                confirm.setBackground(shape(activity, BLUE_DISABLED_BG, 14));
                confirm.setTextColor(BLUE_DISABLED_TEXT);
            } else {
                confirm.setText("确认选择（" + selected.size() + " 个）");
                confirm.setBackground(touch(activity, BLUE, 14));
                confirm.setTextColor(ON_ACCENT);
            }
        };
        refreshConfirm.run();
        body.addView(confirm, -1, -2);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String searchTerm = s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                for (var app : apps) {
                    if (app.label().toLowerCase(Locale.ROOT).contains(searchTerm)) filtered.add(app);
                }
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        Dialog picker = bottomSheet(activity, title, null, body, false,
                allowEmpty ? "全局白名单说明" : null,
                allowEmpty ? "目的模式之外，所选非受限应用免于拦截；受限管控应用不可加入全局白名单。" : null);
        list.setOnItemClickListener((parent, row, position, id) -> {
            if (!adapter.isEnabled(position)) return;
            tapHaptic(row);
            AppCatalog.Entry entry = filtered.get(position);
            if (selected.containsKey(entry.pkg())) selected.remove(entry.pkg());
            else selected.put(entry.pkg(), entry.label());
            adapter.notifyDataSetChanged();
            refreshConfirm.run();
        });
        confirm.setOnClickListener(v -> {
            if (!allowEmpty && selected.isEmpty()) {
                haptic(v, true, HapticKind.REJECT);
                message(activity, "请先勾选至少一个目的应用");
                return;
            }
            tapHaptic(v);
            if (onPicked.test(new LinkedHashMap<>(selected))) picker.dismiss();
        });
    }

    private static Intent purposeIntent(MainActivity activity, String pkg) {
        Intent intent = activity.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) message(activity, "目的应用已不可用");
        else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return intent;
    }

    private static void launchPurposeApp(MainActivity activity, String pkg) {
        Intent launch = purposeIntent(activity, pkg);
        if (launch != null) {
            FocusService.prepareSoberLaunch(pkg);
            activity.startActivity(launch);
        }
    }

    private static void message(MainActivity activity, String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    static String clockText(long remaining) {
        long seconds = Math.max(0, (remaining + 999) / 1000);
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    static final class Timer extends Dialog {
        private final TimerScene scene;
        private final TextView clock;
        private final TextView modeTitle;
        private final LinearLayout lockBadge;
        private final LinearLayout appsHost;
        private final Map<String, String> apps;
        private int lastAppTitleColor;

        Timer(MainActivity activity, FocusState state, Runnable onPause, Runnable onEnd) {
            super(activity, R.style.Theme_FocusGarden_Timer);
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            setCancelable(false);
            scene = new TimerScene(activity, state, OrchardLockBackdropView.Mode.PURPOSE);

            LinearLayout header = row(activity);
            header.setGravity(Gravity.CENTER_VERTICAL);
            modeTitle = scene.trackPrimary(text(activity, "目的模式", 24, TimerScene.TITLE, true));
            weight(header, modeTitle);
            lockBadge = scene.lockStatus("锁机中");
            header.addView(lockBadge);
            scene.layout.addView(header);
            scene.attachHeaderAnchor(header);

            ScrollView scroll = new ScrollView(activity);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout body = column(activity);
            body.setGravity(Gravity.CENTER_HORIZONTAL);
            body.setPadding(0, dp(activity, 8), 0, dp(activity, 8));
            scroll.addView(body, -1, -2);
            scene.layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

            body.addView(new View(activity), new LinearLayout.LayoutParams(1, 0, 0.48f));
            body.addView(scene.trackSecondary(TimerScene.caption(activity, "剩余时间", 16)), -1, -2);
            clock = scene.trackPrimary(TimerScene.clock(activity, true));
            body.addView(clock, -1, dp(activity, 100));

            View sceneSpacer = scene.createSceneSpacer(160);
            body.addView(sceneSpacer, new LinearLayout.LayoutParams(-1, dp(activity, 160), 1f));
            scene.attachSceneAnchor(sceneSpacer, scroll);
            body.addView(new View(activity), new LinearLayout.LayoutParams(1, 0, .15f));

            apps = new LinkedHashMap<>(state.soberApps);
            if (apps.isEmpty() && !state.soberPackage.isEmpty()) {
                apps.put(state.soberPackage, state.soberApp.isEmpty()
                        ? AppCatalog.labelOf(activity, state.soberPackage) : state.soberApp);
            }
            appsHost = column(activity);
            body.addView(appsHost, -1, -2);

            gap(scene.layout, 8);
            LinearLayout control = row(activity);
            control.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            TimerScene.Action pause = scene.trackAction(new TimerScene.Action(activity, R.drawable.ic_pause, "暂停", false));
            pause.setOnClickListener(v -> {
                tapHaptic(v);
                onPause.run();
            });
            control.addView(pause, dp(activity, 108), -2);
            space(control, 28);
            TimerScene.Action end = scene.trackAction(new TimerScene.Action(activity, R.drawable.ic_stop, "结束", true));
            end.setOnClickListener(v -> {
                tapHaptic(v);
                onEnd.run();
            });
            control.addView(end, dp(activity, 108), -2);
            scene.layout.addView(control, -1, -2);

            Runnable renderApps = () -> {
                OrchardLockTime.Palette pal = scene.palette();
                if (lastAppTitleColor == pal.textPrimary && appsHost.getChildCount() > 0) return;
                lastAppTitleColor = pal.textPrimary;
                appsHost.removeAllViews();
                appsHost.addView(TimerScene.appShortcuts(activity, apps, "目标应用 · " + apps.size() + " 个",
                        "暂无可打开的目标应用", pal.textPrimary, pal.textSecondary,
                        pkg -> launchPurposeApp(activity, pkg)), -1, -2);
            };
            scene.setOnPaletteChanged(renderApps);
            renderApps.run();
            update(state.soberRemaining(System.currentTimeMillis()));
            scene.show(this);
        }

        void update(long remaining) {
            scene.refreshTime();
            scene.backdrop.setModeState(true, false, 0L);
            boolean connected = FocusService.isConnected();
            lockBadge.setVisibility(connected ? View.VISIBLE : View.GONE);
            MainActivity.setTextIfChanged(modeTitle, connected ? "目的模式" : "目的模式 · 守护未连接");
            MainActivity.setTextIfChanged(clock, clockText(remaining));
        }
    }
}
