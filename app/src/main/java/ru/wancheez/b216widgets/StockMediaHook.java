package ru.wancheez.b216widgets;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

final class StockMediaHook {
    private static final String WRAPPER = "com.tinnove.mediacenter.cards.repos.MediaSessionScopeWrapper";

    static void install(ClassLoader loader) {
        try {
            Class<?> wrapper = loader.loadClass(WRAPPER);
            Class<?> scope = loader.loadClass("kotlinx.coroutines.channels.ProducerScope");
            Constructor<?> constructor = wrapper.getDeclaredConstructor(scope);
            Field field = wrapper.getDeclaredField("sessionWhiteList");
            field.setAccessible(true);

            // B216 creates a new wrapper per collection. Its handler builds the wake list later.
            XposedBridge.hookMethod(constructor, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable()) return;
                    try {
                        Object value = field.get(param.thisObject);
                        if (!(value instanceof String[])) {
                            XposedBridge.log("B216StockMedia: unexpected sessionWhiteList");
                            return;
                        }
                        String[] original = (String[]) value;
                        String[] extended = MediaPackages.extend(original);
                        if (original != extended) field.set(param.thisObject, extended);
                        XposedBridge.log("B216StockMedia: sessionWhiteList " + original.length
                                + " -> " + extended.length);
                    } catch (IllegalAccessException | RuntimeException failure) {
                        XposedBridge.log("B216StockMedia: update failed: " + failure);
                    }
                    // Keep the existing session listener working even if the wake API changes.
                    try {
                        Field sessions = wrapper.getDeclaredField("sessionPKGs");
                        sessions.setAccessible(true);
                        Class<?> other = loader.loadClass("com.tinnove.mediacenter.cards.enums.PKG$OTHER");
                        Object[] original = (Object[]) sessions.get(param.thisObject);
                        Object[] extended = MediaPackages.extendSessions(original, other);
                        if (original != extended) sessions.set(param.thisObject, extended);
                        XposedBridge.log("B216StockMedia: sessionPKGs " + original.length
                                + " -> " + extended.length);
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                        XposedBridge.log("B216StockMedia: wake list unchanged: " + failure);
                    }
                }
            });
            XposedBridge.log("B216StockMedia: constructor hooked");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            XposedBridge.log("B216StockMedia: hook unavailable: " + failure);
        }
    }
}
