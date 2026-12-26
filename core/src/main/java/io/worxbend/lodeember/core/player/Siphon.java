package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.util.Rng;

/**
 * Sucks one liquid into a tank and sprays it out again. Which of the two is decided when the key goes down. Molten gold
 * goes into the bag instead, except while a crucible waits for it.
 */
final class Siphon {
    static final int TANK = 400;
    static final int REACH = 48;
    static final float SUCK = 500;
    static final float SPRAY = 600;
    /** The aim point has to be this close to liquid. */
    static final int NEAR = 6;
    /** The mouth pulls from a little further once it runs, so that it does not stall as the level sinks. */
    private static final int MOUTH = 9;
    /** Too small to pull liquid through a wall. */
    private static final int SHUT_MOUTH = 4;
    /** A second try from this far above the hands looks over the lip of a pool. */
    private static final int OVERHEAD = 7;
    static final int GOLD_CELLS = 32;
    static final int GOLD_UNITS = 4;
    private static final float SPRAY_SPEED = 270;
    /** Leave room among the flying pixels, or a full sky would swallow what is sprayed. */
    private static final int CROWDED = 3600;
    private static final int BEAM_TICKS = 4;

    private enum Mode { IDLE, SUCK, SPRAY }

    private final RunContext ctx;
    private final Rng rng;
    private final Terrain.Hit hit = new Terrain.Hit();
    private Mode mode = Mode.IDLE;
    private int mat = Mat.AIR;
    private int held;
    private float carry;
    private int goldCells;
    private int beam;
    private boolean toldFull;

    Siphon(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("siphon");
    }

    int held() {
        return held;
    }

    int mat() {
        return held == 0 ? Mat.AIR : mat;
    }

    void release() {
        mode = Mode.IDLE;
        carry = 0;
        toldFull = false;
    }

    /** One tick with the key down. */
    void hold(Aim aim, float dt) {
        if (mode == Mode.IDLE) {
            boolean liquid = wanted((int) Math.floor(aim.targetX()), (int) Math.floor(aim.targetY()), NEAR) != Mat.AIR;
            mode = liquid ? Mode.SUCK : Mode.SPRAY;
        }
        if (mode == Mode.SUCK) {
            suck(aim, dt);
        } else {
            spray(aim, dt);
        }
    }

    private void suck(Aim aim, float dt) {
        carry += SUCK * dt;
        int want = (int) carry;
        carry -= want;
        float reach = Math.min(aim.distance(), REACH);
        int x = (int) Math.floor(aim.atX(reach));
        int y = (int) Math.floor(aim.atY(reach));
        int mouth = MOUTH;
        if (blocked(aim, 0, x, y) && blocked(aim, OVERHEAD, x, y)) {
            // Behind rock nothing is in reach but what laps at its near side.
            x = hit.x + hit.nx;
            y = hit.y + hit.ny;
            mouth = SHUT_MOUTH;
        }
        int liquid = wanted(x, y, mouth);
        if (liquid == Mat.AIR) {
            return;
        }
        boolean bag = liquid == Mat.MOLTEN_GOLD && !tankTakesGold();
        int got = ctx.terrain().siphon(x, y, mouth, liquid, bag ? want : Math.min(want, TANK - held), hit);
        if (bag) {
            stow(got, aim);
        } else if (got > 0) {
            mat = liquid;
            held += got;
        }
        if (got > 0 && beam++ % BEAM_TICKS == 0) {
            ctx.events().emit(new GameEvent.Beam("vfx.siphon", x + 0.5f, y + 0.5f, aim.x(), aim.y()));
        }
    }

    private boolean blocked(Aim aim, float up, int x, int y) {
        return ctx.terrain().raycast(aim.x(), aim.y() - up, x + 0.5f, y + 0.5f, hit);
    }

    private void stow(int cells, Aim aim) {
        goldCells += cells;
        int units = goldCells / GOLD_CELLS * GOLD_UNITS;
        goldCells %= GOLD_CELLS;
        if (units == 0) {
            return;
        }
        int fits = ctx.loot().stow("res.gold", units);
        if (fits < units) {
            ctx.loot().drop("res.gold", units - fits, aim.x(), aim.y());
        }
    }

    /** The nearest liquid that can be taken now, or air. */
    private int wanted(int x, int y, int radius) {
        int best = Mat.AIR;
        int bestD = Integer.MAX_VALUE;
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int d = dx * dx + dy * dy;
                if (d > radius * radius || d >= bestD) {
                    continue;
                }
                int m = ctx.world().mat(x + dx, y + dy);
                if (Materials.KIND[m] == Kind.LIQUID && takes(m)) {
                    best = m;
                    bestD = d;
                }
            }
        }
        return best;
    }

    private boolean takes(int m) {
        if (m == Mat.MOLTEN_GOLD && !tankTakesGold()) {
            boolean room = ctx.loot().bag().used() < ctx.loot().bag().capacity();
            if (!room && !toldFull) {
                toldFull = true;
                ctx.events().emit(new GameEvent.Notice("msg.bag_full"));
            }
            return room;
        }
        return held == 0 || m == mat && held < TANK;
    }

    /** Only for the crucible, and only while there is room. */
    private boolean tankTakesGold() {
        return ctx.spec().contractId().equals("msn.crucible") && (held == 0 || mat == Mat.MOLTEN_GOLD && held < TANK);
    }

    private void spray(Aim aim, float dt) {
        carry += SPRAY * dt;
        int want = Math.min((int) carry, held);
        carry -= (int) carry;
        float mx = aim.atX(8);
        float my = aim.atY(8);
        if (Materials.blocks(ctx.world().mat((int) Math.floor(mx), (int) Math.floor(my)))) {
            return;
        }
        for (int i = 0; i < want && ctx.debris().count() < CROWDED; i++) {
            float angle = rng.range(-0.07f, 0.07f);
            float speed = SPRAY_SPEED * rng.range(0.8f, 1);
            // Spread along the way of one tick, so that the jet is a stream and not a row of blobs.
            float ahead = i * SPRAY_SPEED * dt / 10;
            ctx.debris().spray(mat, mx + aim.dx() * ahead, my + aim.dy() * ahead, aim.turnedX(angle) * speed,
                    aim.turnedY(angle) * speed);
            held--;
        }
    }
}
