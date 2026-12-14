package ru.wancheez.b216widgets;

import java.util.ArrayList;
import java.util.List;
import static ru.wancheez.b216widgets.VehicleReadings.Signal.*;

public final class VehicleReadingsTest {
    public static void main(String[] args) {
        long[] now = {100_000};
        int[] changes = {0};
        VehicleReadings feed = new VehicleReadings(() -> now[0], () -> changes[0]++);
        List<Double> climate = new ArrayList<>(), custom = new ArrayList<>(), rain = new ArrayList<>();
        Runnable closeClimate = feed.subscribe(CABIN, climate::add);
        assert climate.size() == 1 && climate.get(0).isNaN();
        feed.publish(CABIN, 22.5);
        Runnable closeCustom = feed.subscribe(CABIN, custom::add);
        assert changes[0] == 1 && custom.equals(List.of(22.5));
        Runnable closeRain = feed.subscribe(RAIN, rain::add);
        assert feed.mask() == (CABIN.bit | RAIN.bit) && changes[0] == 2;
        feed.publish(RAIN, 4);
        feed.publish(CABIN, 22.5);
        assert climate.size() == 2 && custom.size() == 1 && rain.size() == 2;
        closeClimate.run();
        closeClimate.run();
        feed.publish(CABIN, 23);
        assert changes[0] == 2 && climate.size() == 2 && custom.equals(List.of(22.5, 23.0));
        closeCustom.run();
        assert feed.mask() == RAIN.bit && changes[0] == 3;
        feed.publish(CABIN, 44);
        now[0] += 500;
        Runnable closeAgain = feed.subscribe(CABIN, custom::add);
        assert custom.get(2) == 23;
        closeAgain.run();
        closeRain.run();
        assert feed.mask() == 0;
        now[0] += RAIN.pollMs;
        Runnable stop = feed.subscribe(RAIN, rain::add);
        assert rain.get(2).isNaN();
        feed.publish(RAIN, Double.NaN);
        assert rain.size() == 3;
        stop.run();
        for (Object bad : new Object[]{null, -1, 14, 1.5, Double.NaN, Double.POSITIVE_INFINITY})
            assert Double.isNaN(RAIN.decode(bad));
        assert RAIN.decode(0) == 0 && RAIN.decode(13) == 13;
        assert RAIN.label(3).equals("3 / 13") && RAIN.label(Double.NaN).equals("—");
        assert CABIN.label(CABIN.decode("21.7")).equals("22 °C");
        assert Double.isNaN(CABIN.decode(127));
        assert DISTANCE.label(DISTANCE.decode(327)).equals("32.7 км");
        assert SPEED.label(SPEED.decode(48)).equals("48 км/ч");
        assert DURATION.label(duration(1, 5)).equals("01:05");
        assert DURATION.label(duration(0, 0)).equals("00:00");
        assert DURATION.label(duration(1, 60)).equals("—");
        assert DURATION.label(duration(null, 3)).equals("—");
        assert CONSUMPTION.label(CONSUMPTION.decode(368)).equals("16.8 кВт·ч/100 км");
        assert CONSUMPTION.label(CONSUMPTION.decode(198)).equals("-0.2 кВт·ч/100 км");
        assert CONSUMPTION.label(CONSUMPTION.decode(511)).equals("—");
        assert SPEED.label(SPEED.decode(511)).equals("—");
        assert DISTANCE.label(DISTANCE.decode(-1)).equals("—");
        assert DISTANCE.label(DISTANCE.decode(0)).equals("0.0 км");
        assert Double.isNaN(duration(1023, 0));
        System.out.println("Vehicle feed sharing, unsubscribe, expiry and validation passed");
    }
}
