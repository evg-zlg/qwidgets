package ru.wancheez.b216widgets;

import android.content.res.Configuration;
import android.os.Bundle;

/** Only chrome and labels belong to the module. Native Lottie views keep OEM state colors. */
enum ClimateTheme {
    DAY(0xe6f4f7fb, 0x40394d63, 0xff1a2b3e, 0xff34495f, 0xefffffff, 0x59395068),
    NIGHT(0xc9242e40, 0x38dce5ef, 0xfff1f4fa, 0xffe9eff8, 0x64101d2b, 0x63c8d9e9);

    final int panel, border, text, status, button, outline;

    ClimateTheme(int panel, int border, int text, int status, int button, int outline) {
        this.panel = panel;
        this.border = border;
        this.text = text;
        this.status = status;
        this.button = button;
        this.outline = outline;
    }

    ClimateTheme forBackground(double luminance) {
        if (luminance >= 0.25) return DAY;
        if (luminance <= 0.18) return NIGHT;
        return this;
    }

    static ClimateTheme choose(Object night, int uiMode) {
        // B216 launcher cards consume both Boolean and String skin parameters.
        if (Boolean.TRUE.equals(night) || "true".equalsIgnoreCase(String.valueOf(night))) return NIGHT;
        if (Boolean.FALSE.equals(night) || "false".equalsIgnoreCase(String.valueOf(night))) return DAY;
        return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO ? DAY : NIGHT;
    }

    static ClimateTheme read(ClassLoader loader, Object manager, int uiMode) {
        try {
            Class<?> type = loader.loadClass("com.openos.skin.WTSkinManager");
            if (manager == null) manager = type.getMethod("get").invoke(null);
            Object info = type.getMethod("getCurrentSkinInfo").invoke(manager);
            if (info != null) {
                Bundle params = (Bundle) info.getClass().getMethod("getSkinParams").invoke(info);
                if (params != null && params.containsKey("NightMode"))
                    return choose(params.get("NightMode"), uiMode);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            // The skin service may still be starting when the launcher creates a card.
        }
        return choose(null, uiMode);
    }
}
