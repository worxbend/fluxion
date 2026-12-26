package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;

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
    /** The first expedition was left alone before, until there was ore in the bag: then its first fight comes soon and is small. */
    static final float FIRST_QUIET = 5;
    private static final int FIRST_PACK = 3;
    /** Points that can be saved up. */
    static final float PURSE = 50;
    static final int LOUD_RADIUS = 18;
    static final int LOUD_POINTS = 8;
    private static final float FLIGHT_FACTOR = 1.1f;
    private static final float SIEGE_FACTOR = 1.1f;
    /** At least 100 points over the 75 s of a siege. */
    private static final float SIEGE_FLOOR = 100 / 75f;
    /** Factor on the siege's rate by act: a twentieth less in all than an even siege, for its acts hit harder. */
    private static final float[] ACT = {1, 1, 0.85f, 1};
    /** Every shift after the siege brings this much more. */
    private static final float OVERTIME = 0.18f;
    private static final float BREATH = 4;
    /** The screen says "Hold the base" for this long and shows no other line meanwhile. */
    private static final float BANNER = 2.1f;
    /** Who leads the second act, by the layer of the contract, and how many of a hundred they are. */
    private static final String[] HEAVY = {"", "enm.borer", "enm.spitter", "enm.rimeback", "enm.magmaw"};
    /** Fewer from tier 2 on: acid stays on the bedrock of the base, and heavy ones left over meet the third act. */
    private static final int[] HEAVY_SHARE = {0, 65, 45, 45, 45};
    private static final float GENTLE = 0.6f;
    private static final float[] HAZARD = {1, 1, 1.25f, 1.5f};
    /** Share of the points while the player fights the queen: that fight is about her. */
    private static final float QUEEN_SHARE = 0.5f;
    private static final float QUEEN_NEAR = 400;
    private static final int QUEEN_LOOK = 30;
    private static final float MERCY = 10;
    private static final float MERCY_EVERY = 90;
    private static final float[] ELITE_MINUTES = {4, 8, 12};
    private static final float[] HUNTED_MINUTES = {1.5f, 3, 5, 7, 9};
    /** Seconds to save up for a whole pack before a smaller one has to do. */
    private static final float PATIENCE = 8;
    /** Waves have a theme from this minute on and say so this many seconds ahead. In tier 1 only every second one has. */
    private static final float THEMES = 1;
    private static final float THEMES_FIRST_TIER = 2;
    private static final float NOTICE = 5;
    /** So long in a layer brings those who live there, whatever the minute; but nobody from the first layer before minute 1. */
    private static final float AT_HOME = 45;
    /** Tries to find room for a part of a theme before it is left out. */
    private static final int TRIES = 4;
    private static final String FILLER = "enm.skitterling";
    private static final String ELITE = "enm.lodeback";
    private static final String PRIZE = "enm.glutton";
    /** Minutes between which a glutton comes: the first, the first of the first expedition, and the second. */
    private static final float[][] PRIZE_MINUTES = {{1.5f, 3.5f}, {1, 1.5f}, {4, 5.5f}};
    /** Minutes at least between the two, also when the first came late because the player was at home. */
    private static final float PRIZE_GAP = 1.5f;
    private static final int PRIZE_MIN = 150;
    private static final int PRIZE_MAX = 230;
    /** Tries, one a second, to find it a place in reach before any place will do. */
    private static final int PRIZE_TRIES = 8;

    /** So many of one kind; the small ones come as one pack, the others one by one. */
    private record Part(String type, int count) {}

    private record Theme(String notice, List<Part> parts) {}

    private static final Part FEW = new Part(FILLER, 4);
    private static final Part SOME = new Part(FILLER, 5);
    private static final Part MANY = new Part(FILLER, 6);
    private static final Theme CINDERTICKS_4 = theme("msg.wave_cinderticks", "enm.cindertick", 4);
    private static final Theme CINDERTICKS_5 = theme("msg.wave_cinderticks", "enm.cindertick", 5);
    /** By layer. */
    private static final List<List<Theme>> WAVES = List.of(List.of(),
            List.of(theme("msg.wave_borers", "enm.borer", 3), new Theme("msg.wave_flood", List.of(MANY, MANY, MANY))),
            List.of(theme("msg.wave_spitters", "enm.spitter", 2, SOME), CINDERTICKS_4),
            List.of(theme("msg.wave_rimebacks", "enm.rimeback", 2, FEW)),
            List.of(theme("msg.wave_magmaws", "enm.magmaw", 2), CINDERTICKS_5));

    private static Theme theme(String notice, String type, int count, Part... more) {
        List<Part> parts = new ArrayList<>(Collections.nCopies(count, new Part(type, 1)));
        parts.addAll(List.of(more));
        return new Theme(notice, List.copyOf(parts));
    }

    private final RunContext ctx;
    private final Rng rng;
    private final Rng waves;
    private Mode mode = Mode.OFF;
    private Beat lastBeat = Beat.CALM;
    /** Seconds of the clock without spawns. */
    private final float quiet;
    /** The small pack that opens the first expedition is still to come. */
    private boolean opening;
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
    /** Seconds the player has spent in each layer. */
    private final float[] lived = new float[5];
    /** What the next or present wave is made of, from its announcement on. */
    private Theme theme;
    /** What is left to buy of it, in {@link Theme#parts}. */
    private int part;
    private int misses;
    /** Of the siege, 1 to 3, or 0 for none. */
    private int act;
    /** Shifts stayed after the siege, the present one included. */
    private int overtime;
    /** Seconds until those of the next act come. */
    private float rest;
    private boolean giant;
    /** What is still to be said, and in how many seconds. */
    private String line;
    private float lineWait;
    private float wait;
    private float mercy;
    private float mercyWait;
    /** The player is in the arena of the living queen, or close to her. */
    private boolean queen;
    private int elites;
    private final Rng prizes;
    /** Minutes at which gluttons come, how many have been, and tries for the next one. */
    private final float[] prizeAt;
    private int prizesSent;
    private int prizeTries;
    /** Points turned into enemies so far, for tests. */
    private int spent;

    public SwarmDirector(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("director");
        waves = ctx.rng("waves");
        prizes = ctx.rng("glutton");
        float[] early = PRIZE_MINUTES[ctx.spec().firstRun() ? 1 : 0];
        float[] late = PRIZE_MINUTES[2];
        prizeAt = new float[] {prizes.range(early[0], early[1]), prizes.range(late[0], late[1])};
        opening = ctx.spec().firstRun();
        quiet = opening ? FIRST_QUIET : QUIET;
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
            lived[layer()] += RunContext.DT;
        }
        if (mode == Mode.CYCLE) {
            cycle += RunContext.DT;
        }
        announce();
        speak();
        prepare(swarm);
        if (mode == Mode.OFF) {
            return;
        }
        mercy();
        if (ctx.tick() % QUEEN_LOOK == 0) {
            queen = facesQueen(swarm);
        }
        earn(swarm.takeRefund());
        rest = Math.max(0, rest - RunContext.DT);
        if (rest == 0) {
            spend(swarm);
            elite(swarm);
            prize(swarm);
        }
    }

    private boolean facesQueen(Swarm swarm) {
        Body p = ctx.player().body();
        for (EnemyView e : swarm.living()) {
            if (e instanceof MotherFurnace m && !m.dying()) {
                return m.inArena(p) || m.distance(p.centerX(), p.centerY()) <= QUEEN_NEAR;
            }
        }
        return false;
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

    private void speak() {
        lineWait -= RunContext.DT;
        if (line != null && lineWait <= 0) {
            ctx.events().emit(new GameEvent.Notice(line));
            line = null;
        }
    }

    private int layer() {
        Body p = ctx.player().body();
        return Math.clamp(ctx.layout().tierAt((int) p.centerX(), (int) p.centerY()), 0, 4);
    }

    /** Chooses what the next wave is about in time to say so. */
    private void prepare(Swarm swarm) {
        if (mode != Mode.CYCLE || beat() == Beat.SURGE) {
            return;
        }
        float left = untilSurge();
        if (theme != null && left > NOTICE) {
            theme = null;
            wish = null;
        }
        // The wave that this cycle ends in, counted from 0.
        boolean before = left <= NOTICE && left + RunContext.DT > NOTICE;
        int wave = (int) (cycle / CYCLE);
        boolean easy = ctx.spec().tier() == 1;
        if (!before || ctx.spec().firstRun() || (wave * CYCLE + LULL + BUILD) / 60 < (easy ? THEMES_FIRST_TIER : THEMES)
                || easy && wave % 2 == 0) {
            return;
        }
        // At home nothing would come of it.
        Body p = ctx.player().body();
        if (swarm.closed(p.centerX(), p.footY()) || ctx.player().dead()) {
            return;
        }
        List<Theme> all = WAVES.get(layer());
        int first = all.isEmpty() ? 0 : waves.below(all.size());
        for (int i = 0; i < all.size() && theme == null; i++) {
            Theme t = all.get((first + i) % all.size());
            if (swarm.room(t.parts.getFirst().type)) {
                theme = t;
                part = 0;
                misses = 0;
                wish = null;
                ctx.events().emit(new GameEvent.Notice(t.notice));
            }
        }
    }

    // ---- points

    /** Points per minute at a point of the threat clock, before hazard. */
    static float budget(float minute) {
        return minute <= 15 ? 28 + 3.5f * minute : 80.5f * (float) StrictMath.pow(1.15, minute - 15);
    }

    private float perMinute() {
        return budget(minute()) * HAZARD[Math.clamp(ctx.spec().hazard(), 1, 3)] * (ctx.spec().firstRun() ? GENTLE : 1)
                * Conditions.budget(ctx.spec());
    }

    /** Points per second right now. */
    float rate() {
        float perCycle = perMinute() * CYCLE / 60;
        return switch (mode) {
            case OFF -> 0;
            case FLIGHT -> perCycle * BUILD_SHARE / BUILD * FLIGHT_FACTOR;
            case SIEGE -> Math.max(SIEGE_FLOOR, perMinute() / 60 * SIEGE_FACTOR) * ACT[act] * (1 + OVERTIME * overtime);
            case SURGE -> perCycle * SURGE_SHARE / SURGE;
            case CYCLE -> (queen ? QUEEN_SHARE : 1) * switch (beat()) {
                case LULL -> perCycle * LULL_SHARE / LULL;
                case BUILD -> perCycle * BUILD_SHARE / BUILD;
                default -> perCycle * SURGE_SHARE / SURGE;
            };
        };
    }

    private void earn(int refund) {
        float points = refund;
        if (opening && seconds > quiet) {
            opening = false;
            wish = EnemyTypes.ALL.get(FILLER);
            pack = FIRST_PACK;
            saving = 0;
            purse = Math.max(purse, wish.cost() * pack);
        }
        if (seconds > quiet || mode == Mode.SIEGE) {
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
        if (mode != Mode.CYCLE && mode != Mode.SURGE || seconds <= quiet) {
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
        boolean themed = theme != null && part < theme.parts.size();
        if (themed && beat() != Beat.SURGE) {
            // Saved up for the wave that has just been announced.
            return;
        }
        if (wish == null) {
            if (themed) {
                Part next = theme.parts.get(part);
                wish = EnemyTypes.ALL.get(next.type);
                pack = next.count;
                saving = 0;
            } else {
                wish(giant ? EnemyTypes.ALL.get(ELITE) : pick());
            }
        }
        if (purse < wish.cost() * pack) {
            saving += RunContext.DT;
            if (saving < PATIENCE || purse < wish.cost()) {
                return;
            }
            pack = (int) (purse / wish.cost());
        }
        Enemy first = swarm.arrive(wish.id(), wish.cost());
        if (wish.id().equals(ELITE) && (first != null || ++misses >= TRIES)) {
            giant = false;
        }
        if (first == null) {
            // No room for this one here. Something else may fit.
            wish = null;
            if (themed && ++misses >= TRIES) {
                part++;
                misses = 0;
            }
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
        if (themed) {
            part++;
            misses = 0;
        }
        wish = null;
        wait = beat() == Beat.SURGE ? 0.25f : 0.6f;
    }

    /** The small ones come in packs, bigger when it is meant to feel like a wave. */
    private void wish(EnemyDef def) {
        wish = def;
        pack = !def.id().equals(FILLER) ? 1 : beat() == Beat.SURGE && act != 2 ? rng.between(3, 6) : rng.between(1, 3);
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
        if (act == 2) {
            // However early it is: they have been announced.
            return EnemyTypes.ALL.get(roll < HEAVY_SHARE[t + 1] ? HEAVY[t + 1] : FILLER);
        }
        for (EnemyDef def : EnemyTypes.ALL.all()) {
            roll -= def.weight()[t];
            if (roll < 0) {
                return due(def) ? def : EnemyTypes.ALL.get(FILLER);
            }
        }
        return EnemyTypes.ALL.get(FILLER);
    }

    /** Its minute has come, or the player has moved in with it. The first expedition goes by the minute alone. */
    private boolean due(EnemyDef def) {
        if (minute() >= def.firstMinute()) {
            return true;
        }
        for (int t = 1; t <= 4 && !ctx.spec().firstRun(); t++) {
            if (def.weight()[t - 1] > 0 && lived[t] >= AT_HOME && (t > 1 || minute() >= 1)) {
                return true;
            }
        }
        return false;
    }

    /** A lodeback at set minutes, for free. Tries again until it finds room. */
    private void elite(Swarm swarm) {
        Body p = ctx.player().body();
        float[] at = Conditions.is(ctx.spec(), Conditions.HUNTED) ? HUNTED_MINUTES : ELITE_MINUTES;
        if (elites < at.length && minute() >= at[elites] && ctx.tick() % 60 == 0
                && !swarm.closed(p.centerX(), p.footY()) && swarm.arrive(ELITE, 0) != null) {
            elites++;
        }
    }

    /** A glutton, for free, while things are calm. */
    private void prize(Swarm swarm) {
        Body p = ctx.player().body();
        if (prizesSent == prizeAt.length || minute() < prizeAt[prizesSent] || ctx.tick() % 60 != 0 || mode != Mode.CYCLE
                || beat() == Beat.SURGE || swarm.closed(p.centerX(), p.footY()) || ctx.player().dead()) {
            return;
        }
        if (swarm.emerge(PRIZE, prizes, PRIZE_MIN, PRIZE_MAX) || ++prizeTries > PRIZE_TRIES && swarm.arrive(PRIZE, 0) != null) {
            prizesSent++;
            prizeTries = 0;
            if (prizesSent < prizeAt.length) {
                prizeAt[prizesSent] = Math.max(prizeAt[prizesSent], minute() + PRIZE_GAP);
            }
        }
    }

    // ---- what others may know

    @Override
    public void mode(Mode next) {
        float left = untilSurge(cycle);
        if (next == Mode.CYCLE && mode != Mode.CYCLE && left > 0 && left < NOTICE) {
            // Back from a boiler right before a wave: time enough to announce it again.
            cycle -= NOTICE - left + 0.01f;
        }
        if (next != mode) {
            theme = null;
            wish = null;
            act = 0;
            rest = 0;
            line = null;
            giant = false;
            ((Swarm) ctx.swarm()).side(0);
        }
        mode = next;
    }

    /** Everything that decides who comes next and is not to be seen from outside, for the hash of the run. */
    public int hiddenState() {
        int h = mode.ordinal() * 31 + act;
        h = h * 31 + (wish == null ? 0 : wish.id().hashCode());
        h = h * 31 + (line == null ? 0 : line.hashCode() + Float.floatToIntBits(lineWait));
        h = h * 31 + (theme == null ? 0 : theme.notice().hashCode());
        for (int n : new int[] {pack, part, misses, elites, spent, giant ? 1 : 0, opening ? 1 : 0, queen ? 1 : 0, prizesSent, prizeTries,
                ((Swarm) ctx.swarm()).hiddenState()}) {
            h = h * 31 + n;
        }
        for (float f : new float[] {seconds, cycle, purse, borrowed, owed, saving, rest, wait, mercy, mercyWait, prizeAt[1]}) {
            h = h * 31 + Float.floatToIntBits(f);
        }
        return (h * 31 + Arrays.hashCode(lived)) * 31 + overtime;
    }

    @Override
    public void overtime(int shift) {
        overtime = shift;
    }

    @Override
    public void act(int next, int side) {
        act = next;
        wish = null;
        misses = 0;
        giant = next == 2 && ctx.spec().tier() == 1 && !ctx.spec().firstRun();
        ((Swarm) ctx.swarm()).side(next == 1 ? side : 0);
        line = next == 1 ? side < 0 ? "msg.siege_left" : "msg.siege_right" : next == 2 ? "msg.siege_heavy" : "msg.siege_all";
        lineWait = next == 1 ? BANNER : 0;
        if (next > 1) {
            rest = BREATH;
            Body p = ctx.player().body();
            ctx.events().cue("sfx.surge_horn", p.centerX(), p.centerY());
        }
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
        return mode == Mode.CYCLE ? untilSurge(cycle) : 0;
    }

    private static float untilSurge(float cycle) {
        float at = cycle % CYCLE;
        return at < LULL + BUILD ? LULL + BUILD - at : 0;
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
