package ru.wancheez.b216widgets;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** One schedule, disk read and in-flight refresh per launcher, shared by both card types. */
final class WeatherFeed {
    interface Listener {
        void display(WeatherForecast forecast, boolean missingLocation);
    }

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Set<Listener> listeners = new LinkedHashSet<>();
    private static final Runnable refresh = WeatherFeed::tick;

    private static void tick() {
        // The hourly window can advance while the same forecast is still fresh.
        publish(current, missingLocation);
        refresh();
    }
    private static Context app;
    private static WeatherForecast current;
    private static boolean loading, diskRead, missingLocation;
    private static long retryAfter;

    static void subscribe(Context context, Listener listener) {
        app = context.getApplicationContext();
        if (listeners.add(listener) && (current != null || retryAfter > 0))
            listener.display(current, missingLocation);
        refresh();
    }

    static void unsubscribe(Listener listener) {
        listeners.remove(listener);
        if (listeners.isEmpty()) main.removeCallbacks(refresh);
    }

    private static void refresh() {
        main.removeCallbacks(refresh);
        if (listeners.isEmpty() || loading) return;
        long now = System.currentTimeMillis();
        long wait = retryAfter - SystemClock.elapsedRealtime();
        if (current != null && current.usable(now, WeatherForecast.FRESH_MINUTES)) {
            schedule();
            return;
        }
        if (wait > 0) {
            schedule();
            return;
        }

        loading = true;
        WeatherForecast snapshot = current;
        boolean read = !diskRead;
        diskRead = true;
        WeatherForecast.NETWORK.execute(() -> {
            WeatherForecast cached = snapshot;
            boolean location = false, failed = false;
            try {
                if (read) cached = WeatherForecast.cached(app);
                if (cached != null && read && cached.usable(now, 120)
                        && !cached.usable(now, WeatherForecast.FRESH_MINUTES)) {
                    WeatherForecast preview = cached;
                    main.post(() -> publish(preview, false));
                }
                cached = WeatherForecast.latest(app, cached);
            } catch (Exception | LinkageError failure) {
                failed = true;
                location = failure instanceof WeatherForecast.NoLocation;
                android.util.Log.d("QWidgets", "weather: " + failure.getClass().getSimpleName());
            }
            WeatherForecast result = cached;
            boolean missing = location;
            long retry = !failed ? 0 : location ? 15_000 : StockWeatherData.RETRY_MS;
            main.post(() -> {
                loading = false;
                retryAfter = retry == 0 ? 0 : SystemClock.elapsedRealtime() + retry;
                publish(result, missing);
                schedule();
            });
        });
    }

    private static void publish(WeatherForecast forecast, boolean missing) {
        current = forecast;
        missingLocation = missing;
        for (Listener listener : new ArrayList<>(listeners)) listener.display(forecast, missing);
    }

    private static void schedule() {
        if (listeners.isEmpty()) return;
        long now = System.currentTimeMillis();
        long delay = retryAfter - SystemClock.elapsedRealtime();
        if (delay <= 0) delay = StockWeatherData.nextRefresh(current, now);
        if (current != null) {
            ZonedDateTime local = Instant.ofEpochMilli(now).atZone(current.zone);
            long nextHour = local.plusHours(1).withMinute(0).withSecond(0).withNano(0)
                    .toInstant().toEpochMilli();
            delay = Math.min(delay, nextHour - now);
        }
        main.removeCallbacks(refresh);
        main.postDelayed(refresh, Math.max(1000, delay));
    }
}
