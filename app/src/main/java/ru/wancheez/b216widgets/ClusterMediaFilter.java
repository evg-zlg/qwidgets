package ru.wancheez.b216widgets;

import java.util.LinkedHashMap;
import org.json.JSONException;
import org.json.JSONObject;

/** B216 publishes PLAYING every 1–2 seconds, even when another player publishes PAUSED. */
final class ClusterMediaFilter {
    static final long WINDOW_MS = 5000;
    private static final int UNKNOWN = Integer.MIN_VALUE;
    private final LinkedHashMap<Integer, Long> rejected = new LinkedHashMap<>();
    private int playingId = UNKNOWN;
    private long lastPlaying;

    boolean suppressSource(String json, long now) {
        if (json == null) return false;
        try {
            JSONObject source = new JSONObject(json);
            return suppress(source.optInt("sourceID", UNKNOWN), source.optInt("playStatus", UNKNOWN), now);
        } catch (JSONException malformed) {
            return false;
        }
    }

    private synchronized boolean suppress(int id, int status, long now) {
        if (id == UNKNOWN || status == UNKNOWN) return false;
        // Bluetooth can report -1. Never blacklist a sentinel or an unknown status.
        if (status == 1 && id > 0 && playingId != UNKNOWN && id != playingId
                && now - lastPlaying < WINDOW_MS) {
            if (rejected.size() >= 8 && !rejected.containsKey(id))
                rejected.remove(rejected.keySet().iterator().next());
            rejected.put(id, now);
            return true;
        }
        rejected.remove(id);
        playingId = status == 2 ? id : UNKNOWN;
        lastPlaying = now;
        return false;
    }

    synchronized boolean suppressDetail(int id, long now) {
        Long time = rejected.get(id);
        return time != null && now - time < WINDOW_MS;
    }
}
