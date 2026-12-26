package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.PlayerView.WeaponView;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Terrain;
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
                assertEquals(1, s.events.stream().filter(e -> e instanceof io.worxbend.lodeember.core.api.GameEvent.Exploded b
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
        assertEquals(0.15, seen[1] / (double) all, 0.08, "of " + all);
        assertEquals(0.13, seen[2] / (double) all, 0.08, "of " + all);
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
}
