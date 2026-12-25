package io.worxbend.lodeember.core.cell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicIntegerArray;
import org.junit.jupiter.api.Test;

class WorkerPoolTest {
    @Test
    void everyJobRunsOnceInEveryRun() {
        try (WorkerPool pool = new WorkerPool(4)) {
            for (int run = 0; run < 2000; run++) {
                int size = run % 37;
                AtomicIntegerArray hits = new AtomicIntegerArray(37);
                pool.run((i, _) -> hits.incrementAndGet(i), size, 4);
                for (int i = 0; i < 37; i++) {
                    assertEquals(i < size ? 1 : 0, hits.get(i), "job " + i + " of " + size);
                }
            }
        }
    }

    @Test
    void anErrorReachesTheCallerAndThePoolStaysUsable() {
        try (WorkerPool pool = new WorkerPool(3)) {
            AtomicIntegerArray hits = new AtomicIntegerArray(20);
            AssertionError thrown = assertThrows(AssertionError.class, () -> pool.run((i, _) -> {
                hits.incrementAndGet(i);
                if (i == 7) {
                    throw new AssertionError("seven");
                }
            }, 20, 3));
            assertEquals("seven", thrown.getMessage());
            for (int i = 0; i < 20; i++) {
                assertEquals(1, hits.get(i));
            }
            pool.run((i, _) -> hits.incrementAndGet(i), 20, 3);
            assertEquals(2, hits.get(19));
        }
    }

    @Test
    void aBusyPoolLeavesTheSecondCallerToWorkAlone() {
        try (WorkerPool pool = new WorkerPool(2)) {
            Thread[] by = new Thread[2];
            pool.run((i, _) -> {
                if (i == 0) {
                    Thread other = new Thread(() -> pool.run((k, _) -> by[k] = Thread.currentThread(), 2, 2));
                    other.start();
                    try {
                        other.join();
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                    assertSame(other, by[0]);
                    assertSame(other, by[1]);
                }
            }, 2, 2);
        }
    }
}
