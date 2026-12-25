package io.worxbend.lodeember.client.gfx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

/**
 * Everything on screen goes through this: the 480 x 270 picture of the world, shown at a whole-number scale, and the
 * interface on top. Origin top left, y down. Colours are 0xRRGGBB from {@link Palette}. Draw calls are valid only
 * between {@link #begin} and {@link #end}.
 *
 * <p>The interface has a grid of its own, {@link #w} x {@link #h}. It is the same 480 x 270 as a rule. In large-text mode
 * its pixels are about one and a half times as big, so there are fewer of them: about 320 x 180. Screens must lay
 * themselves out from {@code w()} and {@code h()}, and snap to whole pixels.
 */
public final class Canvas implements Disposable {
    public static final int W = 480;
    public static final int H = 270;
    private static final int FONT_COLUMNS = 16;
    private static final int GLYPH_BOX = 12;
    /** First row of the font texture that holds glyphs. */
    private static final int GLYPH_ROW = 16;

    private final SpriteBatch batch;
    private final ShaderProgram shader = Shaders.batch();
    private final Texture white;
    private final Texture font;
    private final Matrix4 projection = new Matrix4();
    private final Color tint = new Color();
    /** Window px per px of the world picture. */
    private int scale = 1;
    /** Window px per px of the interface. */
    private int uiScale = 1;
    private int left;
    private int top;
    private boolean largeText;
    private float panelOpacity = 0.84f;
    private float fade = 1;
    private float shiftY;

    public Canvas() {
        batch = opaque(new SpriteBatch(4000, shader));
        Pixmap dot = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        dot.setColor(Color.WHITE);
        dot.fill();
        white = new Texture(dot);
        dot.dispose();
        font = bakeFont();
    }

    /** The content of a frame buffer drawn with {@link #topDown}, as a region that comes out the right way up. */
    public static TextureRegion upright(FrameBuffer buffer) {
        TextureRegion region = new TextureRegion(buffer.getColorBufferTexture());
        region.flip(false, true);
        return region;
    }

    /** Projection with the origin top left and y down, as used everywhere in the client. */
    public static Matrix4 topDown(Matrix4 out, int w, int h) {
        return out.setToOrtho(0, w, h, 0, 0, 1);
    }

    /** Blends colours as usual but keeps the target's alpha at 1, so overlays do not make the picture see-through. */
    public static SpriteBatch opaque(SpriteBatch batch) {
        batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
        return batch;
    }

    /** Letters in the first 256 boxes, then the glyphs. */
    private static Texture bakeFont() {
        int rows = GLYPH_ROW + (Glyph.values().length + FONT_COLUMNS - 1) / FONT_COLUMNS;
        Pixmap sheet = new Pixmap(FONT_COLUMNS * GLYPH_BOX, rows * GLYPH_BOX, Pixmap.Format.RGBA8888);
        sheet.setBlending(Pixmap.Blending.None);
        for (char c = ' '; c < 256; c++) {
            String[] art = c == ' ' ? new String[0] : PixelFont.glyph(c);
            for (int y = 0; y < art.length; y++) {
                for (int x = 0; x < art[y].length(); x++) {
                    if (art[y].charAt(x) == '#') {
                        sheet.drawPixel(c % FONT_COLUMNS * GLYPH_BOX + x, c / FONT_COLUMNS * GLYPH_BOX + y, -1);
                    }
                }
            }
        }
        for (Glyph g : Glyph.values()) {
            for (int y = 0; y < g.h; y++) {
                for (int x = 0; x < g.w; x++) {
                    int rgb = g.pixel(x, y);
                    if (rgb >= 0) {
                        sheet.drawPixel(g.ordinal() % FONT_COLUMNS * GLYPH_BOX + x,
                                (GLYPH_ROW + g.ordinal() / FONT_COLUMNS) * GLYPH_BOX + y, Palette.rgba(rgb, 255));
                    }
                }
            }
        }
        Texture t = new Texture(sheet);
        sheet.dispose();
        return t;
    }

    /** Takes over the settings that concern every screen. Once per frame, before input is read. */
    public void style(boolean newLargeText, float newPanelOpacity) {
        largeText = newLargeText;
        panelOpacity = newPanelOpacity;
        measure(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
    }

    private void measure(int width, int height) {
        scale = Math.max(1, Math.min(width / W, height / H));
        uiScale = largeText ? uiScale(scale) : scale;
        left = (width - W * scale) / 2;
        top = (height - H * scale) / 2;
    }

    /** One and a half times the scale of the world, rounded down to whole pixels: 2 to 3, 3 to 4, 4 to 6. */
    static int uiScale(int worldScale) {
        return worldScale * 3 / 2;
    }

    /** Width of the interface in its own px. */
    public int w() {
        return W * scale / uiScale;
    }

    public int h() {
        return H * scale / uiScale;
    }

    /** Interface px per px of the world picture: 1, or about two thirds with large text. */
    public float zoom() {
        return scale / (float) uiScale;
    }

    public void begin() {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        measure(width, height);
        Gdx.gl.glViewport(0, 0, width, height);
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        // The picture is centred on black; one unit is one interface px.
        float u = uiScale;
        projection.setToOrtho(-left / u, (width - left) / u, (height - top) / u, -top / u, 0, 1);
        batch.setProjectionMatrix(projection);
        fade = 1;
        shiftY = 0;
        batch.begin();
        clip(0, 0, W * scale / u, H * scale / u);
    }

    public void end() {
        batch.end();
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
    }

    /** Draws only inside this rectangle, until {@link #unclip}. */
    public void clip(float x, float y, float w, float h) {
        batch.flush();
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        int bottom = Gdx.graphics.getBackBufferHeight() - top - Math.round((y + h) * uiScale);
        Gdx.gl.glScissor(left + Math.round(x * uiScale), bottom, Math.max(0, Math.round(w * uiScale)), Math.max(0, Math.round(h * uiScale)));
    }

    public void unclip() {
        clip(0, 0, W * scale / (float) uiScale, H * scale / (float) uiScale);
    }

    /** Everything drawn from now on is this opaque and moved down by whole px, for menus that open. */
    public void ease(float opacity, int down) {
        fade = opacity;
        shiftY = down;
    }

    /** Window px to interface px. */
    public float fromWindowX(float x) {
        return (x * Gdx.graphics.getBackBufferWidth() / Math.max(1, Gdx.graphics.getWidth()) - left) / uiScale;
    }

    public float fromWindowY(float y) {
        return (y * Gdx.graphics.getBackBufferHeight() / Math.max(1, Gdx.graphics.getHeight()) - top) / uiScale;
    }

    /** The 480 x 270 picture of the world, filling the screen. */
    public void world(TextureRegion picture, int rgb) {
        Texture t = picture.getTexture();
        if (t.getMagFilter() != Texture.TextureFilter.Nearest || t.getMinFilter() != Texture.TextureFilter.Nearest) {
            t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        }
        batch.flush();
        batch.disableBlending();
        color(rgb, 1);
        batch.draw(t, 0, 0, W * zoom(), H * zoom(), picture.getU(), picture.getV(), picture.getU2(), picture.getV2());
        batch.flush();
        batch.enableBlending();
    }

    /** A veil over the whole screen. */
    public void dim(int rgb, float alpha) {
        color(rgb, alpha);
        batch.draw(white, 0, 0, W * zoom(), H * zoom());
    }

    public void fill(float x, float y, float w, float h, int rgb, float alpha) {
        color(rgb, alpha);
        float x0 = Math.round(x);
        float y0 = Math.round(y + shiftY);
        batch.draw(white, x0, y0, Math.round(x + w) - x0, Math.round(y + h + shiftY) - y0);
    }

    /** A one pixel frame, inside the rectangle. */
    public void frame(float x, float y, float w, float h, int rgb) {
        fill(x, y, w, 1, rgb, 1);
        fill(x, y + h - 1, w, 1, rgb, 1);
        fill(x, y + 1, 1, h - 2, rgb, 1);
        fill(x + w - 1, y + 1, 1, h - 2, rgb, 1);
    }

    /** The panel style of art-audio.md section 9. */
    public void panel(float x, float y, float w, float h) {
        frame(x - 1, y - 1, w + 2, h + 2, Palette.INK[0]);
        fill(x, y, w, h, Palette.INK[1], panelOpacity);
        frame(x, y, w, h, Palette.BRASS[1]);
        fill(x, y, w, 1, Palette.BRASS[3], 1);
        for (int corner = 0; corner < 4; corner++) {
            fill(x + (corner & 1) * (w - 1), y + (corner >> 1) * (h - 1), 1, 1, Palette.BRASS[5], 1);
        }
    }

    public void image(TextureRegion region, float x, float y) {
        image(region, x, y, region.getRegionWidth(), region.getRegionHeight(), 0xffffff, 1);
    }

    public void image(TextureRegion region, float x, float y, float w, float h, int rgb, float alpha) {
        color(rgb, alpha);
        batch.draw(region.getTexture(), Math.round(x), Math.round(y + shiftY), w, h, region.getU(), region.getV(), region.getU2(), region.getV2());
    }

    public void text(String text, float x, float y, int rgb) {
        text(text, x, y, rgb, 1);
    }

    /** @param size whole-number magnification */
    public void text(String text, float x, float y, int rgb, int size) {
        color(rgb, 1);
        float cx = Math.round(x);
        float cy = Math.round(y + shiftY);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i) < 256 ? text.charAt(i) : 1;
            float u = c % FONT_COLUMNS * GLYPH_BOX / (float) font.getWidth();
            float v = c / FONT_COLUMNS * GLYPH_BOX / (float) font.getHeight();
            if (c != ' ') {
                batch.draw(font, cx, cy, GLYPH_BOX * size, GLYPH_BOX * size, u, v,
                        u + GLYPH_BOX / (float) font.getWidth(), v + GLYPH_BOX / (float) font.getHeight());
            }
            cx += PixelFont.advance(c) * size;
        }
    }

    public void glyph(Glyph g, float x, float y) {
        glyph(g, x, y, 0xffffff, 1);
    }

    /** @param rgb tint; the arrows are white, so they take any colour */
    public void glyph(Glyph g, float x, float y, int rgb, float alpha) {
        color(rgb, alpha);
        float u = g.ordinal() % FONT_COLUMNS * GLYPH_BOX;
        float v = (GLYPH_ROW + g.ordinal() / FONT_COLUMNS) * GLYPH_BOX;
        batch.draw(font, Math.round(x), Math.round(y + shiftY), g.w, g.h, u / font.getWidth(), v / font.getHeight(),
                (u + g.w) / font.getWidth(), (v + g.h) / font.getHeight());
    }

    /** Text with a dark drop shadow, for use over the world. */
    public void label(String text, float x, float y, int rgb) {
        text(text, x + 1, y + 1, Palette.INK[0]);
        text(text, x, y, rgb);
    }

    public void labelCentered(String text, float x, float y, int rgb, int size) {
        textCentered(text, x + size, y + size, Palette.INK[0], size);
        textCentered(text, x, y, rgb, size);
    }

    /** Text ending at x. */
    public void textRight(String text, float x, float y, int rgb) {
        text(text, x - PixelFont.width(text), y, rgb);
    }

    public void textCentered(String text, float x, float y, int rgb, int size) {
        text(text, x - PixelFont.width(text) * size / 2f, y, rgb, size);
    }

    /** Dark trough and a bar with a lighter top row. */
    public void bar(float x, float y, float w, float h, float share, int[] ramp) {
        fill(x, y, w, h, Palette.INK[2], 1);
        float full = Math.round(w * Math.clamp(share, 0, 1));
        fill(x, y, full, h, ramp[ramp.length - 3], 1);
        fill(x, y, full, 1, ramp[ramp.length - 2], 1);
    }

    /** The focus frame of art-audio.md section 9, around a rectangle. */
    public void focus(float x, float y, float w, float h) {
        frame(x - 1, y - 1, w + 2, h + 2, Palette.EMBER[5]);
    }

    private void color(int rgb, float alpha) {
        tint.set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha * fade);
        batch.setColor(tint);
    }

    @Override
    public void dispose() {
        batch.dispose();
        shader.dispose();
        white.dispose();
        font.dispose();
    }
}
