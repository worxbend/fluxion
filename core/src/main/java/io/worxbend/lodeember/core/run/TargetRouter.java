package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Enemies;
import io.worxbend.lodeember.core.api.Player;
import io.worxbend.lodeember.core.api.Structures;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;

/** Joins the three kinds of target. */
record TargetRouter(Player player, Structures structures, Enemies enemies) implements TargetGroup {
    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        int found = NONE;
        Terrain.Hit hit = new Terrain.Hit();
        for (TargetGroup group : new TargetGroup[] {player, structures, enemies}) {
            int id = group.sweep(attacker, x0, y0, x1, y1, radius, hit);
            if (id != NONE && (found == NONE || hit.dist < out.dist)) {
                found = id;
                out.x = hit.x;
                out.y = hit.y;
                out.dist = hit.dist;
            }
        }
        return found;
    }

    @Override
    public void damage(int target, Damage damage) {
        if (target >= FIRST_ENEMY) {
            enemies.damage(target, damage);
        } else if (target >= FIRST_STRUCTURE) {
            structures.damage(target, damage);
        } else if (target == PLAYER) {
            player.damage(target, damage);
        }
    }

    @Override
    public void blast(Blast blast) {
        player.blast(blast);
        structures.blast(blast);
        enemies.blast(blast);
    }
}
