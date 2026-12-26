package io.worxbend.lodeember.core.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Placement;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.player.Stage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StructureSystemTest {
    private static Stage rich() {
        // Ore that is not the contract's, and too little to win a level: neither may interrupt.
        RunSpec spec = new RunSpec(1, "msn.haul", 4, "res.ember", 50, 1, false);
        Stage s = new Stage(spec, Map.of("bld.hearth", 5, "bld.drafting", 5, "bld.vault", 5, "bld.ramparts", 4));
        s.ctx.loot().stow("res.iron", 24);
        s.ctx.loot().stow("res.coal", 8);
        s.ctx.loot().stow("res.gold", 7);
        s.ctx.loot().stow("res.rimeglass", 8);
        return s;
    }

    private static StructureView only(Stage s) {
        assertEquals(1, s.run.structures().size());
        return s.run.structures().getFirst();
    }

    @Test
    void everyStructureStandsOnTheFloorAndCostsWhatThePlanSays() {
        for (StructureDef def : StructureTypes.ALL.all()) {
            try (Stage s = rich()) {
                int iron = s.run.bag().count("res.iron");
                Placement p = s.run.plan(def.id(), 170, 320 - def.h() - 5, 0);
                assertNull(p.refusal(), def.id());
                assertEquals(def.cost().times(0.7f).units(), p.cost().units());
                assertNull(s.run.builder().build(def.id(), 170, 320 - def.h() - 5, 0));
                s.ticks(1);
                StructureView v = only(s);
                assertEquals(p.x(), v.x());
                assertEquals(p.y(), v.y());
                assertTrue(def.id().equals("str.platform") || v.y() + def.h() == 320, def.id() + " slides down to the floor");
                assertEquals("build", v.state());
                assertEquals(1, v.health01());
                assertEquals(iron - p.cost().units().get("res.iron"), s.run.bag().count("res.iron"));
                assertTrue(s.count(Mat.BUILT_METAL) + s.count(Mat.PLATFORM) > 0);
            }
        }
    }

    @Test
    void refusesWithAReason() {
        try (Stage s = new Stage()) {
            assertEquals("msg.not_ready", s.run.plan("str.turret", 170, 308, 0).refusal());
        }
        try (Stage s = rich()) {
            assertEquals("msg.no_room", s.run.plan("str.turret", 300, 308, 0).refusal(), "too far");
            assertEquals("msg.no_room", s.run.plan("str.turret", 170, 270, 0).refusal(), "in the air");
            assertEquals("msg.no_room", s.run.plan("str.turret", 146, 308, 0).refusal(), "on the player");
            assertEquals("msg.no_room", s.run.plan("str.turret", 170, 340, 0).refusal(), "in rock");
            assertNull(s.run.builder().build("str.relay_gate", 180, 296, 0));
            assertEquals("msg.limit_reached", s.run.plan("str.relay_gate", 100, 296, 0).refusal());
            assertEquals("msg.no_room", s.run.plan("str.turret", 185, 306, 0).refusal(), "taken");
            s.ctx.loot().pay(new io.worxbend.lodeember.core.api.Cost(Map.of("res.coal", s.run.bag().count("res.coal"))));
            assertEquals("msg.cannot_pay", s.run.plan("str.turret", 110, 308, 0).refusal());
        }
    }

    @Test
    void platformsSnapToEachOtherAndCarry() {
        try (Stage s = rich()) {
            s.run.player().teleport(150, 290);
            assertNull(s.run.builder().build("str.platform", 138, 290, 0));
            Placement p = s.run.plan("str.platform", 165, 294, 0);
            assertEquals(162, p.x());
            assertEquals(290, p.y());
            assertNull(s.run.builder().build("str.platform", 165, 294, 0));
            s.hold(PlayerInput.RIGHT).ticks(20);
            assertEquals(290, s.body().footY());
            assertTrue(s.body().x > 162);
        }
    }

    @Test
    void withoutIronAPlatformIsFreeEveryTenSeconds() {
        try (Stage s = new Stage()) {
            assertTrue(s.run.plan("str.platform", 138, 290, 0).cost().units().isEmpty());
            assertNull(s.run.builder().build("str.platform", 138, 290, 0));
            assertEquals("msg.cannot_pay", s.run.builder().build("str.platform", 170, 270, 0));
            s.ticks(605);
            assertNull(s.run.builder().build("str.platform", 170, 270, 0));
            int id = s.run.structures().getFirst().id();
            s.run.builder().dismantle(id);
            assertEquals(0, s.run.bag().count("res.iron"), "nothing back for a gift");
        }
    }

    @Test
    void aBulwarkHoldsBackLavaAndTurns() {
        try (Stage s = rich()) {
            s.fill(180, 296, 260, 320, Mat.LAVA);
            assertNull(s.run.builder().build("str.bulwark", 172, 296, 0));
            s.ticks(60);
            assertEquals(0, s.count(Mat.LAVA, 100, 200, 172, 330));
            Placement p = s.run.plan("str.bulwark", 110, 312, 1);
            assertEquals(24, p.w());
            assertEquals(8, p.h());
            assertNull(p.refusal());
        }
    }

    @Test
    void dismantlingClearsTheCellsAndReturnsHalf() {
        try (Stage s = rich()) {
            s.run.builder().build("str.turret", 170, 308, 0);
            int before = s.run.bag().count("res.iron");
            s.run.builder().dismantle(only(s).id());
            s.ticks(1);
            assertEquals(0, s.count(Mat.BUILT_METAL));
            int back = s.run.bag().count("res.iron") - before
                    + s.run.nuggets().stream().filter(n -> n.resourceId().equals("res.iron")).mapToInt(n -> n.units()).sum();
            assertEquals(9 / 2, back);
            assertTrue(s.events.stream().anyMatch(e -> e instanceof GameEvent.StructureLost l && l.type().equals("str.turret")));
        }
    }

    @Test
    void damageBreaksItAndLostCellsCostHealthAndGrowBack() {
        try (Stage s = rich()) {
            s.run.builder().build("str.bulwark", 172, 296, 0);
            int id = only(s).id();
            s.fill(172, 296, 180, 302, Mat.AIR).ticks(13);
            assertEquals(192, s.count(Mat.BUILT_METAL));
            assertEquals(0.75f, only(s).health01(), 0.01f);
            s.run.targets().damage(id, Damage.of(149, Damage.Kind.MELEE, TargetGroup.FIRST_ENEMY));
            s.ticks(1);
            assertEquals(1, s.run.structures().size());
            s.run.targets().damage(id, Damage.of(2, Damage.Kind.MELEE, TargetGroup.FIRST_ENEMY));
            s.ticks(1);
            assertEquals(0, s.run.structures().size());
            assertEquals(0, s.count(Mat.BUILT_METAL));
        }
    }

    @Test
    void acidGnawsSlowlyAndForemanToughens() {
        try (Stage s = rich()) {
            s.rank("up.foreman");
            s.run.builder().build("str.bulwark", 172, 296, 0);
            for (int i = 0; i < 60; i++) {
                s.fill(180, 310, 183, 320, Mat.ACID).ticks(1);
            }
            assertEquals(1 - 15 / 280f, only(s).health01(), 0.02f);
        }
    }

    @Test
    void ownBlastsHurtStructuresLessAndLeaveThemWhole() {
        try (Stage s = rich()) {
            s.run.builder().build("str.bulwark", 172, 296, 0);
            s.run.blast(new Blast(176, 308, 18, 20, 60, TargetGroup.PLAYER, false));
            s.ticks(14);
            assertEquals(192, s.count(Mat.BUILT_METAL));
            assertEquals(1 - 24 / 200f, only(s).health01(), 0.01f);
        }
    }

    @Test
    void turretsShootWhatTheySeeAndNothingElse() {
        for (boolean wall : new boolean[] {false, true}) {
            try (Stage s = rich()) {
                s.run.builder().build("str.turret", 190, 308, 0);
                s.run.player().teleport(60, Stage.FLOOR);
                if (wall) {
                    s.fill(215, 220, 219, 320, Mat.STONE);
                }
                s.run.swarm().spawn("enm.lodeback", 280, Stage.FLOOR);
                EnemyView e = s.run.enemies().getFirst();
                s.ticks(70);
                assertEquals(!wall, e.health01() < 1);
                if (!wall) {
                    float lost = (1 - e.health01()) * 260;
                    assertTrue(lost >= 14 && lost <= 35, "4 shots of 7 a second: " + lost);
                    assertEquals(0, Math.abs(only(s).aim()), 0.4f);
                }
                assertEquals(144, s.count(Mat.BUILT_METAL), "never shoots itself");
            }
        }
    }

    @Test
    void theSmelterHeatsForFortyFiveSeconds() {
        try (Stage s = rich()) {
            List<HeatZone> zones = new ArrayList<>();
            StructureSystem system = new StructureSystem(Stage.recordingHeat(s.run, zones));
            assertNull(system.build("str.smelter", 170, 308, 0));
            for (int i = 0; i < 46 * 60; i++) {
                system.tick();
            }
            assertEquals(45 * 60, zones.size(), 2);
            assertTrue(zones.stream().allMatch(z -> z.radius() == 40 && !z.cold()));
            assertEquals("idle", system.all().getFirst().state());
            assertEquals(0, system.all().getFirst().value01());
        }
    }

    @Test
    void theRigMinesOreSoaksBlastsparAndHandsItOver() {
        try (Stage s = rich()) {
            s.fill(160, 324, 200, 334, Mat.IRON).fill(160, 334, 200, 336, Mat.BLASTSPAR);
            assertNull(s.run.builder().build("str.bore_rig", 172, 304, 0));
            s.run.player().teleport(60, Stage.FLOOR);
            int iron = s.count(Mat.IRON);
            s.ticks(8 + 60);
            int mined = iron - s.count(Mat.IRON);
            assertEquals(40, mined, 2);
            assertEquals("work", only(s).state());
            assertTrue(Cell.timer(s.run.world().get(180, 335)) > 90 && Cell.timer(s.run.world().get(180, 335)) < 128);
            s.ticks(120);
            assertTrue(only(s).value01() > 0.15f);
            s.run.player().teleport(160, Stage.FLOOR);
            s.ticks(2);
            assertEquals(0, only(s).value01(), 0.01f);
        }
    }

    @Test
    void theRelayLetsThePlayerIn() {
        try (Stage s = rich()) {
            s.run.builder().build("str.relay_gate", 170, 296, 0);
            s.hold(PlayerInput.RIGHT).ticks(16);
            assertTrue(s.body().x > 166, "at " + s.body().x);
            assertEquals(318, s.body().footY());
        }
    }

    @Test
    void rampartsRiseWithTheSiege() {
        try (Stage s = rich()) {
            s.run.events().emit(new GameEvent.PhaseChanged(RunPhase.SURGE, RunPhase.SIEGE));
            s.ticks(2);
            List<StructureView> all = s.run.structures();
            assertEquals(4, all.stream().filter(v -> v.type().equals("str.rampart_turret")).count());
            List<StructureView> walls = all.stream().filter(v -> v.type().equals("str.rampart_wall")).toList();
            assertEquals(2, walls.size());
            assertTrue(walls.stream().allMatch(w -> s.run.layout().inBase(w.x() + 7, 320)));
            s.run.targets().damage(walls.getFirst().id(), Damage.of(325, Damage.Kind.MELEE, TargetGroup.NONE));
            assertEquals(0.5f, s.run.structures().stream().filter(v -> v.id() == walls.getFirst().id()).findFirst().orElseThrow()
                    .health01(), 0.01f);
            s.run.builder().dismantle(walls.getFirst().id());
            assertEquals(6, s.run.structures().size(), "they stay");
            s.run.targets().damage(walls.getFirst().id(), Damage.of(400, Damage.Kind.MELEE, TargetGroup.NONE));
            s.ticks(1);
            assertEquals(5, s.run.structures().size());
            List<Integer> feet = s.run.structures().stream().filter(v -> v.type().equals("str.rampart_turret"))
                    .map(v -> v.y() + 12).sorted().toList();
            assertEquals(List.of(280, 320, 320, 320), feet, "one still on its wall, one down with the other");
            assertEquals(4 * 144 + 14 * 40, s.count(Mat.BUILT_METAL));
        }
    }

    @Test
    void turretsOnTheWallReachWhatStormsIt() {
        try (Stage s = rich()) {
            s.run.events().emit(new GameEvent.PhaseChanged(RunPhase.SURGE, RunPhase.SIEGE));
            s.run.player().teleport(512, Stage.FLOOR);
            s.ticks(2);
            // Right at the foot of the wall, on both sides.
            s.run.swarm().spawn("enm.lodeback", 512 + 203 + 7 + 15, Stage.FLOOR);
            s.run.swarm().spawn("enm.lodeback", 512 - 203 - 7 - 15, Stage.FLOOR);
            List<EnemyView> prey = List.copyOf(s.run.enemies());
            s.ticks(40);
            assertEquals(2, prey.size());
            assertTrue(prey.stream().allMatch(e -> e.health01() < 1));
        }
        try (Stage s = new Stage()) {
            s.run.events().emit(new GameEvent.PhaseChanged(RunPhase.SURGE, RunPhase.SIEGE));
            s.ticks(2);
            assertFalse(s.run.structures().stream().anyMatch(v -> true), "nothing without the building");
        }
    }
}
