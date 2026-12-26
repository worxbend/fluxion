package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input.Keys;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.audio.AudioOut;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.client.input.InputState;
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

    /** Holds E for so many ticks on the button that sells, as somebody would who does not look. */
    private static void hold(SummaryScreen screen, InputState in, int ticks) {
        in.keyDown(Keys.E);
        for (int i = 0; i <= ticks; i++) {
            if (i == ticks) {
                in.keyUp(Keys.E);
            }
            screen.buttons.begin();
            screen.layout(480, 270);
            screen.buttons.tick(in);
            in.endTick();
        }
    }

    @Test
    void theSummarySellsOneLevelPerHoldAndTheDiskHasIt() throws Exception {
        SaveStore disk = SaveStores.inFolder(dir);
        Profile rich = Profile.fresh(1).withBank(Map.of("res.iron", 900, "res.coal", 900, "res.gold", 900));
        disk.save(rich);
        Services services = new Services(null, null, AudioOut.silent(), new Settings(), null, new Bindings(), disk, null);
        try (Expedition run = Expedition.start(new RunSetup(RunSpec.first(1), rich, disk, new Arena()), _ -> { })) {
            SummaryScreen screen = new SummaryScreen(services, SummaryScreen.Outcome.of(run));
            InputState in = new InputState(services.bindings());
            screen.hurry();
            hold(screen, in, 60);
            assertEquals(rich, disk.load().profile(), "the focus is not on the purchase");
            screen.buttons.focus("buy");
            hold(screen, in, 300);
            Profile once = disk.load().profile();
            assertEquals(rich.buildings().size() + 1, once.buildings().size(), "holding on buys nothing more: " + once.buildings());
            hold(screen, in, 30);
            assertEquals(rich.buildings().size() + 2, disk.load().profile().buildings().size());
            for (int i = 0; i < 40; i++) {
                hold(screen, in, 30);
            }
            assertNull(Goals.affordable(disk.load().profile()));
            assertTrue(disk.load().profile().bank().values().stream().allMatch(n -> n > 0));
            assertEquals("next", screen.buttons.focus());
        }
        Profile last = disk.load().profile();
        ((AutoCloseable) disk).close();
        assertEquals(last, SaveStores.inFolder(dir).load().profile());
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
