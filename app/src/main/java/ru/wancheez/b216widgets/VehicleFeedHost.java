package ru.wancheez.b216widgets;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import ru.wancheez.b216widgets.VehicleReadings.Signal;

/** Runs in the pinned VehicleCenter process. All subscription changes and reads are serialized. */
final class VehicleFeedHost extends BroadcastReceiver {
    private final Handler worker;
    private final EnumMap<Signal, Watch> watches = new EnumMap<>(Signal.class);
    private final Runnable expire = this::close;
    private IBinder client;
    private Object properties;

    static void register(Context app) {
        HandlerThread thread = new HandlerThread("QWidgets-readings");
        thread.start();
        Handler worker = new Handler(thread.getLooper());
        app.registerReceiver(new VehicleFeedHost(worker), new IntentFilter(VehicleFeed.ACTION),
                NativeSurfaceHost.PERMISSION, worker, Context.RECEIVER_EXPORTED);
    }

    private VehicleFeedHost(Handler worker) { this.worker = worker; }

    @Override public void onReceive(Context app, Intent intent) {
        if (!VehicleFeed.ACTION.equals(intent.getAction())) return;
        Bundle extras = intent.getExtras();
        if (extras == null) return;
        IBinder callback = extras.getBinder("callback");
        if (callback == null) return;
        int mask = extras.getInt("mask");
        if (mask == 0) {
            if (callback.equals(client)) close();
            return;
        }
        client = callback;
        worker.removeCallbacks(expire);
        // Release listeners even if the launcher dies without sending an unsubscribe.
        worker.postDelayed(expire, 2L * VehicleFeed.RENEW_MS);
        if (properties == null) {
            try {
                Class<?> type = app.getClassLoader().loadClass("com.openos.virtualcar.VirtualCar");
                Object car = XposedHelpers.callStaticMethod(type, "createVirtualCar");
                if (car != null) properties = XposedHelpers.callMethod(car, "getVirtualCarManager",
                        "virtualcar_property_service");
            } catch (Exception | LinkageError failure) {
                NativeSurfaceHost.log("VirtualCar unavailable: " + failure.getClass().getSimpleName());
            }
        }
        for (Signal signal : Signal.values()) {
            Watch watch = watches.get(signal);
            if ((mask & signal.bit) == 0) {
                if (watch != null) watches.remove(signal).stop();
                continue;
            }
            if (watch == null) {
                watch = new Watch(signal);
                watches.put(signal, watch);
            }
            if (properties != null && watch.listener == null) watch.listen(app.getClassLoader());
            watch.run();
            if (client == null) return;
        }
    }

    private void close() {
        worker.removeCallbacks(expire);
        for (Watch watch : watches.values()) watch.stop();
        watches.clear();
        client = null;
        properties = null;
    }

    private final class Watch implements Runnable {
        final Signal signal;
        final int[] ids;
        Object listener;

        Watch(Signal signal) {
            this.signal = signal;
            ids = new int[]{signal.property};
        }

        void listen(ClassLoader loader) {
            try {
                Class<?> callback = loader.loadClass("com.openos.virtualcar.VirtualCarPropertyCallBack");
                listener = Proxy.newProxyInstance(loader, new Class<?>[]{callback}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "hashCode": return System.identityHashCode(proxy);
                        case "equals": return proxy == args[0];
                        case "toString": return "QWidgets-" + signal;
                        case "onCallBack":
                            // Re-read the exact area. Some properties share an ID across zones.
                            worker.post(() -> {
                                if (listener == proxy && !worker.hasCallbacks(this)) worker.postDelayed(this, 100);
                            });
                            return null;
                        default: return null;
                    }
                });
                XposedHelpers.callMethod(properties, "register", ids, listener);
            } catch (Exception | LinkageError failure) {
                NativeSurfaceHost.log("polling " + signal + ": " + failure.getClass().getSimpleName());
                stop();
            }
        }

        @Override public void run() {
            worker.removeCallbacks(this);
            if (client == null || watches.get(signal) != this) return;
            double value = Double.NaN;
            if (properties != null) {
                try {
                    Object raw = XposedHelpers.callMethod(properties, "getValue", signal.property, signal.area);
                    // Both clock fields share a property. Publish one coherent duration to the grid.
                    value = signal == Signal.DURATION ? Signal.duration(raw,
                            XposedHelpers.callMethod(properties, "getValue", signal.property, 1)) : signal.decode(raw);
                } catch (RuntimeException | LinkageError failure) {
                    NativeSurfaceHost.log("read " + signal + ": " + failure.getClass().getSimpleName());
                }
            }
            Parcel data = Parcel.obtain();
            try {
                data.writeInterfaceToken(VehicleFeed.ACTION);
                data.writeInt(signal.bit);
                data.writeDouble(value);
                if (!client.transact(VehicleFeed.VALUE, data, null, IBinder.FLAG_ONEWAY)) close();
            } catch (RemoteException dead) {
                close();
            } finally {
                data.recycle();
            }
            if (client != null && listener == null && properties != null)
                worker.postDelayed(this, signal.pollMs);
        }

        void stop() {
            worker.removeCallbacks(this);
            if (listener == null) return;
            try {
                XposedHelpers.callMethod(properties, "unRegister", ids, listener);
            } catch (RuntimeException | LinkageError failure) {
                NativeSurfaceHost.log("unsubscribe " + signal + ": " + failure.getClass().getSimpleName());
            } finally {
                listener = null;
            }
        }
    }
}
