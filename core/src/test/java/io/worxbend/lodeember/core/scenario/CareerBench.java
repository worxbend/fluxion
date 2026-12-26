package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.ContractBoard;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import java.util.ArrayList;
import java.util.List;

/**
 * Lets {@link Miner} play one expedition after another with the same profile, and prints the feats, tasks, cards and
 * rare hands of each. Arguments: seed, runs, and optionally contract, tier and condition instead of what the board offers.
 */
final class CareerBench {
    private CareerBench() {}

    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        Profile p = Profile.fresh(seed);
        for (int i = 0; i < Integer.parseInt(args[1]); i++) {
            Expedition run;
            if (args.length > 2) {
                run = PlayScenarios.contract("bench", args[2], Integer.parseInt(args[3]), null, args.length > 4 ? args[4] : null).start(seed + i);
            } else {
                RunSpec spec = ContractBoard.offers(p, 0).get(p.novice() ? 0 : 1);
                run = Scenario.named("career", "").withProfile(p).withSpec(spec).withSetup(PlayScenarios::pickCards).start(spec.seed());
            }
            try (run) {
                p = play(run, seed, i);
            }
        }
    }

    private static Profile play(Expedition run, long seed, int number) {
        Miner miner = new Miner();
        int[] cards = {0, 0};
        List<String> tasks = new ArrayList<>();
        int t = 0;
        for (; t < 60 * 60 * 30 && !run.phase().ended(); t++) {
            run.tick(miner.input(t, run));
            run.drain(e -> {
                if (e instanceof GameEvent.Acquired a && a.id().startsWith("up.")) {
                    cards[0]++;
                } else if (e.equals(new GameEvent.Notice("msg.joy.lodeback"))) {
                    cards[1]++;
                }
            });
            if (t % 30 == 0) {
                run.tasks().stream().filter(v -> v.finished()).forEach(v -> tasks.add(v.id()));
            }
        }
        System.out.printf("seed %d run %d %s: %s after %.1f min, level %d, cards %d of them rare hands %d, marks %s, tasks %s, feats %s%n", seed,
                number + 1, run.spec().contractId() + " T" + run.spec().tier() + " " + run.spec().condition(), run.phase(), t / 3600f, run.level(), cards[0],
                cards[1], run.marks(), tasks.stream().distinct().toList(), run.feats().stream().filter(FeatView::fresh).map(FeatView::id).toList());
        return run.profile();
    }
}
