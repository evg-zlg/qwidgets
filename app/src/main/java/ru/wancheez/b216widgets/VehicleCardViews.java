package ru.wancheez.b216widgets;

import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The same content geometry is used by the live card and the editor. */
final class VehicleCardViews {
    static final int COMFORT_SIZE = 106;
    static final String[] GROUPS = {"Водитель", "Пассажир", CabinReading.label(Double.NaN)};

    static LinearLayout content(Context context) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, 30), dp(context, 20), dp(context, 30), dp(context, 22));
        return root;
    }

    static LinearLayout comfortRow(LinearLayout root) {
        LinearLayout row = new LinearLayout(root.getContext());
        root.addView(row, new LinearLayout.LayoutParams(-1, -1));
        return row;
    }

    static FrameLayout[] comfortColumn(LinearLayout row, int index, TextView[] labels) {
        Context context = row.getContext();
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        row.addView(group, new LinearLayout.LayoutParams(0, -1, 1));
        labels[index] = label(context, GROUPS[index], 24, Gravity.CENTER);
        group.addView(labels[index],
                new LinearLayout.LayoutParams(-1, dp(context, 40)));
        FrameLayout[] cells = {new FrameLayout(context), new FrameLayout(context)};
        for (FrameLayout cell : cells) group.addView(cell, new LinearLayout.LayoutParams(-1, 0, 1));
        return cells;
    }

    static void placeComfort(View view, FrameLayout cell) {
        int cap = dp(cell.getContext(), COMFORT_SIZE);
        cell.addView(view, new FrameLayout.LayoutParams(cap, cap, Gravity.CENTER));
        cell.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) -> {
            int side = Math.max(1, Math.min(cap, Math.min(right - left - dp(cell.getContext(), 4), bottom - top - dp(cell.getContext(), 4))));
            FrameLayout.LayoutParams size = (FrameLayout.LayoutParams) view.getLayoutParams();
            if (size.width != side || size.height != side) {
                size.width = side;
                size.height = side;
                view.setLayoutParams(size);
            }
        });
    }

    private static TextView label(Context context, String text, int size, int gravity) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(ClimateTheme.NIGHT.text);
        label.setGravity(gravity);
        label.setSingleLine(true);
        return label;
    }

    private static int dp(Context context, int value) { return CardFrame.dp(context, value); }
    static final int WIPER_SIZE = 104;
    static FrameLayout wiperArea(LinearLayout root) {
        Context context = root.getContext();
        FrameLayout area = new FrameLayout(context);
        root.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
        return area;
    }

    static WiperMaintenanceView wiperMaintenance(LinearLayout root) {
        Context context = root.getContext();
        WiperMaintenanceView footer = new WiperMaintenanceView(context);
        root.addView(footer, new LinearLayout.LayoutParams(-1, -1));
        return footer;
    }

    static LinearLayout dials(Context context, Drawable windshield) {
        LinearLayout row = new LinearLayout(context);
        for (int i = 0; i < 5; i++) {
            FrameLayout hitArea = new FrameLayout(context);
            row.addView(hitArea, new LinearLayout.LayoutParams(0, -1, 1));
            ImageView icon = new ImageView(context);
            WiperLevelDrawable dial = new WiperLevelDrawable(
                    i + 1, context.getResources().getDisplayMetrics().density, windshield);
            icon.setImageDrawable(dial);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int cap = dp(context, WIPER_SIZE);
            hitArea.addView(icon, new FrameLayout.LayoutParams(cap, cap, Gravity.CENTER));
            hitArea.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int side = Math.max(1, Math.min(cap, Math.min(r - l - dp(context, 4), b - t - dp(context, 4))));
                FrameLayout.LayoutParams size = (FrameLayout.LayoutParams) icon.getLayoutParams();
                if (size.width != side || size.height != side) {
                    size.width = side;
                    size.height = side;
                    icon.setLayoutParams(size);
                }
            });
        }
        return row;
    }

    static void updateDials(LinearLayout row, boolean enabled, int selected) {
        for (int i = 0; i < row.getChildCount(); i++) {
            FrameLayout hitArea = (FrameLayout) row.getChildAt(i);
            ImageView icon = (ImageView) hitArea.getChildAt(0);
            icon.setEnabled(enabled);
            icon.setSelected(i == selected);
            hitArea.setSelected(i == selected);
        }
    }

}
