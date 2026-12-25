package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.phys.Body;

/** Where the hands are and where they point, worked out once per tick. {@code dx, dy} has length 1. */
record Aim(float x, float y, float dx, float dy, float distance, float targetX, float targetY) {
    static Aim of(Body body, float targetX, float targetY) {
        float x = body.centerX();
        float y = body.centerY();
        float dx = targetX - x;
        float dy = targetY - y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        return d < 0.5f ? new Aim(x, y, 1, 0, d, targetX, targetY) : new Aim(x, y, dx / d, dy / d, d, targetX, targetY);
    }

    float atX(float along) {
        return x + dx * along;
    }

    float atY(float along) {
        return y + dy * along;
    }

    /** x of the direction turned by an angle. */
    float turnedX(float angle) {
        return dx * (float) StrictMath.cos(angle) - dy * (float) StrictMath.sin(angle);
    }

    float turnedY(float angle) {
        return dx * (float) StrictMath.sin(angle) + dy * (float) StrictMath.cos(angle);
    }
}
