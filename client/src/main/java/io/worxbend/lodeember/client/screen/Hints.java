package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.build.StructureDef;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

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
    private static final int ORE_REACH = 80;

    private final class Hint {
        final String id;
        final String text;
        final BooleanSupplier when;
        final BooleanSupplier done;
        long wanted = -LINGER;
        boolean finished;
        int shown;

        Hint(String id, String text, BooleanSupplier when, BooleanSupplier done) {
            this.id = id;
            this.text = text;
            this.when = when;
            this.done = done;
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
    private boolean bought;
    private boolean built;
    private boolean spar;
    private boolean teleported;
    private float restX;
    private float restY;
    private long restSince;

    /** @param learned gets the id of each tip the player has followed */
    Hints(RunView run, Consumer<String> learned) {
        this.run = run;
        this.learned = learned;
        add("hint.move", "{LEFT} {RIGHT} to walk, {JUMP} to jump, hold it to fly", () -> true, () -> flown >= 40);
        add("hint.wake", "Finishing this will wake the Deep. Know your nearest gate",
                () -> run.phase() == RunPhase.OBJECTIVE && run.mission().progress01() >= 0.8f, () -> run.phase() == RunPhase.SURGE);
        add("hint.siege", "Start the Ascender with {INTERACT} and hold the base", () -> run.phase() == RunPhase.SURGE && home(),
                () -> run.phase() == RunPhase.SIEGE || run.phase() == RunPhase.EXTRACTED);
        add("hint.shoot", "{FIRE} to fire", () -> enemyNear(), () -> killed);
        add("hint.drill", "Hold {DRILL} to drill", () -> run.phase() != RunPhase.BRIEF && depth() > -60 && !home() || dug > 0, () -> dug >= 100);
        add("hint.ore", "Ore glints. Drill it, then walk over the nuggets", () -> oreNear.contains(Mat.IRON),
                () -> run.bag().contents().values().stream().mapToInt(Integer::intValue).sum() >= 5);
        add("hint.gate", "Feed it ore with {INTERACT}, or stand by and crank it. Cranking is loud", () -> gateFound && nearUnpowered(), () -> gatePowered);
        add("hint.bag", "Bag filling up. Loot is only safe at the Vault: take the gate home",
                () -> run.bag().used() >= 0.7f * run.bag().capacity(), () -> banked);
        add("hint.upgrade", "Spend it now: {INTERACT} at a building. Upgrades work right away", () -> banked && home() && affordable(), () -> bought);
        add("hint.coal", "Coal burns. Keep fire away, or don't", () -> oreNear.contains(Mat.COAL),
                () -> carried("res.coal") >= 5 || coalBurnt >= 40);
        add("hint.gold", "Gold melts. Molten gold pays half again if you siphon it", () -> oreNear.contains(Mat.GOLD), () -> carried("res.gold") >= 5);
        add("hint.blastspar", "Heat sets it off. Wet it, or tap the drill", () -> oreNear.contains(Mat.BLASTSPAR),
                () -> carried("res.blastspar") >= 5 || spar);
        add("hint.rimeglass", "Fire ruins it. Explosives do not", () -> oreNear.contains(Mat.RIMEGLASS), () -> carried("res.rimeglass") >= 5);
        add("hint.ember", "Too hot to drill. Quench it first", () -> oreNear.contains(Mat.EMBER), () -> carried("res.ember") >= 5);
        add("hint.recall", "Stuck? Hold {RECALL} to recall. It costs half your bag",
                () -> run.phase() == RunPhase.OBJECTIVE && !home() && tick - restSince > 20 * 60, () -> teleported);
        add("hint.build", "{BUILD} to build. Structures cost ore from your bag", this::canBuild, () -> built);
        for (Hint h : hints) {
            h.finished = run.profile().hintsDone().contains(h.id);
        }
    }

    /** All texts, for tests. */
    List<String> texts() {
        return hints.stream().map(h -> h.text).toList();
    }

    private void add(String id, String text, BooleanSupplier when, BooleanSupplier done) {
        hints.add(new Hint(id, text, when, done));
    }

    void event(GameEvent event) {
        switch (event) {
            case GameEvent.Dug d -> dug += d.cells();
            case GameEvent.EnemyKilled _ -> killed = true;
            case GameEvent.GateFound _ -> gateFound = true;
            case GameEvent.GatePowered _ -> gatePowered = true;
            case GameEvent.Banked _ -> banked = true;
            case GameEvent.Acquired a -> bought |= !a.id().startsWith("up.");
            case GameEvent.StructureBuilt b -> built |= !b.type().startsWith("str.rampart");
            case GameEvent.Teleported _ -> teleported = true;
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
        Hint now = showing();
        if (now != null) {
            now.shown++;
        }
        Body b = run.player().body();
        if (!Float.isNaN(lastY) && !b.onGround && b.y < lastY && run.player().anim().equals("fly")) {
            flown += lastY - b.y;
        }
        lastY = b.y;
        if (Math.abs(b.centerX() - restX) + Math.abs(b.centerY() - restY) > 40) {
            restX = b.centerX();
            restY = b.centerY();
            restSince = tick;
        }
        if (tick % LOOK_EVERY != 0) {
            return;
        }
        lookForOre(b);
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
        Hint now = showing();
        return now == null ? null : now.text;
    }

    private Hint showing() {
        for (Hint h : hints) {
            if (!h.finished && !silent.contains(h.id) && h.shown < AIRTIME && tick - h.wanted < LINGER && h.wanted >= 0) {
                return h;
            }
        }
        return null;
    }

    private void lookForOre(Body b) {
        oreNear.clear();
        int cx = (int) b.centerX();
        int cy = (int) b.centerY();
        for (int dy = -ORE_REACH; dy <= ORE_REACH; dy += 5) {
            for (int dx = -ORE_REACH; dx <= ORE_REACH; dx += 5) {
                int x = cx + dx;
                int y = cy + dy;
                if (dx * dx + dy * dy <= ORE_REACH * ORE_REACH && x >= 0 && y >= 0 && x < run.world().w && y < run.world().h) {
                    oreNear.add(run.world().mat(x, y));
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

    private boolean nearUnpowered() {
        Body b = run.player().body();
        for (GateView g : run.gates()) {
            if (!g.powered() && !g.dead() && Math.abs(g.x() - b.centerX()) < 200 && Math.abs(g.y() - b.footY()) < 120) {
                return true;
            }
        }
        return false;
    }

    private boolean affordable() {
        for (BuildingDef d : Buildings.ALL.all()) {
            if (BuildingScreen.refusal(d, run.profile()) == null) {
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
