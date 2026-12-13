package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.widget.Toast;
import de.robv.android.xposed.XposedBridge;
import java.util.ArrayList;
import java.util.List;

final class StockPlayback {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context app;
    private final SharedPreferences prefs;
    private final MediaSessionManager manager;
    private int generation;
    private MediaController tracked;
    private final MediaController.Callback changes = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            if (tracked != null && state != null) state(tracked.getPackageName(), state.getState());
        }

        @Override public void onSessionDestroyed() {
            if (tracked != null) {
                state(tracked.getPackageName(), PlaybackState.STATE_STOPPED);
                tracked = null;
            }
        }
    };
    MusicOptions options = MusicOptions.DEFAULT;
    private MusicStartup startup;

    StockPlayback(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("b216_stock_music", Context.MODE_PRIVATE);
        manager = app.getSystemService(MediaSessionManager.class);
    }

    List<String> available() {
        List<String> result = new ArrayList<>();
        for (String pkg : MediaPackages.PLAYERS) {
            if (app.getPackageManager().getLaunchIntentForPackage(pkg) != null) result.add(pkg);
        }
        return result;
    }

    void installStartup(MusicStartup.SourceCheck source) {
        if (startup != null) return;
        startup = new MusicStartup(app, prefs, this, source);
        startup.install();
    }

    void syncPlaying() {
        try {
            for (MediaController session : manager.getActiveSessions(null)) {
                PlaybackState status = session.getPlaybackState();
                if (status != null && status.getState() == PlaybackState.STATE_PLAYING) {
                    state(session.getPackageName(), status.getState());
                    return;
                }
            }
        } catch (RuntimeException failure) {
            log("session snapshot unavailable " + failure.getClass().getSimpleName());
        }
    }

    private void track(String pkg) {
        try {
            if (tracked != null && pkg.equals(tracked.getPackageName()) && playing(tracked)) return;
            for (MediaController session : manager.getActiveSessions(null)) {
                if (!pkg.equals(session.getPackageName()) || !playing(session)) continue;
                if (tracked != null && tracked.getSessionToken().equals(session.getSessionToken())) return;
                if (tracked != null) tracked.unregisterCallback(changes);
                tracked = session;
                tracked.registerCallback(changes, main);
                return;
            }
        } catch (RuntimeException failure) {
            log("session tracking unavailable " + failure.getClass().getSimpleName());
        }
    }

    void state(String pkg, int state) {
        if (pkg == null) return;
        boolean supported = MediaPackages.PLAYERS.contains(pkg);
        if (state == PlaybackState.STATE_PLAYING) {
            if (supported) track(pkg);
            if (supported && !pkg.equals(prefs.getString("last", null)))
                prefs.edit().putString("last", pkg).apply();
            if (startup != null) {
                startup.cancel();
                startup.state(supported);
            }
        } else if (startup != null && pkg.equals(prefs.getString("last", null))
                && (state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_STOPPED)) {
            startup.state(false);
        }
    }

    private String preferred() {
        return options.choose(prefs.getString("last", null), available());
    }

    // Never open an activity or queue retries on an unattended launch.
    void autoplay() {
        String pkg = preferred();
        if (pkg == null) return;
        MediaController session = find(pkg, false);
        if (session != null) {
            if (playing(session)) return;
            session.getTransportControls().play();
            log("autoplay session " + pkg);
        } else {
            log("autoplay media button " + pkg + " sent=" + sendPlay(pkg));
        }
    }

    private static boolean playing(MediaController session) {
        PlaybackState state = session.getPlaybackState();
        return state != null && (state.getState() == PlaybackState.STATE_PLAYING
                || state.getState() == PlaybackState.STATE_BUFFERING
                || state.getState() == PlaybackState.STATE_CONNECTING);
    }

    private MediaController find(String pkg, boolean explicit) {
        MediaController found = null;
        for (MediaController session : manager.getActiveSessions(null)) {
            if (playing(session) && (!explicit || pkg.equals(session.getPackageName()))) return session;
            if (pkg.equals(session.getPackageName()) && found == null) found = session;
        }
        return found;
    }

    boolean start(String requested) {
        try {
            cancel();
            String pkg = requested != null ? requested : preferred();
            if (pkg == null) return false;
            int id = ++generation;
            MediaController session = find(pkg, requested != null);
            if (session != null && playing(session)) return requested != null;
            if (session != null) {
                session.getTransportControls().play();
                log("resume " + pkg);
            } else if (sendPlay(pkg)) {
                log("media button " + pkg);
                main.postDelayed(() -> retry(pkg, id, true, requested != null), 1800);
            } else {
                open(pkg, id, requested != null);
            }
            return true;
        } catch (RuntimeException failure) {
            log("play failed " + failure.getClass().getSimpleName());
            return false;
        }
    }

    void skip(MediaController session, SkipPress.Direction direction) {
        cancel();
        boolean next = direction == SkipPress.Direction.NEXT;
        String command = next ? "next" : "previous";
        long action = next ? PlaybackState.ACTION_SKIP_TO_NEXT : PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        try {
            PlaybackState state = session.getPlaybackState();
            if (state != null && (state.getActions() & action) != 0) {
                if (next) session.getTransportControls().skipToNext();
                else session.getTransportControls().skipToPrevious();
                log(command + " " + session.getPackageName());
                return;
            }
            // Some players handle a media key without advertising the transport action.
            int key = next ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            boolean accepted = session.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            session.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            log(command + " key " + session.getPackageName() + " accepted=" + accepted);
        } catch (RuntimeException failure) {
            log(command + " failed " + failure.getClass().getSimpleName());
        }
    }

    private boolean sendPlay(String pkg) {
        Intent button = new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg);
        for (ResolveInfo receiver : app.getPackageManager().queryBroadcastReceivers(button, 0)) {
            android.content.pm.ActivityInfo info = receiver.activityInfo;
            if (info == null || !info.exported || !info.enabled || !pkg.equals(info.packageName)) continue;
            button.setClassName(pkg, info.name);
            try {
                for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    app.sendBroadcast(button.putExtra(Intent.EXTRA_KEY_EVENT,
                            new KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)));
                }
                return true;
            } catch (SecurityException unavailable) {
                log("receiver unavailable");
            }
        }
        return false;
    }

    private void open(String pkg, int id, boolean explicit) {
        Intent intent = app.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            Toast.makeText(app, "Плеер недоступен", Toast.LENGTH_SHORT).show();
            return;
        }
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        log("opened " + pkg);
        for (int delay : new int[]{500, 1400, 3000, 5500}) {
            main.postDelayed(() -> retry(pkg, id, false, explicit), delay);
        }
    }

    private void retry(String pkg, int id, boolean allowOpen, boolean explicit) {
        if (id != generation) return;
        try {
            MediaController session = find(pkg, explicit);
            if (session != null) {
                generation++;
                if (!playing(session)) session.getTransportControls().play();
            } else if (allowOpen) {
                open(pkg, id, explicit);
            }
        } catch (RuntimeException failure) {
            generation++;
            log("retry failed " + failure.getClass().getSimpleName());
        }
    }

    void cancel() {
        generation++;
        if (startup != null) startup.cancel();
    }

    static void log(String message) { XposedBridge.log("B216StockPlayer: " + message); }
}
