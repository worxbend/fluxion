package io.worxbend.lodeember.client.sprite;

import io.worxbend.lodeember.client.gfx.Palette;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;

/**
 * Every animation of the game as plain pictures, before they go to the GPU. Keys are {@code id/anim}, with {@code <} at
 * the end for the picture facing left. A look other than the normal one has an id of its own: {@code enm.rimeback@1}.
 */
final class SpriteBook {
    /** Names for getting about; each body has only one of them, so any will do. */
    private static final List<String> MOVING = List.of("run", "walk", "crawl", "drift", "swim");

    private final Map<String, Reel> reels = new TreeMap<>();

    SpriteBook() {
        SpriteTables.GRIDS.forEach((id, grid) -> {
            int slash = id.indexOf('/');
            grids(slash < 0 ? id : id.substring(0, slash), slash < 0 ? "" : id.substring(slash + 1), 60, true, Grid.of(grid));
        });
        prospector();
        skitterling();
        cindertick();
        gasbag();
        borer();
        spitter();
        rimeback();
        magmaw();
        lodeback();
        glutton();
        tools();
        BossArt.addTo(this);
        MachineArt.addTo(this);
        BaseArt.addTo(this);
        IconTables.addTo(this);
    }

    Map<String, Reel> reels() {
        return reels;
    }

    /** The best match: the exact look and animation, then the normal look, then the still picture. Null if unknown. */
    Reel find(String id, String anim, boolean left) {
        String end = (anim == null ? "" : anim) + (left ? "<" : "");
        Reel r = reels.get(id + "/" + end);
        int look = id.indexOf('@');
        if (r == null && look > 0) {
            r = reels.get(id.substring(0, look) + "/" + end);
        }
        if (r != null || anim == null || anim.isEmpty()) {
            return r;
        }
        if (MOVING.contains(anim)) {
            for (String other : MOVING) {
                r = reels.get(id + "/" + other + (left ? "<" : ""));
                if (r != null) {
                    return r;
                }
            }
        }
        return find(id, null, left);
    }

    /** @param frame draws one frame; left-facing pictures are flipped, for things too large to care */
    void drawn(String id, String anim, int ticks, boolean loop, int frames, IntFunction<Raster> frame) {
        List<Raster> right = new ArrayList<>();
        List<Raster> left = new ArrayList<>();
        for (int i = 0; i < frames; i++) {
            Raster r = frame.apply(i);
            right.add(r);
            left.add(r.flipped());
        }
        reels.put(id + "/" + anim, new Reel(right, ticks, loop));
        reels.put(id + "/" + anim + "<", new Reel(left, ticks, loop));
    }

    /** Something that never faces left. */
    void still(String id, String anim, int ticks, int frames, IntFunction<Raster> frame) {
        List<Raster> all = new ArrayList<>();
        for (int i = 0; i < frames; i++) {
            all.add(frame.apply(i));
        }
        Reel r = new Reel(all, ticks, true);
        reels.put(id + "/" + anim, r);
        reels.put(id + "/" + anim + "<", r);
    }

    void grids(String id, String anim, int ticks, boolean loop, Grid... frames) {
        int look = id.indexOf('@');
        boolean drawnLeft = SpriteTables.FACING_LEFT.contains(look < 0 ? id : id.substring(0, look));
        for (boolean left : new boolean[] {false, true}) {
            List<Raster> all = new ArrayList<>();
            for (int i = 0; i < frames.length; i++) {
                all.add(Raster.of(GridSprite.of(id + "/" + anim + "/" + i, frames[i], left != drawnLeft)));
            }
            reels.put(id + "/" + anim + (left ? "<" : ""), new Reel(all, ticks, loop));
        }
    }

    private static Grid grid(String id) {
        return Grid.of(SpriteTables.GRIDS.get(id));
    }

    // ---- the player

    private void prospector() {
        String id = "prospector";
        Grid stand = grid(id);
        Grid low = stand.without(14);
        grids(id, "idle", 30, true, stand, low);
        grids(id, "run", 5, true,
                stand.legs("..cccc..ccc...", ".lll.....llll.", ".lll......lll."),
                low.legs("...ccccccc....", "...lllllll....", "....lll.llll.."),
                stand.legs("....cccccc....", "...lll.lll....", "..ll....lll..."),
                stand.legs("...ccc.cccc...", "..lll....lll..", "..llll...llll."),
                low.legs("....cccccc....", "....llllll....", "...llll.lll..."),
                stand.legs("....ccccc.....", "...lll.lll....", "....lll.ll...."));
        grids(id, "jump", 60, true, stand.legs("...cccccccc...", "...llll.lll...", "....lll..ll..."));
        grids(id, "fall", 60, true, stand.legs("..cccc..cccc..", ".lll......lll.", ".ll........ll."));
        Grid fly = stand.legs("..cccccccc....", ".llll.lll.....", "lll..lll......");
        grids(id, "fly", 4, true, fly, stand.legs("..cccccccc....", ".lll.llll.....", ".lll.lll......"));
        Grid squat = low.without(13).without(11);
        grids(id, "land", 4, false, squat, low);
        grids(id, "drill", 2, true, stand, stand.shift(0, 13, 1));
        grids(id, "hurt", 8, true, stand.shift(0, 9, -1).legs("..cccc..cccc..", ".lll.....lll..", ".llll....llll."));
        Grid reach = new Grid(replace(stand, 10, "sssccccccccss.", "sEsccccccccsss"));
        Grid pull = new Grid(replace(low, 11, "sEscccccccsss.", "sEsccccccccss."));
        grids(id, "crank", 8, true, reach, stand, pull, low);
        drawn(id, "teleport", 4, false, 6, i -> dissolved(stand, i / 6f));
        drawn(id, "die", 6, false, 6, i -> Raster.of(GridSprite.of(id, stand.text())).turned(-Math.min(90, 14 + i * i * 4)).trimmed());
    }

    private static String[] replace(Grid g, int row, String... with) {
        String[] rows = g.rows().clone();
        System.arraycopy(with, 0, rows, row, with.length);
        return rows;
    }

    private static Raster dissolved(Grid g, float gone) {
        Raster r = Raster.of(GridSprite.of("dissolve", g.text()));
        for (int y = 0; y < r.h; y++) {
            for (int x = 0; x < r.w; x++) {
                float luck = TileNoise.at(x, y, 5);
                if (luck < gone) {
                    r.clear(x, y);
                } else if (luck < gone + 0.18f && r.filled(x, y)) {
                    r.lit(x, y, Palette.FUNGUS[5]);
                }
            }
        }
        return r;
    }

    // ---- enemies

    private void skitterling() {
        String id = "enm.skitterling";
        Grid g = grid(id);
        grids(id, "run", 3, true, g, g.legs(".nh.h.h..h.", ".h.h..h.h.."), g.legs("n..hh..hh..", "h..h..h..h."),
                g.legs(".nh..hh..h.", "..h.h...h.h"));
        grids(id, "hop", 60, true, g.legs("n.hh...hh..", "hh.......hh"));
        grids(id, "chew", 5, true, g, g.nod(4, 1));
    }

    private void cindertick() {
        String id = "enm.cindertick";
        Grid g = grid(id);
        grids(id, "run", 3, true, g, g.legs(".nhh..hh..", ".h.h..h.h."), g.legs("n.h.h.h.h.", "h..h.h..h."), g.legs(".n.hh.hh..", "..h.h.h.h."));
        grids(id, "fuse", 4, true, g, g.twice(3).twice(1).swap("EY", "YW", "aE"));
        grids(id, "dud", 60, true, g.swap("Eq", "Ys", "Ws", "Vh"));
    }

    private void gasbag() {
        String id = "enm.gasbag";
        Grid g = grid(id);
        Grid flat = g.without(6);
        grids(id, "drift", 10, true, g, flat.shift(10, 14, 1), flat, g.shift(11, 15, -1));
        grids(id, "leak", 6, true, g.swap("GA"), g.twice(6).swap("GA").shift(12, 16, 1));
        grids(id, "lit", 3, true, g.swap("GY"), g.twice(5).swap("GW", "mo"));
    }

    private void borer() {
        String id = "enm.borer";
        Grid g = grid(id);
        Grid[] walk = new Grid[4];
        for (int f = 0; f < 4; f++) {
            walk[f] = g.stride(8, f, 2, 4, 5, 7, 8, 10, 11, 13);
        }
        grids(id, "crawl", 5, true, walk);
        grids(id, "drill", 2, true, g, g.swap("Ss", "sS"), g.nod(6, 1));
        grids(id, "telegraph", 3, true, g, g.shift(0, 8, 1));
        grids(id, "lunge", 60, true, g.swap("sS").tilt(2));
    }

    private void spitter() {
        String id = "enm.spitter";
        Grid g = grid(id);
        Grid[] walk = new Grid[4];
        for (int f = 0; f < 4; f++) {
            walk[f] = g.stride(11, f, 0, 1, 2, 4, 5, 7, 8, 10, 11, 14);
        }
        grids(id, "walk", 6, true, walk);
        grids(id, "inhale", 8, false, g, g.twice(3), g.twice(3).twice(5).swap("GA"));
        grids(id, "spit", 4, false, g.without(3).shift(0, 6, -1), g.without(3));
    }

    private void rimeback() {
        Grid g = grid("enm.rimeback");
        rimeback("enm.rimeback", g);
        rimeback("enm.rimeback@1", g.swap("ih", "Cr", "Kh"));
    }

    private void rimeback(String id, Grid g) {
        Grid[] walk = new Grid[4];
        for (int f = 0; f < 4; f++) {
            walk[f] = g.stride(12, f, 2, 8, 9, 13, 14, 20);
        }
        grids(id, "", 60, true, g);
        grids(id, "walk", 9, true, walk);
        grids(id, "rear", 7, false, g.tilt(2), g.tilt(4), g.tilt(6));
        grids(id, "slam", 5, false, g.nod(9, 2), g.nod(9, 1));
    }

    private void magmaw() {
        Grid g = grid("enm.magmaw");
        magmaw("enm.magmaw", g);
        magmaw("enm.magmaw@1", g.swap("Es", "Yq", "Wq", "aq"));
    }

    private void magmaw(String id, Grid g) {
        Grid[] swim = new Grid[4];
        for (int f = 0; f < 4; f++) {
            swim[f] = g.wave(f * Math.PI / 2, 1.4, 26);
        }
        grids(id, "", 60, true, g);
        grids(id, "swim", 5, true, swim);
        grids(id, "leap", 6, true, g.wave(2.6, 3.4, 52), g.wave(3.2, 3.4, 52));
    }

    private void lodeback() {
        Grid full = grid("enm.lodeback");
        lodeback("enm.lodeback@0", full.swap("bq", "Bq", "Eq", "Yq", "Fq"));
        lodeback("enm.lodeback@1", full.swap("Eq", "Yq", "Fq"));
        lodeback("enm.lodeback", full);
    }

    private void lodeback(String id, Grid g) {
        Grid[] walk = new Grid[4];
        Grid[] charge = new Grid[4];
        for (int f = 0; f < 4; f++) {
            walk[f] = g.stride(17, f, 3, 9, 10, 16, 17, 22, 23, 29);
            charge[f] = walk[f].nod(9, 1);
        }
        grids(id, "", 60, true, g);
        grids(id, "walk", 10, true, walk);
        grids(id, "eat", 8, true, g.nod(9, 2), g.nod(9, 1), g.nod(9, 2).swap("Vh"));
        grids(id, "charge", 5, true, charge);
    }

    private void glutton() {
        String id = "enm.glutton";
        Grid g = grid(id);
        Grid[] run = new Grid[4];
        for (int f = 0; f < 4; f++) {
            run[f] = g.stride(11, f, 2, 3, 6, 7, 11, 12, 15, 16);
        }
        grids(id, "", 60, true, g);
        grids(id, "run", 4, true, run);
        // Its belly swells and shines with every breath.
        grids(id, "pant", 9, true, g, g.swap("YF", "FW"));
        grids(id, "chew", 9, true, g, g.nod(4, 1));
    }

    private void tools() {
        Grid drill = grid("tool.drill");
        grids("tool.drill", "drill", 2, true, drill, drill.swap("Ss", "sS"), drill.shift(1, 5, 1));
        Grid cap = grid("prop.glowcap");
        grids("prop.glowcap", "", 40, true, cap, cap.shift(0, 4, 1), cap, cap.shift(0, 4, -1));
        // Eaten: only the stalk is left.
        grids("prop.glowcap", "open", 60, true, new Grid(Arrays.copyOfRange(cap.rows(), cap.rows().length - 3, cap.rows().length)));
        grids("shot.shell", "", 60, true, grid("shot.mortar"));
        Grid charge = grid("shot.satchel");
        grids("shot.satchel", "", 12, true, charge, charge.swap("Yl"));
        Grid slag = grid("shot.slag");
        grids("shot.slag", "", 4, true, slag, new Grid(slag.rows()[6], slag.rows()[5], slag.rows()[4], slag.rows()[3], slag.rows()[2],
                slag.rows()[1], slag.rows()[0]));
    }
}
