package ru.wancheez.b216widgets;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** Resource-only preview. No connection to the automotive services is made. */
final class ControlsPreview extends FrameLayout {
    ControlsPreview(Context context, ClimateTheme theme) {
        super(context);
        LinearLayout root = VehicleCardViews.content(context);
        addView(root, new LayoutParams(-1, -1));
        try {
            Context source = context.createPackageContext(NativeControls.CLIMATE, 0);
            addComfort(root, source, theme);
        } catch (Exception failure) { NativeSurfaceHost.log("preview resource: " + failure); }
        setContentDescription("Климат: водитель, пассажир, салон");
    }

    private static void addComfort(LinearLayout root, Context source, ClimateTheme theme) {
        android.widget.TextView[] labels = new android.widget.TextView[3];
        LinearLayout row = VehicleCardViews.comfortRow(root);
        String[][] names = {{"icon_seat_heat_3", "icon_seat_vent_3"},
                {"icon_seat_heat_3", "icon_seat_vent_3"},
                {"icon_in_cycle_normal", "icon_rear_defrost_normal"}};
        for (int column = 0; column < names.length; column++) {
            FrameLayout[] cells = VehicleCardViews.comfortColumn(row, column, labels);
            labels[column].setTextColor(theme.text);
            for (int i = 0; i < cells.length; i++) {
                ImageView icon = new ImageView(root.getContext());
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                Drawable glyph = drawable(source, names[column][i]);
                if (glyph == null && column < 2) glyph = drawable(source,
                        i == 0 ? "icon_seat_heat_0" : "icon_seat_vent_0");
                icon.setImageDrawable(glyph);
                if (column == 2) icon.setColorFilter(theme.text);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int padding = CardFrame.dp(root.getContext(), 19);
                icon.setPadding(padding, padding, padding, padding);
                GradientDrawable button = new GradientDrawable();
                button.setColor(theme.button);
                button.setCornerRadius(CardFrame.dp(root.getContext(), column < 2 ? 60 : 28));
                button.setStroke(CardFrame.dp(root.getContext(), 1), theme.outline);
                icon.setBackground(button);
                VehicleCardViews.placeComfort(icon, cells[i]);
            }
        }
    }

    private static Drawable drawable(Context source, String name) {
        int id = source.getResources().getIdentifier(name, "drawable", source.getPackageName());
        return id == 0 ? null : source.getDrawable(id).mutate();
    }
}
