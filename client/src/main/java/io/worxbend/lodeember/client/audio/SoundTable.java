package io.worxbend.lodeember.client.audio;

import static io.worxbend.lodeember.client.audio.Curve.flat;
import static io.worxbend.lodeember.client.audio.Curve.gate;
import static io.worxbend.lodeember.client.audio.Curve.hit;
import static io.worxbend.lodeember.client.audio.Curve.swell;
import static io.worxbend.lodeember.client.audio.Curve.sweep;
import static io.worxbend.lodeember.client.audio.Curve.wobble;
import static io.worxbend.lodeember.client.audio.Synth.Wave.PULSE;
import static io.worxbend.lodeember.client.audio.Synth.Wave.SAW;
import static io.worxbend.lodeember.client.audio.Synth.Wave.SINE;
import static io.worxbend.lodeember.client.audio.Synth.Wave.SQUARE;
import static io.worxbend.lodeember.client.audio.Synth.Wave.TRIANGLE;

import io.worxbend.lodeember.client.audio.Tape.Pass;
import io.worxbend.lodeember.core.util.Registry;
import java.util.function.Function;

/** Every sound effect as a recipe, art-audio.md 10.3. To add one, add a line; the cue id is the key. */
final class SoundTable {
    static final Registry<SoundDef> ALL = new Registry<>("sound", SoundDef::id);

    private static final int URGENT = 0;
    private static final int BLAST = 1;
    private static final int FIGHT = 2;
    private static final int REST = 3;

    static {
        playerAndTools();
        weapons();
        world();
        enemies();
        baseAndGates();
        menus();
    }

    private SoundTable() {}

    private static void once(String id, int priority, int variants, double peak, Function<Synth, Tape> recipe) {
        ALL.add(new SoundDef("sfx." + id, priority, variants, peak, false, recipe));
    }

    /** Recipes of loops may start anywhere: the last 0.12 s are folded over the start. */
    private static void loop(String id, int priority, double peak, Function<Synth, Tape> recipe) {
        ALL.add(new SoundDef("sfx." + id, priority, 1, peak, true, recipe));
    }

    private static void playerAndTools() {
        step("step_stone", 900);
        step("step_soft", 300);
        step("step_metal", 1800);
        step("step_ice", 3200);
        once("jump", REST, 2, 0.35, s -> s.noise(0.12, hit(0.002, 0.08)).filter(Pass.LOW, sweep(1200, 400, 0.08), 0.8));
        once("land", REST, 2, 0.4, s -> s.osc(SINE, 0.15, sweep(120, 50, 0.08), hit(0.001, 0.1))
                .add(s.noise(0.1, hit(0.001, 0.06)).low(500), 1));
        loop("jet_loop", REST, 0.32, s -> s.noise(0.92, flat(1)).filter(Pass.LOW, wobble(700, 200, 11), 0.8)
                .add(s.osc(SAW, 0.92, 58, flat(0.2)), 1));
        once("jet_empty", REST, 1, 0.35, s -> cough(s).add(cough(s), 0.8, 0.07).add(cough(s), 0.6, 0.15));
        loop("drill_idle_loop", REST, 0.3, s -> motor(s));
        loop("drill_bite_loop", REST, 0.42, s -> bite(s, 1500));
        loop("drill_soft_loop", REST, 0.4, s -> bite(s, 500));
        loop("drill_ice_loop", REST, 0.32, s -> bite(s, 2600));
        loop("drill_hard_loop", REST, 0.32, s -> bite(s, 2900));
        once("ore_chip", REST, 3, 0.45, SoundTable::chip);
        // The lid of an old chest: a creak, the hinge, and something bright inside.
        once("cache_open", REST, 1, 0.5, s -> s.osc(SAW, 0.3, sweep(90, 160, 0.25), swell(0.05, 0.15, 0.1)).filter(Pass.LOW, sweep(500, 1100, 0.25), 1.2)
                .add(clank(s), 0.6, 0.24).add(bell(s, 74, 0.35), 0.6, 0.32).add(bell(s, 81, 0.45), 0.6, 0.4).reverb(0.25, 0.7));
        // Three rising notes and a stamp.
        once("commission", URGENT, 1, 0.5, s -> bell(s, 69, 0.3).add(bell(s, 74, 0.3), 1, 0.1).add(bell(s, 81, 0.6), 1, 0.2)
                .add(clank(s), 0.35, 0.34).reverb(0.3, 0.9));
        // The same bells with one more on top for a feat, and two of them, softly, for a short task.
        once("feat", URGENT, 1, 0.5, s -> bell(s, 69, 0.3).add(bell(s, 74, 0.3), 1, 0.1).add(bell(s, 81, 0.5), 1, 0.2)
                .add(bell(s, 86, 0.7), 0.9, 0.3).add(clank(s), 0.35, 0.44).reverb(0.3, 0.9));
        once("task_done", REST, 1, 0.3, s -> bell(s, 74, 0.25).add(bell(s, 81, 0.4), 1, 0.09).reverb(0.2, 0.5));
        once("pickup", REST, 1, 0.4, s -> bell(s, 81, 0.2).add(bell(s, 88, 0.22), 1, 0.055));
        once("glimmer", REST, 1, 0.16, s -> s.osc(SINE, 0.1, sweep(1760, 2100, 0.05), hit(0.001, 0.06)));
        once("bag_full", URGENT, 1, 0.45, s -> buzz(s).add(buzz(s), 1, 0.12));
        once("hurt", URGENT, 3, 0.55, s -> s.osc(TRIANGLE, 0.2, sweep(300, 90, 0.12), hit(0.001, 0.15))
                .add(s.noise(0.12, hit(0.001, 0.08)).low(1500), 0.8).drive(3));
        loop("low_health_loop", URGENT, 0.45, s -> s.silence(1.22).add(heartbeat(s), 1, 0.15).add(heartbeat(s), 0.7, 0.37));
        once("drown_tick", URGENT, 3, 0.4, s -> bubble(s).add(bubble(s), 0.8, 0.07).add(bubble(s), 0.7, 0.16));
        once("death", URGENT, 1, 0.8, s -> s.osc(SAW, 1.4, sweep(110, 30, 1.2), hit(0.01, 1.3))
                .filter(Pass.LOW, sweep(900, 120, 1.2), 0.8).add(clank(s), 0.35, 0.5).reverb(0.4, 1.2));
        once("revive", URGENT, 1, 0.55, s -> s.osc(SINE, 0.7, sweep(110, 440, 0.6), swell(0.4, 0.1, 0.2))
                .add(chord(s, 0.05, 62, 69, 74, 77), 0.5, 0.45).reverb(0.4, 1));
        once("recall_charge", REST, 1, 0.4, s -> s.osc(SINE, 5, sweep(110, 440, 5), swell(0.3, 4.5, 0.2))
                .add(s.osc(TRIANGLE, 5, sweep(55, 220, 5), swell(0.3, 4.5, 0.2)), 0.5)
                .shape(t -> 0.6 + 0.4 * Math.sin(2 * Math.PI * (4 * t + t * t))));
        once("build", REST, 1, 0.55, SoundTable::hammer);
        once("dismantle", REST, 1, 0.45, s -> hammer(s).reversed());
        loop("siphon_loop", REST, 0.32, s -> {
            Tape t = s.noise(1.12, flat(1)).filter(Pass.BAND, wobble(700, 200, 6), 5);
            for (int i = 0; i < 14; i++) {
                t.add(bubble(s), 0.25, s.rng.range(0, 0.95f));
            }
            return t;
        });
    }

    private static void step(String id, double edge) {
        once(id, REST, 3, 0.16, s -> s.noise(0.06, hit(0.001, 0.03)).band(edge * s.rng.range(0.9f, 1.1f), 3)
                .add(s.osc(SINE, 0.06, sweep(110, 70, 0.03), hit(0.001, 0.04)), 0.4));
    }

    private static void weapons() {
        once("rivet_shot", FIGHT, 3, 0.45, s -> rivet(s));
        once("scatter_shot", FIGHT, 3, 0.65, s -> s.noise(0.4, hit(0.001, 0.28)).filter(Pass.LOW, sweep(4500, 350, 0.28), 1.2)
                .add(s.osc(SINE, 0.3, sweep(150, 38, 0.15), hit(0.001, 0.22)), 1.1).drive(3)
                .add(click(s, 1500), 0.4, 0.32).add(click(s, 1100), 0.5, 0.38));
        once("mortar_shot", FIGHT, 2, 0.65, s -> thoomp(s));
        loop("flamer_loop", FIGHT, 0.4, s -> crackle(s, s.noise(0.92, flat(1)).filter(Pass.LOW, wobble(1100, 350, 9), 0.8)
                .add(s.noise(0.92, flat(1)).high(4000), 0.1), 26, 0.3));
        loop("cryo_loop", FIGHT, 0.32, s -> s.noise(0.92, flat(1)).high(3500).gain(0.4)
                .add(s.sine(0.92, 2300, flat(0.1)), 1).add(s.sine(0.92, 2317, flat(0.1)), 1).add(s.sine(0.92, 3110, flat(0.1)), 1));
        once("arc_zap", FIGHT, 3, 0.45, s -> {
            double[] jumps = new double[60];
            for (int i = 0; i < jumps.length; i++) {
                jumps[i] = 90 * s.rng.range(1, 3);
            }
            return s.osc(SQUARE, 0.18, t -> jumps[(int) (t / 0.004)], hit(0.001, 0.12)).high(700).drive(4);
        });
        once("reload_start", REST, 1, 0.3, s -> click(s, 1800));
        once("reload_end", REST, 1, 0.38, s -> click(s, 1800).add(click(s, 1200), 1.4, 0.04));
        once("hit_flesh", REST, 3, 0.35, s -> s.noise(0.08, hit(0.001, 0.05)).low(900)
                .add(s.osc(SINE, 0.08, sweep(180, 80, 0.04), hit(0.001, 0.06)), 1));
        once("hit_armor", REST, 2, 0.35, s -> clank(s));
        once("hit_rock", REST, 3, 0.25, s -> s.noise(0.05, hit(0.001, 0.03)).band(2000 * s.rng.range(0.85f, 1.15f), 2));
        once("satchel_throw", REST, 1, 0.3, s -> s.noise(0.16, swell(0.04, 0.02, 0.1))
                .filter(Pass.BAND, sweep(500, 1400, 0.12), 2));
        once("satchel_stick", REST, 1, 0.4, s -> s.noise(0.06, hit(0.001, 0.04)).low(1400)
                .add(s.osc(TRIANGLE, 0.1, 200, hit(0.001, 0.06)), 1));
        once("satchel_beep", REST, 1, 0.3, s -> s.osc(SQUARE, 0.06, 1100, hit(0.001, 0.04)).low(3000));
        once("turret_shot", REST, 2, 0.2, s -> rivet(s).speed(1.2));
    }

    private static void world() {
        blast("explosion_s", 0.35, 0.6);
        blast("explosion_m", 0.6, 0.7);
        blast("explosion_l", 1, 0.8);
        once("collapse", BLAST, 2, 0.6, SoundTable::collapse);
        loop("sand_loop", REST, 0.2, s -> s.noise(1.12, flat(1)).high(2500));
        loop("water_loop", REST, 0.28, s -> water(s, 3.12));
        loop("lava_loop", REST, 0.32, s -> lava(s, 3.12));
        loop("fire_loop", REST, 0.4, s -> crackle(s, s.noise(2.12, wobble(0.5, 0.15, 2)).low(500), 14, 0.5));
        once("sizzle", REST, 2, 0.35, s -> s.noise(0.9, hit(0.01, 0.8)).filter(Pass.HIGH, sweep(3000, 1200, 0.7), 0.8));
        once("acid_eat", REST, 2, 0.25, s -> {
            boolean[] on = new boolean[12];
            for (int i = 0; i < on.length; i++) {
                on[i] = i == 0 || s.rng.chance(0.55f);
            }
            return s.noise(0.36, t -> (on[Math.min(11, (int) (t * 30))] ? 1 : 0) * Math.clamp((0.36 - t) / 0.1, 0, 1)).band(4200, 3);
        });
        once("freeze", REST, 2, 0.3, s -> s.osc(SINE, 0.35, sweep(2000, 4200, 0.25), hit(0.02, 0.32))
                .shape(wobble(0.6, 0.4, 40)));
        once("shatter", FIGHT, 3, 0.45, s -> shatter(s));
        once("blastspar_fizz", URGENT, 1, 0.5, s -> s.noise(0.62, swell(0.05, 0.54, 0.03))
                .filter(Pass.HIGH, sweep(2000, 6000, 0.6), 0.8)
                .add(s.osc(SQUARE, 0.62, sweep(60, 240, 0.6), swell(0.05, 0.54, 0.03)).low(1800), 0.5));
        once("gold_pour", REST, 1, 0.35, s -> {
            Tape t = water(s, 0.75).speed(0.5).shape(swell(0.1, 0.9, 0.5));
            for (int i = 0; i < 6; i++) {
                double f = s.rng.range(520, 900);
                t.add(s.osc(SINE, 0.16, sweep(f, f * 1.5, 0.12), hit(0.02, 0.12)), 0.3, s.rng.range(0, 1.2f));
            }
            return t;
        });
        once("vein_found", REST, 1, 0.55, s -> collapse(s).add(bell(s, 74, 0.6), 0.35, 0.6).add(bell(s, 81, 0.8), 0.35, 0.78)
                .reverb(0.4, 0.8));
        // Two low bells a little apart, which makes them beat.
        once("bell_toll", URGENT, 1, 0.6, s -> bell(s, 45, 1.2).add(bell(s, 45, 1.2).speed(1.008), 0.8).add(bell(s, 57, 0.7), 0.4)
                .reverb(0.3, 0.7));
        once("shift_done", URGENT, 1, 0.5, s -> bell(s, 69, 0.4).add(bell(s, 74, 0.5), 1, 0.14).add(bell(s, 78, 0.9), 1, 0.28)
                .reverb(0.35, 0.7));
        once("icicle", REST, 1, 0.3, s -> shatter(s).speed(1.4));
    }

    private static void enemies() {
        once("skitter_run", REST, 2, 0.32, s -> {
            Tape t = s.silence(0.3);
            for (int i = 0; i < 6; i++) {
                t.add(s.noise(0.02, hit(0.0005, 0.008)).band(3000 * s.rng.range(0.8f, 1.2f), 8), 1, i * 0.045 + s.rng.range(0, 0.01f));
            }
            return t;
        });
        once("skitter_bite", FIGHT, 2, 0.4, s -> s.noise(0.06, hit(0.001, 0.04)).band(1200, 3));
        once("skitter_die", FIGHT, 3, 0.4, SoundTable::squelch);
        once("borer_rumble", URGENT, 1, 0.65, s -> s.noise(0.85, swell(0.1, 0.55, 0.2)).low(140).gain(1.5)
                .shape(gate(flat(17))).drive(2));
        once("borer_lunge", FIGHT, 2, 0.5, s -> s.osc(SAW, 0.28, sweep(70, 210, 0.15), hit(0.01, 0.25)).low(1200).drive(2));
        once("burrow", REST, 2, 0.35, s -> s.noise(0.45, swell(0.05, 0.25, 0.15)).low(420).shape(gate(flat(24))).drive(1.5));
        once("tick_fuse", URGENT, 1, 0.42, s -> s.osc(SQUARE, 0.5, sweep(700, 1500, 0.5), swell(0.01, 0.47, 0.02))
                .low(3500).shape(gate(t -> 12 + 36 * t)));
        once("gasbag_leak", REST, 2, 0.25, s -> s.noise(0.6, hit(0.05, 0.5)).band(900, 2));
        once("gasbag_pop", FIGHT, 2, 0.5, s -> s.noise(0.2, hit(0.001, 0.15)).filter(Pass.LOW, sweep(2500, 200, 0.15), 0.8)
                .add(s.sine(0.2, 90, hit(0.001, 0.15)), 0.8));
        once("spitter_inhale", FIGHT, 1, 0.35, s -> s.noise(0.4, swell(0.3, 0.04, 0.06))
                .filter(Pass.BAND, sweep(300, 1200, 0.35), 4));
        once("spitter_spit", FIGHT, 2, 0.45, s -> s.osc(SINE, 0.16, sweep(380, 120, 0.1), hit(0.002, 0.14))
                .add(s.noise(0.14, hit(0.002, 0.1)).low(1400), 0.8));
        once("rimeback_slam", FIGHT, 2, 0.65, s -> explosion(s, 0.35).add(shatter(s), 0.4));
        once("magmaw_leap", FIGHT, 2, 0.55, s -> s.osc(SAW, 0.45, sweep(55, 120, 0.3), hit(0.02, 0.4)).low(500).drive(3)
                .add(plop(s), 0.8, 0.02));
        once("lodeback_eat", REST, 2, 0.45, s -> chip(s).speed(0.5).add(chip(s).speed(0.55), 0.9, 0.16)
                .add(chip(s).speed(0.48), 1, 0.33).add(chip(s).speed(0.52), 0.8, 0.5));
        once("lodeback_charge", FIGHT, 1, 0.65, s -> s.osc(SAW, 1.1, wobble(48, 4, 9), swell(0.3, 0.5, 0.3)).low(300)
                .shape(wobble(0.7, 0.3, 9)).drive(2));
        once("lodeback_die", FIGHT, 1, 0.7, s -> {
            Tape t = collapse(s);
            int[] fall = {88, 86, 83, 81, 79, 76, 74, 69};
            for (int i = 0; i < fall.length; i++) {
                t.add(bell(s, fall[i], 0.3), 0.3, 0.25 + i * 0.09);
            }
            return t;
        });
        once("boss_step", FIGHT, 2, 0.7, s -> s.osc(SINE, 0.35, sweep(70, 30, 0.2), hit(0.002, 0.3)).add(clank(s), 0.15));
        once("boss_lob", FIGHT, 1, 0.7, s -> thoomp(s).speed(0.5));
        once("boss_inhale", URGENT, 1, 0.65, s -> s.noise(2.1, swell(1.7, 0.2, 0.2)).filter(Pass.BAND, sweep(200, 2000, 2), 3));
        once("boss_cone", FIGHT, 1, 0.75, s -> crackle(s, s.noise(1.6, swell(0.08, 1.1, 0.42))
                .filter(Pass.LOW, wobble(1000, 350, 9), 0.8), 50, 0.4).drive(3));
        once("boss_quench", BLAST, 1, 0.8, s -> s.noise(1.6, hit(0.01, 1.4)).filter(Pass.HIGH, sweep(3500, 900, 1.2), 0.8)
                .add(shatter(s), 0.9, 0.05).add(collapse(s), 0.8, 0.1));
        once("boss_roar", BLAST, 1, 0.8, s -> roar(s, 1.6, 1).reverb(0.5, 1.4));
        once("boss_die", URGENT, 1, 0.8, s -> roar(s, 4, 0.35).shape(t -> Math.clamp((4 - t) / 1.5, 0, 1)));
    }

    private static void baseAndGates() {
        loop("gate_hum_loop", REST, 0.3, s -> s.sine(6.12, 110, wobble(0.7, 0.3, 0.5))
                .add(s.sine(6.12, 165, wobble(0.5, 0.3, 1 / 3.0)), 0.8).add(s.sine(6.12, 220.5, wobble(0.3, 0.2, 1 / 6.0)), 0.7));
        once("gate_crank", REST, 2, 0.4, s -> click(s, 1500).add(click(s, 1350), 0.8, 0.12).add(click(s, 1500), 0.9, 0.24));
        once("gate_power", URGENT, 1, 0.65, SoundTable::gatePower);
        once("gate_travel", URGENT, 1, 0.65, s -> s.noise(0.65, swell(0.5, 0.05, 0.1))
                .filter(Pass.BAND, sweep(300, 3000, 0.6), 5).add(gatePower(s).speed(2).reversed(), 0.6));
        once("gate_arrive", URGENT, 1, 0.65, s -> s.noise(0.65, hit(0.01, 0.6))
                .filter(Pass.BAND, sweep(3000, 300, 0.6), 5).add(gatePower(s).speed(2), 0.6));
        once("gate_dead", URGENT, 1, 0.6, s -> {
            Tape t = s.silence(1.6);
            for (int note : new int[] {38, 45, 50, 57}) {
                double f = Synth.midi(note);
                t.add(s.osc(TRIANGLE, 1.6, sweep(f, f / 2, 1.2), hit(0.02, 1.5)), 0.4);
            }
            return t.filter(Pass.LOW, sweep(2500, 150, 1.4), 0.8).reverb(0.4, 0.8);
        });
        once("bank_tick", REST, 1, 0.22, s -> bell(s, 81, 0.12));
        once("bank_done", REST, 1, 0.5, s -> bell(s, 74, 0.5).add(bell(s, 77, 0.5), 1, 0.06).add(bell(s, 81, 0.5), 1, 0.12)
                .add(bell(s, 86, 0.8), 1, 0.18).reverb(0.25, 0.4));
        // Kills in a row: soft, below every gun; the pitch counts.
        once("chain_tick", REST, 1, 0.16, s -> s.osc(TRIANGLE, 0.06, 440, hit(0.001, 0.05)));
        once("chain_step", REST, 1, 0.34, s -> bell(s, 69, 0.25).add(bell(s, 76, 0.4), 1, 0.06));
        once("multi", FIGHT, 2, 0.55, s -> s.osc(SINE, 0.18, sweep(90, 45, 0.12), hit(0.001, 0.15)));
        once("vein_done", URGENT, 1, 0.42, s -> bell(s, 74, 0.3).add(bell(s, 78, 0.3), 1, 0.09).add(bell(s, 81, 0.7), 1, 0.18).reverb(0.25, 0.6));
        once("haul_step", REST, 1, 0.3, s -> bell(s, 81, 0.2).add(bell(s, 86, 0.3), 0.8, 0.04));
        once("card_rare_show", REST, 1, 0.24, s -> bell(s, 76, 0.25).add(bell(s, 81, 0.4), 0.8, 0.05));
        once("card_epic_show", REST, 1, 0.34, s -> bell(s, 62, 0.8).add(bell(s, 74, 0.5), 0.8, 0.05).add(bell(s, 81, 0.5), 0.8, 0.1)
                .add(bell(s, 86, 0.9), 0.7, 0.15).reverb(0.3, 0.6));
        once("upgrade", URGENT, 1, 0.65, s -> anvil(s).add(s.noise(0.2, hit(0.002, 0.18)).low(600), 0.8)
                .add(swellChord(s), 0.8, 0.15).reverb(0.4, 1));
        once("level_up", URGENT, 1, 0.55, s -> bell(s, 62, 0.6).add(bell(s, 69, 0.6), 1, 0.07).add(bell(s, 74, 0.7), 1, 0.14)
                .add(bell(s, 76, 1), 1, 0.21).reverb(0.4, 0.8));
        once("surge_horn", URGENT, 1, 0.8, s -> horn(s, 1));
        once("wake", URGENT, 1, 0.85, s -> s.osc(SINE, 3.4, sweep(36, 24, 3), swell(0.2, 2.2, 1))
                .add(collapse(s), 0.7, 0.1).add(collapse(s), 0.6, 0.8).add(collapse(s), 0.5, 1.6)
                .add(horn(s, 0.5), 0.8, 0.4));
        loop("tide_loop", URGENT, 0.5, s -> lava(s, 3.12).add(s.sine(3.12, 32, flat(1)), 0.5)
                .add(s.noise(3.12, wobble(0.7, 0.3, 0.64)).low(420), 0.5));
        loop("ascender_loop", REST, 0.35, s -> s.osc(SAW, 1.12, 55, flat(1)).low(400).add(s.osc(SAW, 1.12, 111, flat(0.4)).low(400), 1)
                .shape(wobble(0.85, 0.15, 7)));
        once("extracted", URGENT, 1, 0.7, s -> chord(s, 0.13, 50, 57, 62, 66, 69).add(chord(s, 0.13, 38, 45, 50, 54, 57), 0.6)
                .reverb(0.6, 2));
        once("stamp", REST, 1, 0.55, s -> s.osc(SINE, 0.2, sweep(140, 45, 0.08), hit(0.001, 0.16))
                .add(s.noise(0.08, hit(0.001, 0.05)).low(1800), 0.7));
    }

    private static void menus() {
        once("card_hover", REST, 1, 0.14, s -> s.osc(TRIANGLE, 0.03, 660, hit(0.001, 0.02)));
        once("card_pick", REST, 1, 0.4, s -> anvil(s));
        once("card_pick_rare", REST, 1, 0.42, s -> anvil(s).add(bell(s, 69, 0.8), 0.7, 0.05).add(bell(s, 76, 0.8), 0.7, 0.1));
        once("card_pick_epic", REST, 1, 0.45, s -> anvil(s).add(bell(s, 62, 1), 0.7, 0.05).add(bell(s, 69, 1), 0.7, 0.1)
                .add(bell(s, 74, 1), 0.7, 0.15).add(bell(s, 86, 1.2), 0.5, 0.2).reverb(0.3, 0.6));
        // Two soft crunches of a mouth full of ore.
        once("glutton_chew", REST, 3, 0.35, s -> chip(s).speed(0.62 * s.rng.range(0.92f, 1.08f)).low(1500)
                .add(s.noise(0.09, hit(0.004, 0.06)).band(700, 2), 0.7, 0.02).add(chip(s).speed(0.55).low(1200), 0.7, 0.2));
        // A squeal, and then its hoard falls out.
        once("glutton_die", FIGHT, 1, 0.5, s -> {
            Tape t = s.osc(SAW, 0.32, sweep(520, 1150, 0.12), hit(0.01, 0.28)).filter(Pass.BAND, sweep(900, 1900, 0.2), 1.5).add(squelch(s), 0.8, 0.1);
            int[] coins = {93, 88, 95, 90, 86, 93, 83, 88};
            for (int i = 0; i < coins.length; i++) {
                t.add(bell(s, coins[i], 0.16), 0.4, 0.26 + i * 0.065);
            }
            return t;
        });
        once("ui_move", REST, 1, 0.12, s -> s.osc(TRIANGLE, 0.03, 520, hit(0.001, 0.02)));
        once("ui_ok", REST, 1, 0.22, s -> s.osc(TRIANGLE, 0.05, 520, hit(0.001, 0.04))
                .add(s.osc(TRIANGLE, 0.09, 780, hit(0.001, 0.07)), 1, 0.05));
        once("ui_back", REST, 1, 0.22, s -> s.osc(TRIANGLE, 0.05, 520, hit(0.001, 0.04))
                .add(s.osc(TRIANGLE, 0.09, 390, hit(0.001, 0.07)), 1, 0.05));
        once("ui_deny", REST, 1, 0.3, s -> s.osc(SQUARE, 0.13, 130, hit(0.002, 0.1)).low(600));
    }

    // Building blocks that several recipes share.

    private static void blast(String id, double size, double peak) {
        once(id, BLAST, size < 1 ? 3 : 2, peak, s -> explosion(s, size).reverb(0.12, 0.3));
    }

    private static Tape explosion(Synth s, double size) {
        return s.noise(1.2 * size, hit(0.002, 0.9 * size)).filter(Pass.LOW, sweep(3200, 90, 0.8 * size), 0.9).gain(1.4)
                .add(s.osc(SINE, 1.2 * size, sweep(120, 28, 0.5 * size), hit(0.002, 0.8 * size)), 1.2).drive(2.6);
    }

    private static Tape rivet(Synth s) {
        return s.noise(0.2, hit(0.001, 0.12)).filter(Pass.LOW, sweep(6500, 700, 0.12), 1.2)
                .add(s.osc(SINE, 0.2, sweep(210, 55, 0.09), hit(0.001, 0.13)), 1.1)
                .add(s.osc(SQUARE, 0.04, 2400, hit(0.0005, 0.02)), 0.18).drive(1.8);
    }

    private static Tape thoomp(Synth s) {
        return s.osc(SINE, 0.3, sweep(160, 45, 0.15), hit(0.002, 0.24)).add(s.noise(0.18, hit(0.004, 0.12)).low(900), 1).drive(1.6);
    }

    private static Tape chip(Synth s) {
        return s.noise(0.1, hit(0.001, 0.05)).band(2600, 4).gain(0.9).add(s.sine(0.08, 1870, hit(0.001, 0.05)), 0.25)
                .add(s.osc(TRIANGLE, 0.12, sweep(240, 110, 0.05), hit(0.001, 0.08)), 0.7).drive(1.4);
    }

    private static Tape click(Synth s, double hertz) {
        return s.noise(0.03, hit(0.0005, 0.018)).band(hertz, 6);
    }

    private static Tape cough(Synth s) {
        return s.noise(0.035, hit(0.001, 0.02)).band(1400, 4);
    }

    private static Tape clank(Synth s) {
        return s.sine(0.18, 1240, hit(0.001, 0.12)).add(s.sine(0.16, 1990, hit(0.001, 0.1)), 0.7)
                .add(s.sine(0.12, 3170, hit(0.001, 0.07)), 0.5);
    }

    private static Tape anvil(Synth s) {
        return s.sine(1, 420, hit(0.001, 0.9)).add(s.sine(0.9, 1130, hit(0.001, 0.75)), 0.7)
                .add(s.sine(0.7, 1790, hit(0.001, 0.5)), 0.45).add(s.sine(0.5, 2610, hit(0.001, 0.3)), 0.3)
                .add(s.noise(0.03, hit(0.0005, 0.015)).high(2000), 0.5);
    }

    private static Tape hammer(Synth s) {
        return anvil(s).shape(hit(0.001, 0.35)).add(s.noise(0.2, hit(0.002, 0.16)).low(600), 1.4);
    }

    private static Tape bell(Synth s, int note, double decay) {
        double f = Synth.midi(note);
        return s.osc(TRIANGLE, decay * 1.1, f, hit(0.002, decay)).gain(0.8).add(s.sine(decay * 1.1, f * 2, hit(0.002, decay)), 0.2);
    }

    private static Tape buzz(Synth s) {
        return s.osc(SQUARE, 0.11, 196, hit(0.005, 0.09)).low(800);
    }

    private static Tape heartbeat(Synth s) {
        return s.osc(SINE, 0.16, sweep(62, 44, 0.1), hit(0.01, 0.14));
    }

    private static Tape bubble(Synth s) {
        double f = 300 * s.rng.range(0.7f, 1.5f);
        return s.osc(SINE, 0.09, sweep(f, f * 2.3, 0.08), hit(0.01, 0.07));
    }

    private static Tape plop(Synth s) {
        return s.osc(SINE, 0.14, sweep(90, 50, 0.1), hit(0.005, 0.12));
    }

    private static Tape squelch(Synth s) {
        return s.noise(0.14, hit(0.001, 0.1)).filter(Pass.LOW, sweep(1800 * s.rng.range(0.8f, 1.2f), 300, 0.1), 1.6)
                .add(s.osc(SINE, 0.1, sweep(260, 90, 0.07), hit(0.001, 0.08)), 0.5);
    }

    private static Tape motor(Synth s) {
        return s.osc(SAW, 0.8, 92, flat(1)).low(900).shape(wobble(0.7, 0.3, 23));
    }

    private static Tape bite(Synth s, double edge) {
        return motor(s).add(s.noise(0.8, wobble(0.8, 0.4, 31)).band(edge, 3), 1).drive(2);
    }

    private static Tape shatter(Synth s) {
        Tape t = s.silence(0.45);
        for (int i = 0; i < 9; i++) {
            double decay = s.rng.range(0.1f, 0.35f);
            t.add(s.sine(decay * 1.05, s.rng.range(2500, 6000), hit(0.0005, decay)), 0.3, s.rng.range(0, 0.08f));
        }
        return t.add(s.noise(0.05, hit(0.0005, 0.03)).high(3000), 0.5);
    }

    private static Tape collapse(Synth s) {
        Tape t = s.osc(SINE, 0.95, 45, hit(0.03, 0.9)).gain(0.8);
        int grains = s.rng.between(12, 30);
        for (int i = 0; i < grains; i++) {
            t.add(s.noise(0.1, hit(0.002, 0.08)).low(s.rng.range(300, 900)), s.rng.range(0.4f, 1), s.rng.range(0, 0.8f));
        }
        return t;
    }

    private static Tape water(Synth s, double seconds) {
        return s.noise(seconds, flat(1)).filter(Pass.BAND, wobble(600, 120, 1.3), 2)
                .add(s.noise(seconds, flat(1)).filter(Pass.BAND, wobble(1400, 300, 0.7), 2), 0.7);
    }

    private static Tape lava(Synth s, double seconds) {
        Tape t = s.noise(seconds, flat(1)).low(180).gain(1.6);
        for (int i = 0; i < seconds * 4; i++) {
            t.add(plop(s), s.rng.range(0.2f, 0.6f), s.rng.range(0, (float) seconds - 0.2f));
        }
        return t;
    }

    /** Scatters dry sparks over a tape. */
    private static Tape crackle(Synth s, Tape bed, int perSecond, double loud) {
        int n = (int) (bed.seconds() * perSecond);
        for (int i = 0; i < n; i++) {
            bed.add(s.noise(0.01, hit(0.0005, 0.006)).high(2000), loud * s.rng.range(0.4f, 1),
                    s.rng.range(0, (float) bed.seconds() - 0.02f));
        }
        return bed;
    }

    private static Tape roar(Synth s, double seconds, double fall) {
        Tape t = s.silence(seconds);
        for (double f : new double[] {41, 43.5, 61}) {
            t.add(s.osc(SAW, seconds, sweep(f, f * fall, seconds), swell(0.15, seconds * 0.45, seconds * 0.5)), 0.5);
        }
        return t.filter(Pass.LOW, x -> 250 + 450 * Math.sin(Math.PI * Math.min(1, x / seconds)), 1.4).drive(5)
                .shape(swell(0.1, seconds * 0.5, seconds * 0.4));
    }

    private static Tape horn(Synth s, double pitch) {
        Tape t = s.silence(3);
        for (double f : new double[] {73.4, 73.9, 110}) {
            t.add(s.osc(SAW, 3, f * pitch, flat(1)), 0.4);
        }
        return t.filter(Pass.LOW, sweep(200, 1100, 0.8), 1).drive(2).shape(swell(0.25, 1.6, 1.1)).reverb(0.6, 1);
    }

    private static Tape gatePower(Synth s) {
        Tape t = s.silence(0.1);
        int[] notes = {38, 45, 50, 57};
        for (int i = 0; i < notes.length; i++) {
            double f = Synth.midi(notes[i]);
            t.add(s.osc(TRIANGLE, 1.5, f, hit(0.02, 1.4)).add(s.osc(PULSE, 1.5, f * 1.002, hit(0.02, 1)).low(900), 0.3), 0.4, i * 0.08);
        }
        return t.reverb(0.5, 1);
    }

    private static Tape chord(Synth s, double apart, int... notes) {
        Tape t = s.silence(0.1);
        for (int i = 0; i < notes.length; i++) {
            t.add(bell(s, notes[i], 1.6), 0.4, i * apart);
        }
        return t;
    }

    /** D minor 9, rising out of nothing. */
    private static Tape swellChord(Synth s) {
        Tape t = s.silence(1.3);
        for (int note : new int[] {50, 53, 57, 60, 64}) {
            t.add(s.osc(TRIANGLE, 1.3, Synth.midi(note), swell(0.5, 0.1, 0.7)), 0.2);
        }
        return t;
    }
}
