package com.focusgarden.app;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.time.format.DateTimeFormatter;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static com.focusgarden.app.GardenUi.*;

final class DisciplineInsights {
    enum Period {
        DAY("日"), WEEK("周"), MONTH("月"), YEAR("年"), CUSTOM("自选");

        final String label;

        Period(String label) {
            this.label = label;
        }
    }

    record Range(LocalDate start, LocalDate end) {
        static Range of(Period period, LocalDate today, Range custom) {
            return switch (period) {
                case DAY -> new Range(today, today);
                case WEEK -> new Range(today.minusDays(today.getDayOfWeek().getValue() - 1L), today);
                case MONTH -> new Range(today.withDayOfMonth(1), today);
                case YEAR -> new Range(today.withDayOfYear(1), today);
                case CUSTOM -> custom == null ? new Range(today, today) : custom;
            };
        }

        String label() {
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern(start.getYear() == end.getYear() ? "M月d日" : "yy/M/d");
            return start.equals(end) ? start.format(fmt) : start.format(fmt) + " – " + end.format(fmt);
        }
    }

    private DisciplineInsights() {}

    static void populate(Activity context, LinearLayout container, FocusState state, LocalDate today, long now,
                         Period selected, Range custom, Consumer<Period> select, Runnable chooseDates) {
        Range range = Range.of(selected, today, custom);
        FocusState.DisciplineReport report = state.disciplineReport(range.start, range.end, now, ZoneId.systemDefault());

        // 1. Solid theme Hero Overview Card (aligned with Home & Abstinence hero cards)
        LinearLayout hero = column(context);
        hero.setBackground(cardBg(context, AbstinenceUi.heroPanelBg(), isDark() ? BORDER : 0, 22));
        hero.setPadding(dp(context, 18), dp(context, 16), dp(context, 18), dp(context, 16));
        elevate(hero, isDark() ? 1.5f : 4f);

        int primaryInk = AbstinenceUi.heroPrimaryInk();
        int secondaryInk = AbstinenceUi.heroSecondaryInk();

        // Keep the period control above every statistic it affects.
        LinearLayout switcher = row(context);
        switcher.setBackground(shape(context, isDark() ? 0x35000000 : 0x20000000, 12));
        int pad = dp(context, 3);
        switcher.setPadding(pad, pad, pad, pad);
        for (Period period : Period.values()) {
            boolean active = period == selected;
            TextView btn = pillButton(context, period.label,
                    active ? AbstinenceUi.heroDiaryBtnFill() : 0,
                    active ? AbstinenceUi.heroDiaryBtnInk() : primaryInk, 10, 34);
            btn.setPadding(0, 0, 0, 0);
            btn.setTextSize(13);
            btn.setSelected(active);
            btn.setContentDescription(period == Period.CUSTOM ? "自选时段统计" : period.label + "统计");
            btn.setOnClickListener(v -> {
                tapHaptic(v);
                if (period == Period.CUSTOM) chooseDates.run();
                else select.accept(period);
            });
            weight(switcher, btn);
        }
        hero.addView(switcher, -1, -2);
        gap(hero, 12);

        LinearLayout heading = row(context);
        heading.addView(text(context, "自律概览", 15, primaryInk, true));
        FrameLayout info = new FrameLayout(context);
        info.addView(iconView(context, R.drawable.ic_info, 15, secondaryInk),
                new FrameLayout.LayoutParams(dp(context, 15), dp(context, 15), Gravity.CENTER));
        info.setContentDescription("查看统计口径说明");
        info.setOnClickListener(v -> {
            tapHaptic(v);
            infoDialog(context, R.drawable.ic_info, BLUE_SOFT, BLUE, "统计口径",
                    "每天凌晨 04:00 开始新的一天。倒计时完成后计入，正计时按结算日归档。活跃天数包括自律或学习的日子，连续达标按当前连续天数统计。", "知道了");
        });
        heading.addView(info, dp(context, 28), dp(context, 32));
        TextView dates = text(context, range.label(), 12, secondaryInk, false);
        dates.setGravity(Gravity.END);
        weight(heading, dates);
        hero.addView(heading);
        gap(hero, 10);

        List<Slice> slices = slices(report);
        LinearLayout distribution = row(context);
        int ringSize = dp(context, Math.min(128, context.getResources().getConfiguration().screenWidthDp / 3));
        FrameLayout ring = new FrameLayout(context);
        Donut donut = new Donut(context, slices, report.totalMs());
        ring.addView(donut, -1, -1);
        LinearLayout center = column(context);
        center.setGravity(Gravity.CENTER);
        TextView figure = text(context, compact(report.totalMs()), 19, primaryInk, true);
        figure.setGravity(Gravity.CENTER);
        figure.setSingleLine();
        figure.setAutoSizeTextTypeUniformWithConfiguration(10, 19, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        figure.setFontFeatureSettings("tnum");
        center.addView(figure, -1, dp(context, 28));
        TextView caption = text(context, "自律时长", 11, secondaryInk, false);
        caption.setSingleLine();
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        caption.setGravity(Gravity.CENTER);
        center.addView(caption, -1, -2);
        ring.addView(center, new FrameLayout.LayoutParams(ringSize - dp(context, 32), -2, Gravity.CENTER));
        distribution.addView(ring, ringSize, ringSize);
        space(distribution, 18);
        LinearLayout legend = column(context);
        if (slices.isEmpty()) {
            legend.addView(text(context, "暂无自律记录", 14, primaryInk, true));
            gap(legend, 5);
            legend.addView(text(context, "完成自律后可查看分类", 11, secondaryInk, false));
        }
        donut.select = index -> {
            donut.selected = index == donut.selected ? -1 : index;
            Slice slice = donut.selected < 0 ? null : slices.get(donut.selected);
            figure.setText(slice == null ? compact(report.totalMs()) : percent(slice.ms, report.totalMs()));
            caption.setText(slice == null ? "自律时长" : slice.label);
            donut.invalidate();
        };
        for (int i = 0; i < slices.size(); i++) {
            int index = i;
            Slice slice = slices.get(i);
            LinearLayout item = row(context);
            item.setMinimumHeight(dp(context, 31));
            View dot = new View(context);
            dot.setBackground(shape(context, PALETTE[i], 5));
            item.addView(dot, dp(context, 9), dp(context, 9));
            space(item, 7);
            TextView name = text(context, slice.label, 13, primaryInk, false);
            name.setSingleLine();
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            weight(item, name);
            space(item, 4);
            TextView value = text(context, compact(slice.ms), 13, primaryInk, true);
            value.setFontFeatureSettings("tnum");
            item.addView(value);
            item.setContentDescription(slice.label + "，" + duration(slice.ms) + "，" + percent(slice.ms, report.totalMs()));
            item.setOnClickListener(v -> {
                tapHaptic(v);
                if (slice.grouped) showCategories(context, report);
                else donut.select.accept(index);
            });
            legend.addView(item, -1, -2);
        }
        weight(distribution, legend);
        hero.addView(distribution, -1, -2);
        gap(hero, 15);
        View line = new View(context);
        line.setBackgroundColor(0x32ffffff);
        hero.addView(line, -1, Math.max(1, dp(context, 0.5f)));
        gap(hero, 11);
        TextView summary = text(context, "活跃 " + report.activeDays() + " 天    ·    连续达标 "
                + state.currentDisciplinedStreak(today) + " 天", 12, secondaryInk, false);
        summary.setGravity(Gravity.CENTER);
        hero.addView(summary, -1, -2);
        container.addView(hero, -1, -2);
    }

    static String compact(long ms) {
        long minutes = ms / FocusState.MINUTE;
        if (minutes == 0 && ms > 0) return (ms + 999) / 1000 + "s";
        if (minutes < 60) return minutes + "m";
        return minutes / 60 + "h" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + "m");
    }

    private static String percent(long ms, long total) {
        return String.format(Locale.ROOT, "%.1f%%", 100d * ms / Math.max(1L, total));
    }

    private record Slice(String label, long ms, boolean grouped) {}
    private static final int[] PALETTE = {0xffa1efcf, 0xffffda86, 0xffabd7ff, 0xffffbdc5};

    private static List<Slice> slices(FocusState.DisciplineReport report) {
        List<Slice> result = new ArrayList<>();
        report.categoryMs().forEach((category, value) -> {
            if (value > 0) result.add(new Slice(category.label(), value, false));
        });
        result.sort(Comparator.comparingLong(Slice::ms).reversed());
        if (result.size() > PALETTE.length) {
            List<Slice> rest = result.subList(PALETTE.length - 1, result.size());
            long sum = rest.stream().mapToLong(Slice::ms).sum();
            rest.clear();
            result.add(new Slice("其他 ›", sum, true));
        }
        return result;
    }

    private static void showCategories(Activity context, FocusState.DisciplineReport report) {
        LinearLayout body = column(context);
        report.categoryMs().entrySet().stream().filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).forEach(e -> {
                    LinearLayout item = row(context);
                    weight(item, text(context, e.getKey().label(), 14, INK, true));
                    item.addView(text(context, compact(e.getValue()) + "  ·  " + percent(e.getValue(), report.totalMs()),
                            13, MUTED, false));
                    item.setMinimumHeight(dp(context, 42));
                    body.addView(item);
                });
        bottomSheet(context, "分类分布", "自律时长共 " + duration(report.totalMs()), body);
    }

    static void chooseDates(Context context, LocalDate today, Range previous, Consumer<Range> onSelected) {
        LocalDate initialStart = previous == null ? today.withDayOfMonth(1) : previous.start;
        LocalDate initialEnd = previous == null ? today : previous.end;
        pickDate(context, "选择开始日期", initialStart, null, today, start -> {
            LocalDate end = initialEnd.isBefore(start) ? start : initialEnd;
            pickDate(context, "选择结束日期", end, start, today, value -> onSelected.accept(new Range(start, value)));
        });
    }

    private static void pickDate(Context context, String title, LocalDate initial, LocalDate min,
                                 LocalDate max, Consumer<LocalDate> onSelected) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate date = initial.isAfter(max) ? max : initial;
        if (min != null && date.isBefore(min)) date = min;
        DatePickerDialog picker = new DatePickerDialog(context,
                (view, y, m, d) -> {
                    LocalDate picked = LocalDate.of(y, m + 1, d);
                    if (min != null && picked.isBefore(min)) picked = min;
                    if (picked.isAfter(max)) picked = max;
                    onSelected.accept(picked);
                },
                date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
        picker.setTitle(title);
        picker.getDatePicker().setMaxDate(max.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L);
        if (min != null) picker.getDatePicker().setMinDate(min.atStartOfDay(zone).toInstant().toEpochMilli());
        picker.show();
    }

    private static final class Donut extends View {
        private final List<Slice> slices;
        private final long total;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private int selected = -1;
        private java.util.function.IntConsumer select;

        Donut(Context context, List<Slice> slices, long total) {
            super(context);
            this.slices = slices;
            this.total = total;
            paint.setStyle(Paint.Style.STROKE);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setClickable(!slices.isEmpty());
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            if (slices.isEmpty()) return false;
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                float dx = event.getX() - getWidth() / 2f, dy = event.getY() - getHeight() / 2f;
                int index = -1;
                if (Math.hypot(dx, dy) >= getWidth() * 0.30f) {
                    double angle = (Math.toDegrees(Math.atan2(dy, dx)) + 450) % 360;
                    for (int i = 0; i < slices.size(); i++) {
                        angle -= 360d * slices.get(i).ms / Math.max(1L, total);
                        if (angle < 0) { index = i; break; }
                    }
                }
                tapHaptic(this);
                select.accept(index);
                performClick();
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            float stroke = dp(getContext(), 12);
            float inset = stroke * 0.5f + 1f;
            oval.set(inset, inset, getWidth() - inset, getHeight() - inset);
            paint.setStrokeWidth(stroke);
            if (slices.isEmpty()) {
                paint.setColor(0x38ffffff);
                canvas.drawOval(oval, paint);
                return;
            }
            float start = -90f;
            for (int i = 0; i < slices.size(); i++) {
                float sweep = 360f * slices.get(i).ms / Math.max(1L, total);
                float gap = slices.size() == 1 ? 0 : Math.min(2.4f, sweep * .15f);
                paint.setColor(PALETTE[i]);
                paint.setAlpha(selected < 0 || selected == i ? 255 : 112);
                canvas.drawArc(oval, start + gap / 2, sweep - gap, false, paint);
                start += sweep;
            }
        }
    }
}
