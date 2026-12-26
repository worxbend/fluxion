package io.worxbend.lodeember.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.audio.KnownSounds;
import io.worxbend.lodeember.client.screen.KnownTexts;
import io.worxbend.lodeember.client.sprite.KnownSprites;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Core and client share plain strings: sounds, effects, notices, animations and props. At run time a wrong one shows a box,
 * stays silent or does nothing. Here it fails, because this reads the sources and asks the tables of the client.
 */
class IdsTest {
    private static final Path CORE = Path.of("..", "core", "src", "main", "java", "io", "worxbend", "lodeember", "core");
    private static final Path CLIENT = Path.of("src", "main", "java", "io", "worxbend", "lodeember", "client");

    private static String read(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The first group of every match in all sources below a folder. */
    private static Set<String> find(Path folder, String regex) throws IOException {
        Pattern pattern = Pattern.compile(regex);
        Set<String> found = new TreeSet<>();
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java") && !f.endsWith("RenderScenarios.java")).toList()) {
                Matcher m = pattern.matcher(read(p));
                while (m.find()) {
                    found.add(m.group(1));
                }
            }
        }
        assertTrue(!found.isEmpty(), "nothing found by " + regex);
        return found;
    }

    private static void all(Set<String> ids, Predicate<String> known) {
        assertEquals(List.of(), ids.stream().filter(known.negate()).toList(), "unknown ids");
    }

    @Test
    void everySoundHasARecipe() throws IOException {
        // Not the beginnings of ids that are put together, such as "sfx.step_".
        String sound = "\"(sfx\\.[a-z0-9_]*[a-z0-9])\"";
        Predicate<String> known = id -> KnownSounds.has(id) || id.equals("sfx.step") || id.equals("sfx.explosion");
        all(find(CORE, sound), known);
        all(find(CLIENT, sound), known);
    }

    @Test
    void everyNoticeAndWaitHasWords() throws IOException {
        all(find(CORE, "\"(msg\\.[a-z0-9_]+)\""), KnownTexts::message);
        all(find(CORE, "new Channel\\(\"([a-z_]+)\""), KnownTexts::channel);
    }

    @Test
    void everyEffectIsDrawn() throws IOException {
        String effects = read(CLIENT.resolve("render/Effects.java"));
        all(find(CORE, "cue\\(\"(vfx\\.[a-z_]+)\""), id -> effects.contains("case \"" + id + "\""));
        // Lines are told apart by a word in the id.
        all(find(CORE, "Beam\\(\"(vfx\\.[a-z_]+)\""),
                id -> Set.of("vfx.arc", "vfx.cryo", "vfx.flame", "vfx.flame_cone", "vfx.siphon").contains(id));
    }

    @Test
    void everyShotHasAPicture() throws IOException {
        // Fast shots are drawn as tracers.
        all(find(CORE, "\"(shot\\.[a-z_]+)\""), id -> KnownSprites.has(id) || Set.of("shot.flame", "shot.ice").contains(id));
    }

    @Test
    void everyPropHasAPicture() throws IOException {
        // Gate and crucible are drawn from the network and from cells, the Ascender's tower as prop.ascender.
        all(find(CORE, "\"((?:prop|poi|bld)\\.[a-z_]+)\""),
                id -> KnownSprites.has(id) || Set.of("prop.gate", "prop.crucible", "bld.ascender").contains(id));
    }

    @Test
    void everyEnemyAnimationIsDrawn() throws IOException {
        Map<String, String> ids = Map.of("Skitterling", "enm.skitterling", "Cindertick", "enm.cindertick", "Gasbag", "enm.gasbag",
                "Borer", "enm.borer", "Spitter", "enm.spitter", "Rimeback", "enm.rimeback", "Magmaw", "enm.magmaw", "Lodeback",
                "enm.lodeback", "MotherFurnace", "boss.mother_furnace", "Glutton", "enm.glutton");
        Pattern call = Pattern.compile("show\\(([^;]*)\\);");
        Pattern word = Pattern.compile("\"([a-z]+)\"");
        Set<String> missing = new TreeSet<>();
        ids.forEach((file, id) -> {
            Matcher calls = call.matcher(read(CORE.resolve("enemy/" + file + ".java")));
            int seen = 0;
            while (calls.find()) {
                Matcher names = word.matcher(calls.group(1));
                while (names.find()) {
                    seen++;
                    if (!KnownSprites.moves(id, names.group(1))) {
                        missing.add(id + " " + names.group(1));
                    }
                }
            }
            assertTrue(seen > 0, file);
        });
        assertEquals(Set.of(), missing);
    }
}
