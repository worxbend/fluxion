package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Holds the siege and then rings the bell four times, standing beside the Ascender and shooting the nearest, and prints
 * what each shift was like. The player is healed fully every tick, so the damage of late shifts is counted too. Arguments:
 * first seed, seeds, and the tier to begin with.
 */
final class OvertimeBench {
    private static final int SHIFTS = 4;

    private OvertimeBench() {}

    public static void main(String[] args) {
        long first = Long.parseLong(args[0]);
        for (int tier = args.length > 2 ? Integer.parseInt(args[2]) : 1; tier <= 4; tier++) {
            for (long seed = first; seed < first + Integer.parseInt(args[1]); seed++) {
                play(tier, seed);
            }
        }
    }

    private static void play(int tier, long seed) {
        Scenario s = Scenarios.all().get("overtime").withSpec(new RunSpec(seed, "msn.haul", tier, "res.iron", 60, 1, false))
                .withProfile(Profile.fresh(1).withBuildings(Map.of("bld.hearth", 1 + tier, "bld.workshop", tier, "bld.medbay", tier, "bld.ramparts", tier)));
        try (Expedition run = s.start(seed)) {
            for (int shift = 0; shift <= SHIFTS; shift++) {
                float[] hurt = {0};
                int[] killed = {0};
                int most = 0;
                Set<Integer> met = new HashSet<>();
                do {
                    run.tick(s.script().input(run.tick(), run));
                    run.player().heal(1000);
                    run.drain(e -> {
                        hurt[0] += e instanceof GameEvent.PlayerHurt h ? h.amount() : 0;
                        killed[0] += e instanceof GameEvent.EnemyKilled ? 1 : 0;
                    });
                    run.enemies().stream().map(EnemyView::id).forEach(met::add);
                    most = Math.max(most, run.enemies().size());
                } while (!run.phase().ended() && (run.siegeLeft() > 0 || run.tick() < 100));
                System.out.printf(Locale.ROOT, "tier %d seed %d %s: hurt %.0f, met %d, killed %d, at most %d at once, level %d%s%n", tier, seed,
                        shift == 0 ? "siege " : "shift " + shift, hurt[0], met.size(), killed[0], most, run.level(),
                        run.phase().ended() ? ", " + run.phase() : "");
                for (int i = 0; i < 3600 && run.siegeLeft() == 0 && !run.phase().ended() && shift < SHIFTS; i++) {
                    run.tick(s.script().input(run.tick(), run));
                    run.player().heal(1000);
                }
                if (run.siegeLeft() == 0 && !run.phase().ended() && shift < SHIFTS) {
                    System.out.println("  the bell was not reached: x " + (run.player().body().centerX() - run.layout().baseX()) + ", paused "
                            + run.paused() + ", in the way " + run.structures() + ", focus " + run.focus());
                    return;
                }
            }
        }
    }
}
