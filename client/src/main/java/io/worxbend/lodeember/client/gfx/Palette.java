package io.worxbend.lodeember.client.gfx;

/** The master palette of art-audio.md section 2: ramps of 0xRRGGBB, dark to light. Every colour in the game comes from here. */
public final class Palette {
    public static final int[] INK = ramp("07070c 0d0e16 151824 20243a");
    public static final int[] SLATE = ramp("10141f 1a2230 273345 3a4a5e 566a7c 7f94a0 b4c4c6");
    public static final int[] BASALT = ramp("0f0b10 1b1319 2b1d24 402b30 5d3f3f 846055 b08d78");
    public static final int[] EMBER = ramp("2a0a12 5a1414 9c2a14 d9480f f97a1c ffb340 ffe28a fff8dc");
    public static final int[] BRASS = ramp("24140f 4a2a16 7a4a1e b0762a dba545 f6d57c fff3c0");
    public static final int[] STEEL = ramp("12151d 232a36 3b4654 5b6a78 8798a2 b9c8cc e8f0ee");
    public static final int[] LEATHER = ramp("160d0e 2c1a18 4a2c22 6e4530 966647 bf9168");
    public static final int[] CLOTH = ramp("0e1220 1a2338 2a3a56 3f5678 5f7e9c 8fb0c0");
    public static final int[] CHITIN = ramp("0d0a14 1c1428 31203f 4c3158 6f4a74 9d7396 cfa9bd");
    public static final int[] FLESH = ramp("1d0a18 40122a 701f3a a83a4a d8675c f5a583");
    public static final int[] FUNGUS = ramp("06161c 0b2d33 11504f 1c7f70 3dba92 8df0b4 e2ffd8");
    public static final int[] WATER = ramp("081426 0e2744 164468 23698c 3f97ae 86cfd0 d8f6ec");
    public static final int[] ICE = ramp("131a33 23345c 3d5c8c 6690b8 98c4d8 cfeaf0 f7ffff");
    public static final int[] BONE = ramp("2a2430 544a52 877a78 b8aa9a ded4bc fbf6e2");
    public static final int[] TIMBER = ramp("120c0e 25181a 402a22 61412c 87603c b08a58");
    public static final int[] LOAM = ramp("120b0d 24151a 3c2422 57362a 775036 9c7048");
    public static final int[] OCHRE = ramp("1a1110 33201a 573722 80552e ac7c42 d6ab66");
    public static final int[] SAND = ramp("2b1d1c 4d3427 79543a a87c50 cfa56c eccf98");
    public static final int[] MOSS = ramp("0d1613 182b20 2a482c 47703a 75a04c b4cf74");
    public static final int[] ACID = ramp("10200c 24440f 4a7a12 86b81a c8ea3c f4ffa0");
    public static final int[] BLAST = ramp("22081c 4a0f36 86195a c93480 ff6aa0 ffc0d0");
    public static final int[] RIME = ramp("0a1430 14305c 1f6f9c 48c4e0 a8f4f4 ffffff ffffff");
    public static final int[] QUENCH = ramp("1a0c10 3a1418 5a1f1c 7c2f24 6e5a58 9a8480");
    public static final int[] HEALTH = ramp("2a0a12 5a1220 7a1626 a8202c d63a36 ff7a5c");
    /** Hostile eyes only. */
    public static final int HOSTILE = 0xff5fa8;

    private Palette() {}

    private static int[] ramp(String hex) {
        String[] parts = hex.split(" ");
        int[] colors = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            colors[i] = Integer.parseInt(parts[i], 16);
        }
        return colors;
    }

    /** Colour at a ramp level, rounded and clamped to the ramp. */
    public static int at(int[] ramp, float level) {
        return ramp[Math.clamp(Math.round(level), 0, ramp.length - 1)];
    }

    /** {@code t} = 0 gives a, 1 gives b. */
    public static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int x = a >> shift & 255;
            int y = b >> shift & 255;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    /** 0xRRGGBB to the 0xRRGGBBAA that textures use. */
    public static int rgba(int rgb, int alpha) {
        return rgb << 8 | alpha;
    }
}
