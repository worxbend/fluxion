package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.build.StructureDef;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The tips of game-design.md section 17, one at a time. A tip shows while it applies and for a few seconds after, until
 * the player has done it once; then it goes to the profile and never comes back.
 */
final class Hints {
    /** Ticks a tip stays after its reason has gone. */
    private static final int LINGER = 240;
    /** Ticks a tip has in one run. Who has not followed it by then has read it, and others wait behind it. */
    private static final int AIRTIME = 15 * 60;
    private static final int LOOK_EVERY = 15;
    /** What to do with the rock and the bag: no word of it once the Deep is awake, when it would lead down into the lava. */
    private static final Set<String> CALM = Set.of("hint.ore", "hint.coal", "hint.gold", "hint.blastspar", "hint.rimeglass", "hint.ember",
            "hint.drill", "hint.bag", "hint.build", "hint.satchel");
    /** What one ore does: said briefly, twice in a run, and never in a fight. */
    private static final Set<String> BRIEF = Set.of("hint.ore", "hint.coal", "hint.gold", "hint.blastspar", "hint.rimeglass", "hint.ember");
    private static final int BRIEF_TICKS = 5 * 60;
    private static final int BRIEF_TIMES = 2;
    /** Ticks before a brief one may come a second time. */
    private static final int BRIEF_REST = 20 * 60;
    /** Ticks in one place, with nothing to wait for, after which somebody may be stuck. */
    private static final int STUCK = 40 * 60;
    private static final int ORE_REACH = 80;
    private static final int SITE = 170;

    /** What a boiler waits for. */
    enum Want { COAL, WATER, FIRE, COMPANY, NOTHING }

    private final class Hint {
        final String id;
        final Supplier<String> says;
        final BooleanSupplier when;
        final BooleanSupplier done;
        long wanted = -LINGER;
        boolean finished;
        int shown;
        /** For the brief ones: ticks in a row, how often, and when it went. */
        int streak;
        int times;
        long gone = -BRIEF_REST;

        Hint(String id, Supplier<String> says, BooleanSupplier when, BooleanSupplier done) {
            this.id = id;
            this.says = says;
            this.when = when;
            this.done = done;
        }

        boolean allowed() {
            if (CALM.contains(id) && run.phase() != RunPhase.OBJECTIVE) {
                return false;
            }
            if (id.equals("hint.recall") && waiting()) {
                return false;
            }
            return !BRIEF.contains(id) || !danger && (this == now ? streak < BRIEF_TICKS : times < BRIEF_TIMES && tick - gone >= BRIEF_REST);
        }
    }

    private final RunView run;
    private final Consumer<String> learned;
    private final List<Hint> hints = new ArrayList<>();
    private final Set<Integer> oreNear = new HashSet<>();
    private Set<String> silent = Set.of();
    private long tick;
    private float flown;
    private float lastY = Float.NaN;
    private int dug;
    private int coalBurnt;
    private boolean killed;
    private boolean gateFound;
    private boolean gatePowered;
    private boolean banked;
    private boolean built;
    private boolean spar;
    private boolean teleported;
    /** The nearest boiler and crucible within {@link #SITE}, or null. */
    private Prop boiler;
    private Prop crucible;
    private boolean coaled;
    private boolean watered;
    private boolean heldOut;
    private boolean liquidNear;
    /** What the tool on {UTILITY} held when last looked at, and its name. */
    private int held;
    private String tool;
    private boolean poured;
    private boolean goldPoured;
    private boolean thrown;
    private boolean blown;
    private float restX;
    private float restY;
    /** Ticks in one place without a reason to stay there. */
    private int still;
    private boolean danger;
    /** The one shown in this tick, or null. */
    private Hint now;

    /** @param learned gets the id of each tip the player has followed */
    Hints(RunView run, Consumer<String> learned) {
        this.run = run;
        this.learned = learned;
        // It is news and nothing to learn, so it is never done.
        add("hint.board", "You have won. Board the Ascender to be paid",
                () -> run.phase() == RunPhase.SIEGE && run.siegeLeft() == 0 && !home(), () -> false);
        add("hint.move", "{LEFT} {RIGHT} to walk, {JUMP} to jump, hold it to fly", () -> true, () -> flown >= 40);
        add("hint.wake", "Finishing this will wake the Deep. Know your nearest gate",
                () -> run.phase() == RunPhase.OBJECTIVE && run.mission().progress01() >= 0.8f, () -> run.phase() == RunPhase.SURGE);
        add("hint.siege", "Start the Ascender with {INTERACT} and hold the base", () -> run.phase() == RunPhase.SURGE && home(),
                () -> run.phase() == RunPhase.SIEGE || run.phase() == RunPhase.EXTRACTED);
        add("hint.shoot", "{FIRE} to fire", () -> enemyNear(), () -> killed);
        add("hint.boiler_coal", "A boiler wants coal first. {INTERACT} puts it in", () -> wants(boiler) == Want.COAL, () -> coaled);
        add("hint.siphon", "Hold {UTILITY} at water to fill the siphon, elsewhere to pour",
                () -> "tool.siphon".equals(run.player().utility()) && !home() && (held > 0 || liquidNear), () -> poured);
        add("hint.boiler_water", "Now water: pour it in, or dig it a channel", () -> wants(boiler) == Want.WATER, () -> watered);
        add("hint.boiler_hold", "Stay close until it holds. Drill it if it stalls", () -> wants(boiler) == Want.COMPANY, () -> heldOut);
        add("hint.pour", "Molten gold pays more here than thrown nuggets", () -> crucible != null && !crucible.state().equals("open"),
                () -> goldPoured);
        add("hint.satchel", "{UTILITY} throws a charge, once more sets it off",
                () -> "tool.satchel".equals(run.player().utility()) && run.player().utilityAmount() > 0 && !home(), () -> blown);
        add("hint.drill", "Hold {DRILL} to drill", () -> run.phase() != RunPhase.BRIEF && depth() > -60 && !home() || dug > 0, () -> dug >= 100);
        add("hint.ore", "Ore glints. Drill it, then walk over the nuggets", () -> oreNear.contains(Mat.IRON),
                () -> run.bag().contents().values().stream().mapToInt(Integer::intValue).sum() >= 5);
        hints.add(new Hint("hint.gate", () -> fuelled() ? "Feed it ore with {INTERACT}, or stand by and crank it. Cranking is loud"
                : "Stand by the gate to crank it. Cranking is loud", () -> gateFound && nearUnpowered(), () -> gatePowered));
        add("hint.bag", "Bag filling up. Loot is only safe at the Vault: take the gate home",
                () -> !home() && run.bag().used() >= 0.7f * run.bag().capacity(), () -> banked);
        add("hint.coal", "Coal burns. One spark sets the vein alight", () -> oreNear.contains(Mat.COAL),
                () -> carried("res.coal") >= 5 || coalBurnt >= 40);
        add("hint.gold", "Gold melts. It pays double if you siphon it", () -> oreNear.contains(Mat.GOLD), () -> carried("res.gold") >= 5);
        add("hint.blastspar", "Heat sets it off. Wet it, or tap the drill", () -> oreNear.contains(Mat.BLASTSPAR),
                () -> carried("res.blastspar") >= 5 || spar);
        add("hint.rimeglass", "Fire ruins it. Explosives do not", () -> oreNear.contains(Mat.RIMEGLASS), () -> carried("res.rimeglass") >= 5);
        add("hint.ember", "Too hot to drill. Quench it first", () -> oreNear.contains(Mat.EMBER), () -> carried("res.ember") >= 5);
        hints.add(new Hint("hint.recall", () -> "Stuck? Hold {RECALL} to recall. It costs " + recallCost(run.stats().get(Stat.RECALL_LOSS)) + " your bag",
                () -> run.phase() == RunPhase.OBJECTIVE && !home() && still > STUCK && !waiting(), () -> teleported));
        add("hint.build", "{BUILD} to build. Structures cost ore from your bag", this::canBuild, () -> built);
        for (Hint h : hints) {
            h.finished = run.profile().hintsDone().contains(h.id);
        }
    }

    /** All texts, for tests. */
    List<String> texts() {
        return hints.stream().map(h -> h.says.get()).toList();
    }

    private void add(String id, String text, BooleanSupplier when, BooleanSupplier done) {
        hints.add(new Hint(id, () -> text, when, done));
    }

    void event(GameEvent event) {
        switch (event) {
            case GameEvent.Dug d -> dug += d.cells();
            case GameEvent.EnemyKilled _ -> killed = true;
            case GameEvent.GateFound _ -> gateFound = true;
            case GameEvent.GatePowered _ -> gatePowered = true;
            case GameEvent.Banked _ -> banked = true;
            case GameEvent.StructureBuilt b -> built |= !b.type().startsWith("str.rampart");
            case GameEvent.Teleported _ -> teleported = true;
            case GameEvent.Exploded _ -> blown |= thrown;
            case GameEvent.Reaction r -> {
                coalBurnt += r.type() == CellEvents.Type.ORE_BURNT && r.mat() == Mat.COAL ? 1 : 0;
                spar |= r.type() == CellEvents.Type.FUSE_BLOWN;
            }
            default -> { }
        }
    }

    /** Once per tick of the run. */
    void tick() {
        tick++;
        if (now != null) {
            now.shown++;
            now.streak++;
        }
        look();
        Hint next = showing();
        if (next != now) {
            if (now != null) {
                now.gone = tick;
            }
            if (next != null) {
                next.streak = 0;
                next.times++;
            }
            now = next;
        }
    }

    private void look() {
        Body b = run.player().body();
        if (!Float.isNaN(lastY) && !b.onGround && b.y < lastY && run.player().anim().equals("fly")) {
            flown += lastY - b.y;
        }
        lastY = b.y;
        if (Math.abs(b.centerX() - restX) + Math.abs(b.centerY() - restY) > 40) {
            restX = b.centerX();
            restY = b.centerY();
            still = 0;
        } else if (!waiting()) {
            still++;
        }
        if (tick % LOOK_EVERY != 0) {
            return;
        }
        danger = enemyNear();
        lookForOre(b);
        lookAtSites(b);
        lookAtTool();
        for (Hint h : hints) {
            if (h.finished) {
                continue;
            }
            if (h.done.getAsBoolean()) {
                h.finished = true;
                learned.accept(h.id);
            } else if (h.when.getAsBoolean()) {
                h.wanted = tick;
            }
        }
    }

    /** Tips the guide already gives are followed, but not shown. */
    void leaveOut(Set<String> ids) {
        silent = ids;
    }

    /** The tip to show now, with keys as {@code {ACTION}}, or null. */
    String current() {
        return now == null || silent.contains(now.id) || !now.allowed() ? null : now.says.get();
    }

    private Hint showing() {
        for (Hint h : hints) {
            if (!h.finished && !silent.contains(h.id) && h.shown < AIRTIME && h.allowed() && tick - h.wanted < LINGER && h.wanted >= 0) {
                return h;
            }
        }
        return null;
    }

    /** "half" or "a quarter of", as {@code RECALL_LOSS} has it. */
    static String recallCost(float share) {
        return share >= 0.5f ? "half" : share == 0.25f ? "a quarter of" : Math.round(share * 100) + "% of";
    }

    /** Somebody who stands still because the work or a fight asks for it is not stuck. */
    private boolean waiting() {
        Channel c = run.channel();
        return danger || run.paused() || c != null && c.id().equals("crank") || unfinished(boiler) || unfinished(crucible);
    }

    private static boolean unfinished(Prop site) {
        return site != null && !site.state().equals("open");
    }

    /** Read from what it says and shows, as the player does. */
    static Want wants(Prop boiler) {
        if (boiler == null) {
            return Want.NOTHING;
        }
        return switch (boiler.state()) {
            case "work", "broken" -> Want.COMPANY;
            case "idle" -> boiler.prompt() == null || boiler.prompt().startsWith("Needs water") ? Want.WATER
                    : boiler.prompt().startsWith("Light") ? Want.FIRE : Want.COAL;
            default -> Want.NOTHING;
        };
    }

    private void lookAtSites(Body b) {
        Prop last = boiler;
        boiler = near(b, "prop.boiler");
        crucible = near(b, "prop.crucible");
        if (last != null && boiler != null && last.id() == boiler.id()) {
            Want before = wants(last);
            Want now = wants(boiler);
            coaled |= before == Want.COAL && now != Want.COAL;
            watered |= before == Want.WATER && (now == Want.FIRE || now == Want.COMPANY);
            heldOut |= before == Want.COMPANY && now == Want.NOTHING;
        }
    }

    private Prop near(Body b, String type) {
        Prop best = null;
        double least = SITE;
        for (Prop p : run.props()) {
            double d = p.type().equals(type) ? Math.hypot(p.x() - b.centerX(), p.y() - b.centerY()) : SITE;
            // One that is done has nothing more to say while another waits.
            if (d < least && (best == null || !p.state().equals("open") || best.state().equals("open"))) {
                least = d;
                best = p;
            }
        }
        return best;
    }

    private void lookAtTool() {
        String now = run.player().utility();
        int amount = run.player().utilityAmount();
        if (now != null && now.equals(tool) && amount < held) {
            if (now.equals("tool.siphon")) {
                poured = true;
                goldPoured |= crucible != null;
            } else {
                thrown = true;
            }
        }
        tool = now;
        held = amount;
    }

    private void lookForOre(Body b) {
        oreNear.clear();
        liquidNear = false;
        int cx = (int) b.centerX();
        int cy = (int) b.centerY();
        for (int dy = -ORE_REACH; dy <= ORE_REACH; dy += 5) {
            for (int dx = -ORE_REACH; dx <= ORE_REACH; dx += 5) {
                int x = cx + dx;
                int y = cy + dy;
                if (dx * dx + dy * dy <= ORE_REACH * ORE_REACH && x >= 0 && y >= 0 && x < run.world().w && y < run.world().h) {
                    int mat = run.world().mat(x, y);
                    oreNear.add(mat);
                    liquidNear |= mat == Mat.WATER || mat == Mat.MOLTEN_GOLD;
                }
            }
        }
    }

    private int depth() {
        return Math.round(run.player().body().footY()) - run.layout().groundY();
    }

    private boolean home() {
        return run.layout().inBase(run.player().body().centerX(), run.player().body().footY());
    }

    private int carried(String id) {
        return run.bag().count(id);
    }

    private boolean enemyNear() {
        Body b = run.player().body();
        for (EnemyView e : run.enemies()) {
            if (Math.abs(e.body().centerX() - b.centerX()) < 230 && Math.abs(e.body().centerY() - b.centerY()) < 130) {
                return true;
            }
        }
        return false;
    }

    /** Do gates take ore now? Not in a broken network, nor once the Deep is awake. */
    private boolean fuelled() {
        return run.phase() != RunPhase.SURGE && run.phase() != RunPhase.SIEGE && !Conditions.is(run.spec(), Conditions.BROKEN_GATES);
    }

    private boolean nearUnpowered() {
        Body b = run.player().body();
        for (GateView g : run.gates()) {
            if (!g.powered() && !g.dead() && Math.abs(g.x() - b.centerX()) < 200 && Math.abs(g.y() - b.footY()) < 120) {
                return true;
            }
        }
        return false;
    }

    private boolean canBuild() {
        int level = run.profile().level("bld.drafting");
        for (StructureDef d : StructureTypes.ALL.all()) {
            if (d.draftingLevel() > 0 && d.draftingLevel() <= level && d.cost().coveredBy(run.bag().contents())) {
                return true;
            }
        }
        return false;
    }
}
