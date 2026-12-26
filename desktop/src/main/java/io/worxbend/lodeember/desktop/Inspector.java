package io.worxbend.lodeember.desktop;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Describes a run in words and numbers, for a tester that cannot rely on pictures alone. Only reads. */
final class Inspector {
    private static final int NEAREST = 12;

    private Inspector() {}

    static Map<String, Object> state(RunView run) {
        Map<String, Object> s = new LinkedHashMap<>();
        PlayerView p = run.player();
        s.put("tick", run.tick());
        s.put("phase", run.phase());
        s.put("paused", run.paused());
        s.put("mission", map("title", run.mission().title(), "task", run.mission().task(), "done", run.mission().done(),
                "target", run.mission().target()));
        s.put("player", map("x", p.body().centerX(), "y", p.body().footY(), "vx", p.body().vx, "vy", p.body().vy,
                "onGround", p.body().onGround, "submerged", p.body().submerged, "health", p.health(), "maxHealth", p.maxHealth(),
                "air", p.air(), "fuel", p.fuel(), "status", p.status(), "anim", p.anim(), "drilling", p.drilling(),
                "dead", p.dead(), "weapons", p.weapons(), "slot", p.weaponSlot(), "utility", p.utility(),
                "utilityAmount", p.utilityAmount()));
        s.put("level", run.level());
        s.put("xp01", run.xp01());
        s.put("offer", run.offer());
        s.put("bag", map("used", run.bag().used(), "capacity", run.bag().capacity(), "contents", run.bag().contents()));
        s.put("director", map("beat", run.director().beat(), "untilSurge", run.director().untilSurge(), "minute", run.director().minute()));
        s.put("tideY", run.tideY() == Integer.MAX_VALUE ? null : run.tideY());
        s.put("siegeLeft", run.siegeLeft());
        s.put("shift", run.shift());
        s.put("channel", run.channel());
        s.put("focus", run.focus());
        s.put("enemyCount", run.enemies().size());
        s.put("enemiesByType", counts(run.enemies()));
        s.put("nearestEnemies", near(run));
        s.put("gates", run.gates());
        s.put("markers", run.markers());
        s.put("nuggets", run.nuggets().size());
        s.put("structures", run.structures());
        s.put("awakeChunks", run.world().awakeChunks());
        s.put("problems", problems(run));
        s.put("hash", Long.toHexString(run.hash()));
        return s;
    }

    /** Things that must never be true, whatever the player does. */
    static List<String> problems(RunView run) {
        List<String> out = new ArrayList<>();
        PlayerView p = run.player();
        check(out, run.world(), "player", p.body(), true);
        if (!Float.isFinite(p.health()) || p.health() > p.maxHealth() + 0.01f) {
            out.add("player health " + p.health() + " of " + p.maxHealth());
        }
        if (p.fuel() < 0 || p.fuel() > 1.001f || p.air() < 0 || p.air() > 1.001f) {
            out.add("fuel " + p.fuel() + " or air " + p.air() + " outside 0 to 1");
        }
        if (run.bag().used() < 0) {
            out.add("bag holds " + run.bag().used());
        }
        for (EnemyView e : run.enemies()) {
            check(out, run.world(), e.type() + " " + e.id(), e.body(), false);
        }
        return out;
    }

    private static void check(List<String> out, CellWorld world, String who, Body b, boolean solid) {
        if (!Float.isFinite(b.x) || !Float.isFinite(b.y) || !Float.isFinite(b.vx) || !Float.isFinite(b.vy)) {
            out.add(who + " has a broken position or speed");
            return;
        }
        int cx = (int) b.centerX();
        int cy = (int) b.centerY();
        if (!world.inside(cx, cy)) {
            out.add(who + " is outside the world at " + cx + ", " + cy);
        } else if (solid && buried(world, b)) {
            out.add(who + " is buried in rock at " + cx + ", " + cy);
        }
    }

    /** More than half of the box is rock. Burrowing enemies may be; the player never. Loose sand may cover anyone. */
    private static boolean buried(CellWorld world, Body b) {
        int solid = 0;
        for (int y = (int) b.y; y < (int) b.y + b.h; y++) {
            for (int x = (int) b.x; x < (int) b.x + b.w; x++) {
                solid += world.inside(x, y) && Materials.KIND[world.mat(x, y)] == Kind.SOLID ? 1 : 0;
            }
        }
        return solid * 2 > b.w * b.h;
    }

    private static Map<String, Integer> counts(List<? extends EnemyView> enemies) {
        Map<String, Integer> out = new TreeMap<>();
        enemies.forEach(e -> out.merge(e.type(), 1, Integer::sum));
        return out;
    }

    private static List<Object> near(RunView run) {
        Body p = run.player().body();
        List<Object> out = new ArrayList<>();
        run.enemies().stream().sorted(Comparator.comparingDouble((EnemyView e) -> distance(p, e.body())).thenComparing(EnemyView::id))
                .limit(NEAREST).forEach(e -> out.add(map("id", e.id(), "type", e.type(), "dx", e.body().centerX() - p.centerX(),
                        "dy", e.body().centerY() - p.centerY(), "health01", e.health01(), "anim", e.anim())));
        return out;
    }

    private static double distance(Body a, Body b) {
        return Math.hypot(a.centerX() - b.centerX(), a.centerY() - b.centerY());
    }

    /**
     * The surroundings as text, one sign per square of {@code step} cells: # rock, $ ore, ~ liquid, ! hot liquid or fire,
     * : gas, comma loose powder, . air, P player, E enemy, G gate, o object.
     */
    static List<String> map(RunView run, int columns, int rows, int step) {
        Body p = run.player().body();
        int left = (int) p.centerX() - columns * step / 2;
        int top = (int) p.centerY() - rows * step / 2;
        char[][] out = new char[rows][columns];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                out[r][c] = square(run.world(), left + c * step, top + r * step, step);
            }
        }
        run.props().forEach(o -> mark(out, (o.x() - left) / step, (o.y() - 1 - top) / step, 'o'));
        run.gates().forEach(g -> mark(out, (g.x() - left) / step, (g.y() - 1 - top) / step, 'G'));
        run.enemies().forEach(e -> mark(out, (int) (e.body().centerX() - left) / step, (int) (e.body().centerY() - top) / step, 'E'));
        mark(out, columns / 2, rows / 2, 'P');
        List<String> lines = new ArrayList<>();
        for (char[] row : out) {
            lines.add(new String(row));
        }
        return lines;
    }

    private static void mark(char[][] out, int c, int r, char sign) {
        if (r >= 0 && r < out.length && c >= 0 && c < out[0].length) {
            out[r][c] = sign;
        }
    }

    /** The most common sign wins, but ore and hot things show up from a quarter on. */
    private static char square(CellWorld world, int x0, int y0, int step) {
        int[] n = new int[128];
        for (int y = y0; y < y0 + step; y++) {
            for (int x = x0; x < x0 + step; x++) {
                n[world.inside(x, y) ? sign(world.mat(x, y)) : '#']++;
            }
        }
        for (char rare : new char[] {'!', '$'}) {
            if (n[rare] * 4 >= step * step) {
                return rare;
            }
        }
        char best = '.';
        for (char s : new char[] {'#', '~', ':', ','}) {
            best = n[s] > n[best] ? s : best;
        }
        return best;
    }

    private static char sign(int mat) {
        if (mat == Mat.AIR) {
            return '.';
        }
        if (Materials.is(mat, Materials.ORE)) {
            return '$';
        }
        if (Materials.is(mat, Materials.HOT) || mat == Mat.FIRE) {
            return '!';
        }
        return switch (Materials.KIND[mat].name()) {
            case "LIQUID" -> '~';
            case "GAS" -> ':';
            case "POWDER" -> ',';
            default -> '#';
        };
    }

    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put((String) pairs[i], pairs[i + 1]);
        }
        return out;
    }
}
