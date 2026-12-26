package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.DirectorView.Beat;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.Conditions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The numbers of game-design.md section 10. Minutes of play in one test take more than the usual limit on a busy machine. */
@Timeout(300)
class SwarmDirectorTest {
    /** Lets time pass for the director alone. What it sends is taken away at once. */
    private static void pass(Cave c, float seconds) {
        for (int i = Math.round(seconds * 60); i > 0; i--) {
            c.director.tick();
            clear(c);
        }
    }

    private static void clear(Cave c) {
        for (var v : c.swarm.living()) {
            c.swarm.enemy(v.id()).gone = true;
        }
        c.swarm.damage(TargetGroup.NONE, Damage.of(0, Damage.Kind.BULLET, TargetGroup.NONE));
        c.swarm.living().stream().findFirst().ifPresent(v -> c.swarm.damage(v.id(), Damage.of(0, Damage.Kind.BULLET, TargetGroup.NONE)));
    }

    private static Cave cycling() {
        Cave c = new Cave();
        c.fill(60, 440, 240, 100, Mat.AIR);
        c.fill(740, 440, 240, 100, Mat.AIR);
        c.run.player().teleport(520, Cave.FLOOR);
        c.director.mode(Director.Mode.CYCLE);
        return c;
    }

    @Test
    void the_budget_follows_the_table() {
        float[][] table = {{0, 28}, {3, 38.5f}, {6, 49}, {9, 59.5f}, {12, 70}, {15, 80.5f}, {18, 122.4f}};
        for (float[] row : table) {
            assertEquals(row[1], SwarmDirector.budget(row[0]), 0.5f, "minute " + row[0]);
        }
    }

    @Test
    void a_cycle_has_lull_build_and_surge_with_their_shares() {
        try (Cave c = cycling()) {
            List<Beat> beats = new ArrayList<>();
            c.run.events().on(GameEvent.BeatChanged.class, e -> beats.add(e.beat()));
            float[] earned = new float[Beat.values().length];
            float whole = 0;
            for (int i = 0; i < 180 * 60; i++) {
                c.director.tick();
                clear(c);
                float share = c.director.rate() * RunContext.DT / (SwarmDirector.budget(c.director.minute()) * 1.5f);
                earned[c.director.beat().ordinal()] += share;
                whole += share;
            }
            assertEquals(List.of(Beat.LULL, Beat.BUILD, Beat.SURGE, Beat.LULL, Beat.BUILD, Beat.SURGE, Beat.LULL).subList(0, 6),
                    beats.subList(0, 6));
            assertEquals(2, whole, 0.01f);
            assertEquals(0.30f, earned[Beat.LULL.ordinal()] / 2, 0.01f);
            assertEquals(0.30f, earned[Beat.BUILD.ordinal()] / 2, 0.01f);
            assertEquals(0.40f, earned[Beat.SURGE.ordinal()] / 2, 0.01f);
        }
    }

    @Test
    void nothing_comes_in_the_first_20_seconds() {
        try (Cave c = cycling()) {
            pass(c, 19);
            assertEquals(0, c.director.spent());
            pass(c, 30);
            assertTrue(c.director.spent() > 0);
        }
    }

    @Test
    void what_it_spends_is_what_it_earns() {
        try (Cave c = cycling()) {
            pass(c, 19);
            float earned = 0;
            for (int i = 0; i < 240 * 60; i++) {
                c.director.tick();
                clear(c);
                earned += c.director.minute() * 60 > SwarmDirector.QUIET ? c.director.rate() * RunContext.DT : 0;
            }
            assertEquals(earned, c.director.spent() + c.director.purse(), 1);
            assertTrue(c.director.purse() < 15, "and it does not hoard: " + c.director.purse());
        }
    }

    /** Whatever comes in one tick is one pack. */
    @Test
    void packs_have_every_size_meant_for_them() {
        try (Cave c = cycling()) {
            int[] calm = new int[9];
            int[] wave = new int[9];
            float earned = 0;
            for (int i = 0; i < 12 * 60 * 60; i++) {
                c.director.tick();
                int n = (int) c.swarm.living().stream().filter(v -> v.type().equals("enm.skitterling")).count();
                if (n > 0) {
                    (c.director.beat() == Beat.SURGE ? wave : calm)[n]++;
                }
                clear(c);
                earned += c.director.minute() * 60 > SwarmDirector.QUIET ? c.director.rate() * RunContext.DT : 0;
            }
            assertTrue(calm[1] > 5 && calm[2] > 5 && calm[3] > 5, java.util.Arrays.toString(calm));
            assertTrue(wave[3] > 5 && wave[4] > 5 && wave[5] > 5 && wave[6] > 5, java.util.Arrays.toString(wave));
            assertEquals(0, calm[7] + wave[7] + wave[8]);
            assertEquals(earned, c.director.spent(), earned * 0.05f, "the points stay the same");
        }
    }

    @Test
    void a_poor_purse_settles_for_a_smaller_pack() {
        try (Cave c = new Cave(RunSpec.first(1), Mat.STONE, List.of())) {
            c.fill(740, 440, 240, 100, Mat.AIR);
            c.run.player().teleport(520, Cave.FLOOR);
            c.director.mode(Director.Mode.CYCLE);
            float calm = 0;
            float longest = 0;
            for (int i = 0; i < 120 * 60; i++) {
                int before = c.director.spent();
                c.director.tick();
                clear(c);
                calm = c.director.spent() > before || c.director.minute() * 60 < 25 ? 0 : calm + RunContext.DT;
                longest = Math.max(longest, calm);
            }
            assertTrue(longest < 13, "nothing for " + longest + " s");
        }
    }

    @Test
    void it_grows_harder_and_brings_everyone_in_turn() {
        try (Cave c = cycling()) {
            TreeSet<String> early = new TreeSet<>();
            TreeSet<String> settled = new TreeSet<>();
            TreeSet<String> late = new TreeSet<>();
            List<Integer> elites = new ArrayList<>();
            int half = 0;
            for (int i = 0; i < 12.5f * 60 * 60; i++) {
                c.director.tick();
                if (c.swarm.living().stream().anyMatch(v -> v.type().equals("enm.lodeback"))) {
                    elites.add((int) c.director.minute());
                }
                for (var v : c.swarm.living()) {
                    (c.director.minute() < 1 ? early : c.director.minute() < 2 ? settled : late).add(v.type());
                }
                clear(c);
                if (i == 6 * 60 * 60) {
                    half = c.director.spent();
                }
            }
            assertEquals(new TreeSet<>(List.of("enm.skitterling", "enm.cindertick")), early);
            assertTrue(settled.contains("enm.borer"), "after 45 s in its layer: " + settled);
            assertTrue(late.containsAll(List.of("enm.borer", "enm.gasbag")), late.toString());
            assertEquals(List.of(4, 8, 12), elites, "lodebacks, one each time and for free");
            assertTrue(c.director.spent() - half > 1.3f * half, half + " then " + (c.director.spent() - half));
        }
    }

    /** What came in the first waves of a layer, one map of kinds per wave, and what was said before. */
    private record Waves(List<Map<String, Integer>> came, List<String> said, List<Float> ahead, float earned, float held) {}

    private static Waves waves(RunSpec spec, int mat, int cycles) {
        try (Cave c = new Cave(spec, mat, List.of())) {
            c.fill(60, 440, 240, 100, Mat.AIR);
            c.fill(740, 440, 240, 100, Mat.AIR);
            // For those who live in lava.
            c.fill(760, 520, 200, 20, Mat.LAVA);
            c.run.player().teleport(520, Cave.FLOOR);
            c.director.mode(Director.Mode.CYCLE);
            Waves w = new Waves(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), 0, 0);
            c.run.events().on(GameEvent.Notice.class, e -> {
                w.said.add(e.id());
                w.ahead.add(c.director.untilSurge());
            });
            float earned = 0;
            Beat last = Beat.CALM;
            for (int i = 0; i < cycles * 90 * 60; i++) {
                c.director.tick();
                if (c.director.beat() == Beat.SURGE) {
                    if (last != Beat.SURGE) {
                        w.came.add(new TreeMap<>());
                    }
                    c.swarm.living().forEach(v -> w.came.getLast().merge(v.type().substring(4), 1, Integer::sum));
                }
                last = c.director.beat();
                clear(c);
                earned += c.director.minute() * 60 > SwarmDirector.QUIET ? c.director.rate() * RunContext.DT : 0;
            }
            return new Waves(w.came, w.said, w.ahead, earned, c.director.spent() + c.director.purse());
        }
    }

    @Test
    void waves_have_themes_and_say_so_every_one_from_tier_two_on() {
        for (int tier = 1; tier <= 4; tier++) {
            Waves w = waves(new RunSpec(5, "msn.haul", tier, "res.iron", 60, 1, false), Mat.STONE, 4);
            boolean each = tier > 1;
            assertEquals(each ? 4 : 2, w.said.size(), "tier " + tier + w.said);
            for (int k = 0; k < w.said.size(); k++) {
                assertEquals(5, w.ahead.get(k), 0.05f);
                var came = w.came.get(each ? k : 2 * k + 1);
                String about = w.said.get(k).substring("msg.wave_".length());
                switch (about) {
                    case "borers" -> assertTrue(came.getOrDefault("borer", 0) >= 3, came.toString());
                    case "flood" -> assertTrue(came.get("skitterling") >= 18, came.toString());
                    case "spitters" -> assertTrue(came.getOrDefault("spitter", 0) >= 2, came.toString());
                    case "cinderticks" -> assertTrue(came.getOrDefault("cindertick", 0) >= 4, came.toString());
                    case "rimebacks" -> assertTrue(came.getOrDefault("rimeback", 0) >= 2, came.toString());
                    default -> assertTrue(about.equals("magmaws") && came.getOrDefault("magmaw", 0) >= 2, came.toString());
                }
            }
            assertEquals(w.earned, w.held, 1, "paid from the same purse");
        }
    }

    @Test
    void the_first_expedition_has_no_themes_and_keeps_the_old_minutes() {
        Waves w = waves(RunSpec.first(1), Mat.STONE, 3);
        assertEquals(List.of(), w.said);
        assertTrue(!w.came.get(0).containsKey("borer"), "minute 1: " + w.came);
    }

    @Test
    void a_boiler_puts_the_wave_off_and_it_is_announced_again() {
        try (Cave c = cycling()) {
            List<Float> ahead = new ArrayList<>();
            c.run.events().on(GameEvent.Notice.class, e -> ahead.add(c.director.untilSurge()));
            pass(c, 90 + 63);
            assertEquals(1, ahead.size());
            c.director.mode(Director.Mode.SURGE);
            pass(c, 20);
            c.director.mode(Director.Mode.CYCLE);
            pass(c, 10);
            assertEquals(2, ahead.size());
            assertEquals(5, ahead.get(1), 0.05f);
        }
    }

    @Test
    void savings_stop_at_forty_and_the_living_at_sixty() {
        try (Cave c = cycling()) {
            for (int i = 0; i < 6 * 60 * 60; i++) {
                c.director.tick();
                assertTrue(c.director.purse() <= SwarmDirector.PURSE);
                assertTrue(c.swarm.living().size() <= Swarm.LIMIT);
            }
            assertEquals(Swarm.LIMIT, c.swarm.living().size());
            assertEquals(SwarmDirector.PURSE, c.director.purse());
        }
    }

    @Test
    void noise_takes_points_from_the_next_lull() {
        try (Cave loud = cycling(); Cave quiet = cycling()) {
            pass(loud, 70);
            pass(quiet, 70);
            loud.run.events().emit(new GameEvent.Exploded(520, 500, 17));
            assertEquals(total(quiet), total(loud), 0.01f, "too small to hear");
            loud.run.events().emit(new GameEvent.Exploded(520, 500, 18));
            assertEquals(total(quiet) + 8, total(loud), 0.01f);
            pass(loud, 54);
            pass(quiet, 54);
            assertEquals(total(quiet), total(loud), 0.1f, "paid back by the end of the lull");
        }
    }

    private static float total(Cave c) {
        return c.director.spent() + c.director.purse();
    }

    @Test
    void the_weak_get_ten_seconds_of_mercy_once_a_cycle() {
        try (Cave weak = cycling(); Cave well = cycling()) {
            pass(weak, 60);
            pass(well, 60);
            weak.swarm.living();
            weak.run.targets().damage(TargetGroup.PLAYER, Damage.of(80, Damage.Kind.MELEE, TargetGroup.NONE));
            assertTrue(weak.run.player().health() < 25);
            float before = total(weak);
            float other = total(well);
            pass(weak, 4);
            pass(well, 4);
            assertEquals((total(well) - other) / 2, total(weak) - before, 0.1f);
            pass(weak, 10);
            pass(well, 10);
            before = total(weak);
            other = total(well);
            pass(weak, 10);
            pass(well, 10);
            assertEquals(total(well) - other, total(weak) - before, 0.1f, "only once");
        }
    }

    @Test
    void modes_change_the_flow() {
        try (Cave c = cycling()) {
            float build = 28 * 1.5f * 0.30f / 30;
            c.director.mode(Director.Mode.FLIGHT);
            assertEquals(build * 1.1f, c.director.rate(), 0.01f);
            assertEquals(Beat.BUILD, c.director.beat());
            c.director.mode(Director.Mode.SURGE);
            assertEquals(28 * 1.5f * 0.40f / 25, c.director.rate(), 0.01f);
            assertEquals(Beat.SURGE, c.director.beat());
            c.director.mode(Director.Mode.SIEGE);
            assertTrue(c.director.rate() * 75 >= 100);
            c.director.mode(Director.Mode.OFF);
            assertEquals(0, c.director.rate());
            pass(c, 100);
            assertEquals(0, c.director.minute(), "the clock waits for the first step out of the base");
        }
    }

    @Test
    void hazard_and_first_run_scale_it() {
        RunSpec plain = new RunSpec(1, "msn.haul", 1, "res.iron", 60, 1, false);
        float[] rates = new float[3];
        RunSpec[] specs = {plain, plain.withHazard(3), RunSpec.first(1)};
        for (int i = 0; i < 3; i++) {
            try (Cave c = new Cave(specs[i], Mat.STONE, List.of())) {
                c.director.mode(Director.Mode.CYCLE);
                rates[i] = c.director.rate();
            }
        }
        assertEquals(1.5f, rates[1] / rates[0], 0.001f);
        assertEquals(0.6f, rates[2] / rates[0], 0.001f);
    }

    @Test
    void a_siege_comes_from_both_sides_at_once() {
        try (Cave c = new Cave()) {
            c.run.player().teleport(512, 192);
            c.director.mode(Director.Mode.SIEGE);
            boolean left = false;
            boolean right = false;
            for (int i = 0; i < 20 * 60; i++) {
                c.director.tick();
                for (var v : c.swarm.living()) {
                    left |= v.body().centerX() < 302;
                    right |= v.body().centerX() > 722;
                }
                clear(c);
            }
            assertTrue(left && right);
            pass(c, 55);
            assertTrue(c.director.spent() >= 95, "at least 100 points, less what is left over: " + c.director.spent());
        }
    }

    @Test
    void the_acts_of_a_siege_share_the_points_and_differ() {
        for (int tier = 1; tier <= 4; tier++) {
            RunSpec spec = new RunSpec(1, "msn.haul", tier, "res.iron", 60, 1, false);
            try (Cave c = new Cave(spec, Mat.STONE, List.of()); Cave plain = new Cave(spec, Mat.STONE, List.of())) {
                List<String> said = new ArrayList<>();
                c.run.events().on(GameEvent.Notice.class, e -> said.add(e.id()));
                c.run.player().teleport(512, 192);
                plain.run.player().teleport(512, 192);
                // Six minutes in, when all kinds have come of age.
                for (Cave each : List.of(c, plain)) {
                    each.director.mode(Director.Mode.CYCLE);
                    pass(each, 360);
                    each.director.mode(Director.Mode.SIEGE);
                }
                said.clear();
                float before = total(c);
                float beforePlain = total(plain);
                List<TreeMap<String, Integer>> came = new ArrayList<>();
                for (int act = 1; act <= 3; act++) {
                    c.director.act(act, -1);
                    came.add(new TreeMap<>());
                    for (int i = 0; i < 25 * 60; i++) {
                        c.director.tick();
                        assertTrue(act == 1 || i >= 239 || c.swarm.living().isEmpty(), "a breath before act " + act);
                        for (var v : c.swarm.living()) {
                            came.getLast().merge(v.type().substring(4), 1, Integer::sum);
                            assertTrue(act != 1 || v.body().centerX() < 302, "all from the left");
                        }
                        clear(c);
                    }
                }
                pass(plain, 75);
                assertEquals(total(plain) - beforePlain, total(c) - before, (total(plain) - beforePlain) * 0.05f + 1);
                assertEquals(List.of("msg.siege_left", "msg.siege_heavy", "msg.siege_all"), said);
                String heavy = List.of("borer", "spitter", "rimeback", "magmaw").get(tier - 1);
                assertTrue(came.get(1).getOrDefault(heavy, 0) >= 2, "tier " + tier + came);
                assertEquals(tier == 1 ? 1 : 0, came.get(1).getOrDefault("lodeback", 0));
            }
        }
    }

    @Test
    void the_same_seed_brings_the_same_enemies() {
        List<List<String>> runs = new ArrayList<>();
        for (int k = 0; k < 2; k++) {
            try (Cave c = cycling()) {
                List<String> log = new ArrayList<>();
                for (int i = 0; i < 75 * 60; i++) {
                    c.safeTicks(1);
                    if (i % 300 == 0) {
                        c.swarm.living().forEach(v -> log.add(v.type() + v.body().x + "," + v.body().y + "," + v.health01()));
                    }
                }
                assertTrue(log.size() > 5);
                runs.add(log);
            }
        }
        assertEquals(runs.get(0), runs.get(1));
    }

    @Test
    void conditions_change_the_budget_and_the_hunters() {
        assertEquals(1.2f, earnedUnder(Conditions.RICH) / earnedUnder(null), 0.01f);
        assertEquals(0.75f, earnedUnder(Conditions.QUIET) / earnedUnder(null), 0.01f);
        try (Cave c = new Cave(haul(Conditions.HUNTED), Mat.STONE, List.of())) {
            c.fill(60, 440, 240, 100, Mat.AIR);
            c.fill(740, 440, 240, 100, Mat.AIR);
            c.run.player().teleport(520, Cave.FLOOR);
            c.director.mode(Director.Mode.CYCLE);
            List<Float> elites = new ArrayList<>();
            for (int i = 0; i < 9.5f * 60 * 60; i++) {
                c.director.tick();
                if (c.swarm.living().stream().anyMatch(v -> v.type().equals("enm.lodeback"))) {
                    elites.add(c.director.minute());
                }
                clear(c);
            }
            assertEquals(5, elites.size(), elites.toString());
            assertEquals(1.5f, elites.getFirst(), 0.1f);
        }
    }

    private static RunSpec haul(String condition) {
        return new RunSpec(1, "msn.haul", 1, "res.iron", 300, 1, false, condition);
    }

    private static float earnedUnder(String condition) {
        try (Cave c = new Cave(haul(condition), Mat.STONE, List.of())) {
            c.director.mode(Director.Mode.CYCLE);
            return c.director.rate();
        }
    }

    @Test
    void the_first_fight_comes_after_five_seconds_and_is_a_pack_of_three() {
        try (Cave c = new Cave(RunSpec.first(1), Mat.STONE, List.of())) {
            c.fill(60, 440, 240, 100, Mat.AIR);
            c.fill(740, 440, 240, 100, Mat.AIR);
            c.run.player().teleport(520, Cave.FLOOR);
            c.director.mode(Director.Mode.CYCLE);
            pass(c, 4.9f);
            assertEquals(0, c.director.spent());
            List<Integer> packs = new ArrayList<>();
            for (int i = 0; i < 5 * 60; i++) {
                c.director.tick();
                int n = c.swarm.living().size();
                assertTrue(c.swarm.living().stream().allMatch(v -> v.type().equals("enm.skitterling")));
                if (n > 0) {
                    packs.add(n);
                }
                clear(c);
            }
            assertEquals(List.of(3), packs, "one pack, and nothing for a while");
        }
    }

    @Test
    void a_glutton_comes_twice_in_calm_moments_and_near_enough_to_see() {
        for (boolean first : new boolean[] {false, true}) {
            try (Cave c = first ? new Cave(RunSpec.first(1), Mat.STONE, List.of()) : new Cave()) {
                c.run.player().teleport(520, Cave.FLOOR);
                c.director.mode(Director.Mode.CYCLE);
                List<Float> came = new ArrayList<>();
                for (int i = 0; i < (first ? 2.2f : 6.6f) * 60 * 60; i++) {
                    c.director.tick();
                    for (var v : c.swarm.living()) {
                        if (v.type().equals("enm.glutton")) {
                            came.add(c.director.minute());
                            assertTrue(c.director.beat() != Beat.SURGE);
                            float d = Math.abs(v.body().centerX() - 520);
                            assertTrue(d >= 140 && d <= 235, "at " + d);
                        }
                    }
                    clear(c);
                }
                assertEquals(first ? 1 : 2, came.size(), came.toString());
                assertTrue(came.get(0) >= (first ? 1 : 1.5f) && came.get(0) <= (first ? 1.5f : 3.5f) + 0.5f, came.toString());
                assertTrue(first || came.get(1) >= 4 && came.get(1) <= 6, came.toString());
            }
        }
    }

    /** Whoever spends minutes 1 to 6 at home finds one glutton outside, not two. */
    @Test
    void a_late_glutton_puts_off_the_next() {
        try (Cave c = new Cave()) {
            c.run.player().teleport(520, Cave.FLOOR);
            for (int i = 0; i < 6 * 60 * 60; i++) {
                // Any mode but the cycle holds them back, as being at home does.
                c.director.mode(Director.Mode.SURGE);
                c.director.tick();
                clear(c);
            }
            c.director.mode(Director.Mode.CYCLE);
            List<Float> came = new ArrayList<>();
            for (int i = 0; i < 4 * 60 * 60; i++) {
                c.director.tick();
                if (c.swarm.living().stream().anyMatch(v -> v.type().equals("enm.glutton"))) {
                    came.add(c.director.minute());
                }
                clear(c);
            }
            assertEquals(2, came.size(), came.toString());
            assertTrue(came.get(1) - came.get(0) >= 1.5f, came.toString());
        }
    }

    @Test
    void the_swarm_earns_half_while_the_queen_is_fought() {
        Place arena = new Place(Place.Type.BOSS_ARENA, "", 4, 540, Cave.FLOOR, 380, 140);
        try (Cave c = new Cave(4, Mat.BASALT, 1, List.of(arena))) {
            c.run.player().teleport(400, Cave.FLOOR);
            c.director.mode(Director.Mode.CYCLE);
            c.safeTicks(31);
            Enemy queen = c.swarm.enemy(c.swarm.living().stream().filter(v -> v.type().startsWith("boss")).findFirst().orElseThrow().id());
            float whole = SwarmDirector.budget(c.director.minute()) * 1.5f * 0.30f / 35;
            assertEquals(whole / 2, c.director.rate(), 0.001f);
            int hash = c.director.hiddenState();
            c.run.player().teleport(512, 192);
            // Not a tick of the run, which might bring somebody.
            queen.body.placeFeet(540, Cave.FLOOR + 200);
            c.safeTicks(31);
            assertEquals(SwarmDirector.budget(c.director.minute()) * 1.5f * 0.30f / 35, c.director.rate(), 0.001f, "away from her");
            assertTrue(hash != c.director.hiddenState());
        }
    }
}
