package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

/**
 * Not a test: drops an untouchable player into caves of a full world and prints how the swarm copes. Per type: how many
 * came, how often they had to burrow, the longest time one of them stood still without doing anything useful, and how
 * often they hit. Run it by hand from the test classes, arguments: seed, depth, seconds.
 */
final class SwarmBench {
    private static final class Seen {
        float x;
        float y;
        int still;
        boolean under;
    }

    static final class Row {
        int came;
        int burrows;
        int longest;
        int close;
        int ticks;
        int far;
    }

    private SwarmBench() {}

    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        int depth = Integer.parseInt(args[1]);
        int seconds = Integer.parseInt(args[2]);
        watch(seed, depth, seconds, args.length > 3 ? args[3] : null, true);
    }

    /** @param only a type to keep twelve of, or null for whatever the director sends */
    static Map<String, Row> watch(long seed, int depth, int seconds, String only, boolean talk) {
        try (Expedition run = Scenario.named("bench", "").start(seed)) {
            place(run, depth);
            Swarm swarm = (Swarm) run.swarm();
            if (only == null) {
                run.director().mode(Director.Mode.CYCLE);
            }
            Map<String, Row> rows = new TreeMap<>();
            Map<Integer, Seen> seen = new TreeMap<>();
            long[] cost = new long[seconds * 60];
            for (int t = 0; t < cost.length; t++) {
                Body p = run.player().body();
                // Wanders about: flies for a while, walks for a while.
                int buttons = (t / 240 % 2 == 0 ? PlayerInput.LEFT : PlayerInput.RIGHT) | (t / 90 % 3 == 0 ? PlayerInput.JUMP : 0);
                run.player().shield(1);
                run.player().heal(100);
                if (only != null) {
                    run.director().mode(Director.Mode.OFF);
                }
                if (only != null && t % 30 == 0 && swarm.living().size() < 12) {
                    swarm.arrive(only, 0);
                }
                long start = System.nanoTime();
                run.tick(new PlayerInput(t / 600 % 2 == 0 ? buttons : 0, p.centerX() + 50, p.centerY()));
                cost[t] = System.nanoTime() - start;
                while (!run.offer().isEmpty()) {
                    run.command(new Command.PickCard(0));
                }
                for (var v : swarm.living()) {
                    Enemy e = swarm.enemy(v.id());
                    Row row = rows.computeIfAbsent(e.type(), _ -> new Row());
                    Seen s = seen.computeIfAbsent(e.id, _ -> new Seen());
                    if (s.x == 0) {
                        row.came++;
                    }
                    if (e.goingUnder() && !s.under) {
                        row.burrows++;
                        if (talk && only != null && row.burrows % 12 == 1) {
                            Nav.Field f = swarm.nav.field(e.mode());
                            int n = f.at(e.body.centerX(), e.body.centerY());
                            System.out.printf("    t %d burrows at %.0f,%.0f, player %+.0f,%+.0f, anim %s, up %d,%d, path %s, way %+.0f,%+.0f, still %d%n", t,
                                    e.body.centerX(), e.body.centerY(), p.centerX() - e.body.centerX(), p.centerY() - e.body.centerY(),
                                    e.anim(), e.upX(), e.upY(), n < 0 || f.dist[n] == Nav.NONE ? "none" : "" + f.dist[n],
                                    e.wayX - e.body.centerX(), e.wayY - e.body.centerY(), s.still);
                        }
                    }
                    s.under = e.goingUnder();
                    boolean moved = Math.abs(e.body.centerX() - s.x) + Math.abs(e.body.centerY() - s.y) > 12;
                    boolean frozen = Math.abs(p.centerX() - e.body.centerX()) > 380 || Math.abs(p.centerY() - e.body.centerY()) > 300;
                    // With its teeth in the player it has arrived.
                    if (moved || e.gap() < 6 || e.busy || e.underway() || frozen) {
                        s.x = e.body.centerX();
                        s.y = e.body.centerY();
                        s.still = 0;
                    } else {
                        s.still++;
                        if (talk && s.still == 420) {
                            System.out.printf("    t %d %s stands still at %.0f,%.0f, player %+.0f,%+.0f, anim %s, status %d, way %+.0f,%+.0f, submerged %.1f, v %.0f,%.0f%n",
                                    t, e.type(), e.body.centerX(), e.body.centerY(), p.centerX() - e.body.centerX(), p.centerY() - e.body.centerY(), e.anim(),
                                    e.status(), e.wayX - e.body.centerX(), e.wayY - e.body.centerY(), e.body.submerged, e.body.vx, e.body.vy);
                        }
                        row.longest = Math.max(row.longest, s.still);
                    }
                    row.ticks++;
                    row.close += e.gap() < 24 ? 1 : 0;
                    row.far += e.gap() > 250 ? 1 : 0;
                }
            }
            if (!talk) {
                return rows;
            }
            Arrays.sort(cost, cost.length / 4, cost.length);
            int n = cost.length - cost.length / 4;
            System.out.printf("seed %d depth %d: whole tick median %d us, 99th %d us; %d alive, minute %.1f%n", seed, depth,
                    cost[cost.length / 4 + n / 2] / 1000, cost[cost.length - 1 - n / 100] / 1000, swarm.living().size(), run.director().minute());
            rows.forEach((type, r) -> System.out.printf("  %-18s came %4d  burrows %4d  longest still %5.1f s  near %3d%%  far %3d%%%n",
                    type, r.came, r.burrows, r.longest / 60f, 100 * r.close / r.ticks, 100 * r.far / r.ticks));
            return rows;
        }
    }

    private static void place(Expedition run, int depth) {
        for (int i = 0; i < 43 * 700; i++) {
            int x = 200 + (i * 37) % 1600;
            int y = depth + i / 43;
            if (run.terrain().isFree(x - 30, y - 40, 60, 40) && !run.terrain().isFree(x, y, 1, 2)) {
                run.player().teleport(x, y);
                return;
            }
        }
        throw new IllegalStateException("no cave there");
    }
}
