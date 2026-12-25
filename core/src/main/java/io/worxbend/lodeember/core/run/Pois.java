package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** Chests, shrines and glow caps. */
final class Pois {
    private static final int GLOWCAP_HEAL = 12;

    private static final class Poi {
        final int id;
        final Place place;
        final String resourceId;
        final int units;
        boolean spent;

        Poi(int id, Place place, String resourceId, int units) {
            this.id = id;
            this.place = place;
            this.resourceId = resourceId;
            this.units = units;
        }
    }

    private final Expedition run;
    private final List<Poi> all = new ArrayList<>();

    Pois(Expedition run) {
        this.run = run;
        Rng rng = run.rng("caches");
        int id = 1000;
        for (Place p : run.layout().places()) {
            switch (p.type()) {
                case CACHE -> {
                    List<BiomeDef.Vein> local = Biomes.BY_TIER.get(Math.clamp(p.tier(), 1, 4)).veins();
                    String ore = Resources.ofOre(local.get(rng.below(local.size())).mat()).id();
                    all.add(new Poi(id++, p, ore, rng.between(15, 30)));
                }
                case SHRINE, GLOWCAP -> all.add(new Poi(id++, p, null, 0));
                default -> { }
            }
        }
    }

    void tick() {
        if (run.player().dead() || run.player().health() >= run.player().maxHealth()) {
            return;
        }
        Body b = run.player().body();
        for (Poi p : all) {
            if (!p.spent && p.place.type() == Place.Type.GLOWCAP && Math.abs(b.centerX() - p.place.x()) < 10
                    && Math.abs(b.footY() - p.place.y()) < 14) {
                p.spent = true;
                run.player().heal(GLOWCAP_HEAL);
                run.events().cue("sfx.pickup", p.place.x(), p.place.y());
                run.events().cue("vfx.heal", p.place.x(), p.place.y() - 6);
            }
        }
    }

    void spots(List<Spot> out) {
        for (Poi p : all) {
            Place at = p.place;
            String state = p.spent ? "open" : "idle";
            switch (at.type()) {
                case CACHE -> out.add(new Spot(new Prop(p.id, "poi.cache", p.resourceId, at.x(), at.y(), 20, 14, state, 0,
                        p.spent ? null : "Open"), 14, () -> openCache(p)));
                case SHRINE -> out.add(new Spot(new Prop(p.id, "poi.shrine", null, at.x(), at.y(), 24, 32, state, 0,
                        p.spent ? null : "Touch the shrine"), 16, () -> pray(p)));
                default -> out.add(Spot.scenery(new Prop(p.id, "prop.glowcap", null, at.x(), at.y(), 12, 10, state, 0, null)));
            }
        }
    }

    private void openCache(Poi p) {
        p.spent = true;
        run.loot().drop(p.resourceId, p.units, p.place.x(), p.place.y() - 10);
        run.events().cue("sfx.ore_chip", p.place.x(), p.place.y());
    }

    private void pray(Poi p) {
        p.spent = true;
        run.events().cue("sfx.level_up", p.place.x(), p.place.y());
        run.levels().freeChoice();
    }

    /** Which are used up, for the hash. */
    int hiddenState() {
        int h = 1;
        for (Poi p : all) {
            h = h * 31 + (p.spent ? 1 : 0);
        }
        return h;
    }
}
