package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;

/** Use the weather card's skin-aware base layer without the weather artwork. */
final class CardSkin {
    final Drawable background;
    final ClimateTheme mode;
    final int text, button, outline;

    private CardSkin(Drawable background, ClimateTheme mode) {
        this.background = background;
        this.mode = mode;
        text = mode.text;
        // A light overlay keeps the launcher's artwork visible through the grid.
        button = mode == ClimateTheme.DAY ? 0x24ffffff : 0x18000000;
        outline = mode == ClimateTheme.DAY ? 0x26395068 : 0x30c8d9e9;
    }

    static CardSkin read(Context context, Object manager, ClimateTheme mode) {
        try {
            Class<?> type = context.getClassLoader().loadClass("com.openos.skin.WTSkinManager");
            if (manager == null) manager = type.getMethod("get").invoke(null);
            Resources res = context.getResources();
            int id = res.getIdentifier("weather_no_data_bg", "drawable", "com.tinnove.launcher");
            if (id == 0) throw new Resources.NotFoundException("weather_no_data_bg");
            Drawable panel = (Drawable) type.getMethod("getDrawable", int.class).invoke(manager, id);
            if (panel != null) {
                mode = panelMode(panel, mode);
                Drawable.ConstantState state = panel.getConstantState();
                if (state != null) panel = state.newDrawable(res);
                return new CardSkin(fitPanel(panel.mutate()), mode);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            NativeSurfaceHost.log("card skin unavailable: " + unavailable.getClass().getSimpleName());
        }
        return new CardSkin(CardFrame.background(context, mode.panel, mode.border), mode);
    }

    private static Drawable fitPanel(Drawable panel) {
        if (!(panel instanceof BitmapDrawable)) return panel;
        Bitmap image = ((BitmapDrawable) panel).getBitmap();
        // Android may rescale the mdpi bitmap when loading it on another display.
        if (Math.abs(image.getWidth() - image.getHeight() * 718f / 366) > 2) return panel;
        // B216 weather_no_data_bg includes shadow outside the face at (18, 14)–(700, 344).
        return new DrawableWrapper(panel) {
            @Override protected void onBoundsChange(Rect bounds) {
                int side = Math.round(bounds.width() * 18f / 682);
                int top = Math.round(bounds.height() * 14f / 330);
                int bottom = Math.round(bounds.height() * 22f / 330);
                getDrawable().setBounds(bounds.left - side, bounds.top - top,
                        bounds.right + side, bounds.bottom + bottom);
            }
        };
    }

    // The launcher skin can switch independently of Android uiMode. Match text to the actual panel.
    private static ClimateTheme panelMode(Drawable panel, ClimateTheme mode) {
        if (!(panel instanceof BitmapDrawable)) return mode;
        Bitmap image = ((BitmapDrawable) panel).getBitmap();
        if (image == null || image.getConfig() == Bitmap.Config.HARDWARE) return mode;
        int center = image.getPixel(image.getWidth() / 2, image.getHeight() / 2);
        if (Color.alpha(center) < 128) return mode;
        return mode.forBackground(Color.luminance(center));
    }
}
