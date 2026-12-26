package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Gates;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Teleporters and the emergency recall, game-design.md section 14. */
final class GateSystem implements Gates {
    static final String BASE = "gate.base";
    private static final String RELAY = "gate.relay";
    private static final int ROOM = 64;
    /** Its light reaches 160 px beyond the room, but it counts as found when it comes into view. */
    private static final int FIND_X = 200;
    private static final int FIND_Y = 120;
    private static final int CRANK_REACH = 40;
    /** Walking past is not cranking. */
    private static final float CRANK_DELAY = 0.75f;
    private static final float NOISE_EVERY = 5;
    private static final int NOISE = 8;
    private static final float TRAVEL_TIME = 1.5f;
    private static final float TRAVEL_WAIT = 8;
    private static final float RECALL_TIME = 5;
    private static final float RECALL_WAIT = 180;

    private static final class Gate {
        final String id;
        final int x;
        final int y;
        boolean found;
        boolean powered;
        boolean dead;
        float progress;
        float stay;
        float noise;

        Gate(String id, int x, int y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }

        GateView view(boolean open) {
            return new GateView(id, x, y, found || open, powered || open, powered ? 1 : progress, dead);
        }
    }

    private final Expedition run;
    private final boolean broken;
    /** The guild pays for the first gate of a first expedition; false once any but the base gate had power. */
    private boolean gift;
    private final List<Gate> gates = new ArrayList<>();
    private boolean hurt;
    private Gate goal;
    private float travel;
    private float travelWait;
    private float recall;
    private float recallWait;
    private boolean recallAsked;
    private Gate cranking;

    GateSystem(Expedition run) {
        this.run = run;
        broken = Conditions.is(run.spec(), Conditions.BROKEN_GATES);
        gift = run.spec().firstRun();
        Gate base = new Gate(BASE, run.layout().baseX() + Base.GATE, run.layout().groundY());
        base.found = true;
        base.powered = true;
        gates.add(base);
        for (Place p : run.layout().places(Place.Type.GATE)) {
            gates.add(new Gate(p.ref(), p.x(), p.y()));
        }
        run.events().on(GameEvent.PlayerHurt.class, _ -> hurt = true);
        run.events().on(GameEvent.StructureLost.class, s -> {
            if (s.type().equals("str.relay_gate")) {
                gates.removeIf(g -> g.id.equals(RELAY));
                goal = goal != null && goal.id.equals(RELAY) ? null : goal;
            }
        });
    }

    @Override
    public void tick() {
        travelWait = Math.max(0, travelWait - RunContext.DT);
        recallWait = Math.max(0, recallWait - RunContext.DT);
        cranking = null;
        for (Gate g : gates) {
            drown(g);
            if (!run.player().dead()) {
                find(g);
                crank(g);
            }
            if (run.tick() % 8 == 0) {
                keepDry(g);
            }
        }
        travel();
        recall();
        hurt = false;
    }

    private void drown(Gate g) {
        if (!g.dead && g.y > run.tideY()) {
            g.dead = true;
            g.powered = false;
            run.events().cue("sfx.gate_dead", g.x, g.y);
        }
    }

    private void find(Gate g) {
        Body b = run.player().body();
        if (!g.found && Math.abs(b.centerX() - g.x) < FIND_X && Math.abs(b.footY() - g.y) < FIND_Y) {
            g.found = true;
            run.events().emit(new GameEvent.GateFound(g.id));
        }
    }

    /** Standing by is all it takes, so the hands stay free for the gun. */
    private void crank(Gate g) {
        if (g.powered || g.dead || !near(g, CRANK_REACH)) {
            g.stay = 0;
            return;
        }
        g.stay += RunContext.DT;
        if (g.stay < CRANK_DELAY) {
            return;
        }
        cranking = g;
        g.progress += RunContext.DT / run.stats().get(Stat.GATE_CRANK);
        g.noise -= RunContext.DT;
        if (g.noise <= 0) {
            g.noise = NOISE_EVERY;
            run.director().noise(NOISE);
        }
        if (run.tick() % 20 == 0) {
            run.events().emit(new GameEvent.Cue("sfx.gate_crank", g.x, g.y, 0.5f + 0.5f * Math.min(1, g.progress)));
        }
        if (run.input().is(PlayerInput.INTERACT)) {
            run.player().pose("crank");
        }
        if (g.progress >= 1) {
            power(g);
        }
    }

    private boolean near(Gate g, int reach) {
        Body b = run.player().body();
        float dx = b.centerX() - g.x;
        float dy = b.footY() - g.y;
        return dx * dx + dy * dy <= reach * reach;
    }

    private void power(Gate g) {
        g.progress = 1;
        g.powered = true;
        g.found = true;
        gift &= g.id.equals(BASE);
        run.events().emit(new GameEvent.GatePowered(g.id));
        run.events().cue("sfx.gate_power", g.x, g.y);
    }

    /** Liquids stay out of a gate's room, until the tide takes it. */
    private void keepDry(Gate g) {
        Body b = run.player().body();
        if (g.dead || g.id.equals(RELAY) || Math.abs(b.centerX() - g.x) > 400 || Math.abs(b.centerY() - g.y) > 300) {
            return;
        }
        CellWorld world = run.world();
        for (int y = g.y - ROOM; y < g.y; y++) {
            for (int x = g.x - ROOM / 2; x < g.x + ROOM / 2; x++) {
                if (Materials.KIND[world.mat(x, y)] == Kind.LIQUID) {
                    world.set(x, y, 0);
                }
            }
        }
    }

    /** The surge: everything but the base gate goes dark and has to be cranked again. */
    void powerDown() {
        for (Gate g : gates) {
            if (!g.id.equals(BASE)) {
                if (g.powered) {
                    run.events().cue("sfx.gate_dead", g.x, g.y);
                }
                g.powered = false;
                g.progress = 0;
            }
        }
        if (goal != null && !goal.powered) {
            goal = null;
        }
    }

    void feed(String gateId, String resourceId) {
        Gate g = find(gateId);
        if (g == null || g.powered || g.dead || !near(g, CRANK_REACH) || !Resources.ALL.has(resourceId)) {
            run.notice("msg.not_ready");
            return;
        }
        if (broken) {
            run.notice("msg.network_broken");
            return;
        }
        // The Deep has the network by the throat: only muscle helps now.
        if (awake()) {
            run.notice("msg.gate_unpowered");
            return;
        }
        if (gift) {
            power(g);
            return;
        }
        float needed = run.stats().get(Stat.GATE_FUEL) * (1 - g.progress);
        int units = Math.max(1, (int) Math.ceil(needed / (resourceId.equals("res.coal") ? 2 : 1) - 1e-4));
        if (run.loot().pay(new Cost(Map.of(resourceId, units)))) {
            power(g);
        } else {
            run.notice("msg.cannot_pay");
        }
    }

    /** Does the next gate the player wakes cost nothing? */
    boolean gift() {
        return gift && !broken;
    }

    void travelTo(String gateId) {
        Gate from = here();
        Gate to = find(gateId);
        if (from == null || to == null || to == from || goal != null) {
            run.notice("msg.not_ready");
        } else if (oneLayer() && to != next(from)) {
            run.notice("msg.gate_too_far");
        } else if (!to.powered && !oneLayer()) {
            run.notice("msg.gate_unpowered");
        } else if (travelWait > 0) {
            run.notice("msg.not_ready");
        } else {
            goal = to;
            travel = 0;
            run.events().cue("sfx.gate_travel", from.x, from.y);
        }
    }

    /** A broken network, once the Deep is awake: a gate carries one layer up, and there the next one has to be cranked. */
    private boolean oneLayer() {
        return broken && awake();
    }

    private boolean awake() {
        return run.phase() == RunPhase.SURGE || run.phase() == RunPhase.SIEGE;
    }

    /** The nearest living gate of the layer above; of the one above that if the tide or a miner left none; at last the base. */
    private Gate next(Gate from) {
        if (from.id.equals(BASE)) {
            return null;
        }
        for (int tier = tier(from) - 1; tier >= 1; tier--) {
            Gate best = null;
            for (Gate g : gates) {
                if (!g.dead && !g.id.equals(BASE) && tier(g) == tier && (best == null || far(g, from) < far(best, from))) {
                    best = g;
                }
            }
            if (best != null) {
                return best;
            }
        }
        return gates.getFirst();
    }

    private int tier(Gate g) {
        return run.layout().tierAt(g.x, g.y);
    }

    private static long far(Gate a, Gate b) {
        long dx = a.x - b.x;
        long dy = a.y - b.y;
        return dx * dx + dy * dy;
    }

    /** The powered gate the player stands on, or null. */
    private Gate here() {
        for (Gate g : gates) {
            if (g.powered && near(g, ROOM / 2)) {
                return g;
            }
        }
        return null;
    }

    private Gate find(String id) {
        for (Gate g : gates) {
            if (g.id.equals(id)) {
                return g;
            }
        }
        return null;
    }

    private void travel() {
        if (goal == null) {
            return;
        }
        // A pack at the gate must not keep a beginner from the first trip home.
        if (hurt && !run.spec().firstRun() || here() == null || goal.dead || !goal.powered && !oneLayer() || run.player().dead()) {
            goal = null;
            return;
        }
        run.player().pose("teleport");
        travel += RunContext.DT;
        if (travel >= TRAVEL_TIME) {
            Gate to = goal;
            goal = null;
            travelWait = TRAVEL_WAIT;
            arrive(to);
            run.events().emit(new GameEvent.Teleported(to.id));
        }
    }

    private void arrive(Gate to) {
        run.player().teleport(to.x, to.y);
        run.player().shield(1);
        run.swarm().repel(to.x, to.y, 40);
        run.events().cue("sfx.gate_travel", to.x, to.y);
    }

    private void recall() {
        boolean asked = run.input().is(PlayerInput.RECALL);
        boolean allowed = run.phase() != RunPhase.SURGE && !run.atBase() && recallWait == 0 && !run.player().dead();
        if (asked && !recallAsked && !allowed) {
            run.notice("msg.not_ready");
        }
        if (asked && allowed && recall == 0 && !recallAsked) {
            run.events().cue("sfx.recall_charge", run.player().body().centerX(), run.player().body().centerY());
        }
        recallAsked = asked;
        if (!asked || !allowed || hurt) {
            recall = 0;
            return;
        }
        run.player().pose("teleport");
        recall += RunContext.DT;
        if (recall >= RECALL_TIME) {
            recall = 0;
            recallWait = RECALL_WAIT;
            run.loot().lose(run.stats().get(Stat.RECALL_LOSS));
            arrive(gates.getFirst());
            run.events().emit(new GameEvent.Teleported(BASE));
        }
    }

    float recallWait() {
        return recallWait;
    }

    /** What the player holds or waits for at a gate, or null. */
    Channel channel() {
        if (recall > 0) {
            return new Channel("recall", recall / RECALL_TIME);
        }
        if (goal != null) {
            return new Channel("teleport", travel / TRAVEL_TIME);
        }
        return cranking != null && !cranking.powered ? new Channel("crank", cranking.progress) : null;
    }

    void spots(List<Spot> out) {
        int id = 100;
        for (Gate g : gates) {
            String state = g.dead ? "broken" : g.powered ? "open" : g == cranking ? "work" : "idle";
            String prompt = g.dead || run.phase().ended() ? null : g.powered ? "Travel"
                    : gift() && !awake() ? "Wake the gate: the guild pays"
                    : broken || awake() ? "Stand by to crank the gate" : "Feed the gate, or stand by to crank";
            // At the base the Gatehouse stands around it: only its middle is the gate.
            int reach = g.id.equals(BASE) ? 14 : g.id.equals(RELAY) ? 16 : ROOM / 2;
            out.add(new Spot(new Prop(id++, "prop.gate", g.id, g.x, g.y, 58, 60, state, g.powered ? 1 : g.progress, prompt),
                    reach, null));
        }
    }

    @Override
    public void addRelay(int x, int y) {
        gates.removeIf(g -> g.id.equals(RELAY));
        Gate g = new Gate(RELAY, x, y);
        gates.add(g);
        power(g);
    }

    @Override
    public List<GateView> all() {
        List<GateView> views = new ArrayList<>(gates.size());
        // What a broken network leads to can be chosen on the map, though it is dark over there.
        Gate from = oneLayer() ? here() : null;
        Gate next = from == null ? null : next(from);
        for (Gate g : gates) {
            views.add(g.view(g == next));
        }
        return views;
    }

    int hiddenState() {
        int h = Float.floatToIntBits(travel) * 31 + Float.floatToIntBits(travelWait);
        h = h * 31 + Float.floatToIntBits(recall);
        h = h * 31 + Float.floatToIntBits(recallWait);
        h = h * 31 + (gift ? 1 : 0);
        for (Gate g : gates) {
            h = (h * 31 + Float.floatToIntBits(g.stay)) * 31 + Float.floatToIntBits(g.noise);
        }
        return h;
    }
}
