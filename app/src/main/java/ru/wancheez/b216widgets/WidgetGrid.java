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
    private final Runnable syncSkin = () -> theme(null);
    private final ContentObserver observer = new ContentObserver(main) {
        @Override public void onChange(boolean self) { reload(); }
    };

    static Map<String, WidgetSpec> read(Context context) {
        try (Cursor cursor = context.getContentResolver().query(MusicProvider.WIDGETS, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return WidgetSpec.parse(cursor.getString(0));
        } catch (Exception e) { NativeSurfaceHost.log("widget catalog: " + e); }
        return Collections.emptyMap();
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
                if (v instanceof NativeSurfaceCard) ((NativeSurfaceCard)v).applyColors(mode);
            }
        }
    }

    private TextView text(String value) {
        TextView t = new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setText(value);
        t.setSingleLine();
        t.setAutoSizeTextTypeUniformWithConfiguration(10, 24, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return t;
    }

    private void reload() {
        main.removeCallbacksAndMessages(null);
        removeAllViews();
        setup(this);
        WidgetSpec card = read(getContext()).get(id);
        if (card == null) return;
        for (Block b : card.blocks) {
            LinearLayout cell = new LinearLayout(getContext());
            cell.setOrientation(LinearLayout.VERTICAL);
            addView(cell, slot(b.pos, b.width, b.height));
            View content;
            if (preview) content = text(b.kind.title);
            else if (b.kind == Kind.cabin || b.kind == Kind.rain) {
                TextView reading = text("—");
                content = reading;
                boolean rain = b.kind == Kind.rain;
                main.post(new Runnable() {
                    public void run() {
                        if (!reading.isAttachedToWindow()) return;
                        CabinTemperature.request(getContext(), main, rain, value -> {
                            if (!reading.isAttachedToWindow()) return;
                            reading.setText(rain ? (value >= 0 && value <= 13 && value == (int)value
                                    ? (int)value + " / 13" : "—")
                                    : Double.isFinite(value) ? Math.round(value) + " °C" : "—");
                            main.postDelayed(this, rain ? 2000 : 30000);
                        });
                    }
                });
            } else content = new NativeSurfaceCard(getContext(), false, b.kind.name());
            cell.addView(content, new LinearLayout.LayoutParams(-1,0,1));
            if (!b.label.isEmpty() && (!preview || !b.label.equals(b.kind.title)))
                cell.addView(text(b.label), new LinearLayout.LayoutParams(-1, CardFrame.dp(getContext(), 30)));
        }
        theme(null);
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        theme(null);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        main.removeCallbacks(syncSkin);
        if (visible) {
            theme(null);
            // The skin service may still be starting when the deck becomes visible.
            main.postDelayed(syncSkin, 750);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getContext().getContentResolver().registerContentObserver(MusicProvider.WIDGETS, false, observer);
        reload();
    }

    @Override protected void onDetachedFromWindow() {
        getContext().getContentResolver().unregisterContentObserver(observer);
        main.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
