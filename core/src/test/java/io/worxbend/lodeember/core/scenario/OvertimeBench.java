package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Holds the siege and then rings the bell again and again, standing beside the Ascender and shooting the nearest, and
 * prints what each shift was like. The player is healed fully every tick, so the damage of late shifts is counted too.
 * Arguments: first seed, seeds, the first and last tier (1 and 4), shifts (4), and "mortal" for no
 * healing after the siege.
 */
final class OvertimeBench {
    private OvertimeBench() {}

    public static void main(String[] args) {
        long first = Long.parseLong(args[0]);
        int last = args.length > 3 ? Integer.parseInt(args[3]) : 4;
        int shifts = args.length > 4 ? Integer.parseInt(args[4]) : 4;
        boolean mortal = args.length > 5;
        for (int tier = args.length > 2 ? Integer.parseInt(args[2]) : 1; tier <= last; tier++) {
            for (long seed = first; seed < first + Integer.parseInt(args[1]); seed++) {
                play(tier, seed, shifts, mortal);
            }
        }
    }

    private static void play(int tier, long seed, int shifts, boolean mortal) {
        Scenario s = Scenarios.all().get("overtime").withSpec(new RunSpec(seed, "msn.haul", tier, "res.iron", 60, 1, false))
                .withProfile(Profile.fresh(1).withBuildings(Map.of("bld.hearth", 1 + tier, "bld.workshop", tier, "bld.medbay", tier, "bld.ramparts", tier)));
        try (Expedition run = s.start(seed)) {
            for (int shift = 0; shift <= shifts; shift++) {
                float[] hurt = {0};
                int[] killed = {0};
                Map<String, Float> causes = new TreeMap<>();
                int most = 0;
                Set<Integer> met = new HashSet<>();
                List<Float> cost = new ArrayList<>();
                do {
                    long start = System.nanoTime();
                    run.tick(s.script().input(run.tick(), run));
                    cost.add((System.nanoTime() - start) / 1e6f);
                    if (!mortal || shift == 0) {
                        run.player().heal(1000);
                    }
                    run.drain(e -> {
                        if (e instanceof GameEvent.PlayerHurt h) {
                            hurt[0] += h.amount();
                            causes.merge(h.by() == null ? h.kind().name() : h.by(), h.amount(), Float::sum);
                        }
                        killed[0] += e instanceof GameEvent.EnemyKilled ? 1 : 0;
                    });
                    run.enemies().stream().map(EnemyView::id).forEach(met::add);
                    most = Math.max(most, run.enemies().size());
                } while (!run.phase().ended() && (run.siegeLeft() > 0 || run.tick() < 100));
                Collections.sort(cost);
                System.out.printf(Locale.ROOT, "tier %d seed %d %s: hurt %.0f, met %d, killed %d, at most %d at once, level %d, tick median %.1f ms, p99 %.1f ms%s%n", tier, seed,
                        shift == 0 ? "siege " : "shift " + shift, hurt[0], met.size(), killed[0], most, run.level(),
                        cost.get(cost.size() / 2), cost.get(cost.size() * 99 / 100),
                        (run.phase().ended() ? ", " + run.phase() : "") + " " + causes);
                if (run.phase().ended()) {
                    return;
                }
                for (int i = 0; i < 3600 && run.siegeLeft() == 0 && !run.phase().ended() && shift < shifts; i++) {
                    run.tick(s.script().input(run.tick(), run));
                    if (!mortal) {
                        run.player().heal(1000);
                    }
                }
                if (run.siegeLeft() == 0 && !run.phase().ended() && shift < shifts) {
                    System.out.println("  the bell was not reached: x " + (run.player().body().centerX() - run.layout().baseX()) + ", paused "
                            + run.paused() + ", in the way " + run.structures() + ", focus " + run.focus());
                    return;
                }
            }
        }
    }
}
