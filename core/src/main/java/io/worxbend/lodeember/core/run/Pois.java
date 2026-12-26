package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.Caches;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;

/** Chests, shrines and glow caps. */
final class Pois {
    private static final int GLOWCAP_HEAL = 20;
    private static final int REACH = 14;
    /** A guardian this near keeps a shrine shut. */
    private static final int WARD = 100;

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
        int id = 1000;
        for (Place p : run.layout().places()) {
            switch (p.type()) {
                case CACHE -> {
                    ContractTypes.Quota ore = Caches.ore(p.tier());
                    all.add(new Poi(id++, p, ore.resourceId(), ore.units()));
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
                        p.spent ? null : "Open"), REACH, () -> open(p, Caches.ORE)));
                case SHRINE -> out.add(new Spot(new Prop(p.id, "poi.shrine", null, at.x(), at.y(), 24, 32, state, 0,
                        p.spent ? null : warded(p) ? "The guardian wards it" : "Touch the shrine"), 16, () -> pray(p)));
                default -> out.add(Spot.scenery(new Prop(p.id, "prop.glowcap", null, at.x(), at.y(), 12, 10, state, 0, null)));
            }
        }
    }

    /** A choice made on the screen. Whoever asks for a cache out of reach, or an empty one, gets nothing. */
    void open(int id, int choice) {
        Body b = run.player().body();
        for (Poi p : all) {
            if (p.id == id && p.place.type() == Place.Type.CACHE && !p.spent && !run.player().dead() && !run.phase().ended()
                    && choice >= 0 && choice < Caches.CHOICES && Math.abs(b.centerX() - p.place.x()) <= REACH + 4
                    && Math.abs(b.footY() - p.place.y()) <= 24) {
                open(p, choice);
                return;
            }
        }
        run.notice("msg.not_ready");
    }

    private void open(Poi p, int choice) {
        p.spent = true;
        int x = p.place.x();
        int y = p.place.y() - 10;
        switch (choice) {
            case Caches.CARD -> run.levels().freeChoice();
            case Caches.REST -> {
                run.player().heal(run.player().maxHealth());
                run.loot().drop("res.glimmer", Caches.GLIMMER, x, y);
                run.events().cue("vfx.heal", x, y);
            }
            default -> run.loot().drop(p.resourceId, p.units, x, y);
        }
        run.commissionTracker().cache();
        run.director().noise(Caches.NOISE);
        run.events().cue("sfx.cache_open", x, y);
    }

    /** A lodeback near a shrine keeps it shut. No matter which one, and whether it was killed or led away. */
    private boolean warded(Poi p) {
        for (EnemyView e : run.enemies()) {
            if (e.type().equals("enm.lodeback") && e.health01() > 0) {
                float dx = e.body().centerX() - p.place.x();
                float dy = e.body().centerY() - (p.place.y() - 16);
                if (dx * dx + dy * dy <= WARD * WARD) {
                    return true;
                }
            }
        }
        return false;
    }

    private void pray(Poi p) {
        if (warded(p)) {
            run.notice("msg.guardian");
            return;
        }
        p.spent = true;
        run.events().cue("sfx.level_up", p.place.x(), p.place.y());
        run.commissionTracker().shrine();
        run.levels().freeChoice(UpgradeDef.Rarity.RARE);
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
