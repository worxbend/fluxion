package io.worxbend.lodeember.core.meta;

import java.nio.file.Path;
import java.util.Map;

/** Where the launcher gets its store from. */
public final class SaveStores {
    private SaveStores() {}

    /** The player's real save, under {@code $XDG_DATA_HOME/lode-and-ember} or {@code ~/.local/share/lode-and-ember}. */
    public static SaveStore standard() {
        return new FileSaveStore(folder(System.getenv(), System.getProperty("user.home")), System::nanoTime);
    }

    /** The save files in a folder of your choice. */
    public static SaveStore inFolder(Path dir) {
        return new FileSaveStore(dir, System::nanoTime);
    }

    /** By the XDG rules a relative path does not count. */
    static Path folder(Map<String, String> env, String home) {
        String data = env.get("XDG_DATA_HOME");
        Path root = data != null && data.startsWith("/") ? Path.of(data) : Path.of(home, ".local", "share");
        return root.resolve("lode-and-ember");
    }

    /** Forgets everything on exit. For scenarios and tests. */
    public static SaveStore memory(Profile start) {
        return new SaveStore() {
            private Profile current = start;

            @Override
            public Loaded load() {
                return new Loaded(current, Source.NEW);
            }

            @Override
            public void save(Profile profile) {
                current = profile;
            }
        };
    }
}
