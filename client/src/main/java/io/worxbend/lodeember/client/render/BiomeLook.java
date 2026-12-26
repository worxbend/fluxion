package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.gen.Variants.Variant;

/**
 * Mood of one depth layer, art-audio.md section 4.
 *
 * @param wall material whose texture the back wall borrows
 */
record BiomeLook(int mistTop, int mistBottom, int deep, float red, float green, float blue, int wall) {
    private static final BiomeLook[] BY_TIER = {
        new BiomeLook(0x4a6156, 0x18252a, 0x0c0a10, 0.72f, 0.67f, 0.78f, Mat.LOAM),
        new BiomeLook(0x4a6156, 0x18252a, 0x0c0a10, 0.84f, 0.79f, 0.88f, Mat.LOAM),
        new BiomeLook(0x5a4426, 0x1c1512, 0x0e0a0c, 0.70f, 0.60f, 0.53f, Mat.SANDSTONE),
        new BiomeLook(0x3c6e8c, 0x152844, 0x080c1a, 0.54f, 0.65f, 0.84f, Mat.STONE),
        new BiomeLook(0x6a2020, 0x2a0e18, 0x120810, 0.94f, 0.70f, 0.70f, Mat.BASALT),
    };
    /** By {@link Variant}, for the layers that are not their usual selves. */
    private static final BiomeLook[] CHANGED = {
        null,
        new BiomeLook(0x94805a, 0x382e20, 0x16110c, 0.98f, 0.89f, 0.72f, Mat.SANDSTONE),
        new BiomeLook(0x50643c, 0x182014, 0x0a0e0a, 0.62f, 0.72f, 0.50f, Mat.STONE),
        new BiomeLook(0x1f6c68, 0x0c2c32, 0x061014, 0.40f, 0.69f, 0.66f, Mat.STONE),
        new BiomeLook(0x4c2a62, 0x201028, 0x0c0612, 0.82f, 0.62f, 0.90f, Mat.OBSIDIAN),
    };
    private static final Variant[] ALL_PLAIN = {Variant.PLAIN, Variant.PLAIN, Variant.PLAIN, Variant.PLAIN, Variant.PLAIN};
    /** Depth over which daylight fades below the ground, px. */
    private static final int DUSK = 110;
    private static final int BLEND = 160;

    static BiomeLook of(int tier) {
        return BY_TIER[tier];
    }

    static BiomeLook of(int tier, Variant variant) {
        return variant == Variant.PLAIN ? of(tier) : CHANGED[variant.ordinal()];
    }

    static void ambient(int groundY, int y, float[] rgb) {
        ambient(groundY, y, ALL_PLAIN, rgb);
    }

    /**
     * Colour of the light that is everywhere, at a depth. Blends softly from layer to layer.
     *
     * @param variants what is different about each layer, by tier from 0
     */
    static void ambient(int groundY, int y, Variant[] variants, float[] rgb) {
        int tier = tierAt(groundY, y);
        BiomeLook here = of(tier, variants[tier]);
        BiomeLook next = here;
        float t = 0;
        if (tier == 0) {
            next = of(1, variants[1]);
            t = Math.clamp((y - groundY) / (float) DUSK, 0, 1);
        } else if (tier < 4) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            next = of(tier + 1, variants[tier + 1]);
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
