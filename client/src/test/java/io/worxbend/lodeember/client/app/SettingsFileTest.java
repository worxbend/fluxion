package io.worxbend.lodeember.client.app;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input.Keys;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsFileTest {
    @TempDir
    Path dir;

    @Test
    void everythingComesBack() throws IOException {
        Path file = dir.resolve("deep/settings.json");
        Settings s = new Settings();
        s.shake = 0.3f;
        s.largeText = true;
        s.musicVolume = 0;
        s.drill = Settings.Press.TOGGLE;
        s.reticleColor = 3;
        Bindings b = new Bindings();
        b.set(Action.JUMP, 1, Keys.W);
        new SettingsFile(file).save(s, b);

        Settings t = new Settings();
        Bindings c = new Bindings();
        assertTrue(new SettingsFile(file).load(t, c));
        assertEquals(SettingsFile.write(s, b), SettingsFile.write(t, c));
        assertArrayEquals(new int[] {Keys.SPACE, Keys.W}, c.codes(Action.JUMP));
        try (Stream<Path> files = Files.list(file.getParent())) {
            assertEquals(1, files.count(), "nothing temporary left behind");
        }
    }

    @Test
    void badValuesKeepTheirDefaults() {
        Settings s = new Settings();
        SettingsFile.read("""
                {"settings": {"shake": 7, "musicVolume": "loud", "largeText": 1, "drill": "SOMETIMES", "reticleSize": 99,
                  "captions": true, "unknown": 5}, "bindings": 3}""", s, new Bindings());
        Settings fresh = new Settings();
        assertEquals(fresh.shake, s.shake);
        assertEquals(fresh.musicVolume, s.musicVolume);
        assertFalse(s.largeText);
        assertEquals(fresh.drill, s.drill);
        assertEquals(fresh.reticleSize, s.reticleSize);
        assertTrue(s.captions, "the good ones still count");
    }

    @Test
    void aDamagedOrMissingFileIsNoReasonToFail() throws IOException {
        Path file = dir.resolve("settings.json");
        assertFalse(new SettingsFile(file).load(new Settings(), new Bindings()));
        for (String text : new String[] {"", "{\"settings\": {", "[]", "null", "\u0000\u0001"}) {
            Files.writeString(file, text);
            Settings s = new Settings();
            new SettingsFile(file).load(s, new Bindings());
            assertEquals(new Settings().volume, s.volume);
        }
    }

    @Test
    void assistsSurviveARestartAndStayInTheirRange() {
        Path file = dir.resolve("settings.json");
        Settings s = new Settings();
        s.damageTaken = 0.7f;
        s.gameSpeed = 0.8f;
        new SettingsFile(file).save(s, new Bindings());
        Settings t = new Settings();
        new SettingsFile(file).load(t, new Bindings());
        assertEquals(0.7f, t.damage());
        assertEquals(1, t.speed(), "a tool counts ticks");
        t.live(true);
        assertEquals(0.8f, t.speed());
        t.damageTaken = 0;
        t.gameSpeed = 0;
        assertEquals(0.5f, t.damage(), "nobody becomes immortal by editing a file");
        assertEquals(0.6f, t.speed());
    }

    @Test
    void capturesTouchNoFile() {
        SettingsFile none = new SettingsFile(null);
        none.save(new Settings(), new Bindings());
        assertFalse(none.load(new Settings(), new Bindings()));
    }
}
