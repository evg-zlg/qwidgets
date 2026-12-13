package ru.wancheez.b216widgets;

import android.content.Context;
import android.widget.ImageView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.ArrayList;
import java.util.List;

/** Adapters to exact B216 UI classes. No raw vehicle-property writes or copied callbacks. */
final class NativeControls implements AutoCloseable {
    static final String CLIMATE = "com.wt.airconditioner", VEHICLE = "com.wt.vehiclecenter";
    static final String CLIMATE_SHA = "03d95d885aa4c3de3090dabac6865ea81b7b16f50c73f62ec1a047cac7a6caf0";
    static final String VEHICLE_SHA = "72acfb7174627db868c0881f81a86b9ee9147e7e90a07daf93c95ae3a5d45cd8";
    final LinearLayout root;
    private final Context context;
    private final ClassLoader loader;
    private final List<Object> owners = new ArrayList<>(), skinAdded = new ArrayList<>();
    private Object skin;
    private final android.widget.TextView[] labels = new android.widget.TextView[3];

    void showCabin(double value) {
        labels[2].setText(CabinReading.label(value));
    }

    void applyTheme(boolean night) {
        int color = (night ? ClimateTheme.NIGHT : ClimateTheme.DAY).text;
        for (android.widget.TextView label : labels) label.setTextColor(color);
    }

    static boolean accepts(XC_LoadPackage.LoadPackageParam load) {
        if (!CLIMATE.equals(load.packageName) && !VEHICLE.equals(load.packageName)) return false;
        try {
            return load.packageName.equals(load.processName) && load.appInfo != null
                    && (CLIMATE.equals(load.packageName) ? CLIMATE_SHA : VEHICLE_SHA)
                    .equals(StockCardHook.sha256(load.appInfo.sourceDir));
        } catch (Exception failure) { NativeSurfaceHost.log("unsupported source: " + failure); return false; }
    }
    NativeControls(Context context) {
        this.context = context;
        loader = context.getClassLoader();
        root = VehicleCardViews.content(context);
        try {
            comfort();
        } catch (Throwable failure) {
            close(); throw new IllegalStateException("Native controls unavailable", failure);
        }
    }
    private Object binding(String name) throws Exception {
        Class<?> type = loader.loadClass(name);
        return XposedHelpers.callStaticMethod(type, "inflate", LayoutInflater.from(context));
    }
    private View fieldView(Object object, String name) { return (View) XposedHelpers.getObjectField(object, name); }
    @SuppressWarnings("unchecked") private void comfort() throws Exception {
        skin = XposedHelpers.callStaticMethod(loader.loadClass("com.openos.skin.WTSkinManager"), "g");
        List<Object> listeners = (List<Object>) XposedHelpers.getObjectField(skin, "h");
        List<Object> before;
        synchronized (listeners) { before = new ArrayList<>(listeners); }
        Object seats, air;
        try {
            seats = binding("com.wt.airconditioner.databinding.ContainerSeatVentHeatBinding");
            owners.add(XposedHelpers.callMethod(seats, "getRoot"));
            air = binding("com.wt.airconditioner.databinding.PageFrontAirBinding");
            owners.add(XposedHelpers.callMethod(air, "getRoot"));
        } finally {
            synchronized (listeners) { for (Object entry : listeners) if (!before.contains(entry)) skinAdded.add(entry); }
        }
        // Retain each control UNDER its original native owner. Recursive native enable/disable
        // and touch guards must still reach the very same buttons after rearrangement.
        LinearLayout groups = VehicleCardViews.comfortRow(root);
        FrameLayout seatsOwner = (FrameLayout) owners.get(0), airOwner = (FrameLayout) owners.get(1);
        detachOriginalLayout(seatsOwner);
        detachOriginalLayout(airOwner);
        LinearLayout seatGroups = new LinearLayout(context), airGroups = new LinearLayout(context);
        seatsOwner.addView(seatGroups, new FrameLayout.LayoutParams(-1, -1));
        airOwner.addView(airGroups, new FrameLayout.LayoutParams(-1, -1));
        groups.addView(seatsOwner, new LinearLayout.LayoutParams(0, -1, 2));
        groups.addView(airOwner, new LinearLayout.LayoutParams(0, -1, 1));
        String[][] buttons = {{"btnMainSeatHeat", "btnMainSeatVent"},
                {"btnCopilotSeatHeat", "btnCopilotSeatVent"}, {"lavRecycleMode", "lavRearDefrost"}};
        String[][] overlays = {{"animMainHeat", "animMainVent"}, {"animCopilotHeat", "animCopilotVent"}};
        String[][] descriptions = {{"Подогрев водительского сиденья", "Вентиляция водительского сиденья"},
                {"Подогрев пассажирского сиденья", "Вентиляция пассажирского сиденья"},
                {"Рециркуляция воздуха", "Обогрев заднего стекла"}};
        for (int col = 0; col < 3; col++) {
            FrameLayout[] cells = VehicleCardViews.comfortColumn(col < 2 ? seatGroups : airGroups, col, labels);
            for (int row = 0; row < cells.length; row++) {
                View button = fieldView(col == 2 ? air : seats, buttons[col][row]);
                button.setContentDescription(descriptions[col][row]);
                if (button instanceof ImageView) ((ImageView) button).setScaleType(ImageView.ScaleType.FIT_CENTER);
                move(button, cells[row]);
                if (col < 2) move(fieldView(seats, overlays[col][row]), cells[row]);
            }
        }
        root.getViewTreeObserver().addOnPreDrawListener(() -> {
            clearPanelBackdrop(seatsOwner);
            clearPanelBackdrop(airOwner);
            return true;
        });
        NativeSurfaceHost.log("comfort: original six controls and presenters created");
    }
    private void detachOriginalLayout(FrameLayout owner) {
        // Binding holds the auxiliaries needed by the native presenter. Leaving them detached
        // prevents its video/animation surfaces from appearing inside the widget.
        owner.removeAllViews();
        owner.setPadding(0, 0, 0, 0);
        clearPanelBackdrop(owner);
    }

    private static void clearPanelBackdrop(FrameLayout owner) {
        if (owner.getBackground() != null) owner.setBackground(null);
        if (owner.getForeground() != null) owner.setForeground(null);
    }

    private void move(View view, FrameLayout cell) {
        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        VehicleCardViews.placeComfort(view, cell);
    }

    @SuppressWarnings("unchecked") @Override public void close() {
        for (Object owner : owners) try {
            Object presenter = XposedHelpers.getObjectField(owner, "mPresenter");
            if (presenter != null) { XposedHelpers.callMethod(presenter, "detachView"); XposedHelpers.callMethod(presenter, "onDestroy"); }
            Object config = XposedHelpers.callStaticMethod(loader.loadClass("com.wt.airconditioner.config.CarConfigUtils"), "getInstance");
            XposedHelpers.callMethod(config, "removeOnCarConfigChangedListener", owner);
        } catch (Throwable f) { NativeSurfaceHost.log("presenter cleanup: " + f); }
        if (skin != null) try {
            List<Object> entries = (List<Object>) XposedHelpers.getObjectField(skin, "h");
            synchronized (entries) { entries.removeAll(skinAdded); }
        } catch (Throwable f) { NativeSurfaceHost.log("skin cleanup: " + f); }
    }
}
