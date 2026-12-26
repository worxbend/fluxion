package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * Plays an expedition from the first step to the Ascender with nothing but buttons, an aim point and the commands of
 * the interface. A plain player: finds a way, digs, shoots what comes near, cranks a gate, goes home. It shows that a
 * contract can be done and roughly what it takes; it does not dodge and wastes a lot.
 */
final class Miner implements Scenario.Script {
    private static final int SIGHT = 190;
    private static final int REACH = 24;
    private static final int LOOK = 220;

    private RunView run;
    private Paths paths;
    private Deque<int[]> way = new ArrayDeque<>();
    private int goalX;
    private int goalY;
    private long planAt;
    private long now;
    private int buttons;
    private float aimX;
    private float aimY;
    private boolean resting;
    private int restSide;
    private float wasX;
    private float wasY;
    private long wasAt;
    private long nudgeUntil;
    private int nudges;
    private int[] ore;
    private long oreAt;
    private boolean banking;
    private long over;
    private boolean healing;
    private boolean sucking;
    private boolean pouring;
    private boolean cooling;
    private GateView exit;
    private long exitAt;
    /** Places that gave nothing for a long time. */
    private final Deque<Place> empty = new ArrayDeque<>();
    private Place vein;
    private long veinSince;
    /** Where to stay while something needs that, or 0. */
    private int holdX;

    /** What it wants most, best first. */
    private static final List<String> CARDS = List.of("up.oc_rivet", "up.oc_scatter", "up.oc_cryo", "up.oc_arc", "up.oc_flamer",
            "up.oc_mortar", "up.hot_loads", "up.thick_hide", "up.quick_hands", "up.rock_shield", "up.fireproof",
            "up.blood_iron", "up.conductor", "up.big_tank", "up.combustor", "up.deep_mags", "up.light_boots", "up.deep_pockets");

    /** A setup for scenarios: takes a card at every level-up, since scripts only press buttons. */
    static void pickCards(RunContext run) {
        // Heard for every hand, also for one that the siege held back until long after its level.
        run.events().on(GameEvent.Cue.class, c -> {
            if (c.id().equals("sfx.level_up")) {
                pickCard((Run) run);
            }
        });
        // The rare hand of a lodeback comes without that sound.
        run.events().on(GameEvent.Notice.class, n -> {
            if (n.id().equals("msg.joy.lodeback")) {
                pickCard((Run) run);
            }
        });
    }

    private static void pickCard(Run run) {
        int best = 0;
        int rank = CARDS.size();
        List<Card> offer = run.offer();
        for (int i = 0; i < offer.size(); i++) {
            int r = CARDS.indexOf(offer.get(i).upgradeId());
            if (r >= 0 && r < rank) {
                rank = r;
                best = i;
            }
        }
        if (!offer.isEmpty()) {
            run.command(new Command.PickCard(best));
        }
    }

    @Override
    public PlayerInput input(long tick, RunView view) {
        if (view != run) {
            run = view;
            paths = new Paths(view.world());
            way.clear();
            empty.clear();
            planAt = 0;
            ore = null;
            vein = null;
            banking = false;
            healing = false;
            resting = false;
            wasAt = 0;
            nudgeUntil = 0;
            oreAt = 0;
            veinSince = 0;
            over = 0;
            exitAt = 0;
            exit = null;
        }
        now = tick;
        buttons = 0;
        holdX = 0;
        Body b = me();
        aimX = b.centerX() + 60;
        aimY = b.centerY();
        if (run.phase().ended() || run.player().dead()) {
            return new PlayerInput(0, aimX, aimY);
        }
        paths.floor = Math.min(run.world().h, run.tideY() == Integer.MAX_VALUE ? run.world().h : run.tideY() - 30);
        switch (run.phase()) {
            case SURGE -> goHome();
            case SIEGE -> holdTheBase();
            default -> work();
        }
        if (run.phase() == RunPhase.OBJECTIVE && focused("poi.cache") && run.focus().state().equals("idle")) {
            press();
        }
        fight();
        evade();
        shunLava();
        return new PlayerInput(buttons, aimX, aimY);
    }

    private Body me() {
        return run.player().body();
    }

    // ---- what to do

    private void work() {
        if (banking || run.bag().used() >= run.bag().capacity() - 1) {
            banking = run.bag().used() > 0;
            if (run.phase() == RunPhase.OBJECTIVE && banking) {
                bank();
                return;
            }
        }
        if (thirsty() || weak() || backDown()) {
            return;
        }
        switch (run.spec().contractId()) {
            case "msn.haul" -> collect(run.spec().resourceId());
            case "msn.crucible" -> pour();
            case "msn.boilers" -> boil();
            default -> huntTheQueen();
        }
    }

    /** From the base through the deepest gate that has power, if the contract is far down. */
    private boolean backDown() {
        if (!atBase()) {
            return false;
        }
        int deep = run.layout().groundY() + (run.spec().tier() - 1) * 1300;
        GateView best = null;
        for (GateView g : run.gates()) {
            if (g.powered() && !g.id().equals("gate.base") && g.y() > deep && (best == null || g.y() > best.y())) {
                best = g;
            }
        }
        if (best == null) {
            return false;
        }
        GateView home = gate("gate.base");
        if (go(home.x(), home.y(), 8) && run.channel() == null && now % 20 == 0) {
            ((Run) run).command(new Command.Teleport(best.id()));
        }
        return true;
    }

    /** Home to the hearth when it gets serious, and not out again before it has done its work. */
    private boolean weak() {
        PlayerView p = run.player();
        healing = p.health() < (healing ? 0.95f : 0.35f) * p.maxHealth();
        if (healing) {
            bank();
        }
        return healing;
    }

    /** Badly hurt: to a glow cap, if one is near. */
    private boolean thirsty() {
        PlayerView p = run.player();
        if (p.health() > 0.6f * p.maxHealth()) {
            return false;
        }
        Prop best = null;
        float least = 320;
        for (Prop prop : run.props()) {
            float d = far(prop.x(), prop.y());
            if (prop.type().startsWith("prop.glowcap") && !"open".equals(prop.state()) && d < least) {
                least = d;
                best = prop;
            }
        }
        return best != null && !go(best.x(), best.y(), 4);
    }

    private void collect(String resource) {
        int want = Resources.ALL.get(resource).ore();
        IntPredicate wanted = m -> m == want || want == Mat.EMBER && m == Mat.EMBER_QUENCHED;
        for (Nugget n : run.nuggets()) {
            if ((n.resourceId().equals(resource) || n.resourceId().equals("res.glimmer")) && far(n.x(), n.y()) < 90 && me().onGround) {
                go((int) n.x(), (int) n.y() + 4, 6);
                return;
            }
        }
        if (now >= oreAt || ore != null && !wanted.test(run.world().mat(ore[0], ore[1]))) {
            ore = nearestCell(wanted, LOOK);
            oreAt = now + 30;
        }
        if (ore != null) {
            dig(ore[0], ore[1]);
            return;
        }
        if (vein == null || far(vein.x(), vein.y()) < 60 || now - veinSince > 60 * 90) {
            if (vein != null) {
                empty.add(vein);
            }
            vein = nearestVein(Materials.id(want));
            veinSince = now;
        }
        if (vein != null) {
            go(vein.x(), vein.y() - 4, 12);
            return;
        }
        for (Marker m : run.markers()) {
            if (m.type().equals("vein")) {
                go(m.x(), m.y(), 12);
                return;
            }
        }
        empty.clear();
    }

    private Place nearestVein(String mat) {
        Place best = null;
        float least = Float.MAX_VALUE;
        for (Place p : run.layout().places(Place.Type.VEIN)) {
            // The way down is easy and the way up is not.
            float d = far(p.x(), p.y()) + (p.y() < me().footY() - 100 ? 400 : 0);
            if (p.ref().equals(mat) && d < least && !empty.contains(p)) {
                least = d;
                best = p;
            }
        }
        return best;
    }

    private int[] nearestCell(IntPredicate wanted, int reach) {
        Body b = me();
        CellWorld world = run.world();
        int cx = (int) b.centerX();
        int cy = (int) b.centerY();
        int[] best = null;
        float least = Float.MAX_VALUE;
        for (int dy = -reach; dy <= reach; dy += 2) {
            for (int dx = -reach; dx <= reach; dx += 2) {
                float d = (float) Math.sqrt(dx * dx + dy * dy) + (dy < -20 ? 30 : 0);
                if (d < least && wanted.test(world.mat(cx + dx, cy + dy))) {
                    least = d;
                    best = new int[] {cx + dx, cy + dy};
                }
            }
        }
        return best;
    }

    private void dig(int x, int y) {
        Body b = me();
        float dx = x - b.centerX();
        float dy = y - b.centerY();
        if (Math.sqrt(dx * dx + dy * dy) > REACH) {
            go(x, y + 6, 0);
            return;
        }
        look(x, y);
        int mat = run.world().mat(x, y);
        int cryo = slotOf("wpn.cryo_lance");
        if (mat == Mat.EMBER && cryo >= 0) {
            // Quench first, from a little further off.
            select(cryo);
            buttons |= PlayerInput.FIRE;
            return;
        }
        // Dry blastspar gets hot under the bit: pulse.
        float heat = run.player().drillHeat();
        cooling = cooling ? heat > 0.05f : heat > 0.55f;
        if (!cooling) {
            buttons |= PlayerInput.DRILL;
        }
        if (dy < -8 && run.player().fuel() > 0.3f) {
            buttons |= PlayerInput.JUMP;
        }
    }

    private void pour() {
        Prop vessel = prop("prop.crucible");
        int missing = run.mission().target() - run.mission().done();
        int gold = run.bag().count("res.gold");
        boolean enough = gold * 8 >= missing || run.bag().used() >= run.bag().capacity() - 4;
        if (enough || gold > 0 && far(vessel.x(), vessel.y()) < 80) {
            if (go(vessel.x() - 34, vessel.y(), 8) || focused("prop.crucible")) {
                press();
            }
            return;
        }
        collect("res.gold");
    }

    private void boil() {
        Prop next = null;
        for (Prop p : run.props()) {
            if (p.type().equals("prop.boiler") && !"open".equals(p.state())
                    && (next == null || "work".equals(p.state()) || far(p.x(), p.y()) < far(next.x(), next.y()))) {
                next = p;
            }
        }
        if (next == null) {
            return;
        }
        String asks = next.prompt() == null ? "" : next.prompt();
        boolean hungry = asks.startsWith("Put in coal");
        String fuel = run.spec().tier() > 2 ? "res.iron" : "res.coal";
        if (hungry && run.bag().count(fuel) < missing(next.prompt()) * (run.spec().tier() > 2 ? 2 : 1)) {
            collect(fuel);
            return;
        }
        if (next.state().equals("broken")) {
            if (go(next.x() - 26, next.y(), 6)) {
                look(next.x(), next.y() - 14);
                buttons |= PlayerInput.DRILL;
            }
            return;
        }
        PlayerView p = run.player();
        if (asks.startsWith("Needs water") && "tool.siphon".equals(p.utility())) {
            fetchWater(next);
            return;
        }
        holdX = next.state().equals("work") ? next.x() : 0;
        if (go(next.x() - 24, next.y(), 8) && next.prompt() != null) {
            press();
        }
    }

    private static int missing(String prompt) {
        return Integer.parseInt(prompt.replaceAll("\\D", ""));
    }

    private void fetchWater(Prop boiler) {
        PlayerView p = run.player();
        pouring = p.utilityAmount() > 0 && (pouring || p.utilityAmount() >= 380);
        if (pouring) {
            sucking = false;
            if (go(boiler.x() - 34, boiler.y(), 8)) {
                look(boiler.x(), boiler.y() - 30);
                buttons |= PlayerInput.UTILITY;
            }
            return;
        }
        if (now >= oreAt || ore == null || run.world().mat(ore[0], ore[1]) != Mat.WATER) {
            ore = nearestCell(m -> m == Mat.WATER, LOOK);
            oreAt = now + 20;
        }
        if (ore == null) {
            // It condenses by itself while somebody stands there.
            pouring = p.utilityAmount() > 0;
            go(boiler.x() - 24, boiler.y(), 8);
            return;
        }
        if (far(ore[0], ore[1]) < 44 && clear(ore[0], ore[1])) {
            look(ore[0], ore[1]);
            buttons |= PlayerInput.UTILITY;
            sucking = true;
        } else {
            sucking = false;
            go(ore[0], ore[1], 0);
        }
    }

    private void huntTheQueen() {
        EnemyView queen = null;
        for (EnemyView e : run.enemies()) {
            queen = e.type().equals("boss.mother_furnace") ? e : queen;
        }
        // A staged scene may have no arena and no gates.
        Place arena = run.layout().places(Place.Type.BOSS_ARENA).stream().findFirst().orElse(null);
        if (arena == null) {
            if (queen == null) {
                return;
            }
            arena = new Place(Place.Type.BOSS_ARENA, "", 4, (int) queen.body().centerX(), (int) queen.body().footY(), 380, 200);
        }
        GateView escape = run.gates().stream().filter(g -> !g.id().equals("gate.base") && !g.dead())
                .max(Comparator.comparingInt(GateView::y)).orElse(null);
        int fuel = 2 * (int) Math.ceil(run.stats().get(Stat.GATE_FUEL));
        boolean ready = escape == null || escape.powered() || run.bag().count("res.iron") >= fuel;
        if (queen == null && escape != null && (run.level() < 7 || !ready) && now < 60 * 60 * 8) {
            // Not with bare hands, and not without fuel for the way out.
            collect(me().footY() < 1700 ? "res.iron" : "res.gold");
            return;
        }
        if (queen == null && ready && escape != null && !escape.powered()) {
            if (go(escape.x(), escape.y(), 10) && now % 30 == 0) {
                ((Run) run).command(new Command.FuelGate(escape.id(), "res.iron"));
            }
            return;
        }
        if (queen == null) {
            go(arena.x() - 100, arena.y(), 10);
            return;
        }
        // Round about 110 px away, and off the floor when she is close or it burns.
        float dx = me().centerX() - queen.body().centerX();
        float away = Math.abs(dx);
        int side = dx < 0 ? -1 : 1;
        if (away > 230 || Math.abs(me().footY() - arena.y()) > 130) {
            go((int) queen.body().centerX() + side * 110, arena.y(), 10);
            if (Math.abs(me().footY() - arena.y()) < 30) {
                // Leave the floor whole: there is nothing good under it.
                buttons &= ~PlayerInput.DRILL;
            }
            return;
        }
        if (!clear(queen.body().centerX(), queen.body().centerY())) {
            // Rock between them helps nobody: through it, or round to where there is room in her arena.
            int half = arena.w() / 2 - 30;
            int at = Math.clamp((int) queen.body().centerX() + side * 80, arena.x() - half, arena.x() + half);
            go(at, arena.y() - 10, 10);
            return;
        }
        boolean wall = Math.abs(me().centerX() + side * 40 - arena.x()) > arena.w() / 2f - 20;
        if (wall && away < 90) {
            // Over her head to the other side.
            over = now + 70;
        }
        if (now < over || away < 90) {
            buttons |= side < 0 == now >= over ? PlayerInput.LEFT : PlayerInput.RIGHT;
        } else if (away > 140) {
            buttons |= side < 0 ? PlayerInput.RIGHT : PlayerInput.LEFT;
        }
        boolean burns = hot(me().centerX(), me().footY() + 4) || hot(me().centerX() + side * -8, me().footY() + 2);
        if (burns || now < over || away < 90 || !me().onGround && run.player().fuel() > 0.5f) {
            buttons |= PlayerInput.JUMP;
        }
    }

    private boolean hot(float x, float y) {
        for (int k = 0; k < 24; k += 4) {
            int m = run.world().mat((int) x, (int) y + k);
            if (Materials.is(m, Materials.HOT) || m == Mat.ACID) {
                return true;
            }
            if (Materials.blocks(m)) {
                return false;
            }
        }
        return false;
    }

    // ---- the way home

    private boolean atBase() {
        return run.layout().inBase(me().centerX(), me().footY());
    }

    private void bank() {
        if (atBase()) {
            go(run.layout().baseX() + 31, run.layout().groundY(), 3);
        } else {
            climb();
        }
    }

    private void goHome() {
        if (!atBase()) {
            climb();
            return;
        }
        if (go(run.layout().baseX() + 168, run.layout().groundY(), 8)) {
            press();
        }
    }

    /** By gate if that is quicker, even if somebody has to crank it. */
    private void climb() {
        GateView there = exit == null ? null : gate(exit.id());
        if (now >= exitAt || there != null && there.dead()) {
            exit = bestGate();
            exitAt = now + 60 * 12;
            there = exit;
        }
        if (there == null) {
            go(run.layout().baseX() + 190, run.layout().groundY(), 10);
            return;
        }
        if (far(there.x(), there.y()) < 60 && !there.powered()) {
            holdX = there.x();
        }
        if (!there.powered() && run.phase() == RunPhase.OBJECTIVE && far(there.x(), there.y()) < 34 && now % 30 == 0) {
            int needed = (int) Math.ceil(run.stats().get(Stat.GATE_FUEL));
            String fuel = run.bag().count("res.coal") * 2 >= needed ? "res.coal" : run.bag().contents().entrySet().stream()
                    .filter(e -> e.getValue() >= needed).map(Map.Entry::getKey).findFirst().orElse(null);
            if (fuel != null) {
                ((Run) run).command(new Command.FuelGate(there.id(), fuel));
            }
        }
        if (go(there.x(), there.y(), 10) && there.powered()) {
            if (run.channel() == null && now % 20 == 0) {
                ((Run) run).command(new Command.Teleport(wayUp(there).id()));
            }
        } else if (far(there.x(), there.y()) < 24) {
            exitAt = now + 60 * 12;
        }
    }

    /** The base, or in a broken network the gate of the next layer up. */
    private GateView wayUp(GateView from) {
        boolean hops = Conditions.is(run.spec(), Conditions.BROKEN_GATES) && run.phase() == RunPhase.SURGE;
        return run.gates().stream().filter(g -> hops && g.powered() && g.y() < from.y() && !g.id().equals("gate.base"))
                .max(Comparator.comparingInt(GateView::y)).orElseGet(() -> gate("gate.base"));
    }

    private GateView gate(String id) {
        return run.gates().stream().filter(g -> g.id().equals(id)).findFirst().orElse(null);
    }

    private GateView bestGate() {
        Body b = me();
        GateView best = null;
        int homeX = run.layout().baseX() + 190;
        int homeY = run.layout().groundY();
        float least = paths.find(b.centerX(), b.footY(), homeX, homeY).isEmpty() ? Float.MAX_VALUE : paths.length(homeX, homeY);
        for (GateView g : run.gates()) {
            if (g.id().equals("gate.base") || g.dead() || g.y() > run.tideY() - 200 || far(g.x(), g.y()) > 1500) {
                continue;
            }
            if (paths.find(b.centerX(), b.footY(), g.x(), g.y()).isEmpty()) {
                continue;
            }
            float cost = paths.length(g.x(), g.y()) + (g.powered() ? 0 : 230);
            if (cost < least) {
                least = cost;
                best = g;
            }
        }
        return best;
    }

    private void holdTheBase() {
        holdX = run.siegeLeft() > 0 ? run.layout().baseX() + 150 : 0;
        if (run.siegeLeft() > 0) {
            for (Nugget n : run.nuggets()) {
                if (Math.abs(n.x() - holdX) < 45 && far(n.x(), n.y()) > 20) {
                    go((int) n.x(), run.layout().groundY(), 6);
                    return;
                }
            }
        }
        if (go(run.layout().baseX() + 168, run.layout().groundY(), 8) && run.siegeLeft() == 0) {
            press();
        }
    }

    // ---- hands and feet

    private Prop prop(String type) {
        return run.props().stream().filter(p -> p.type().equals(type)).findFirst().orElseThrow();
    }

    private boolean focused(String type) {
        return run.focus() != null && run.focus().type().equals(type);
    }

    /** A press must let go again. */
    private void press() {
        if (now % 10 < 2) {
            buttons |= PlayerInput.INTERACT;
        }
    }

    private void look(float x, float y) {
        aimX = x;
        aimY = y;
    }

    private float far(float x, float y) {
        float dx = x - me().centerX();
        float dy = y - me().centerY();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private boolean clear(float x, float y) {
        float sx = me().centerX();
        float sy = me().centerY() - 2;
        float d = Math.max(1, (float) Math.sqrt((x - sx) * (x - sx) + (y - sy) * (y - sy)));
        for (float t = 4; t < d - 3; t += 2) {
            if (Materials.blocks(run.world().mat((int) (sx + (x - sx) * t / d), (int) (sy + (y - sy) * t / d)))) {
                return false;
            }
        }
        return true;
    }

    private int slotOf(String weapon) {
        List<PlayerView.WeaponView> all = run.player().weapons();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i) != null && all.get(i).id().equals(weapon)) {
                return i;
            }
        }
        return -1;
    }

    private void select(int slot) {
        if (run.player().weaponSlot() != slot) {
            ((Run) run).command(new Command.SelectWeapon(slot));
        }
    }

    private void fight() {
        EnemyView best = null;
        float least = SIGHT;
        for (EnemyView e : run.enemies()) {
            Body b = e.body();
            float d = far(b.centerX(), b.centerY());
            boolean grazing = e.type().equals("enm.lodeback") && e.health01() == 1 && d > 60;
            // A glutton is worth a shot in passing, not a chase.
            boolean gone = e.type().equals("enm.glutton") && d > 130;
            if (d < least && !grazing && !gone && clear(b.centerX(), b.centerY())) {
                least = d;
                best = e;
            }
        }
        boolean busy = (buttons & (PlayerInput.DRILL | PlayerInput.UTILITY)) != 0;
        if (best == null || busy && least > 80 || sucking && least > 60) {
            return;
        }
        // The slot that is not the lance, unless that is all there is or a queen wants quenching.
        int cryo = slotOf("wpn.cryo_lance");
        boolean queen = best.type().equals("boss.mother_furnace") && best.variant() == 0 && least < 105;
        if (cryo >= 0) {
            select(queen ? cryo : 1 - cryo);
        }
        Body b = best.body();
        float lead = least / 520;
        look(b.centerX() + b.vx * lead, b.centerY() + b.vy * lead);
        buttons &= ~(PlayerInput.DRILL | PlayerInput.UTILITY);
        buttons |= PlayerInput.FIRE;
    }

    /** Out of the reach of teeth: up, and away from where most of them are, but not away from what has to be held. */
    private void evade() {
        Body b = me();
        float pull = 0;
        int close = 0;
        for (EnemyView e : run.enemies()) {
            float dx = b.centerX() - e.body().centerX();
            float dy = e.body().centerY() - b.centerY();
            if (e.type().startsWith("boss.")) {
                continue;
            }
            if (Math.abs(dx) < 46 && dy > -24 && dy < 40) {
                close++;
                pull += Math.signum(dx) * (50 - Math.abs(dx));
            }
        }
        // Not for ever: a swarm that never ends would keep it from its work.
        // Out of the besieged base the charge stands still, so there the way back comes first.
        int hops = run.phase() == RunPhase.SIEGE && !atBase() ? 40 : 220;
        if (close == 0 || now % 360 > hops || (buttons & PlayerInput.INTERACT) != 0) {
            return;
        }
        if (close > 1 || run.player().health() < 60) {
            buttons &= ~PlayerInput.DRILL;
            float fuel = run.player().fuel();
            if (b.onGround ? fuel > 0.4f : fuel > 0.02f && b.vy > -40) {
                buttons |= PlayerInput.JUMP;
            }
            float slack = b.centerX() - holdX;
            int side = holdX > 0 && Math.abs(slack) > 26 ? (slack > 0 ? -1 : 1) : pull < 0 ? -1 : 1;
            buttons = buttons & ~(PlayerInput.LEFT | PlayerInput.RIGHT) | (side < 0 ? PlayerInput.LEFT : PlayerInput.RIGHT);
        }
    }

    /** Falling towards lava: up and to the side that has a floor. */
    private void shunLava() {
        Body b = me();
        if (b.vy < -30 || !hot(b.centerX(), b.footY() + 2) && !hot(b.centerX(), b.footY() + 24)) {
            return;
        }
        buttons |= PlayerInput.JUMP;
        for (int d = 10; d < 90; d += 6) {
            for (int side = -1; side <= 1; side += 2) {
                // Not over the edge of the base while it is held.
                if (holdX > 0 && atBase() && Math.abs(b.centerX() + side * d - holdX) > 50) {
                    continue;
                }
                if (!hot(b.centerX() + side * d, b.footY() + 2) && !hot(b.centerX() + side * d, b.footY() + 24)) {
                    buttons = buttons & ~(PlayerInput.LEFT | PlayerInput.RIGHT) | (side < 0 ? PlayerInput.LEFT : PlayerInput.RIGHT);
                    return;
                }
            }
        }
    }

    /** Moves towards a place, digging where that is the way. True once there. */
    private boolean go(int x, int footY, int close) {
        Body b = me();
        if (Math.abs(b.centerX() - x) <= close && Math.abs(b.footY() - footY) <= 12) {
            way.clear();
            return true;
        }
        if (now < nudgeUntil) {
            wriggle();
            return false;
        }
        if (now - wasAt > 90) {
            if (Math.abs(b.centerX() - wasX) + Math.abs(b.footY() - wasY) < 6 && !resting) {
                nudges++;
                nudgeUntil = now + 40;
                planAt = 0;
            }
            wasX = b.centerX();
            wasY = b.footY();
            wasAt = now;
        }
        if (now >= planAt || Math.abs(x - goalX) + Math.abs(footY - goalY) > 16) {
            goalX = x;
            goalY = footY;
            way = paths.find(b.centerX(), b.footY(), x, footY);
            planAt = now + 120;
        }
        int seen = 0;
        int near = 0;
        for (int[] n : way) {
            seen++;
            if (Math.abs(n[0] - b.centerX()) <= 6 && Math.abs(n[1] - b.footY()) <= 9) {
                near = seen;
            }
            if (seen > 6) {
                break;
            }
        }
        for (int i = 0; i < near && way.size() > 1; i++) {
            way.removeFirst();
        }
        int[] to = way.isEmpty() ? new int[] {x, footY} : way.peekFirst();
        walk(to[0], to[1]);
        return false;
    }

    private void walk(int x, int footY) {
        Body b = me();
        float dx = x - b.centerX();
        float dy = footY - b.footY();
        float fuel = run.player().fuel();
        if (resting) {
            resting = !(b.onGround && fuel > 0.95f) && dy < 4;
        } else if (!b.onGround && dy < -4 && fuel < 0.4f) {
            resting = true;
            restSide = wallSide();
        }
        if (resting) {
            if (!b.onGround) {
                buttons |= restSide < 0 ? PlayerInput.LEFT : PlayerInput.RIGHT;
                buttons |= PlayerInput.DRILL | (fuel > 0.05f && b.vy > 0 ? PlayerInput.JUMP : 0);
                look(b.centerX() + restSide * 28, b.centerY() + 1);
            }
            return;
        }
        if (dx > 2) {
            buttons |= PlayerInput.RIGHT;
        } else if (dx < -2) {
            buttons |= PlayerInput.LEFT;
        }
        if (dy < -5) {
            buttons |= PlayerInput.JUMP;
        }
        // Dig if the next square or the one between is not open.
        if (rock(x, footY) || Math.abs(dx) > 5 && rock((int) (b.centerX() + Math.signum(dx) * 8), (int) b.footY())
                || dy < -5 && rock((int) b.centerX(), (int) b.footY() - 8)
                || dy > 5 && rock((int) b.centerX(), (int) b.footY() + 8)) {
            buttons |= PlayerInput.DRILL;
            if (Math.abs(dy) > 5) {
                look(b.centerX() + Math.clamp(dx, -8, 8), b.centerY() + Math.signum(dy) * 30);
            } else {
                look(b.centerX() + Math.signum(dx) * 30, b.centerY());
            }
        }
    }

    private boolean rock(int x, int footY) {
        for (int y = footY - 15; y < footY; y += 2) {
            for (int px = x - 4; px < x + 4; px += 2) {
                int c = run.world().get(px, y);
                if (Materials.blocks(Cell.mat(c)) && Cell.mat(c) != Mat.BEDROCK) {
                    return true;
                }
            }
        }
        return false;
    }

    private int wallSide() {
        Body b = me();
        for (int d = 5; d < 60; d += 3) {
            for (int side = -1; side <= 1; side += 2) {
                if (Materials.blocks(run.world().mat((int) b.centerX() + side * d, (int) b.centerY()))) {
                    return side;
                }
            }
        }
        return 1;
    }

    /** Stuck on something: dig all round and hop. */
    private void wriggle() {
        double turn = now * 0.16 + nudges;
        look(me().centerX() + 30 * (float) StrictMath.cos(turn), me().centerY() + 30 * (float) StrictMath.sin(turn));
        // While it holds the base, back to its post: a second to the other side would carry it over the edge.
        boolean left = holdX > 0 && atBase() ? me().centerX() > holdX : nudges % 2 == 0;
        buttons |= PlayerInput.DRILL | (now % 40 < 20 ? PlayerInput.JUMP : 0) | (left ? PlayerInput.LEFT : PlayerInput.RIGHT);
    }
}
