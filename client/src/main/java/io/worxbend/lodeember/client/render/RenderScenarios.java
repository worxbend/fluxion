package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.util.Registry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Scenes made to judge the picture. Owned by the rendering workstream. */
public final class RenderScenarios {
    /** Ground of the plain {@link Arena} and its centre. */
    private static final int FLOOR = 320;
    private static final int MIDDLE = 512;

    private RenderScenarios() {}

    public static void register(Registry<Scenario> all) {
        materials(all);
        for (int tier = 0; tier <= 4; tier++) {
            cavern(all, tier);
        }
        for (int level = 0; level <= 5; level++) {
            base(all, level);
        }
        structures(all);
        objects(all);
        gallery(all);
        for (int tier = 1; tier <= 4; tier++) {
            foes(all, tier);
        }
        swarm(all);
        boss(all);
        fireworks(all);
        tide(all);
    }

    private static Prop prop(int id, String type, int x, int y, String state, float value) {
        return new Prop(id, type, null, x, y, 24, 24, state, value, null);
    }

    private static void materials(Registry<Scenario> all) {
        all.add(Scenario.named("materials", "A swatch of every material that stays put").withWorld(new Arena()).withSetup(run -> {
            int at = 0;
            for (int m = 1; m < Materials.count(); m++) {
                int x0 = 312 + at % 12 * 34;
                int y0 = 172 + at / 12 * 44;
                at++;
                for (int y = 0; y < 30; y++) {
                    for (int x = 0; x < 28; x++) {
                        boolean box = x < 2 || x > 25 || y > 27 || y < 2;
                        run.world().put(x0 + x, y0 + y, box ? Mat.BUILT_METAL : m);
                    }
                }
            }
        }));
    }

    /** A player hung up in the air at a point, aiming somewhere. */
    private static Staged hover(RunContext run, Staged s, float x, float y, float aimX, float aimY) {
        Body b = new Body(run.player().body().w, run.player().body().h);
        b.x = x - b.w / 2f;
        b.y = y - b.h / 2f;
        return s.player("body", () -> b).player("aimX", () -> aimX).player("aimY", () -> aimY)
                .player("facingLeft", () -> aimX < x).player("anim", () -> "fly").player("animTick", () -> (int) run.tick());
    }

    private static void cavern(Registry<Scenario> all, int tier) {
        String[] names = {"cavern", "cavern_rootloam", "cavern_tar", "cavern_rime", "cavern_ember"};
        String[] about = {"The scene of the design picture", "The same cave in Rootloam", "The same cave in the Tar Hollows",
            "The same cave in the Rimevault", "The same cave in the Emberdeep"};
        Cavern cave = new Cavern(tier);
        all.add(Scenario.named(names[tier], about[tier]).withWorld(cave).withSetup(run -> {
            int x = Cavern.X;
            int y = cave.y();
            // The camera leads towards the aim, so the player hangs a little left of the middle.
            Staged s = hover(run, Staged.begin(run), x + 215, y + 122, x + 340, y + 138);
            s.with("gates", () -> List.of(new GateView("gate.a", x + 66, y + 168, true, true, 1, false)));
            s.enemy("enm.gasbag", "drift", 0, x + 310, y + 100, true, 0, -1, 0).enemy("enm.gasbag", "drift", 0, x + 360, y + 112, true, 0, -1, 0);
            s.enemy("enm.spitter", "drift", 0, x + 340, y + 148, true, 0, -1, 0);
            int[] walkers = {260, 274, 290, 306, 322};
            for (int i = 0; i < walkers.length; i++) {
                s.enemy(i == 2 ? "enm.cindertick" : "enm.skitterling", "run", 0, x + walkers[i], floor(run, x + walkers[i], y + 130), true, 0, -1, 0);
            }
            s.enemy("enm.lodeback", "walk", 1, x + 420, floor(run, x + 420, y + 120), true, 0, -1, 0);
            s.with("props", () -> List.of(prop(1, "prop.glowcap", x + 33, floor(run, x + 33, y + 140), "", 0),
                    prop(2, "prop.glowcap.small", x + 122, floor(run, x + 122, y + 140), "", 0),
                    prop(3, "prop.glowcap", x + 100, floor(run, x + 100, y + 140), "", 0)));
            for (long t = 6; t < 600; t += 9) {
                s.at(t, new GameEvent.Cue("sfx.rivet_shot", x + 215, y + 122, 1));
                s.at(t + 3, new GameEvent.EnemyHurt(1002, 9, x + 334, y + 138)).at(t + 3, new GameEvent.Cue("vfx.spark", x + 334, y + 138, 1));
            }
            if (tier == 0) {
                s.each(t -> {
                    trickle(run, x + 294, roof(run, x + 294, y + 100), t % 3 == 0 ? Mat.SAND : 0);
                });
            }
        }));
    }

    private static void trickle(RunContext run, int x, int y, int mat) {
        if (mat != 0 && run.world().mat(x, y) == Mat.AIR) {
            run.world().put(x, y, mat);
        }
    }

    /** The uppermost open px above a point. */
    private static int roof(RunContext run, int x, int y) {
        int at = y;
        while (at > y - 90 && !WorldPainter.solid(run.world().mat(x, at - 1))) {
            at--;
        }
        return at;
    }

    private static int floor(RunContext run, int x, int y) {
        int at = y;
        while (at < y + 200 && !WorldPainter.solid(run.world().mat(x, at))) {
            at++;
        }
        return at;
    }

    private static void base(Registry<Scenario> all, int level) {
        Map<String, Integer> levels = new HashMap<>();
        Buildings.ALL.all().forEach(b -> levels.put(b.id(), Math.max(level, b.startLevel())));
        all.add(Scenario.named("base_level" + level, "The base with every building at level " + level + ", as a picture")
                .withProfile(Profile.fresh(1).withBuildings(levels)).withSetup(run -> {
                    int x = run.layout().baseX();
                    int y = run.layout().groundY();
                    // The places the base itself uses, art-audio.md 5.3.
                    List<Prop> props = List.of(prop(1, "bld.ramparts", x - 203, y, "", 0), prop(2, "bld.medbay", x - 177, y, "", 0),
                            prop(3, "bld.gatehouse", x - 129, y, "", 0), prop(4, "bld.workshop", x - 77, y, "", 0),
                            prop(5, "bld.hearth", x - 23, y, "", 0), prop(6, "bld.vault", x + 31, y, "", 0),
                            prop(7, "bld.forge", x + 79, y, "", 0), prop(8, "bld.drafting", x + 122, y, "", 0),
                            prop(9, "bld.ascender", x + 168, y, "", 0), prop(10, "prop.ascender", x + 168, y, "idle", 0),
                            prop(11, "bld.ramparts", x + 203, y, "", 0), prop(12, "prop.vault_pad", x + 31, y, "", 0),
                            prop(13, "prop.board", x - 53, y, "", 0));
                    int side = 6;
                    run.player().teleport(x + side, y);
                    Staged.begin(run).with("props", () -> props)
                            .with("gates", () -> List.of(new GateView("gate.base", x - 129, y, true, true, 1, false)));
                }).withScript((_, run) -> new PlayerInput(0, run.player().body().centerX() + 1, run.player().body().centerY() - 150)));
    }

    private static void structures(Registry<Scenario> all) {
        all.add(Scenario.named("structures", "Everything the fabricator makes, and gates in every state").withWorld(new Arena())
                .withSetup(run -> {
                    int y = FLOOR;
                    List<StructureView> list = new ArrayList<>();
                    String[] states = {"", "idle", "broken"};
                    list.add(new StructureView(1, "str.platform", 300, y - 60, 0, 1, "", 0, 0));
                    list.add(new StructureView(2, "str.platform", 324, y - 60, 0, 1, "", 0, 0));
                    for (int k = 0; k < 3; k++) {
                        list.add(new StructureView(10 + k, "str.bulwark", 300 + k * 14, y - 24, 0, 1 - k * 0.34f, "", 0, 0));
                        list.add(new StructureView(20 + k, "str.bulwark", 350 + k * 30, y - 68, 1, 1 - k * 0.34f, "", 0, 0));
                        list.add(new StructureView(30 + k, "str.turret", 352 + k * 24, y - 12, 0, 1, "", -0.4f - k * 1.1f, 0));
                        list.add(new StructureView(40 + k, "str.smelter", 432 + k * 24, y - 12, 0, 1, states[k], 0, 0));
                    }
                    list.add(new StructureView(50, "str.bore_rig", 560, y - 16, 0, 1, "work", 0, 0));
                    list.add(new StructureView(51, "str.bore_rig", 584, y - 16, 0, 1, "", 0, 0));
                    list.add(new StructureView(52, "str.relay_gate", 610, y - 24, 0, 1, "", 0, 0));
                    list.add(new StructureView(53, "str.rampart_turret", 646, y - 12, 0, 1, "", 0.3f, 0));
                    list.add(new StructureView(54, "str.rampart_wall", 670, y - 40, 0, 1, "", 0, 0));
                    List<GateView> gates = List.of(new GateView("a", 330, y - 100, true, false, 0, false),
                            new GateView("b", 420, y - 100, true, false, 0.7f, false), new GateView("c", 510, y - 100, true, true, 1, false),
                            new GateView("d", 600, y - 100, true, true, 1, true));
                    for (int x = 290; x < 700; x++) {
                        run.world().put(x, y - 100, Mat.BUILT_METAL);
                    }
                    Staged.begin(run).with("structures", () -> list).with("gates", () -> gates);
                }).withScript((_, run) -> new PlayerInput(0, run.player().body().centerX(), run.player().body().centerY() - 240)));
    }

    private static void objects(Registry<Scenario> all) {
        all.add(Scenario.named("objects", "Boilers, shrines, caches, crates and loot").withWorld(new Arena()).withSetup(run -> {
            int y = FLOOR;
            List<Prop> props = List.of(prop(1, "prop.boiler", 320, y, "idle", 0), prop(2, "prop.boiler", 372, y, "work", 0.6f),
                    prop(3, "prop.boiler", 424, y, "broken", 0.3f), prop(4, "poi.shrine", 470, y, "", 0), prop(5, "poi.shrine", 540, y, "open", 0),
                    prop(6, "poi.cache", 575, y, "", 0), prop(7, "poi.cache", 600, y, "open", 0), prop(8, "prop.mission_crate", 625, y, "", 0),
                    prop(9, "prop.glowcap", 645, y, "", 0), prop(10, "prop.glowcap.small", 660, y, "", 0), prop(11, "prop.crucible", 690, y, "", 0.5f));
            String[] ids = {"res.iron", "res.coal", "res.gold", "res.blastspar", "res.rimeglass", "res.ember", "res.heartstone", "res.glimmer"};
            List<Nugget> loot = new ArrayList<>();
            for (int k = 0; k < 40; k++) {
                loot.add(new Nugget(ids[k % 8], 1, 400 + k % 8 * 28 + k / 8 * 3, y - 90 + k / 8 * 9));
            }
            Staged.begin(run).with("props", () -> props).with("nuggets", () -> loot).with("gates", List::of);
        }).withScript((_, run) -> new PlayerInput(0, run.player().body().centerX(), run.player().body().centerY() - 200)));
    }

    private static void gallery(Registry<Scenario> all) {
        all.add(Scenario.named("enemies", "Every enemy, look and affliction").withWorld(new Arena()).withSetup(run -> {
            Staged s = Staged.begin(run).with("gates", List::of);
            String[] small = {"enm.skitterling", "enm.cindertick", "enm.spitter", "enm.gasbag", "enm.borer", "enm.magmaw"};
            String[] anims = {"run", "attack", "hurt", "die"};
            for (int i = 0; i < small.length; i++) {
                for (int k = 0; k < anims.length; k++) {
                    s.enemy(small[i], anims[k], 0, 300 + i * 48, FLOOR - 130 + k * 34, k % 2 == 1, 0, -1, 0);
                }
            }
            for (int v = 0; v < 3; v++) {
                s.enemy("enm.lodeback", "walk", v, 600, FLOOR - 120 + v * 40, v == 1, 0, -1, 0);
                s.enemy("enm.rimeback", v == 2 ? "attack" : "walk", v % 2, 650, FLOOR - 110 + v * 44, false, 0, -1, 0);
            }
            s.enemy("enm.magmaw", "run", 1, 690, FLOOR, true, 0, -1, 0);
            // On walls and ceiling, then every status in a row.
            for (int y = FLOOR - 170; y < FLOOR - 150; y++) {
                for (int x = 300; x < 560; x++) {
                    run.world().put(x, y, Mat.STONE);
                }
            }
            s.enemy("enm.skitterling", "run", 0, 320, FLOOR - 142, false, 0, 1, 0);
            s.enemy("enm.borer", "run", 0, 360, FLOOR - 142, false, 0, 1, 0);
            s.enemy("enm.skitterling", "run", 0, 560, FLOOR - 160, false, 1, 0, 0);
            int[] status = {Status.BURNING, Status.OILED, Status.WET, Status.CHILLED, Status.CORRODED, Status.FROZEN};
            for (int k = 0; k < status.length; k++) {
                s.enemy("enm.borer", "run", 0, 310 + k * 34, FLOOR - 170, false, 0, -1, status[k]);
            }
        }));
    }

    /** Every creature before the solid rock of a layer, from the edge of the lamp's light into the dark: for measuring contrast. */
    private static void foes(Registry<Scenario> all, int tier) {
        int[] rock = {Mat.LOAM, Mat.SANDSTONE, Mat.ICE, Mat.BASALT};
        all.add(Scenario.named("foes_tier" + tier, "Every creature against the rock of layer " + tier).withWorld(new Cavern(tier)).withSetup(run -> {
            int x = Cavern.X;
            int y = new Cavern(tier).y();
            for (int cy = y + 60; cy < y + 200; cy++) {
                for (int cx = x + 235; cx < x + 440; cx++) {
                    run.world().put(cx, cy, rock[tier - 1]);
                }
            }
            Staged s = hover(run, Staged.begin(run), x + 215, y + 122, x + 340, y + 128);
            String[] kinds = {"enm.skitterling", "enm.cindertick", "enm.borer", "enm.spitter", "enm.gasbag", "enm.magmaw", "enm.lodeback", "enm.rimeback"};
            for (int i = 0; i < 16; i++) {
                String kind = kinds[i % 8];
                boolean flies = kind.equals("enm.gasbag") || kind.equals("enm.spitter");
                s.enemy(kind, flies ? "drift" : i % 8 > 5 ? "walk" : "run", 0, x + 255 + i / 4 * 46, y + 92 + i % 4 * 30, true, 0, -1, 0);
            }
        }));
    }

    private static void swarm(Registry<Scenario> all) {
        all.add(Scenario.named("art_swarm", "A hundred enemies, explosions, fire and frost at once").withWorld(new Cavern(0)).withSetup(run -> {
            int x = Cavern.X;
            int y = new Cavern(0).y();
            Staged s = hover(run, Staged.begin(run), x + 200, y + 130, x + 330, y + 150);
            String[] kinds = {"enm.skitterling", "enm.cindertick", "enm.borer", "enm.skitterling", "enm.gasbag", "enm.spitter"};
            for (int i = 0; i < 100; i++) {
                String kind = kinds[i % kinds.length];
                boolean flies = kind.equals("enm.gasbag") || kind.equals("enm.spitter");
                int ex = x + 20 + i * 47 % 430;
                int ey = flies ? y + 70 + i * 31 % 90 : floor(run, ex, y + 110);
                s.enemy(kind, flies ? "drift" : "run", 0, ex, ey, ex > x + 200, 0, -1, i % 11 == 0 ? Status.BURNING : i % 13 == 0 ? Status.FROZEN : 0);
            }
            for (long t = 10; t < 600; t += 7) {
                int k = (int) (t / 7);
                int ex = x + 60 + k * 83 % 380;
                s.at(t, new GameEvent.EnemyHurt(1000 + k % 100, 12 + k % 9, ex, y + 140 + k % 20));
                s.at(t, new GameEvent.EnemyKilled("enm.skitterling", 1, ex + 12, y + 146));
                s.at(t, new GameEvent.Cue("sfx.scatter_shot", x + 200, y + 130, 1));
                s.at(t, new GameEvent.Beam("vfx.arc", x + 210, y + 130, ex, y + 140));
                if (k % 4 == 0) {
                    s.at(t, new GameEvent.Exploded(x + 100 + k * 61 % 300, y + 130 + k % 30, 22));
                }
            }
        }));
    }

    private static void boss(Registry<Scenario> all) {
        String[] names = {"art_boss", "art_boss_quenched", "art_boss_venting"};
        String[] anims = {"cone", "stomp", "inhale"};
        for (int look = 0; look < 3; look++) {
            int v = look;
            all.add(Scenario.named(names[look], "The Mother Furnace, look " + look).withWorld(new Cavern(4)).withSetup(run -> {
                int x = Cavern.X;
                int y = new Cavern(4).y();
                for (int cy = y + 60; cy < y + 170; cy++) {
                    for (int cx = x + 130; cx < x + 400; cx++) {
                        run.world().put(cx, cy, Mat.AIR);
                    }
                }
                for (int cx = x + 100; cx < x + 420; cx++) {
                    for (int cy = y + 170; cy < y + 200; cy++) {
                        run.world().put(cx, cy, Mat.BASALT);
                    }
                }
                Staged s = hover(run, Staged.begin(run), x + 200, y + 120, x + 300, y + 130);
                s.enemy("boss.mother_furnace", anims[v], v, x + 320, y + 170, true, 0, -1, 0);
                if (v == 0) {
                    for (long t = 1; t < 600; t++) {
                        s.at(t, new GameEvent.Beam("vfx.flame_cone", x + 282, y + 146, x + 200, y + 150));
                    }
                }
            }));
        }
    }

    private static void fireworks(Registry<Scenario> all) {
        all.add(Scenario.named("effects", "Explosions, beams, shots and numbers side by side").withWorld(new Cavern(3)).withSetup(run -> {
            int x = Cavern.X;
            int y = new Cavern(3).y();
            Staged s = hover(run, Staged.begin(run), x + 215, y + 122, x + 340, y + 138);
            for (long t = 5; t < 600; t++) {
                if (t % 20 == 0) {
                    s.at(t, new GameEvent.Exploded(x + 330, y + 120, 24));
                    s.at(t, new GameEvent.LevelUp(2));
                    s.at(t, new GameEvent.PickedUp("res.gold", 5, x + 180, y + 110));
                }
                if (t % 5 == 0) {
                    s.at(t, new GameEvent.Beam("vfx.arc", x + 225, y + 122, x + 300, y + 90));
                    s.at(t, new GameEvent.EnemyHurt((int) t, t % 90, x + 300, y + 90));
                }
                s.at(t, new GameEvent.Beam("vfx.cryo", x + 225, y + 124, x + 290, y + 160));
                s.at(t, new GameEvent.Beam("vfx.flame", x + 205, y + 124, x + 140, y + 150));
                s.at(t, new GameEvent.Dug(Mat.ICE, 12, x + 90, y + 120));
            }
            String[] shots = {"shot.rivet", "shot.pellet", "shot.turret", "shot.mortar", "shot.satchel", "shot.acid", "shot.slag", "shot.icicle",
                "shot.shell", "shot.unknown"};
            s.each(t -> {
                if (t % 12 == 0) {
                    for (int k = 0; k < shots.length; k++) {
                        run.projectiles().fire(new Projectiles.Spec(shots[k], 0, 1, 30, 0, Damage.Kind.BULLET, 0,
                                0, false, 0, 0, 0, 0, 0), Team.FRIENDLY, 0, x + 180, y + 72 + k * 6, 160, k * 4);
                    }
                }
            });
        }));
    }

    private static void tide(Registry<Scenario> all) {
        all.add(Scenario.named("art_tide", "The ichor below, late in a siege, at low health").withWorld(new Cavern(1)).withSetup(run -> {
            int x = Cavern.X;
            int y = new Cavern(1).y();
            for (int cy = y + 215; cy < y + 300; cy++) {
                for (int cx = x - 40; cx < x + 520; cx++) {
                    run.world().put(cx, cy, Mat.ICHOR);
                }
            }
            hover(run, Staged.begin(run), x + 215, y + 122, x + 340, y + 138).with("tideY", () -> y + 215).with("phase", () -> RunPhase.SIEGE)
                    .player("health", () -> 18f);
        }));
    }
}
