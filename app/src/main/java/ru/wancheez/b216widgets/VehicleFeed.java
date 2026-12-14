package ru.wancheez.b216widgets;

import android.content.ContentProviderClient;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.DoubleConsumer;
import ru.wancheez.b216widgets.VehicleReadings.Signal;

/** One read-only feed per launcher process. Mask changes are coalesced during scrolling. */
final class VehicleFeed {
    static final String ACTION = "ru.wancheez.b216widgets.READINGS_V1";
    static final int VALUE = IBinder.FIRST_CALL_TRANSACTION;
    static final int RENEW_MS = 15_000;
    private static VehicleFeed instance;

    static Runnable subscribe(Context context, Signal signal, DoubleConsumer consumer) {
        if (instance == null) instance = new VehicleFeed(context.getApplicationContext());
        // A brief detach can expire a value without changing the transport mask.
        if ((instance.active & ~instance.cache.mask() & signal.bit) != 0 && instance.cache.expired(signal))
            instance.refreshMask |= signal.bit;
        return instance.cache.subscribe(signal, consumer);
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor io = Executors.newSingleThreadExecutor();
    private final VehicleReadings cache = new VehicleReadings(SystemClock::elapsedRealtime, this::schedule);
    private final Runnable sync = this::sync;
    private final Runnable renew = this::renew;
    private Receiver current;
    private int active, refreshMask;

    private VehicleFeed(Context app) { this.app = app; }

    private void schedule() {
        main.removeCallbacks(sync);
        main.postDelayed(sync, 180);
    }

    private void sync() {
        int mask = cache.mask();
        boolean refresh = (refreshMask & mask) != 0;
        refreshMask = 0;
        if (active == mask && !refresh) return;
        main.removeCallbacks(renew);
        Receiver previous = current;
        if (previous != null) main.removeCallbacks(previous.timeout);
        if (active == mask) {
            renew();
            return;
        }
        active = mask;
        current = mask == 0 ? null : new Receiver();
        if (mask == 0) send(previous, 0);
        else renew();
    }

    private void renew() {
        if (current == null) return;
        current.awaitSnapshot(active);
        send(current, active);
        main.postDelayed(renew, RENEW_MS);
    }

    private void send(Receiver receiver, int mask) {
        io.execute(() -> {
            Bundle extras = new Bundle();
            extras.putBinder("callback", receiver);
            extras.putInt("mask", mask);
            Intent intent = new Intent(ACTION).setPackage(NativeControls.VEHICLE).putExtras(extras);
            try {
                if (mask == 0) {
                    app.sendBroadcast(intent);
                    return;
                }
                receiver.uid = app.getPackageManager().getApplicationInfo(NativeControls.VEHICLE, 0).uid;
                try (ContentProviderClient client = app.getContentResolver()
                        .acquireUnstableContentProviderClient(NativeControls.VEHICLE + ".androidx-startup")) {
                    if (client == null) throw new IllegalStateException("VehicleCenter unavailable");
                    app.sendBroadcast(intent);
                }
            } catch (Exception failure) {
                NativeSurfaceHost.log("readings: " + failure.getClass().getSimpleName());
                main.post(() -> {
                    if (receiver != current) return;
                    for (Signal signal : Signal.values()) cache.publish(signal, Double.NaN);
                });
            }
        });
    }

    private final class Receiver extends Binder {
        volatile int uid = -1;
        private int pending;
        private final Runnable timeout = () -> {
            if (current != this) return;
            for (Signal signal : Signal.values())
                if ((pending & signal.bit) != 0) cache.publish(signal, Double.NaN);
        };

        void awaitSnapshot(int mask) {
            pending = mask;
            main.postDelayed(timeout, 5000);
        }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            if (code != VALUE || Binder.getCallingUid() != uid) return false;
            data.enforceInterface(ACTION);
            int bit = data.readInt();
            double value = data.readDouble();
            main.post(() -> {
                if (current != this) return;
                pending &= ~bit;
                if (pending == 0) main.removeCallbacks(timeout);
                for (Signal signal : Signal.values())
                    if (signal.bit == bit) cache.publish(signal, signal.decode(value));
            });
            return true;
        }
    }
}
