package io.worxbend.lodeember.core.meta;

/** Where the launcher gets its store from. */
public final class SaveStores {
    private SaveStores() {}

    /**
     * The player's real save. NOT PERSISTENT YET: the progression workstream replaces this with files under
     * {@code $XDG_DATA_HOME/lode-and-ember}.
     */
    public static SaveStore standard() {
        return memory(Profile.fresh(System.nanoTime()));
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
