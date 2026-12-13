package ru.wancheez.b216widgets;

import java.util.List;

final class MusicOptions {
    static final int OFF = 0, RESUME = 1, ALWAYS = 2;
    static final int MAX_DELAY = 180, DEFAULT_DELAY = 10;
    static final MusicOptions DEFAULT = new MusicOptions("", OFF, DEFAULT_DELAY);
    final String preferred;
    final int mode, seconds;

    MusicOptions(String preferred, int mode, int seconds) {
        this.preferred = preferred != null && MediaPackages.PLAYERS.contains(preferred) ? preferred : "";
        this.mode = mode == ALWAYS || mode == RESUME ? mode : OFF;
        this.seconds = Math.max(0, Math.min(MAX_DELAY, seconds));
    }

    boolean enabled(boolean wasPlaying) {
        return mode == ALWAYS || (mode == RESUME && wasPlaying);
    }

    String choose(String last, List<String> available) {
        if (!preferred.isEmpty() && available.contains(preferred)) return preferred;
        return MediaPackages.choose(last, available);
    }
}
