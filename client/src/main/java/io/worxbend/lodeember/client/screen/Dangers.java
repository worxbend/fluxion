package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Where it hurts from: a red arc around the player for each hit, and the attacks about to come from outside the picture. */
final class Dangers {
    static final int LIFE = 30;
    static final int MOST = 3;
    /** From the player's middle to the arc, canvas px. */
    private static final int RADIUS = 26;
    private static final double HALF_ARC = Math.toRadians(25);
    /** World px. */
    private static final float REACH = 260;
    private static final int MOST_THREATS = 2;

    private static final class Hurt {
        final String by;
        float x;
        float y;
        float amount;
        int age;

        Hurt(GameEvent.PlayerHurt h) {
            by = h.by();
            x = h.x();
            y = h.y();
            amount = h.amount();
        }
    }

    private final List<Hurt> hurts = new ArrayList<>();

    void hurt(GameEvent.PlayerHurt h) {
        if (Float.isNaN(h.x()) || Float.isNaN(h.y())) {
            return;
        }
        hurts.removeIf(o -> o.by != null && o.by.equals(h.by()) && Math.hypot(o.x - h.x(), o.y - h.y()) < 30);
        hurts.addFirst(new Hurt(h));
        while (hurts.size() > MOST) {
            hurts.removeLast();
        }
    }

    void tick() {
        hurts.forEach(h -> h.age++);
        hurts.removeIf(h -> h.age >= LIFE);
    }

    int arcs() {
        return hurts.size();
    }

    /** How strong an arc is drawn: at once and then fading, or without any jump for those who want fewer flashes. */
    static float strength(float amount, int age, boolean soft) {
        float t = age / (float) LIFE;
        float shape = soft ? (float) Math.sin(Math.PI * t) : Math.min(1, (1 - t) * 2);
        return Math.clamp(0.45f + amount / 30, 0, 1) * shape;
    }

    /** @param x the player's middle on the canvas @param y the same */
    void draw(Canvas c, Body player, float x, float y, boolean soft) {
        for (Hurt h : hurts) {
            double middle = Math.atan2(h.y - player.centerY(), h.x - player.centerX());
            float alpha = strength(h.amount, h.age, soft);
            int steps = (int) (2 * HALF_ARC * RADIUS * 1.5);
            for (int pass = 0; pass < 2; pass++) {
                float lastX = Float.NaN;
                float lastY = Float.NaN;
                for (int i = 0; i <= steps; i++) {
                    double a = middle - HALF_ARC + 2 * HALF_ARC * i / steps;
                    float ax = Math.round(x + (float) Math.cos(a) * RADIUS);
                    float ay = Math.round(y + (float) Math.sin(a) * RADIUS);
                    if (ax == lastX && ay == lastY) {
                        continue;
                    }
                    lastX = ax;
                    lastY = ay;
                    if (pass == 0) {
                        c.fill(ax - 1, ay - 1, 4, 4, Palette.INK[0], alpha * 0.35f);
                    } else {
                        c.fill(ax, ay, 2, 2, Palette.HEALTH[4], alpha);
                    }
                }
            }
        }
    }

    /** True while an enemy winds up or carries out an attack that can be answered by moving. */
    static boolean attacks(EnemyView e) {
        return switch (e.type()) {
            case "enm.cindertick" -> e.anim().equals("fuse");
            case "enm.borer" -> e.anim().equals("telegraph");
            case "enm.lodeback" -> e.anim().equals("charge");
            case "enm.magmaw" -> e.anim().equals("leap");
            default -> false;
        };
    }

    /** The nearest attackers in reach that the picture does not show, at most two. */
    static List<EnemyView> threats(RunView run, float left, float top, float right, float bottom) {
        Body b = run.player().body();
        List<EnemyView> found = new ArrayList<>();
        for (EnemyView e : run.enemies()) {
            Body o = e.body();
            boolean seen = o.x + o.w > left + 4 && o.x < right - 4 && o.y + o.h > top + 4 && o.y < bottom - 4;
            if (!seen && attacks(e) && far(o, b) <= REACH) {
                found.add(e);
            }
        }
        found.sort(Comparator.comparingDouble(e -> far(e.body(), b)));
        return found.subList(0, Math.min(MOST_THREATS, found.size()));
    }

    private static double far(Body a, Body b) {
        return Math.hypot(a.centerX() - b.centerX(), a.centerY() - b.centerY());
    }
}
