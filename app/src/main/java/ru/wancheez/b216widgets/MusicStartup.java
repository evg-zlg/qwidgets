package ru.wancheez.b216widgets;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

final class MusicStartup extends BroadcastReceiver {
    interface SourceCheck { boolean allowed() throws ReflectiveOperationException; }

    private final Context app;
    private final SharedPreferences prefs;
    private final StockPlayback player;
    private final SourceCheck source;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor reads = Executors.newSingleThreadExecutor();
    private final Autoplay cycle = new Autoplay();
    private final Runnable launch = this::launch;
    private boolean sleeping;
    private int revision;

    MusicStartup(Context app, SharedPreferences prefs, StockPlayback player, SourceCheck source) {
        this.app = app;
        this.prefs = prefs;
        this.player = player;
        this.source = source;
    }

    void install() {
        int boot = Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        sleeping = !interactive();
        int handled = prefs.getInt("boot", -1);
        cycle.boot(boot, handled, !sleeping, wasPlaying(), SystemClock.elapsedRealtime());
        if (boot >= 0 && boot != handled && !sleeping) state(false);
        if (!sleeping) player.syncPlaying();
        if (boot >= 0) prefs.edit().putInt("boot", boot).apply();
        IntentFilter events = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        events.addAction(Intent.ACTION_SCREEN_ON);
        events.addAction(Intent.ACTION_SHUTDOWN);
        app.registerReceiver(this, events, Context.RECEIVER_NOT_EXPORTED);
        app.getContentResolver().registerContentObserver(MusicProvider.URI, false, new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) { refresh(); }
        });
        refresh();
    }

    private boolean interactive() { return app.getSystemService(PowerManager.class).isInteractive(); }
    private boolean wasPlaying() { return prefs.getBoolean("playing", false); }

    void state(boolean playing) {
        if (sleeping) return; // Ignore session teardown while Android goes to sleep.
        if (playing != wasPlaying()) prefs.edit().putBoolean("playing", playing).apply();
    }

    void cancel() {
        cycle.cancel();
        main.removeCallbacks(launch);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
            sleeping = false;
            if (cycle.wake(wasPlaying(), SystemClock.elapsedRealtime())) {
                state(false);
                player.syncPlaying();
                refresh();
            }
        } else {
            sleeping = true;
            cycle.sleep();
            player.cancel();
        }
    }

    private void refresh() {
        main.removeCallbacks(launch);
        int request = ++revision;
        reads.execute(() -> {
            try {
                MusicOptions options = MusicProvider.read(app);
                main.post(() -> {
                    if (request != revision) return;
                    player.options = options;
                    long delay = cycle.remaining(options, SystemClock.elapsedRealtime());
                    if (delay < 0) {
                        cancel();
                        return;
                    }
                    StockPlayback.log("autoplay scheduled " + delay + " ms");
                    main.postDelayed(launch, delay);
                });
            } catch (RuntimeException failure) {
                main.post(() -> { if (request == revision) cancel(); });
                StockPlayback.log("settings unavailable " + failure.getClass().getSimpleName());
            }
        });
    }

    private void launch() {
        cancel();
        try {
            AudioManager audio = app.getSystemService(AudioManager.class);
            if (!interactive() || audio.isMusicActive() || audio.getMode() != AudioManager.MODE_NORMAL
                    || !source.allowed()) {
                StockPlayback.log("autoplay skipped: busy or native source");
                return;
            }
            player.autoplay();
        } catch (Exception | LinkageError failure) {
            StockPlayback.log("autoplay unavailable " + failure.getClass().getSimpleName());
        }
    }
}
