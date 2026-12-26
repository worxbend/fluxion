package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Caches;
import io.worxbend.lodeember.core.phys.Body;

/**
 * A prize on legs: full of ore, harmless, and off as soon as it notices somebody. It stops for breath, so whoever keeps
 * after it gets it; after a while it digs itself in and is gone. Fire turns part of its ore into glimmer.
 */
final class Glutton extends Walker {
    /** Seconds from its first bite to the hole it leaves by. */
    static final float STAY = 28;
    /** Seconds more, if it is in the air all that time. */
    private static final float LATEST = 2;
    private static final float CHEW = 6;
    private static final float SHY = 60;
    private static final float RUN = 2.8f;
    private static final float PANT = 1.2f;
    private static final float CHEW_EVERY = 0.7f;
    private static final int LEAP = 26;
    /** Less than this far in this time, and it gives up running. */
    private static final float CORNERED = 30;
    private static final float CORNERED_AFTER = 2;
    private static final float CALLED = 200;

    /** Every so much damage shakes out so many units. */
    static final int SHAKE_DAMAGE = 15;
    static final int SHAKE_UNITS = 2;
    static final int GLIMMER = 15;
    /** While it flees it loses a unit of its hoard every so many seconds: a chase always pays. */
    static final float SPILL_EVERY = 1.5f;
    private static final int GOLD_CELLS = 60;

    private final int tier;
    private float age;
    private float chewed;
    private float munch;
    private boolean fleeing;
    /** Seconds into the present run and the breath after it. */
    private float stride;
    private float anchorX;
    private float anchorY;
    private float anchored;
    private int shaken;
    private float spill;
    private int spilt;
    private boolean called;

    Glutton(Swarm swarm, int id, EnemyDef def, float health, float power, int tier) {
        super(swarm, id, def, "chew", health, power);
        this.tier = tier;
        body.stepUp = 6;
        body.stepDown = 6;
    }

    /** Units in its belly, besides what damage shakes out of it: it leaves them on its way and, when it dies, the rest. */
    static int hoard(int tier) {
        return tier >= 4 ? 12 : 18;
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.WALK;
    }

    /** It is not after the player, so making no way towards him is no reason to burrow. */
    @Override
    boolean roams() {
        return false;
    }

    /** What digs itself in is gone. */
    @Override
    boolean comesBack() {
        return false;
    }

    @Override
    void think() {
        age += DT;
        shake();
        Body prey = ctx.player().body();
        float away = distance(prey.centerX(), prey.centerY());
        if (!called && away < CALLED && sees()) {
            called = true;
            ctx.events().emit(new GameEvent.Notice("msg.joy.glutton"));
        }
        if (age >= STAY && (rests() || age >= STAY + LATEST)) {
            goUnder();
        } else if (fleeing) {
            flee(prey);
        } else {
            chew(away);
        }
    }

    private void chew(float away) {
        show("chew");
        walk(0, 0);
        chewed += DT;
        munch -= DT;
        if (munch <= 0) {
            munch += CHEW_EVERY;
            cue("sfx.glutton_chew");
        }
        if (chewed >= CHEW || away < SHY) {
            bolt();
        }
    }

    private void bolt() {
        if (!fleeing) {
            fleeing = true;
            stride = 0;
            anchor();
        }
    }

    /** Not in the middle of a leap: nobody digs a hole into the air. */
    private boolean rests() {
        return body.onGround || body.submerged > 0.35f;
    }

    private void anchor() {
        anchorX = body.centerX();
        anchorY = body.centerY();
        anchored = 0;
    }

    private void flee(Body prey) {
        anchored += DT;
        if (anchored >= CORNERED_AFTER) {
            if (distance(anchorX, anchorY) >= CORNERED) {
                anchor();
            } else if (rests()) {
                goUnder();
                return;
            }
        }
        spill();
        stride = (stride + DT) % (RUN + PANT);
        if (stride >= RUN) {
            show("pant");
            walk(0, 0);
            return;
        }
        show("run");
        float to = body.centerX() < prey.centerX() ? -100 : 100;
        head(body.centerX() + to, body.centerY(), def.speed(), LEAP, false);
    }

    private void spill() {
        spill += DT;
        if (spill >= SPILL_EVERY && spilt < hoard(tier)) {
            spill -= SPILL_EVERY;
            spilt++;
            ctx.loot().drop(ore(), 1, body.centerX(), body.centerY());
        }
    }

    @Override
    void onHurt(Damage d) {
        shake();
        bolt();
    }

    /** Pays for the damage so far, whatever did it. */
    private void shake() {
        int due = (int) (Math.min(maxHealth, maxHealth - health) / SHAKE_DAMAGE);
        if (due > shaken) {
            ctx.loot().drop(ore(), SHAKE_UNITS * (due - shaken), body.centerX(), body.centerY());
            shaken = due;
        }
    }

    private String ore() {
        return Caches.ore(tier).resourceId();
    }

    @Override
    void onDeath() {
        shake();
        boolean burnt = effects.has(Status.BURNING);
        float x = body.centerX();
        float y = body.centerY();
        int left = (hoard(tier) - spilt) / (burnt ? 2 : 1);
        if (left > 0) {
            ctx.loot().drop(ore(), left, x, y);
        }
        ctx.loot().drop("res.glimmer", GLIMMER * (burnt ? 2 : 1), x, y);
        for (int i = 0; i < GOLD_CELLS && burnt && tier == 2; i++) {
            ctx.debris().spray(Mat.MOLTEN_GOLD, x, y, swarm.rng.range(-60, 60), swarm.rng.range(-130, -20));
        }
    }

    @Override
    int hiddenState() {
        int h = (spilt * 31 + shaken) * 4 + (fleeing ? 2 : 0) + (called ? 1 : 0);
        for (float f : new float[] {age, chewed, munch, spill, stride, anchorX, anchorY, anchored}) {
            h = h * 31 + Float.floatToIntBits(f);
        }
        return h;
    }
}
