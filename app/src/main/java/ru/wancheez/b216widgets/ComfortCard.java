package ru.wancheez.b216widgets;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The two native panels keep their own verified hosts and touch handlers. */
final class ComfortCard extends LinearLayout {
    private final NativeSurfaceCard climate, lock;
    private final TextView label;
    private final VehicleSwitchView sample;
    private ClimateTheme theme;

    ComfortCard(Context context, boolean preview) {
        super(context);
        setOrientation(VERTICAL);
        setClipToOutline(true);
        climate = new NativeSurfaceCard(context, preview);
        addView(climate, new LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int inset = CardFrame.dp(context, 30);
        row.setPadding(inset, 0, inset, CardFrame.dp(context, 10));
        addView(row, new LayoutParams(-1, CardFrame.dp(context, 84)));
        label = new TextView(context);
        label.setText(WidgetSpec.Kind.leavingLock.title);
        label.setTextSize(22);
        row.addView(label, new LayoutParams(0, -2, 1));
        sample = preview ? new VehicleSwitchView(context, true) : null;
        lock = preview ? null : new NativeSurfaceCard(context, false, "leavingLock");
        row.addView(preview ? sample : lock, new LayoutParams(CardFrame.dp(context, 174), -1));
        updateTheme(null);
    }

    void updateTheme(Object manager) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            post(() -> updateTheme(manager));
            return;
        }
        ClimateTheme next = ClimateTheme.read(getContext().getClassLoader(), manager,
                getResources().getConfiguration().uiMode);
        if (next == theme) return;
        theme = next;
        setBackground(CardFrame.background(getContext(), theme.panel, theme.border));
        climate.applyColors(theme);
        climate.setBackground(null);
        label.setTextColor(theme.text);
        if (lock != null) lock.applyColors(theme);
        else sample.applyTheme(theme);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateTheme(null);
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        updateTheme(null);
    }
}
