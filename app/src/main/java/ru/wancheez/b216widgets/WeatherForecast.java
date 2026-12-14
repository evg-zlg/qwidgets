package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationManager;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

final class WeatherForecast {
    private static final int MAX_BYTES = 128 * 1024;
    final long updated;
    final String place;
    final ZoneId zone;
    final double temperature;
    final int code;
    final boolean day;
    final double wind;
    final LocalDateTime sunrise, sunset;
    final List<Period> hours = new ArrayList<>(), days = new ArrayList<>();

    static final class Period {
        final String time;
        final LocalDateTime start;
        final double low, high;
        final int code;
        final boolean day;

        Period(String time, double low, double high, int code, boolean day) {
            this.time = time;
            start = time.contains("T") ? LocalDateTime.parse(time) : LocalDate.parse(time).atStartOfDay();
            this.low = low;
            this.high = high;
            this.code = code;
            this.day = day;
        }
    }

    WeatherForecast(String json, long updated, String place) throws Exception {
        this.updated = updated;
        this.place = place;
        JSONObject root = new JSONObject(json);
        zone = ZoneId.of(root.getString("timezone"));
        JSONObject current = root.getJSONObject("current");
        temperature = temperature(current.get("temperature_2m"));
        code = current.getInt("weather_code");
        day = current.getInt("is_day") == 1;
        JSONObject hourly = root.getJSONObject("hourly");
        JSONObject daily = root.getJSONObject("daily");
        JSONArray hourTimes = hourly.getJSONArray("time");
        JSONArray dayTimes = daily.getJSONArray("time");
        wind = current.optDouble("wind_speed_10m", 0);
        int currentDay = 0;
        String date = Instant.ofEpochMilli(updated).atZone(zone).toLocalDate().toString();
        for (int i = 0; i < dayTimes.length(); i++) {
            if (date.equals(dayTimes.optString(i))) currentDay = i;
        }
        sunrise = solarTime(daily.optJSONArray("sunrise"), currentDay);
        sunset = solarTime(daily.optJSONArray("sunset"), currentDay);
        if (hourTimes.length() < 24 || dayTimes.length() != 7) {
            throw new IllegalArgumentException("Incomplete forecast");
        }
        for (int i = 0; i < hourTimes.length(); i++) {
            String time = hourTimes.getString(i);
            double value = temperature(hourly.getJSONArray("temperature_2m").get(i));
            hours.add(new Period(time, value, value, hourly.getJSONArray("weather_code").getInt(i),
                    hourly.getJSONArray("is_day").getInt(i) == 1));
        }
        for (int i = 0; i < dayTimes.length(); i++) {
            String time = dayTimes.getString(i);
            days.add(new Period(time, temperature(daily.getJSONArray("temperature_2m_min").get(i)),
                    temperature(daily.getJSONArray("temperature_2m_max").get(i)),
                    daily.getJSONArray("weather_code").getInt(i), true));
        }
    }

    private static LocalDateTime solarTime(JSONArray values, int index) {
        if (values == null || values.isNull(index)) return null;
        try {
            return LocalDateTime.parse(values.optString(index));
        } catch (java.time.format.DateTimeParseException invalid) {
            return null;
        }
    }

    private static double temperature(Object value) {
        if (!(value instanceof Number)) throw new IllegalArgumentException("Missing temperature");
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number)) throw new IllegalArgumentException("Invalid temperature");
        return number;
    }

    static SharedPreferences cache(Context context) {
        return context.getSharedPreferences("b216_weather", Context.MODE_PRIVATE);
    }

    static WeatherForecast cached(Context context) {
        SharedPreferences cache = cache(context);
        try {
            String body = cache.getString("forecast", "");
            String place = cache.getString("place", "");
            if (place.isBlank() || "Погода".equals(place)) {
                JSONObject point = new JSONObject(body);
                double lat = point.optDouble("latitude");
                double lon = point.optDouble("longitude");
                place = Math.abs(lat) <= 90 && Math.abs(lon) <= 180
                        ? offlineCity(context, lat, lon) : "";
            }
            return new WeatherForecast(body, cache.getLong("updated", 0), place);
        } catch (Exception invalid) {
            return null;
        }
    }

    static boolean snow(int code) {
        return (code >= 71 && code <= 77) || code == 85 || code == 86;
    }

    static String condition(int code) {
        if (code == 0) return "Ясно";
        if (code <= 2) return "Переменная облачность";
        if (code == 3) return "Пасмурно";
        if (code < 51) return "Туман";
        if (snow(code)) return "Снег";
        return code >= 95 ? "Гроза" : "Дождь";
    }

    // Both cards read the cache inside the same queue, after any previous write.
    static final int FRESH_MINUTES = 15;
    static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();

    Period today(long now) {
        LocalDate date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        if (!date.equals(Instant.ofEpochMilli(updated).atZone(zone).toLocalDate())) return null;
        for (Period period : days) if (period.time.equals(date.toString())) return period;
        return null;
    }

    boolean usable(long now, int minutes) {
        return updated <= now && now - updated < minutes * 60_000L && today(now) != null;
    }

    static WeatherForecast latest(Context context, WeatherForecast cached) throws Exception {
        if (cached != null && cached.usable(System.currentTimeMillis(), FRESH_MINUTES)) return cached;
        return refresh(context);
    }

    private static WeatherForecast refresh(Context context) throws Exception {
        String setting = Settings.Global.getString(context.getContentResolver(), "b216_weather_location");
        String place = "";
        double latitude, longitude;
        if (setting != null && !setting.isBlank()) {
            String[] parts = setting.split(",", 3);
            try {
                latitude = Double.parseDouble(parts[0]);
                longitude = Double.parseDouble(parts[1]);
            } catch (IllegalArgumentException | IndexOutOfBoundsException invalid) {
                throw new NoLocation();
            }
            if (parts.length == 3 && !parts[2].isBlank()) place = parts[2].trim();
        } else {
            LocationManager manager = context.getSystemService(LocationManager.class);
            Location latest = null;
            if (manager != null) for (String provider : manager.getProviders(true)) {
                try {
                    Location candidate = manager.getLastKnownLocation(provider);
                    if (candidate != null && (latest == null || candidate.getElapsedRealtimeNanos()
                            > latest.getElapsedRealtimeNanos())) latest = candidate;
                } catch (SecurityException | IllegalArgumentException unavailable) {
                    // The widget runs under the stock launcher's permissions.
                }
            }
            if (latest == null) throw new NoLocation();
            latitude = latest.getLatitude();
            longitude = latest.getLongitude();
        }
        if (!(Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180)) throw new NoLocation();
        URL url = new URL(String.format(Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                + "&current=temperature_2m,weather_code,is_day,wind_speed_10m"
                + "&hourly=temperature_2m,weather_code,is_day"
                + "&daily=temperature_2m_min,temperature_2m_max,weather_code,sunrise,sunset"
                + "&timezone=auto&forecast_days=7", latitude, longitude));
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        connection.setInstanceFollowRedirects(false);
        String body;
        try {
            if (connection.getResponseCode() != 200) throw new java.io.IOException("Forecast unavailable");
            try (InputStream input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) throw new java.io.IOException("Forecast too large");
                body = new String(bytes, StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
        long updated = System.currentTimeMillis();
        if (place.isEmpty()) {
            place = city(context, latitude, longitude);
            if (place.isEmpty()) place = offlineCity(context, latitude, longitude);
        }
        WeatherForecast forecast = new WeatherForecast(body, updated, place);
        cache(context).edit().putString("forecast", body).putLong("updated", forecast.updated)
                .putString("place", place).apply();
        return forecast;
    }

    private static String city(Context context, double latitude, double longitude) {
        if (!android.location.Geocoder.isPresent()) return "";
        java.util.concurrent.CompletableFuture<String> result = new java.util.concurrent.CompletableFuture<>();
        try {
            new android.location.Geocoder(context, Locale.forLanguageTag("ru")).getFromLocation(
                    Math.round(latitude * 1000) / 1000d, Math.round(longitude * 1000) / 1000d, 1,
                    new android.location.Geocoder.GeocodeListener() {
                        @Override public void onGeocode(java.util.List<android.location.Address> addresses) {
                            String name = addresses.isEmpty() ? null : addresses.get(0).getLocality();
                            result.complete(name == null ? "" : name);
                        }
                        @Override public void onError(String error) { result.complete(""); }
                    });
            return result.get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "";
        } catch (RuntimeException | java.util.concurrent.ExecutionException
                | java.util.concurrent.TimeoutException unavailable) {
            return "";
        }
    }

    static android.content.res.AssetManager assets(Context context)
            throws android.content.pm.PackageManager.NameNotFoundException {
        if ("com.tinnove.launcher".equals(context.getPackageName())) {
            context = context.createPackageContext("ru.wancheez.b216widgets", 0);
        }
        return context.getAssets();
    }

    private static String offlineCity(Context context, double latitude, double longitude) {
        try (InputStream cities = assets(context).open("weather-cities.tsv");
             java.io.Reader text = new java.io.InputStreamReader(cities, StandardCharsets.UTF_8)) {
            return WeatherCities.nearest(text, latitude, longitude);
        } catch (android.content.pm.PackageManager.NameNotFoundException | java.io.IOException unavailable) {
            return "";
        }
    }

    LocalDateTime now() {
        return Instant.now().atZone(zone).toLocalDateTime();
    }

    static final class NoLocation extends Exception {}
}
