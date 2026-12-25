package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Joins caves that the player cannot walk between. All caves grow through the rock at once; where two meet, a tunnel is
 * possible, and the shortest ones that join something new are dug.
 */
final class Links {
    /** Caves smaller than this many walk nodes stay closed, as finds for those who dig. */
    private static final int SMALLEST = 34;
    private static final int LONGEST = 46;
    /** Rows above this belong to the sky and the shaft. */
    static final int TOP = 480;

    private final Brush brush;
    private final Builder builder;
    private final Rng rng;
    /** Walk nodes from each needed room to the route, room first. */
    final Map<Room, List<Integer>> ways = new HashMap<>();

    Links(Brush brush, Builder builder, Rng rng) {
        this.brush = brush;
        this.builder = builder;
        this.rng = rng;
    }

    private record Meeting(int length, int a, int b) {}

    /** @return how many tunnels it dug */
    int join(List<Room> rooms) {
        WalkGrid grid = new WalkGrid(brush.world);
        int n = grid.w * grid.h;
        int[] label = new int[n];
        int[] from = new int[n];
        int[] far = new int[n];
        int[] queue = new int[n];
        int size = 0;
        int labels = 0;
        List<Boolean> needed = new ArrayList<>(List.of(false));
        Arrays.fill(from, -1);
        for (int start = 0; start < n; start++) {
            if (!grid.open[start] || label[start] != 0) {
                continue;
            }
            labels++;
            int first = size;
            queue[size++] = start;
            label[start] = labels;
            for (int k = first; k < size; k++) {
                for (int side = 0; side < 4; side++) {
                    int to = grid.neighbour(queue[k], side);
                    if (to >= 0 && grid.open[to] && label[to] == 0) {
                        label[to] = labels;
                        queue[size++] = to;
                    }
                }
            }
            boolean room = false;
            for (Room r : rooms) {
                room |= (r.kind().mustReach() || r.kind() == Room.Kind.LAKE) && hasNode(grid, label, labels, r);
            }
            needed.add(room);
            if (size - first < SMALLEST && !room) {
                size = first;
                needed.set(labels, null);
            }
        }
        List<Meeting> meetings = new ArrayList<>();
        for (int k = 0; k < size; k++) {
            int at = queue[k];
            for (int side = 0; side < 4; side++) {
                int to = grid.neighbour(at, side);
                if (to < 0 || grid.y(to) < TOP || brush.is(grid.x(to), grid.y(to), Brush.SEALED) || needed.get(label[to]) == null) {
                    continue;
                }
                if (label[to] == 0) {
                    label[to] = label[at];
                    from[to] = at;
                    far[to] = far[at] + 1;
                    queue[size++] = to;
                } else if (label[to] != label[at] && at < to) {
                    meetings.add(new Meeting(far[at] + far[to] + 1, at, to));
                }
            }
        }
        meetings.sort((p, q) -> p.length != q.length ? Integer.compare(p.length, q.length)
                : p.a != q.a ? Integer.compare(p.a, q.a) : Integer.compare(p.b, q.b));
        int[] parent = new int[labels + 1];
        Arrays.setAll(parent, i -> i);
        int dug = 0;
        for (Meeting m : meetings) {
            int a = root(parent, label[m.a]);
            int b = root(parent, label[m.b]);
            if (a == b || m.length > LONGEST && !needed.get(a) && !needed.get(b)) {
                continue;
            }
            parent[a] = b;
            needed.set(b, needed.get(a) || needed.get(b));
            dig(grid, from, m);
            dug++;
        }
        return dug;
    }

    /** Reserves a way from every needed room to the route, with places to rest, so that nothing later blocks it. */
    void protect(Plan plan) {
        WalkGrid grid = new WalkGrid(brush.world);
        int[] from = new int[grid.w * grid.h];
        Arrays.fill(from, -2);
        int[] queue = new int[from.length];
        int size = 0;
        for (int i = 0; i < plan.route.size(); i++) {
            int at = grid.node(plan.route.x()[i], plan.route.y()[i]);
            if (from[at] == -2 && grid.open[at]) {
                from[at] = -1;
                queue[size++] = at;
            }
        }
        for (int k = 0; k < size; k++) {
            for (int side = 0; side < 4; side++) {
                int to = grid.neighbour(queue[k], side);
                if (to >= 0 && grid.open[to] && from[to] == -2) {
                    from[to] = queue[k];
                    queue[size++] = to;
                }
            }
        }
        for (Room r : plan.rooms) {
            if (!r.kind().mustReach()) {
                continue;
            }
            List<Integer> path = new ArrayList<>();
            ways.put(r, path);
            for (int at = grid.entry(r); at >= 0 && from[at] != -2; at = from[at]) {
                path.add(at);
                brush.flag(grid.x(at) - 9, grid.y(at) - 15, 18, 24, Brush.TUNNEL);
            }
        }
        // Only now: a pillar for one way must not stand in another.
        for (Room r : plan.rooms) {
            List<Integer> path = ways.getOrDefault(r, List.of());
            if (path.size() > 1) {
                float[] x = new float[path.size()];
                float[] y = new float[path.size()];
                for (int i = 0; i < x.length; i++) {
                    x[i] = grid.x(path.get(i));
                    y[i] = grid.y(path.get(i));
                }
                builder.ledges(new Tube(x, y));
            }
        }
    }

    private static boolean hasNode(WalkGrid grid, int[] label, int wanted, Room r) {
        for (int y = r.top() + 12; y < r.y(); y += WalkGrid.STEP) {
            for (int x = r.left() + 8; x < r.right() - 4; x += WalkGrid.STEP) {
                if (label[grid.node(x, y)] == wanted) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private void dig(WalkGrid grid, int[] from, Meeting m) {
        List<Integer> path = new ArrayList<>();
        for (int k = m.a; k >= 0; k = from[k]) {
            path.addFirst(k);
        }
        for (int k = m.b; k >= 0; k = from[k]) {
            path.add(k);
        }
        Tube t = smooth(grid, path);
        builder.carve(t, 12, Brush.TUNNEL);
        builder.ledges(t);
    }

    /** A soft line through a staircase of nodes, with a little sway. */
    Tube smooth(WalkGrid grid, List<Integer> path) {
        int n = path.size();
        float[] x = new float[n];
        float[] y = new float[n];
        float phase = rng.range(0, 6);
        float sway = Math.min(7, n * 0.5f);
        for (int i = 0; i < n; i++) {
            float sx = 0;
            float sy = 0;
            int m = Math.min(3, Math.min(i, n - 1 - i));
            for (int k = i - m; k <= i + m; k++) {
                sx += grid.x(path.get(k));
                sy += grid.y(path.get(k));
            }
            boolean end = m == 0;
            x[i] = sx / (2 * m + 1);
            y[i] = sy / (2 * m + 1) + (end ? 0 : sway * (float) StrictMath.sin(phase + i * 0.55f));
        }
        return Tube.through(x, y, 1);
    }
}
