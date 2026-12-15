package ru.wancheez.b216widgets;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.wancheez.b216widgets.WidgetSpec.Kind;

/** One session observer for all music cells in the launcher. */
final class MusicBlocks extends MediaController.Callback implements MediaSessionManager.OnActiveSessionsChangedListener {
    private static MusicBlocks instance;
    private final MediaSessionManager manager;
    private final StockPlayback player;
    private final Map<View, Kind> cells = new LinkedHashMap<>();
    private MediaController active;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor covers = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.DiscardOldestPolicy());
    private final Object coverKey = new Object();
    private int coverVersion;
    private String track = "—";
    private boolean playing, listening;
    private String sourceName;

    private MusicBlocks(Context app) {
        covers.allowCoreThreadTimeOut(true);
        manager = app.getSystemService(MediaSessionManager.class);
        player = StockPlayerHook.widgetPlayer(app);
    }

    static View create(LinearLayout cell, Kind kind) {
        Context context = cell.getContext();
        if (instance == null) instance = new MusicBlocks(context.getApplicationContext());
        View content;
        if (kind == Kind.cover) {
            ImageView image = new ImageView(context) {
                @Override public void onVisibilityAggregated(boolean visible) {
                    super.onVisibilityAggregated(visible);
                    if (visible) instance.attach(this, kind);
                    else instance.detach(this);
                }
            };
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            content = image;
        } else {
            TextView label = new TextView(context) {
                @Override public void onVisibilityAggregated(boolean visible) {
                    super.onVisibilityAggregated(visible);
                    if (visible) instance.attach(this, kind);
                    else instance.detach(this);
                }
            };
            WidgetGrid.styleText(label, "—");
            if (kind == Kind.track) {
                label.setSingleLine(false);
                label.setMaxLines(2);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            content = label;
        }
        if (kind != Kind.track && kind != Kind.cover)
            cell.setOnClickListener(v -> instance.click(v, kind));
        content.setContentDescription(kind.title);
        content.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                instance.detach(view);
            }
        });
        return content;
    }

    private void attach(View view, Kind kind) {
        boolean firstOfKind = !cells.containsValue(kind);
        if (cells.put(view, kind) != null) return;
        render(view, kind);
        if (cells.size() == 1) {
            try {
                manager.addOnActiveSessionsChangedListener(this, null);
                listening = true;
                onActiveSessionsChanged(manager.getActiveSessions(null));
                return;
            } catch (SecurityException unavailable) {
                StockPlayback.log("widget sessions unavailable");
            }
        } else if (active != null && firstOfKind && (kind == Kind.cover || kind == Kind.track)) {
            main.removeCallbacks(readMetadata);
            main.post(readMetadata);
        }
    }

    private final Runnable readMetadata = () -> {
        if (active != null && (cells.containsValue(Kind.track) || cells.containsValue(Kind.cover)))
            onMetadataChanged(active.getMetadata());
    };

    private void detach(View view) {
        Kind kind = cells.remove(view);
        if (kind == null) return;
        if (kind == Kind.cover) {
            ((ImageView)view).setImageDrawable(null);
            if (!cells.containsValue(Kind.cover)) {
                coverVersion++;
                covers.getQueue().clear();
            }
        }
        if (!cells.isEmpty()) return;
        main.removeCallbacks(readMetadata);
        if (listening) manager.removeOnActiveSessionsChangedListener(this);
        listening = false;
        if (active != null) active.unregisterCallback(this);
        active = null;
    }

    @Override public void onActiveSessionsChanged(List<MediaController> sessions) {
        if (cells.isEmpty()) return;
        MediaController selected = null;
        String preferred = player.preferred();
        if (sessions != null) for (MediaController session : sessions) {
            if (StockPlayback.playing(session)) {
                selected = session;
                break;
            }
            if (selected == null || session.getPackageName().equals(preferred)) selected = session;
        }
        if (active != null && selected != null && active.getSessionToken().equals(selected.getSessionToken()))
            return;
        if (active != null) active.unregisterCallback(this);
        coverVersion++;
        active = selected;
        if (active != null) active.registerCallback(this);
        main.removeCallbacks(readMetadata);
        if (active == null) onMetadataChanged(null);
        else main.post(readMetadata);
        playing = active != null && StockPlayback.playing(active);
        String pkg = active == null ? preferred : active.getPackageName();
        sourceName = pkg == null ? "Выбрать" : appName(pkg);
        cells.forEach(this::render);
    }

    private String appName(String pkg) {
        if (MediaPackages.PLAYERS.contains(pkg)) return MediaPackages.label(pkg);
        android.content.pm.PackageManager pm = cells.keySet().iterator().next().getContext().getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (android.content.pm.PackageManager.NameNotFoundException missing) {
            return pkg;
        }
    }

    @Override public void onMetadataChanged(MediaMetadata data) {
        CharSequence title = data == null ? null : data.getDescription().getTitle();
        CharSequence artist = data == null ? null : data.getText(MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null && data != null) artist = data.getDescription().getSubtitle();
        String next = title == null ? "—" : artist == null ? title.toString() : title + "\n" + artist;
        if (!next.equals(track)) {
            track = next;
            WidgetCaches.images.remove(coverKey);
            cells.forEach((view, kind) -> {
                if (kind == Kind.track || kind == Kind.cover) render(view, kind);
            });
        }
        int version = ++coverVersion;
        Bitmap image = data == null ? null : data.getDescription().getIconBitmap();
        if (image == null || image.isRecycled()) {
            showCover(version, null);
        } else if (cells.containsValue(Kind.cover)) {
            covers.execute(() -> {
                try {
                    float scale = Math.min(1f, 256f / Math.max(image.getWidth(), image.getHeight()));
                    Bitmap small = Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
                            Math.max(1, Math.round(image.getHeight() * scale)), true);
                    main.post(() -> showCover(version, small));
                } catch (RuntimeException unavailable) {
                    main.post(() -> showCover(version, null));
                }
            });
        }
    }

    private void showCover(int version, Bitmap cover) {
        if (version != coverVersion) return;
        if (cover == null) WidgetCaches.images.remove(coverKey);
        else WidgetCaches.images.put(coverKey, cover);
        cells.forEach((view, kind) -> {
            if (kind == Kind.cover) render(view, kind);
        });
    }

    @Override public void onPlaybackStateChanged(PlaybackState state) {
        boolean next = StockPlayback.playing(state);
        if (playing == next) return;
        playing = next;
        cells.forEach((view, kind) -> {
            if (kind == Kind.playPause) render(view, kind);
        });
    }

    @Override public void onSessionDestroyed() {
        if (!cells.isEmpty()) onActiveSessionsChanged(manager.getActiveSessions(null));
    }

    private void render(View view, Kind kind) {
        if (kind == Kind.cover) {
            ImageView image = (ImageView) view;
            Bitmap icon = WidgetCaches.images.get(coverKey);
            if (icon != null) image.setImageBitmap(icon);
            else image.setImageResource(android.R.drawable.ic_media_play);
            return;
        }
        TextView label = (TextView) view;
        switch (kind) {
            case track: label.setText(track); break;
            case playPause: label.setText(playing ? "❚❚" : "▶"); break;
            case prevTrack: label.setText("Ⅰ◀"); break;
            case nextTrack: label.setText("▶Ⅰ"); break;
            case source: label.setText(sourceName == null ? "Выбрать" : sourceName); break;
            default: break;
        }
    }

    static void openPlayer(Context context) {
        try {
            String pkg = instance.active == null ? instance.player.preferred() : instance.active.getPackageName();
            android.content.Intent intent = pkg == null ? null : context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
        } catch (RuntimeException unavailable) {
            StockPlayback.log("cannot open current player");
        }
        Toast.makeText(context, "Плеер недоступен", Toast.LENGTH_SHORT).show();
    }

    private void click(View view, Kind kind) {
        if (kind == Kind.source) {
            List<String> apps = player.available();
            if (apps.isEmpty()) {
                Toast.makeText(view.getContext(), "Нет доступных плееров", Toast.LENGTH_SHORT).show();
                return;
            }
            PopupMenu menu = new PopupMenu(view.getContext(), view);
            for (String pkg : apps) menu.getMenu().add(MediaPackages.label(pkg))
                    .setOnMenuItemClickListener(item -> player.start(pkg));
            menu.show();
        } else if (active == null) {
            if (kind == Kind.playPause) player.start(null);
        } else if (kind == Kind.playPause) {
            player.cancel();
            if (StockPlayback.playing(active)) active.getTransportControls().pause();
            else active.getTransportControls().play();
        } else {
            player.skip(active, kind == Kind.nextTrack ? SkipPress.Direction.NEXT : SkipPress.Direction.PREVIOUS);
        }
    }
}
