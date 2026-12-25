package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * A small empty world with a flat stone floor, made in milliseconds. For tests and scenarios that bring their own scene.
 * The base zone is the middle 420 px, and the
 * player starts at its centre.
 */
public record Arena(int w, int h, int floorY) implements WorldGen, Layout {
    public Arena() {
        this(1024, 512, 320);
    }

    @Override
    public Result generate(RunSpec spec, DoubleConsumer progress) {
        CellWorld world = new CellWorld(w, h);
        for (int y = floorY; y < h; y++) {
            for (int x = 0; x < w; x++) {
                world.put(x, y, y < h - 16 ? Mat.STONE : Mat.BEDROCK);
            }
        }
        world.sleepAll();
        return new Result(world, this, new Report(1, List.of(), 0));
    }

    @Override
    public int baseX() {
        return w / 2;
    }

    @Override
    public int groundY() {
        return floorY;
    }

    @Override
    public int shaftX() {
        return w / 2 + 266;
    }

    @Override
    public int tierAt(int x, int y) {
        return y < floorY ? 0 : 1;
    }

    @Override
    public List<Place> places() {
        return List.of();
    }
}
