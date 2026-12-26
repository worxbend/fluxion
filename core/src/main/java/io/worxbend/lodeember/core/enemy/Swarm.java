package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Enemies;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.build.StructureDef;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.cell.SimWindow;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Debris;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** All living enemies: makes them, ticks them, lets them be hit. What each type does is in its own class. */
public final class Swarm implements Enemies {
    static final int LIMIT = 60;
    /** Further away than this an enemy is dropped and paid back. */
    static final int LOST = 700;
    private static final float[] TIER_HEALTH = {1, 1, 1.1f, 1.2f, 1.35f};
    private static final float[] TIER_DAMAGE = {1, 1, 1.05f, 1.15f, 1.25f};
    private static final float[] HAZARD_HEALTH = {1, 1, 1.3f, 1.6f};
    private static final String BOSS = "boss.mother_furnace";

    final RunContext ctx;
    final Rng rng;
    final Nav nav;
    final Burrows burrows;
    final Terrain.Hit hit = new Terrain.Hit();
    private final Keepers keepers;
    /** Replaced, never changed, so that a caller may hurt enemies while going through {@link #living}. */
    private List<Enemy> living = List.of();
    private List<StructureView> structures = List.of();
    private int nextId = FIRST_ENEMY;
    /** Type of every enemy there ever was, by id from {@link #FIRST_ENEMY}: damage may arrive after its maker is gone. */
    private final List<String> types = new ArrayList<>();
    private int refund;
    private boolean besieged;
    private boolean surging;
    private boolean preySafe;

    public Swarm(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("swarm");
        nav = new Nav(ctx.world(), ctx.layout());
        burrows = new Burrows(this, ctx.rng("burrows"));
        keepers = new Keepers(this);
    }

    // ---- orders from the director

    void mode(boolean siege, boolean surge) {
        besieged = siege;
        surging = surge;
    }

    boolean besieged() {
        return besieged;
    }

    /** Where the siege comes from: -1 left, 1 right, 0 from all sides. */
    void side(int only) {
        burrows.only = only;
    }

    /** Points of enemies that got lost since the last call. */
    int takeRefund() {
        int points = refund;
        refund = 0;
        return points;
    }

    /** Looks around before anyone moves. The director calls it, since it goes first. */
    void look() {
        Body prey = ctx.player().body();
        preySafe = closed(prey.centerX(), prey.footY());
        structures = ctx.structures();
        nav.clearLures();
        for (StructureView s : structures) {
            boolean rig = s.type().equals("str.bore_rig") && s.state().equals("work");
            boolean turret = s.type().equals("str.turret") || s.type().equals("str.rampart_turret");
            if (rig || turret) {
                int handicap = rig ? 12 : 16;
                nav.lure(s.x() - 4, s.y() + height(s) / 2, handicap);
                nav.lure(s.x() + width(s) + 4, s.y() + height(s) / 2, handicap);
                nav.lure(s.x() + width(s) / 2, s.y() - 4, handicap);
            }
        }
        if (surging) {
            for (Place p : ctx.layout().places()) {
                if (p.type() == Place.Type.BOILER && Math.abs(p.x() - prey.centerX()) < 200 && Math.abs(p.y() - prey.centerY()) < 200) {
                    nav.lure(p.x(), p.y() - 4, 6);
                }
            }
        }
        nav.tick(prey.centerX(), prey.centerY(), besieged);
    }

    /** Buys one enemy a place off screen. */
    Enemy arrive(String type, int price) {
        EnemyDef def = EnemyTypes.ALL.get(type);
        if (living.size() >= LIMIT) {
            return null;
        }
        Burrows.Spot spot = burrows.find(def, modeOf(type));
        if (spot == null) {
            return null;
        }
        Enemy e = enemy(spawn(type, spot.x(), spot.footY()));
        if (e != null) {
            e.paid = price;
            if (spot.emerges()) {
                e.emerge();
            }
        }
        return e;
    }

    /** For free and in sight if there is room: out of the ground so many px from the player. False if there is none. */
    boolean emerge(String type, Rng draw, int min, int max) {
        Burrows.Spot spot = living.size() >= LIMIT ? null : burrows.within(EnemyTypes.ALL.get(type), draw, min, max, 60);
        Enemy e = spot == null ? null : enemy(spawn(type, spot.x(), spot.footY()));
        if (e != null) {
            e.emerge();
        }
        return e != null;
    }

    /** What its members keep to themselves, for the hash of the run. */
    int hiddenState() {
        int h = 1;
        for (Enemy e : living) {
            h = h * 31 + e.hiddenState();
        }
        return h;
    }

    /** True if {@link #arrive} would find a place for this type now. */
    boolean room(String type) {
        return burrows.room(EnemyTypes.ALL.get(type), modeOf(type));
    }

    // ---- questions of its members

    /** Not to be entered: the base, before the siege. */
    boolean closed(float x, float footY) {
        return !besieged && ctx.layout().inBase(x, footY);
    }

    boolean preySafe() {
        return preySafe;
    }

    List<StructureView> structures() {
        return structures;
    }

    boolean blocksWay(StructureView s) {
        return !s.type().equals("str.platform");
    }

    private static StructureDef typeOf(StructureView s) {
        return s.type().equals(StructureTypes.RAMPART_TURRET.id()) ? StructureTypes.RAMPART_TURRET
                : s.type().equals(StructureTypes.RAMPART_WALL.id()) ? StructureTypes.RAMPART_WALL
                : StructureTypes.ALL.get(s.type());
    }

    static int width(StructureView s) {
        return s.rotation() % 2 == 0 ? typeOf(s).w() : typeOf(s).h();
    }

    static int height(StructureView s) {
        return s.rotation() % 2 == 0 ? typeOf(s).h() : typeOf(s).w();
    }

    /** Where an attack came from, or null for materials, structures long gone and the like. */
    Body bodyOf(int source) {
        if (source == PLAYER) {
            return ctx.player().body();
        }
        for (StructureView s : structures) {
            if (s.id() == source) {
                Body b = new Body(width(s), height(s));
                b.x = s.x();
                b.y = s.y();
                return b;
            }
        }
        Enemy e = enemy(source);
        return e == null ? null : e.body;
    }

    Enemy enemy(int id) {
        for (Enemy e : living) {
            if (e.id == id) {
                return e;
            }
        }
        return null;
    }

    // ---- Enemies

    @Override
    public void tick() {
        keepers.tick();
        if (ctx.tick() % 4 == 0) {
            splash();
        }
        Body prey = ctx.player().body();
        SimWindow window = SimWindow.around(ctx.world(), (int) prey.centerX(), (int) prey.centerY());
        for (Enemy e : living) {
            if (e.gone) {
                continue;
            }
            float x = e.body.centerX();
            float y = e.body.centerY();
            if (!(e instanceof MotherFurnace) && e.distance(prey.centerX(), prey.centerY()) > LOST) {
                e.lose();
            } else if (window.contains((int) x, (int) y)) {
                e.tick();
            } else if (e instanceof MotherFurnace m) {
                m.recover();
            }
        }
        spread();
        bury();
    }

    /** Flying liquid and flames reach enemies too, not only what has settled. */
    private void splash() {
        if (living.isEmpty()) {
            return;
        }
        Debris d = ctx.debris();
        for (int i = 0; i < d.count(); i++) {
            int c = d.cell(i);
            Kind k = Materials.KIND[Cell.mat(c)];
            if (c == 0 || k != Kind.LIQUID && k != Kind.FIRE) {
                continue;
            }
            float x = d.x(i);
            float y = d.y(i);
            for (Enemy e : living) {
                Body b = e.body;
                if (x >= b.x && x < b.x + b.w && y >= b.y && y < b.y + b.h) {
                    e.splash(c);
                }
            }
        }
    }

    /** Keeps them from melting into one. */
    private void spread() {
        for (int i = 0; i < living.size(); i++) {
            Body a = living.get(i).body;
            for (int j = i + 1; j < living.size(); j++) {
                Body b = living.get(j).body;
                float dx = b.centerX() - a.centerX();
                float dy = b.centerY() - a.centerY();
                if (Math.abs(dx) < (a.w + b.w) * 0.4f && Math.abs(dy) < (a.h + b.h) * 0.4f) {
                    float aside = dx < 0 || dx == 0 && (i & 1) == 0 ? -1 : 1;
                    nudge(living.get(i), -aside);
                    nudge(living.get(j), aside);
                }
            }
        }
    }

    private void nudge(Enemy e, float dx) {
        Body b = e.body;
        if (e.weight() < 100 && !e.underway() && ctx.terrain().isFree((int) Math.floor(b.x + dx * 0.5f), (int) Math.floor(b.y), b.w, b.h)
                && !closed(b.centerX() + dx * 0.5f, b.footY())) {
            b.x += dx * 0.5f;
        }
    }

    private void bury() {
        boolean any = false;
        for (Enemy e : living) {
            any |= e.gone;
        }
        if (!any) {
            return;
        }
        List<Enemy> rest = new ArrayList<>(living.size());
        for (Enemy e : living) {
            if (!e.gone) {
                rest.add(e);
            } else if (e.left) {
                refund += e.paid;
                e.paid = 0;
            }
        }
        living = Collections.unmodifiableList(rest);
    }

    @Override
    public int spawn(String type, int x, int footY) {
        EnemyDef def = EnemyTypes.ALL.get(type);
        if (type.equals(BOSS)) {
            Place around = new Place(Place.Type.BOSS_ARENA, "", 4, x, footY, 380, 200);
            for (Place p : ctx.layout().places(Place.Type.BOSS_ARENA)) {
                around = p;
            }
            return spawnBoss(around, x, footY);
        }
        if (living.size() >= LIMIT || !ctx.terrain().isFree(x - def.w() / 2, footY - def.h(), def.w(), def.h())) {
            return NONE;
        }
        int tier = Math.max(1, besieged ? ctx.spec().tier() : ctx.layout().tierAt(x, footY));
        float health = def.health() * (1 + 0.05f * ctx.director().minute()) * TIER_HEALTH[tier] * hazard();
        float power = TIER_DAMAGE[tier];
        int id = nextId++;
        Enemy e = switch (type) {
            case "enm.skitterling" -> new Skitterling(this, id, def, health, power);
            case "enm.borer" -> new Borer(this, id, def, health, power);
            case "enm.cindertick" -> new Cindertick(this, id, def, health, power);
            case "enm.gasbag" -> new Gasbag(this, id, def, health, power);
            case "enm.spitter" -> new Spitter(this, id, def, health, power);
            case "enm.rimeback" -> new Rimeback(this, id, def, health, power);
            case "enm.magmaw" -> new Magmaw(this, id, def, health, power);
            case "enm.lodeback" -> new Lodeback(this, id, def, health, power, tier);
            case "enm.glutton" -> new Glutton(this, id, def, health, power, tier);
            default -> throw new IllegalStateException("No behaviour for " + type);
        };
        add(e, x, footY);
        return id;
    }

    /** The limit does not count for her. */
    int spawnBoss(Place arena, int x, int footY) {
        EnemyDef def = EnemyTypes.ALL.get(BOSS);
        if (!ctx.terrain().isFree(x - def.w() / 2, footY - def.h(), def.w(), def.h())) {
            return NONE;
        }
        int id = nextId++;
        add(new MotherFurnace(this, id, def, def.health() * hazard(), arena), x, footY);
        return id;
    }

    private float hazard() {
        return HAZARD_HEALTH[Math.clamp(ctx.spec().hazard(), 1, 3)];
    }

    private void add(Enemy e, int x, int footY) {
        types.add(e.type());
        e.body.placeFeet(x, footY);
        List<Enemy> more = new ArrayList<>(living);
        more.add(e);
        living = Collections.unmodifiableList(more);
    }

    private static Nav.Mode modeOf(String type) {
        return switch (type) {
            case "enm.skitterling" -> Nav.Mode.CLIMB;
            case "enm.borer" -> Nav.Mode.BORE;
            case "enm.gasbag" -> Nav.Mode.FLY;
            case "enm.rimeback", "enm.lodeback" -> Nav.Mode.HEAVY;
            case "enm.magmaw" -> Nav.Mode.MAGMA;
            default -> Nav.Mode.WALK;
        };
    }

    @Override
    public List<? extends EnemyView> living() {
        return living;
    }

    @Override
    public String typeOf(int id) {
        int at = id - FIRST_ENEMY;
        return at >= 0 && at < types.size() ? types.get(at) : null;
    }

    @Override
    public void repel(int x, int y, int radius) {
        for (Enemy e : living) {
            float dx = e.body.centerX() - x;
            float dy = e.body.centerY() - y;
            if (dx * dx + dy * dy < (float) radius * radius) {
                e.push(dx < 0 ? -240 : 240, -120);
            }
        }
    }

    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        if (attacker == Team.HOSTILE) {
            return NONE;
        }
        Terrain.Hit at = new Terrain.Hit();
        int found = NONE;
        for (Enemy e : living) {
            if (!e.gone && !e.dying() && Sweep.box(e.body, x0, y0, x1, y1, radius, at) && (found == NONE || at.dist < out.dist)) {
                found = e.id;
                out.x = at.x;
                out.y = at.y;
                out.dist = at.dist;
            }
        }
        return found;
    }

    @Override
    public void damage(int target, Damage d) {
        Enemy e = enemy(target);
        if (e != null) {
            e.hurt(d);
            bury();
        }
    }

    @Override
    public void blast(Blast b) {
        for (Enemy e : living) {
            float share = Sweep.blastShare(e.body, b);
            if (share > 0 && !e.gone) {
                float dx = e.body.centerX() - b.x();
                e.hurt(new Damage(b.damage() * share, Damage.Kind.BLAST, b.source(), Math.signum(dx) * 130 * share, -90 * share, 0, 0));
            }
        }
        bury();
    }
}
