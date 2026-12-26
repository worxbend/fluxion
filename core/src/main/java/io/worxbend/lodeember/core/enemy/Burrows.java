package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Yield;
import io.worxbend.lodeember.core.util.Rng;

/** Finds places where an enemy may appear: off screen, connected to the player, never close to him. */
final class Burrows {
    /** Half the view, and how far outside it things appear. */
    static final int VIEW_X = 240;
    static final int VIEW_Y = 135;
    static final int MARGIN = 40;
    static final int DEPTH = 120;
    static final int MIN_DISTANCE = 140;
    private static final int MAX_DROP = 40;

    /** @param emerges comes out of the ground in plain sight, so it takes a moment */
    record Spot(int x, int footY, boolean emerges) {}

    private final RunContext ctx;
    private final Swarm swarm;
    private final Rng rng;
    private final float[] point = new float[2];
    private int side;
    /** The one side of the base that a siege comes from, -1 or 1, or 0 for all. */
    int only;

    Burrows(Swarm swarm, Rng rng) {
        this.swarm = swarm;
        this.ctx = swarm.ctx;
        this.rng = rng;
    }

    /** A place for this type, or null if there is none right now. */
    Spot find(EnemyDef def, Nav.Mode mode) {
        if (swarm.besieged() && ctx.layout().inBase(ctx.player().body().centerX(), ctx.player().body().footY())) {
            Spot spot = only == 0 ? null : fromOneSide(def);
            if (spot == null) {
                spot = besiege(def);
            }
            if (spot != null) {
                return spot;
            }
        }
        Spot spot = search(def, mode, true, 60);
        if (spot == null) {
            spot = search(def, mode, false, 80);
        }
        if (spot == null && mode == Nav.Mode.HEAVY) {
            spot = search(def, Nav.Mode.WALK, true, 40);
        }
        boolean digs = mode == Nav.Mode.BORE || mode == Nav.Mode.CLIMB;
        return spot != null || !digs ? spot : pocket(def, mode);
    }

    /** Whether {@link #find} would succeed. Those who dig always get in, and nothing is dug to find out. */
    boolean room(EnemyDef def, Nav.Mode mode) {
        return mode == Nav.Mode.BORE || mode == Nav.Mode.CLIMB || search(def, mode, true, 60) != null
                || search(def, mode, false, 80) != null || mode == Nav.Mode.HEAVY && search(def, Nav.Mode.WALK, true, 40) != null;
    }

    /** Tries nodes at random, in the ring outside the view or anywhere from 140 px on. */
    private Spot search(EnemyDef def, Nav.Mode mode, boolean hidden, int tries) {
        Nav.Field own = swarm.nav.field(mode);
        Nav.Field open = swarm.nav.field(Nav.Mode.OPEN);
        Body p = ctx.player().body();
        int rx = VIEW_X + DEPTH;
        int ry = VIEW_Y + DEPTH;
        for (int i = 0; i < tries; i++) {
            int dx = rng.between(-rx, rx);
            int dy = rng.between(-ry, ry);
            boolean outside = Math.abs(dx) >= VIEW_X + MARGIN || Math.abs(dy) >= VIEW_Y + MARGIN;
            int n = open.at(p.centerX() + dx, p.centerY() + dy);
            if (outside != hidden || !open.reaches(n) || !own.reaches(n)
                    || !swarm.nav.opening(open, n, point)) {
                continue;
            }
            Spot spot = settle(def, mode, (int) point[0], (int) point[1], !hidden);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    /** A place on the ground so many px away, seen or not, that the player could walk to; draws from the stream of the caller. */
    Spot within(EnemyDef def, Rng draw, int min, int max, int tries) {
        Nav.Field open = swarm.nav.field(Nav.Mode.OPEN);
        Body p = ctx.player().body();
        for (int i = 0; i < tries; i++) {
            int dx = draw.between(-max, max);
            int dy = draw.between(-VIEW_Y, VIEW_Y);
            int n = open.at(p.centerX() + dx, p.centerY() + dy);
            if (dx * dx + dy * dy < min * min || dx * dx + dy * dy > max * max || !open.reaches(n)
                    || !swarm.nav.opening(open, n, point)) {
                continue;
            }
            Spot spot = settle(def, Nav.Mode.WALK, (int) point[0], (int) point[1], true);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    /** Fits the body in at a point, on the floor below unless it flies or climbs. */
    private Spot settle(EnemyDef def, Nav.Mode mode, int x, int y, boolean emerges) {
        int left = x - def.w() / 2;
        int top = y - def.h() / 2;
        if (!ctx.terrain().isFree(left, top, def.w(), def.h())) {
            if (ctx.terrain().isFree(left, top - 6, def.w(), def.h())) {
                top -= 6;
            } else {
                return null;
            }
        }
        if (mode != Nav.Mode.FLY) {
            int drop = 0;
            while (drop < MAX_DROP && ctx.terrain().isFree(left, top + def.h(), def.w(), 1)) {
                top++;
                drop++;
            }
            if (drop == MAX_DROP) {
                return null;
            }
        }
        return allowed(def, left, top, mode) ? new Spot(left + def.w() / 2, top + def.h(), emerges) : null;
    }

    private boolean allowed(EnemyDef def, int left, int top, Nav.Mode mode) {
        float x = left + def.w() / 2f;
        float y = top + def.h() / 2f;
        if (swarm.closed(x, top + def.h()) || near(x, y)) {
            return false;
        }
        for (int yy = top; yy <= top + def.h(); yy += 3) {
            int m = ctx.world().mat((int) x, yy);
            boolean liquid = m == Mat.WATER || m == Mat.OIL || m == Mat.CRYO;
            boolean deadly = m == Mat.LAVA || m == Mat.ACID || m == Mat.MOLTEN_GOLD || m == Mat.FIRE;
            if (deadly && mode != Nav.Mode.MAGMA || liquid && (mode == Nav.Mode.MAGMA || mode == Nav.Mode.FLY)) {
                return false;
            }
        }
        return true;
    }

    private boolean near(float x, float y) {
        Body p = ctx.player().body();
        float dx = x - p.centerX();
        float dy = y - p.centerY();
        return dx * dx + dy * dy < MIN_DISTANCE * MIN_DISTANCE;
    }

    /** Hollows out rock near a player who has walled himself in. Only for those who can dig on from there. */
    private Spot pocket(EnemyDef def, Nav.Mode mode) {
        Body p = ctx.player().body();
        Nav.Field own = swarm.nav.field(mode);
        for (int i = 0; i < 40; i++) {
            double angle = rng.unit() * 2 * Math.PI;
            float far = rng.range(MIN_DISTANCE + 10, MIN_DISTANCE + 90);
            int x = (int) (p.centerX() + far * (float) StrictMath.cos(angle));
            int y = (int) (p.centerY() + far * (float) StrictMath.sin(angle));
            int left = x - def.w() / 2;
            int top = y - def.h() / 2;
            if (!allowed(def, left, top, mode) || !own.reaches(own.at(x, y)) && mode == Nav.Mode.BORE
                    || !soft(left, top, def, mode == Nav.Mode.BORE ? 6 : 1.5f)) {
                continue;
            }
            Yield out = new Yield();
            for (int round = 0; round < 2; round++) {
                for (int yy = top; yy < top + def.h(); yy++) {
                    for (int xx = left; xx < left + def.w(); xx++) {
                        ctx.terrain().dig(xx, yy, 0, 12, out);
                    }
                }
            }
            ctx.loot().wasted(out);
            if (ctx.terrain().isFree(left, top, def.w(), def.h())) {
                return new Spot(x, top + def.h(), true);
            }
        }
        return null;
    }

    private boolean soft(int left, int top, EnemyDef def, float hardest) {
        for (int y = top; y < top + def.h(); y++) {
            for (int x = left; x < left + def.w(); x++) {
                int m = ctx.world().mat(x, y);
                if (Nav.hard(m) || io.worxbend.lodeember.core.cell.Materials.DIG_E16[m] > hardest * 16) {
                    return false;
                }
            }
        }
        return true;
    }

    private Spot fromOneSide(EnemyDef def) {
        for (int i = 0; i < 24; i++) {
            Spot spot = beside(def, only);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private Spot beside(EnemyDef def, int which) {
        return drop(def, ctx.layout().baseX() + which * rng.between(250, 360), ctx.layout().groundY() - 120, 200, false);
    }

    /** From the left, from the right and out of the shaft, in turn. */
    private Spot besiege(EnemyDef def) {
        int ground = ctx.layout().groundY();
        for (int i = 0; i < 24; i++) {
            int from = side++ % 5;
            if (from == 4) {
                int x = ctx.layout().shaftX() + rng.between(-4, 4);
                Spot below = drop(def, x, ground + rng.between(30, 110), 160, true);
                if (below != null) {
                    return below;
                }
                continue;
            }
            Spot spot = beside(def, from % 2 == 0 ? -1 : 1);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    /** The first floor below a point. */
    private Spot drop(EnemyDef def, int x, int top, int deepest, boolean emerges) {
        int left = x - def.w() / 2;
        if (!ctx.terrain().isFree(left, top, def.w(), def.h())) {
            return null;
        }
        int y = top;
        while (y < top + deepest && ctx.terrain().isFree(left, y + def.h(), def.w(), 1)) {
            y++;
        }
        return y == top + deepest || !allowed(def, left, y, Nav.Mode.WALK) ? null : new Spot(x, y + def.h(), emerges);
    }
}
