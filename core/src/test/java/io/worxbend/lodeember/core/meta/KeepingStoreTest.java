package io.worxbend.lodeember.core.meta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.meta.SaveStore.Source;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the disk refuses is not lost while the game is open. */
class KeepingStoreTest {
    private static final Profile OLD = Profile.fresh(1).withBank(Map.of("res.iron", 11));
    private static final Profile NEW = Profile.fresh(1).withBank(Map.of("res.iron", 61));

    @TempDir
    private Path dir;
    private boolean full;

    private KeepingStore store() {
        return new KeepingStore(new FileSaveStore(dir, () -> 42, _ -> {
            if (full) {
                throw new IOException("disk full");
            }
        }));
    }

    @Test
    void aRefusedProfileIsHandedOutUntilItIsWritten() throws Exception {
        try (KeepingStore s = store()) {
            s.save(OLD);
            assertFalse(s.unsaved());
            full = true;
            assertThrows(IOException.class, () -> s.save(NEW));
            assertTrue(s.unsaved());
            assertEquals(new SaveStore.Loaded(NEW, Source.MAIN), s.load());
            assertFalse(s.retry());
            assertTrue(s.unsaved());
            full = false;
            assertTrue(s.retry());
            assertFalse(s.unsaved());
        }
        try (KeepingStore s = store()) {
            assertEquals(new SaveStore.Loaded(NEW, Source.MAIN), s.load());
        }
    }

    @Test
    void aSecondCopyIsToldAndNeverWritesOverTheFirst() throws Exception {
        try (KeepingStore second = store()) {
            try (KeepingStore first = store()) {
                first.save(OLD);
                assertFalse(first.locked());
                assertEquals(OLD, second.load().profile());
                assertTrue(second.locked());
                assertThrows(IOException.class, () -> second.save(NEW));
                assertEquals(NEW, second.load().profile());
                first.save(OLD.withSeals(3));
            }
            assertFalse(second.retry(), "the first copy got further");
            assertTrue(second.locked());
        }
        try (KeepingStore s = store()) {
            assertEquals(OLD.withSeals(3), s.load().profile());
        }
    }

    @Test
    void aSecondCopySavesOnceTheFirstIsGoneWithoutChanges() throws Exception {
        try (KeepingStore second = store()) {
            try (KeepingStore first = store()) {
                first.save(OLD);
                assertEquals(OLD, second.load().profile());
                assertThrows(IOException.class, () -> second.save(NEW));
            }
            assertFalse(second.locked());
            assertTrue(second.retry());
        }
        try (KeepingStore s = store()) {
            assertEquals(NEW, s.load().profile());
        }
    }

    @Test
    void nothingIsKeptForASaveFromANewerGame() throws Exception {
        String future = "{\"format\":\"lode-ember-profile\",\"version\":99,\"crc32\":\"?\",\"data\":[1]}";
        Files.writeString(dir.resolve("profile.json"), future);
        try (KeepingStore s = store()) {
            assertEquals(Source.TOO_NEW, s.load().source());
            assertThrows(IOException.class, () -> s.save(NEW));
            assertFalse(s.unsaved());
            assertTrue(s.retry());
            assertEquals(Source.TOO_NEW, s.load().source());
        }
        assertEquals(future, Files.readString(dir.resolve("profile.json")));
    }
}
