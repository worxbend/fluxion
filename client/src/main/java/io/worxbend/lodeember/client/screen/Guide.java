package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Leads through the first expedition, game-design.md 17.1: one step at a time, what to do, how far along it is and where to
 * go. It only looks on; whoever knows better runs ahead and the guide catches up.
 */
final class Guide {
    /** Hints that say the same as a step. */
    static final Set<String> TEACHES = Set.of("hint.move", "hint.drill", "hint.ore", "hint.shoot", "hint.gate", "hint.bag",
            "hint.wake", "hint.siege");
    /** What the ores do: too much at once before the first ore is in the bag. */
    private static final Set<String> LATER = Set.of("hint.coal", "hint.gold", "hint.blastspar", "hint.rimeglass", "hint.ember");
    private static final int POCKET = 40;
    private static final int KILLS = 3;
    private static final int LOOK_EVERY = 6;
    private static final int WAVES = 3;
    private static final String GLUTTON = "enm.glutton";
    /** Ticks the word about fighting stays at most, and px from a gate at which the gate matters more. */
    private static final int FIGHT = 12 * 60;
    private static final int AT_GATE = 60;
    /** px at which a chest is pointed out, and at which it is forgotten again. */
    private static final int CHEST_SEEN = 200;
    private static final int CHEST_LOST = 260;

    /**
     * @param done true when there is nothing left to do here
     * @param proof true when it has been done, so that everything before it needs no word either
     * @param share how much is done, 0 to 1, or null if that cannot be said
     */
    record Step(String title, Supplier<String> says, BooleanSupplier done, BooleanSupplier proof, Supplier<Float> share, Supplier<Marker> where) {
        String text() {
            return says.get();
        }
    }

    private final RunView run;
    private final List<Step> steps = new ArrayList<>();
    private final Step fight = new Step("Defend yourself", () -> "They heard you. {FIRE} fires where you point. Keep moving", () -> false, () -> false,
            () -> killed() / (float) KILLS, () -> null);
    private final Step chest = new Step("A chest", () -> "Take one of three: ore, a card or a rest. {INTERACT} opens it", () -> false, () -> false, null,
            this::chestMarker);
    /** The closed chest nearby, or null. */
    private Prop found;
    private int at;
    private int sinceStep = 1000;
    private long tick;
    private int kills;
    private int fought;
    /** The longest charge of the Ascender seen, to tell how much of it is over. */
    private float charge;
    private int dug;
    private float flown;
    private float lastY = Float.NaN;
    private boolean powered;
    private boolean banked;
    private boolean bought;
    private boolean spent;
    private final Step pocket;

    Guide(RunView run) {
        this.run = run;
        if (Goals.affordable(run.profile()) != null) {
            // Somebody who died with a full Vault: first the purchase, then the mountain.
            before("Spend it", this::offer, () -> bought || Goals.affordable(run.profile()) == null || depth() > 50, () -> bought, this::shop);
        }
        add("Try your legs", "{LEFT} {RIGHT} walk. {JUMP} jumps: hold it to fly", () -> flown >= 40, () -> flown / 40, () -> null);
        add("Into the mountain", "The shaft is beside the base. Drop in, and hold {JUMP} to brake", () -> depth() > 50, null,
                () -> new Marker("guide", run.layout().shaftX(), run.layout().groundY()));
        add("Drill", "Hold {DRILL} and point at the rock. You can dig anywhere", () -> dug >= 150, () -> dug / 150f, () -> null);
        add("Fill your pockets", "Iron glints. Drill it and walk over the nuggets. Bring together " + POCKET + " ore",
                () -> banked || powered || run.bag().used() >= POCKET, () -> run.bag().used() / (float) POCKET, () -> marker("objective"));
        pocket = steps.getLast();
        add("Wake a gate", "Gates take you home. The guild pays for the first one: {INTERACT} wakes it", () -> powered || banked,
                null, () -> gate(false));
        add("Take it home", "{INTERACT} at the gate, choose the base, then step on the Vault pad. Until then death takes it all", () -> banked,
                null, () -> home() ? prop("prop.vault_pad") : gate(true));
        before("Spend it", this::offer, () -> spent || Goals.affordable(run.profile()) == null || depth() > 50, () -> spent, this::shop);
        add("Finish the quota", "Go back down for the rest. The last piece wakes the Deep, so know your way home", () -> false,
                () -> run.mission().progress01(), this::rest);
        after("Get out", "Lava climbs after you. Gates only crank now: stay close to one, or fly up the shaft",
                () -> home() && run.phase() == RunPhase.SURGE || run.phase() == RunPhase.SIEGE, () -> null);
        after("Start the Ascender", "{INTERACT} at the tall machine on the right. It needs time to charge",
                () -> run.phase() == RunPhase.SIEGE, () -> prop("prop.ascender"));
        BooleanSupplier held = () -> run.phase() == RunPhase.SIEGE && run.siegeLeft() == 0;
        steps.add(new Step("Hold the base", () -> "Wave " + wave() + " of " + WAVES + ". Stay at the base until the Ascender is ready", held, held,
                this::held, () -> null));
        after("Board it", "{INTERACT} at the Ascender. Everything in your bag comes along", () -> run.phase().ended(),
                () -> prop("prop.ascender"));
    }

    /** A step of the time before the Deep wakes; once it is awake, nobody needs it any more. */
    private void add(String title, String text, BooleanSupplier done, Supplier<Float> share, Supplier<Marker> where) {
        BooleanSupplier over = () -> done.getAsBoolean() || awake();
        steps.add(new Step(title, () -> text, over, over, share, where));
    }

    /** A purchase: a step that can be skipped without having been taken. */
    private void before(String title, Supplier<String> says, BooleanSupplier done, BooleanSupplier proof, Supplier<Marker> where) {
        steps.add(new Step(title, says, () -> done.getAsBoolean() || awake(), proof, null, where));
    }

    private void after(String title, String text, BooleanSupplier done, Supplier<Marker> where) {
        steps.add(new Step(title, () -> text, done, done, null, where));
    }

    private boolean awake() {
        return run.phase() == RunPhase.SURGE || run.phase() == RunPhase.SIEGE;
    }

    private String offer() {
        String offer = Goals.offer(run.profile());
        return offer == null ? "Upgrades last for good" : offer + ". {INTERACT} there. It lasts for good";
    }

    private Marker shop() {
        BuildingDef d = Goals.affordable(run.profile());
        return d == null ? null : prop(d.id());
    }

    /** Hints not to show now: those a step gives anyway, and what is too early. */
    Set<String> silent() {
        if (at >= steps.indexOf(pocket)) {
            return TEACHES;
        }
        Set<String> all = new HashSet<>(TEACHES);
        all.addAll(LATER);
        return all;
    }

    List<Step> steps() {
        List<Step> all = new ArrayList<>(steps);
        all.add(fight);
        all.add(chest);
        return all;
    }

    void event(GameEvent event) {
        switch (event) {
            case GameEvent.Dug d -> dug += d.cells();
            // A glutton is a prize: it teaches nothing about fighting.
            case GameEvent.EnemyKilled k -> kills += k.type().equals(GLUTTON) ? 0 : 1;
            case GameEvent.GatePowered _ -> {
                powered = true;
                fought = FIGHT;
            }
            case GameEvent.Banked _ -> banked = true;
            case GameEvent.Acquired a -> {
                bought |= !a.id().startsWith("up.");
                spent |= banked && !a.id().startsWith("up.");
            }
            default -> { }
        }
    }

    /** Once per tick of the run. True when a step was just done. */
    boolean tick() {
        tick++;
        sinceStep++;
        fought += now() == fight ? 1 : 0;
        charge = run.phase() == RunPhase.SIEGE ? Math.max(charge, run.siegeLeft()) : 0;
        Body b = run.player().body();
        if (!Float.isNaN(lastY) && !b.onGround && b.y < lastY && run.player().anim().equals("fly")) {
            flown += lastY - b.y;
        }
        lastY = b.y;
        if (tick % LOOK_EVERY != 0) {
            return false;
        }
        found = chest();
        int was = at;
        // Whoever has done a later step knows the ones before it.
        for (int i = steps.size() - 1; i >= at; i--) {
            if (steps.get(i).proof().getAsBoolean()) {
                at = i + 1;
            }
        }
        while (at < steps.size() && steps.get(at).done().getAsBoolean()) {
            at++;
        }
        if (at != was) {
            sinceStep = 0;
        }
        return at != was;
    }

    /** What to do now, or null when there is nothing left to teach. */
    Step now() {
        if (at >= steps.size()) {
            return null;
        }
        if (home() || run.phase() != RunPhase.OBJECTIVE) {
            return steps.get(at);
        }
        boolean teach = kills < KILLS && fought < FIGHT;
        boolean near = (teach || found != null) && enemyNear();
        return near && teach && !atGate() ? fight : !near && found != null ? chest : steps.get(at);
    }

    /** For example "3/12"; fights and chests come when they come and have no number. */
    String count() {
        Step now = now();
        return now == fight || now == chest ? "" : at + 1 + "/" + steps.size();
    }

    int sinceStep() {
        return sinceStep;
    }

    private boolean atGate() {
        Body b = run.player().body();
        for (GateView g : run.gates()) {
            if (!g.dead() && Math.hypot(g.x() - b.centerX(), g.y() - b.footY()) < AT_GATE) {
                return true;
            }
        }
        return false;
    }

    /** How much of the siege is over, 0 to 1. */
    private float held() {
        return charge == 0 ? 0 : 1 - run.siegeLeft() / charge;
    }

    private int wave() {
        return Math.min(WAVES, 1 + (int) (held() * WAVES));
    }

    private int killed() {
        return kills;
    }

    private boolean home() {
        return run.layout().inBase(run.player().body().centerX(), run.player().body().footY());
    }

    private int depth() {
        return Math.round(run.player().body().footY()) - run.layout().groundY();
    }

    private boolean enemyNear() {
        Body b = run.player().body();
        for (EnemyView e : run.enemies()) {
            // A glutton is a prize and no danger.
            if (!e.type().equals(GLUTTON) && Math.abs(e.body().centerX() - b.centerX()) < 200 && Math.abs(e.body().centerY() - b.centerY()) < 120) {
                return true;
            }
        }
        return false;
    }

    /** The nearest chest still shut. One that is pointed out already may be a little further away. */
    private Prop chest() {
        Body b = run.player().body();
        Prop best = null;
        double least = Double.MAX_VALUE;
        for (Prop p : run.props()) {
            if (p.type().equals("poi.cache") && p.prompt() != null) {
                double d = Math.hypot(p.x() - b.centerX(), p.y() - b.centerY());
                if (d < least && d < (found != null && found.id() == p.id() ? CHEST_LOST : CHEST_SEEN)) {
                    least = d;
                    best = p;
                }
            }
        }
        return best;
    }

    private Marker chestMarker() {
        return found == null ? null : new Marker("guide", found.x(), found.y() - found.h());
    }

    private Marker marker(String type) {
        return run.markers().stream().filter(m -> m.type().equals(type)).findFirst().orElse(null);
    }

    private Marker prop(String type) {
        for (Prop p : run.props()) {
            if (p.type().equals(type)) {
                return new Marker("guide", p.x(), p.y() - p.h());
            }
        }
        return null;
    }

    /** The nearest gate down there, one with power or one without. */
    private Marker gate(boolean withPower) {
        Body b = run.player().body();
        GateView best = null;
        double least = Double.MAX_VALUE;
        for (GateView g : run.gates()) {
            double d = Math.hypot(g.x() - b.centerX(), g.y() - b.centerY());
            if (!g.id().equals("gate.base") && !g.dead() && g.powered() == withPower && d < least) {
                least = d;
                best = g;
            }
        }
        return best == null ? null : new Marker("guide", best.x(), best.y() - 30);
    }

    /** Down again: by gate if one has power, else by the shaft; then to the ore. */
    private Marker rest() {
        if (!home()) {
            return marker("objective");
        }
        for (GateView g : run.gates()) {
            if (g.id().equals("gate.base") && gate(true) != null) {
                return new Marker("guide", g.x(), g.y() - 60);
            }
        }
        return new Marker("guide", run.layout().shaftX(), run.layout().groundY());
    }
}
