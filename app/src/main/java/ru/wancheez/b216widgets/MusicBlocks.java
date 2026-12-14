package ru.wancheez.b216widgets;

import android.content.Context;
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
    private MediaMetadata metadata;
    private boolean playing, listening;
    private String sourceName;

    private MusicBlocks(Context app) {
        manager = app.getSystemService(MediaSessionManager.class);
        player = StockPlayerHook.widgetPlayer(app);
    }

    static View create(LinearLayout cell, Kind kind) {
        Context context = cell.getContext();
        if (instance == null) instance = new MusicBlocks(context.getApplicationContext());
        View content;
        if (kind == Kind.cover) {
            ImageView image = new ImageView(context);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            content = image;
        } else {
            TextView label = new TextView(context);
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
            @Override public void onViewAttachedToWindow(View view) {
                instance.attach(view, kind);
            }
            @Override public void onViewDetachedFromWindow(View view) {
                instance.detach(view);
            }
        });
        return content;
    }

    private void attach(View view, Kind kind) {
        cells.put(view, kind);
        if (cells.size() == 1) {
            try {
                manager.addOnActiveSessionsChangedListener(this, null);
                listening = true;
                onActiveSessionsChanged(manager.getActiveSessions(null));
                return;
            } catch (SecurityException unavailable) {
                StockPlayback.log("widget sessions unavailable");
            }
        }
        render(view, kind);
    }

    private void detach(View view) {
        cells.remove(view);
        if (!cells.isEmpty()) return;
        if (listening) manager.removeOnActiveSessionsChangedListener(this);
        listening = false;
        metadata = null;
        sourceName = null;
        playing = false;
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
        if (active != null) active.unregisterCallback(this);
        active = selected;
        if (active != null) active.registerCallback(this);
        metadata = active == null ? null : active.getMetadata();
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
        metadata = data;
        cells.forEach((view, kind) -> {
            if (kind == Kind.track || kind == Kind.cover) render(view, kind);
        });
    }

    @Override public void onPlaybackStateChanged(PlaybackState state) {
        boolean next = active != null && StockPlayback.playing(active);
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
        if (kind == Kind.cover || kind == Kind.track) {
            MediaMetadata data = metadata;
            if (kind == Kind.cover) {
                ImageView image = (ImageView) view;
                android.graphics.Bitmap icon = data == null ? null : data.getDescription().getIconBitmap();
                if (icon != null) image.setImageBitmap(icon);
                else image.setImageResource(android.R.drawable.ic_media_play);
            } else {
                CharSequence title = data == null ? null : data.getDescription().getTitle();
                CharSequence artist = data == null ? null : data.getText(MediaMetadata.METADATA_KEY_ARTIST);
                if (artist == null && data != null) artist = data.getDescription().getSubtitle();
                ((TextView) view).setText(title == null ? "—" : artist == null ? title : title + "\n" + artist);
            }
            return;
        }
        TextView label = (TextView) view;
        switch (kind) {
            case playPause: label.setText(playing ? "❚❚" : "▶"); break;
            case prevTrack: label.setText("Ⅰ◀"); break;
            case nextTrack: label.setText("▶Ⅰ"); break;
            case source: label.setText(sourceName == null ? "Выбрать" : sourceName); break;
            default: break;
        }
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
