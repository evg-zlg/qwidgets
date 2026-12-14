package ru.wancheez.b216widgets;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

// The launcher and the settings activity run under different UIDs.
public final class MusicProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://ru.wancheez.b216widgets.music/options");
    static final Uri WIDGETS = Uri.parse("content://ru.wancheez.b216widgets.music/widgets");

    static String widgets(Context context) {
        return prefs(context).getString("widgets_v1", "[]");
    }

    static void saveWidgets(Context context, String json) {
        prefs(context).edit().putString("widgets_v1", json).apply();
        context.getContentResolver().notifyChange(WIDGETS, null, 0);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("music", Context.MODE_PRIVATE);
    }

    static MusicOptions load(Context context) {
        SharedPreferences p = prefs(context);
        return new MusicOptions(p.getString("player", ""), p.getInt("mode", MusicOptions.OFF),
                p.getInt("seconds", MusicOptions.DEFAULT_DELAY));
    }

    static void save(Context context, MusicOptions options) {
        prefs(context).edit().putString("player", options.preferred).putInt("mode", options.mode)
                .putInt("seconds", options.seconds).apply();
        context.getContentResolver().notifyChange(URI, null, 0);
    }

    static MusicOptions read(Context launcher) {
        try (Cursor c = launcher.getContentResolver().query(URI, null, null, null, null)) {
            if (c != null && c.moveToFirst()) return new MusicOptions(c.getString(0), c.getInt(1), c.getInt(2));
        }
        throw new IllegalStateException("Music settings unavailable");
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        if (WIDGETS.equals(uri)) {
            MatrixCursor widgets = new MatrixCursor(new String[]{"widgets"}, 1);
            widgets.addRow(new Object[]{widgets(getContext())});
            return widgets;
        }
        if (!URI.equals(uri)) throw new IllegalArgumentException();
        MusicOptions o = load(getContext());
        MatrixCursor cursor = new MatrixCursor(new String[]{"player", "mode", "seconds"}, 1);
        cursor.addRow(new Object[]{o.preferred, o.mode, o.seconds});
        return cursor;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) {
        throw new UnsupportedOperationException();
    }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
