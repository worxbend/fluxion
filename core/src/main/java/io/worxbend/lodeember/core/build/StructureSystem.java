package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Placement;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.Structures;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds structures into the cells and keeps them there. A structure's health is the truth; its cells follow. Cells that
 * something else removed cost health and grow back while the structure stands.
 */
public final class StructureSystem implements Structures {
    static final float FREE_PLATFORM_SECONDS = 10;
    /** Damage per second of acid that touches a structure. */
    static final float ACID = 15;
    private static final int UPKEEP_TICKS = 12;

    private final RunContext ctx;
    private final Rng rng;
    private final List<Built> standing = new ArrayList<>();
    private final Siting siting;
    private final Machines machines;
    private final Ramparts ramparts;
    private final Terrain.Hit hit = new Terrain.Hit();
    private int nextId = FIRST_STRUCTURE;
    private float freePlatformIn;
    private boolean siegeBegins;
    private boolean rampartsUp;

    public StructureSystem(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("structures");
        siting = new Siting(ctx, standing);
        machines = new Machines(ctx);
        ramparts = new Ramparts(ctx, this);
        ctx.events().on(GameEvent.PhaseChanged.class, e -> siegeBegins |= e.to() == RunPhase.SIEGE);
    }

    @Override
    public void tick() {
        freePlatformIn = Math.max(0, freePlatformIn - RunContext.DT);
        if (siegeBegins && !rampartsUp) {
            rampartsUp = true;
            ramparts.raise();
        }
        for (Built b : standing) {
            b.age++;
            if (b.age >= Built.BUILD_TICKS) {
                machines.tick(b);
            }
            if ((b.age + b.id) % UPKEEP_TICKS == 0) {
                upkeep(b);
            }
        }
        buryTheDead();
    }

    // Building

    @Override
    public Placement plan(String type, int x, int y, int rotation) {
        StructureDef def = StructureTypes.ALL.get(type);
        boolean turned = (rotation & 1) != 0 && def.id().equals("str.bulwark");
        int w = turned ? def.h() : def.w();
        int h = turned ? def.w() : def.h();
        Cost cost = price(def);
        boolean room = siting.find(def, x, y, w, h);
        String refusal = null;
        if (ctx.profile().level("bld.drafting") < def.draftingLevel()) {
            refusal = "msg.not_ready";
        } else if (counted(def) >= def.limit()) {
            refusal = "msg.limit_reached";
        } else if (!room) {
            refusal = "msg.no_room";
        } else if (!ctx.loot().canPay(cost)) {
            refusal = "msg.cannot_pay";
        }
        return new Placement(siting.x, siting.y, w, h, cost, refusal);
    }

    /** A player without iron gets a platform for nothing now and then, so that no pit is a trap. */
    private Cost price(StructureDef def) {
        Cost cost = def.cost().times(ctx.stats().get(Stat.STRUCTURE_COST));
        boolean gift = def.id().equals("str.platform") && freePlatformIn == 0 && !ctx.loot().canPay(cost);
        return gift ? Cost.FREE : cost;
    }

    /** A burnt-out smelter no longer counts. */
    private int counted(StructureDef def) {
        int n = 0;
        for (Built b : standing) {
            n += b.def == def && !(def.id().equals("str.smelter") && b.fuel <= 0) ? 1 : 0;
        }
        return n;
    }

    @Override
    public String build(String type, int x, int y, int rotation) {
        Placement p = plan(type, x, y, rotation);
        if (p.refusal() != null) {
            return p.refusal();
        }
        StructureDef def = StructureTypes.ALL.get(type);
        if (p.cost().units().isEmpty()) {
            freePlatformIn = FREE_PLATFORM_SECONDS;
        } else if (!ctx.loot().pay(p.cost())) {
            return "msg.cannot_pay";
        }
        Built b = add(def, p.x(), p.y(), p.w(), p.h(), rotation, p.cost());
        if (type.equals("str.relay_gate")) {
            ctx.gateNetwork().addRelay(b.x() + p.w() / 2, b.y() + p.h() - Built.PLINTH);
        }
        return null;
    }

    /** For the ramparts: no price, no limit, no reach. */
    void raise(StructureDef def, int x, int y) {
        add(def, x, y, def.w(), def.h(), 0, Cost.FREE);
    }

    boolean clearOfStructures(int x, int y, int w, int h) {
        return standing.stream().noneMatch(b -> Siting.overlaps(b.box, x, y, w, h));
    }

    /** The rampart wall over this column, or null. */
    Built wallAt(int x) {
        for (Built b : standing) {
            if (b.def == StructureTypes.RAMPART_WALL && x >= b.x() && x < b.x() + b.box.w) {
                return b;
            }
        }
        return null;
    }

    private Built add(StructureDef def, int x, int y, int w, int h, int rotation, Cost paid) {
        Built b = new Built(nextId++, def, rotation, x, y, w, h, paid);
        standing.add(b);
        fill(b);
        ctx.events().emit(new GameEvent.StructureBuilt(b.id, def.id(), x, y));
        return b;
    }

    private void fill(Built b) {
        for (int i = 0; i < b.box.w * b.box.h; i++) {
            if (Built.solidRow(b.def, i / b.box.w, b.box.h) && take(b, i)) {
                b.cells.set(i);
            }
        }
    }

    /** Takes its cells out of the world. */
    private void lift(Built b) {
        for (int i = b.cells.nextSetBit(0); i >= 0; i = b.cells.nextSetBit(i + 1)) {
            int x = b.x() + i % b.box.w;
            int y = b.y() + i / b.box.w;
            if (ctx.world().mat(x, y) == b.mat()) {
                ctx.world().set(x, y, 0);
            }
        }
        b.cells.clear();
    }

    /** A turret whose wall fell comes down with it and fights on from the ground. */
    private void comeDown(Built wall) {
        for (Built b : standing) {
            if (b.def == StructureTypes.RAMPART_TURRET && b.y() + b.box.h == wall.y() && b.x() + b.box.w > wall.x()
                    && b.x() < wall.x() + wall.box.w) {
                lift(b);
                b.box.y = wall.y() + wall.box.h - b.box.h;
                fill(b);
            }
        }
    }

    /** Fills one cell of the box, pushing powder and liquid out of it. False if rock is there. */
    private boolean take(Built b, int i) {
        int x = b.x() + i % b.box.w;
        int y = b.y() + i / b.box.w;
        Kind kind = Materials.KIND[ctx.world().mat(x, y)];
        if (kind == Kind.SOLID) {
            return false;
        }
        if (kind == Kind.POWDER || kind == Kind.LIQUID) {
            float side = i % b.box.w < b.box.w / 2 ? -1 : 1;
            ctx.debris().eject(x, y, side * rng.range(30, 90), rng.range(-160, -60));
        }
        ctx.world().put(x, y, b.mat());
        return true;
    }

    // Harm

    /** Cells that are gone cost their share of the health and are filled again; acid gnaws at what it touches. */
    private void upkeep(Built b) {
        int solid = b.cells.cardinality();
        int gone = 0;
        for (int i = b.cells.nextSetBit(0); i >= 0; i = b.cells.nextSetBit(i + 1)) {
            if (ctx.world().mat(b.x() + i % b.box.w, b.y() + i / b.box.w) == b.mat()) {
                continue;
            }
            gone++;
            if (!take(b, i)) {
                b.cells.clear(i);
            }
        }
        if (solid > 0) {
            b.wounds += maxHealth(b) * gone / solid;
        }
        if (touchesAcid(b)) {
            b.wounds += ACID * UPKEEP_TICKS * RunContext.DT;
        }
    }

    private boolean touchesAcid(Built b) {
        for (int x = b.x() - 1; x <= b.x() + b.box.w; x++) {
            if (ctx.world().mat(x, b.y() - 1) == Mat.ACID || ctx.world().mat(x, b.y() + b.box.h) == Mat.ACID) {
                return true;
            }
        }
        for (int y = b.y(); y < b.y() + b.box.h; y++) {
            if (ctx.world().mat(b.x() - 1, y) == Mat.ACID || ctx.world().mat(b.x() + b.box.w, y) == Mat.ACID) {
                return true;
            }
        }
        return false;
    }

    private float maxHealth(Built b) {
        float base = b.def == StructureTypes.RAMPART_WALL ? ctx.stats().get(Stat.RAMPART_HEALTH) : b.def.health();
        return Math.max(1, base * ctx.stats().get(Stat.STRUCTURE_HEALTH));
    }

    private void buryTheDead() {
        for (int i = 0; i < standing.size(); i++) {
            Built b = standing.get(i);
            if (b.wounds >= maxHealth(b)) {
                standing.remove(i--);
                remove(b);
                if (b.def == StructureTypes.RAMPART_WALL) {
                    comeDown(b);
                }
                ctx.events().cue("sfx.collapse", b.box.centerX(), b.box.centerY());
            }
        }
    }

    private void remove(Built b) {
        for (int i = b.cells.nextSetBit(0); i >= 0; i = b.cells.nextSetBit(i + 1)) {
            if (i % 5 == 0) {
                ctx.debris().spark(0x8a94a0ff, b.x() + i % b.box.w, b.y() + i / b.box.w, rng.range(-70, 70),
                        rng.range(-120, 0), 30);
            }
        }
        lift(b);
        if (b.store != null) {
            machines.unload(b);
        }
        ctx.events().emit(new GameEvent.StructureLost(b.id, b.def.id(), b.x(), b.y()));
    }

    /** Ramparts belong to the base and stay. */
    @Override
    public void dismantle(int id) {
        Built b = find(id);
        if (b == null || !StructureTypes.ALL.has(b.def.id())) {
            return;
        }
        standing.remove(b);
        remove(b);
        b.paid.units().forEach((resource, n) -> {
            if (n / 2 > 0) {
                ctx.loot().drop(resource, n / 2, b.box.centerX(), b.box.centerY());
            }
        });
    }

    private Built find(int id) {
        for (Built b : standing) {
            if (b.id == id) {
                return b;
            }
        }
        return null;
    }

    @Override
    public List<StructureView> all() {
        List<StructureView> views = new ArrayList<>(standing.size());
        for (Built b : standing) {
            views.add(b.view(maxHealth(b)));
        }
        return views;
    }

    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        int found = NONE;
        if (attacker == Team.FRIENDLY) {
            return NONE;
        }
        for (Built b : standing) {
            if (Sweep.box(b.box, x0, y0, x1, y1, radius, hit) && (found == NONE || hit.dist < out.dist)) {
                found = b.id;
                out.x = hit.x;
                out.y = hit.y;
                out.dist = hit.dist;
            }
        }
        return found;
    }

    @Override
    public void damage(int target, Damage damage) {
        Built b = find(target);
        if (b != null) {
            b.wounds += damage.amount();
        }
    }

    /** The player's own explosions do as little to his structures as to him. */
    @Override
    public void blast(Blast blast) {
        float own = blast.source() == PLAYER ? ctx.stats().get(Stat.SELF_BLAST) : 1;
        for (Built b : standing) {
            float share = Sweep.blastShare(b.box, blast);
            if (share <= 0) {
                continue;
            }
            b.wounds += blast.damage() * share * own;
            if (b.wounds < maxHealth(b)) {
                // The blast tore cells out. They were paid for just now, so upkeep must not charge them again.
                for (int i = b.cells.nextSetBit(0); i >= 0; i = b.cells.nextSetBit(i + 1)) {
                    if (ctx.world().mat(b.x() + i % b.box.w, b.y() + i / b.box.w) != b.mat()) {
                        take(b, i);
                    }
                }
            }
        }
    }
}
