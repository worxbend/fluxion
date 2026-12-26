package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.cell.CellWorld;
import java.util.Arrays;

/**
 * The headlamp of art-audio.md 6.1. How much light gets through is worked out here once per angle and distance, which
 * is far less work than marching every pixel in a shader; {@link Pipeline} looks it up.
 */
final class Lamp {
    static final int ANGLES = 768;
    static final int STEPS = 100;
    /** Nothing beyond this is lit. */
    static final float REACH = 200;
    private static final float STEP = REACH / STEPS;
    /** Share of the light that survives one step through rock. */
    private static final float ROCK = 0.90f;
    private static final float[] COS = new float[ANGLES];
    private static final float[] SIN = new float[ANGLES];
    /** What is left after so many steps through rock, 0 to 255. After the last entry it is dark. */
    private static final byte[] LEFT;

    static {
        for (int a = 0; a < ANGLES; a++) {
            COS[a] = (float) Math.cos(a * 2 * Math.PI / ANGLES);
            SIN[a] = (float) Math.sin(a * 2 * Math.PI / ANGLES);
        }
        byte[] left = new byte[STEPS];
        int n = 0;
        float t = 1;
        for (; t > 0.02f; t *= ROCK) {
            left[n++] = (byte) Math.round(t * 255);
        }
        left[n++] = (byte) Math.round(t * 255);
        LEFT = Arrays.copyOf(left, n);
    }

    /** 0 to 255, {@code step * ANGLES + angle}. */
    final byte[] through = new byte[ANGLES * STEPS];
    float x;
    float y;
    float aim;

    void shine(CellWorld world, float atX, float atY, float direction) {
        x = atX;
        y = atY;
        aim = direction;
        for (int a = 0; a < ANGLES; a++) {
            int s = 0;
            int depth = 0;
            for (; s < STEPS && depth < LEFT.length - 1; s++) {
                float d = (s + 0.5f) * STEP;
                int cx = (int) Math.floor(atX + COS[a] * d);
                int cy = (int) Math.floor(atY + SIN[a] * d);
                if (WorldPainter.solid(world.mat(cx, cy))) {
                    depth++;
                }
                through[s * ANGLES + a] = LEFT[depth];
            }
            for (; s < STEPS; s++) {
                through[s * ANGLES + a] = 0;
            }
        }
    }

    /** Brightness at a world position, the same formula as in the shader. */
    float at(float wx, float wy) {
        float dx = wx - x;
        float dy = wy - y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d >= REACH) {
            return 0;
        }
        double angle = Math.atan2(dy, dx);
        double off = Math.abs(Math.IEEEremainder(angle - aim, 2 * Math.PI));
        float cone = 1 - ease(0.30f, 0.62f, (float) off);
        float light = 0.80f * (float) Math.exp(-d / 100) + cone * 0.95f * (float) Math.exp(-d / 240);
        int a = Math.floorMod((int) Math.round(angle / (2 * Math.PI) * ANGLES), ANGLES);
        int s = Math.min(STEPS - 1, (int) (d / STEP));
        return light * (through[s * ANGLES + a] & 255) / 255f * (1 - ease(130, REACH, d));
    }

    private static float ease(float from, float to, float v) {
        float t = Math.clamp((v - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
