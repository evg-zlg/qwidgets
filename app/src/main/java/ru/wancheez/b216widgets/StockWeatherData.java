package ru.wancheez.b216widgets;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;

final class StockWeatherData {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    static final long RETRY_MS = 120_000L;

    static long nextRefresh(WeatherForecast forecast, long now) {
        if (forecast == null || !forecast.usable(now, WeatherForecast.FRESH_MINUTES)) return RETRY_MS;
        long expires = forecast.updated + WeatherForecast.FRESH_MINUTES * 60_000L;
        long midnight = java.time.Instant.ofEpochMilli(now).atZone(forecast.zone).toLocalDate()
                .plusDays(1).atStartOfDay(forecast.zone).toInstant().toEpochMilli();
        return Math.min(expires, midnight) - now;
    }

    static String background(int code, boolean day) {
        String name;
        if (code == 0) name = "sunny";
        else if (code <= 3) name = "cloudy";
        else if (code < 51) name = "fog";
        else if (code == 75 || code == 86) name = "blizzard";
        else if (WeatherForecast.snow(code)) name = "snow";
        else if (code == 96 || code == 99) name = "hail";
        else if (code == 65 || code == 82 || code == 95) name = "rainstorm";
        else name = "rain";
        return name + (day ? "-day" : "-night");
    }

    private static String time(LocalDateTime value) {
        return value == null ? "" : CLOCK.format(value);
    }

    // Positional arguments of the B216 Kotlin Weather constructor.
    static Object[] arguments(WeatherForecast f, long now) {
        if (f == null || !f.usable(now, 120)) return null;
        WeatherForecast.Period today = f.today(now);
        return new Object[] {
            "", "", 0, "", background(f.code, f.day), f.place, WeatherForecast.condition(f.code),
            "", "", "", "", time(f.sunrise), time(f.sunset), Long.toString(Math.round(f.temperature)),
            Long.toString(Math.round(today.high)), Long.toString(Math.round(today.low)),
            "", "", "", "", Collections.emptyList(), ""
        };
    }
}
