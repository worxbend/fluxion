package io.worxbend.lodeember.client.sprite;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.gfx.Palette;
import java.util.HashMap;
import java.util.Map;

/**
 * All sprites and icons, packed into one texture at startup. Used by the renderer and the interface.
 *
 * <p>Baseline: one still frame per id, and a framed box for ids nobody has drawn yet.
 */
public final class Sprites implements Disposable {
    private static final int SIZE = 1024;

    private final Pixmap sheet = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
    private final Map<String, TextureRegion> regions = new HashMap<>();
    private final Texture texture;
    private int nextX;
    private int nextY;
    private int rowHeight;

    public Sprites() {
        texture = new Texture(SIZE, SIZE, Pixmap.Format.RGBA8888);
        SpriteTables.GRIDS.forEach((id, grid) -> {
            add(id, GridSprite.of(id, grid));
            add(id + "<", GridSprite.mirrored(id, grid));
        });
        texture.draw(sheet, 0, 0);
    }

    private void add(String key, GridSprite s) {
        if (nextX + s.w > SIZE) {
            nextX = 0;
            nextY += rowHeight + 1;
            rowHeight = 0;
        }
        for (int y = 0; y < s.h; y++) {
            for (int x = 0; x < s.w; x++) {
                sheet.drawPixel(nextX + x, nextY + y, s.rgba[y * s.w + x]);
            }
        }
        regions.put(key, new TextureRegion(texture, nextX, nextY, s.w, s.h));
        nextX += s.w + 1;
        rowHeight = Math.max(rowHeight, s.h);
    }

    /**
     * The picture for a moment of an animation.
     *
     * @param id content id, for example {@code enm.borer}
     * @param anim animation name of art-audio.md 5.2, or null for the only one
     * @param tick ticks since it began
     */
    public TextureRegion frame(String id, String anim, long tick, boolean left) {
        TextureRegion found = regions.get(left ? id + "<" : id);
        return found != null ? found : missing(id);
    }

    /** Menu icon of an item, resource, upgrade or building; 16 x 16. */
    public TextureRegion icon(String id) {
        TextureRegion found = regions.get(id);
        return found != null ? found : missing(id);
    }

    public boolean has(String id) {
        return regions.containsKey(id);
    }

    private TextureRegion missing(String id) {
        return regions.computeIfAbsent(id, key -> {
            if (nextX + 13 > SIZE) {
                nextX = 0;
                nextY += rowHeight + 1;
                rowHeight = 0;
            }
            sheet.setColor(Palette.rgba(Palette.INK[2], 255));
            sheet.fillRectangle(nextX, nextY, 12, 12);
            sheet.setColor(Palette.rgba(Palette.at(Palette.STEEL, 3 + (key.hashCode() & 1)), 255));
            sheet.drawRectangle(nextX, nextY, 12, 12);
            texture.draw(sheet, 0, 0);
            TextureRegion box = new TextureRegion(texture, nextX, nextY, 12, 12);
            nextX += 13;
            rowHeight = Math.max(rowHeight, 12);
            return box;
        });
    }

    @Override
    public void dispose() {
        texture.dispose();
        sheet.dispose();
    }
}
