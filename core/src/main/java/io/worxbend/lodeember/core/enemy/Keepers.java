package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;

/** Enemies that belong to a place: a lodeback at every shrine and the Mother Furnace in her arena. */
final class Keepers {
    /** Guards take their post while they are still off screen. */
    private static final int WAKE_X = 420;
    private static final int WAKE_Y = 320;
    private static final int DOOR = 10;

    private static final class Post {
        final Place place;
        Enemy guard;
        boolean done;

        Post(Place place) {
            this.place = place;
        }
    }

    private final Swarm swarm;
    private final List<Post> posts = new ArrayList<>();
    private final List<Post> arenas = new ArrayList<>();

    Keepers(Swarm swarm) {
        this.swarm = swarm;
        for (Place p : swarm.ctx.layout().places()) {
            if (p.type() == Place.Type.SHRINE) {
                posts.add(new Post(p));
            } else if (p.type() == Place.Type.BOSS_ARENA) {
                arenas.add(new Post(p));
            }
        }
    }

    void tick() {
        Body prey = swarm.ctx.player().body();
        float x = prey.centerX();
        float y = prey.centerY();
        for (Post p : posts) {
            if (p.guard != null && p.guard.gone) {
                p.done = p.guard.slain;
                p.guard = null;
            }
            boolean close = Math.abs(x - p.place.x()) < WAKE_X && Math.abs(y - p.place.y()) < WAKE_Y;
            if (!p.done && p.guard == null && close && swarm.ctx.tick() % 30 == 0) {
                p.guard = guard(p.place);
            }
        }
        for (Post p : arenas) {
            Place a = p.place;
            boolean inside = Math.abs(x - a.x()) < a.w() / 2f - 12 && y > a.y() - a.h() && y <= a.y();
            if (!p.done && inside) {
                p.done = wake(a, x);
            }
        }
    }

    private Enemy guard(Place place) {
        EnemyDef def = EnemyTypes.ALL.get("enm.lodeback");
        for (int dx = 0; dx <= Math.max(24, place.w() / 2); dx += 6) {
            for (int side = -1; side <= 1; side += 2) {
                Enemy e = swarm.enemy(swarm.spawn(def.id(), place.x() + side * dx, place.y()));
                if (e instanceof Lodeback l) {
                    l.guard(place.x());
                    return e;
                }
            }
        }
        return null;
    }

    /** She rises on the far side of the arena and the doors close with slag. */
    private boolean wake(Place a, float playerX) {
        int room = a.w() / 2 - 60;
        int far = a.x() + (playerX < a.x() ? 1 : -1) * Math.min(room, 70);
        // On the floor if there is room anywhere, on top of rubble if not.
        for (int up = 0; up <= 60; up += 4) {
            for (int x : new int[] {far, a.x(), a.x() + room / 2, a.x() - room / 2}) {
                int id = Math.abs(x - playerX) < 50 ? TargetGroup.NONE : swarm.spawnBoss(a, x, a.y() - up);
                if (id != TargetGroup.NONE) {
                    seal(a);
                    return true;
                }
            }
        }
        return false;
    }

    /** Slag in every gap of the arena's border. It is basalt, so the player can always drill out. */
    private void seal(Place a) {
        int x0 = a.x() - a.w() / 2;
        int x1 = a.x() + a.w() / 2;
        int y0 = a.y() - a.h();
        for (int y = y0; y < a.y(); y++) {
            for (int d = 0; d < DOOR; d++) {
                slag(x0 + d, y);
                slag(x1 - 1 - d, y);
            }
        }
        for (int x = x0; x < x1; x++) {
            for (int d = 0; d < DOOR; d++) {
                slag(x, y0 + d);
            }
        }
    }

    private void slag(int x, int y) {
        Body p = swarm.ctx.player().body();
        boolean player = x >= p.x - 1 && x <= p.x + p.w && y >= p.y - 1 && y <= p.footY();
        Kind k = Materials.KIND[swarm.ctx.world().mat(x, y)];
        if (!player && (k == Kind.EMPTY || k == Kind.GAS || k == Kind.FIRE)) {
            swarm.ctx.world().put(x, y, Mat.BASALT);
        }
    }
}
