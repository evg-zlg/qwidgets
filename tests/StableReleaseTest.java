package ru.wancheez.b216widgets;

import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;

public final class StableReleaseTest {
    public static void main(String[] args) throws Exception {
        String url = "https://github.com/wancheez/qwidgets/releases/download/v1.0.10/QWidgets-1.0.10.apk";
        JSONArray assets = new JSONArray()
                .put(new JSONObject().put("browser_download_url", url).put("size", 1234))
                .put(new JSONObject().put("browser_download_url", url + ".sha256"));
        JSONObject data = new JSONObject().put("tag_name", "v1.0.10").put("assets", assets)
                .put("draft", false).put("prerelease", false).put("body", "Новости");
        StableRelease release = StableRelease.parse(data.toString(), "1.0.9");
        assert release.notes.equals("Новости") && release.size == 1234 && release.url.equals(url);
        assert StableRelease.parse(data.toString(), "1.0.10") == null;
        assert StableRelease.parse(data.toString(), "1.1.0") == null;
        for (String flag : new String[]{"draft", "prerelease"}) {
            assert StableRelease.parse(data.put(flag, true).toString(), "1.0.2") == null;
            data.put(flag, false);
        }
        assets.remove(1);
        try {
            StableRelease.parse(data.toString(), "1.0.2");
            throw new AssertionError("Missing checksum accepted");
        } catch (IOException expected) {
            System.out.println("Stable release selection and checksum asset passed");
        }
    }
}
