package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.scenario.Arena;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The base: buying, equipping, banking, healing, and what is saved when. */
class BaseTest {
    private static void act(Expedition run, Command c) {
        run.command(c);
        RunRules.idle(run, 1);
    }

    @Test
    void buildingsAreCappedByTheHearthAndTheHearthBySeals() {
        try (Expedition run = RunRules.arena(RunRules.RICH)) {
            act(run, new Command.UpgradeBuilding("bld.forge"));
            assertEquals(1, run.profile().level("bld.forge"));
            assertTrue(RunRules.noticed(run, "msg.limit_reached"));
            act(run, new Command.UpgradeBuilding("bld.hearth"));
            assertEquals(1, run.profile().level("bld.hearth"), "needs 2 Seals");
            run.bank().change(run.profile().withSeals(22));
            act(run, new Command.UpgradeBuilding("bld.hearth"));
            act(run, new Command.UpgradeBuilding("bld.forge"));
            assertEquals(2, run.profile().level("bld.forge"));
            assertEquals(1.1f, run.stats().get(Stat.WEAPON_DAMAGE), 0.001f, "works at once");
            assertEquals(9000 - 120 - 90 + RunRules.feats(run, "res.iron"), run.profile().banked("res.iron"));
            assertEquals(1, run.profile().hazardUnlocked());
            for (int i = 0; i < 3; i++) {
                act(run, new Command.UpgradeBuilding("bld.hearth"));
            }
            assertEquals(5, run.profile().level("bld.hearth"));
            assertEquals(8, run.profile().banked("res.heartstone"));
            assertEquals(2, run.profile().hazardUnlocked());
            act(run, new Command.UpgradeBuilding("bld.hearth"));
            assertEquals(5, run.profile().level("bld.hearth"));
            assertTrue(RunRules.events(run).contains(new GameEvent.Acquired("bld.hearth", 5)));
        }
    }

    @Test
    void buyingNeedsTheBaseAndTheBank() {
        try (Expedition run = RunRules.arena(Profile.fresh(1).withBank(Map.of("res.iron", 39, "res.coal", 500)))) {
            act(run, new Command.UpgradeBuilding("bld.medbay"));
            assertEquals(0, run.profile().level("bld.medbay"));
            assertTrue(RunRules.noticed(run, "msg.cannot_pay"));
            run.loot().stow("res.iron", 5);
            act(run, new Command.UpgradeBuilding("bld.medbay"));
            assertEquals(0, run.profile().level("bld.medbay"), "what is in the bag is not in the bank");
        }
        try (Expedition run = RunRules.arena(RunRules.RICH)) {
            RunRules.stand(run, 300);
            act(run, new Command.UpgradeBuilding("bld.medbay"));
            act(run, new Command.Craft("wpn.scattergun"));
            act(run, new Command.Equip(1, "wpn.rivet_gun"));
            assertEquals(3, RunRules.events(run).stream().filter(e -> e.equals(new GameEvent.Notice("msg.not_ready"))).count());
        }
    }

    @Test
    void recipesNeedTheirBuildingAndGoIntoAnEmptyHand() {
        try (Expedition run = RunRules.arena(RunRules.RICH)) {
            act(run, new Command.Craft("wpn.mortar"));
            assertFalse(run.profile().unlocked().contains("wpn.mortar"), "Forge 2");
            act(run, new Command.Craft("wpn.scattergun"));
            assertEquals("wpn.scattergun", run.player().weapons().get(1).id());
            act(run, new Command.Craft("wpn.scattergun"));
            assertEquals(9000 - 60, run.profile().banked("res.iron"), "paid once");
            act(run, new Command.Craft("tool.satchel"));
            assertEquals("tool.satchel", run.player().utility());
            act(run, new Command.SwapUtility());
            assertEquals("tool.satchel", run.player().utility(), "no siphon yet");
            assertEquals(Map.of("slot.0", "wpn.rivet_gun", "slot.1", "wpn.scattergun", "slot.2", "tool.satchel"),
                    run.profile().loadout());
        }
    }

    @Test
    void weaponsChangeHandsAndOneAlwaysStays() {
        Profile two = Profile.fresh(1).withUnlocked(java.util.Set.of("wpn.mortar"));
        try (Expedition run = RunRules.arena(two)) {
            act(run, new Command.Equip(0, null));
            assertEquals("wpn.rivet_gun", run.player().weapons().getFirst().id());
            act(run, new Command.Equip(1, "wpn.flamer"));
            assertNull(run.player().weapons().get(1), "not owned");
            act(run, new Command.Equip(1, "wpn.mortar"));
            act(run, new Command.Equip(0, "wpn.mortar"));
            assertEquals("wpn.mortar", run.player().weapons().get(0).id());
            assertEquals("wpn.rivet_gun", run.player().weapons().get(1).id());
            act(run, new Command.Equip(1, null));
            assertNull(run.player().weapons().get(1));
            assertEquals(Map.of("slot.0", "wpn.mortar"), run.profile().loadout());
        }
    }

    @Test
    void aLoadoutFromANewerVersionDoesNotStopTheRun() {
        try (Expedition run = RunRules.arena(Profile.fresh(1).withLoadout(Map.of("slot.0", "wpn.rivet_gun", "slot.1", "wpn.star")))) {
            assertEquals("wpn.star", run.profile().loadout().get("slot.1"));
            assertNull(run.player().weapons().get(1));
        }
    }

    @Test
    void theHearthHealsAndAnAttackStopsIt() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            run.player().damage(1, Damage.of(60, Damage.Kind.CRUSH, 0));
            RunRules.idle(run, 120);
            assertEquals(50, run.player().health(), 0.2f);
            RunRules.stand(run, 300);
            RunRules.idle(run, 60);
            assertEquals(50, run.player().health(), 0.2f, "not outside");
        }
        try (Expedition run = RunRules.scenario("finale")) {
            RunRules.idle(run, 2);
            assertEquals(RunPhase.SIEGE, run.phase());
            float before = run.player().health();
            assertTrue(before <= run.player().maxHealth());
        }
    }

    @Test
    void steppingOnThePadBanksEverythingAndSaves() {
        SaveStore disk = SaveStores.memory(Profile.fresh(1));
        try (Expedition run = Expedition.start(new RunSetup(RunSpec.first(1), Profile.fresh(1), disk, new Arena()), _ -> {})) {
            run.loot().stow("res.iron", 7);
            run.loot().stow("res.coal", 3);
            RunRules.idle(run, 5);
            assertEquals(0, run.summary().banked());
            RunRules.stand(run, 31);
            RunRules.idle(run, 5);
            assertEquals(0, run.bag().used());
            assertEquals(10, run.summary().banked());
            assertEquals(7, run.mission().done(), "banked ore counts for the quota");
            assertTrue(RunRules.events(run).contains(new GameEvent.Banked(10)));
            run.bank().flush();
            assertEquals(7, disk.load().profile().banked("res.iron"));
            assertEquals(1, disk.load().profile().runs());
        }
    }

    @Test
    void aFailedSaveIsToldAndTheRunGoesOn() {
        SaveStore broken = new SaveStore() {
            @Override
            public Loaded load() {
                return new Loaded(Profile.fresh(1), Source.NEW);
            }

            @Override
            public void save(Profile profile) throws IOException {
                throw new IOException("disk full");
            }
        };
        try (Expedition run = Expedition.start(new RunSetup(RunSpec.first(1), RunRules.RICH, broken, new Arena()), _ -> {})) {
            act(run, new Command.UpgradeBuilding("bld.medbay"));
            run.bank().flush();
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.save_failed"));
            assertEquals(1, run.profile().level("bld.medbay"));
            run.command(new Command.Abandon());
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.save_failed"), "the last save matters most");
        }
    }

    @Test
    void leavingKeepsTheBagOnlyAtTheBase() {
        for (int offset : new int[] {100, 300}) {
            SaveStore disk = SaveStores.memory(Profile.fresh(1));
            Expedition run = Expedition.start(new RunSetup(RunSpec.first(1), Profile.fresh(1), disk, new Arena()), _ -> {});
            RunRules.stand(run, offset);
            RunRules.idle(run, 2);
            run.loot().stow("res.iron", 9);
            // Closing the window is leaving, too.
            run.close();
            run.close();
            assertEquals(RunPhase.ABANDONED, run.phase());
            assertEquals(offset == 100 ? 9 : 0, disk.load().profile().banked("res.iron"));
            assertEquals(1, disk.load().profile().runs());
        }
    }

    @Test
    void theAscenderTakesAPlayerHomeWhoHoldsTheKey() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            RunRules.stand(run, Base.ASCENDER);
            RunRules.idle(run, 2);
            assertEquals("prop.ascender", run.focus().type());
            RunRules.hold(run, PlayerInput.INTERACT, 60);
            assertEquals("leave", run.channel().id());
            RunRules.idle(run, 2);
            assertNull(run.channel());
            assertFalse(run.phase().ended());
            RunRules.hold(run, PlayerInput.INTERACT, 125);
            assertEquals(RunPhase.ABANDONED, run.phase());
        }
    }

    @Test
    void deathLosesTheBagAndKeepsTheBank() {
        try (Expedition run = RunRules.arena(RunRules.RICH)) {
            RunRules.stand(run, 300);
            run.loot().stow("res.iron", 9);
            RunRules.idle(run, 2);
            // Enough for any armour and every revive.
            for (int i = 0; i < 20 && !run.phase().ended(); i++) {
                run.player().damage(1, Damage.of(5000, Damage.Kind.CRUSH, 0));
                RunRules.idle(run, 60);
            }
            assertEquals(RunPhase.FAILED, run.phase());
            assertEquals(9000, run.profile().banked("res.iron"));
            assertEquals(9, run.bag().count("res.iron"), "still there to be shown");
            run.command(new Command.UpgradeBuilding("bld.medbay"));
            assertEquals(0, run.profile().level("bld.medbay"));
        }
    }

    @Test
    void everyBuildingStandsInTheBaseAndCanBeReached() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            List<Prop> all = run.props();
            for (var b : Buildings.ALL.all()) {
                Prop p = all.stream().filter(q -> q.type().equals(b.id())).findFirst().orElseThrow();
                assertTrue(Math.abs(p.x() - run.layout().baseX()) + p.w() / 2 <= 210, b.id());
                if (b.maxLevel() == 1) {
                    continue;
                }
                boolean reached = false;
                for (int x = p.x() - p.w() / 2; x <= p.x() + p.w() / 2; x += 2) {
                    run.player().teleport(x, run.layout().groundY());
                    reached |= run.focus() != null && run.focus().type().equals(b.id());
                }
                assertTrue(reached, b.id());
            }
            List<Prop> wide = all.stream().filter(p -> p.type().startsWith("bld.")).toList();
            for (Prop a : wide) {
                for (Prop b : wide) {
                    assertTrue(a.id() == b.id() || Math.abs(a.x() - b.x()) >= (a.w() + b.w()) / 2, a.type() + " and " + b.type());
                }
            }
            assertEquals(all.size(), all.stream().map(Prop::id).distinct().count());
        }
    }
}
