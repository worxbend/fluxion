package io.worxbend.lodeember.core.meta;

import java.io.Closeable;
import java.io.IOException;

/**
 * Loses nothing while the game is open: a profile that the store behind it refused is kept, handed out by the next
 * {@link #load}, and written by the next save or {@link #retry} that works.
 */
final class KeepingStore implements SaveStore, Closeable {
    private final SaveStore inner;
    /** Handed in, but not on the disk yet. */
    private Profile pending;
    /** The file is not ours to replace, so nothing is kept for it either. */
    private boolean tooNew;

    KeepingStore(SaveStore inner) {
        this.inner = inner;
    }

    @Override
    public synchronized Loaded load() {
        if (pending != null) {
            return new Loaded(pending, Source.MAIN);
        }
        Loaded loaded = inner.load();
        tooNew = loaded.source() == Source.TOO_NEW;
        return loaded;
    }

    @Override
    public synchronized void save(Profile profile) throws IOException {
        pending = tooNew ? null : profile;
        inner.save(profile);
        pending = null;
    }

    @Override
    public synchronized boolean unsaved() {
        return pending != null;
    }

    @Override
    public synchronized boolean retry() {
        if (pending != null) {
            try {
                save(pending);
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }
        return true;
    }

    @Override
    public synchronized boolean locked() {
        return inner.locked();
    }

    @Override
    public synchronized void close() throws IOException {
        if (inner instanceof Closeable files) {
            files.close();
        }
    }
}
