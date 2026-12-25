package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/** The colour ramp of each material, art-audio.md 3.2. Also used by the map. A test checks that none is missing. */
public final class MaterialColors {
    private final int[][] ramp = new int[Mat.MAX][];
    private final float[] middle = new float[Mat.MAX];

    public MaterialColors() {
        set(Mat.LOAM, Palette.LOAM, 2.4f);
        set(Mat.CLAY, Palette.LOAM, 3.2f);
        set(Mat.SAND, Palette.SAND, 3);
        set(Mat.GRAVEL, Palette.SLATE, 3);
        set(Mat.STONE, Palette.SLATE, 2.2f);
        set(Mat.SANDSTONE, Palette.OCHRE, 2.4f);
        set(Mat.BASALT, Palette.BASALT, 2.4f);
        set(Mat.QUARTZ, Palette.STEEL, 3);
        set(Mat.OBSIDIAN, Palette.CHITIN, 1);
        set(Mat.ROOT, Palette.TIMBER, 3);
        set(Mat.MOSS, Palette.MOSS, 3);
        set(Mat.SNOW, Palette.ICE, 5);
        set(Mat.ICE, Palette.ICE, 3);
        set(Mat.ASH, Palette.STEEL, 2);
        set(Mat.WATER, Palette.WATER, 3);
        set(Mat.OIL, Palette.CHITIN, 0.6f);
        set(Mat.ACID, Palette.ACID, 3);
        set(Mat.LAVA, Palette.EMBER, 4);
        set(Mat.CRYO, Palette.ICE, 5);
        set(Mat.MOLTEN_GOLD, Palette.BRASS, 5);
        set(Mat.ICHOR, Palette.FLESH, 2);
        set(Mat.STEAM, Palette.STEEL, 5);
        set(Mat.SMOKE, Palette.INK, 3);
        set(Mat.METHANE, Palette.MOSS, 2);
        set(Mat.FIRE, Palette.EMBER, 5);
        set(Mat.IRON, Palette.STEEL, 4);
        set(Mat.COAL, Palette.INK, 1);
        set(Mat.GOLD, Palette.BRASS, 4);
        set(Mat.BLASTSPAR, Palette.BLAST, 3);
        set(Mat.RIMEGLASS, Palette.RIME, 3);
        set(Mat.EMBER, Palette.EMBER, 4);
        set(Mat.EMBER_QUENCHED, Palette.QUENCH, 3);
        set(Mat.BUILT_METAL, Palette.STEEL, 3);
        set(Mat.BEDROCK, Palette.INK, 2);
        set(Mat.PLATFORM, Palette.STEEL, 4);
    }

    private void set(int mat, int[] colors, float level) {
        ramp[mat] = colors;
        middle[mat] = level;
    }

    int[] ramp(int mat) {
        return ramp[mat];
    }

    boolean covers(int mat) {
        return mat == Mat.AIR || ramp[mat] != null;
    }

    /** @param level added to the material's middle */
    public int of(int mat, int shade, float level) {
        if (ramp[mat] == null) {
            throw new IllegalStateException("No colour for " + Materials.id(mat));
        }
        return Palette.at(ramp[mat], middle[mat] + level + (shade - 7.5f) * 0.07f);
    }
}
