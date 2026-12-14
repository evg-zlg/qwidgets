package ru.wancheez.b216widgets;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import de.robv.android.xposed.XposedHelpers;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.DoubleConsumer;

/** Read-only query to the stock VehicleCenter process. */
final class CabinTemperature {
    private static final String ACTION = "ru.wancheez.b216widgets.READ_CABIN_TEMPERATURE";
    private static final int RESPONSE = 1;
    // B216 VirtualCarHvacManager.ID_INOUT_AIR_TEMP, cabin zone.
    private static final int AIR_TEMPERATURE = 0x38600112;
    private static final int CABIN_AREA = 1;
    private static final ExecutorService READER = Executors.newSingleThreadExecutor();

    static void request(Context context, Handler main, DoubleConsumer callback) {
        request(context, main, false, callback);
    }

    static void request(Context context, Handler main, boolean rain, DoubleConsumer callback) {
        READER.execute(() -> {
            try (android.content.ContentProviderClient client = context.getContentResolver()
                    .acquireUnstableContentProviderClient(NativeControls.VEHICLE + ".androidx-startup")) {
                if (client != null) {
                    context.sendOrderedBroadcast(new Intent(ACTION).putExtra("rain", rain).setPackage(NativeControls.VEHICLE),
                            null, new BroadcastReceiver() {
                                @Override public void onReceive(Context ignored, Intent intent) {
                                    if (getResultCode() != RESPONSE) {
                                        NativeSurfaceHost.log("cabin: no response from VehicleCenter receiver");
                                    }
                                    callback.accept(CabinReading.decode(getResultData()));
                                }
                            }, main, 0, null, null);
                    return;
                }
                NativeSurfaceHost.log("cabin: VehicleCenter startup provider unavailable");
            } catch (RuntimeException failure) {
                NativeSurfaceHost.log("cabin request: " + failure.getClass().getSimpleName());
            }
            main.post(() -> callback.accept(Double.NaN));
        });
    }

    static void register(Context app, Handler main) {
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!ACTION.equals(intent.getAction()) || !isOrderedBroadcast()) return;
                PendingResult result = goAsync();
                READER.execute(() -> {
                    try {
                        result.setResultCode(RESPONSE);
                        Object reading = readCabin(app, intent.getBooleanExtra("rain", false));
                        double value = CabinReading.decode(reading);
                        if (Double.isFinite(value)) {
                            result.setResultData(Double.toString(value));
                        } else {
                            NativeSurfaceHost.log("cabin: unusable reading ("
                                    + (reading == null ? "null" : reading.getClass().getSimpleName()) + ")");
                        }
                    } catch (Exception | LinkageError failure) {
                        NativeSurfaceHost.log("cabin read: " + failure.getClass().getSimpleName());
                    } finally {
                        result.finish();
                    }
                });
            }
        }, new IntentFilter(ACTION), NativeSurfaceHost.PERMISSION, main, Context.RECEIVER_EXPORTED);
    }

    private static Object readCabin(Context app, boolean rain) throws ClassNotFoundException {
        Class<?> type = app.getClassLoader().loadClass("com.openos.virtualcar.VirtualCar");
        Object car = XposedHelpers.callStaticMethod(type, "createVirtualCar");
        if (car == null) return null;
        Object properties = XposedHelpers.callMethod(car, "getVirtualCarManager", "virtualcar_property_service");
        if (properties == null) return null;
        return XposedHelpers.callMethod(properties, "getValue", rain ? 0x31400356 : AIR_TEMPERATURE, rain ? 0 : CABIN_AREA);
    }
}
