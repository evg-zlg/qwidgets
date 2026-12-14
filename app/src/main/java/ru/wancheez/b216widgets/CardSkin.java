package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import java.lang.reflect.Method;

/** Resolve the same resource family as B216 DeskCard on each launcher skin event. */
final class CardSkin {
    final Drawable background;
    final int text, button, outline;

    private CardSkin(Drawable background, int text, int button, int outline) {
        this.background = background;
        this.text = text;
        this.button = button;
        this.outline = outline;
    }

    private static int id(Resources resources, String type, String name) {
        int value = resources.getIdentifier(name, type, "com.tinnove.launcher");
        if (value == 0) throw new Resources.NotFoundException(name);
        return value;
    }

    static CardSkin read(Context context, Object manager, ClimateTheme fallback) {
        try {
            Class<?> type = context.getClassLoader().loadClass("com.openos.skin.WTSkinManager");
            if (manager == null) manager = type.getMethod("get").invoke(null);
            Resources res = context.getResources();
            Drawable panel = (Drawable) type.getMethod("getDrawable", int.class).invoke(manager,
                    id(res, "drawable", "launcher_desk_card_bg"));
            Method color = type.getMethod("getColor", int.class);
            int text = (int) color.invoke(manager, id(res, "color", "scene_quick_card_text_font"));
            int button = (int) color.invoke(manager, id(res, "color", "scene_quick_card_exec_bg_color"));
            int outline = (int) color.invoke(manager, id(res, "color", "scene_quick_card_bg_stroke_color"));
            if (panel != null && (text >>> 24) != 0) {
                Drawable.ConstantState state = panel.getConstantState();
                if (state != null) panel = state.newDrawable(res);
                return new CardSkin(panel.mutate(), text, button, outline);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            NativeSurfaceHost.log("card skin unavailable: " + unavailable.getClass().getSimpleName());
        }
        return new CardSkin(CardFrame.background(context, fallback.panel, fallback.border),
                fallback.text, fallback.button, fallback.outline);
    }
}
