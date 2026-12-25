package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.cell.CellWorld;

/** Follows the player with a little lead towards the aim. Always on whole px. */
final class Camera {
    private static final float LEAD = 0.15f;
    private static final float EASE = 0.12f;

    private float x;
    private float y;
    private boolean placed;
    int left;
    int top;

    void follow(PlayerView p, CellWorld world) {
        float bodyX = p.body().centerX();
        float bodyY = p.body().centerY();
        float goalX = bodyX + Math.clamp(p.aimX() - bodyX, -240, 240) * LEAD;
        float goalY = bodyY + Math.clamp(p.aimY() - bodyY, -135, 135) * LEAD - 10;
        // Snap at the start and after a teleport.
        if (!placed || Math.abs(goalX - x) > Canvas.W || Math.abs(goalY - y) > Canvas.H) {
            x = goalX;
            y = goalY;
            placed = true;
        }
        x += (goalX - x) * EASE;
        y += (goalY - y) * EASE;
        left = Math.clamp(Math.round(x) - Canvas.W / 2, 0, Math.max(0, world.w - Canvas.W));
        top = Math.clamp(Math.round(y) - Canvas.H / 2, 0, Math.max(0, world.h - Canvas.H));
    }
}
