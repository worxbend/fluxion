package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import java.util.List;
import java.util.Map;

/**
 * How long one gun takes for 20 skitterlings and 3 borers that come across a floor, with and without a card. The player
 * stands still, aims at the nearest and cannot die. Run {@code main} for the table.
 */
final class OverclockBench {
    static final Map<String, String> GUNS = Map.of("up.oc_rivet", "wpn.rivet_gun", "up.oc_scatter", "wpn.scattergun", "up.oc_mortar", "wpn.mortar",
            "up.oc_flamer", "wpn.flamer", "up.oc_cryo", "wpn.cryo_lance", "up.oc_arc", "wpn.arc_coil");
    private static final int LIMIT = 60 * 60;

    private OverclockBench() {}

    public static void main(String[] args) {
        GUNS.keySet().stream().sorted().forEach(card -> {
            for (int hazard = 1; hazard <= 3; hazard++) {
                float without = seconds(card, false, hazard, 12);
                float with = seconds(card, true, hazard, 12);
                System.out.printf("%s, hazard %d: %.1f s without, %.1f s with, %.0f%% faster%n", card, hazard, without, with,
                        100 * (without / with - 1));
            }
        });
    }

    /** Seconds until all are dead, mean over some worlds. */
    static float seconds(String card, boolean owned, int hazard, int worlds) {
        int ticks = 0;
        for (int seed = 1; seed <= worlds; seed++) {
            ticks += clear(card, owned, hazard, seed);
        }
        return ticks / 60f / worlds;
    }

    private static int clear(String card, boolean owned, int hazard, long seed) {
        try (Stage s = new Stage(RunSpec.first(seed).withHazard(hazard), Map.of())) {
            s.run.director().mode(Director.Mode.OFF);
            s.run.player().equip(0, GUNS.get(card));
            if (owned) {
                s.rank(card);
            }
            // The kind of ground each card is made for, in the modest amount a cave has.
            if (card.equals("up.oc_scatter")) {
                s.fill(156, 314, 260, 320, Mat.SAND);
            }
            if (card.equals("up.oc_rivet")) {
                // Under a second to get ready. Without the card the rivets in the floor do nothing.
                for (int t = 0; t < 45; t++) {
                    s.aim((t / 10 % 2 == 0 ? 1 : -1) * (10 + t % 7 * 4), 9).hold(PlayerInput.FIRE).ticks(1);
                }
                s.hold(0);
            }
            for (int i = 0; i < 20; i++) {
                s.run.swarm().spawn("enm.skitterling", i < 11 ? 212 + i * 8 : 6 + (i - 11) * 10, 310);
            }
            for (int i = 0; i < 3; i++) {
                s.run.swarm().spawn("enm.borer", i == 2 ? 40 : 240 + i * 40, 296);
            }
            for (int t = 0; t < LIMIT; t++) {
                List<? extends EnemyView> left = s.run.enemies();
                if (left.isEmpty()) {
                    return t;
                }
                s.run.player().shield(1);
                while (!s.run.offer().isEmpty()) {
                    // Other cards would blur the picture.
                    s.run.command(new Command.SkipCards());
                }
                if (card.equals("up.oc_arc") && t % 60 == 0) {
                    left.forEach(e -> s.run.targets().damage(e.id(), new Damage(0, Damage.Kind.COLD, TargetGroup.NONE, 0, 0,
                            e.id() % 4 == 0 ? Status.WET : 0, 0)));
                }
                EnemyView near = left.getFirst();
                for (EnemyView e : left) {
                    near = far(s, e) < far(s, near) ? e : near;
                }
                if (owned && card.equals("up.oc_rivet") && (far(s, near) > 45 || t % 60 < 20)) {
                    // What the card asks for: a field of rivets on the way of whoever comes, and a few more in the fight.
                    s.aim(Math.signum(near.body().centerX() - s.body().centerX()) * (12 + t % 5 * 6), 9).hold(PlayerInput.FIRE).ticks(1);
                    s.events.clear();
                    continue;
                }
                s.aim(near.body().centerX() - s.body().centerX(), near.body().centerY() - s.body().centerY());
                s.hold(far(s, near) < 150 ? PlayerInput.FIRE : 0).ticks(1);
                s.events.clear();
            }
            return LIMIT;
        }
    }

    private static float far(Stage s, EnemyView e) {
        float dx = e.body().centerX() - s.body().centerX();
        float dy = e.body().centerY() - s.body().centerY();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
