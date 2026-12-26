package io.worxbend.lodeember.core.meta;

import java.io.IOException;

/** Keeps the profile between sessions. See engine.md section 12 for the file format. */
public interface SaveStore {
    /** Never throws for bad data: falls back to the backup, then to a new profile, and says which. */
    Loaded load();

    /** Atomic: after a crash either the old or the new profile is there. */
    void save(Profile profile) throws IOException;

    /** True while the newest profile is kept in memory only, because the last save failed. */
    default boolean unsaved() {
        return false;
    }

    /** Tries once more to write what {@link #unsaved} speaks of. True if nothing is left to write. */
    default boolean retry() {
        return true;
    }

    /** True if another copy of the game holds these files, so that nothing can be saved here. */
    default boolean locked() {
        return false;
    }

    enum Source { MAIN, BACKUP, NEW, NEW_AFTER_DAMAGE, TOO_NEW }

    record Loaded(Profile profile, Source source) {}
}
