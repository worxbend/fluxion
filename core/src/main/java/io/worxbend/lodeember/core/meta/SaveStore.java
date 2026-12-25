package io.worxbend.lodeember.core.meta;

import java.io.IOException;

/** Keeps the profile between sessions. See engine.md section 12 for the file format. */
public interface SaveStore {
    /** Never throws for bad data: falls back to the backup, then to a new profile, and says which. */
    Loaded load();

    /** Atomic: after a crash either the old or the new profile is there. */
    void save(Profile profile) throws IOException;

    enum Source { MAIN, BACKUP, NEW, NEW_AFTER_DAMAGE, TOO_NEW }

    record Loaded(Profile profile, Source source) {}
}
