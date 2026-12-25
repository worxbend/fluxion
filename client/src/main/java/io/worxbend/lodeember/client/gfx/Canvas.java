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
 * The 480 x 270 picture everything ends up on, shown at a whole-number scale. Origin top left, y down. Colours are
 * 0xRRGGBB from {@link Palette}. Draw calls are valid only between {@link #begin} and {@link #end}.
 */
public final class Canvas implements Disposable {
    public static final int W = 480;
    public static final int H = 270;
    private static final int FONT_COLUMNS = 16;
    private static final int GLYPH_BOX = 12;

    private final SpriteBatch batch;
    private final ShaderProgram shader = Shaders.batch();
    private final FrameBuffer target = new FrameBuffer(Pixmap.Format.RGBA8888, W, H, false);
    private final TextureRegion picture;
    private final Texture white;
    private final Texture font;
    private final Matrix4 projection = new Matrix4();
    private final Color tint = new Color();
    private int scale = 1;
    private int left;
    private int top;

    public Canvas() {
        batch = opaque(new SpriteBatch(4000, shader));
        target.getColorBufferTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        picture = upright(target);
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

    private static Texture bakeFont() {
        Pixmap sheet = new Pixmap(FONT_COLUMNS * GLYPH_BOX, 16 * GLYPH_BOX, Pixmap.Format.RGBA8888);
        sheet.setColor(Color.WHITE);
        for (char c = ' '; c < 256; c++) {
            String[] rows = c == ' ' ? new String[0] : PixelFont.glyph(c);
            for (int y = 0; y < rows.length; y++) {
                for (int x = 0; x < rows[y].length(); x++) {
                    if (rows[y].charAt(x) == '#') {
                        sheet.drawPixel(c % FONT_COLUMNS * GLYPH_BOX + x, c / FONT_COLUMNS * GLYPH_BOX + y);
                    }
                }
            }
        }
        Texture t = new Texture(sheet);
        sheet.dispose();
        return t;
    }

    public void begin() {
        target.begin();
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.setProjectionMatrix(topDown(projection, W, H));
        batch.begin();
    }

    public void end() {
        batch.end();
        target.end();
    }

    /** Shows the finished picture in the window, as large as fits, centred on black. */
    public void present() {
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        scale = Math.max(1, Math.min(w / W, h / H));
        left = (w - W * scale) / 2;
        top = (h - H * scale) / 2;
        Gdx.gl.glViewport(0, 0, w, h);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.setProjectionMatrix(topDown(projection, w, h));
        batch.begin();
        batch.disableBlending();
        image(picture, left, top, W * scale, H * scale, 0xffffff, 1);
        batch.enableBlending();
        batch.end();
    }

    /** Window px to canvas px. */
    public float fromWindowX(float x) {
        return (x * Gdx.graphics.getBackBufferWidth() / Math.max(1, Gdx.graphics.getWidth()) - left) / scale;
    }

    public float fromWindowY(float y) {
        return (y * Gdx.graphics.getBackBufferHeight() / Math.max(1, Gdx.graphics.getHeight()) - top) / scale;
    }

    public void fill(float x, float y, float w, float h, int rgb, float alpha) {
        color(rgb, alpha);
        batch.draw(white, x, y, w, h);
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
        fill(x, y, w, h, Palette.INK[1], 0.84f);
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
        batch.draw(region.getTexture(), x, y, w, h, region.getU(), region.getV(), region.getU2(), region.getV2());
    }

    public void text(String text, float x, float y, int rgb) {
        text(text, x, y, rgb, 1);
    }

    /** @param size whole-number magnification */
    public void text(String text, float x, float y, int rgb, int size) {
        color(rgb, 1);
        float cx = Math.round(x);
        float cy = Math.round(y);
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

    /** Text with a dark drop shadow, for use over the world. */
    public void label(String text, float x, float y, int rgb) {
        text(text, x + 1, y + 1, Palette.INK[0]);
        text(text, x, y, rgb);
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

    private void color(int rgb, float alpha) {
        tint.set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
        batch.setColor(tint);
    }

    @Override
    public void dispose() {
        batch.dispose();
        shader.dispose();
        target.dispose();
        white.dispose();
        font.dispose();
    }
}
