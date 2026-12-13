package ru.wancheez.b216widgets;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

final class Navigation {
    static final String CARD = "com.tinnove.outgoingcard.sdk.business.ServiceAreaCard.TBTCard.view.StateCardView";
    static final String SEARCH = "search", HOME = "home", WORK = "work", OPEN = "open";

    static String command(String id) {
        switch (id) {
            case "search_tv": return SEARCH;
            case "img_home": return HOME;
            case "img_folder": return WORK;
            case "img_address": return OPEN;
            default: return null;
        }
    }

    static final class Point {
        final double lat, lon;
        Point(double lat, double lon) {
            if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) throw new IllegalArgumentException();
            this.lat = lat;
            this.lon = lon;
        }

        static Point parse(String pair) {
            if (pair == null) return null;
            String[] parts = pair.split(",", -1);
            if (parts.length != 2) return null;
            try {
                return new Point(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]));
            } catch (IllegalArgumentException invalid) {
                return null;
            }
        }

        String coordinates() { return lat + "," + lon; }
    }

    enum Maps {
        GIS("2ГИС", "ru.dublgis.dgismobile"),
        MAPS("Яндекс Карты", "ru.yandex.yandexmaps"),
        NAVI("Яндекс Навигатор", "ru.yandex.yandexnavi");

        final String label, pkg;
        Maps(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }

        static Maps find(String pkg) {
            for (Maps app : values()) if (app.pkg.equals(pkg)) return app;
            return null;
        }

        String search(String text) {
            String query = URLEncoder.encode(text.trim(), StandardCharsets.UTF_8).replace("+", "%20");
            switch (this) {
                case GIS: return "geo:0,0?q=" + query;
                case MAPS: return "yandexmaps://maps.yandex.ru/?text=" + query;
                case NAVI: return "yandexnavi://map_search?text=" + query;
                default: throw new AssertionError();
            }
        }

        String route(Point p) {
            switch (this) {
                case GIS: return "dgis://2gis.ru/routeSearch/rsType/car/to/" + p.lon + "," + p.lat;
                case MAPS: return "yandexmaps://maps.yandex.ru/?rtext=~" + p.coordinates() + "&rtt=auto";
                case NAVI: return "yandexnavi://build_route_on_map?lat_to=" + p.lat + "&lon_to=" + p.lon;
                default: throw new AssertionError();
            }
        }
    }
}
