package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.run.Expedition;

/**
 * How much glimmer kill chains and cleared veins add to a run of the bot. Arguments: contract, tier, first seed, seeds; any
 * more makes it tell when each came, to look at that moment with play.py.
 * The steps of a chain are written down here a second time, on purpose: the bench reads what the player is told.
 */
final class PayoffBench {
    private PayoffBench() {}

    public static void main(String[] args) {
        int tier = Integer.parseInt(args[1]);
        long first = Long.parseLong(args[2]);
        for (long seed = first; seed < first + Integer.parseInt(args[3]); seed++) {
            try (Expedition run = PlayScenarios.contract("bench", args[0], tier, null, null).start(seed)) {
                Miner miner = new Miner();
                // Glimmer of chains, steps, best chain, blows of three and more, glimmer of veins, veins, all glimmer.
                int[] n = new int[7];
                int t = 0;
                for (; t < 60 * 60 * 30 && !run.phase().ended(); t++) {
                    run.tick(miner.input(t, run));
                    n[2] = Math.max(n[2], run.chain());
                    run.drain(e -> {
                        if (e instanceof GameEvent.PickedUp p && p.resourceId().equals("res.glimmer")) {
                            n[6] += p.units();
                        } else if (e instanceof GameEvent.Cue c) {
                            int strength = Math.round(c.strength());
                            if (args.length > 4 && (c.id().equals("vfx.chain") || c.id().equals("vfx.multi") || c.id().equals("vfx.vein_done"))) {
                                System.out.println("  tick " + run.tick() + " " + c.id() + " " + strength);
                            }
                            switch (c.id()) {
                                case "vfx.chain" -> {
                                    n[0] += switch (strength) {
                                        case 5 -> 1;
                                        case 10 -> 2;
                                        case 20 -> 3;
                                        case 35 -> 4;
                                        case 50 -> 5;
                                        default -> 3;
                                    };
                                    n[1]++;
                                }
                                case "vfx.multi" -> n[3]++;
                                case "vfx.vein_done" -> {
                                    n[4] += 2 + run.layout().places(Place.Type.VEIN).stream()
                                            .min((a, b) -> Float.compare(far(a, c), far(b, c))).orElseThrow().tier();
                                    n[5]++;
                                }
                                default -> { }
                            }
                        }
                    });
                }
                System.out.printf("%s T%d seed %d: %s after %.1f min, level %d, kills %d, chains %d glimmer in %d steps, best %d, "
                                + "%d blows of 3 and more, veins %d glimmer for %d, together %d of %d glimmer%n", args[0], tier, seed, run.phase(),
                        t / 3600f, run.level(), run.summary().kills(), n[0], n[1], n[2], n[3], n[4], n[5], n[0] + n[4], n[6]);
            }
        }
    }

    private static float far(Place p, GameEvent.Cue c) {
        return Math.abs(p.x() - c.x()) + Math.abs(p.y() - c.y());
    }
}
