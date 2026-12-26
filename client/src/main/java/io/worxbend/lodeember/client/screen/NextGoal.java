package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The building that is nearest to its next level, and what it still wants: a reason to pick one contract over another. */
final class NextGoal {
    /** A Seal takes a whole contract, a unit of ore a moment. */
    private static final int SEAL_WORTH = 60;

    private NextGoal() {}

    /** One line, for example "Hearth 2: 1 more Seal, 9 coal", or null if everything is built. */
    static String text(Profile p) {
        String best = null;
        int least = Integer.MAX_VALUE;
        for (BuildingDef def : Buildings.ALL.all()) {
            int next = p.level(def.id()) + 1;
            boolean hearth = def.id().equals("bld.hearth");
            if (next > def.maxLevel() || !hearth && next > p.level("bld.hearth")) {
                continue;
            }
            List<String> wants = new ArrayList<>();
            int seals = hearth ? Math.max(0, Buildings.HEARTH_SEALS.get(next) - p.seals()) : 0;
            if (seals > 0) {
                wants.add(seals + (seals == 1 ? " more Seal" : " more Seals"));
            }
            int missing = seals * SEAL_WORTH;
            for (Map.Entry<String, Integer> e : def.cost(next).units().entrySet()) {
                int short_ = e.getValue() - p.banked(e.getKey());
                if (short_ > 0) {
                    missing += short_;
                    wants.add(short_ + " " + Resources.ALL.get(e.getKey()).name().toLowerCase(Locale.ROOT));
                }
            }
            if (missing < least) {
                least = missing;
                best = def.name() + " " + next + ": " + (wants.isEmpty() ? "ready to build" : String.join(", ", wants));
            }
        }
        return best;
    }
}
