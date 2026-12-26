package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** {@code msn.boilers}: feed three boilers coal and water, light them and defend each until it holds pressure. */
final class BoilersContract implements Contract {
    static final int COUNT = 3;
    private static final int HALF_W = 18;
    private static final int H = 36;
    /** Water this close to the body runs into the tank. */
    private static final int INTAKE = 6;
    private static final float HEALTH = 300;
    private static final int STAY = 100;
    /** px from which a boiler shows its numbers to those who have not fed one. */
    private static final int KNOWN = 200;
    private static final int CONDENSE_REACH = 60;
    /** Cells per second it wins from the air: always a little, so that puddles out of reach never block the contract. */
    private static final float CONDENSE = 4;
    private static final float CONDENSE_DRY = 10;
    /** And this much wherever the player is, so that a trip for coal is no lost time. */
    private static final float CONDENSE_AWAY = CONDENSE / 4;
    /** For a boiler that holds. */
    private static final int HOLDS_HEAL = 20;
    private static final int HOLDS_GLIMMER = 10;
    private static final float REPAIR = 3;
    private static final int DRILL_REACH = 28;
    private static final float BITE = 0.8f;

    /** What burns instead of coal, cheapest first. */
    private static final List<String> SUBSTITUTES = List.of("res.iron", "res.blastspar", "res.rimeglass", "res.gold", "res.ember");

    private static final class Boiler {
        final Place at;
        float coal;
        int water;
        float condensed;
        boolean dry;
        /** Coal was asked for and there was none, so the prompt now offers other ore. */
        boolean offered;
        boolean lit;
        boolean done;
        float held;
        float health = HEALTH;
        float bite;
        float repair;

        Boiler(Place at) {
            this.at = at;
        }

        boolean stalled() {
            return health <= 0;
        }
    }

    private final Expedition run;
    private final ContractTypes.BoilerNeeds needs;
    private final List<Boiler> boilers = new ArrayList<>();
    private boolean started;
    private boolean surging;
    private Boiler repairing;

    BoilersContract(Expedition run) {
        this.run = run;
        needs = ContractTypes.boilers(run.spec().tier());
        List<Place> places = run.layout().places(Place.Type.BOILER);
        if (places.size() < COUNT) {
            throw new IllegalStateException("The world has " + places.size() + " boilers for msn.boilers, seed " + run.spec().seed());
        }
        places.subList(0, COUNT).forEach(p -> boilers.add(new Boiler(p)));
    }

    @Override
    public void tick() {
        if (!started) {
            started = true;
            run.base().lendSiphon();
        }
        repairing = null;
        boolean defending = false;
        for (Boiler b : boilers) {
            if (!b.done && !b.lit) {
                condense(b);
            }
            if (b.done || !run.near(b.at.x(), b.at.y())) {
                continue;
            }
            if (!b.lit) {
                b.offered &= distance(b) <= STAY;
                fillWater(b);
            } else {
                suffer(b);
                repair(b);
                boolean close = distance(b) <= STAY;
                defending |= close;
                if (close && !b.stalled()) {
                    b.held += RunContext.DT;
                    if (b.held >= needs.holdSeconds()) {
                        b.done = true;
                        run.events().cue("sfx.gate_power", b.at.x(), b.at.y());
                        run.player().heal(HOLDS_HEAL);
                        run.events().cue("vfx.heal", run.player().body().centerX(), run.player().body().centerY());
                        run.loot().drop(LootSystem.GLIMMER, HOLDS_GLIMMER, b.at.x(), b.at.y() - H);
                    }
                }
            }
        }
        surge(defending && !complete());
    }

    /** A boiler being defended draws a surge; walking away ends it. */
    private void surge(boolean on) {
        if (on != surging) {
            surging = on;
            run.director().mode(on ? Director.Mode.SURGE : Director.Mode.CYCLE);
        }
    }

    private float distance(Boiler b) {
        Body p = run.player().body();
        float dx = p.centerX() - b.at.x();
        float dy = p.centerY() - (b.at.y() - H / 2f);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void fillWater(Boiler b) {
        if (b.water >= needs.waterCells()) {
            return;
        }
        CellWorld world = run.world();
        int before = b.water;
        for (int y = b.at.y() - H - INTAKE; y <= b.at.y() + 1; y++) {
            for (int x = b.at.x() - HALF_W - INTAKE; x < b.at.x() + HALF_W + INTAKE; x++) {
                if (b.water < needs.waterCells() && world.mat(x, y) == Mat.WATER) {
                    world.set(x, y, 0);
                    b.water++;
                }
            }
        }
        if (b.water > before && run.tick() % 15 == 0) {
            run.events().cue("sfx.siphon_loop", b.at.x(), b.at.y());
        }
        if (run.tick() % 60 == 0) {
            b.dry = waterNear(b) < needs.waterCells() - b.water;
        }
    }

    private void condense(Boiler b) {
        if (b.water >= needs.waterCells()) {
            return;
        }
        b.condensed += (distance(b) > CONDENSE_REACH ? CONDENSE_AWAY : b.dry ? CONDENSE_DRY : CONDENSE) * RunContext.DT;
        if (b.condensed >= 1) {
            b.condensed--;
            b.water++;
        }
    }

    /** Cells of water the player could still bring here: around the site, or in the siphon. */
    private int waterNear(Boiler b) {
        int n = run.player().utilityMat() == Mat.WATER ? run.player().utilityAmount() : 0;
        for (int y = b.at.y() - 160; y <= b.at.y() + 160; y += 2) {
            for (int x = b.at.x() - 200; x <= b.at.x() + 200; x += 2) {
                n += run.world().mat(x, y) == Mat.WATER ? 4 : 0;
            }
        }
        return n;
    }

    private void suffer(Boiler b) {
        if (b.stalled()) {
            return;
        }
        b.bite += RunContext.DT;
        if (b.bite < BITE) {
            return;
        }
        b.bite -= BITE;
        for (EnemyView e : run.enemies()) {
            Body body = e.body();
            if (Math.abs(body.centerX() - b.at.x()) <= HALF_W + body.w / 2f + 1
                    && body.footY() >= b.at.y() - H && body.y <= b.at.y()) {
                b.health -= EnemyTypes.ALL.get(e.type()).damage();
            }
        }
        if (b.stalled()) {
            b.health = 0;
            b.repair = 0;
            run.events().cue("sfx.gate_dead", b.at.x(), b.at.y());
        }
    }

    /** Three seconds with the bit on the casing. */
    private void repair(Boiler b) {
        if (!b.stalled() || !run.player().drilling()) {
            return;
        }
        Body p = run.player().body();
        float dx = run.player().aimX() - p.centerX();
        float dy = run.player().aimY() - p.centerY();
        float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
        float reach = Math.min(d, DRILL_REACH);
        for (float at = 0; at <= reach; at += 4) {
            float x = p.centerX() + dx / d * at;
            float y = p.centerY() + dy / d * at;
            if (Math.abs(x - b.at.x()) <= HALF_W + 4 && y >= b.at.y() - H - 4 && y <= b.at.y() + 4) {
                repairing = b;
                b.repair += RunContext.DT;
                if (b.repair >= REPAIR) {
                    b.health = HEALTH;
                    repairing = null;
                    run.events().cue("sfx.build", b.at.x(), b.at.y());
                }
                return;
            }
        }
    }

    /**
     * Puts in coal and nothing else. Only when that was not enough does the prompt offer twice as much of another ore,
     * and only the next press burns it: nobody loses gold to a key pressed out of habit.
     */
    private void feed(Boiler b) {
        int coal = Math.min(run.loot().count("res.coal"), missing(b));
        String other = coal == 0 && b.offered ? substitute() : null;
        if (coal > 0) {
            shovel(b, "res.coal", coal, coal);
        } else if (other != null) {
            int worth = worth(b, other);
            shovel(b, other, 2 * worth, worth);
        } else {
            run.notice(substitute() == null ? "msg.cannot_pay" : "msg.no_coal");
        }
        b.offered = missing(b) > 0;
    }

    private void shovel(Boiler b, String id, int units, int coal) {
        run.loot().take(id, units);
        b.coal += coal;
        run.events().cue("sfx.ore_chip", b.at.x(), b.at.y());
    }

    /** The cheapest ore in the bag that can stand in for coal, or null. */
    private String substitute() {
        for (String id : SUBSTITUTES) {
            if (run.loot().count(id) >= 2) {
                return id;
            }
        }
        return null;
    }

    /** How much of the missing coal an ore in the bag makes up for, two units for one. */
    private int worth(Boiler b, String id) {
        return Math.min(run.loot().count(id) / 2, missing(b));
    }

    private String coalPrompt(Boiler b) {
        String other = b.offered && run.loot().count("res.coal") == 0 ? substitute() : null;
        if (other == null) {
            return "Put in coal, " + missing(b) + " missing";
        }
        int worth = worth(b, other);
        return "Burn " + 2 * worth + " " + Resources.ALL.get(other).name().toLowerCase(Locale.ROOT) + " instead of " + worth + " coal";
    }

    private int missing(Boiler b) {
        return Math.max(0, (int) Math.ceil(needs.coal() - b.coal));
    }

    private void light(Boiler b) {
        b.lit = true;
        run.events().cue("sfx.explosion_s", b.at.x(), b.at.y());
    }

    private boolean filled(Boiler b) {
        return missing(b) == 0 && b.water >= needs.waterCells();
    }

    private void use(Boiler b) {
        if (missing(b) > 0) {
            feed(b);
        } else if (filled(b) && !b.lit) {
            light(b);
        } else if (!b.lit) {
            run.notice("msg.needs_water");
        }
    }

    @Override
    public boolean complete() {
        return done() == COUNT;
    }

    @Override
    public String title() {
        return "Cold Boilers";
    }

    @Override
    public String task() {
        Boiler b = nearest();
        if (b == null) {
            return "All boilers hold";
        }
        if (b.lit) {
            return b.stalled() ? "Boiler stalled: drill it back to life"
                    : distance(b) > STAY ? "Stay near the boiler"
                    : "Defend the boiler, " + (int) Math.ceil(needs.holdSeconds() - b.held) + " s";
        }
        if (distance(b) > KNOWN && boilers.stream().noneMatch(o -> o.coal > 0 || o.done)) {
            // Numbers mean nothing to somebody who has not seen a boiler yet.
            return "Find the boilers: " + done() + " of " + COUNT;
        }
        return filled(b) ? "Light the boiler"
                : "Coal " + Math.min(needs.coal(), (int) b.coal) + "/" + needs.coal() + ", water " + b.water + "/" + needs.waterCells();
    }

    private Boiler nearest() {
        Boiler best = null;
        for (Boiler b : boilers) {
            if (!b.done && (best == null || distance(b) < distance(best))) {
                best = b;
            }
        }
        return best;
    }

    @Override
    public int done() {
        int n = 0;
        for (Boiler b : boilers) {
            n += b.done ? 1 : 0;
        }
        return n;
    }

    @Override
    public int target() {
        return COUNT;
    }

    @Override
    public float progress01() {
        float sum = 0;
        for (Boiler b : boilers) {
            sum += b.done ? 1 : 0.2f * Math.min(1, b.coal / needs.coal()) + 0.2f * b.water / needs.waterCells()
                    + 0.6f * b.held / needs.holdSeconds();
        }
        return Math.min(1, sum / COUNT);
    }

    @Override
    public void spots(List<Spot> out) {
        for (int i = 0; i < COUNT; i++) {
            Boiler b = boilers.get(i);
            String state = b.stalled() ? "broken" : b.done ? "open" : b.lit ? "work" : "idle";
            float value = b.done ? 1 : b.lit ? b.held / needs.holdSeconds() : b.water / (float) needs.waterCells();
            String prompt = b.done || b.lit ? null : missing(b) > 0 ? coalPrompt(b) : filled(b) ? "Light the boiler"
                    : "Needs water, " + (needs.waterCells() - b.water) + " more: pour it with {UTILITY}";
            out.add(new Spot(new Prop(5000 + i, "prop.boiler", null, b.at.x(), b.at.y(), 2 * HALF_W, H, state, value, prompt),
                    HALF_W + 14, () -> use(b)));
        }
    }

    @Override
    public void markers(List<Marker> out) {
        for (Boiler b : boilers) {
            if (!b.done) {
                out.add(new Marker("objective", b.at.x(), b.at.y()));
            }
        }
    }

    @Override
    public Channel channel() {
        return repairing == null ? null : new Channel("repair", repairing.repair / REPAIR);
    }

    @Override
    public int hiddenState() {
        int h = surging ? 1 : 0;
        for (Boiler b : boilers) {
            h = h * 31 + Float.floatToIntBits(b.coal);
            h = h * 31 + b.water;
            h = h * 31 + (b.lit ? 1 : 0) + (b.done ? 2 : 0) + (b.dry ? 4 : 0) + (b.offered ? 8 : 0);
            h = h * 31 + Float.floatToIntBits(b.held);
            h = h * 31 + Float.floatToIntBits(b.health);
            h = h * 31 + Float.floatToIntBits(b.repair) + Float.floatToIntBits(b.bite) + Float.floatToIntBits(b.condensed);
        }
        return h;
    }
}
