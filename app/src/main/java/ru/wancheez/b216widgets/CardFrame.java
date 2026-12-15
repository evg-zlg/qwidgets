package ru.wancheez.b216widgets;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Gives wrap-content launcher slots the same footprint as the built-in small cards. */
final class CardFrame extends FrameLayout {
    // The launcher can report the same change through both the adapter and individual cards.
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final Set<CardFrame> attached = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean checkedStartup;
    private static Object pendingManager;
    private static final Runnable refresh = () -> {
        Object manager = pendingManager;
        pendingManager = null;
        CardSkin.clearCache();
        for (CardFrame frame : new ArrayList<>(attached)) {
            if (frame.isShown()) frame.applySkin(manager);
        }
    };
    private CardSkin applied;
    private final View content;
    private final int width;
    private final int height;

    CardFrame(View content, boolean preview) {
        super(content.getContext());
        this.content = content;
        Context context = getContext();
        width = dimension(context, "card_width", 682);
        height = dimension(context, "card_height", 330);
        int gap = preview ? 0 : dp(context, 12);
        addView(content, new LayoutParams(-1, -1, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        setPadding(0, 0, 0, gap);
        // Bitmap backgrounds do not provide the rounded outline of a GradientDrawable.
        content.setOutlineProvider(new android.view.ViewOutlineProvider() {
            private final int radius = CardFrame.radius(context);
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        content.setClipToOutline(true);
        applySkin(null);
    }

    static void skinChanged() {
        if (!ui.hasCallbacks(refresh)) ui.postDelayed(refresh, 180);
    }

    void theme(Object manager) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            ui.post(() -> theme(manager));
            return;
        }
        if (manager != null) pendingManager = manager;
        // The OEM theme can finish loading after the first callback, with unchanged uiMode.
        skinChanged();
    }

    private void applySkin(Object manager) {
        CardSkin skin = CardSkin.read(getContext(), manager);
        if (skin.matches(applied)) return;
        applied = skin;
        if (content instanceof WidgetGrid) ((WidgetGrid) content).applySkin(skin);
        else if (content instanceof MusicCard) ((MusicCard) content).applySkin(skin);
        else if (content instanceof WeatherCard) ((WeatherCard) content).applySkin(skin);
        else if (content instanceof ComfortCard) ((ComfortCard) content).applyColors(skin.mode);
        else if (content instanceof NativeSurfaceCard) ((NativeSurfaceCard) content).applyColors(skin.mode);
        else return;
        content.setBackground(skin.background(getContext()));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached.add(this);
        applySkin(null);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (!visible) return;
        applySkin(null);
        if (!checkedStartup) {
            checkedStartup = true;
            if (!ui.hasCallbacks(refresh)) ui.postDelayed(refresh, 400);
        }
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        skinChanged();
    }

    @Override protected void onDetachedFromWindow() {
        attached.remove(this);
        super.onDetachedFromWindow();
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
