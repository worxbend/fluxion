package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;

/** Turns the threat clock into points and points into enemies: game-design.md section 10. */
public final class SwarmDirector implements Director {
    static final float LULL = 35;
    static final float BUILD = 30;
    static final float SURGE = 25;
    static final float CYCLE = LULL + BUILD + SURGE;
    static final float LULL_SHARE = 0.30f;
    static final float BUILD_SHARE = 0.30f;
    static final float SURGE_SHARE = 0.40f;
    /** No spawns at the very start. */
    static final float QUIET = 20;
    /** Points that can be saved up. */
    static final float PURSE = 50;
    static final int LOUD_RADIUS = 18;
    static final int LOUD_POINTS = 8;
    private static final float FLIGHT_FACTOR = 1.1f;
    private static final float SIEGE_FACTOR = 1.1f;
    /** At least 100 points over the 75 s of a siege. */
    private static final float SIEGE_FLOOR = 100 / 75f;
    private static final float GENTLE = 0.6f;
    private static final float[] HAZARD = {1, 1, 1.25f, 1.5f};
    private static final float MERCY = 10;
    private static final float MERCY_EVERY = 90;
    private static final float[] ELITE_MINUTES = {4, 8, 12};
    /** Seconds to save up for a whole pack before a smaller one has to do. */
    private static final float PATIENCE = 8;
    private static final String FILLER = "enm.skitterling";
    private static final String ELITE = "enm.lodeback";

    private final RunContext ctx;
    private final Rng rng;
    private Mode mode = Mode.OFF;
    private Beat lastBeat = Beat.CALM;
    private float seconds;
    private float cycle;
    private float purse;
    /** Points taken from the next lull, and what this lull still has to pay back. */
    private float borrowed;
    private float owed;
    private EnemyDef wish;
    /** How many of the wish come together, and how long the purse has been too small for them. */
    private int pack;
    private float saving;
    private float wait;
    private float mercy;
    private float mercyWait;
    private int elites;
    /** Points turned into enemies so far, for tests. */
    private int spent;

    public SwarmDirector(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("director");
        ctx.events().on(GameEvent.Exploded.class, e -> {
            if (e.radius() >= LOUD_RADIUS) {
                noise(LOUD_POINTS);
            }
        });
    }

    @Override
    public void tick() {
        Swarm swarm = (Swarm) ctx.swarm();
        swarm.mode(mode == Mode.SIEGE, mode == Mode.SURGE);
        swarm.look();
        // The threat clock always runs, but the cycle waits while a mode holds one beat.
        if (mode != Mode.OFF) {
            seconds += RunContext.DT;
        }
        if (mode == Mode.CYCLE) {
            cycle += RunContext.DT;
        }
        announce();
        if (mode == Mode.OFF) {
            return;
        }
        mercy();
        earn(swarm.takeRefund());
        spend(swarm);
        elite(swarm);
    }

    private void announce() {
        Beat now = beat();
        if (now == lastBeat) {
            return;
        }
        if (now == Beat.LULL) {
            owed = borrowed;
            borrowed = 0;
        }
        lastBeat = now;
        ctx.events().emit(new GameEvent.BeatChanged(now));
        if (now == Beat.SURGE) {
            Body p = ctx.player().body();
            ctx.events().cue("sfx.surge_horn", p.centerX(), p.centerY());
        }
    }

    // ---- points

    /** Points per minute at a point of the threat clock, before hazard. */
    static float budget(float minute) {
        return minute <= 15 ? 28 + 3.5f * minute : 80.5f * (float) StrictMath.pow(1.15, minute - 15);
    }

    private float perMinute() {
        return budget(minute()) * HAZARD[Math.clamp(ctx.spec().hazard(), 1, 3)] * (ctx.spec().firstRun() ? GENTLE : 1);
    }

    /** Points per second right now. */
    float rate() {
        float perCycle = perMinute() * CYCLE / 60;
        return switch (mode) {
            case OFF -> 0;
            case FLIGHT -> perCycle * BUILD_SHARE / BUILD * FLIGHT_FACTOR;
            case SIEGE -> Math.max(SIEGE_FLOOR, perMinute() / 60 * SIEGE_FACTOR);
            case SURGE -> perCycle * SURGE_SHARE / SURGE;
            case CYCLE -> switch (beat()) {
                case LULL -> perCycle * LULL_SHARE / LULL;
                case BUILD -> perCycle * BUILD_SHARE / BUILD;
                default -> perCycle * SURGE_SHARE / SURGE;
            };
        };
    }

    private void earn(int refund) {
        float points = refund;
        if (seconds > QUIET || mode == Mode.SIEGE) {
            float fresh = rate() * RunContext.DT * (mercy > 0 ? 0.5f : 1);
            if (mode == Mode.CYCLE && owed > 0) {
                float back = Math.min(owed, fresh);
                owed -= back;
                fresh -= back;
            }
            points += fresh;
        }
        purse = Math.min(PURSE, purse + points);
    }

    @Override
    public void noise(int points) {
        if (mode != Mode.CYCLE && mode != Mode.SURGE || seconds <= QUIET) {
            return;
        }
        // The next lull cannot give more than it has.
        float left = perMinute() * CYCLE / 60 * LULL_SHARE - borrowed;
        float now = Math.clamp(points, 0, Math.max(0, left));
        borrowed += now;
        purse = Math.min(PURSE, purse + now);
    }

    private void mercy() {
        mercy = Math.max(0, mercy - RunContext.DT);
        mercyWait = Math.max(0, mercyWait - RunContext.DT);
        boolean weak = ctx.player().health() < 0.25f * ctx.player().maxHealth();
        if (weak && mercyWait == 0 && mode != Mode.SIEGE) {
            mercy = MERCY;
            mercyWait = MERCY_EVERY;
        }
    }

    // ---- enemies

    private void spend(Swarm swarm) {
        wait -= RunContext.DT;
        Body p = ctx.player().body();
        // Someone at home is left alone; what is coming to him waits outside.
        if (wait > 0 || swarm.closed(p.centerX(), p.footY()) || ctx.player().dead()) {
            return;
        }
        if (wish == null) {
            wish(pick());
        }
        if (purse < wish.cost() * pack) {
            saving += RunContext.DT;
            if (saving < PATIENCE || purse < wish.cost()) {
                return;
            }
            pack = (int) (purse / wish.cost());
        }
        Enemy first = swarm.arrive(wish.id(), wish.cost());
        if (first == null) {
            // No room for this one here. Something else may fit.
            wish = null;
            wait = 0.5f;
            return;
        }
        pay(wish);
        for (int i = 1; i < pack; i++) {
            int x = (int) first.body.centerX() + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 10;
            Enemy next = swarm.enemy(swarm.spawn(wish.id(), x, (int) first.body.footY()));
            if (next == null) {
                next = swarm.arrive(wish.id(), wish.cost());
            }
            if (next != null) {
                next.paid = wish.cost();
                pay(wish);
            }
        }
        wish = null;
        wait = beat() == Beat.SURGE ? 0.25f : 0.6f;
    }

    /** The small ones come in packs, bigger when it is meant to feel like a wave. */
    private void wish(EnemyDef def) {
        wish = def;
        pack = !def.id().equals(FILLER) ? 1 : beat() == Beat.SURGE ? rng.between(3, 6) : rng.between(1, 3);
        saving = 0;
    }

    private void pay(EnemyDef def) {
        purse -= def.cost();
        spent += def.cost();
    }

    /** By the weights of the layer; those whose time has not come are replaced by skitterlings. */
    private EnemyDef pick() {
        Body p = ctx.player().body();
        int tier = mode == Mode.SIEGE ? ctx.spec().tier() : ctx.layout().tierAt((int) p.centerX(), (int) p.centerY());
        int t = Math.clamp(tier, 1, 4) - 1;
        int roll = rng.below(100);
        for (EnemyDef def : EnemyTypes.ALL.all()) {
            roll -= def.weight()[t];
            if (roll < 0) {
                return minute() >= def.firstMinute() ? def : EnemyTypes.ALL.get(FILLER);
            }
        }
        return EnemyTypes.ALL.get(FILLER);
    }

    /** A lodeback at set minutes, for free. Tries again until it finds room. */
    private void elite(Swarm swarm) {
        Body p = ctx.player().body();
        if (elites < ELITE_MINUTES.length && minute() >= ELITE_MINUTES[elites] && ctx.tick() % 60 == 0
                && !swarm.closed(p.centerX(), p.footY()) && swarm.arrive(ELITE, 0) != null) {
            elites++;
        }
    }

    // ---- what others may know

    @Override
    public void mode(Mode next) {
        mode = next;
    }

    @Override
    public Beat beat() {
        return switch (mode) {
            case OFF -> Beat.CALM;
            case FLIGHT -> Beat.BUILD;
            case SURGE, SIEGE -> Beat.SURGE;
            case CYCLE -> {
                float at = cycle % CYCLE;
                yield at < LULL ? Beat.LULL : at < LULL + BUILD ? Beat.BUILD : Beat.SURGE;
            }
        };
    }

    @Override
    public float untilSurge() {
        float at = cycle % CYCLE;
        return mode == Mode.CYCLE && at < LULL + BUILD ? LULL + BUILD - at : 0;
    }

    @Override
    public float minute() {
        return seconds / 60;
    }

    float purse() {
        return purse;
    }

    int spent() {
        return spent;
    }
}
