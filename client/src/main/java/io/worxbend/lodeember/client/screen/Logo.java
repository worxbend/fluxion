package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.util.Rng;

/** The name of the game in 24 px letters of cracked stone with embers inside. */
final class Logo implements Disposable {
    /** Half-size letters, twelve rows each, doubled with smooth corners; null is a space. */
    private static final String[][] LETTERS = {
            {"###.....", "###.....", "###.....", "###.....", "###.....", "###.....",
                    "###.....", "###.....", "###.....", "########", "########", "########"},
            {"........", "........", "........", "........", ".######.", "########",
                    "###..###", "###..###", "###..###", "###..###", "########", ".######."},
            {".....###", ".....###", ".....###", ".....###", ".#######", "########",
                    "###..###", "###..###", "###..###", "###..###", "########", ".#######"},
            {"........", "........", "........", "........", ".######.", "########",
                    "###..###", "###..###", "########", "###.....", "########", ".#######"},
            null,
            {"..####....", ".######...", ".##..##...", ".######...", "..####....", ".####.....",
                    "######.###", "###.#####.", "###..####.", "###..####.", "##########", ".#####.###"},
            null,
            {"########", "########", "########", "###.....", "###.....", "#######.",
                    "#######.", "###.....", "###.....", "########", "########", "########"},
            {".............", ".............", ".............", ".............", "#####..####..", "############.",
                    "#############", "###..###..###", "###..###..###", "###..###..###", "###..###..###", "###..###..###"},
            {"###.....", "###.....", "###.....", "###.....", "#######.", "########",
                    "###..###", "###..###", "###..###", "###..###", "########", "#######."},
            {"........", "........", "........", "........", ".######.", "########",
                    "###..###", "###..###", "########", "###.....", "########", ".#######"},
            {".......", ".......", ".......", ".......", "###.###", "#######",
                    "#######", "####...", "###....", "###....", "###....", "###...."},
    };
    private static final int ROWS = 12;
    private static final int GAP = 6;

    private final Texture stone;
    private final Texture embers;
    private final int width;
    private final int height;

    Logo() {
        boolean[][] solid = solid();
        height = solid.length;
        width = solid[0].length;
        Pixmap body = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        Pixmap fire = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        body.setBlending(Pixmap.Blending.None);
        fire.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (solid[y][x]) {
                    paint(body, fire, solid, x, y);
                } else if (near(solid, x, y)) {
                    body.drawPixel(x, y, Palette.rgba(Palette.INK[0], 255));
                } else if (at(solid, x - 1, y - 2) || at(solid, x - 2, y - 3)) {
                    body.drawPixel(x, y, Palette.rgba(Palette.INK[0], 170));
                }
            }
        }
        stone = new Texture(body);
        embers = new Texture(fire);
        body.dispose();
        fire.dispose();
    }

    private static void paint(Pixmap body, Pixmap fire, boolean[][] solid, int x, int y) {
        // Distance to the nearest and second nearest of scattered points: the seams between broken blocks.
        double first = 99;
        double second = 99;
        long block = 0;
        for (int cy = y / 9 - 1; cy <= y / 9 + 1; cy++) {
            for (int cx = x / 10 - 1; cx <= x / 10 + 1; cx++) {
                long h = Rng.mix(cx * 73856093L ^ cy * 19349663L ^ 5);
                double d = Math.hypot(cx * 10 + (h & 255) / 28.0 - x, cy * 9 + (h >> 8 & 255) / 31.0 - y);
                if (d < first) {
                    second = first;
                    first = d;
                    block = h;
                } else {
                    second = Math.min(second, d);
                }
            }
        }
        boolean top = !at(solid, x, y - 1);
        boolean left = !at(solid, x - 1, y);
        boolean bottom = !at(solid, x, y + 1);
        boolean right = !at(solid, x + 1, y);
        double heat = y / (double) solid.length;
        if (second - first < 1.1 && !top && !left) {
            double core = 1.1 - (second - first);
            fire.drawPixel(x, y, Palette.rgba(Palette.at(Palette.EMBER, (float) (3 + heat * 2.2 + core)), 255));
            body.drawPixel(x, y, Palette.rgba(Palette.EMBER[1], 255));
            return;
        }
        double level = 4.6 - heat * 1.6 + ((block >> 16 & 7) - 3.5) * 0.16 - first * 0.07;
        level += top ? 1.6 : left ? 0.8 : 0;
        level -= bottom ? 1.6 : right ? 0.9 : 0;
        level += ((Rng.mix(y * 4096L + x) & 7) - 3.5) * 0.08;
        body.drawPixel(x, y, Palette.rgba(Palette.at(Palette.SLATE, (float) level), 255));
        if (second - first < 2.4 && heat > 0.45) {
            // Glow on the edges of the stone next to a crack.
            fire.drawPixel(x, y, Palette.rgba(Palette.EMBER[3], (int) (110 * (heat - 0.3))));
        }
    }

    private static boolean near(boolean[][] solid, int x, int y) {
        return at(solid, x - 1, y) || at(solid, x + 1, y) || at(solid, x, y - 1) || at(solid, x, y + 1);
    }

    private static boolean at(boolean[][] solid, int x, int y) {
        return y >= 0 && x >= 0 && y < solid.length && x < solid[0].length && solid[y][x];
    }

    /** All letters side by side at double size, with a margin of 3 for outline and shadow. */
    private static boolean[][] solid() {
        int w = 6;
        for (String[] letter : LETTERS) {
            w += letter == null ? GAP + 2 : letter[0].length() * 2 + 2;
        }
        boolean[][] out = new boolean[ROWS * 2 + 6][w];
        int x0 = 2;
        for (String[] letter : LETTERS) {
            if (letter == null) {
                x0 += GAP + 2;
                continue;
            }
            for (int y = 0; y < ROWS * 2; y++) {
                for (int x = 0; x < letter[0].length() * 2; x++) {
                    out[y + 2][x0 + x] = doubled(letter, x, y);
                }
            }
            x0 += letter[0].length() * 2 + 2;
        }
        return out;
    }

    /** One of the four px that a block turns into; outer corners are cut and inner ones filled. */
    private static boolean doubled(String[] letter, int x, int y) {
        int bx = x / 2;
        int by = y / 2;
        boolean side = on(letter, bx + (x % 2 == 0 ? -1 : 1), by);
        boolean above = on(letter, bx, by + (y % 2 == 0 ? -1 : 1));
        boolean here = on(letter, bx, by);
        boolean corner = on(letter, bx + (x % 2 == 0 ? -1 : 1), by + (y % 2 == 0 ? -1 : 1));
        return here ? side || above || corner : side && above && corner;
    }

    private static boolean on(String[] letter, int x, int y) {
        return y >= 0 && y < ROWS && x >= 0 && x < letter[0].length() && letter[y].charAt(x) == '#';
    }

    int width() {
        return width;
    }

    /** @param tick for the slow breathing of the embers, or 0 for none */
    void draw(Canvas c, float x, float y, long tick) {
        c.image(new TextureRegion(stone), x, y);
        float glow = tick == 0 ? 1 : 0.8f + 0.2f * (float) Math.sin(tick * 0.03);
        c.image(new TextureRegion(embers), x, y, width, height, 0xffffff, glow);
    }

    @Override
    public void dispose() {
        stone.dispose();
        embers.dispose();
    }
}
