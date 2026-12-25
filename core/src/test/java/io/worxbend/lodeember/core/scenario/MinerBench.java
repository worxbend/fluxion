package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.run.Expedition;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Plays contracts with {@link Miner} and prints how it went. Arguments: contract, tier, first seed, seeds, health per second given. */
final class MinerBench {
    record Result(RunPhase end, float minutes, Map<String, Float> marks, float hurt, int kills, int level, String where) {}

    private MinerBench() {}

    public static void main(String[] args) {
        int tier = Integer.parseInt(args[1]);
        long first = Long.parseLong(args[2]);
        for (long seed = first; seed < first + Integer.parseInt(args[3]); seed++) {
            long start = System.nanoTime();
            Result r = play(args[0], tier, null, seed, Float.parseFloat(args[4]), args.length > 5);
            System.out.printf("%s T%d seed %d: %s after %.1f min, hurt %.0f, kills %d, level %d, %s %s (%.0f s)%n", args[0], tier, seed, r.end,
                    r.minutes, r.hurt, r.kills, r.level, r.marks, r.where, (System.nanoTime() - start) / 1e9);
        }
    }

    /** @param aid health given back per second, 0 for an honest run */
    static Result play(String contract, int tier, String resource, long seed, float aid, boolean talk) {
        try (Expedition run = PlayScenarios.contract("bench", contract, tier, resource).start(seed)) {
            Miner miner = new Miner();
            Map<String, Float> marks = new TreeMap<>();
            Map<String, Float> hurt = new HashMap<>();
            int t = 0;
            for (; t < 60 * 60 * 30 && !run.phase().ended(); t++) {
                run.tick(miner.input(t, run));
                run.player().heal(aid / 60);
                float minute = t / 3600f;
                run.drain(e -> {
                    if (e instanceof GameEvent.PhaseChanged p) {
                        marks.put(p.to().name(), minute);
                    } else if (e instanceof GameEvent.PlayerHurt h) {
                        hurt.merge(h.kind().name(), h.amount(), Float::sum);
                        if (talk) {
                            System.out.printf("  %.2f %s %.0f, health %.0f, near: %s%n", minute, h.kind(), h.amount(), run.player().health(), near(run));
                        }
                    } else if (talk && (e instanceof GameEvent.GatePowered || e instanceof GameEvent.Teleported || e instanceof GameEvent.Notice)) {
                        System.out.printf("  %.2f %s%n", minute, e);
                    }
                });
                if (talk && t % 600 == 0) {
                    var b = run.player().body();
                    System.out.printf("  %.2f %s at %.0f,%.0f health %.0f bag %s mission %d/%d %s enemies %d tide %d %s%n", minute, run.phase(), b.centerX(),
                            b.footY(), run.player().health(), run.bag().contents(), run.mission().done(), run.mission().target(),
                            run.mission().task(), run.enemies().size(), run.tideY(), boss(run));
                }
            }
            var b = run.player().body();
            float sum = hurt.values().stream().reduce(0f, Float::sum);
            return new Result(run.phase(), t / 3600f, marks, sum, run.summary().kills(), run.level(),
                    "at %.0f,%.0f by %s".formatted(b.centerX(), b.footY(), new TreeMap<>(hurt)));
        }
    }

    private static String boss(Expedition run) {
        return run.enemies().stream().filter(e -> e.type().startsWith("boss")).findFirst()
                .map(e -> "her health %.2f at %.0f,%.0f variant %d".formatted(e.health01(), e.body().centerX(), e.body().footY(), e.variant())).orElse("");
    }

    private static String near(Expedition run) {
        var b = run.player().body();
        StringBuilder s = new StringBuilder();
        run.enemies().forEach(e -> {
            float dx = e.body().centerX() - b.centerX();
            float dy = e.body().centerY() - b.centerY();
            if (Math.abs(dx) + Math.abs(dy) < 60) {
                s.append(e.type().substring(4)).append(' ').append(Math.round(dx)).append(',').append(Math.round(dy)).append(' ').append(e.anim()).append("; ");
            }
        });
        return s.toString();
    }
}
