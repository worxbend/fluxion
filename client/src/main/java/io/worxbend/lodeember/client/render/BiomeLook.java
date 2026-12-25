package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;

/**
 * Mood of one depth layer, art-audio.md section 4.
 *
 * @param wall material whose texture the back wall borrows
 */
record BiomeLook(int mistTop, int mistBottom, int deep, float red, float green, float blue, int wall) {
    private static final BiomeLook[] BY_TIER = {
        new BiomeLook(0x4a6156, 0x18252a, 0x0c0a10, 0.42f, 0.38f, 0.48f, Mat.LOAM),
        new BiomeLook(0x4a6156, 0x18252a, 0x0c0a10, 0.33f, 0.31f, 0.35f, Mat.LOAM),
        new BiomeLook(0x5a4426, 0x1c1512, 0x0e0a0c, 0.36f, 0.30f, 0.26f, Mat.SANDSTONE),
        new BiomeLook(0x3c6e8c, 0x152844, 0x080c1a, 0.27f, 0.34f, 0.47f, Mat.STONE),
        new BiomeLook(0x6a2020, 0x2a0e18, 0x120810, 0.38f, 0.25f, 0.25f, Mat.BASALT),
    };
    /** Depth over which daylight fades below the ground, px. */
    private static final int DUSK = 110;
    private static final int BLEND = 160;

    static BiomeLook of(int tier) {
        return BY_TIER[tier];
    }

    /** Colour of the light that is everywhere, at a depth. Blends softly from layer to layer. */
    static void ambient(int groundY, int y, float[] rgb) {
        int tier = tierAt(groundY, y);
        BiomeLook here = of(tier);
        BiomeLook next = here;
        float t = 0;
        if (tier == 0) {
            next = of(1);
            t = Math.clamp((y - groundY) / (float) DUSK, 0, 1);
        } else if (tier < 4) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            next = of(tier + 1);
            t = Math.clamp((y - (b.y1() - BLEND)) / (float) BLEND, 0, 1);
        }
        rgb[0] = here.red + (next.red - here.red) * t;
        rgb[1] = here.green + (next.green - here.green) * t;
        rgb[2] = here.blue + (next.blue - here.blue) * t;
    }

    /** By depth alone, so that small test worlds without real layers have a look too. */
    static int tierAt(int groundY, int y) {
        return y < groundY + DUSK ? 0 : Math.max(Biomes.at(y).tier(), 1);
    }

    /** Mist colour at a height of the view, 0 at its top. */
    int mist(float down) {
        return Palette.mix(mistTop, mistBottom, Math.clamp(down, 0, 1));
    }
}
