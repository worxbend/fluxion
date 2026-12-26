package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.cell.SimWindow;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** Loot lying about. It falls, floats on liquids, burns never and stays for ever, and flies to a player with room for it. */
final class NuggetField {
    /** More than this and new loot joins what already lies nearest. */
    private static final int CAP = 400;
    private static final int LARGEST = 5;
    private static final float GRAVITY = 520;
    private static final float MAX_FALL = 220;
    private static final float PULL = 260;
    private static final float TOUCH = 9;
    /** Glimmer is a reward and no decision, so it comes from further away than ore. */
    private static final float GLIMMER_REACH = 2;
    /** In the siege nobody has time to sweep: it comes from all over the base, a moment after it was seen to fall. */
    private static final float SIEGE_REACH = 400;
    private static final int SIEGE_AGE = 40;
    private static final float SIEGE_PULL = 170;

    /** Takes loot at the player's feet and returns how many units found a place. */
    interface Taker {
        int take(String resourceId, int units, float x, float y);
    }

    private static final class Lump {
        final String resourceId;
        int units;
        float x;
        float y;
        float vx;
        float vy;
        /** Just dropped: flies a moment before it can be pulled in, so it is seen. */
        int age;

        Lump(String resourceId, int units, float x, float y) {
            this.resourceId = resourceId;
            this.units = units;
            this.x = x;
            this.y = y;
        }
    }

    private final RunContext ctx;
    private final Rng rng;
    private final List<Lump> lumps = new ArrayList<>();

    NuggetField(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("loot");
    }

    void drop(String resourceId, int units, float x, float y) {
        long place = ctx.terrain().nearestFree((int) Math.floor(x), (int) Math.floor(y), 1, 1, 12);
        float px = place == Terrain.NOWHERE ? x : Terrain.unpackX(place) + 0.5f;
        float py = place == Terrain.NOWHERE ? y : Terrain.unpackY(place) + 0.5f;
        while (units > 0) {
            Lump near = lumps.size() >= CAP ? nearest(resourceId, px, py) : null;
            if (near != null) {
                near.units += units;
                return;
            }
            int n = Math.min(units, LARGEST);
            Lump l = new Lump(resourceId, n, px, py);
            l.vx = rng.range(-50, 50);
            l.vy = rng.range(-90, -20);
            lumps.add(l);
            units -= n;
        }
    }

    private Lump nearest(String resourceId, float x, float y) {
        Lump best = null;
        float least = Float.MAX_VALUE;
        for (Lump l : lumps) {
            float d = square(l.x - x) + square(l.y - y);
            if (l.resourceId.equals(resourceId) && d < least) {
                least = d;
                best = l;
            }
        }
        return best;
    }

    void tick(RunPhase phase, Taker taker) {
        Body p = ctx.player().body();
        boolean alive = !ctx.player().dead();
        float radius = ctx.stats().get(Stat.PICKUP_RADIUS);
        boolean siege = phase == RunPhase.SIEGE;
        SimWindow window = SimWindow.around(ctx.world(), (int) p.centerX(), (int) p.centerY());
        // What is picked up can drop something new, such as the ore of a card taken at once. That waits for the next tick.
        for (int i = 0, n = lumps.size(); i < n; i++) {
            Lump l = lumps.get(i);
            if (!window.contains((int) l.x, (int) l.y)) {
                continue;
            }
            l.age++;
            float dx = p.centerX() - l.x;
            float dy = p.centerY() - l.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            boolean glimmer = l.resourceId.equals(LootSystem.GLIMMER);
            float near = glimmer ? radius * GLIMMER_REACH : radius;
            float reach = glimmer && siege && l.age > SIEGE_AGE ? Math.max(near, SIEGE_REACH) : near;
            if (alive && l.age > 10 && d <= reach && taker.take(l.resourceId, 0, l.x, l.y) > 0) {
                if (d <= TOUCH) {
                    l.units -= taker.take(l.resourceId, l.units, l.x, l.y);
                    l.vx = 0;
                    l.vy = 0;
                } else {
                    // Straight through rock: loot in reach is never out of reach.
                    float step = Math.min(d, (d > near ? SIEGE_PULL : PULL) * RunContext.DT);
                    l.x += dx / d * step;
                    l.y += dy / d * step;
                    l.vx = 0;
                    l.vy = 0;
                }
            } else {
                fall(l);
            }
        }
        lumps.removeIf(l -> l.units <= 0);
    }

    private void fall(Lump l) {
        float dt = RunContext.DT;
        int x = (int) Math.floor(l.x);
        int y = (int) Math.floor(l.y);
        if (kind(x, y) == Kind.LIQUID) {
            l.vy = Math.max(-40, l.vy - 400 * dt);
            l.vx *= 0.95f;
        } else if (kind(x, y + 1) == Kind.LIQUID && l.vy >= 0) {
            l.vy = 0;
            l.vx *= 0.95f;
        } else {
            l.vy = Math.min(MAX_FALL, l.vy + GRAVITY * dt);
        }
        float nx = l.x + l.vx * dt;
        if (open(nx, l.y)) {
            l.x = nx;
        } else {
            l.vx *= -0.3f;
        }
        // At most four px a tick, one at a time, so nothing is skipped.
        float left = l.vy * dt;
        while (left != 0) {
            float step = Math.clamp(left, -1, 1);
            if (!open(l.x, l.y + step) || step > 0 && ledge(x, l.y, l.y + step)) {
                l.vx = l.vy > 0 ? l.vx * 0.6f : l.vx;
                l.vy = l.vy > 60 ? -l.vy * 0.3f : 0;
                break;
            }
            l.y += step;
            left -= step;
        }
    }

    private boolean open(float x, float y) {
        return ctx.terrain().isFree((int) Math.floor(x), (int) Math.floor(y), 1, 1);
    }

    private boolean ledge(int x, float from, float to) {
        int row = (int) Math.floor(to);
        return row != (int) Math.floor(from) && Materials.is(ctx.world().mat(x, row), Materials.ONE_WAY);
    }

    private Kind kind(int x, int y) {
        return Materials.KIND[ctx.world().mat(x, y)];
    }

    private static float square(float v) {
        return v * v;
    }

    /** Units of a resource waiting to be picked up. */
    int lying(String resourceId) {
        int n = 0;
        for (Lump l : lumps) {
            n += l.resourceId.equals(resourceId) ? l.units : 0;
        }
        return n;
    }

    List<Nugget> all() {
        List<Nugget> list = new ArrayList<>(lumps.size());
        for (Lump l : lumps) {
            list.add(new Nugget(l.resourceId, l.units, l.x, l.y));
        }
        return list;
    }
}
