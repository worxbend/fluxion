package io.worxbend.lodeember.client.sprite;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.gfx.Palette;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * All sprites and icons, packed into one texture at startup. Used by the renderer and the interface. An id nobody has
 * drawn shows a framed box.
 *
 * <p>Solid pixels have an alpha of 255, glowing ones 254: a difference only the world shader looks at.
 */
public final class Sprites implements Disposable {
    private static final int SIZE = 2048;
    private static final int PLAIN = 255;
    private static final int GLOWING = 254;

    private final SpriteBook book = new SpriteBook();
    private final Map<Raster, TextureRegion> regions = new IdentityHashMap<>();
    private final Map<String, TextureRegion> missing = new HashMap<>();
    private final Texture texture;
    private final TextureRegion dot;
    private int nextX;
    private int nextY;
    private int rowHeight;

    public Sprites() {
        Pixmap sheet = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
        sheet.setBlending(Pixmap.Blending.None);
        texture = new Texture(SIZE, SIZE, Pixmap.Format.RGBA8888);
        sheet.setColor(-1);
        sheet.fillRectangle(0, 0, 4, 4);
        dot = new TextureRegion(texture, 1, 1, 2, 2);
        nextX = 5;
        rowHeight = 4;
        List<Raster> all = new ArrayList<>();
        book.reels().values().forEach(reel -> all.addAll(reel.frames()));
        // Rows of similar height waste little.
        all.sort(Comparator.comparingInt((Raster r) -> -r.h));
        for (Raster r : all) {
            if (!regions.containsKey(r)) {
                regions.put(r, place(sheet, r));
            }
        }
        texture.draw(sheet, 0, 0);
        sheet.dispose();
    }

    private TextureRegion place(Pixmap sheet, Raster r) {
        reserve(r.w, r.h);
        for (int y = 0; y < r.h; y++) {
            for (int x = 0; x < r.w; x++) {
                int c = r.rgba[y * r.w + x];
                if (c != 0) {
                    sheet.drawPixel(nextX + x, nextY + y, c & ~255 | (r.glow[y * r.w + x] ? GLOWING : PLAIN));
                }
            }
        }
        TextureRegion region = new TextureRegion(texture, nextX, nextY, r.w, r.h);
        nextX += r.w + 1;
        return region;
    }

    private void reserve(int w, int h) {
        if (nextX + w > SIZE) {
            nextX = 0;
            nextY += rowHeight + 1;
            rowHeight = 0;
        }
        rowHeight = Math.max(rowHeight, h);
        if (nextY + h > SIZE) {
            throw new IllegalStateException("The sprite sheet is full");
        }
    }

    /**
     * The picture for a moment of an animation. Another look of the same thing is {@code id@n}, for example
     * {@code enm.rimeback@1} or {@code bld.forge@3}; unknown looks and animations fall back to the normal ones.
     *
     * @param id content id, for example {@code enm.borer}
     * @param anim animation name of art-audio.md 5.2, or null for the only one
     * @param tick ticks since it began
     */
    public TextureRegion frame(String id, String anim, long tick, boolean left) {
        Reel reel = book.find(id, anim, left);
        return reel == null ? missing(id) : regions.get(reel.frames().get(reel.frameAt(tick)));
    }

    /** Menu icon of an item, resource, upgrade, building, contract or status effect; 16 x 16. {@code hud.*} is 9 x 9. */
    public TextureRegion icon(String id) {
        Reel reel = book.find(IconTables.PREFIX + id, null, false);
        return reel == null ? frame(id, null, 0, false) : regions.get(reel.frames().getFirst());
    }

    public boolean has(String id) {
        return book.find(id, null, false) != null || book.find(IconTables.PREFIX + id, null, false) != null;
    }

    /** One white pixel, for plain rectangles in the same draw call. */
    public TextureRegion dot() {
        return dot;
    }

    private TextureRegion missing(String id) {
        return missing.computeIfAbsent(id, key -> {
            reserve(12, 12);
            Pixmap box = new Pixmap(12, 12, Pixmap.Format.RGBA8888);
            box.setColor(Palette.rgba(Palette.INK[2], 255));
            box.fill();
            box.setColor(Palette.rgba(Palette.at(Palette.STEEL, 3 + (key.hashCode() & 1)), 255));
            box.drawRectangle(0, 0, 12, 12);
            texture.draw(box, nextX, nextY);
            box.dispose();
            TextureRegion region = new TextureRegion(texture, nextX, nextY, 12, 12);
            nextX += 13;
            return region;
        });
    }

    @Override
    public void dispose() {
        texture.dispose();
    }
}
