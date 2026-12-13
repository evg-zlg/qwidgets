package ru.wancheez.b216widgets;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;

/** Finds a nearby city using the offline HFLabs city extract. */
final class WeatherCities {
    private static final double MAX_KM = 25;
    private static final double EARTH_RADIUS_KM = 6371;

    static String nearest(Reader input, double latitude, double longitude) throws IOException {
        BufferedReader lines = new BufferedReader(input);
        double lat = Math.toRadians(latitude);
        double lon = Math.toRadians(longitude);
        String best = "";
        double nearest = MAX_KM;
        String line;
        while ((line = lines.readLine()) != null) {
            String[] fields = line.split("\t", 3);
            double cityLat = Math.toRadians(Double.parseDouble(fields[0]));
            double cityLon = Math.toRadians(Double.parseDouble(fields[1]));
            double north = Math.sin((cityLat - lat) / 2);
            double east = Math.sin((cityLon - lon) / 2);
            double arc = north * north + Math.cos(lat) * Math.cos(cityLat) * east * east;
            double distance = 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(Math.min(1, arc)));
            if (distance < nearest) {
                nearest = distance;
                best = fields[2];
            }
        }
        return best;
    }
}
