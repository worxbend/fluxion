package io.worxbend.lodeember.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EffectsTest {
    private final Settings settings = new Settings();
    private final Expedition run = Scenario.named("t", "t").withWorld(new Arena()).start(1);

    private Effects effects() {
        Effects e = new Effects(settings);
        e.tick(run, 272, 150);
        return e;
    }

    private static int held(Impact impact, int ticks) {
        int n = 0;
        for (int i = 0; i < ticks; i++) {
            n += impact.holds() ? 1 : 0;
        }
        return n;
    }

    @Test
    void hitStopIsShortAndNeverPilesUp() {
        Impact impact = new Impact(settings);
        impact.stop(3);
        assertEquals(3, held(impact, 20));
        int most = 0;
        for (int i = 0; i < 40; i++) {
            impact.stop(4);
            most += held(impact, 1);
        }
        assertTrue(most <= 14, "held " + most + " of 40 ticks");
    }

    @Test
    void theBossMayFreezeLonger() {
        Impact impact = new Impact(settings);
        impact.stopForBoss(20);
        assertEquals(20, held(impact, 60));
    }

    @Test
    void reducedMotionHasNoHitStop() {
        settings.reduceMotion = true;
        Impact impact = new Impact(settings);
        impact.stop(4);
        impact.stopForBoss(20);
        assertEquals(0, held(impact, 60));
    }

    @Test
    void shakeObeysTheSettingAtOnce() {
        Impact impact = new Impact(settings);
        impact.shake(1);
        int moved = 0;
        for (int i = 0; i < 10; i++) {
            moved += Math.abs(impact.offsetX()) + Math.abs(impact.offsetY());
            impact.calm();
        }
        assertTrue(moved > 0);
        settings.shake = 0;
        assertEquals(0, impact.offsetX());
        assertEquals(0, impact.offsetY());
    }

    @Test
    void hitsOnOneEnemyAddUpToOneNumber() {
        Effects e = effects();
        e.event(new GameEvent.EnemyHurt(7, 5, 500, 300));
        e.event(new GameEvent.EnemyHurt(7, 6, 500, 300));
        e.event(new GameEvent.EnemyHurt(8, 3, 520, 300));
        assertEquals(List.of("11", "3"), e.numbers.stream().map(Effects.Number::text).toList());
        assertTrue(e.justStruck(7, 2));
        for (int i = 0; i < 31; i++) {
            e.tick(run, 272, 150);
        }
        assertTrue(e.numbers.isEmpty());
        assertFalse(e.justStruck(7, 2));
    }

    @Test
    void aBlowHoldsTimeByItsSizeAndSaysNothingOnItsOwn() {
        for (int[] c : new int[][] {{3, 2}, {5, 3}, {8, 4}, {40, 4}}) {
            Effects e = effects();
            e.event(new GameEvent.Cue("vfx.multi", 500, 300, c[0]));
            assertEquals(c[1], held(e.impact, 30));
            assertTrue(e.rings.getFirst().radius() <= 60);
            assertTrue(e.numbers.isEmpty());
        }
    }

    @Test
    void whatWasAchievedIsSaidAndGoes() {
        Effects e = effects();
        e.event(new GameEvent.Cue("vfx.chain", 500, 300, 10));
        e.event(new GameEvent.Cue("vfx.vein_done", 505, 300, 2));
        e.event(new GameEvent.LevelUp(3));
        assertEquals(List.of("x10", "Vein cleared", "Level 3"), e.numbers.stream().map(Effects.Number::text).toList());
        assertTrue(Math.abs(e.numbers.get(0).y - e.numbers.get(1).y) >= 10, "one above the other");
        for (int i = 0; i < 46; i++) {
            e.tick(run, 272, 150);
        }
        assertTrue(e.numbers.isEmpty());
    }

    @Test
    void aHaulIsOneNumberThatFollowsThePlayer() {
        Effects e = effects();
        for (int i = 0; i < 5; i++) {
            e.event(new GameEvent.PickedUp("res.iron", 3, 900, 100));
            for (int t = 0; t < 40; t++) {
                e.tick(run, 272, 150);
            }
        }
        assertEquals(List.of("+15"), e.numbers.stream().map(Effects.Number::text).toList());
        assertEquals(run.player().body().centerX(), e.numbers.getFirst().x);
        for (int t = 0; t < 30; t++) {
            e.tick(run, 272, 150);
        }
        assertTrue(e.numbers.isEmpty());
        e.event(new GameEvent.PickedUp("res.iron", 2, 900, 100));
        assertEquals("+2", e.numbers.getFirst().text());
    }

    @Test
    void lessMotionAndFewerFlashesTakeTheEdgeOff() {
        settings.reduceMotion = true;
        settings.shake = 0;
        Effects e = effects();
        e.event(new GameEvent.Cue("vfx.multi", 500, 300, 9));
        assertEquals(0, held(e.impact, 30));
        assertEquals(0, e.impact.offsetX());
        float[] strength = new float[2];
        for (int i = 0; i < 2; i++) {
            settings.reduceFlashes = i == 1;
            Effects f = effects();
            f.event(new GameEvent.Cue("vfx.vein_done", 500, 300, 1));
            Lights lights = new Lights();
            f.lights(lights);
            strength[i] = lights.all().getFirst().glow();
        }
        assertTrue(strength[1] < strength[0] * 0.5f);
    }

    /** A swarm in one tick: everything stays within its limits. */
    @Test
    void aMassacreStaysBounded() {
        Effects e = effects();
        for (int i = 0; i < 400; i++) {
            e.event(new GameEvent.EnemyHurt(i, 10, 400 + i, 300));
            e.event(new GameEvent.EnemyKilled("enm.skitterling", 1, 400 + i, 300));
            e.event(new GameEvent.Exploded(400 + i, 300, 24));
            e.event(new GameEvent.Beam("vfx.arc", 500, 300, 400 + i, 250));
        }
        assertTrue(e.particles.count() <= Particles.MOST);
        assertTrue(e.numbers.size() <= 40);
        assertTrue(e.bolts.size() <= 60);
        Lights lights = new Lights();
        e.lights(lights);
        assertTrue(lights.all().size() <= 120, "lights " + lights.all().size());
        for (int i = 0; i < 600; i++) {
            e.tick(run, 272, 150);
        }
        assertTrue(e.bolts.isEmpty() && e.rings.isEmpty() && e.discs.isEmpty() && e.muzzles.isEmpty());
    }

    @Test
    void everyEventIsUnderstood() {
        Effects e = effects();
        for (Damage.Kind kind : Damage.Kind.values()) {
            e.event(new GameEvent.PlayerHurt(5, kind));
        }
        for (String cue : List.of("vfx.spark", "vfx.heal", "vfx.revive", "vfx.cold_burst", "sfx.boss_quench", "sfx.rimeback_slam", "sfx.unknown")) {
            e.event(new GameEvent.Cue(cue, 500, 300, 1));
        }
        e.event(new GameEvent.GateFound("gate.base"));
        e.event(new GameEvent.GatePowered("gate.base"));
        e.event(new GameEvent.Teleported("no.such.gate"));
        e.event(new GameEvent.Dug(250, 5, 500, 300));
        e.event(new GameEvent.PlayerDied());
        e.event(new GameEvent.LevelUp(3));
        assertTrue(e.particles.count() > 100);
        assertTrue(e.rings.size() >= 4);
    }

    /** Effects use their own random numbers, so watching a run never changes it. */
    @Test
    void effectsRepeatAndLeaveTheRunAlone() {
        long before = run.hash();
        List<List<Integer>> pictures = new ArrayList<>();
        for (int k = 0; k < 2; k++) {
            Effects e = effects();
            e.event(new GameEvent.Exploded(500, 300, 20));
            e.event(new GameEvent.Cue("vfx.multi", 500, 300, 5));
            e.event(new GameEvent.Cue("vfx.vein_done", 500, 300, 1));
            e.event(new GameEvent.LevelUp(2));
            e.event(new GameEvent.Banked(70));
            e.event(new GameEvent.PhaseChanged(RunPhase.SIEGE, RunPhase.EXTRACTED));
            for (int i = 0; i < 20; i++) {
                e.tick(run, 272, 150);
            }
            List<Integer> spots = new ArrayList<>();
            e.particles.draw((x, y, w, h, rgb, glow) -> spots.add(x * 1000 + y));
            pictures.add(spots);
        }
        assertEquals(pictures.get(0), pictures.get(1));
        assertEquals(before, run.hash());
    }
}
