package ru.wancheez.b216widgets;

import android.content.Context;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.StringJoiner;
import ru.wancheez.b216widgets.WidgetSpec.Kind;

/** All visible weather blocks share the stock card's serial forecast cache. */
final class WeatherLabel extends TextView implements WeatherFeed.Listener {
    private static final DateTimeFormatter day = DateTimeFormatter.ofPattern("EE", new Locale("ru"));
    private static final DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private final Kind kind;

    WeatherLabel(Context context, Kind kind) {
        super(context);
        this.kind = kind;
        WidgetGrid.styleText(this, "—");
        setSingleLine(false);
        setMaxLines(3);
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        if (shown) WeatherFeed.subscribe(getContext(), this);
        else WeatherFeed.unsubscribe(this);
    }

    @Override protected void onDetachedFromWindow() {
        WeatherFeed.unsubscribe(this);
        super.onDetachedFromWindow();
    }

    @Override public void display(WeatherForecast current, boolean missingLocation) {
        if (current == null || !current.usable(System.currentTimeMillis(), 120)) {
            setText("—");
        } else if (kind == Kind.weather) {
            setText(Math.round(current.temperature) + " °C\n" + WeatherForecast.condition(current.code));
        } else if (kind == Kind.hourly) {
            LocalDateTime now = LocalDateTime.now(current.zone);
            StringJoiner line = new StringJoiner("    ");
            int count = 0;
            for (WeatherForecast.Period period : current.hours) {
                LocalDateTime time = period.start;
                if (!time.isAfter(now)) continue;
                line.add(hour.format(time) + " " + Math.round(period.high) + "°");
                if (++count == 4) break;
            }
            setText(count == 0 ? "—" : line.toString());
        } else {
            StringJoiner line = new StringJoiner("     ");
            LocalDate today = LocalDate.now(current.zone);
            for (WeatherForecast.Period period : current.days) {
                LocalDate date = period.start.toLocalDate();
                if (date.isAfter(today)) {
                    line.add(day.format(date) + " " + Math.round(period.low) + "°/" + Math.round(period.high) + "°");
                    if (date.equals(today.plusDays(3))) break;
                }
            }
            setText(line.toString());
        }
    }
}
