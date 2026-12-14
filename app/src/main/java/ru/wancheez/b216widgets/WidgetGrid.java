package ru.wancheez.b216widgets;

import android.content.Context;
import android.database.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import ru.wancheez.b216widgets.WidgetSpec.*;

final class WidgetGrid extends GridLayout {
    static final long RETAIN_MS = 15_000;
    private final String id;
    private final boolean preview;
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final java.util.concurrent.ExecutorService reader =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final Set<WidgetGrid> attached = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile Map<String, WidgetSpec> catalog = Collections.emptyMap();
    private static ContentObserver observer;
    private WidgetSpec rendered;
    private CardSkin applied;
    private static boolean checkedStartup;
    private static Object pendingSkinManager;
    private static final Runnable refreshSkin = () -> {
        Object manager = pendingSkinManager;
        pendingSkinManager = null;
        CardSkin.clearCache();
        for (WidgetGrid grid : new ArrayList<>(attached)) {
            if (grid.isShown()) grid.applySkin(manager);
        }
    };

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
        ui.removeCallbacks(refreshSkin);
        ui.postDelayed(refreshSkin, 180);
    }

    WidgetGrid(Context context, String id, boolean preview) {
        super(context);
        WidgetCaches.install(context);
        this.id = id;
        this.preview = preview;
        int radius = CardFrame.radius(context);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);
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
        if (manager != null) pendingSkinManager = manager;
        if (isShown()) applySkin(manager);
        skinChanged();
    }

    private void applySkin(Object manager) {
        CardSkin colors = CardSkin.read(getContext(), manager);
        if (colors.matches(applied)) return;
        applied = colors;
        setBackground(colors.background(getContext()));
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

    static void styleText(TextView t, String value) {
        t.setGravity(Gravity.CENTER);
        t.setText(value);
        t.setSingleLine();
        t.setAutoSizeTextTypeUniformWithConfiguration(10, 24, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    private void reload() {
        WidgetSpec card = catalog.get(id);
        if (rendered == card || (card != null && card.sameLayout(rendered))) return;
        applied = null;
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
            else if (b.kind.signal != null) content = new ReadingLabel(getContext(), b.kind);
            else if (b.kind.category == Category.CLOCK) content = clock(b.kind);
            else if (b.kind.category == Category.WEATHER) content = new WeatherLabel(getContext(), b.kind);
            else if (b.kind.category == Category.MUSIC) content = MusicBlocks.create(cell, b.kind);
            else content = new NativeSurfaceCard(getContext(), false, b.kind.name());
            cell.addView(content, new LinearLayout.LayoutParams(-1,0,1));
            if (!b.label.isEmpty() && (!preview || b.kind == Kind.shortcut || !b.label.equals(b.kind.title)))
                cell.addView(text(b.label), new LinearLayout.LayoutParams(-1, CardFrame.dp(getContext(), 30)));
        }
        applySkin(null);
    }

    private TextClock clock(Kind kind) {
        TextClock view = new TextClock(getContext());
        styleText(view, "");
        String pattern = kind == Kind.clock ? "HH:mm" : kind == Kind.date ? "dd.MM.yyyy" : "EEEE";
        view.setFormat12Hour(pattern);
        view.setFormat24Hour(pattern);
        if (kind == Kind.clock) view.setAutoSizeTextTypeUniformWithConfiguration(
                16, 56, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return view;
    }

    private static final class ReadingLabel extends TextView {
        private final VehicleReadings.Signal signal;
        private Runnable unsubscribe;
        private final Runnable clearReading = () -> {
            charge = Double.NaN;
            setText("—");
        };

        private final android.graphics.Paint bar = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final boolean gauge;
        private double charge = Double.NaN;

        ReadingLabel(Context context, Kind kind) {
            super(context);
            signal = kind.signal;
            gauge = kind == Kind.batteryBar;
            if (gauge) setPadding(0, 0, 0, CardFrame.dp(context, 16));
            styleText(this, "—");
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (!gauge || !Double.isFinite(charge)) return;
            float left = getWidth() * .08f, width = getWidth() - 2 * left;
            float r = CardFrame.dp(getContext(), 4), y = getHeight() - 3 * r;
            bar.setColor(getCurrentTextColor());
            bar.setAlpha(50);
            canvas.drawRoundRect(left, y - r, left + width, y + r, r, r, bar);
            bar.setAlpha(255);
            canvas.drawRoundRect(left, y - r, left + width * (float)charge / 100, y + r, r, r, bar);
        }

        @Override public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            if (!visible) {
                stop();
                return;
            }
            if (unsubscribe == null) {
                unsubscribe = VehicleFeed.subscribe(getContext(), signal, value -> {
                    // The initial synchronous snapshot can be expired. Keep the last
                    // label until the fresh sample arrives or the feed times out.
                    ui.removeCallbacks(clearReading);
                    if (unsubscribe == null && !Double.isFinite(value)) {
                        ui.postDelayed(clearReading, 5500);
                        return;
                    }
                    charge = value;
                    String label = signal.label(value);
                    if (!label.contentEquals(getText())) setText(label);
                });
            }
        }

        private void stop() {
            ui.removeCallbacks(clearReading);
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
        if (!visible) return;
        applySkin(null);
        if (!checkedStartup) {
            checkedStartup = true;
            if (!ui.hasCallbacks(refreshSkin)) ui.postDelayed(refreshSkin, 400);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached.add(this);
        reload();
        applySkin(null);
    }

    @Override protected void onDetachedFromWindow() {
        attached.remove(this);
        main.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
