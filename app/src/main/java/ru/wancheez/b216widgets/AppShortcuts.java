package ru.wancheez.b216widgets;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import ru.wancheez.b216widgets.WidgetSpec.Block;

final class AppShortcuts {
    static final Executor loader = Executors.newSingleThreadExecutor();
    final ComponentName component;
    final String label;
    final Drawable icon;

    private AppShortcuts(PackageManager pm, ResolveInfo info) {
        ActivityInfo activity = info.activityInfo;
        component = new ComponentName(activity.packageName, activity.name);
        label = info.loadLabel(pm).toString().trim();
        icon = info.loadIcon(pm);
    }

    private static Intent launcher() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    }

    static List<AppShortcuts> installed(Context app) {
        PackageManager pm = app.getPackageManager();
        List<AppShortcuts> result = new ArrayList<>();
        Set<ComponentName> seen = new HashSet<>();
        for (ResolveInfo info : pm.queryIntentActivities(launcher(), PackageManager.ResolveInfoFlags.of(0))) {
            if (!info.activityInfo.exported || !info.activityInfo.enabled) continue;
            AppShortcuts entry = new AppShortcuts(pm, info);
            if (seen.add(entry.component)) result.add(entry);
        }
        Collator order = Collator.getInstance();
        result.sort((a, b) -> order.compare(a.label, b.label));
        return result;
    }

    // Only allow current launcher entries, even if a saved component has changed after an update.
    private static ResolveInfo resolve(Context context, ComponentName component) {
        if (component == null) return null;
        Intent intent = launcher().setPackage(component.getPackageName());
        for (ResolveInfo info : context.getPackageManager().queryIntentActivities(intent,
                PackageManager.ResolveInfoFlags.of(0))) {
            ActivityInfo a = info.activityInfo;
            if (a.exported && a.enabled && component.equals(new ComponentName(a.packageName, a.name))) return info;
        }
        return null;
    }

    static View bind(LinearLayout cell, Block block, boolean preview) {
        Context context = cell.getContext();
        ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int inset = CardFrame.dp(context, 12);
        image.setPadding(inset, inset, inset, inset);
        image.setImageResource(android.R.drawable.sym_def_app_icon);
        image.setContentDescription(block.label);
        ComponentName target = ComponentName.unflattenFromString(block.component);
        loader.execute(() -> {
            Drawable icon = null;
            try {
                ResolveInfo info = resolve(context, target);
                if (info != null) icon = info.loadIcon(context.getPackageManager());
            } catch (RuntimeException unavailable) {
                NativeSurfaceHost.log("shortcut icon unavailable");
            }
            Drawable loaded = icon;
            image.post(() -> {
                if (loaded == null) image.setAlpha(.4f);
                else image.setImageDrawable(loaded);
            });
        });
        if (!preview) cell.setOnClickListener(v -> {
            try {
                if (resolve(context, target) != null) {
                    context.startActivity(Intent.makeMainActivity(target)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                    return;
                }
            } catch (RuntimeException unavailable) {
                NativeSurfaceHost.log("shortcut launch unavailable");
            }
            Toast.makeText(context, "Приложение недоступно", Toast.LENGTH_SHORT).show();
        });
        return image;
    }
}
