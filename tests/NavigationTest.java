package ru.wancheez.b216widgets;

import ru.wancheez.b216widgets.Navigation.Maps;
import ru.wancheez.b216widgets.Navigation.Point;

public final class NavigationTest {
    public static void main(String[] args) {
        assert Navigation.command("search_tv").equals(Navigation.SEARCH);
        assert Navigation.command("img_home").equals(Navigation.HOME);
        assert Navigation.command("img_folder").equals(Navigation.WORK);
        assert Navigation.command("img_address").equals(Navigation.OPEN);
        assert Navigation.command("iv_navi_change") == null;
        assert Navigation.command("cancel_button") == null;
        for (String invalid : new String[]{null, "", "1", "1,2,3", "91,0", "0,-181", "NaN,42", "1,Infinity"})
            assert Point.parse(invalid) == null;
        Point place = Point.parse("55.75,37.61");
        assert place != null && place.coordinates().equals("55.75,37.61");
        assert Point.parse("-90,180") != null;
        assert Maps.GIS.route(place).equals("dgis://2gis.ru/routeSearch/rsType/car/to/37.61,55.75");
        assert Maps.MAPS.route(place).equals("yandexmaps://maps.yandex.ru/?rtext=~55.75,37.61&rtt=auto");
        assert Maps.NAVI.route(place).equals("yandexnavi://build_route_on_map?lat_to=55.75&lon_to=37.61");
        assert Maps.find("com.autonavi") == null;
        assert Maps.find(null) == null;
        for (Maps app : Maps.values()) {
            assert Maps.find(app.pkg) == app;
            assert app.search(" Я & +# ").endsWith("%D0%AF%20%26%20%2B%23");
        }
        System.out.println("Navigation commands, destinations and links passed");
    }
}
