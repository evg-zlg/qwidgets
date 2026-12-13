package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.Toast;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

final class NavigationHook {
    private static final String APP = "ru.wancheez.b216widgets";
    private static final String SDK = "com.tinnove.outgoingcard.sdk.";
    private static final String AREA = SDK + "business.ServiceAreaCard.";

    static void install(ClassLoader loader) {
        try {
            Class<?> entity = loader.loadClass("com.tinnove.servicecard.CardEntity");
            Method name = entity.getMethod("getClassName");
            Method priority = entity.getMethod("getPriority");
            Method swap = loader.loadClass("com.tinnove.servicearea.DynamicManager")
                    .getDeclaredMethod("swapGuideItemTops", boolean.class);
            // Change the editor's decision without persisting an altered OEM priority.
            XposedBridge.hookMethod(priority, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                    if (Integer.valueOf(0).equals(p.getResult()) && Navigation.CARD.equals(name.invoke(p.thisObject)))
                        p.setResult(1);
                }
            });
            XposedBridge.hookMethod(swap, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (Boolean.TRUE.equals(p.args[0])) p.setResult(null); // false selects the parking card
                }
            });
            log("navigation unlocked");
        } catch (Exception | LinkageError failure) {
            log("layout hook failed " + failure);
        }
        try {
            Class<?> search = loader.loadClass(AREA + "SearchCard.SearchCardView");
            Class<?> base = loader.loadClass(AREA + "base.BaseSearchCardView");
            Class<?> ids = loader.loadClass(SDK + "R$id");
            Map<Integer, String> commands = new HashMap<>();
            for (String id : new String[]{"search_tv", "img_home", "img_folder", "img_address"})
                commands.put(ids.getField(id).getInt(null), Navigation.command(id));
            XposedBridge.hookMethod(base.getDeclaredMethod("onClick", View.class), new XC_MethodHook() {
                private long last;
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!search.isInstance(p.thisObject)) return;
                    View view = (View) p.args[0];
                    String action = view == null ? null : commands.get(view.getId());
                    if (action == null) return;
                    p.setResult(null);
                    long now = SystemClock.elapsedRealtime();
                    if (last != 0 && now - last < 400) return;
                    last = now;
                    Context context = view.getContext();
                    try {
                        context.startActivity(new Intent(action).setClassName(APP, APP + ".NavigationActivity")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException unavailable) {
                        log("launch failed " + unavailable.getClass().getSimpleName());
                        Toast.makeText(context, "Не удалось открыть QWidgets", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            log("four buttons ready");
        } catch (Exception | LinkageError failure) {
            log("button hook failed " + failure);
        }
    }

    private static void log(String message) { XposedBridge.log("B216Navigation: " + message); }
}
