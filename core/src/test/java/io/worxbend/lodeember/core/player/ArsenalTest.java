package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.PlayerView.WeaponView;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.phys.Terrain;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ArsenalTest {
    private static final int FIRE = PlayerInput.FIRE;

    private static Stage with(String weapon) {
        Stage s = new Stage();
        s.run.player().equip(0, weapon);
        return s;
    }

    private static WeaponView hand(Stage s) {
        return s.run.player().weapons().get(s.run.player().weaponSlot());
    }

    /** Shots since the start, by the magazine; only good within one magazine. */
    private static int spent(Stage s) {
        return hand(s).magazine() - hand(s).ammo();
    }

    @Test
    void everyWeaponKeepsItsRate() {
        for (WeaponDef w : Weapons.ALL.all()) {
            try (Stage s = with(w.id())) {
                float seconds = Math.min(2, (w.magazine() - 1) / w.rate());
                s.aim(100, -100).hold(FIRE).ticks(Math.round(seconds * 60));
                assertEquals(seconds * w.rate(), spent(s), 1, w.id());
            }
        }
    }

    @Test
    void emptyMagazinesReloadByThemselves() {
        try (Stage s = with("wpn.rivet_gun")) {
            s.aim(0, -100).hold(FIRE).ticks(23 * 10 + 3);
            assertEquals(0, hand(s).ammo());
            assertTrue(hand(s).reload01() > 0);
            s.hold(0).ticks(55);
            assertEquals(0, hand(s).ammo());
            s.ticks(15);
            assertEquals(24, hand(s).ammo());
            assertEquals(0, hand(s).reload01());
            assertEquals(1, s.cues("sfx.reload_start"));
            assertEquals(1, s.cues("sfx.reload_end"));
        }
    }

    @Test
    void aSkitterlingOnTheMinersBackCanBeShot() {
        for (String gun : new String[] {"wpn.rivet_gun", "wpn.scattergun"}) {
            try (Stage s = with(gun)) {
                int id = s.run.swarm().spawn("enm.skitterling", Stage.HOME, Stage.FLOOR);
                for (int i = 0; i < 60; i++) {
                    s.run.enemies().stream().filter(e -> e.id() == id).findFirst()
                            .ifPresent(e -> s.aim(e.body().centerX() - s.body().centerX(), e.body().centerY() - s.body().centerY()));
                    s.hold(FIRE).ticks(1);
                }
                assertTrue(s.run.enemies().isEmpty(), gun);
            }
        }
    }

    @Test
    void reloadKeyAndUpgrades() {
        try (Stage s = with("wpn.rivet_gun")) {
            s.rank("up.deep_mags").rank("up.quick_hands").hold(FIRE).aim(0, -100).ticks(30);
            assertEquals(31, hand(s).magazine());
            s.hold(PlayerInput.RELOAD).ticks(1).hold(0).ticks(58);
            assertEquals(31, hand(s).ammo(), "0.94 s instead of 1.1");
        }
    }

    @Test
    void slotsSwapAndAnEmptyOneIsSkipped() {
        try (Stage s = with("wpn.rivet_gun")) {
            s.run.player().selectWeapon(1);
            assertEquals(0, s.run.player().weaponSlot());
            s.run.player().equip(1, "wpn.mortar");
            s.run.player().selectWeapon(1);
            assertEquals("wpn.mortar", hand(s).id());
            s.run.player().equip(1, null);
            assertEquals("wpn.rivet_gun", hand(s).id());
            assertNull(s.run.player().weapons().get(1));
        }
    }

    @Test
    void rivetsStickInRockAndDigALittle() {
        try (Stage s = with("wpn.rivet_gun")) {
            s.fill(200, 200, 260, 320, Mat.LOAM).hold(FIRE).ticks(5).hold(0).ticks(15);
            assertEquals(1, s.run.projectiles().count());
            assertEquals(0, s.run.projectiles().vx(0));
            assertEquals(200, s.run.projectiles().x(0), 3);
            assertTrue(s.count(Mat.LOAM) <= 60 * 120 - 3);
            s.ticks(260);
            assertEquals(0, s.run.projectiles().count(), "gone after a while");
        }
    }

    @Test
    void rivetsSparkGas() {
        try (Stage s = with("wpn.rivet_gun")) {
            s.fill(200, 200, 260, 320, Mat.STONE).hold(FIRE).ticks(2).hold(0);
            s.fill(194, 290, 200, 320, Mat.METHANE);
            boolean lit = false;
            for (int i = 0; i < 12; i++) {
                s.ticks(1);
                lit |= s.count(Mat.FIRE) > 0;
            }
            assertTrue(lit);
        }
    }

    @Test
    void scattergunBlowsSandAndWaterAwayAndKicks() {
        for (int mat : new int[] {Mat.SAND, Mat.WATER}) {
            try (Stage s = with("wpn.scattergun")) {
                s.fill(162, 310, 200, 320, mat).fill(200, 300, 204, 320, Mat.STONE).aim(40, 8);
                int near = s.count(mat, 162, 300, 180, 320);
                s.hold(FIRE).ticks(1).hold(0);
                assertTrue(s.body().vx < -40, "kick " + s.body().vx);
                assertTrue(s.run.debris().count() > 80, "flying " + s.run.debris().count());
                s.ticks(6);
                assertTrue(s.count(mat, 162, 300, 180, 320) < near / 2, "a hole is blown");
            }
        }
    }

    @Test
    void scattergunHitsHardUpClose() {
        try (Stage s = with("wpn.scattergun")) {
            s.run.swarm().spawn("enm.lodeback", 185, Stage.FLOOR);
            EnemyView e = s.run.enemies().getFirst();
            s.hold(FIRE).ticks(6);
            assertEquals(56, (1 - e.health01()) * 260, 9);
        }
    }

    @Test
    void theShellComesDownWhereItWasAimed() {
        for (int[] to : new int[][] {{120, 0}, {150, -40}, {-90, 0}}) {
            try (Stage s = with("wpn.mortar")) {
                int stone = s.count(Mat.STONE);
                float x = s.body().centerX();
                float y = s.body().centerY();
                int tx = (int) x + to[0];
                int ty = (int) y + to[1];
                s.fill(tx - 4, ty + 1, tx + 4, ty + 5, Mat.QUARTZ);
                s.aim(to[0], to[1]).hold(FIRE).ticks(1).hold(0).ticks(90);
                assertEquals(1, s.events.stream().filter(e -> e instanceof GameEvent.Exploded b
                        && Math.abs(b.x() - tx) < 10 && Math.abs(b.y() - ty) < 10).count(), "aimed at " + tx + ", " + ty);
                assertTrue(to[1] < 0 || s.count(Mat.STONE) < stone - 200, "crater");
            }
        }
    }

    @Test
    void theSprayerLeavesBurningOil() {
        try (Stage s = with("wpn.flamer")) {
            s.hold(FIRE).ticks(60).hold(0);
            int burning = 0;
            for (int i = 0; i < s.run.debris().count(); i++) {
                int c = s.run.debris().cell(i);
                burning += Cell.mat(c) == Mat.OIL && Cell.burning(c) ? 1 : 0;
            }
            for (int y = 200; y < 320; y++) {
                for (int x = 140; x < 400; x++) {
                    int c = s.run.world().get(x, y);
                    burning += Cell.mat(c) == Mat.OIL && Cell.burning(c) ? 1 : 0;
                }
            }
            assertTrue(burning > 15, "burning cells " + burning);
            assertTrue(s.beams("vfx.flame") >= 9);
        }
    }

    @Test
    void theLanceBuildsABridgeOverWaterAndLava() {
        for (int[] pair : new int[][] {{Mat.WATER, Mat.ICE}, {Mat.LAVA, Mat.OBSIDIAN}}) {
            try (Stage s = with("wpn.cryo_lance")) {
                s.fill(170, 320, 260, 350, pair[0]).hold(FIRE);
                for (int i = 0; i < 90; i++) {
                    s.aim(24 + i * 0.8f, 9).ticks(1);
                }
                int covered = 0;
                for (int x = 180; x < 230; x++) {
                    covered += s.count(pair[1], x, 312, x + 1, 335) >= 2 ? 1 : 0;
                }
                assertTrue(covered >= 45, "covered " + covered + " of 50");
                s.hold(PlayerInput.RIGHT).aim(60, 0).ticks(45);
                assertTrue(s.body().x > 180 && s.body().footY() < 326, "walks over it, at " + s.body().x + ", " + s.body().footY());
            }
        }
    }

    @Test
    void theLanceQuenchesEmberAndNeverFreezesItsOwnerIn() {
        try (Stage s = with("wpn.cryo_lance")) {
            s.fill(200, 280, 230, 320, Mat.EMBER).hold(FIRE).ticks(20);
            assertTrue(s.count(Mat.EMBER_QUENCHED) > 20);
            s.fill(130, 280, 199, 320, Mat.WATER).ticks(40);
            Terrain t = s.run.terrain();
            assertTrue(t.isFree((int) s.body().x, (int) s.body().y, 8, 16));
        }
    }

    @Test
    void arcsChainFromBodyToBody() {
        try (Stage s = with("wpn.arc_coil")) {
            for (int i = 0; i < 5; i++) {
                s.run.swarm().spawn("enm.rimeback", 230 + i * 34, Stage.FLOOR);
            }
            // Beyond the reach of the first shot, if one starts at the player.
            s.hold(FIRE).ticks(1);
            long hurt = s.run.enemies().stream().filter(e -> e.health01() < 1).count();
            assertEquals(4, hurt, "one struck and three jumps");
        }
    }

    @Test
    void currentRunsThroughAVeinIntoWhateverTouchesIt() {
        for (int mat : new int[] {Mat.IRON, Mat.WATER, Mat.BUILT_METAL}) {
            try (Stage s = with("wpn.arc_coil")) {
                // Under the floor, so that the enemy is touched by the vein only.
                s.fill(175, 320, 265, 326, mat);
                s.run.swarm().spawn("enm.lodeback", 250, 319);
                s.run.swarm().spawn("enm.lodeback", 400, 319);
                s.aim(30, 12).hold(FIRE).ticks(2);
                assertTrue(s.run.enemies().get(0).health01() < 1, "on the vein");
                assertEquals(1, s.run.enemies().get(1).health01(), "off the vein");
                assertEquals(100, s.run.player().health());
            }
        }
    }

    @Test
    void arcsLightMethaneAndFuseSand() {
        try (Stage s = with("wpn.arc_coil")) {
            s.fill(200, 280, 260, 320, Mat.SAND).fill(180, 300, 186, 315, Mat.METHANE).hold(FIRE).ticks(1);
            assertTrue(s.count(Mat.FIRE) > 0);
            assertTrue(s.count(Mat.QUARTZ) > 3);
        }
    }

    @Test
    void conductorArcsFromAKill() {
        try (Stage s = with("wpn.rivet_gun").rank("up.conductor")) {
            int prey = s.run.swarm().spawn("enm.skitterling", 300, Stage.FLOOR);
            for (int x : new int[] {285, 320, 345}) {
                s.run.swarm().spawn("enm.rimeback", x, Stage.FLOOR);
            }
            s.run.targets().damage(prey, Damage.of(1000, Damage.Kind.BULLET, TargetGroup.PLAYER));
            s.ticks(2);
            assertEquals(2, s.run.enemies().stream().filter(e -> e.health01() < 1).count());
        }
    }

    @Test
    void combustorAndColdSnapRollOnHits() {
        int[] seen = new int[3];
        try (Stage s = with("wpn.rivet_gun").rank("up.combustor").rank("up.cold_snap")) {
            s.ctx.director().mode(Director.Mode.OFF);
            s.aim(0, -100).hold(FIRE);
            int last = 24;
            for (int i = 0; i < 3000; i++) {
                s.ticks(1);
                if (hand(s).ammo() < last) {
                    var spec = s.run.projectiles().spec(s.run.projectiles().count() - 1);
                    seen[spec.status() == 0 ? 0 : spec.status() == 1 ? 1 : 2]++;
                    assertEquals(spec.status() == 8 ? 1 : 0, spec.statusSeconds());
                }
                last = hand(s).ammo();
            }
        }
        int all = seen[0] + seen[1] + seen[2];
        assertEquals(0.25, seen[1] / (double) all, 0.08, "of " + all);
        assertEquals(0.19, seen[2] / (double) all, 0.08, "of " + all);
    }

    @Test
    void exhaustBurnsWhatIsBelow() {
        try (Stage s = with("wpn.rivet_gun").rank("up.exhaust_burn")) {
            s.fill(130, 318, 170, 320, Mat.MOSS);
            s.run.player().teleport(150, 304);
            s.hold(PlayerInput.JUMP).ticks(12);
            int burning = 0;
            for (int x = 130; x < 170; x++) {
                for (int y = 316; y < 320; y++) {
                    burning += Cell.burning(s.run.world().get(x, y)) || s.run.world().mat(x, y) == Mat.FIRE ? 1 : 0;
                }
            }
            assertTrue(burning > 0);
        }
    }

    // ---- overclocks and what kills set off

    private static int spawn(Stage s, String type, int x) {
        return s.run.swarm().spawn(type, x, Stage.FLOOR);
    }

    /** Until all chains have ended; nobody comes near in that time. */
    private static int killsOfOne(Stage s, int victim) {
        s.run.targets().damage(victim, Damage.of(1000, Damage.Kind.BULLET, TargetGroup.PLAYER));
        s.ticks(12);
        return s.run.summary().kills();
    }

    @Test
    void aRowOfFortyDoesNotDieFromOneShot() {
        for (boolean wet : new boolean[] {false, true}) {
            try (Stage s = with("wpn.rivet_gun").rank("up.conductor")) {
                int middle = 0;
                for (int i = 0; i < 40; i++) {
                    int id = spawn(s, "enm.skitterling", 10 + i * 7);
                    middle = i == 20 ? id : middle;
                    if (wet) {
                        s.run.targets().damage(id, new Damage(0, Damage.Kind.COLD, 0, 0, 0, Status.WET, 0));
                    }
                }
                assertEquals(40, s.run.enemies().size());
                int dead = killsOfOne(s, middle);
                assertTrue(dead >= 2 && dead <= 7, dead + " dead, wet " + wet);
                assertTrue(s.beams("vfx.arc") <= 6);
            }
        }
    }

    @Test
    void liveRivetsShockWhatComesNearAndTheOldestGoOut() {
        try (Stage s = with("wpn.rivet_gun").rank("up.oc_rivet")) {
            s.fill(200, 200, 260, 320, Mat.STONE).hold(FIRE).ticks(2).hold(0).ticks(15);
            int id = spawn(s, "enm.rimeback", 180);
            s.events.clear();
            s.ticks(31);
            assertEquals(1, s.beams("vfx.arc"));
            assertTrue(s.run.enemies().getFirst().id() == id && s.run.enemies().getFirst().health01() < 1);
        }
        try (Stage s = with("wpn.rivet_gun").rank("up.oc_rivet")) {
            s.fill(200, 200, 260, 320, Mat.BEDROCK).hold(FIRE).ticks(10 * 16).hold(0).ticks(12);
            assertTrue(s.run.projectiles().count() >= 15, "they all stick");
            for (int i = 0; i < 3; i++) {
                spawn(s, "enm.lodeback", 184);
            }
            s.events.clear();
            s.ticks(30);
            assertTrue(s.beams("vfx.arc") <= 12, "arcs " + s.beams("vfx.arc"));
            assertTrue(s.beams("vfx.arc") >= 8, "arcs " + s.beams("vfx.arc"));
            s.ticks(180);
            s.events.clear();
            s.ticks(60);
            assertEquals(0, s.beams("vfx.arc"), "out after 3 s");
        }
    }

    @Test
    void liveRivetsLightMethane() {
        try (Stage s = with("wpn.rivet_gun").rank("up.oc_rivet")) {
            s.fill(200, 200, 260, 320, Mat.STONE).hold(FIRE).ticks(2).hold(0).ticks(15);
            spawn(s, "enm.rimeback", 180);
            s.ticks(10).fill(186, 306, 200, 318, Mat.METHANE).ticks(22);
            assertTrue(s.count(Mat.FIRE) > 0 || s.events.stream().anyMatch(e -> e instanceof GameEvent.Exploded));
        }
    }

    @Test
    void shrapnelTurnsLooseSandIntoPellets() {
        int[] pellets = new int[3];
        for (int i = 0; i < 3; i++) {
            try (Stage s = with("wpn.scattergun")) {
                if (i > 0) {
                    s.rank("up.oc_scatter");
                }
                if (i < 2) {
                    s.fill(162, 306, 200, 320, Mat.SAND);
                }
                s.aim(40, -2).hold(FIRE).ticks(1).hold(0);
                pellets[i] = (int) IntStream.range(0, s.run.projectiles().count())
                        .filter(n -> s.run.projectiles().spec(n).sprite().equals("shot.pellet")).count();
            }
        }
        assertTrue(pellets[1] > 7 && pellets[1] <= 13, "with sand " + pellets[1]);
        assertTrue(pellets[0] <= 7 && pellets[2] == 7);
    }

    @Test
    void theClusterShellMakesThreeSmallCraters() {
        try (Stage s = with("wpn.mortar").rank("up.oc_mortar").rank("up.demolitionist")) {
            s.aim(110, 5).hold(FIRE).ticks(1).hold(0);
            assertEquals(3, s.run.projectiles().count());
            assertEquals(27, s.run.projectiles().spec(0).damage(), 0.01f);
            s.ticks(90);
            List<GameEvent.Exploded> blasts = s.events.stream()
                    .filter(e -> e instanceof GameEvent.Exploded)
                    .map(e -> (GameEvent.Exploded) e).toList();
            assertEquals(3, blasts.size());
            assertEquals(14, blasts.getFirst().radius(), "11 x 1.25");
        }
    }

    @Test
    void theMortarRollsForEffectsToo() {
        try (Stage s = with("wpn.mortar").rank("up.cold_snap").rank("up.cold_snap").rank("up.demolitionist")) {
            for (int i = 0; i < 6; i++) {
                spawn(s, "enm.lodeback", 250 + i % 2 * 30);
            }
            boolean chilled = false;
            for (int i = 0; i < 600 && !chilled; i++) {
                s.aim(105, 5).hold(FIRE).ticks(1);
                chilled = s.run.enemies().stream().anyMatch(e -> (e.status() & Status.CHILLED) != 0);
            }
            assertTrue(chilled);
        }
    }

    @Test
    void whatDiesBurningSpillsBurningOil() {
        for (boolean burning : new boolean[] {true, false}) {
            try (Stage s = with("wpn.flamer").rank("up.oc_flamer")) {
                int id = spawn(s, "enm.skitterling", 250);
                s.run.targets().damage(id, new Damage(1000, Damage.Kind.FIRE, TargetGroup.PLAYER, 0, 0,
                        burning ? Status.BURNING : 0, 0));
                s.ticks(2);
                int oil = 0;
                for (int i = 0; i < s.run.debris().count(); i++) {
                    oil += Cell.mat(s.run.debris().cell(i)) == Mat.OIL ? 1 : 0;
                }
                assertEquals(burning ? 14 : 0, oil);
            }
        }
    }

    @Test
    void whatDiesFrozenBurstsButNotForEver() {
        try (Stage s = with("wpn.cryo_lance").rank("up.oc_cryo")) {
            int first = 0;
            for (int i = 0; i < 20; i++) {
                int id = spawn(s, "enm.skitterling", 20 + i * 14);
                first = i == 0 ? id : first;
                s.run.targets().damage(id, new Damage(0, Damage.Kind.COLD, 0, 0, 0, Status.FROZEN, 5));
            }
            s.run.targets().damage(first, Damage.of(1000, Damage.Kind.BULLET, TargetGroup.PLAYER));
            s.ticks(1);
            int early = s.run.summary().kills();
            s.ticks(12);
            assertEquals(5, s.cues("vfx.cold_burst"));
            assertTrue(early < s.run.summary().kills() && s.run.summary().kills() < 20, "a wave, not all at once: " + early);
        }
        try (Stage s = with("wpn.cryo_lance").rank("up.oc_cryo")) {
            killsOfOne(s, spawn(s, "enm.skitterling", 250));
            assertEquals(0, s.cues("vfx.cold_burst"), "only frozen ones");
        }
    }

    @Test
    void conductiveArcsReachSixMoreAndKeepTheirStrengthInTheWet() {
        try (Stage s = with("wpn.arc_coil").rank("up.oc_arc")) {
            for (int i = 0; i < 9; i++) {
                int id = spawn(s, "enm.rimeback", 190 + i * 25);
                s.run.targets().damage(id, new Damage(0, Damage.Kind.COLD, 0, 0, 0, Status.WET, 0));
            }
            s.hold(FIRE).ticks(1);
            List<Float> lost = s.run.enemies().stream().map(e -> 1 - e.health01()).filter(x -> x > 0).toList();
            assertEquals(lost.getFirst(), lost.getLast(), 0.001f, "no weaker at the end: " + lost);
            assertTrue(lost.size() >= 4, lost.toString());
        }
    }

    @Test
    void anOverclockIsOfferedOnlyWithItsWeaponAndFromLevelThree() {
        OverclockBench.GUNS.forEach((card, gun) -> {
            var needs = Upgrades.ALL.get(card).needs();
            var with = Profile.fresh(1).withLoadout(Map.of("slot.1", gun));
            assertTrue(needs.met(with, 3) && !needs.met(with, 2), card);
            assertTrue(!needs.met(with.withLoadout(Map.of("slot.2", "tool.satchel")), 9), card);
        });
    }

    /** About 10 to 45 percent faster, over all hazards; see {@link OverclockBench} for the numbers. */
    @Test
    void overclocksHelpAgainstACrowdButDoNotReplaceTheGun() {
        OverclockBench.GUNS.keySet().stream().sorted().forEach(card -> {
            float without = 0;
            float with = 0;
            for (int hazard = 1; hazard <= 3; hazard++) {
                without += OverclockBench.seconds(card, false, hazard, 5);
                with += OverclockBench.seconds(card, true, hazard, 5);
            }
            float faster = without / with;
            assertTrue(faster > 1.05f && faster < 1.5f, card + " " + faster);
        });
    }
}
