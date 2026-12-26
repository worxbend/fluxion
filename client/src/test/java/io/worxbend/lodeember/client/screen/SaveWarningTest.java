package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.scenario.Arena;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A run that could not be saved, seen from the title. */
class SaveWarningTest {
    @TempDir
    private Path dir;

    private void play(SaveStore disk, Profile profile) {
        try (Expedition run = Expedition.start(new RunSetup(RunSpec.first(1), profile, disk, new Arena()), _ -> { })) {
            RunContext inside = run;
            inside.loot().stow("res.iron", 9);
            run.tick(PlayerInput.NONE);
        }
    }

    @Test
    void theTitleKeepsWhatTheDiskRefusedAndWritesItLater() throws Exception {
        // A file where the folder should be refuses every save.
        Path folder = dir.resolve("game");
        Files.writeString(folder, "in the way");
        SaveStore disk = SaveStores.inFolder(folder);
        assertNull(TitleScreen.warning(disk));
        play(disk, Profile.fresh(1).withBank(Map.of("res.iron", 50)));
        assertEquals(59, disk.load().profile().banked("res.iron"));
        assertEquals("Not saved yet. The game will try again", TitleScreen.warning(disk));
        Files.delete(folder);
        assertTrue(disk.retry());
        assertNull(TitleScreen.warning(disk));
        ((AutoCloseable) disk).close();
        assertEquals(59, SaveStores.inFolder(folder).load().profile().banked("res.iron"));
    }

    @Test
    void aSecondCopyIsWarned() throws Exception {
        SaveStore first = SaveStores.inFolder(dir);
        first.save(Profile.fresh(1));
        SaveStore second = SaveStores.inFolder(dir);
        assertNull(TitleScreen.warning(first));
        assertEquals("Another copy of the game is open. Nothing will be saved here", TitleScreen.warning(second));
        ((AutoCloseable) first).close();
        ((AutoCloseable) second).close();
    }
}
