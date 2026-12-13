package ru.wancheez.b216widgets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class MediaPackages {
    static final String YANDEX_MUSIC = "ru.yandex.music";
    static final String YANDEX_RADIO = "ru.yandex.mobile.fmradio";
    static final String SPOTIFY = "com.spotify.music";
    static final String LITE = "YandexMusicLite.KorenskoyR";
    static final List<String> PLAYERS = List.of(SPOTIFY, LITE, YANDEX_MUSIC, YANDEX_RADIO);
    private static final List<String> START_ORDER = List.of(SPOTIFY, LITE, YANDEX_MUSIC);
    private static final String[] ADDITIONS = {YANDEX_MUSIC, YANDEX_RADIO, SPOTIFY, LITE};

    static String label(String pkg) {
        if (SPOTIFY.equals(pkg)) return "Spotify";
        if (LITE.equals(pkg)) return "Я Lite";
        if (YANDEX_MUSIC.equals(pkg)) return "Я";
        if (YANDEX_RADIO.equals(pkg)) return "Я Радио";
        throw new IllegalArgumentException(pkg);
    }

    static String choose(String last, List<String> available) {
        if (last != null && PLAYERS.contains(last) && available.contains(last)) return last;
        for (String pkg : START_ORDER) if (available.contains(pkg)) return pkg;
        return null;
    }

    static String[] extend(String[] original) {
        List<String> packages = new ArrayList<>(Arrays.asList(original));
        for (String name : ADDITIONS) {
            if (!packages.contains(name)) packages.add(name);
        }
        return packages.size() == original.length ? original : packages.toArray(new String[0]);
    }
}
