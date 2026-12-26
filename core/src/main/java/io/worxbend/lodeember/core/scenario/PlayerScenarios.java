package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.run.StatSheet;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Map;
import java.util.function.Consumer;

/** Movement, weapons, tools and structures. Owned by the player workstream. */
final class PlayerScenarios {
    private static final int FLOOR = 320;
    /** Outside the base, so that enemies come close. */
    private static final int HOME = 150;
    private static final Map<String, Integer> BUILT = Map.of("bld.hearth", 5, "bld.vault", 5, "bld.drafting", 5,
            "bld.ramparts", 4);

    private PlayerScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("descend", "Walk to the shaft, drop in and drill sideways").withScript((_, run) -> {
            Body b = run.player().body();
            boolean below = b.y > run.layout().groundY() + 90;
            int buttons = below ? PlayerInput.DRILL | PlayerInput.RIGHT
                    : b.centerX() < run.layout().shaftX() ? PlayerInput.RIGHT : 0;
            return new PlayerInput(buttons, b.centerX() + 40, b.centerY());
        }));
        all.add(Scenario.named("jetpack", "Hop and fly in an empty hall").withWorld(new Arena()).withScript((t, run) -> {
            Body b = run.player().body();
            int buttons = PlayerInput.RIGHT | (t % 90 > 10 ? PlayerInput.JUMP : 0);
            return new PlayerInput(buttons, b.centerX() + 60, b.centerY() - 20);
        }));
        weapons(all);
        overclocks(all);
        tools(all);
        structures(all);
    }

    /** A named scene in the arena with the player at {@link #HOME}, shooting range to the right. */
    private static Scenario scene(String name, String about, Consumer<RunContext> setup, Scenario.Script script) {
        return Scenario.named(name, about).withWorld(new Arena()).withProfile(Profile.fresh(1).withBuildings(BUILT))
                // Ore that no scene hands out, so that none of them completes the contract.
                .withSpec(new RunSpec(1, "msn.haul", 4, "res.ember", 50, 1, false)).withSetup(run -> {
                    run.events().on(GameEvent.LevelUp.class, _ -> ((Run) run).command(new Command.PickCard(0)));
                    run.player().teleport(HOME, FLOOR);
                    setup.accept(run);
                }).withScript(script);
    }

    private static PlayerInput at(RunView run, int buttons, float dx, float dy) {
        Body b = run.player().body();
        return new PlayerInput(buttons, b.centerX() + dx, b.centerY() + dy);
    }

    private static void fill(RunContext run, int x0, int y0, int x1, int y1, int mat) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                run.world().put(x, y, mat);
            }
        }
    }

    private static void crowd(RunContext run, String type, int x, int step, int n) {
        for (int i = 0; i < n; i++) {
            run.swarm().spawn(type, x + i * step, FLOOR);
        }
    }

    /** The weapons again, with the card that changes them and something to try it on. */
    private static void overclocks(Registry<Scenario> all) {
        all.add(scene("live_rivets", "Rivets in the floor shock whoever walks over them", run -> {
            armed(run, "wpn.rivet_gun", "up.oc_rivet");
            crowd(run, "enm.skitterling", 230, 9, 7);
            crowd(run, "enm.rimeback", 215, 20, 1);
        }, (t, run) -> at(run, t < 110 ? PlayerInput.FIRE : 0, 14 + t % 6 * 7, 9)));
        all.add(scene("cluster_shell", "Three small craters instead of one", run -> {
            armed(run, "wpn.mortar", "up.oc_mortar");
            fill(run, 240, 270, 380, FLOOR, Mat.STONE);
        }, (t, run) -> at(run, PlayerInput.FIRE, 120, -46)));
        all.add(scene("shatter", "Frozen bodies burst and freeze their neighbours", run -> {
            armed(run, "wpn.cryo_lance", "up.oc_cryo");
            crowd(run, "enm.skitterling", 190, 9, 11);
            crowd(run, "enm.borer", 200, 30, 2);
        }, (t, run) -> at(run, PlayerInput.FIRE, 70, 4 - t % 30 / 4f)));
        all.add(scene("slow_burn", "Burning bodies leave burning oil", run -> {
            armed(run, "wpn.flamer", "up.oc_flamer");
            crowd(run, "enm.skitterling", 190, 9, 11);
        }, (t, run) -> at(run, t < 90 ? PlayerInput.FIRE : 0, 70, 4 - t % 30 / 4f)));
    }

    private static void armed(RunContext run, String weapon, String card) {
        run.player().equip(0, weapon);
        ((StatSheet) run.stats()).addRank(card);
    }

    private static void weapons(Registry<Scenario> all) {
        all.add(scene("rivet_gun", "Rivets into a loam wall and a row of enemies", run -> {
            fill(run, 290, 200, 360, FLOOR, Mat.LOAM);
            crowd(run, "enm.skitterling", 230, 14, 4);
        }, (t, run) -> at(run, PlayerInput.FIRE, 100, -30 + (t / 2 % 50))));
        all.add(scene("scattergun", "The scattergun empties a sand pit and a pool", run -> {
            run.player().equip(0, "wpn.scattergun");
            fill(run, 164, 304, 210, FLOOR, Mat.SAND);
            fill(run, 210, 290, 216, FLOOR, Mat.STONE);
            fill(run, 90, 296, 94, FLOOR, Mat.STONE);
            fill(run, 94, 306, 138, FLOOR, Mat.WATER);
        }, (t, run) -> at(run, t % 80 < 4 ? PlayerInput.FIRE : 0, t % 160 < 80 ? 40 : -40, 8)));
        all.add(scene("mortar", "Mortar shells walk along a hill with ore in it", run -> {
            run.player().equip(0, "wpn.mortar");
            fill(run, 240, 270, 380, FLOOR, Mat.STONE);
            fill(run, 300, 280, 330, 300, Mat.IRON);
        }, (t, run) -> at(run, PlayerInput.FIRE, 110 + t / 60 * 14 % 90, -46)));
        all.add(scene("flamer", "Burning oil over ice, gold and enemies", run -> {
            run.player().equip(0, "wpn.flamer");
            fill(run, 210, 280, 230, FLOOR, Mat.ICE);
            fill(run, 230, 270, 260, FLOOR, Mat.GOLD);
            crowd(run, "enm.skitterling", 280, 14, 4);
        }, (t, run) -> at(run, PlayerInput.FIRE, 70, 6 - t % 40 / 2f)));
        all.add(scene("cryo_lance", "Freezes a way over water and lava, then walks it", run -> {
            run.player().equip(0, "wpn.cryo_lance");
            fill(run, 172, FLOOR, 250, 350, Mat.WATER);
            fill(run, 270, FLOOR, 350, 350, Mat.LAVA);
        }, (t, run) -> {
            Body b = run.player().body();
            int walk = t > 100 ? PlayerInput.RIGHT : 0;
            float ahead = t <= 100 ? 24 + t * 0.7f : 40 + t % 30;
            return new PlayerInput(PlayerInput.FIRE | walk, b.centerX() + ahead, FLOOR + 1);
        }));
        all.add(scene("arc_coil", "Lightning through a pool, an iron vein and a crowd", run -> {
            run.player().equip(0, "wpn.arc_coil");
            fill(run, 180, FLOOR, 330, 326, Mat.IRON);
            fill(run, 200, 302, 226, FLOOR, Mat.SAND);
            crowd(run, "enm.rimeback", 260, 34, 4);
        }, (t, run) -> at(run, PlayerInput.FIRE, 40, t % 80 < 40 ? 12 : 0)));
        all.add(scene("icicles", "Shots and a blast bring down icicles", run -> {
            fill(run, 60, 220, 460, 230, Mat.ICE);
            for (int x = 100; x < 440; x += 37) {
                fill(run, x - 2, 230, x + 3, 242, Mat.ICE);
                fill(run, x - 1, 242, x + 2, 250, Mat.ICE);
                fill(run, x, 250, x + 1, 256, Mat.ICE);
            }
            run.player().equip(1, "wpn.mortar");
            crowd(run, "enm.rimeback", 250, 37, 3);
        }, (t, run) -> {
            // Rivets first, then one shell from the mortar shakes down the ones nearer by.
            if (t == 100) {
                ((Run) run).command(new Command.SelectWeapon(1));
            }
            return t < 100 ? at(run, PlayerInput.FIRE, 120 + t * 0.6f, -76) : at(run, t == 110 ? PlayerInput.FIRE : 0, 45, -82);
        }));
    }

    private static void tools(Registry<Scenario> all) {
        all.add(scene("drill_ores", "The drill through loam, stone and every ore", run -> {
            fill(run, 164, 260, 260, FLOOR, Mat.LOAM);
            fill(run, 260, 260, 330, FLOOR, Mat.STONE);
            fill(run, 190, 300, 206, 312, Mat.IRON);
            fill(run, 222, 304, 238, FLOOR, Mat.RIMEGLASS);
            fill(run, 270, 300, 290, FLOOR, Mat.EMBER_QUENCHED);
            fill(run, 306, 296, 330, FLOOR, Mat.BLASTSPAR);
        }, (_, run) -> at(run, PlayerInput.DRILL | PlayerInput.RIGHT, 60, 0)));
        all.add(scene("satchel", "Throws two charges at a wall and blows them", run -> {
            run.player().equip(2, "tool.satchel");
            fill(run, 260, 200, 360, FLOOR, Mat.STONE);
            fill(run, 285, 260, 310, 290, Mat.GOLD);
        }, (t, run) -> at(run, t == 10 || t == 20 || t == 90 ? PlayerInput.UTILITY : t < 90 && t > 25 ? PlayerInput.LEFT : 0, 100,
                t < 15 ? -50 : -20)));
        all.add(scene("siphon", "Sucks water from a pool and sprays it on a lava pit", run -> {
            run.player().equip(2, "tool.siphon");
            fill(run, 172, FLOOR, 220, 345, Mat.WATER);
            fill(run, 70, FLOOR, 118, 335, Mat.LAVA);
        }, (t, run) -> {
            boolean suck = t % 180 < 80;
            return at(run, t % 180 == 80 ? 0 : PlayerInput.UTILITY, suck ? 34 : -50, suck ? 9 : -14);
        }));
    }

    private static void structures(Registry<Scenario> all) {
        all.add(scene("machines", "One of each structure at work", run -> {
            run.loot().stow("res.iron", 130);
            run.loot().stow("res.coal", 40);
            run.loot().stow("res.gold", 20);
            run.loot().stow("res.rimeglass", 20);
            fill(run, 100, 324, 160, 345, Mat.IRON);
            fill(run, 230, 296, 260, FLOOR, Mat.LAVA);
            fill(run, 260, 290, 264, FLOOR, Mat.STONE);
            run.builder().build("str.bore_rig", 110, 304, 0);
            run.builder().build("str.turret", 170, 308, 0);
            run.builder().build("str.relay_gate", 186, 296, 0);
            run.player().teleport(200, FLOOR);
            run.builder().build("str.bulwark", 221, 296, 0);
            run.player().teleport(300, FLOOR);
            run.builder().build("str.smelter", 330, 308, 0);
            run.builder().build("str.platform", 280, 280, 0);
            run.builder().build("str.platform", 304, 280, 0);
            run.player().teleport(210, FLOOR);
            crowd(run, "enm.skitterling", 60, 12, 3);
        }, (_, run) -> at(run, 0, 40, -10)));
        all.add(scene("ramparts", "Level 4 ramparts rise as the siege begins", run -> {
            run.player().teleport(run.layout().baseX(), FLOOR);
            run.events().emit(new GameEvent.PhaseChanged(RunPhase.SURGE, RunPhase.SIEGE));
            crowd(run, "enm.skitterling", 760, 14, 6);
        }, (_, run) -> at(run, 0, 60, 0)));
    }
}
