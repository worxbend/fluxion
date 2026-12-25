package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;

/** Freezes cells at once, where the cryo lance points. */
final class Frost {
    private Frost() {}

    /**
     * Water to ice, lava to obsidian, molten gold to gold, ember to quenched ember; fire goes out.
     *
     * @param spare cells in this box stay as they are, so that nobody freezes himself in
     * @return cells changed
     */
    static int at(CellWorld world, int cx, int cy, int radius, Body spare) {
        int changed = 0;
        for (int y = cy - radius; y <= cy + radius; y++) {
            for (int x = cx - radius; x <= cx + radius; x++) {
                int dx = x - cx;
                int dy = y - cy;
                if (dx * dx + dy * dy > radius * radius
                        || x >= spare.x - 1 && x <= spare.x + spare.w && y >= spare.y - 1 && y <= spare.y + spare.h) {
                    continue;
                }
                int c = world.get(x, y);
                int m = Cell.mat(c);
                int next = frozen(m);
                if (next != m) {
                    world.put(x, y, next);
                    changed++;
                } else if (Cell.burning(c)) {
                    world.set(x, y, c & ~Cell.BURNING);
                    changed++;
                }
            }
        }
        return changed;
    }

    private static int frozen(int mat) {
        return switch (mat) {
            case Mat.WATER -> Mat.ICE;
            case Mat.LAVA -> Mat.OBSIDIAN;
            case Mat.MOLTEN_GOLD -> Mat.GOLD;
            case Mat.EMBER -> Mat.EMBER_QUENCHED;
            case Mat.FIRE -> Mat.AIR;
            default -> mat;
        };
    }
}
