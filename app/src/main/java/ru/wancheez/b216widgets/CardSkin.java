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
    private static CardSkin cached;
    private static int uiMode;
    private final Drawable panel;
    private final Drawable.ConstantState state;
    private final int generation;
    final ClimateTheme mode;
    final int text, button, outline, accent;

    private CardSkin(Drawable background, ClimateTheme mode) {
        panel = background;
        state = panel.getConstantState();
        Bitmap bitmap = bitmap();
        generation = bitmap == null ? 0 : bitmap.getGenerationId();
        this.mode = mode;
        text = mode.text;
        // A light overlay keeps the launcher's artwork visible through the grid.
        button = mode == ClimateTheme.DAY ? 0x24ffffff : 0x18000000;
        accent = mode == ClimateTheme.DAY ? 0x30395068 : 0x486da2cc;
        outline = mode == ClimateTheme.DAY ? 0x26395068 : 0x30c8d9e9;
    }

    private Bitmap bitmap() {
        return panel instanceof BitmapDrawable ? ((BitmapDrawable) panel).getBitmap() : null;
    }

    boolean matches(CardSkin previous) {
        return this == previous || (previous != null && previous.mode == mode
                && bitmap() != null && bitmap() == previous.bitmap() && generation == previous.generation);
    }

    static void clearCache() { cached = null; }

    Drawable background(Context context) {
        return fitPanel(state == null ? panel : state.newDrawable(context.getResources()).mutate());
    }

    static CardSkin read(Context context, Object manager) {
        int config = context.getResources().getConfiguration().uiMode;
        if (cached != null && config == uiMode) return cached;
        uiMode = config;
        ClimateTheme mode = ClimateTheme.read(context.getClassLoader(), manager, config);
        try {
            Class<?> type = context.getClassLoader().loadClass("com.openos.skin.WTSkinManager");
            if (manager == null) manager = type.getMethod("get").invoke(null);
            Resources res = context.getResources();
            int id = res.getIdentifier("weather_no_data_bg", "drawable", "com.tinnove.launcher");
            if (id == 0) throw new Resources.NotFoundException("weather_no_data_bg");
            Drawable panel = (Drawable) type.getMethod("getDrawable", int.class).invoke(manager, id);
            if (panel != null) {
                mode = panelMode(panel, mode);
                CardSkin result = new CardSkin(panel, mode);
                if (result.state != null) cached = result;
                return result;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            NativeSurfaceHost.log("card skin unavailable: " + unavailable.getClass().getSimpleName());
        }
        cached = new CardSkin(CardFrame.background(context, mode.panel, mode.border), mode);
        return cached;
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
