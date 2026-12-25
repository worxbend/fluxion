package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;

class UtilityTest {
    private static final int USE = PlayerInput.UTILITY;

    private static Stage with(String tool) {
        Stage s = new Stage();
        s.run.player().equip(2, tool);
        return s;
    }

    private static int amount(Stage s) {
        return s.run.player().utilityAmount();
    }

    @Test
    void satchelIsThrownSticksAndBlows() {
        try (Stage s = with("tool.satchel")) {
            assertEquals(3, amount(s));
            s.aim(80, -30).hold(USE).ticks(60);
            assertEquals(2, amount(s), "one press, one charge");
            assertEquals(1, s.cues("sfx.satchel_stick"));
            int stone = s.count(Mat.STONE);
            s.hold(0).ticks(1).hold(USE).ticks(3);
            assertEquals(2, amount(s));
            assertEquals(1, s.events.stream().filter(e -> e instanceof GameEvent.Exploded x && x.radius() == 26).count());
            assertTrue(s.count(Mat.STONE) < stone - 300);
            s.hold(0).ticks(20 * 60);
            assertEquals(3, amount(s), "one comes back");
        }
    }

    /** A basin of a liquid beside the player. */
    private static Stage basin(Stage s, int mat) {
        return s.fill(170, 320, 230, 350, mat).aim(30, 9);
    }

    @Test
    void siphonFillsAndSpraysWithoutLosingACell() {
        try (Stage s = basin(with("tool.siphon"), Mat.WATER)) {
            int all = s.count(Mat.WATER);
            s.hold(USE).ticks(12);
            assertEquals(100, amount(s), 9);
            assertEquals(Mat.WATER, s.run.player().utilityMat());
            s.ticks(160);
            assertEquals(400, amount(s));
            assertEquals(all - 400, s.count(Mat.WATER));
            // Still held on the water: it goes on sucking and does not spit.
            s.ticks(20);
            assertEquals(400, amount(s));
            s.hold(0).ticks(1).aim(-60, -20).hold(USE).ticks(30);
            assertEquals(100, amount(s), 15);
            s.ticks(30).hold(0).ticks(60);
            assertEquals(0, amount(s));
            assertEquals(Mat.AIR, s.run.player().utilityMat());
            assertEquals(all, s.count(Mat.WATER), 12);
        }
    }

    @Test
    void siphonKeepsToOneLiquid() {
        try (Stage s = basin(with("tool.siphon"), Mat.WATER)) {
            s.hold(USE).ticks(10).hold(0).ticks(1);
            int held = amount(s);
            s.fill(170, 320, 230, 350, Mat.OIL).hold(USE).ticks(3);
            assertTrue(amount(s) < held, "cannot take oil, so it sprays the water");
            assertEquals(Mat.WATER, s.run.player().utilityMat());
        }
    }

    @Test
    void moltenGoldGoesToTheBagAtHalfAgainItsWorth() {
        try (Stage s = with("tool.siphon")) {
            s.fill(170, 320, 190, 336, Mat.MOLTEN_GOLD).aim(30, 9).hold(USE).ticks(60);
            int taken = 320 - s.count(Mat.MOLTEN_GOLD) - s.count(Mat.GOLD);
            assertTrue(taken > 200, "taken " + taken);
            assertEquals(taken / 32 * 3, s.run.bag().count("res.gold"));
            assertEquals(0, amount(s));
        }
    }

    @Test
    void forTheCrucibleGoldFillsTheTankFirst() {
        try (Stage s = new Stage()) {
            Prospector p = new Prospector(Stage.withSpec(s.run, new RunSpec(1, "msn.crucible", 2, "res.gold", 900, 1, false)));
            p.teleport(Stage.HOME, Stage.FLOOR);
            p.equip(2, "tool.siphon");
            s.fill(170, 320, 190, 336, Mat.MOLTEN_GOLD);
            for (int i = 0; i < 12; i++) {
                p.tick(new PlayerInput(USE, 180, 321));
            }
            assertTrue(p.utilityAmount() > 60, "held " + p.utilityAmount());
            assertEquals(Mat.MOLTEN_GOLD, p.utilityMat());
            assertEquals(0, s.run.bag().count("res.gold"));
        }
    }

    @Test
    void aFullBagLeavesTheGoldWhereItIs() {
        try (Stage s = with("tool.siphon")) {
            s.ctx.loot().stow("res.iron", 1000);
            s.fill(170, 320, 190, 336, Mat.MOLTEN_GOLD).aim(30, 9).hold(USE).ticks(5);
            assertEquals(320, s.count(Mat.MOLTEN_GOLD) + s.count(Mat.GOLD));
            assertEquals(1, s.events.stream().filter(e -> e instanceof GameEvent.Notice n && n.id().equals("msg.bag_full")).count());
        }
    }

    @Test
    void rockShieldsLiquidFromTheSiphon() {
        try (Stage s = with("tool.siphon")) {
            s.fill(172, 260, 178, 320, Mat.STONE).fill(178, 290, 200, 320, Mat.WATER).aim(40, 0).hold(USE).ticks(20);
            assertEquals(0, amount(s));
        }
    }

    @Test
    void lavaCanBeCarriedAndPoured() {
        try (Stage s = basin(with("tool.siphon"), Mat.LAVA)) {
            s.hold(USE).ticks(20).hold(0).ticks(1).aim(-60, -10).hold(USE).ticks(4);
            int flying = 0;
            for (int i = 0; i < s.run.debris().count(); i++) {
                flying += Cell.mat(s.run.debris().cell(i)) == Mat.LAVA ? 1 : 0;
            }
            assertTrue(flying > 20);
        }
    }
}
