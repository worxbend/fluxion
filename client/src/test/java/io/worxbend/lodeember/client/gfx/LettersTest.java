package io.worxbend.lodeember.client.gfx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.TaskTypes;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.Weapons;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LettersTest {
    /** A key in a text, see {@code Rich}. */
    private static final Pattern KEY = Pattern.compile("\\{([A-Z_0-9]+)}");

    private static void assertDrawable(String text) {
        for (char c : text.toCharArray()) {
            assertTrue(c == ' ' || PixelFont.has(c), "no letter for '" + c + "' in: " + text);
        }
    }

    @Test
    void everyNameAndDescriptionCanBeWritten() {
        Weapons.ALL.all().forEach(d -> assertDrawable(d.name() + d.about()));
        Tools.ALL.all().forEach(d -> assertDrawable(d.name() + d.about()));
        StructureTypes.ALL.all().forEach(d -> assertDrawable(d.name() + d.about()));
        Buildings.ALL.all().forEach(d -> assertDrawable(d.name() + d.about()));
        Upgrades.ALL.all().forEach(d -> assertDrawable(d.name() + d.about()));
        ContractTypes.ALL.all().forEach(d -> assertDrawable(d.name() + d.about()));
        Resources.ALL.all().forEach(d -> assertDrawable(d.name()));
        EnemyTypes.ALL.all().forEach(d -> assertDrawable(d.name()));
        Biomes.BY_TIER.forEach(b -> assertDrawable(b.name()));
        Feats.ALL.all().forEach(f -> assertDrawable(f.group() + f.name() + f.about() + (f.secret() ? f.clue() : "")));
        TaskTypes.ALL.all().forEach(t -> assertDrawable(t.text(1)));
    }

    /** Reads the sources: a text with a letter the font lacks would only show up on the one screen that uses it. */
    @Test
    void everyTextInTheClientCanBeWritten() throws IOException {
        Pattern literal = Pattern.compile("\"((?:[^\"\\\\\\n]|\\\\.)*)\"");
        int found = 0;
        for (String folder : List.of("screen", "input", "audio")) {
            Path dir = Path.of("src/main/java/io/worxbend/lodeember/client", folder);
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : files.toList()) {
                    Matcher m = literal.matcher(Files.readString(f));
                    while (m.find()) {
                        String text = m.group(1).translateEscapes().replace("\n", "");
                        Matcher key = KEY.matcher(text);
                        while (key.find()) {
                            // Throws if there is no such action.
                            Action.valueOf(key.group(1));
                        }
                        assertDrawable(folder.equals("screen") ? KEY.matcher(text).replaceAll("") : text);
                        found++;
                    }
                }
            }
        }
        assertTrue(found > 300, "only " + found + " texts found");
    }

    @Test
    void glyphsAreEvenAndEveryResourceHasOne() {
        for (Glyph g : Glyph.values()) {
            for (int y = 0; y < g.h; y++) {
                for (int x = 0; x < g.w; x++) {
                    g.pixel(x, y);
                }
            }
            assertTrue(g.w <= 12 && g.h <= 12, g + " does not fit its box");
        }
        assertEquals(Resources.ALL.size(), Resources.ALL.all().stream().map(r -> Glyph.ofResource(r.id())).distinct().count());
    }

    @Test
    void arrowsPointWhereTheyShould() {
        assertEquals(Glyph.ARROW_RIGHT, Glyph.arrow(10, 1));
        assertEquals(Glyph.ARROW_UP, Glyph.arrow(0, -3));
        assertEquals(Glyph.ARROW_DOWN_LEFT, Glyph.arrow(-5, 5));
    }

    @Test
    void wrappedLinesFitAndLoseNothing() {
        String text = "Bag filling up. Loot is only safe at the Vault: take the gate home";
        List<String> lines = PixelFont.wrap(text, 90);
        assertTrue(lines.size() > 2);
        lines.forEach(l -> assertTrue(PixelFont.width(l) <= 90, l));
        assertEquals(text, String.join(" ", lines));
        assertTrue(PixelFont.width(PixelFont.fit(text, 60)) <= 60);
        assertEquals("short", PixelFont.fit("short", 60));
    }

    @Test
    void largeTextIsHalfAgainAsBigInWholePixels() {
        assertEquals(3, Canvas.uiScale(2));
        assertEquals(4, Canvas.uiScale(3));
        assertEquals(6, Canvas.uiScale(4));
    }
}
