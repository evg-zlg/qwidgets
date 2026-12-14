package ru.wancheez.b216widgets;

import android.content.res.Configuration;

public final class ClimateThemeTest {
    public static void main(String[] args) {
        assert CabinReading.label(CabinReading.decode("22.7")).equals("Салон 23 °C");
        assert CabinReading.label(CabinReading.decode(-7.1f)).equals("Салон -7 °C");
        assert CabinReading.label(0).equals("Салон 0 °C");
        for (Object invalid : new Object[]{null, "?", Double.NaN, -51, 86, Double.POSITIVE_INFINITY}) {
            assert CabinReading.label(CabinReading.decode(invalid)).equals("Салон —");
        }
        int day = Configuration.UI_MODE_TYPE_CAR | Configuration.UI_MODE_NIGHT_NO;
        int night = Configuration.UI_MODE_TYPE_CAR | Configuration.UI_MODE_NIGHT_YES;
        assert ClimateTheme.NIGHT.forBackground(0.9) == ClimateTheme.DAY;
        assert ClimateTheme.DAY.forBackground(0.03) == ClimateTheme.NIGHT;
        assert ClimateTheme.NIGHT.forBackground(0.2) == ClimateTheme.NIGHT;
        assert ClimateTheme.DAY.forBackground(0.2) == ClimateTheme.DAY;
        assert ClimateTheme.choose(true, day) == ClimateTheme.NIGHT;
        assert ClimateTheme.choose(false, night) == ClimateTheme.DAY;
        assert ClimateTheme.choose("true", day) == ClimateTheme.NIGHT;
        assert ClimateTheme.choose("false", night) == ClimateTheme.DAY;
        assert ClimateTheme.choose("unknown", night) == ClimateTheme.NIGHT;
        assert ClimateTheme.choose("unknown", day) == ClimateTheme.DAY;
        assert ClimateTheme.choose(null, day) == ClimateTheme.DAY;
        assert ClimateTheme.choose(null, night) == ClimateTheme.NIGHT;
        assert ClimateTheme.choose(null, 0) == ClimateTheme.NIGHT;
        // Outside the launcher the skin API is absent.
        assert ClimateTheme.read(ClimateThemeTest.class.getClassLoader(), null, day) == ClimateTheme.DAY;
        for (ClimateTheme theme : ClimateTheme.values()) {
            int backdrop = theme == ClimateTheme.DAY ? 0 : 255;
            double panel = luminance(theme.panel, backdrop);
            assert contrast(panel, luminance(theme.text, 0)) > 4.5;
            assert contrast(panel, luminance(theme.status, 0)) > 4.5;
        }
        System.out.println("Climate theme selection and text contrast passed");
    }

    private static double contrast(double a, double b) {
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(int color, int background) {
        double alpha = (color >>> 24) / 255.0;
        return 0.2126 * component(color >> 16, alpha, background)
                + 0.7152 * component(color >> 8, alpha, background)
                + 0.0722 * component(color, alpha, background);
    }

    private static double component(int value, double alpha, int background) {
        double c = ((value & 255) * alpha + background * (1 - alpha)) / 255;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
