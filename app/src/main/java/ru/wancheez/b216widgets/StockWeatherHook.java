package ru.wancheez.b216widgets;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.IdentityHashMap;

final class StockWeatherHook {
    private static final String UI = "com.tinnove.miniapp.ui.ue.weather.";
    private static final String BEANS = "com.tinnove.miniapp.libs.bean.";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Object, Session> sessions = new IdentityHashMap<>();
    private final Method binding, weatherView, noData, noLocation, setCurrent, show, manager, permission;
    private final Constructor<?> constructor;
    private Object rendering;
    private long retryAfter;

    static void install(ClassLoader loader) {
        try {
            new StockWeatherHook(loader);
            log("direct Open-Meteo hooks ready");
        } catch (Exception | LinkageError failure) {
            log("setup failed " + failure.getClass().getSimpleName());
        }
    }

    private StockWeatherHook(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> card = loader.loadClass(UI + "WeatherCardUE");
        Class<?> weather = loader.loadClass(BEANS + "Weather");
        Class<?> permissions = loader.loadClass("com.openos.permission.PermissionManager");
        manager = permissions.getMethod("getInstance");
        permission = permissions.getMethod("hasPermission", int.class);
        binding = card.getMethod("getBinding");
        weatherView = binding.getReturnType().getMethod("getWeatherView");
        noData = binding.getReturnType().getMethod("getNoDataView");
        noLocation = binding.getReturnType().getMethod("getNoLocationView");
        setCurrent = card.getMethod("setCurrentWeather", weather);
        show = card.getMethod("setWeatherUI", weather);
        Class<?>[] types = new Class<?>[22];
        Arrays.fill(types, String.class);
        types[2] = int.class;
        types[20] = List.class;
        constructor = weather.getConstructor(types);

        Method fetch = card.getDeclaredMethod("fetchData");
        Method local = card.getDeclaredMethod("fetchDataByLocal");
        Method attach = card.getDeclaredMethod("onViewAttachedToWindow", View.class);
        Method detach = card.getDeclaredMethod("onViewDetachedFromWindow", View.class);

        // setWeatherUI synchronously saves its argument to the OEM database.
        XposedBridge.hookMethod(card.getMethod("putWeatherData", weather), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (rendering != null && rendering == p.args[0]) p.setResult(null);
            }
        });
        XposedBridge.hookMethod(detach, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                cancel(p.thisObject);
            }
        });
        XposedBridge.hookMethod(attach, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (!p.hasThrowable()) enqueue(p.thisObject);
            }
        });
        // The launcher also calls fetchDataByLocal before attachment. Never let its
        // persisted weather replace Open-Meteo on startup or a desktop change.
        XC_MethodHook direct = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                p.setResult(null);
                enqueue(p.thisObject);
            }
        };
        XposedBridge.hookMethod(fetch, direct);
        XposedBridge.hookMethod(local, direct);
    }

    private void cancel(Object card) {
        Session previous = sessions.remove(card);
        if (previous != null) main.removeCallbacks(previous);
    }

    private boolean allowed() throws ReflectiveOperationException {
        return (boolean) permission.invoke(manager.invoke(null), 2);
    }

    private void enqueue(Object card) {
        main.post(() -> {
            try {
                Object current = binding.invoke(card);
                View view = current == null ? null : (View) weatherView.invoke(current);
                if (view == null || !view.isAttachedToWindow()) {
                    cancel(card);
                    return;
                }
                Session session = sessions.get(card);
                if (session == null || session.view != view) {
                    cancel(card);
                    session = new Session(card, current, view);
                    sessions.put(card, session);
                }
                session.run();
            } catch (Exception | LinkageError failure) {
                log("binding failed " + failure.getClass().getSimpleName());
            }
        });
    }

    // One scheduled update per attached card. Only load() runs off the main thread.
    private final class Session implements Runnable {
        final Object card, bound;
        final View view;
        boolean loading;
        long displayed;

        Session(Object card, Object bound, View view) {
            this.card = card;
            this.bound = bound;
            this.view = view;
        }

        private boolean active() throws ReflectiveOperationException {
            if (sessions.get(card) != this) return false;
            if (!view.isAttachedToWindow() || binding.invoke(card) != bound) {
                cancel(card);
                return false;
            }
            if (!allowed()) {
                cancel(card);
                empty(true);
                return false;
            }
            return true;
        }

        @Override public void run() {
            try {
                if (!active() || loading) return;
                main.removeCallbacks(this);
                Context app = view.getContext().getApplicationContext();
                loading = true;
                WeatherForecast.NETWORK.execute(() -> load(app));
            } catch (Exception | LinkageError failure) {
                loading = false;
                retry(failure);
            }
        }

        private void load(Context app) {
            WeatherForecast cached = null;
            boolean missingLocation = false;
            long wait = 0;
            try {
                cached = WeatherForecast.cached(app);
                long now = System.currentTimeMillis();
                if (cached == null || !cached.usable(now, WeatherForecast.FRESH_MINUTES)) {
                    wait = retryAfter - SystemClock.elapsedRealtime();
                    if (wait <= 0) {
                        if (cached != null && cached.usable(now, 120)) {
                            WeatherForecast preview = cached;
                            main.post(() -> display(preview, false, false, 0));
                        }
                        if (!allowed()) {
                            main.post(() -> display(null, true, true, 0));
                            return;
                        }
                        cached = WeatherForecast.latest(app, cached);
                        retryAfter = 0;
                    }
                }
            } catch (Exception | LinkageError failure) {
                missingLocation = failure instanceof WeatherForecast.NoLocation;
                wait = StockWeatherData.RETRY_MS;
                // Location can become available immediately after startup.
                if (!missingLocation) retryAfter = SystemClock.elapsedRealtime() + wait;
                log("refresh failed " + failure.getClass().getSimpleName());
            }
            WeatherForecast result = cached;
            boolean location = missingLocation;
            long delay = wait;
            main.post(() -> display(result, true, location, delay));
        }

        private void display(WeatherForecast forecast, boolean done, boolean location, long delay) {
            if (done) loading = false;
            try {
                if (!active()) return;
                long now = System.currentTimeMillis();
                Object[] args = StockWeatherData.arguments(forecast, now);
                if (args == null) {
                    if (done) empty(location);
                } else if (displayed != forecast.updated) {
                    rendering = constructor.newInstance(args);
                    show.invoke(card, rendering);
                    displayed = forecast.updated;
                    log("Open-Meteo displayed");
                }
                if (done) main.postDelayed(this, delay > 0 ? delay : StockWeatherData.nextRefresh(forecast, now));
            } catch (Exception | LinkageError failure) {
                if (done) retry(failure);
            } finally {
                rendering = null;
            }
        }

        private void empty(boolean location) throws ReflectiveOperationException {
            displayed = 0;
            setCurrent.invoke(card, (Object) null);
            view.setVisibility(View.GONE);
            ((View) noLocation.invoke(bound)).setVisibility(location ? View.VISIBLE : View.GONE);
            ((View) noData.invoke(bound)).setVisibility(location ? View.GONE : View.VISIBLE);
        }

        private void retry(Throwable failure) {
            log("update failed " + failure.getClass().getSimpleName());
            if (sessions.get(card) == this) {
                main.removeCallbacks(this);
                main.postDelayed(this, StockWeatherData.RETRY_MS);
            }
        }
    }

    private static void log(String message) {
        XposedBridge.log("B216StockWeather: " + message);
    }
}
