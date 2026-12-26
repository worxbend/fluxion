package io.worxbend.lodeember.client.sprite;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.Weapons;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SpriteBookTest {
    private static final SpriteBook BOOK = new SpriteBook();

    private static Raster first(String id, String anim, boolean left) {
        Reel reel = BOOK.find(id, anim, left);
        assertNotNull(reel, id + " " + anim);
        return reel.frames().getFirst();
    }

    @Test
    void everythingInTheMenusHasAnIcon() {
        List<String> ids = new ArrayList<>();
        Weapons.ALL.all().forEach(d -> ids.add(d.id()));
        Tools.ALL.all().forEach(d -> ids.add(d.id()));
        StructureTypes.ALL.all().forEach(d -> ids.add(d.id()));
        Resources.ALL.all().forEach(d -> ids.add(d.id()));
        Upgrades.ALL.all().forEach(d -> ids.add(d.id()));
        Buildings.ALL.all().forEach(d -> ids.add(d.id()));
        ContractTypes.ALL.all().forEach(d -> ids.add(d.id()));
        for (String id : ids) {
            Raster icon = first(IconTables.PREFIX + id, null, false);
            assertEquals(IconTables.SIZE, icon.w, id);
            assertEquals(IconTables.SIZE, icon.h, id);
            assertTrue(filled(icon) > 40, id + " is nearly empty");
        }
    }

    @Test
    void iconsAreAllDifferent() {
        Map<String, String> seen = new java.util.HashMap<>();
        for (String id : IconTables.MENU.keySet()) {
            if (id.startsWith("fx.") || id.equals("prop.gate") || id.equals("ui.vault_pad")) {
                continue;
            }
            String other = seen.put(Arrays.toString(first(IconTables.PREFIX + id, null, false).rgba), id);
            assertTrue(other == null, id + " looks like " + other);
        }
    }

    @Test
    void everythingInTheWorldHasAPicture() {
        EnemyTypes.ALL.all().forEach(d -> first(d.id(), null, false));
        Weapons.ALL.all().forEach(d -> first(d.id(), null, false));
        StructureTypes.ALL.all().forEach(d -> first(d.id().equals("str.bulwark") ? "str.bulwark@0" : d.id(), null, false));
        Buildings.ALL.all().stream().filter(d -> !d.id().equals("bld.ascender")).forEach(d -> {
            for (int level = 0; level <= 5; level++) {
                first(d.id() + "@" + level, null, false);
            }
        });
        for (String id : List.of("prop.gate@0", "prop.gate@5", "prop.gate.swirl", "prop.ascender", "prop.ascender.lift", "prop.vault_pad", "prop.board",
                "prop.boiler", "prop.mission_crate", "prop.glowcap", "poi.cache", "poi.shrine", "str.rampart_wall@5", "str.turret.head",
                "shot.rivet", "shot.pellet", "shot.shell", "shot.satchel", "shot.icicle", "item.helmet")) {
            first(id, null, false);
        }
        Resources.ALL.all().stream().map(d -> d.id()).filter(id -> !id.equals("res.glimmer") && !id.equals("res.seal"))
                .forEach(id -> first("pick." + id.substring(4), null, false));
    }

    @Test
    void theProspectorHasEveryAnimationOfThePlayer() {
        for (String anim : List.of("idle", "run", "jump", "fall", "land", "fly", "drill", "hurt", "die", "crank", "teleport")) {
            assertNotNull(BOOK.reels().get("prospector/" + anim), anim);
            assertNotNull(BOOK.reels().get("prospector/" + anim + "<"), anim + " to the left");
        }
        assertTrue(BOOK.find("prospector", "run", false).frames().size() >= 6);
    }

    @Test
    void unknownAnimationsAndLooksFallBack() {
        assertSame(BOOK.find("enm.skitterling", "run", false), BOOK.find("enm.skitterling", "walk", false), "any way of moving will do");
        assertNotNull(BOOK.find("enm.skitterling", "no_such_anim", true));
        assertSame(BOOK.find("enm.borer", null, false), BOOK.find("enm.borer@7", null, false));
        assertTrue(BOOK.find("enm.no_such_thing", null, false) == null);
    }

    @Test
    void variantsLookDifferent() {
        for (String id : List.of("enm.rimeback", "enm.magmaw", "boss.mother_furnace")) {
            assertFalse(Arrays.equals(first(id, "walk", false).rgba, first(id + "@1", "walk", false).rgba), id);
        }
        assertFalse(Arrays.equals(first("enm.lodeback@0", null, false).rgba, first("enm.lodeback@1", null, false).rgba));
        assertFalse(Arrays.equals(first("boss.mother_furnace@1", null, false).rgba, first("boss.mother_furnace@2", null, false).rgba));
    }

    @Test
    void everyBuildingLevelAddsSomething() {
        for (String id : List.of("bld.hearth", "bld.vault", "bld.forge", "bld.workshop", "bld.medbay", "bld.gatehouse", "bld.drafting", "bld.ramparts")) {
            int before = 0;
            for (int level = 0; level <= 5; level++) {
                Raster r = first(id + "@" + level, null, false);
                assertNotEquals(before, Arrays.hashCode(r.rgba), id + " " + level);
                before = Arrays.hashCode(r.rgba);
            }
        }
    }

    /** The one colour that means danger must not be spent on anything else. */
    @Test
    void onlyHostilesWearTheHostileColour() {
        int hostile = Palette.HOSTILE << 8 | 255;
        BOOK.reels().forEach((key, reel) -> {
            if (!key.startsWith("enm.") && !key.startsWith("boss.") && !key.startsWith("icon:msn.queen")) {
                for (Raster r : reel.frames()) {
                    assertTrue(Arrays.stream(r.rgba).noneMatch(c -> c == hostile), key);
                }
            }
        });
        // The glutton is a prize, so it must not have it.
        assertTrue(Arrays.stream(first("enm.glutton", null, false).rgba).noneMatch(c -> c == hostile));
        EnemyTypes.ALL.all().stream().filter(d -> !d.id().equals("boss.mother_furnace") && !d.id().equals("enm.glutton"))
                .forEach(d -> assertTrue(Arrays.stream(first(d.id(), null, false).rgba).anyMatch(c -> c == hostile), d.id()));
    }

    @Test
    void framesRunInOrder() {
        Raster a = new Raster(1, 1);
        Raster b = new Raster(1, 1);
        Reel loop = new Reel(List.of(a, b), 4, true);
        assertArrayEquals(new int[] {0, 0, 1, 0}, new int[] {loop.frameAt(0), loop.frameAt(3), loop.frameAt(4), loop.frameAt(8)});
        Reel once = new Reel(List.of(a, b), 4, false);
        assertEquals(1, once.frameAt(1000));
        assertEquals(0, once.frameAt(-5));
    }

    /** All pictures fit the sheet of {@link Sprites}. They land in build/sprites.png for a look. */
    @Test
    void theSheetHasRoom() throws IOException {
        int side = 2048;
        BufferedImage sheet = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        int x = 0;
        int y = 0;
        int high = 0;
        for (Map.Entry<String, Reel> e : BOOK.reels().entrySet()) {
            if (e.getKey().endsWith("<")) {
                Reel right = BOOK.reels().get(e.getKey().substring(0, e.getKey().length() - 1));
                if (right == e.getValue()) {
                    continue;
                }
            }
            for (Raster r : e.getValue().frames()) {
                if (x + r.w > side) {
                    x = 0;
                    y += high + 1;
                    high = 0;
                }
                assertTrue(y + r.h <= side, "full at " + e.getKey());
                for (int j = 0; j < r.h; j++) {
                    for (int i = 0; i < r.w; i++) {
                        int c = r.rgba[j * r.w + i];
                        sheet.setRGB(x + i, y + j, c == 0 ? 0xff202830 : c >>> 8 | 0xff000000);
                    }
                }
                x += r.w + 1;
                high = Math.max(high, r.h);
            }
        }
        Path out = Path.of("build", "sprites.png");
        Files.createDirectories(out.getParent());
        ImageIO.write(sheet.getSubimage(0, 0, side, y + high), "png", out.toFile());
    }

    /** The icons four times as large, for a look at build/icons.png. */
    @Test
    void iconSheet() throws IOException {
        List<Raster> icons = new ArrayList<>();
        BOOK.reels().forEach((key, reel) -> {
            if (key.startsWith(IconTables.PREFIX) && !key.endsWith("<")) {
                icons.add(reel.frames().getFirst());
            }
        });
        int zoom = 4;
        BufferedImage sheet = new BufferedImage(12 * 20 * zoom, (icons.size() / 12 + 1) * 20 * zoom, BufferedImage.TYPE_INT_RGB);
        for (int n = 0; n < icons.size(); n++) {
            Raster r = icons.get(n);
            for (int j = 0; j < 20 * zoom; j++) {
                for (int i = 0; i < 20 * zoom; i++) {
                    int px = i / zoom - 2;
                    int py = j / zoom - 2;
                    boolean on = r.filled(px, py);
                    sheet.setRGB(n % 12 * 20 * zoom + i, n / 12 * 20 * zoom + j, on ? r.rgba[py * r.w + px] >>> 8 : 0x1a1a26);
                }
            }
        }
        assertTrue(ImageIO.write(sheet, "png", Path.of("build", "icons.png").toFile()));
    }

    private static int filled(Raster r) {
        return (int) Arrays.stream(r.rgba).filter(c -> c != 0).count();
    }
}
