package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Draws whole worlds for people to look at. Not part of the checks. Arguments: folder, seed, contract id, tier, then
 * any number of crops {@code x,y,w,h}. Writes the world at half size in two pictures and each crop at full size.
 */
final class WorldPicture {
    private static final int[] COLOR = new int[Mat.MAX];

    static {
        Arrays.fill(COLOR, 0xFF00FF);
        COLOR[Mat.AIR] = 0x16131c;
        COLOR[Mat.LOAM] = 0x6b4a34;
        COLOR[Mat.CLAY] = 0x8a5a3c;
        COLOR[Mat.SAND] = 0xd9b56a;
        COLOR[Mat.GRAVEL] = 0x8b8794;
        COLOR[Mat.STONE] = 0x5d6070;
        COLOR[Mat.SANDSTONE] = 0xa07838;
        COLOR[Mat.BASALT] = 0x3e3440;
        COLOR[Mat.QUARTZ] = 0xcfd3e6;
        COLOR[Mat.OBSIDIAN] = 0x241a30;
        COLOR[Mat.ROOT] = 0x8f6a3e;
        COLOR[Mat.MOSS] = 0x5c9440;
        COLOR[Mat.SNOW] = 0xffffff;
        COLOR[Mat.ICE] = 0x7fb4d8;
        COLOR[Mat.ASH] = 0x9a94a0;
        COLOR[Mat.WATER] = 0x2f6fd0;
        COLOR[Mat.OIL] = 0x000000;
        COLOR[Mat.ACID] = 0x9cf03c;
        COLOR[Mat.LAVA] = 0xff7a1c;
        COLOR[Mat.METHANE] = 0x44603c;
        COLOR[Mat.IRON] = 0xe08070;
        COLOR[Mat.COAL] = 0x2b2b30;
        COLOR[Mat.GOLD] = 0xffd83c;
        COLOR[Mat.BLASTSPAR] = 0xff4fa0;
        COLOR[Mat.RIMEGLASS] = 0x50ffe8;
        COLOR[Mat.EMBER] = 0xff3010;
        COLOR[Mat.BUILT_METAL] = 0xa0b0b8;
        COLOR[Mat.BEDROCK] = 0x0b0b10;
    }

    private WorldPicture() {}

    public static void main(String[] args) throws IOException {
        File folder = new File(args[0]);
        long seed = Long.parseLong(args[1]);
        int tier = Integer.parseInt(args[3]);
        RunSpec spec = args[2].equals("first") ? RunSpec.first(seed) : spec(seed, args[2], tier);
        // The first attempt, good or not.
        long start = System.nanoTime();
        List<String> repairs = new ArrayList<>();
        LayeredWorldGen.Attempt attempt = new LayeredWorldGen.Attempt(spec, seed, repairs, _ -> {});
        System.out.println((System.nanoTime() - start) / 1_000_000 + " ms\nrepairs " + repairs + "\nproblems " + attempt.problems);
        WorldGen.Result made = new WorldGen.Result(attempt.world, new LayeredWorldGen.Surface(spec, attempt.places), null);
        for (int t = 1; t <= 4; t++) {
            BiomeDef b = Biomes.BY_TIER.get(t);
            System.out.printf("layer %d: open %.3f, liquid %.3f, lakes %s%n", t, share(made.world(), b, Kind.EMPTY, Kind.GAS),
                    share(made.world(), b, Kind.LIQUID), Inspector.lakes(made.world(), t == 4 ? Mat.LAVA : Mat.WATER, t).stream().limit(8).toList());
        }
        String name = args[2] + tier + "-" + seed;
        for (int half = 0; half < 2; half++) {
            draw(made, 0, half * 3072, 2048, 3072, 2, new File(folder, name + "-" + (half == 0 ? "top" : "bottom") + ".png"));
        }
        for (int i = 4; i < args.length; i++) {
            int[] c = Arrays.stream(args[i].split(",")).mapToInt(Integer::parseInt).toArray();
            draw(made, c[0], c[1], c[2], c[3], 1, new File(folder, name + "-crop" + (i - 3) + ".png"));
        }
    }

    static float share(CellWorld world, BiomeDef b, Kind... kinds) {
        List<Kind> wanted = List.of(kinds);
        long n = 0;
        for (int y = b.y0(); y < b.y1(); y++) {
            for (int x = 0; x < world.w; x++) {
                n += wanted.contains(Materials.KIND[world.mat(x, y)]) ? 1 : 0;
            }
        }
        return n / (float) (world.w * (b.y1() - b.y0()));
    }

    static RunSpec spec(long seed, String contract, int tier) {
        String[] ore = {"res.iron", "res.blastspar", "res.rimeglass", "res.ember"};
        int[] quota = {240, 160, 200, 110};
        int[] gold = {0, 900, 1200, 1400};
        return switch (contract) {
            case "msn.crucible" -> new RunSpec(seed, contract, tier, "res.gold", gold[tier - 1], 1, false);
            case "msn.boilers" -> new RunSpec(seed, contract, tier, "res.coal", 3, 1, false);
            case "msn.queen" -> new RunSpec(seed, contract, 4, "res.heartstone", 1, 1, false);
            default -> new RunSpec(seed, contract, tier, ore[tier - 1], quota[tier - 1], 1, false);
        };
    }

    private static void draw(WorldGen.Result made, int x0, int y0, int w, int h, int by, File file) throws IOException {
        CellWorld world = made.world();
        BufferedImage image = new BufferedImage(w / by, h / by, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h / by; y++) {
            for (int x = 0; x < w / by; x++) {
                image.setRGB(x, y, COLOR[world.mat(x0 + x * by, y0 + y * by)]);
            }
        }
        Graphics2D g = image.createGraphics();
        for (Place p : made.layout().places()) {
            if (p.type() == Place.Type.VEIN) {
                continue;
            }
            g.setColor(p.type() == Place.Type.GATE ? Color.CYAN : p.type() == Place.Type.GLOWCAP ? Color.GREEN : Color.WHITE);
            g.drawRect((p.x() - p.w() / 2 - x0) / by, (p.y() - p.h() - y0) / by, p.w() / by, p.h() / by);
            if (p.type() != Place.Type.GLOWCAP && by == 2) {
                g.drawString(p.ref(), (p.x() - p.w() / 2 - x0) / by, (p.y() - p.h() - y0) / by - 2);
            }
        }
        g.dispose();
        ImageIO.write(image, "png", file);
    }
}
