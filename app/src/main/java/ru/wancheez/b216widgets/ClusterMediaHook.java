package ru.wancheez.b216widgets;

import android.os.Process;
import android.os.SystemClock;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Only the B216 instrument cluster media channel. Audio focus and transport stay stock. */
public final class ClusterMediaHook implements IXposedHookLoadPackage {
    private static final String PACKAGE = "com.tinnove.systemservice";
    private static final String SHA256 =
            "73cdefebbe0a39efc5c99cbac12c4d5e30d584d74225cbea965327a1037b4eb7";

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam load) {
        if (!PACKAGE.equals(load.packageName) || !PACKAGE.equals(load.processName)
                || load.appInfo == null || load.appInfo.uid != 1000 || Process.myUid() != 1000) return;
        try {
            if (!SHA256.equals(StockCardHook.sha256(load.appInfo.sourceDir))) return;
            Class<?> manager = load.classLoader.loadClass(PACKAGE + ".interactive.media.DoubleMediaManager");
            ClusterMediaFilter filter = new ClusterMediaFilter();
            XC_MethodHook detail = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (filter.suppressDetail((int) param.args[0], SystemClock.elapsedRealtime()))
                        param.setResult(null);
                }
            };
            // Install the source hook last. Partial setup leaves the rejection list empty.
            XposedHelpers.findAndHookMethod(manager, "sendMediaPlayTime", int.class, int.class, int.class, detail);
            XposedHelpers.findAndHookMethod(manager, "sendMediaAlbumPath", int.class, String.class, String.class, detail);
            XposedHelpers.findAndHookMethod(manager, "sendAlbumData", int.class, String.class, byte[].class, detail);
            XposedHelpers.findAndHookMethod(manager, "sendMediaSource", String.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (filter.suppressSource((String) param.args[0], SystemClock.elapsedRealtime()))
                        param.setResult(null);
                }
            });
            XposedBridge.log("B216Cluster: media filter ready");
        } catch (Exception | LinkageError failure) {
            XposedBridge.log("B216Cluster: media filter unavailable: " + failure);
        }
    }
}
