package io.worxbend.lodeember.core.meta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.meta.SaveStore.Source;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Saves survive crashes, damage and other versions. Only ever writes to temporary folders. */
class FileSaveStoreTest {
    @TempDir
    private Path dir;

    private static final Profile OLD = Profile.fresh(1).withBank(Map.of("res.iron", 11));
    private static final Profile NEW = new Profile(Map.of("res.iron", 22, "res.moonrock", 3), Map.of("bld.hearth", 2),
            Set.of("wpn.mortar"), Map.of("slot.0", "wpn.mortar"), 4, 7, 5, 2, Set.of("hint.move", "a \"b\" \\ \u00e9\n"),
            -8_000_000_000_000_000_001L, Map.of("com.home", 1, "best.msn.haul.2.1", 341));

    private FileSaveStore store() {
        return new FileSaveStore(dir, () -> 42);
    }

    private SaveStore.Loaded reload() throws IOException {
        try (FileSaveStore s = store()) {
            return s.load();
        }
    }

    private void save(Profile p) throws IOException {
        try (FileSaveStore s = store()) {
            s.save(p);
        }
    }

    @Test
    void everyFieldComesBackAndUnknownIdsAreKept() throws IOException {
        assertEquals(new SaveStore.Loaded(Profile.fresh(42), Source.NEW), reload());
        save(NEW);
        assertEquals(new SaveStore.Loaded(NEW, Source.MAIN), reload());
    }

    @Test
    void theFolderIsMadeWhenItIsMissing() throws IOException {
        Path deep = dir.resolve("a/b");
        try (FileSaveStore s = new FileSaveStore(deep, () -> 1)) {
            assertEquals(Source.NEW, s.load().source());
            s.save(OLD);
            assertEquals(OLD, s.load().profile());
        }
    }

    @Test
    void aCutAtAnyStepLeavesTheOldOrTheNewProfile() throws IOException {
        List<String> steps = new ArrayList<>();
        save(OLD);
        try (FileSaveStore s = new FileSaveStore(dir, () -> 1, steps::add)) {
            s.save(OLD);
        }
        assertTrue(steps.size() >= 10, steps.toString());
        for (int cut = 0; cut < steps.size(); cut++) {
            for (Path f : files()) {
                Files.delete(f);
            }
            save(OLD.withSeals(1));
            save(OLD);
            int stop = cut;
            int[] seen = {0};
            try (FileSaveStore s = new FileSaveStore(dir, () -> 1, _ -> {
                if (seen[0]++ == stop) {
                    throw new IOException("power cut");
                }
            })) {
                assertThrows(IOException.class, () -> s.save(NEW));
            }
            SaveStore.Loaded after = reload();
            assertEquals(Source.MAIN, after.source(), "cut before " + steps.get(cut));
            assertTrue(after.profile().equals(OLD) || after.profile().equals(NEW), "cut before " + steps.get(cut));
            save(NEW);
            assertEquals(NEW, reload().profile(), "and saving goes on after a cut before " + steps.get(cut));
        }
    }

    @Test
    void damageFallsBackToTheBackupAndIsKept() throws IOException {
        save(OLD);
        save(NEW);
        Path main = dir.resolve("profile.json");
        // One digit flipped: still JSON, but the checksum notices.
        String flipped = Files.readString(main).replace("\"res.iron\":22", "\"res.iron\":99");
        Files.writeString(main, flipped);
        assertEquals(new SaveStore.Loaded(OLD, Source.BACKUP), reload());
        assertEquals(flipped, Files.readString(dir.resolve("profile.damaged-1.json")));
        assertEquals(new SaveStore.Loaded(OLD, Source.BACKUP), reload(), "until the next save");
        save(NEW);
        assertEquals(new SaveStore.Loaded(NEW, Source.MAIN), reload());
    }

    @Test
    void everyPossibleTruncationIsNoticed() throws IOException {
        save(OLD);
        save(NEW);
        byte[] whole = Files.readAllBytes(dir.resolve("profile.json"));
        // Without the last line break it is still complete.
        for (int n = 0; n < whole.length - 1; n += 7) {
            String cut = new String(whole, 0, n, StandardCharsets.UTF_8);
            assertThrows(ProfileCodec.Damaged.class, () -> ProfileCodec.decode(cut), "cut at " + n);
        }
    }

    @Test
    void bothDamagedStartsANewProfileAndLosesNothing() throws IOException {
        save(OLD);
        save(NEW);
        Files.writeString(dir.resolve("profile.json"), "{");
        Files.write(dir.resolve("profile.json.bak"), new byte[] {(byte) 0xff, 0, 1});
        assertEquals(new SaveStore.Loaded(Profile.fresh(42), Source.NEW_AFTER_DAMAGE), reload());
        assertTrue(Files.exists(dir.resolve("profile.damaged-1.json")));
        assertTrue(Files.exists(dir.resolve("profile.damaged-2.json")));
        save(OLD);
        assertEquals(new SaveStore.Loaded(OLD, Source.MAIN), reload());
    }

    @Test
    void damageWhileTheGameRunsNeverReachesTheBackup() throws IOException {
        try (FileSaveStore s = store()) {
            s.save(OLD);
            s.save(OLD.withSeals(1));
            Files.writeString(dir.resolve("profile.json"), "rubbish");
            s.save(NEW);
            Files.writeString(dir.resolve("profile.json"), "rubbish");
            assertEquals(new SaveStore.Loaded(OLD, Source.BACKUP), s.load());
        }
    }

    @Test
    void aNewerFileIsNeverWrittenOver() throws IOException {
        String future = "{\"format\":\"lode-ember-profile\",\"version\":99,\"crc32\":\"?\",\"data\":[1]}";
        Files.writeString(dir.resolve("profile.json"), future);
        assertEquals(Source.TOO_NEW, reload().source());
        assertThrows(IOException.class, () -> save(NEW));
        assertEquals(future, Files.readString(dir.resolve("profile.json")));
    }

    @Test
    void aSecondCopyOfTheGameMayReadButNotWrite() throws IOException {
        try (FileSaveStore first = store(); FileSaveStore second = store()) {
            first.save(OLD);
            assertEquals(OLD, second.load().profile());
            assertThrows(IOException.class, () -> second.save(NEW));
            assertEquals(OLD, first.load().profile());
        }
        save(NEW);
        assertEquals(NEW, reload().profile());
    }

    @Test
    void theStoredExampleOfEveryVersionLoads() throws Exception {
        for (int v = 1; v <= ProfileCodec.VERSION; v++) {
            try (var in = getClass().getResourceAsStream("profile-v" + v + ".json")) {
                Profile p = ProfileCodec.decode(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                assertEquals(120, p.banked("res.iron"));
                assertEquals(2, p.level("bld.hearth"));
                assertEquals(Set.of("hint.move"), p.hintsDone());
            }
        }
    }

    @Test
    void theFolderFollowsTheXdgRules() {
        assertEquals(Path.of("/data/lode-and-ember"), SaveStores.folder(Map.of("XDG_DATA_HOME", "/data"), "/home/x"));
        Path usual = Path.of("/home/x/.local/share/lode-and-ember");
        assertEquals(usual, SaveStores.folder(Map.of(), "/home/x"));
        assertEquals(usual, SaveStores.folder(Map.of("XDG_DATA_HOME", ""), "/home/x"));
        assertEquals(usual, SaveStores.folder(Map.of("XDG_DATA_HOME", "relative"), "/home/x"));
    }

    @Test
    void jsonRejectsWhatItCannotKeep() {
        for (String bad : List.of("", "{", "[1,]", "{\"a\" 1}", "\"open", "1.5", "tru", "{} x", "\"\\u12\"", "[".repeat(100))) {
            assertThrows(Json.BadJson.class, () -> Json.parse(bad), bad);
        }
    }

    private List<Path> files() {
        try (var all = Files.list(dir)) {
            return all.toList();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void aSaveWithoutRecordsLoadsWithNone() throws Exception {
        Profile old = new Profile(NEW.bank(), NEW.buildings(), NEW.unlocked(), NEW.loadout(), 4, 7, 5, 2, NEW.hintsDone(), NEW.nextSeed());
        String text = ProfileCodec.encode(old);
        assertTrue(text.contains("\"records\":{}"));
        String body = text.substring(text.indexOf("\"data\":") + 7).replaceAll("\\}\\s*$", "").replace(",\"records\":{}", "");
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Profile read = ProfileCodec.decode("{\"format\":\"" + ProfileCodec.FORMAT + "\",\"version\":1,\"crc32\":\""
                + String.format("%08x", crc.getValue()) + "\",\"data\":" + body + "}");
        assertEquals(old, read);
        assertTrue(read.records().isEmpty());
        assertEquals(1, ProfileCodec.VERSION);
    }

    /** Written by the game as it was before there were feats, commit 9eba2c6. */
    @Test
    void aSaveFromBeforeTheFeatsLoadsAndGainsThem() throws Exception {
        try (var in = getClass().getResourceAsStream("profile-before-feats.json")) {
            Files.write(dir.resolve("profile.json"), in.readAllBytes());
        }
        SaveStore.Loaded old = reload();
        assertEquals(Source.MAIN, old.source());
        assertEquals(342, old.profile().records().get("best.msn.haul.1.1"));
        assertTrue(old.profile().records().keySet().stream().noneMatch(k -> k.startsWith("feat.") || k.startsWith("sum.") || k.startsWith("top.")));
        try (FileSaveStore s = store(); Expedition run = Scenario.named("test", "").withWorld(new Arena()).withProfile(old.profile()).start(1)) {
            run.tick(PlayerInput.NONE);
            run.tick(PlayerInput.NONE);
            run.command(new Command.Abandon());
            run.tick(PlayerInput.NONE);
            s.save(run.profile());
        }
        Profile now = reload().profile();
        assertEquals(1, now.records().get("feat.win"));
        assertEquals(1, now.records().get("top.level"));
        assertEquals(342, now.records().get("best.msn.haul.1.1"));
        assertEquals(1, ProfileCodec.VERSION);
    }
}
