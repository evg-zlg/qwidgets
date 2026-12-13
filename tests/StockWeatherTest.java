package ru.wancheez.b216widgets;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import org.json.JSONObject;

public final class StockWeatherTest {
    public static void main(String[] args) throws Exception {
        assert StockWeatherData.background(0, false).equals("sunny-night");
        assert StockWeatherData.background(2, true).equals("cloudy-day");
        assert StockWeatherData.background(45, true).equals("fog-day");
        assert StockWeatherData.background(61, false).equals("rain-night");
        assert StockWeatherData.background(75, true).equals("blizzard-day");
        assert StockWeatherData.background(95, true).equals("rainstorm-day");
        assert StockWeatherData.background(99, true).equals("hail-day");

        JSONObject hourly = new JSONObject(), daily = new JSONObject();
        LocalDate start = LocalDate.parse("2026-03-01");
        for (int i = 0; i < 24; i++) {
            hourly.append("time", start.atTime(i, 0).toString()).append("temperature_2m", -3)
                    .append("weather_code", 71).append("is_day", 0);
        }
        for (int i = 0; i < 7; i++) {
            daily.append("time", start.plusDays(i).toString()).append("temperature_2m_min", -8 - i)
                    .append("temperature_2m_max", i).append("weather_code", 71)
                    .append("sunrise", start.plusDays(i) + "T06:25");
        }
        String json = new JSONObject().put("timezone", "Europe/Moscow").put("hourly", hourly)
                .put("daily", daily).put("current", new JSONObject().put("temperature_2m", -3.8)
                        .put("weather_code", 71).put("is_day", 0)).toString();
        long now = Instant.parse("2026-03-01T22:00:00Z").toEpochMilli();
        WeatherForecast f = new WeatherForecast(json, now, "Москва");
        Object[] values = StockWeatherData.arguments(f, now);
        assert values.length == 22 && values[2].equals(0) && values[20].equals(Collections.emptyList());
        assert values[4].equals("snow-night") && values[5].equals("Москва") && values[6].equals("Снег");
        assert values[11].equals("06:25") && values[12].equals("");
        assert values[13].equals("-4") && values[14].equals("1") && values[15].equals("-9");
        assert f.usable(now + 899999, 15) && !f.usable(now + 900000, 15);
        assert StockWeatherData.arguments(f, now - 1) == null;
        assert StockWeatherData.arguments(f, now + 7200000) == null;
        assert StockWeatherData.nextRefresh(null, now) == 120000;
        assert StockWeatherData.nextRefresh(f, now) == 900000;
        assert StockWeatherData.nextRefresh(f, now + 840000) == 60000;
        assert StockWeatherData.nextRefresh(f, now + 900000) == 120000;
        assert StockWeatherData.arguments(f, now + 900000) != null;
        long midnight = now - 3600000;
        WeatherForecast late = new WeatherForecast(json, midnight - 300000, "");
        assert StockWeatherData.nextRefresh(late, midnight - 180000) == 180000;
        assert StockWeatherData.arguments(new WeatherForecast(json, midnight - 1, ""), midnight) == null;
        System.out.println("Stock weather mapping and cache passed");
    }
}
