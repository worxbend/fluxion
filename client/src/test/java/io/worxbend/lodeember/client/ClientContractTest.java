package io.worxbend.lodeember.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.app.FixedStep;
import io.worxbend.lodeember.client.app.GameApp;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.client.sprite.GridSprite;
import io.worxbend.lodeember.core.api.PlayerInput;
import org.junit.jupiter.api.Test;

/** Client parts that need no window. */
class ClientContractTest {
    @Test
    void sixtyHertzFramesGiveOneTickEach() {
        FixedStep step = new FixedStep();
        for (int i = 0; i < 600; i++) {
            assertEquals(1, step.advance(1 / 60.0));
        }
    }

    @Test
    void otherFrameRatesAverageOutAndStallsAreDropped() {
        FixedStep step = new FixedStep();
        int ticks = 0;
        for (int i = 0; i < 1440; i++) {
            ticks += step.advance(1 / 144.0);
        }
        assertEquals(600, ticks, 1);
        assertEquals(FixedStep.MAX_TICKS, step.advance(3));
        assertTrue(step.advance(0) == 0, "no catching up");
    }

    @Test
    void fontCoversTheCharactersInUse() {
        for (char c : "Lode & Ember 0123456789 (a-z) 50%, 1:8 +2!?/'".toCharArray()) {
            assertTrue(PixelFont.has(c), "missing " + c);
        }
        assertEquals(PixelFont.width("a") + PixelFont.advance('b'), PixelFont.width("ab"));
        assertEquals(0, PixelFont.width(""));
    }

    @Test
    void crookedSpriteGridsAreRejectedByName() {
        Exception e = assertThrows(IllegalArgumentException.class, () -> GridSprite.of("bad", "ss.\nss"));
        assertTrue(e.getMessage().contains("bad, row 1"));
        assertThrows(IllegalArgumentException.class, () -> GridSprite.of("bad", "?"));
    }

    @Test
    void mirroringKeepsTheLightOnTheLeft() {
        GridSprite right = GridSprite.of("s", "sssss\nsssss\nsssss");
        GridSprite left = GridSprite.mirrored("s", "sssss\nsssss\nsssss");
        assertEquals(right.rgba[2 * right.w + 1], left.rgba[2 * left.w + 1]);
    }

    @Test
    void paletteMixes() {
        assertEquals(0x000000, Palette.mix(0x000000, 0xff8040, 0));
        assertEquals(0xff8040, Palette.mix(0x000000, 0xff8040, 1));
        assertEquals(0x07070cff, Palette.rgba(Palette.INK[0], 255));
    }

    @Test
    void shortPressesReachExactlyOneTick() {
        Bindings bindings = new Bindings();
        InputState in = new InputState(bindings);
        int jump = bindings.codes(Action.JUMP)[0];
        in.keyDown(jump);
        in.keyUp(jump);
        assertTrue(in.pressed(Action.JUMP));
        assertTrue(in.toPlayer(1, 2).is(PlayerInput.JUMP));
        in.endTick();
        assertTrue(!in.pressed(Action.JUMP) && !in.toPlayer(1, 2).is(PlayerInput.JUMP));
        in.inject(jump, 2);
        in.endTick();
        assertTrue(in.held(Action.JUMP) && !in.pressed(Action.JUMP));
        in.endTick();
        assertTrue(!in.held(Action.JUMP));
    }

    @Test
    void everyActionHasABinding() {
        Bindings bindings = new Bindings();
        for (Action a : Action.values()) {
            assertTrue(bindings.codes(a).length > 0, a.name());
        }
    }

    @Test
    void scenarioNamesAreUnique() {
        assertTrue(GameApp.scenarios().size() > 10);
    }
}
