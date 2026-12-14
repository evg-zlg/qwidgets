package ru.wancheez.b216widgets;

import android.content.Context;
import android.database.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import ru.wancheez.b216widgets.WidgetSpec.*;

final class WidgetGrid extends GridLayout {
    private final String id;
    private final boolean preview;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable syncSkin = () -> applySkin(null);
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final java.util.concurrent.ExecutorService reader =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final Set<WidgetGrid> attached = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile Map<String, WidgetSpec> catalog = Collections.emptyMap();
    private static ContentObserver observer;
    private WidgetSpec rendered;

    // Seed from the launcher's existing catalog load. Scrolling never queries the provider.
    static synchronized Map<String, WidgetSpec> read(Context context) {
        Context app = context.getApplicationContext();
        if (observer == null) {
            observer = new ContentObserver(ui) {
                @Override public void onChange(boolean self) {
                    reader.execute(() -> {
                        read(app);
                        ui.post(() -> {
                            for (WidgetGrid grid : new ArrayList<>(attached)) grid.reload();
                        });
                    });
                }
            };
            app.getContentResolver().registerContentObserver(MusicProvider.WIDGETS, false, observer);
        }
        try (Cursor cursor = app.getContentResolver().query(MusicProvider.WIDGETS, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) catalog = WidgetSpec.parse(cursor.getString(0));
        } catch (Exception e) { NativeSurfaceHost.log("widget catalog: " + e); }
        return catalog;
    }

    static void skinChanged() {
        ui.post(() -> {
            for (WidgetGrid grid : attached) {
                grid.main.removeCallbacks(grid.syncSkin);
                grid.main.postDelayed(grid.syncSkin, 180);
            }
        });
    }

    WidgetGrid(Context context, String id, boolean preview) {
        super(context);
        this.id = id;
        this.preview = preview;
        reload();
    }

    static void setup(GridLayout grid) {
        grid.setColumnCount(4);
        grid.setRowCount(2);
        // Keep even empty tracks in the weighted grid.
        for (int i = 0; i < 8; i++) {
            LayoutParams p = new LayoutParams(spec(i/4, 1, FILL, 1f), spec(i%4, 1, FILL, 1f));
            p.width = p.height = 0;
            grid.addView(new Space(grid.getContext()), p);
        }
    }

    static LayoutParams slot(int pos, int w, int h) {
        LayoutParams p = new LayoutParams(spec(pos/4, h, FILL), spec(pos%4, w, FILL));
        p.width = p.height = 0;
        p.setMargins(4,4,4,4);
        return p;
    }

    void theme(Object manager) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> theme(manager));
            return;
        }
        applySkin(manager);
        main.removeCallbacks(syncSkin);
        if (isAttachedToWindow()) main.postDelayed(syncSkin, 400);
    }

    private void applySkin(Object manager) {
        ClimateTheme mode = ClimateTheme.read(getContext().getClassLoader(), manager,
                getResources().getConfiguration().uiMode);
        // Two different launcher skins can have the same NightMode.
        CardSkin colors = CardSkin.read(getContext(), manager, mode);
        setBackground(colors.background);
        for (int i = 8; i < getChildCount(); i++) {
            LinearLayout cell = (LinearLayout)getChildAt(i);
            cell.setBackground(CardFrame.background(getContext(), colors.button, colors.outline));
            for (int j = 0; j < cell.getChildCount(); j++) {
                View v = cell.getChildAt(j);
                if (v instanceof TextView) ((TextView)v).setTextColor(colors.text);
                if (v instanceof NativeSurfaceCard) ((NativeSurfaceCard)v).applyColors(colors.mode);
            }
        }
    }

    private TextView text(String value) {
        TextView t = new TextView(getContext());
        styleText(t, value);
        return t;
    }

    private static void styleText(TextView t, String value) {
        t.setGravity(Gravity.CENTER);
        t.setText(value);
        t.setSingleLine();
        t.setAutoSizeTextTypeUniformWithConfiguration(10, 24, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    private void reload() {
        WidgetSpec card = catalog.get(id);
        if (rendered == card) return;
        rendered = card;
        removeAllViews();
        setup(this);
        if (card == null) return;
        for (Block b : card.blocks) {
            LinearLayout cell = new LinearLayout(getContext());
            cell.setOrientation(LinearLayout.VERTICAL);
            addView(cell, slot(b.pos, b.width, b.height));
            View content;
            if (b.kind == Kind.shortcut) content = AppShortcuts.bind(cell, b, preview);
            else if (preview) content = text(b.kind.title);
            else if (b.kind.signal != null) content = new ReadingLabel(getContext(), b.kind.signal);
            else content = new NativeSurfaceCard(getContext(), false, b.kind.name());
            cell.addView(content, new LinearLayout.LayoutParams(-1,0,1));
            if (!b.label.isEmpty() && (!preview || b.kind == Kind.shortcut || !b.label.equals(b.kind.title)))
                cell.addView(text(b.label), new LinearLayout.LayoutParams(-1, CardFrame.dp(getContext(), 30)));
        }
        applySkin(null);
    }

    private static final class ReadingLabel extends TextView {
        private final VehicleReadings.Signal signal;
        private Runnable unsubscribe;

        ReadingLabel(Context context, VehicleReadings.Signal signal) {
            super(context);
            this.signal = signal;
            styleText(this, "—");
        }

        @Override public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            if (!visible) stop();
            else if (unsubscribe == null) {
                unsubscribe = VehicleFeed.subscribe(getContext(), signal, value -> {
                    String label = signal.label(value);
                    if (!label.contentEquals(getText())) setText(label);
                });
            }
        }

        private void stop() {
            if (unsubscribe == null) return;
            unsubscribe.run();
            unsubscribe = null;
        }

        @Override protected void onDetachedFromWindow() {
            stop();
            super.onDetachedFromWindow();
        }
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        theme(null);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        main.removeCallbacks(syncSkin);
        if (visible) {
            // The skin service may still be starting when the deck becomes visible.
            main.postDelayed(syncSkin, 300);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached.add(this);
        reload();
    }

    @Override protected void onDetachedFromWindow() {
        attached.remove(this);
        main.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
