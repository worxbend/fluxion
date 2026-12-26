package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input.Keys;
import io.worxbend.lodeember.client.app.Navigator;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.app.SettingsFile;
import io.worxbend.lodeember.client.audio.AudioOut;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.client.input.InputState;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The settings under a mouse, without a window. */
class SettingsScreenTest {
    private final Settings settings = new Settings();
    private final Bindings bindings = new Bindings();
    private final InputState in = new InputState(bindings);
    private final Services services = new Services(null, null, AudioOut.silent(), settings, new SettingsFile(null), bindings, null, new Navigator());

    private void tick(UiScreen screen) {
        screen.buttons.begin();
        screen.layout(480, 270);
        screen.buttons.tick(in);
        in.endTick();
    }

    /** The value of a row begins 110 px from its right edge. */
    private static final int VALUE_X = 60 + 8 + 340 - 110;
    private static final int FIRST_ROW = 50 + 2 + 7;

    private void click(UiScreen screen, float x, float y) {
        in.point(x - 1, y);
        tick(screen);
        in.point(x, y);
        in.keyDown(Bindings.mouse(0));
        tick(screen);
    }

    private void release(UiScreen screen) {
        in.keyUp(Bindings.mouse(0));
        tick(screen);
    }

    @Test
    void aClickOnABarSetsWhatIsThere() {
        SettingsScreen screen = new SettingsScreen(services, "SOUND");
        settings.volume = 0.7f;
        click(screen, VALUE_X + 70 * 0.25f, FIRST_ROW);
        assertEquals(0.25f, settings.volume, 0.03f);
        in.point(VALUE_X + 70 * 0.6f, 200);
        tick(screen);
        assertEquals(0.6f, settings.volume, 0.03f, "a drag goes on wherever the mouse strays");
        in.point(5, 5);
        tick(screen);
        assertEquals(0, settings.volume, 1e-6);
        release(screen);
        in.point(VALUE_X + 60, FIRST_ROW);
        tick(screen);
        assertEquals(0, settings.volume, 1e-6, "let go is let go");
        in.keyDown(Keys.RIGHT);
        tick(screen);
        assertEquals(0.1f, settings.volume, 1e-6, "keys keep their steps of ten");
    }

    @Test
    void theLeftArrowOfAChoiceGoesBack() {
        SettingsScreen screen = new SettingsScreen(services, "VIDEO");
        settings.reticleSize = 1;
        int row = FIRST_ROW + 5 * 16;
        click(screen, VALUE_X + 2, row);
        assertEquals(0, settings.reticleSize);
        release(screen);
        click(screen, VALUE_X + 40, row);
        assertEquals(1, settings.reticleSize);
        release(screen);
        click(screen, 100, row);
        assertEquals(2, settings.reticleSize);
    }

    @Test
    void barsHaveWholeSteps() {
        assertEquals(0.25f, SettingsScreen.onBar(17, 0, 0.05f), 1e-6);
        assertEquals(0.6f, SettingsScreen.onBar(-30, 0.6f, 0.05f), 1e-6);
        assertEquals(1, SettingsScreen.onBar(300, 0.6f, 0.05f), 1e-6);
        assertEquals(0.8f, SettingsScreen.onBar(43, 0.5f, 0.1f), 1e-6);
    }

    @Test
    void assistsMoveInTenths() {
        SettingsScreen screen = new SettingsScreen(services, "ASSISTS");
        int row = FIRST_ROW + 11 + 6;
        click(screen, VALUE_X + 1, row);
        assertEquals(0.5f, settings.damageTaken, 1e-6);
        release(screen);
        in.keyDown(Keys.RIGHT);
        tick(screen);
        assertEquals(0.6f, settings.damageTaken, 1e-6);
    }

    @Test
    void takenKeysCanBeSwapped() {
        assertEquals(List.of(Action.RIGHT), bindings.others(Action.RELOAD, Keys.D));
        assertEquals(List.of(), bindings.others(Action.RELOAD, Keys.R), "its own key is no clash");
        bindings.swap(Action.RELOAD, 0, Keys.D, Action.RIGHT);
        assertArrayEquals(new int[] {Keys.D}, bindings.codes(Action.RELOAD));
        assertArrayEquals(new int[] {Keys.R}, bindings.codes(Action.RIGHT));
        assertFalse(bindings.canSwap(Action.JUMP, 1, Action.RIGHT), "nothing to give, and it would have no key left");
        bindings.set(Action.RIGHT, 1, Keys.L);
        assertTrue(bindings.canSwap(Action.JUMP, 1, Action.RIGHT));
        bindings.swap(Action.JUMP, 1, Keys.R, Action.RIGHT);
        assertArrayEquals(new int[] {Keys.SPACE, Keys.R}, bindings.codes(Action.JUMP));
        assertArrayEquals(new int[] {Keys.L}, bindings.codes(Action.RIGHT));
    }

    @Test
    void escapeDoesNotAnswerTheFirstQuestion() {
        FirstStartScreen screen = new FirstStartScreen(services);
        services.screens().push(screen);
        screen.back();
        assertFalse(settings.asked);
        assertEquals(screen, services.screens().top());
    }
}
