package ru.wancheez.b216widgets;

import java.util.List;

public final class AutoplayTest {
    public static void main(String[] args) {
        MusicOptions resume = new MusicOptions("", MusicOptions.RESUME, 180);
        MusicOptions always = new MusicOptions(MediaPackages.SPOTIFY, MusicOptions.ALWAYS, 0);
        assert !MusicOptions.DEFAULT.enabled(true);
        assert MusicOptions.DEFAULT.seconds == 10;
        assert !new MusicOptions("", 3, 5).enabled(true);
        assert new MusicOptions("", 1, 200).seconds == 180;
        assert new MusicOptions("", 1, -1).seconds == 0;
        assert always.choose(MediaPackages.LITE, MediaPackages.PLAYERS).equals(MediaPackages.SPOTIFY);
        assert always.choose(MediaPackages.LITE, List.of(MediaPackages.LITE)).equals(MediaPackages.LITE);
        assert resume.choose(MediaPackages.YANDEX_RADIO, MediaPackages.PLAYERS).equals(MediaPackages.YANDEX_RADIO);
        assert always.choose(null, List.of()) == null;

        Autoplay cycle = new Autoplay();
        cycle.boot(10, 9, true, true, 1000);
        assert cycle.remaining(resume, 1000) == 180000;
        assert cycle.remaining(resume, 180999) == 1;
        assert cycle.remaining(resume, 181000) == 0;
        assert cycle.remaining(MusicOptions.DEFAULT, 1010) == -1;
        assert !cycle.wake(true, 1010);
        cycle.cancel();
        assert cycle.remaining(always, 1010) == -1;
        cycle = new Autoplay();
        cycle.boot(10, 10, true, true, 2000);
        assert cycle.remaining(always, 2000) == -1;
        cycle.sleep();
        assert cycle.wake(false, 3000);
        assert cycle.remaining(resume, 3000) == -1;
        assert cycle.remaining(always, 3000) == 0;
        cycle.sleep();
        assert cycle.remaining(always, 4000) == -1;
        assert cycle.wake(true, 5000);
        assert cycle.remaining(resume, 5100) == 179900;
        cycle.cancel();
        assert !cycle.wake(true, 6000);
        assert cycle.remaining(resume, 6000) == -1;
        cycle = new Autoplay();
        cycle.boot(11, 10, false, true, 100);
        assert cycle.remaining(always, 100) == -1;
        assert cycle.wake(true, 200);
        assert cycle.remaining(resume, 201) == 179999;
        System.out.println("Autoplay selection, boot, wake, cancellation and delay passed");
    }
}
