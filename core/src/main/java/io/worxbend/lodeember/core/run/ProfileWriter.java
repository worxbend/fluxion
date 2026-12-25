package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Writes the profile on one background thread. When saves pile up only the newest is written. */
final class ProfileWriter {
    private final SaveStore store;
    private final AtomicReference<Profile> newest = new AtomicReference<>();
    private final AtomicBoolean failed = new AtomicBoolean();
    private final ExecutorService thread = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "profile-writer");
        // The process may end without close; the store is safe against that at every step.
        t.setDaemon(true);
        return t;
    });

    ProfileWriter(SaveStore store) {
        this.store = store;
    }

    void save(Profile profile) {
        newest.set(profile);
        thread.execute(this::write);
    }

    private void write() {
        Profile p = newest.getAndSet(null);
        if (p == null) {
            return;
        }
        try {
            store.save(p);
        } catch (IOException | RuntimeException e) {
            failed.set(true);
        }
    }

    /** True once after a write went wrong. */
    boolean takeFailure() {
        return failed.getAndSet(false);
    }

    /** Waits until everything handed in so far is written. */
    void flush() {
        try {
            thread.submit(() -> {}).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    void close() {
        if (!thread.isShutdown()) {
            flush();
            thread.shutdown();
        }
    }
}
