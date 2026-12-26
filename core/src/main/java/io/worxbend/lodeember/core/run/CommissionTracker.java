package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Commissions;
import io.worxbend.lodeember.core.meta.Commissions.Commission;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.SideJob;
import java.util.ArrayList;
import java.util.List;

/** Watches a run for the commissions that were active when it began. Changes nothing in it but the profile. */
final class CommissionTracker {
    /** An enemy this far outside a blast can still have died of it: half its width. */
    private static final int BODY = 16;
    private static final int QUICK_SECONDS = 6 * 60;
    private static final float DANGER = 0.25f;

    private record Spot(float x, float y) {}

    private final Expedition run;
    private final List<Commission> active;
    private final List<String> finished = new ArrayList<>();
    /** Of this tick, in the order they came. */
    private final List<GameEvent.Exploded> blasts = new ArrayList<>();
    private final List<Spot> deaths = new ArrayList<>();
    private int moltenGold;
    private int bestBlast;
    private int burnt;
    private int caches;
    private int shrines;
    private int quenched;
    private int travels;
    private boolean endangered;
    private boolean won;

    CommissionTracker(Expedition run) {
        this.run = run;
        active = Commissions.active(run.profile());
        boolean card = Commissions.finished(run.profile()) >= Commissions.CARD_AFTER;
        run.events().on(GameEvent.Reaction.class, r -> {
            if (r.type() == CellEvents.Type.ORE_MELTED && r.mat() == Mat.GOLD) {
                moltenGold++;
            }
        });
        run.events().on(GameEvent.Exploded.class, blasts::add);
        run.events().on(GameEvent.EnemyKilled.class, this::killed);
        run.events().on(GameEvent.Teleported.class, _ -> travels++);
        run.events().on(GameEvent.Cue.class, c -> quenched += c.id().equals("sfx.boss_quench") ? 1 : 0);
        run.events().on(GameEvent.PhaseChanged.class, p -> {
            if (p.from() == RunPhase.DEPLOY && p.to() == RunPhase.OBJECTIVE && card) {
                run.levels().freeChoice();
            }
            if (p.to().ended()) {
                won = p.to() == RunPhase.EXTRACTED;
                if (won) {
                    record();
                }
                judge();
            }
        });
    }

    private void killed(GameEvent.EnemyKilled k) {
        deaths.add(new Spot(k.x(), k.y()));
        burnt += burning(run, k) ? 1 : 0;
    }

    /** Did it burn when it died? */
    static boolean burning(Expedition run, GameEvent.EnemyKilled k) {
        for (EnemyView e : run.enemies()) {
            // The dead one is still in the list, with whatever it had on it.
            if (e.health01() <= 0 && (e.status() & Status.BURNING) != 0 && Math.abs(e.body().centerX() - k.x()) < 1
                    && Math.abs(e.body().centerY() - k.y()) < 1) {
                return true;
            }
        }
        return false;
    }

    void cache() {
        caches++;
    }

    int caches() {
        return caches;
    }

    int shrines() {
        return shrines;
    }

    void shrine() {
        shrines++;
    }

    void tick() {
        endangered |= run.player().health() < DANGER * run.player().maxHealth();
        for (GameEvent.Exploded b : blasts) {
            int kills = 0;
            for (Spot d : deaths) {
                float dx = d.x() - b.x();
                float dy = d.y() - b.y();
                float reach = b.radius() + BODY;
                kills += dx * dx + dy * dy <= reach * reach ? 1 : 0;
            }
            bestBlast = Math.max(bestBlast, kills);
        }
        blasts.clear();
        deaths.clear();
        judge();
    }

    /** Best times, and the conditions somebody has been through. */
    private void record() {
        RunSpec s = run.spec();
        Profile p = run.profile();
        if (s.condition() != null) {
            p = p.withRecord(Commissions.WON_UNDER + s.condition(), 1);
        }
        if (!s.firstRun()) {
            String key = Commissions.best(s.contractId(), s.tier(), s.hazard());
            int seconds = seconds();
            p = p.withRecord(key, Math.min(seconds, p.records().getOrDefault(key, seconds)));
        }
        run.bank().change(p);
    }

    private int seconds() {
        return (int) (run.tick() / 60);
    }

    private void judge() {
        for (Commission c : active) {
            if (!finished.contains(c.id()) && done(c) >= c.target()) {
                finished.add(c.id());
                run.bank().change(run.profile().withRecord(c.id(), 1));
                run.bank().reward(Commissions.pay(run.profile()), 0);
                run.notice("msg." + c.id());
                run.events().cue("sfx.commission", run.player().body().centerX(), run.player().body().centerY());
            }
        }
    }

    private int done(Commission c) {
        return switch (c.id()) {
            case "com.home" -> run.bank().broughtHome();
            case "com.side_job" -> {
                SideJob side = SideJob.of(run.spec());
                yield won && side != null && run.mission().sideDone() >= side.units() ? 1 : 0;
            }
            case "com.caches" -> caches;
            case "com.shrine" -> shrines;
            case "com.unhurt" -> won && !endangered ? 1 : 0;
            case "com.melt_gold" -> moltenGold / Resources.CELLS_PER_UNIT;
            case "com.blast" -> bestBlast;
            case "com.fire" -> burnt;
            case "com.quick" -> won && seconds() < QUICK_SECONDS ? 1 : 0;
            case "com.on_foot" -> won && run.spec().tier() >= 2 && travels == 0 ? 1 : 0;
            case "com.conditions" -> Commissions.conditions(run.profile());
            case "com.quench" -> quenched;
            default -> throw new IllegalStateException(c.id());
        };
    }

    List<CommissionView> all() {
        return active.stream().map(c -> new CommissionView(c.id(), c.name(), Math.min(c.target(), done(c)), c.target(),
                finished.contains(c.id()))).toList();
    }

    int hiddenState() {
        int h = 1;
        for (int n : new int[] {moltenGold, bestBlast, burnt, caches, shrines, quenched, travels, endangered ? 1 : 0}) {
            h = h * 31 + n;
        }
        return h;
    }
}
