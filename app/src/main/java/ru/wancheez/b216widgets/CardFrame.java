package ru.wancheez.b216widgets;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/** Gives wrap-content launcher slots the same footprint as the built-in small cards. */
final class CardFrame extends FrameLayout {
    private final int width;
    private final int height;

    CardFrame(View content, boolean preview) {
        super(content.getContext());
        Context context = getContext();
        width = dimension(context, "card_width", 682);
        height = dimension(context, "card_height", 330);
        int gap = preview ? 0 : dp(context, 12);
        addView(content, new LayoutParams(-1, -1, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        setPadding(0, 0, 0, gap);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int slotWidth = resolveSize(width, widthSpec);
        View card = getChildAt(0);
        int slotHeight = resolveSize(height + getPaddingBottom(), heightSpec);
        card.getLayoutParams().width = Math.min(width, slotWidth);
        super.onMeasure(MeasureSpec.makeMeasureSpec(slotWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(slotHeight, MeasureSpec.EXACTLY));
    }

    static GradientDrawable background(Context context) {
        return background(context, 0xc9242e40, 0x38dce5ef);
    }

    static GradientDrawable background(Context context, int fill, int border) {
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(fill);
        panel.setCornerRadius(radius(context));
        panel.setStroke(dp(context, 1), border);
        return panel;
    }

    static int radius(Context context) {
        return dimension(context, "card_background_radius", 16);
    }

    static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    private static int dimension(Context context, String name, int fallback) {
        int id = context.getResources().getIdentifier(name, "dimen", "com.tinnove.launcher");
        return id == 0 ? dp(context, fallback) : context.getResources().getDimensionPixelSize(id);
    }
}
