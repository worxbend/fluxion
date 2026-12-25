package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;

/** Collects the props of every system, finds the one the player stands at and carries out E. */
final class PropSystem {
    private final Expedition run;
    private boolean held;

    PropSystem(Expedition run) {
        this.run = run;
    }

    private List<Spot> spots() {
        List<Spot> all = new ArrayList<>();
        run.base().spots(all);
        run.phases().spots(all);
        run.gateSystem().spots(all);
        run.contract().spots(all);
        run.pois().spots(all);
        return all;
    }

    List<Prop> all() {
        List<Prop> props = new ArrayList<>();
        for (Spot s : spots()) {
            props.add(s.prop());
        }
        return props;
    }

    Prop focus() {
        Spot s = focused();
        return s == null ? null : s.prop();
    }

    /** The narrowest spot around the player wins, so a gate or a sign in front of a building can be reached. */
    private Spot focused() {
        Body b = run.player().body();
        Spot best = null;
        float least = 0;
        for (Spot s : spots()) {
            Prop p = s.prop();
            float dx = Math.abs(b.centerX() - p.x());
            if (s.reach() == 0 || p.prompt() == null || dx > s.reach()
                    || b.footY() < p.y() - Math.max(p.h(), 24) || b.y > p.y() + 4) {
                continue;
            }
            if (best == null || s.reach() < best.reach() || s.reach() == best.reach() && dx < least) {
                best = s;
                least = dx;
            }
        }
        return best;
    }

    void tick() {
        boolean now = run.input().is(PlayerInput.INTERACT);
        if (now && !held && !run.player().dead()) {
            Spot s = focused();
            if (s != null && s.use() != null) {
                s.use().run();
            }
        }
        held = now;
    }
}
