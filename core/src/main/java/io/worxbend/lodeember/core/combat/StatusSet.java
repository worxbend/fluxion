package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Body;

/** The status effects on one body, by the rules of game-design.md 2.3. Used by the player and by every enemy. */
public final class StatusSet {
    /** Seconds each effect lasts, by bit position in {@link Status}. */
    private static final float[] LASTS = {3, 8, 5, 3, 0.5f, 2};
    private static final float BURN = 6;
    private static final float CORRODE = 10;
    private static final float FIREPROOF_WHEN_WET = 1;
    private static final float CHILL_TO_FREEZE = 2;

    private final boolean canFreeze;
    private final float[] left = new float[LASTS.length];
    private float fireproof;
    private float chilledFor;
    private float burn;
    private float corrosion;
    private float contact;
    private int contactMat = Mat.AIR;

    /** @param canFreeze true for enemies */
    public StatusSet(boolean canFreeze) {
        this.canFreeze = canFreeze;
    }

    /** Adds or renews effects for their usual time. */
    public void apply(int bits) {
        apply(bits, 0);
    }

    /**
     * Adds effects, or renews those with less time left. Water puts out fire; a wet body does not catch it for a second.
     *
     * @param seconds how long they last, 0 for the usual time of each
     */
    public void apply(int bits, float seconds) {
        if ((bits & Status.WET) != 0) {
            end(Status.BURNING);
            end(Status.OILED);
            fireproof = FIREPROOF_WHEN_WET;
        }
        for (int i = 0; i < left.length; i++) {
            int bit = 1 << i;
            boolean refused = bit == Status.BURNING && fireproof > 0 || bit == Status.FROZEN && !canFreeze;
            if ((bits & bit) != 0 && !refused) {
                left[i] = Math.max(left[i], seconds > 0 ? seconds : LASTS[i]);
            }
        }
        if ((bits & Status.BURNING) != 0) {
            end(Status.CHILLED);
        }
    }

    /**
     * Picks up effects from the materials the body touched in its last move and lets time pass.
     *
     * @return damage from effects and contact in this tick, before resistances
     */
    public float tick(Body body, float dt) {
        fireproof = Math.max(0, fireproof - dt);
        for (int i = 0; i < left.length; i++) {
            // Oil keeps a fire going at half speed.
            boolean slow = 1 << i == Status.BURNING && has(Status.OILED);
            left[i] = Math.max(0, left[i] - (slow ? dt / 2 : dt));
        }
        apply(contact(body));
        chilledFor = has(Status.CHILLED) ? chilledFor + dt : 0;
        if (canFreeze && chilledFor >= CHILL_TO_FREEZE) {
            chilledFor = 0;
            apply(Status.FROZEN);
        }
        contact = 0;
        contactMat = Mat.AIR;
        for (int m = 0; m < Materials.count(); m++) {
            // Acid hurts through CORRODED, so that it is not counted twice.
            if (m != Mat.ACID && Materials.TOUCH_DAMAGE[m] * dt > contact && body.touches(m)) {
                contact = Materials.TOUCH_DAMAGE[m] * dt;
                contactMat = m;
            }
        }
        burn = has(Status.BURNING) ? (has(Status.OILED) ? 2 * BURN : BURN) * dt : 0;
        corrosion = has(Status.CORRODED) ? CORRODE * dt : 0;
        return contact + burn + corrosion;
    }

    /** Part of the last tick's damage that came from {@link Status#BURNING}. */
    public float burnDamage() {
        return burn;
    }

    /** Part of the last tick's damage that came from {@link Status#CORRODED}. */
    public float acidDamage() {
        return corrosion;
    }

    /** Part of the last tick's damage that came from touching {@link #contactMat}. */
    public float contactDamage() {
        return contact;
    }

    /** The most harmful material touched in the last tick, or air. */
    public int contactMat() {
        return contactMat;
    }

    /** Factor on a hit of this kind: wet bodies conduct, frozen ones shatter. */
    public float taken(Damage.Kind kind) {
        return (kind == Damage.Kind.ARC && has(Status.WET) ? 1.5f : 1) * (has(Status.FROZEN) ? 1.5f : 1);
    }

    private static int contact(Body b) {
        int bits = 0;
        bits |= b.touches(Mat.FIRE) || b.touches(Mat.LAVA) || b.touches(Mat.EMBER) ? Status.BURNING : 0;
        bits |= b.touches(Mat.OIL) ? Status.OILED : 0;
        bits |= b.touches(Mat.WATER) ? Status.WET : 0;
        bits |= b.touches(Mat.CRYO) ? Status.CHILLED : 0;
        bits |= b.touches(Mat.ACID) ? Status.CORRODED : 0;
        return bits;
    }

    public boolean has(int bit) {
        return left[Integer.numberOfTrailingZeros(bit)] > 0;
    }

    public void end(int bit) {
        left[Integer.numberOfTrailingZeros(bit)] = 0;
    }

    /** All {@link Status} bits now in force. */
    public int bits() {
        int bits = 0;
        for (int i = 0; i < left.length; i++) {
            bits |= left[i] > 0 ? 1 << i : 0;
        }
        return bits;
    }

    /** Factor on movement speed. */
    public float speed() {
        return has(Status.FROZEN) ? 0 : has(Status.CHILLED) ? 0.65f : 1;
    }
}
