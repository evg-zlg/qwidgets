package ru.wancheez.b216widgets;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import ru.wancheez.b216widgets.WidgetSpec.Kind;

/** All visible weather blocks share the stock card's serial forecast cache. */
final class WeatherLabel extends TextView {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Set<WeatherLabel> visible = new HashSet<>();
    private static final Runnable refresh = WeatherLabel::load;
    private static final DateTimeFormatter day = DateTimeFormatter.ofPattern("EE", new Locale("ru"));
    private static final DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static WeatherForecast current;
    private static boolean loading;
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
        if (!shown) {
            remove();
        } else if (visible.add(this)) {
            display();
            if (visible.size() == 1) load();
        }
    }

    @Override protected void onDetachedFromWindow() {
        remove();
        super.onDetachedFromWindow();
    }

    private void remove() {
        visible.remove(this);
        if (visible.isEmpty()) main.removeCallbacks(refresh);
    }

    private static void load() {
        if (loading || visible.isEmpty()) return;
        loading = true;
        Context app = visible.iterator().next().getContext().getApplicationContext();
        WeatherForecast.NETWORK.execute(() -> {
            WeatherForecast forecast = WeatherForecast.cached(app);
            if (forecast != null && !forecast.usable(System.currentTimeMillis(), WeatherForecast.FRESH_MINUTES)) {
                WeatherForecast cached = forecast;
                main.post(() -> {
                    current = cached;
                    for (WeatherLabel label : visible) label.display();
                });
            }
            try {
                forecast = WeatherForecast.latest(app, forecast);
            } catch (Exception unavailable) {
                android.util.Log.d("QWidgets", "weather: " + unavailable.getClass().getSimpleName());
            }
            WeatherForecast result = forecast;
            main.post(() -> {
                loading = false;
                current = result;
                for (WeatherLabel label : visible) label.display();
                if (!visible.isEmpty()) {
                    long now = System.currentTimeMillis();
                    long delay = StockWeatherData.nextRefresh(result, now);
                    if (result != null) {
                        ZonedDateTime local = java.time.Instant.ofEpochMilli(now).atZone(result.zone);
                        long nextHour = local.plusHours(1).withMinute(0).withSecond(0).withNano(0)
                                .toInstant().toEpochMilli();
                        delay = Math.min(delay, nextHour - now);
                    }
                    main.postDelayed(refresh, Math.max(1000, delay));
                }
            });
        });
    }

    private void display() {
        if (current == null || !current.usable(System.currentTimeMillis(), 120)) {
            setText("—");
        } else if (kind == Kind.weather) {
            setText(Math.round(current.temperature) + " °C\n" + WeatherForecast.condition(current.code));
        } else if (kind == Kind.hourly) {
            LocalDateTime now = LocalDateTime.now(current.zone);
            StringJoiner line = new StringJoiner("    ");
            int count = 0;
            for (WeatherForecast.Period period : current.hours) {
                LocalDateTime time = LocalDateTime.parse(period.time);
                if (!time.isAfter(now)) continue;
                line.add(hour.format(time) + " " + Math.round(period.high) + "°");
                if (++count == 4) break;
            }
            setText(count == 0 ? "—" : line.toString());
        } else {
            StringJoiner line = new StringJoiner("     ");
            LocalDate today = LocalDate.now(current.zone);
            for (WeatherForecast.Period period : current.days) {
                LocalDate date = LocalDate.parse(period.time);
                if (date.isAfter(today)) {
                    line.add(day.format(date) + " " + Math.round(period.low) + "°/" + Math.round(period.high) + "°");
                    if (date.equals(today.plusDays(3))) break;
                }
            }
            setText(line.toString());
        }
    }
}
