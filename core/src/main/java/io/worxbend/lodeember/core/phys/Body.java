package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Cell;

/** A box that moves through the cells. {@code x, y} is the top left corner in px, speeds are px/s. Mutable and reused. */
public final class Body {
    public float x;
    public float y;
    public float vx;
    public float vy;
    public final int w;
    public final int h;
    /** Ledges up to this high are walked over. */
    public int stepUp = 4;
    /** Drops up to this deep are followed instead of falling. */
    public int stepDown = 4;
    /** Settled powder up to this high, counted from the feet, is pushed aside instead of being in the way. */
    public int looseStep;
    /** Set by the owner: fall through one-way floors this tick. */
    public boolean dropThrough;

    // Results of the last Terrain.move.
    public boolean onGround;
    public boolean hitLeft;
    public boolean hitRight;
    public boolean hitCeiling;
    /** Share of the box in liquid, 0 to 1. */
    public float submerged;
    /** Material of most of that liquid, or air. */
    public int liquidMat;
    public int groundMat;
    /** Cells of falling powder inside the box. 30 or more is a cave-in: 20 damage. */
    public int fallingCells;
    /** One bit per material id touched, ids 0 to 127. */
    public long touchLo;
    public long touchHi;

    public Body(int w, int h) {
        this.w = w;
        this.h = h;
        looseStep = Math.min(6, h * 3 / 8);
    }

    public float centerX() {
        return x + w * 0.5f;
    }

    public float centerY() {
        return y + h * 0.5f;
    }

    public float footY() {
        return y + h;
    }

    public void placeFeet(float centerX, float footY) {
        x = centerX - w * 0.5f;
        y = footY - h;
        vx = 0;
        vy = 0;
    }

    public boolean touches(int mat) {
        return ((mat < 64 ? touchLo : touchHi) >>> (mat & 63) & 1) != 0;
    }

    void touch(int cell) {
        int mat = cell & Cell.MAT_MASK;
        if (mat < 64) {
            touchLo |= 1L << mat;
        } else {
            touchHi |= 1L << mat;
        }
    }
}
