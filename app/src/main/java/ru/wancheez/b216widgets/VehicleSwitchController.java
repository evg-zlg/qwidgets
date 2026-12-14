package ru.wancheez.b216widgets;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CompoundButton;
import de.robv.android.xposed.XposedHelpers;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps the painted track tied to service readback and routes input through VehSwitch. */
final class VehicleSwitchController implements AutoCloseable {
    private static final long FRESH_MS = 1500, CONFIRM_MS = 3200;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService reader = Executors.newSingleThreadExecutor();
    private static final Channel lock = new Channel("vc_alias_smart_leaving_lock");
    private static final Channel wipers = new Channel("vc_alias_wiper_maintenance_mode");

    // A native switch can appear in several cards. Share the confirmed service
    // value and pending action, but check each live VehSwitch separately.
    private static final class Channel {
        final String alias;
        final java.util.Set<VehicleSwitchController> clients = new java.util.LinkedHashSet<>();
        final Runnable poll = this::read;
        final Runnable expire = this::refresh;
        Boolean confirmed, requested;
        long sampledAt, pendingUntil;
        int generation;
        boolean reading, dirty;

        Channel(String alias) { this.alias = alias; }

        void request() {
            if (clients.isEmpty()) return;
            if (reading) {
                dirty = true;
                return;
            }
            main.removeCallbacks(poll);
            main.post(poll);
        }

        void read() {
            if (clients.isEmpty() || reading) return;
            int ticket = generation;
            Object model = clients.iterator().next().model;
            reading = true;
            reader.execute(() -> {
                long started = SystemClock.elapsedRealtime();
                Boolean value = null;
                try {
                    value = WiperState.decode(XposedHelpers.callMethod(model, "getVirtualCarValue", alias, null));
                } catch (Throwable failure) {
                    NativeSurfaceHost.log(alias + " read: " + failure.getClass().getSimpleName());
                }
                Boolean result = value;
                main.post(() -> {
                    reading = false;
                    if (clients.isEmpty()) return;
                    if (ticket == generation) {
                        confirmed = result;
                        sampledAt = started;
                        if (result != null && result.equals(requested)) requested = null;
                        refresh();
                    }
                    main.postDelayed(poll, dirty ? 0 : requested == null ? 1000 : 250);
                    dirty = false;
                });
            });
        }

        void refresh() {
            main.removeCallbacks(expire);
            long now = SystemClock.elapsedRealtime();
            if (now >= pendingUntil) requested = null;
            for (VehicleSwitchController client : clients) client.refresh();
            long remaining = sampledAt + FRESH_MS - now;
            if (remaining > 0) main.postDelayed(expire, remaining);
        }

        void unsubscribe(VehicleSwitchController client) {
            if (!clients.remove(client) || !clients.isEmpty()) return;
            main.removeCallbacks(poll);
            main.removeCallbacks(expire);
            confirmed = null;
            dirty = false;
            generation++;
        }
    }

    private final Channel channel;
    private final boolean leavingLock;
    private final VehicleSwitchView footer;
    private final Object subview, viewModel, model;
    private Boolean observed;
    private boolean closed;
    private final android.view.ViewTreeObserver.OnPreDrawListener listener = this::nativeChanged;

    VehicleSwitchController(VehicleSwitchView footer, Object subview, Object viewModel, boolean leavingLock) {
        this.leavingLock = leavingLock;
        channel = leavingLock ? lock : wipers;
        this.footer = footer;
        this.subview = subview;
        this.viewModel = viewModel;
        model = XposedHelpers.getObjectField(viewModel, leavingLock ? "model" : "securityModel");
        footer.onToggle(this::toggle);
        footer.getViewTreeObserver().addOnPreDrawListener(listener);
        setPaused(false);
    }

    void setPaused(boolean paused) {
        if (paused) channel.unsubscribe(this);
        else if (!closed && channel.clients.add(this)) {
            refresh();
            channel.request();
        }
    }

    private boolean nativeChanged() {
        if (closed || !channel.clients.contains(this)) return true;
        CompoundButton button = availableSwitch();
        Boolean checked = button == null ? null : button.isChecked();
        if (!java.util.Objects.equals(checked, observed)) {
            observed = checked;
            refresh();
            channel.request();
        }
        return true;
    }

    private Object stockValue(String getter) {
        return XposedHelpers.callMethod(XposedHelpers.callMethod(viewModel, getter), "getValue");
    }

    private CompoundButton availableSwitch() {
        try {
            View title = (View) XposedHelpers.getObjectField(subview,
                    leavingLock ? "mLeavingLockSwitch" : "wiperMaintenanceModeView");
            if (title == null || !title.isShown() || !title.isEnabled()) return null;
            if (!leavingLock && !wiperMaintenanceAllowed()) return null;
            CompoundButton button = (CompoundButton) XposedHelpers.callMethod(title, "getSwitcher");
            return button != null && button.isShown() && button.isEnabled()
                    && button.getWidth() > 0 && button.getHeight() > 0 ? button : null;
        } catch (Throwable failure) {
            return null;
        }
    }

    // The stock observers can run independently. Require all live guards at the tap.
    private boolean wiperMaintenanceAllowed() {
        return Boolean.TRUE.equals(stockValue("isAccOn"))
                && Integer.valueOf(4).equals(stockValue("getVehGear"))
                && Integer.valueOf(0).equals(stockValue("getWiperWorkStatus"))
                && Integer.valueOf(0).equals(stockValue("getExhibitionMode"))
                && !Boolean.TRUE.equals(XposedHelpers.callMethod(subview, "isExhibitionMode"));
    }

    private boolean canToggle(CompoundButton button, long now) {
        return WiperState.canToggle(channel.confirmed, channel.requested, button == null ? null : button.isChecked(),
                now - channel.sampledAt, FRESH_MS);
    }

    private void refresh() {
        long now = SystemClock.elapsedRealtime();
        footer.update(now - channel.sampledAt < FRESH_MS ? channel.confirmed : null,
                canToggle(availableSwitch(), now));
    }

    private void toggle() {
        if (closed || !channel.clients.contains(this)) return;
        long now = SystemClock.elapsedRealtime();
        CompoundButton button = availableSwitch();
        if (!canToggle(button, now)) return;
        channel.requested = !channel.confirmed;
        channel.pendingUntil = now + CONFIRM_MS;
        channel.generation++;
        channel.refresh();
        channel.request();

        long uptime = SystemClock.uptimeMillis();
        MotionEvent tap = MotionEvent.obtain(uptime, uptime, MotionEvent.ACTION_DOWN,
                button.getWidth() / 2f, button.getHeight() / 2f, 0);
        try {
            // ACTION_DOWN runs the native touch interceptor. performClick bypasses it.
            if (button.dispatchTouchEvent(tap)) {
                tap.setAction(MotionEvent.ACTION_UP);
                button.dispatchTouchEvent(tap);
            }
        } finally {
            tap.recycle();
        }
    }

    @Override public void close() {
        closed = true;
        channel.unsubscribe(this);
        if (footer.getViewTreeObserver().isAlive()) footer.getViewTreeObserver().removeOnPreDrawListener(listener);
    }
}
