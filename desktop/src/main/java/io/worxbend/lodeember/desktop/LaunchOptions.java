package io.worxbend.lodeember.desktop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The command line.
 *
 * @param screenshot PNG to write after {@code frames} frames; turns on capture mode
 * @param control Unix socket path; the game then waits for orders on it, see {@link ControlApp}
 * @param interactive ignore the scenario's script and let the player play it
 * @param every also write a numbered PNG each time this many frames have passed, 0 for never
 */
record LaunchOptions(String scenario, long seed, int frames, String screenshot, int every, int scale, List<Press> presses,
        boolean list, String control, boolean interactive) {
    /** A key held for some ticks, for captures. */
    record Press(int frame, String key, int ticks) {}

    static final String USAGE = """
            lode-and-ember [options]
              --list-scenarios        print scenario names
              --scenario NAME         open a prepared situation instead of the title
              --seed N                world seed for the scenario (default 1)
              --write-icon FILE.png   save the game's icon, 256 px, and quit; only on its own
              --interactive           play the scenario yourself instead of watching its script
              --control SOCKET        take orders from scripts/play.py; time stands still between them
            Capture mode, no sound and no save files:
              --screenshot FILE.png   run, write the last frame, quit
              --frames N              frames to run, one tick each (default 120)
              --every N               also write FILE-<frame>.png every N frames
              --press F:KEY[:TICKS]   press a key at a frame, for example 30:Enter or 60:D:90; repeatable
              --scale N               window size as a multiple of 480x270 (default 2)
            """;

    boolean capture() {
        return screenshot != null;
    }

    /** Throws {@link IllegalArgumentException} with a readable message. */
    static LaunchOptions parse(String... args) {
        String scenario = null;
        long seed = 1;
        int frames = 120;
        String screenshot = null;
        int every = 0;
        int scale = 2;
        List<Press> presses = new ArrayList<>();
        boolean list = false;
        String control = null;
        boolean interactive = false;
        for (int i = 0; i < args.length; i++) {
            String name = args[i];
            if (name.equals("--list-scenarios")) {
                list = true;
                continue;
            }
            if (name.equals("--interactive")) {
                interactive = true;
                continue;
            }
            if (i + 1 == args.length) {
                throw new IllegalArgumentException("Unknown option or missing value: " + name);
            }
            String value = args[++i];
            switch (name) {
                case "--scenario" -> scenario = value;
                case "--seed" -> seed = number(name, value);
                case "--control" -> control = value;
                case "--frames" -> frames = positive(name, value);
                case "--screenshot" -> screenshot = value;
                case "--every" -> every = positive(name, value);
                case "--scale" -> scale = positive(name, value);
                case "--press" -> presses.add(press(value));
                default -> throw new IllegalArgumentException("Unknown option: " + name);
            }
        }
        return new LaunchOptions(scenario, seed, frames, screenshot, every, scale, List.copyOf(presses), list, control,
                interactive || control != null);
    }

    private static Press press(String value) {
        String[] parts = value.split(":");
        if (parts.length < 2 || parts.length > 3) {
            throw new IllegalArgumentException("--press wants FRAME:KEY or FRAME:KEY:TICKS, got " + value);
        }
        return new Press((int) number("--press", parts[0]), parts[1], parts.length == 3 ? positive("--press", parts[2]) : 2);
    }

    private static int positive(String name, String value) {
        long n = number(name, value);
        if (n < 1 || n > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(name + " must be above 0");
        }
        return (int) n;
    }

    private static long number(String name, String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "%s wants a number, got %s", name, value), e);
        }
    }
}
