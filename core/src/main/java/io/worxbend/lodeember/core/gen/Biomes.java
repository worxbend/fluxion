package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.BiomeDef.Vein;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;

/** The table of game-design.md section 5. */
public final class Biomes {
    public static final Registry<BiomeDef> ALL = new Registry<>("biome", BiomeDef::id);

    public static final BiomeDef SURFACE = add(new BiomeDef("biome.surface", "Surface", 0, 0, 448,
            new int[] {Mat.LOAM, Mat.STONE}, 0, List.of()));
    public static final BiomeDef ROOTLOAM = add(new BiomeDef("biome.rootloam", "Rootloam", 1, 448, 1600,
            new int[] {Mat.LOAM, Mat.CLAY, Mat.STONE}, 0.30f,
            List.of(new Vein(Mat.IRON, 26, 420), new Vein(Mat.COAL, 20, 520))));
    public static final BiomeDef TAR_HOLLOWS = add(new BiomeDef("biome.tar_hollows", "Tar Hollows", 2, 1600, 3000,
            new int[] {Mat.SANDSTONE, Mat.STONE, Mat.SAND}, 0.34f,
            List.of(new Vein(Mat.IRON, 18, 420), new Vein(Mat.COAL, 10, 520), new Vein(Mat.BLASTSPAR, 18, 360),
                    new Vein(Mat.GOLD, 16, 300))));
    public static final BiomeDef RIMEVAULT = add(new BiomeDef("biome.rimevault", "Rimevault", 3, 3000, 4400,
            new int[] {Mat.ICE, Mat.STONE, Mat.QUARTZ}, 0.42f,
            List.of(new Vein(Mat.IRON, 16, 420), new Vein(Mat.GOLD, 14, 300), new Vein(Mat.BLASTSPAR, 8, 360),
                    new Vein(Mat.RIMEGLASS, 20, 400))));
    public static final BiomeDef EMBERDEEP = add(new BiomeDef("biome.emberdeep", "Emberdeep", 4, 4400, 6000,
            new int[] {Mat.BASALT, Mat.OBSIDIAN}, 0.36f,
            List.of(new Vein(Mat.IRON, 14, 420), new Vein(Mat.GOLD, 14, 300), new Vein(Mat.EMBER, 20, 320))));

    /** By tier, 0 to 4. */
    public static final List<BiomeDef> BY_TIER = List.copyOf(ALL.all());

    private Biomes() {}

    private static BiomeDef add(BiomeDef def) {
        ALL.add(def);
        return def;
    }

    public static BiomeDef at(int y) {
        for (BiomeDef b : BY_TIER) {
            if (y < b.y1()) {
                return b;
            }
        }
        return EMBERDEEP;
    }
}
