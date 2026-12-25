package io.worxbend.lodeember.core.cell;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Runs numbered jobs on the calling thread and a few parked daemon threads. Jobs are handed out in ascending order, so a
 * job may wait for one with a lower number: that one is already running somewhere.
 *
 * <p>The caller waits for finished jobs, never for woken threads. A thread the system is slow to schedule simply finds
 * nothing left to do.
 */
final class WorkerPool implements AutoCloseable {
    interface Job {
        /** @param worker 0 for the caller, below {@link #threads()}; no two running jobs share one */
        void run(int index, int worker);
    }

    private static final int SPINS = 2000;

    private final int threads;
    private final Thread[] workers;
    private final ReentrantLock inUse = new ReentrantLock();
    /** Epoch in the high half, then 16 bits each for job count and next job. One word, so no claim can mix two runs. */
    private final AtomicLong ticket = new AtomicLong();
    private final AtomicInteger finished = new AtomicInteger();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    /** Written before the ticket, read only after a successful claim. */
    private Job job;
    private volatile boolean closed;

    /** @param threads including the caller */
    WorkerPool(int threads) {
        this.threads = threads;
        workers = new Thread[threads - 1];
    }

    private static final class Shared {
        static final WorkerPool POOL = new WorkerPool(defaultThreads());
    }

    /** One pool for the whole process, so that runs nobody closes cannot leak threads. Never close it. */
    static WorkerPool shared() {
        return Shared.POOL;
    }

    /** Leaves room for the desktop and the graphics driver; more than six threads gain nothing on this window size. */
    static int defaultThreads() {
        int cores = Runtime.getRuntime().availableProcessors();
        int wanted = Integer.getInteger("lodeember.threads", Math.clamp(cores - (cores > 4 ? 2 : 1), 1, 6));
        return Math.clamp(wanted, 1, 64);
    }

    int threads() {
        return threads;
    }

    /**
     * Runs jobs 0 to {@code size - 1} and returns when all are done. If another caller is using the pool, does the work
     * alone. An exception in a job does not stop the others; the first one is rethrown here.
     *
     * @param wanted threads worth waking, including the caller
     */
    void run(Job work, int size, int wanted) {
        int use = Math.min(Math.min(wanted, threads), size);
        if (use <= 1 || !inUse.tryLock()) {
            for (int i = 0; i < size; i++) {
                work.run(i, 0);
            }
            return;
        }
        try {
            if (size > 0xFFFF) {
                throw new IllegalArgumentException("Too many jobs: " + size);
            }
            job = work;
            failure.set(null);
            finished.set(0);
            long epoch = (ticket.get() >>> 32) + 1 & 0xFFFFFFFFL;
            ticket.set(epoch << 32 | (long) size << 16);
            for (int i = 0; i < use - 1; i++) {
                wake(i);
            }
            drain(0);
            for (int spins = 0; finished.get() < size; spins++) {
                relax(spins);
            }
            job = null;
            Throwable t = failure.get();
            if (t instanceof Error e) {
                throw e;
            } else if (t != null) {
                throw new IllegalStateException("Cell worker failed", t);
            }
        } finally {
            inUse.unlock();
        }
    }

    /** One step of waiting: spin first, then let others have the core, for a machine with more work than cores. */
    static void relax(int spins) {
        if (spins < SPINS) {
            Thread.onSpinWait();
        } else if (spins < 2 * SPINS) {
            Thread.yield();
        } else {
            LockSupport.parkNanos(50_000);
        }
    }

    private void wake(int i) {
        if (workers[i] == null) {
            workers[i] = Thread.ofPlatform().daemon().name("cells-" + (i + 1)).start(() -> work(i + 1));
        } else {
            LockSupport.unpark(workers[i]);
        }
    }

    private void work(int worker) {
        while (!closed) {
            drain(worker);
            LockSupport.park(this);
        }
    }

    private void drain(int worker) {
        while (true) {
            long t = ticket.get();
            int next = (int) t & 0xFFFF;
            if (next >= ((int) t >>> 16)) {
                return;
            }
            if (!ticket.compareAndSet(t, t + 1)) {
                continue;
            }
            try {
                job.run(next, worker);
            } catch (Throwable e) {
                failure.compareAndSet(null, e);
            } finally {
                finished.incrementAndGet();
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        for (Thread t : workers) {
            LockSupport.unpark(t);
        }
    }
}
