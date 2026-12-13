package ru.wancheez.b216widgets;

import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;

final class StableRelease {
    final String version, notes, url;
    final long size;

    private StableRelease(String version, String notes, String url, long size) {
        this.version = version;
        this.notes = notes;
        this.url = url;
        this.size = size;
    }

    static boolean newer(String candidate, String installed) {
        String[] a = candidate.split("\\."), b = installed.split("\\.");
        for (int i = 0; i < 3; i++) {
            int diff = Integer.compare(Integer.parseInt(a[i]), Integer.parseInt(b[i]));
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static StableRelease parse(String json, String installed) throws Exception {
        JSONObject data = new JSONObject(json);
        if (data.getBoolean("draft") || data.getBoolean("prerelease")) return null;
        String tag = data.getString("tag_name");
        if (!tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+")) throw new IOException("Неизвестный формат версии");
        String version = tag.substring(1);
        if (!newer(version, installed)) return null;
        String name = "QWidgets-" + version + ".apk";
        String url = "https://github.com/wancheez/qwidgets/releases/download/" + tag + "/" + name;
        JSONArray files = data.getJSONArray("assets");
        long size = 0;
        boolean checksum = false;
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            String link = file.optString("browser_download_url");
            if (link.equals(url)) size = file.getLong("size");
            if (link.equals(url + ".sha256")) checksum = true;
        }
        if (!checksum || size <= 0 || size > 64L * 1024 * 1024)
            throw new IOException("Проверьте APK и файл SHA-256 в релизе");
        return new StableRelease(version, data.optString("body", "").trim(), url, size);
    }
}
