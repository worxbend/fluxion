package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Feats.Feat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Counts what a run adds to the career and notices the moment a feat is earned. Until the end the profile keeps the
 * records of before, and this what came on top; then both become one, however the run ended.
 */
final class FeatTracker {
    /** Only from tier 2 on: at the start everybody gets away with little. */
    private static final float SCRATCH = 40;
    private static final float A_HAIR = 5;
    /** What the summary may show, and the record each is measured against. */
    private static final Map<String, String> MARKS = Map.of("chain", "top.chain", "veins", "top.veins", "shifts", "top.shifts",
            "cells", "sum.cells", "kills", "top.kills", "home", "top.home");

    private final Expedition run;
    /** As it was when the run began. */
    private final Profile start;
    /** Counted in this run, by the record it goes to. */
    private final Map<String, Integer> now = new TreeMap<>();
    private final Map<String, Integer> ammo = new HashMap<>();
    /** Those that had power at some time in this run. */
    private final Set<String> gates = new TreeSet<>();
    /** What the feats of this run brought, by id. */
    private final Map<String, Cost> paid = new HashMap<>();
    private boolean settled;
    /** What {@link #judge} saw last: nothing can be earned while neither a count nor the profile moved. */
    private boolean counted = true;
    private Profile judged;
    private float hurt;
    private boolean shot;
    /** The bag could not have taken more at the end of the last tick. */
    private boolean full;

    FeatTracker(Expedition run) {
        this.run = run;
        start = run.profile();
        var events = run.events();
        events.on(GameEvent.Dug.class, d -> add("sum.cells", d.cells()));
        events.on(GameEvent.Banked.class, _ -> add("sum.full_bags", full ? 1 : 0));
        events.on(GameEvent.GatePowered.class, g -> {
            // The surge puts them out, and cranking one again is no new gate.
            if (gates.add(g.gateId())) {
                add("sum.gates", 1);
                add("top.gates", 1);
            }
        });
        events.on(GameEvent.Reaction.class, r -> {
            if (r.type() == CellEvents.Type.ORE_MELTED && r.mat() == Mat.GOLD) {
                add("sum.gold_cells", 1);
            }
        });
        events.on(GameEvent.EnemyKilled.class, k -> {
            add("sum.kills", 1);
            add("top.kills", 1);
            add("sum.lodebacks", k.type().equals(Bounties.LODEBACK) ? 1 : 0);
            add("sum.queens", k.type().equals(QueenContract.BOSS) ? 1 : 0);
            add("sum.burnt", CommissionTracker.burning(run, k) ? 1 : 0);
        });
        events.on(GameEvent.PlayerHurt.class, h -> hurt += h.amount());
        events.on(GameEvent.StructureBuilt.class, s -> add("sum.built", mine(s.type()) ? 1 : 0));
        events.on(GameEvent.Acquired.class, a -> add("top.cards", a.id().startsWith("up.") ? 1 : 0));
        events.on(GameEvent.Cue.class, c -> {
            switch (c.id()) {
                case "vfx.multi" -> best("top.multi", Math.round(c.strength()));
                case "vfx.vein_done" -> best("top.veins", Math.round(c.strength()));
                case "vfx.shift_done" -> best("top.shifts", Math.round(c.strength()));
                default -> { }
            }
        });
        events.on(GameEvent.PhaseChanged.class, p -> {
            if (p.to().ended()) {
                finish(p.to() == RunPhase.EXTRACTED);
            }
        });
    }

    /** What the Ramparts put up is not the work of the player. */
    private static boolean mine(String structure) {
        return !structure.startsWith("str.rampart");
    }

    private void add(String record, int n) {
        if (n > 0) {
            now.merge(record, n, Integer::sum);
            counted = true;
        }
    }

    private void best(String record, int n) {
        if (n > now.getOrDefault(record, 0)) {
            now.put(record, n);
            counted = true;
        }
    }

    void tick() {
        look();
        judge();
    }

    /** What has no event of its own. */
    private void look() {
        Bank bank = run.bank();
        int home = bank.broughtHome();
        if (home != now.getOrDefault("top.home", 0)) {
            best("sum.banked", home);
            best("top.home", home);
            for (ResourceDef r : Resources.ALL.all()) {
                best(Feats.ORE + r.id(), bank.broughtHome(r.id()));
            }
        }
        best("sum.chests", run.commissionTracker().caches());
        best("sum.shrines", run.commissionTracker().shrines());
        best("top.level", run.level());
        best("top.chain", run.bestChain());
        Body b = run.player().body();
        int layer = run.layout().tierAt((int) b.centerX(), (int) b.centerY());
        if (layer > 0 && !now.containsKey(LAYERS[layer])) {
            best(LAYERS[layer], 1);
        }
        int turrets = 0;
        for (StructureView s : run.structures()) {
            turrets += s.type().equals("str.turret") ? 1 : 0;
        }
        best("top.turrets", turrets);
        for (PlayerView.WeaponView w : shot ? List.<PlayerView.WeaponView>of() : run.player().weapons()) {
            if (w != null) {
                Integer before = ammo.put(w.id(), w.ammo());
                shot |= before != null && w.ammo() < before;
            }
        }
        full = run.bag().used() >= run.bag().capacity();
    }

    private static final String[] LAYERS = {"", Feats.LAYER + 1, Feats.LAYER + 2, Feats.LAYER + 3, Feats.LAYER + 4};

    /** The end, good or bad: the run becomes part of the records. */
    private void finish(boolean won) {
        look();
        if (won) {
            add(Feats.TIER + run.spec().tier(), 1);
            add("sum.clean", hurt <= SCRATCH && run.spec().tier() >= 2 ? 1 : 0);
            add("sum.hazard_3", run.spec().hazard() >= 3 ? 1 : 0);
            add("sum.close", run.player().health() < A_HAIR ? 1 : 0);
            add("sum.no_shots", shot ? 0 : 1);
        }
        judge();
        Profile p = run.profile();
        for (String record : now.keySet()) {
            p = p.withRecord(record, value(record));
        }
        run.bank().change(p);
        settled = true;
    }

    /** A record with this run in it. */
    private int value(String record) {
        int before = run.profile().records().getOrDefault(record, 0);
        int here = settled ? 0 : now.getOrDefault(record, 0);
        return record.startsWith(Feats.TOP) ? Math.max(before, here) : before + here;
    }

    private void judge() {
        if (!counted && run.profile() == judged) {
            return;
        }
        counted = false;
        for (Feat f : Feats.ALL.all()) {
            if (!Feats.earned(run.profile(), f) && Feats.done(f, run.profile(), this::value) >= f.target()) {
                run.bank().change(run.profile().withRecord(f.id(), 1));
                Cost pay = Feats.pay(f, run.profile());
                paid.put(f.id(), pay);
                run.bank().reward(pay, 0);
                run.notice("msg.joy." + f.id());
                run.events().cue("sfx.feat", run.player().body().centerX(), run.player().body().centerY());
            }
        }
        judged = run.profile();
    }

    List<FeatView> all() {
        Profile p = run.profile();
        return Feats.ALL.all().stream().map(f -> {
            boolean before = Feats.earned(start, f);
            boolean earned = Feats.earned(p, f);
            int then = before ? f.target() : Math.min(f.target(), Feats.done(f, start, key -> start.records().getOrDefault(key, 0)));
            int done = earned ? f.target() : Math.min(f.target(), Feats.done(f, p, this::value));
            return new FeatView(f.id(), then, done, f.target(), earned, earned && !before, paid.getOrDefault(f.id(), Cost.FREE));
        }).toList();
    }

    /** The numbers of this run by {@link #MARKS}; {@code best.chain} and so on is there if it beat an older record. */
    Map<String, Integer> marks() {
        Map<String, Integer> all = new TreeMap<>();
        MARKS.forEach((name, record) -> {
            int here = now.getOrDefault(record, 0);
            all.put(name, here);
            int before = start.records().getOrDefault(record, 0);
            if (record.startsWith(Feats.TOP) && before > 0 && here > before) {
                all.put("best." + name, before);
            }
        });
        return all;
    }

    int hiddenState() {
        return ((now.hashCode() * 31 + Float.floatToIntBits(hurt)) * 31 + ammo.hashCode() * 31 + gates.hashCode()) * 4 + (shot ? 2 : 0) + (full ? 1 : 0);
    }
}
