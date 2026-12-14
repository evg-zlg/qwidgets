package ru.wancheez.b216widgets;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.LongSupplier;

/** Launcher main-thread cache. Transport demand changes only on the first/last subscriber. */
final class VehicleReadings {
    enum Signal {
        CABIN(1, 0x38600112, 1, 30_000),
        RAIN(2, 0x31400356, 0, 2_000),
        DISTANCE(4, 0x3140053E, 0, 5_000),
        DURATION(8, 0x31400516, 0, 15_000),
        SPEED(16, 0x31400515, 13, 5_000),
        CONSUMPTION(32, 0x3140053A, 0, 5_000),
        SOC(64, 0x3140057F, 0, 15_000),
        RANGE(128, 0x314006C4, 0, 15_000),
        ODOMETER(256, 0x31600204, 0, 30_000),
        OUTSIDE(512, 0x38600112, 2, 30_000),
        PM_IN(1024, 0x38400117, 1, 10_000),
        PM_OUT(2048, 0x38400117, 2, 10_000);

        final int bit, property, area, pollMs;

        Signal(int bit, int property, int area, int pollMs) {
            this.bit = bit;
            this.property = property;
            this.area = area;
            this.pollMs = pollMs;
        }

        double decode(Object raw) {
            if (this == CABIN || this == OUTSIDE) return CabinReading.decode(raw);
            if (!(raw instanceof Number)) return Double.NaN;
            double n = ((Number) raw).doubleValue();
            if (this == ODOMETER) return n >= 0 && n <= 999999 ? n : Double.NaN;
            if (n < 0 || n != (int) n) return Double.NaN;
            switch (this) {
                case SOC: return n <= 100 ? n : Double.NaN;
                case RANGE: return n < 2047 ? n : Double.NaN;
                case PM_IN: case PM_OUT: return n < 1023 ? n : Double.NaN;
                case RAIN: return n <= 13 ? n : Double.NaN;
                case DISTANCE: return n <= 9999 ? n : Double.NaN;
                case DURATION: return n < 1023 * 60 ? n : Double.NaN;
                case SPEED: return n <= 360 ? n : Double.NaN;
                case CONSUMPTION: return n <= 510 ? n : Double.NaN;
                default: return Double.NaN;
            }
        }

        static double duration(Object hours, Object minutes) {
            if (!(hours instanceof Integer) || !(minutes instanceof Integer)) return Double.NaN;
            int h = (int) hours, m = (int) minutes;
            return h >= 0 && h < 1023 && m >= 0 && m < 60 ? h * 60 + m : Double.NaN;
        }

        String label(double value) {
            if (!Double.isFinite(value)) return "—";
            int n = (int) value;
            // Keep the wire values unchanged. Apply JourneyEvSubView's scaling only here.
            switch (this) {
                case SOC: return n + " %";
                case RANGE: case ODOMETER: return n + " км";
                case PM_IN: case PM_OUT: return n + " мкг/м³";
                case OUTSIDE: case CABIN: return Math.round(value) + " °C";
                case RAIN: return n + " / 13";
                case DISTANCE: return String.format(Locale.ROOT, "%.1f км", n / 10.0);
                case DURATION: return String.format(Locale.ROOT, "%02d:%02d", n / 60, n % 60);
                case SPEED: return n + " км/ч";
                case CONSUMPTION: return String.format(Locale.ROOT, "%.1f кВт·ч/100 км", (n - 200) / 10.0);
                default: throw new AssertionError(this);
            }
        }
    }

    private static final class Entry {
        final List<DoubleConsumer> listeners = new ArrayList<>();
        double value = Double.NaN;
        long at;
    }

    private final EnumMap<Signal, Entry> entries = new EnumMap<>(Signal.class);
    private final LongSupplier clock;
    private final Runnable changed;
    private int mask;

    VehicleReadings(LongSupplier clock, Runnable changed) {
        this.clock = clock;
        this.changed = changed;
        for (Signal signal : Signal.values()) entries.put(signal, new Entry());
    }

    int mask() { return mask; }

    boolean expired(Signal signal) {
        return clock.getAsLong() - entries.get(signal).at >= signal.pollMs;
    }

    Runnable subscribe(Signal signal, DoubleConsumer listener) {
        Entry entry = entries.get(signal);
        // Each subscription owns its removal even when a caller reuses the same callback.
        DoubleConsumer token = listener::accept;
        entry.listeners.add(token);
        if (entry.listeners.size() == 1) {
            if (expired(signal)) entry.value = Double.NaN;
            mask |= signal.bit;
            changed.run();
        }
        token.accept(entry.value);
        return () -> {
            if (entry.listeners.remove(token) && entry.listeners.isEmpty()) {
                mask &= ~signal.bit;
                changed.run();
            }
        };
    }

    void publish(Signal signal, double value) {
        Entry entry = entries.get(signal);
        if (entry.listeners.isEmpty()) return;
        entry.at = clock.getAsLong();
        if (Double.compare(entry.value, value) == 0) return;
        entry.value = value;
        for (DoubleConsumer listener : new ArrayList<>(entry.listeners))
            if (entry.listeners.contains(listener)) listener.accept(value);
    }
}
