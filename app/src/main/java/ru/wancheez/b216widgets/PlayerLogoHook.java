package ru.wancheez.b216widgets;

import android.app.AndroidAppHelper;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** B216 Local_MediaBrowserService publishes this bitmap separately from album art. */
final class PlayerLogoHook extends XC_MethodHook {
    private static final String LOGO = "METADATA_KEY_LOGO_ICON";
    private final String pkg;
    private Bitmap icon;
    private boolean reported, failed;

    private PlayerLogoHook(String pkg) { this.pkg = pkg; }

    static void install(String pkg) {
        try {
            XposedHelpers.findAndHookMethod(MediaSession.class, "setMetadata",
                    MediaMetadata.class, new PlayerLogoHook(pkg));
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log("QWidgetsLogo: hook unavailable " + pkg + " " + error);
        }
    }

    @Override protected synchronized void beforeHookedMethod(MethodHookParam param) {
        MediaMetadata original = (MediaMetadata) param.args[0];
        if (original == null || original.size() == 0) return;
        try {
            Application app = AndroidAppHelper.currentApplication();
            if (app == null || !pkg.equals(app.getPackageName()) || original.getBitmap(LOGO) != null) return;
            if (icon == null || icon.isRecycled()) {
                Drawable drawable = app.getPackageManager().getApplicationIcon(pkg).mutate();
                Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                drawable.setBounds(0, 0, 96, 96);
                drawable.draw(new Canvas(bitmap));
                icon = bitmap;
            }
            param.args[0] = new MediaMetadata.Builder(original).putBitmap(LOGO, icon).build();
            if (!reported) {
                reported = true;
                XposedBridge.log("QWidgetsLogo: added " + pkg);
            }
        } catch (Exception | LinkageError error) {
            if (!failed) {
                failed = true;
                XposedBridge.log("QWidgetsLogo: skipped " + pkg + " " + error.getClass().getSimpleName());
            }
        }
    }
}
