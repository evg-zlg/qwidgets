package ru.wancheez.b216widgets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MediaPackagesTest {
    public static class Pkg {
        private final String name;
        private final int type;
        Pkg(String name, int type) { this.name = name; this.type = type; }
        public String getPackageName() { return name; }
        public int getSourceType() { return type; }
    }

    public static final class Other extends Pkg {
        public Other(String name) { super(name, 42); }
    }

    private static void wakeList() throws ReflectiveOperationException {
        Pkg[] stock = {new Pkg("com.tinnove.qqmusic", 1), new Pkg("media", 2),
                new Pkg("media", 3), new Pkg(MediaPackages.SPOTIFY, 7), new Other(MediaPackages.LITE)};
        Pkg[] result = (Pkg[]) MediaPackages.extendSessions(stock, Other.class);
        if (result.length != stock.length + 3) throw new AssertionError("Wrong wake list size");
        for (int i = 0; i < stock.length; i++)
            if (result[i] != stock[i]) throw new AssertionError("Native entry changed");
        for (String player : MediaPackages.PLAYERS) {
            long matches = Arrays.stream(result).filter(pkg -> player.equals(pkg.getPackageName())
                    && pkg.getSourceType() == 42).count();
            if (matches != 1) throw new AssertionError("Wake match " + player);
        }
        if (MediaPackages.extendSessions(result, Other.class) != result)
            throw new AssertionError("Repeated wake extension");
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        wakeList();
        String[] original = args.length == 0
                ? new String[] {"com.tinnove.mediacenter", "com.spotify.music"} : args;
        List<String> expected = new ArrayList<>(Arrays.asList(original));
        for (String name : List.of("ru.yandex.music", "ru.yandex.mobile.fmradio",
                "com.spotify.music", "YandexMusicLite.KorenskoyR")) {
            if (!expected.contains(name)) expected.add(name);
        }
        String[] result = MediaPackages.extend(original);
        if (!expected.equals(Arrays.asList(result))) throw new AssertionError(Arrays.toString(result));
        if (MediaPackages.extend(result) != result) throw new AssertionError("Repeated extension");
        List<String> all = List.of("ru.yandex.music", "YandexMusicLite.KorenskoyR", "com.spotify.music");
        check("com.spotify.music", null, all);
        check("ru.yandex.music", "ru.yandex.music", all);
        check("YandexMusicLite.KorenskoyR", "com.spotify.music", all.subList(0, 2));
        check("ru.yandex.music", null, all.subList(0, 1));
        check(null, "unrelated", List.of("unrelated", "ru.yandex.mobile.fmradio"));
        check("ru.yandex.mobile.fmradio", "ru.yandex.mobile.fmradio", MediaPackages.PLAYERS);
        check("com.spotify.music", null, MediaPackages.PLAYERS);
        if (!MediaPackages.PLAYERS.equals(List.of("com.spotify.music", "YandexMusicLite.KorenskoyR",
                "ru.yandex.music", "ru.yandex.mobile.fmradio"))) throw new AssertionError("Source order");
        List<String> labels = new ArrayList<>();
        for (String id : MediaPackages.PLAYERS) labels.add(MediaPackages.label(id));
        if (!labels.equals(List.of("Spotify", "Я Lite", "Я", "Я Радио"))) throw new AssertionError(labels);
        for (SkipPress.Direction direction : SkipPress.Direction.values()) {
            SkipPress press = new SkipPress(direction, "session", 30, 50, 8);
            press.move(33, 54, 1);
            if (press.direction != direction || !press.matches("session") || press.matches("other"))
                throw new AssertionError("Wrong target for " + direction);
            press.move(40, 50, 1);
            press.move(30, 50, 1);
            if (press.matches("session")) throw new AssertionError("Drag " + direction);
            press = new SkipPress(direction, "session", 30, 50, 8);
            press.move(30, 50, 2);
            if (press.matches("session")) throw new AssertionError("Multi-touch " + direction);
        }
        System.out.println("MediaPackagesTest passed: " + original.length + " -> " + result.length);
    }
    private static void check(String expected, String last, List<String> installed) {
        String actual = MediaPackages.choose(last, installed);
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("Selected " + actual);
    }
}
