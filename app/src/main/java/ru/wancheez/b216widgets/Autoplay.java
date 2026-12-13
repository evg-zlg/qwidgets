package ru.wancheez.b216widgets;

/** One opportunity per boot or screen-off/on cycle. All times use elapsedRealtime. */
final class Autoplay {
    private boolean asleep;
    private boolean previous;
    private long since = -1;

    void boot(int boot, int handled, boolean interactive, boolean playing, long now) {
        asleep = !interactive;
        if (boot >= 0 && boot != handled && interactive) begin(playing, now);
    }

    void sleep() {
        asleep = true;
        cancel();
    }

    boolean wake(boolean playing, long now) {
        if (!asleep) return false;
        asleep = false;
        begin(playing, now);
        return true;
    }

    private void begin(boolean playing, long now) {
        previous = playing;
        since = now;
    }

    void cancel() { since = -1; }

    long remaining(MusicOptions options, long now) {
        if (since < 0 || !options.enabled(previous)) return -1;
        return Math.max(0, since + options.seconds * 1000L - now);
    }
}
