package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.gen.LayeredWorldGen;
import java.lang.management.ManagementFactory;
import java.util.Arrays;

/**
 * What painting a frame costs, without a window: light and picture of a generated world while the camera sinks through
 * all layers. Prints the median processor time per frame, and a hash that must not change with a change for speed.
 * Argument: frames per round. Run it before and after a change.
 */
final class PaintBench {
    private PaintBench() {}

    public static void main(String[] args) {
        int frames = args.length > 0 ? Integer.parseInt(args[0]) : 300;
        var made = new LayeredWorldGen().generate(new RunSpec(7, "msn.haul", 2, "res.iron", 60, 1, false), _ -> { });
        CellWorld world = made.world();
        int ground = made.layout().groundY();
        LightGrid grid = new LightGrid();
        WorldPainter painter = new WorldPainter();
        Lamp lamp = new Lamp();
        Settings settings = new Settings();
        for (int round = 0; round < 6; round++) {
            double[] light = new double[frames];
            double[] paint = new double[frames];
            double[] beam = new double[frames];
            long hash = 7;
            var cpu = ManagementFactory.getThreadMXBean();
            for (int f = 0; f < frames; f++) {
                int left = 300 + f * 1100 / frames;
                int top = ground - 200 + (int) ((world.h - ground - 100L) * f / frames);
                long a = cpu.getCurrentThreadCpuTime();
                grid.read(world, left, top);
                grid.source(left + 240, top + 135, 0xffe0b0, 1);
                grid.flow(4);
                long b = cpu.getCurrentThreadCpuTime();
                painter.paint(world, grid, new WorldPainter.Scene(left, top, ground, 1000 + f, 1, false, false, left + 240, top + 135), settings);
                long c = cpu.getCurrentThreadCpuTime();
                lamp.shine(world, left + 240.5f, top + 135.5f, 0);
                long d = cpu.getCurrentThreadCpuTime();
                light[f] = (b - a) / 1e6;
                paint[f] = (c - b) / 1e6;
                beam[f] = (d - c) / 1e6;
                hash = hash * 31 + Arrays.hashCode(painter.pixels);
                hash = hash * 31 + Arrays.hashCode(painter.mask);
                hash = hash * 31 + Arrays.hashCode(grid.light);
                hash = hash * 31 + Arrays.hashCode(lamp.through);
            }
            System.out.printf("round %d: light %.2f, picture %.2f, lamp %.2f ms, hash %016x%n", round, median(light), median(paint), median(beam), hash);
        }
    }

    private static double median(double[] v) {
        double[] sorted = v.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }
}
