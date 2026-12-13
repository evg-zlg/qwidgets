package ru.wancheez.b216widgets;

final class CabinReading {
    private static boolean valid(double value) { return value >= -50 && value <= 85; }

    static String label(double value) {
        if (!valid(value)) return "Салон —";
        return "Салон " + Math.round(value) + " °C";
    }

    static double decode(Object value) {
        try {
            double temperature = value instanceof Number ? ((Number) value).doubleValue()
                    : value instanceof String ? Double.parseDouble((String) value) : Double.NaN;
            return valid(temperature) ? temperature : Double.NaN;
        } catch (NumberFormatException invalid) {
            return Double.NaN;
        }
    }
}
