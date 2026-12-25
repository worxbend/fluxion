package io.worxbend.lodeember.client.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Shaders;
import java.nio.IntBuffer;

/** The GPU side of the picture: buffers, uploads and the full-screen passes of art-audio.md 6.1. */
final class Pipeline implements Disposable {
    private static final int W = Canvas.W;
    private static final int H = Canvas.H;

    /** Everything the last pass needs to know. */
    static final class Look {
        int left;
        int top;
        long tick;
        final float[] ambientTop = new float[3];
        final float[] ambientBottom = new float[3];
        float lampPower = 1;
        boolean shimmer = true;
        /** 0 to 1, head under a liquid. */
        float under;
        /** 0 to 1, close to death. */
        float danger;
        float tideY = 1e9f;
        float groundY;
    }

    private final Sheet cells = new Sheet(W, H);
    private final Sheet mask = new Sheet(W, H);
    private final Sheet grid = new Sheet(LightGrid.W, LightGrid.H);
    private final Sheet lamp = new Sheet(Lamp.ANGLES, Lamp.STEPS);
    private final FrameBuffer scene = buffer(W, H, false);
    private final FrameBuffer halo = buffer(W, H, false);
    private final FrameBuffer small = buffer(W / 2, H / 2, true);
    private final FrameBuffer smallTurn = buffer(W / 2, H / 2, true);
    private final FrameBuffer large = buffer(W / 4, H / 4, true);
    private final FrameBuffer largeTurn = buffer(W / 4, H / 4, true);
    private final FrameBuffer result = buffer(W, H, false);
    private final TextureRegion picture = Canvas.upright(result);
    private final ShaderProgram plain = Shaders.batch();
    private final ShaderProgram actor = Shaders.pass(ScreenShaders.ACTOR);
    private final ShaderProgram glow = Shaders.pass(ScreenShaders.HALO);
    private final ShaderProgram bright = Shaders.pass(ScreenShaders.BRIGHT);
    private final ShaderProgram blur = Shaders.pass(ScreenShaders.BLUR);
    private final ShaderProgram compose = Shaders.pass(ScreenShaders.COMPOSE);
    private final SpriteBatch batch = new SpriteBatch(4000, plain);
    private final TextureRegion square = new TextureRegion(cells.texture);
    private final Matrix4 projection = new Matrix4();

    Pipeline() {
        grid.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        lamp.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        lamp.texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.ClampToEdge);
    }

    private static FrameBuffer buffer(int w, int h, boolean smooth) {
        FrameBuffer b = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        Texture.TextureFilter f = smooth ? Texture.TextureFilter.Linear : Texture.TextureFilter.Nearest;
        b.getColorBufferTexture().setFilter(f, f);
        return b;
    }

    /** Sends the painted world to the GPU and draws it as the ground layer of the scene. Leaves the scene open. */
    SpriteBatch beginScene(WorldPainter painter) {
        cells.upload(painter.pixels);
        mask.upload(painter.mask);
        scene.begin();
        batch.setProjectionMatrix(Canvas.topDown(projection, W, H));
        batch.setShader(plain);
        batch.disableBlending();
        batch.setColor(1, 1, 1, 1);
        batch.begin();
        batch.draw(cells.texture, 0, 0, W, H, 0, 0, 1, 1);
        batch.setShader(actor);
        return batch;
    }

    void endScene() {
        batch.end();
        scene.end();
    }

    /** Lights are added up; draw squares, the shader makes them round. */
    SpriteBatch beginHalos() {
        halo.begin();
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.setShader(glow);
        batch.enableBlending();
        batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE);
        batch.begin();
        return batch;
    }

    /** A region whose corners run from 0 to 1, as the halo shader wants them. */
    TextureRegion square() {
        return square;
    }

    void endHalos() {
        batch.end();
        halo.end();
        batch.disableBlending();
    }

    /** Lights the scene. Leaves the finished picture open for things drawn at full brightness on top. */
    SpriteBatch beginOverlay(LightGrid light, Explored explored, Lamp beam, Look look) {
        upload(light, explored);
        int[] through = lamp.data;
        for (int i = 0; i < through.length; i++) {
            through[i] = beam.through[i] << 24 | 255;
        }
        lamp.upload(through);

        pass(bright, scene, small, () -> bright.setUniformf("u_texel", 1f / W, 1f / H));
        blur(small, smallTurn, small, 2.5f);
        blur(small, largeTurn, large, 4.5f);

        result.begin();
        batch.setProjectionMatrix(Canvas.topDown(projection, W, H));
        batch.setShader(compose);
        batch.begin();
        bind(1, "u_cells", cells.texture);
        bind(2, "u_mask", mask.texture);
        bind(3, "u_grid", grid.texture);
        bind(4, "u_lamp", lamp.texture);
        bind(5, "u_halo", halo.getColorBufferTexture());
        bind(6, "u_bloomSmall", small.getColorBufferTexture());
        bind(7, "u_bloomLarge", large.getColorBufferTexture());
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        compose.setUniformf("u_origin", look.left, look.top);
        compose.setUniformf("u_gridBox", light.x0, light.y0, LightGrid.W * LightGrid.CELL, LightGrid.H * LightGrid.CELL);
        compose.setUniform3fv("u_ambientTop", look.ambientTop, 0, 3);
        compose.setUniform3fv("u_ambientBottom", look.ambientBottom, 0, 3);
        compose.setUniformf("u_lampAt", beam.x, beam.y, beam.aim, look.lampPower);
        compose.setUniformf("u_lampColor", 1.28f, 1.14f, 0.90f);
        compose.setUniformf("u_time", look.tick % 100_000);
        compose.setUniformf("u_shimmer", look.shimmer ? 1 : 0);
        compose.setUniformf("u_under", look.under);
        compose.setUniformf("u_danger", look.danger);
        compose.setUniformf("u_tide", look.tideY);
        compose.setUniformf("u_ground", look.groundY);
        batch.setColor(1, 1, 1, 1);
        batch.draw(scene.getColorBufferTexture(), 0, 0, W, H, 0, 0, 1, 1);
        batch.setShader(plain);
        batch.enableBlending();
        Canvas.opaque(batch);
        return batch;
    }

    TextureRegion endOverlay() {
        batch.end();
        result.end();
        return picture;
    }

    private void upload(LightGrid light, Explored explored) {
        int[] out = grid.data;
        for (int i = 0; i < out.length; i++) {
            int r = Math.min(255, Math.round(light.light[i * 3] * 255));
            int g = Math.min(255, Math.round(light.light[i * 3 + 1] * 255));
            int b = Math.min(255, Math.round(light.light[i * 3 + 2] * 255));
            int known = explored.level((light.x0 >> 2) + i % LightGrid.W, (light.y0 >> 2) + i / LightGrid.W);
            out[i] = r << 24 | g << 16 | b << 8 | known;
        }
        grid.upload(out);
    }

    private void bind(int unit, String name, Texture texture) {
        texture.bind(unit);
        compose.setUniformi(name, unit);
    }

    private void blur(FrameBuffer from, FrameBuffer turn, FrameBuffer to, float radius) {
        pass(blur, from, turn, () -> {
            blur.setUniformf("u_step", 1f / turn.getWidth(), 0);
            blur.setUniformf("u_radius", radius);
        });
        pass(blur, turn, to, () -> {
            blur.setUniformf("u_step", 0, 1f / to.getHeight());
            blur.setUniformf("u_radius", radius);
        });
    }

    private void pass(ShaderProgram shader, FrameBuffer from, FrameBuffer to, Runnable uniforms) {
        to.begin();
        batch.setProjectionMatrix(Canvas.topDown(projection, to.getWidth(), to.getHeight()));
        batch.setShader(shader);
        batch.setColor(1, 1, 1, 1);
        batch.begin();
        uniforms.run();
        batch.draw(from.getColorBufferTexture(), 0, 0, to.getWidth(), to.getHeight(), 0, 0, 1, 1);
        batch.end();
        to.end();
    }

    @Override
    public void dispose() {
        for (Disposable d : new Disposable[] {cells, mask, grid, lamp, scene, halo, small, smallTurn, large, largeTurn, result,
                batch, plain, actor, glow, bright, blur, compose}) {
            d.dispose();
        }
    }

    /** A texture refilled from an array every frame. */
    private static final class Sheet implements Disposable {
        final int[] data;
        final Texture texture;
        private final Pixmap image;
        private final IntBuffer ints;

        Sheet(int w, int h) {
            data = new int[w * h];
            image = new Pixmap(w, h, Pixmap.Format.RGBA8888);
            ints = image.getPixels().asIntBuffer();
            texture = new Texture(image);
        }

        void upload(int[] pixels) {
            ints.clear();
            ints.put(pixels);
            texture.bind();
            Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, image.getWidth(), image.getHeight(), GL20.GL_RGBA,
                    GL20.GL_UNSIGNED_BYTE, image.getPixels());
        }

        @Override
        public void dispose() {
            texture.dispose();
            image.dispose();
        }
    }
}
