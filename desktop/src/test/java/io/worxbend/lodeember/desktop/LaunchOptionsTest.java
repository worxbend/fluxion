package io.worxbend.lodeember.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LaunchOptionsTest {
    @Test
    void readsACapture() {
        LaunchOptions o = LaunchOptions.parse("--scenario", "sandbox", "--seed", "7", "--frames", "90", "--screenshot", "a.png",
                "--press", "30:Enter", "--press", "40:D:20");
        assertTrue(o.capture());
        assertEquals("sandbox", o.scenario());
        assertEquals(7, o.seed());
        assertEquals(90, o.frames());
        assertEquals(new LaunchOptions.Press(40, "D", 20), o.presses().get(1));
    }

    @Test
    void plainStartIsNotACapture() {
        assertFalse(LaunchOptions.parse().capture());
    }

    @Test
    void mistakesAreNamed() {
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse("--sceanrio", "x"));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse("--frames", "0"));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse("--seed"));
    }
}
