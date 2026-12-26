package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Locale;
import java.util.function.Predicate;

/** Views of the generated world. Owned by the world workstream. */
final class WorldScenarios {
    /** Who is met in each layer, by tier: to see whether they stand out from the rock. */
    private static final String[][] NATIVES = {{}, {"enm.skitterling", "enm.borer"}, {"enm.skitterling", "enm.spitter"},
        {"enm.skitterling", "enm.rimeback"}, {"enm.skitterling", "enm.magmaw"}};

    private WorldScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("surface", "The base on a fresh world"));
        all.add(Scenario.named("mountain", "The slope west of the base").withSetup(run -> run.player().teleport(520, 200)));
        for (int tier = 1; tier <= 4; tier++) {
            all.add(at("tier" + tier, "At the first gate of layer " + tier, gate("gate.t" + tier + "_a"), 0, 0));
            all.add(at("tier" + tier + "_deep", "At the second gate of layer " + tier, gate("gate.t" + tier + "_b"), 0, 0));
            int t = tier;
            all.add(at("shrine" + tier, "At the shrine of layer " + tier, p -> p.type() == Place.Type.SHRINE && p.tier() == t, 0, 5));
        }
        for (Variant v : Variant.values()) {
            if (v != Variant.PLAIN) {
                Predicate<Place> first = gate("gate.t" + v.tier + "_a");
                all.add(Scenario.named("layer_" + v.name().toLowerCase(Locale.ROOT), "Enemies at the first gate of the " + v.title)
                        .withSpec(changed(v)).withSetup(run -> {
                            Place p = run.layout().places().stream().filter(first).findFirst().orElseThrow();
                            run.player().teleport(p.x(), p.y());
                            for (int i = 0; i < NATIVES[v.tier].length; i++) {
                                run.swarm().spawn(NATIVES[v.tier][i], p.x() + (i % 2 == 0 ? 26 : -26), p.y() - 2);
                            }
                        }));
            }
        }
        all.add(at("ember_lake", "Between a closed lake and the ember below it",
                p -> p.type() == Place.Type.WATER_POCKET && p.ref().equals("mat.water"), 0, 0));
        all.add(at("crucible_hall", "The hall of The Pour", p -> p.type() == Place.Type.CRUCIBLE, 60, 0)
                .withSpec(new RunSpec(1, "msn.crucible", 3, "res.gold", 1200, 1, false)));
        all.add(at("boiler", "A cold boiler and its water pocket", p -> p.type() == Place.Type.BOILER, 30, 0)
                .withSpec(new RunSpec(1, "msn.boilers", 1, "res.coal", 3, 1, false)));
        all.add(at("arena", "Under the dome of the Mother Furnace", p -> p.type() == Place.Type.BOSS_ARENA, -50, 0)
                .withSpec(new RunSpec(1, "msn.queen", 4, "res.heartstone", 1, 1, false)));
    }

    /** Scenarios start from seed 1, unless told otherwise: with that one it has to be changed. */
    private static RunSpec changed(Variant v) {
        return new RunSpec(1, "msn.haul", v.tier, v.tier < 3 ? "res.iron" : "res.gold", 60, 1, false);
    }

    private static Predicate<Place> gate(String id) {
        return p -> p.ref().equals(id);
    }

    /** Stands the player at a place, moved {@code dx} px aside and {@code up} px above the floor. */
    private static Scenario at(String name, String about, Predicate<Place> which, int dx, int up) {
        return Scenario.named(name, about).withSetup(run -> {
            Place p = run.layout().places().stream().filter(which).findFirst().orElseThrow();
            run.player().teleport(p.x() + dx, p.y() - up);
            if (p.type() == Place.Type.GATE && run.world().mat(p.x(), p.y()) != Mat.BEDROCK) {
                throw new IllegalStateException("No plinth under " + p.ref());
            }
        });
    }
}
