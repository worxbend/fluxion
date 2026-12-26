package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.meta.TaskTypes;
import io.worxbend.lodeember.core.meta.TaskTypes.TaskType;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** One or two short tasks at a time, so that something is always nearly done. None can be failed, and none has to be done. */
final class Tasks {
    /** Ticks before the next one comes, and how long a finished one still shows. */
    static final int WAIT = 8 * 60;
    private static final int SHOWN = 60;
    /** How far away a cache may be, and an enemy to count as a fight. */
    private static final int CACHE = 600;
    private static final int FIGHT = 200;
    /** Below this layer there is hardly any coal. */
    private static final int COAL = 2;
    /** Ticks between looks at whether a task still makes sense. */
    private static final int LOOK = 60;

    private static final class Slot {
        TaskType type;
        int done;
        /** Ticks until another may be drawn. */
        int wait;
        /** Where the player stood when it came. */
        float from;
        boolean finished;
    }

    private final Expedition run;
    private final Rng rng;
    private final List<Slot> slots = new ArrayList<>();
    private String last;
    private int drawn;
    private int finished;
    /** On the first expedition not before the first ore is safe. */
    private boolean open;

    Tasks(Expedition run) {
        this.run = run;
        rng = run.rng("tasks");
        open = !run.spec().firstRun();
        // Newcomers have the guide to follow as well.
        for (int i = 0; i < (run.spec().firstRun() ? 1 : TaskTypes.AT_ONCE); i++) {
            slots.add(new Slot());
        }
        var events = run.events();
        events.on(GameEvent.Banked.class, _ -> open = true);
        events.on(GameEvent.PickedUp.class, p -> {
            if (!p.resourceId().equals(LootSystem.GLIMMER)) {
                count("task.ore", p.units());
                count("task.coal", p.resourceId().equals("res.coal") ? p.units() : 0);
            }
        });
        events.on(GameEvent.EnemyKilled.class, _ -> count("task.kills", 1));
        events.on(GameEvent.Exploded.class, _ -> count("task.blast", 1));
        events.on(GameEvent.PlayerHurt.class, _ -> set("task.unhurt", 0));
        events.on(GameEvent.Cue.class, c -> {
            switch (c.id()) {
                case "sfx.cache_open" -> count("task.cache", 1);
                case "vfx.vein_done" -> count("task.vein", 1);
                default -> { }
            }
        });
    }

    private Slot slot(String id) {
        for (Slot s : slots) {
            if (s.type != null && !s.finished && s.type.id().equals(id)) {
                return s;
            }
        }
        return null;
    }

    private void count(String id, int n) {
        Slot s = slot(id);
        if (s != null) {
            s.done += n;
        }
    }

    private void set(String id, int n) {
        Slot s = slot(id);
        if (s != null) {
            s.done = n;
        }
    }

    void tick() {
        Slot fight = slot("task.unhurt");
        if (fight != null && fighting()) {
            fight.done++;
        }
        Slot depth = slot("task.depth");
        if (depth != null) {
            depth.done = Math.max(depth.done, Math.round(run.player().body().footY() - depth.from));
        }
        for (Slot s : slots) {
            tick(s);
        }
    }

    private void tick(Slot s) {
        s.wait = Math.max(0, s.wait - 1);
        boolean look = run.tick() % LOOK == 0;
        if (s.type == null) {
            if (s.wait == 0 && look && open && drawn < TaskTypes.MOST) {
                draw(s);
            }
        } else if (s.finished) {
            if (s.wait <= WAIT - SHOWN) {
                s.type = null;
            }
        } else if (units(s) >= s.type.target(run.spec().tier())) {
            s.finished = true;
            s.wait = WAIT;
            finished++;
            Body b = run.player().body();
            run.loot().drop(LootSystem.GLIMMER, TaskTypes.pay(run.spec().tier()), b.centerX(), b.footY() - 4);
            run.events().cue("sfx.task_done", b.centerX(), b.centerY());
        } else if (look && !fits(s.type, 2)) {
            s.type = null;
            s.wait = WAIT;
            // It could not be finished, so it does not count as one of the run's few.
            drawn--;
        }
    }

    private void draw(Slot s) {
        List<TaskType> some = TaskTypes.ALL.all().stream().filter(t -> !t.id().equals(last) && slot(t.id()) == null && fits(t, 1)).toList();
        if (some.isEmpty()) {
            return;
        }
        s.type = some.get(rng.below(some.size()));
        s.done = 0;
        s.finished = false;
        s.from = run.player().body().footY();
        last = s.type.id();
        drawn++;
    }

    /** @param reach factor on distances: what has been drawn does not go for a few steps to the side */
    private boolean fits(TaskType t, int reach) {
        RunPhase phase = run.phase();
        if (phase != RunPhase.OBJECTIVE) {
            return t.fight() && (phase == RunPhase.SURGE || phase == RunPhase.SIEGE);
        }
        Body b = run.player().body();
        return switch (t.id()) {
            case "task.depth" -> {
                // One that has been started is never called off for lack of rock.
                int tier = reach > 1 ? 1 : run.layout().tierAt((int) b.centerX(), (int) b.footY() + t.target(run.spec().tier()));
                yield tier > 0 && tier <= run.spec().tier();
            }
            // One layer deeper it may still be on the way home; below that it would only block the place of another.
            // The boilers need every piece of it: one goal for the same coal is enough.
            case "task.coal" -> !run.spec().contractId().equals("msn.boilers") && run.layout().tierAt((int) b.centerX(), (int) b.footY()) <= COAL + reach - 1;
            case "task.blast" -> "tool.satchel".equals(run.player().utility()) || carries("wpn.mortar");
            case "task.cache" -> cache(b, CACHE * reach);
            default -> true;
        };
    }

    private boolean carries(String weapon) {
        for (PlayerView.WeaponView w : run.player().weapons()) {
            if (w != null && w.id().equals(weapon)) {
                return true;
            }
        }
        return false;
    }

    private boolean cache(Body b, int reach) {
        for (Prop p : run.props()) {
            if (p.type().equals("poi.cache") && p.state().equals("idle") && near(b, p.x(), p.y(), reach)) {
                return true;
            }
        }
        return false;
    }

    private boolean fighting() {
        Body b = run.player().body();
        for (EnemyView e : run.enemies()) {
            if (e.health01() > 0 && near(b, e.body().centerX(), e.body().centerY(), FIGHT)) {
                return true;
            }
        }
        return false;
    }

    private static boolean near(Body b, float x, float y, int reach) {
        float dx = b.centerX() - x;
        float dy = b.centerY() - y;
        return dx * dx + dy * dy <= reach * reach;
    }

    /** Fights are counted in ticks and told in seconds. */
    private static int units(Slot s) {
        return s.type.id().equals("task.unhurt") ? s.done / 60 : s.done;
    }

    int finished() {
        return finished;
    }

    List<CommissionView> all() {
        int tier = run.spec().tier();
        return slots.stream().filter(s -> s.type != null).map(s -> new CommissionView(s.type.id(), s.type.text(tier),
                Math.min(s.type.target(tier), units(s)), s.type.target(tier), s.finished)).toList();
    }

    int hiddenState() {
        int h = (drawn * 31 + finished) * 31 + (open ? 1 : 0);
        for (Slot s : slots) {
            h = ((h * 31 + (s.type == null ? 0 : s.type.id().hashCode())) * 31 + s.done) * 31 + s.wait;
            h = (h * 31 + Float.floatToIntBits(s.from)) * 31 + (s.finished ? 1 : 0);
        }
        return h * 31 + (last == null ? 0 : last.hashCode());
    }
}
