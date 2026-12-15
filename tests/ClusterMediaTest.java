package ru.wancheez.b216widgets;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import org.json.JSONObject;

public final class ClusterMediaTest {
    private static String source(int id, int status) {
        return "{\"sourceID\":" + id + ",\"playStatus\":" + status + "}";
    }

    public static void main(String[] args) throws Exception {
        ClusterMediaFilter filter = new ClusterMediaFilter();
        assert !filter.suppressSource(null, 0);
        assert !filter.suppressSource("bad", 0);
        assert !filter.suppressSource(source(1, 1), 0);
        assert !filter.suppressSource(source(2, 2), 1);
        assert filter.suppressSource(source(1, 1), 2);
        assert filter.suppressDetail(1, 3) && !filter.suppressDetail(2, 3);
        assert !filter.suppressSource(source(2, 1), 4);
        assert !filter.suppressSource(source(1, 2), 5);
        assert !filter.suppressDetail(1, 5);
        assert filter.suppressSource(source(2, 1), 6);
        assert !filter.suppressSource(source(2, 1), 5005);
        assert !filter.suppressDetail(2, 5005);
        assert !filter.suppressSource(source(-1, 2), 5010);
        assert filter.suppressSource(source(2, 1), 5011);
        assert !filter.suppressSource(source(-1, 1), 5012);
        assert !filter.suppressSource(source(3, 2), 5013);
        assert !filter.suppressSource(source(4, 0), 5014);
        assert !filter.suppressSource(source(3, 1), 5015);
        if (args.length > 0) {
            replay(Path.of(args[0], "yandex/events.txt"), "18:07:41", "18:07:57", 16, 8);
            replay(Path.of(args[0], "return/events.txt"), "18:12:20", "18:12:45", 15, 21);
        }
        System.out.println("Cluster media filtering passed");
    }

    // Warm up from the preceding log so that the first paused event has context.
    private static void replay(Path path, String start, String end, int paused, int playing) throws Exception {
        ClusterMediaFilter filter = new ClusterMediaFilter();
        int dropped = 0, kept = 0, albums = 0;
        for (String line : Files.readAllLines(path)) {
            if (line.contains("Double-IPSocket: send media album!! sourceID:")) {
                String at = line.substring(6, 18);
                if (at.compareTo(start) >= 0 && at.compareTo(end) < 0) {
                    int id = Integer.parseInt(line.split("sourceID:")[1].split(" ")[0]);
                    assert filter.suppressDetail(id, LocalTime.parse(at).toNanoOfDay() / 1000000)
                            == (id == 1854958457) : at;
                    albums++;
                }
                continue;
            }
            if (!line.contains("Double-InteractiveImpl: media source :{")) continue;
            String time = line.substring(6, 18);
            String json = line.substring(line.indexOf('{'));
            boolean skip = filter.suppressSource(json, LocalTime.parse(time).toNanoOfDay() / 1000000);
            if (time.compareTo(start) < 0 || time.compareTo(end) >= 0) continue;
            int status = new JSONObject(json).getInt("playStatus");
            assert skip == (status == 1) : time;
            if (skip) dropped++; else kept++;
        }
        if (start.equals("18:12:20")) assert albums == 2;
        assert dropped == paused && kept == playing : dropped + "/" + kept;
        System.out.println(start + " dropped=" + dropped + " kept=" + kept);
    }
}
