package com.focusgarden.app;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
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
            return start.equals(end) ? start.toString() : start + " 至 " + end;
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

        LinearLayout topRow = row(context);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleWrap = row(context);
        titleWrap.setGravity(Gravity.CENTER_VERTICAL);
        titleWrap.addView(text(context, "自律概览", 13, secondaryInk, true));
        space(titleWrap, 4);
        android.widget.FrameLayout infoBtn = new android.widget.FrameLayout(context);
        infoBtn.addView(iconView(context, R.drawable.ic_info, 15, secondaryInk),
                new android.widget.FrameLayout.LayoutParams(dp(context, 15), dp(context, 15), Gravity.CENTER));
        infoBtn.setContentDescription("查看统计口径说明");
        infoBtn.setOnClickListener(v -> {
            tapHaptic(v);
            infoDialog(context, R.drawable.ic_info, BLUE_SOFT, BLUE, "统计口径",
                    "日期按凌晨 04:00 划分。倒计时完成后计入，正计时时长按结算日归档。", "知道了");
        });
        titleWrap.addView(infoBtn, dp(context, 22), dp(context, 22));
        weight(topRow, titleWrap);

        TextView rangeTv = text(context, range.label(), 11.5f, secondaryInk, false);
        rangeTv.setFontFeatureSettings("tnum");
        topRow.addView(rangeTv);
        hero.addView(topRow, -1, -2);
        gap(hero, 8);

        TextView totalTv = text(context, duration(report.totalMs()), 30, primaryInk, true);
        totalTv.setFontFeatureSettings("tnum");
        totalTv.setIncludeFontPadding(false);
        hero.addView(totalTv, -1, -2);
        gap(hero, 4);

        StringBuilder sub = new StringBuilder();
        sub.append("活跃 ").append(report.activeDays()).append(" 天 · 连续达标 ")
                .append(state.currentDisciplinedStreak(today)).append(" 天");
        if (report.earnedMs() > 0L) {
            sub.append(" · 收入 ").append(duration(report.earnedMs()));
        }
        TextView subTv = text(context, sub.toString(), 12, secondaryInk, false);
        subTv.setFontFeatureSettings("tnum");
        hero.addView(subTv, -1, -2);
        gap(hero, 14);

        // Recessed capsule switcher (mirrors Home's 正计时 / 倒计时 toggle)
        LinearLayout switcher = row(context);
        switcher.setBackground(shape(context, isDark() ? 0xFF1A251E : 0x24000000, 12));
        switcher.setPadding(dp(context, 3), dp(context, 3), dp(context, 3), dp(context, 3));
        for (Period period : Period.values()) {
            boolean active = period == selected;
            TextView btn = pillButton(context, period.label,
                    active ? AbstinenceUi.heroDiaryBtnFill() : 0x00000000,
                    active ? AbstinenceUi.heroDiaryBtnInk() : secondaryInk, 10, 34);
            btn.setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4));
            btn.setTextSize(12.5f);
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
        container.addView(hero, -1, -2);

        // 2. Modern Donut Ring distribution card (hidden when empty to avoid clutter)
        if (report.totalMs() > 0L) {
            gap(container, 12);
            LinearLayout distCard = column(context);
            distCard.setBackground(cardBg(context, CARD, BORDER, 20));
            distCard.setPadding(dp(context, 16), dp(context, 15), dp(context, 16), dp(context, 15));
            elevate(distCard, 1.5f);

            distCard.addView(text(context, "分类分布", 16, INK, true));
            gap(distCard, 12);

            LinearLayout distribution = row(context);
            distribution.setGravity(Gravity.CENTER_VERTICAL);
            distribution.addView(new Donut(context, report), dp(context, 96), dp(context, 96));
            space(distribution, 16);

            LinearLayout legend = column(context);
            for (var entry : report.categoryMs().entrySet()) {
                LinearLayout item = row(context);
                item.setGravity(Gravity.CENTER_VERTICAL);
                View dot = new View(context);
                dot.setBackground(shape(context, tint(entry.getKey()), 4));
                item.addView(dot, dp(context, 8), dp(context, 8));
                space(item, 7);
                String label = entry.getKey().icon().isEmpty()
                        ? entry.getKey().label()
                        : entry.getKey().icon() + " " + entry.getKey().label();
                weight(item, text(context, label, 12.5f, INK, false));
                TextView value = text(context, duration(entry.getValue()) + " · "
                        + String.format(Locale.ROOT, "%.1f%%", 100d * entry.getValue() / report.totalMs()),
                        11.5f, MUTED, false);
                value.setFontFeatureSettings("tnum");
                value.setGravity(Gravity.END);
                item.addView(value);
                legend.addView(item);
                gap(legend, 5);
            }
            weight(distribution, legend);
            distCard.addView(distribution, -1, -2);
            container.addView(distCard, -1, -2);
        }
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
        DatePickerDialog picker = new DatePickerDialog(context,
                (view, y, m, d) -> onSelected.accept(LocalDate.of(y, m + 1, d)),
                date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
        picker.setTitle(title);
        picker.getDatePicker().setMaxDate(max.atStartOfDay(zone).toInstant().toEpochMilli());
        if (min != null) picker.getDatePicker().setMinDate(min.atStartOfDay(zone).toInstant().toEpochMilli());
        picker.show();
    }

    private static int tint(FocusState.DisciplineCategory category) {
        return switch (category.id()) {
            case "STUDY" -> BLUE;
            case "WORK" -> PURPLE;
            case "EXERCISE" -> GREEN;
            case "FITNESS" -> AMBER;
            case "VOCABULARY" -> CYAN;
            case "UNCLASSIFIED" -> MUTED;
            default -> CUSTOM_COLORS[Math.floorMod(category.id().hashCode(), CUSTOM_COLORS.length)];
        };
    }

    private static final int[] CUSTOM_COLORS = {0xffdd6d68, 0xff3a9a96, 0xffb673ae, 0xff7d9647, 0xffbc825d};

    private static final class Donut extends View {
        private final FocusState.DisciplineReport report;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();

        Donut(Context context, FocusState.DisciplineReport report) {
            super(context);
            this.report = report;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.BUTT);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            float stroke = dp(getContext(), 12);
            float inset = stroke * 0.5f + 1f;
            oval.set(inset, inset, getWidth() - inset, getHeight() - inset);
            paint.setStrokeWidth(stroke);
            paint.setColor(LINE);
            canvas.drawOval(oval, paint);

            float angle = -90f;
            for (Map.Entry<FocusState.DisciplineCategory, Long> entry : report.categoryMs().entrySet()) {
                paint.setColor(tint(entry.getKey()));
                float sweep = 360f * entry.getValue() / Math.max(1L, report.totalMs());
                canvas.drawArc(oval, angle, sweep, false, paint);
                angle += sweep;
            }
        }
    }
}
