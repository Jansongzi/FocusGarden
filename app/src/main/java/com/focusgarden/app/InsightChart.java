package com.focusgarden.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static com.focusgarden.app.DisciplineInsights.Period;
import static com.focusgarden.app.DisciplineInsights.Range;

final class InsightChart extends View {
    enum Metric {
        DISCIPLINE("自律"), INCOME("收入"), EXPENSE("支出"), SCREEN_REST("有效息屏");
        final String label;
        Metric(String label) { this.label = label; }

        int color() {
            return switch (this) {
                case DISCIPLINE -> GardenUi.BLUE;
                case INCOME -> GardenUi.GREEN;
                case EXPENSE -> GardenUi.AMBER;
                case SCREEN_REST -> GardenUi.PURPLE;
            };
        }

        long value(FocusState.Day day) {
            return switch (this) {
                case DISCIPLINE -> day.focusMs + day.offlineMs;
                case INCOME -> day.earnedMs;
                case EXPENSE -> day.spentMs;
                case SCREEN_REST -> day.rest.effective;
            };
        }
    }

    record Bar(Range range, String label, long value, boolean future) {}

    static List<Bar> bars(FocusState state, LocalDate today, long now, Period period, Range range, Metric metric) {
        List<Bar> bars = new ArrayList<>();
        LocalDate start = period == Period.DAY ? today.minusDays(6) : range.start();
        LocalDate end = switch (period) {
            case WEEK -> start.plusDays(6);
            case MONTH -> start.withDayOfMonth(start.lengthOfMonth());
            case YEAR -> start.withDayOfYear(start.lengthOfYear());
            default -> range.end();
        };
        long count = ChronoUnit.DAYS.between(start, end) + 1;
        long step = period == Period.MONTH ? 7 : count <= 8 ? 1 : (count + 6) / 7;
        for (LocalDate date = start; !date.isAfter(end);) {
            LocalDate next = period == Period.YEAR ? date.plusMonths(1) : date.plusDays(step);
            LocalDate last = next.minusDays(1);
            if (last.isAfter(end)) last = end;
            boolean future = date.isAfter(today);
            if (!future && last.isAfter(today)) last = today;
            String label = switch (period) {
                case WEEK -> "周" + "一二三四五六日".charAt(date.getDayOfWeek().getValue() - 1);
                case YEAR -> date.getMonthValue() + "月";
                case MONTH -> date.getDayOfMonth() + "–" + Math.min(end.getDayOfMonth(), date.getDayOfMonth() + 6);
                default -> date.getMonthValue() + "/" + date.getDayOfMonth();
            };
            long value = 0;
            if (!future) {
                String firstKey = date.toString(), lastKey = last.toString();
                for (var entry : state.days.entrySet()) {
                    if (entry.getKey().compareTo(firstKey) >= 0 && entry.getKey().compareTo(lastKey) <= 0)
                        value += metric.value(entry.getValue());
                }
                if (metric == Metric.DISCIPLINE && last.equals(today)) value += state.offlineElapsed(now);
            }
            bars.add(new Bar(new Range(date, last), label, value, future));
            date = next;
        }
        return bars;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF column = new RectF();
    private final float fraction;
    private final int color;
    private final boolean selected;

    InsightChart(Context context, long value, long max, int color, boolean selected) {
        super(context);
        this.fraction = (float) value / Math.max(1L, max);
        this.color = color;
        this.selected = selected;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float width = Math.min(getWidth() * .5f, GardenUi.dp(getContext(), 20));
        float left = (getWidth() - width) / 2f;
        float min = GardenUi.dp(getContext(), 3);
        float height = fraction > 0 ? Math.max(min * 2, getHeight() * fraction) : min;
        paint.setColor(fraction > 0 || selected ? color : GardenUi.LINE);
        if (!selected && fraction > 0) paint.setAlpha(154);
        column.set(left, getHeight() - height, left + width, getHeight());
        float radius = Math.min(height / 2, width * .36f);
        canvas.drawRoundRect(column, radius, radius, paint);
    }
}
