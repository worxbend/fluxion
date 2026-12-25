package io.worxbend.lodeember.client.render;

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
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.Shaders;
import io.worxbend.lodeember.client.sprite.Sprites;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Body;
import java.nio.IntBuffer;
import java.util.BitSet;

/**
 * Baseline picture: flat coloured cells with lit edges, a plain back wall and still sprites.
 *
 * <p>Still to do (rendering workstream): baked textures, light, headlamp, bloom, biome backgrounds, effects, shake.
 */
final class BasicRenderer implements GameRenderer {
    private static final int W = Canvas.W;
    private static final int H = Canvas.H;

    private final Sprites sprites;
    private final int[] pixels = new int[W * H];
    private final Pixmap image = new Pixmap(W, H, Pixmap.Format.RGBA8888);
    private final IntBuffer imageInts = image.getPixels().asIntBuffer();
    private final Texture cells = new Texture(image);
    private final FrameBuffer target = new FrameBuffer(Pixmap.Format.RGBA8888, W, H, false);
    private final TextureRegion result = Canvas.upright(target);
    private final ShaderProgram shader = Shaders.batch();
    private final SpriteBatch batch = Canvas.opaque(new SpriteBatch(1000, shader));
    private final Matrix4 projection = new Matrix4();
    private final MaterialColors colors = new MaterialColors();
    /** Views the camera has been to, one bit per 16 x 16 px. */
    private final BitSet seen = new BitSet();
    private float centerX;
    private float centerY;
    private boolean placed;
    private int left;
    private int top;

    BasicRenderer(Sprites sprites, Settings settings) {
        this.sprites = sprites;
    }

    @Override
    public void event(GameEvent event) {}

    @Override
    public void tick(RunView run) {
        PlayerView p = run.player();
        float goalX = p.body().centerX() + Math.clamp(p.aimX() - p.body().centerX(), -240, 240) * 0.15f;
        float goalY = p.body().centerY() + Math.clamp(p.aimY() - p.body().centerY(), -135, 135) * 0.15f - 10;
        // Snap on the first tick and after a teleport.
        if (!placed || Math.abs(goalX - centerX) > W || Math.abs(goalY - centerY) > H) {
            centerX = goalX;
            centerY = goalY;
            placed = true;
        }
        centerX += (goalX - centerX) * 0.12f;
        centerY += (goalY - centerY) * 0.12f;
        left = Math.clamp(Math.round(centerX) - W / 2, 0, Math.max(0, run.world().w - W));
        top = Math.clamp(Math.round(centerY) - H / 2, 0, Math.max(0, run.world().h - H));
        for (int y = top >> 4; y <= top + H >> 4; y++) {
            seen.set(y << 8 | left >> 4, y << 8 | left + W >> 4);
        }
    }

    @Override
    public boolean explored(int worldX, int worldY) {
        return worldX >= 0 && worldY >= 0 && seen.get(worldY >> 4 << 8 | worldX >> 4);
    }

    @Override
    public boolean holdsTime() {
        return false;
    }

    @Override
    public float worldX(float canvasX) {
        return left + canvasX;
    }

    @Override
    public float worldY(float canvasY) {
        return top + canvasY;
    }

    @Override
    public TextureRegion draw(RunView run) {
        if (!placed) {
            tick(run);
        }
        compose(run);
        target.begin();
        batch.setProjectionMatrix(Canvas.topDown(projection, W, H));
        batch.begin();
        batch.setColor(Color.WHITE);
        batch.draw(cells, 0, 0, W, H, 0, 0, 1, 1);
        for (GateView g : run.gates()) {
            batch.setColor(g.powered() ? Color.WHITE : Color.GRAY);
            image(sprites.icon("prop.gate"), g.x() - 24, g.y() - 48, 48, 48);
        }
        batch.setColor(Color.WHITE);
        for (EnemyView e : run.enemies()) {
            body(sprites.frame(e.type(), e.anim(), e.animTick(), e.facingLeft()), e.body());
        }
        player(run.player());
        Projectiles shots = run.projectiles();
        for (int i = 0; i < shots.count(); i++) {
            TextureRegion r = sprites.frame(shots.spec(i).sprite(), null, 0, false);
            float angle = (float) Math.toDegrees(Math.atan2(shots.vy(i), shots.vx(i)));
            turned(r, shots.x(i) - left, shots.y(i) - top, r.getRegionWidth() / 2f, r.getRegionHeight() / 2f, angle, false);
        }
        batch.end();
        target.end();
        return result;
    }

    private void player(PlayerView p) {
        Body b = p.body();
        body(sprites.frame("prospector", p.anim(), p.animTick(), p.facingLeft()), b);
        PlayerView.WeaponView weapon = p.weapons().get(p.weaponSlot());
        String held = p.drilling() || weapon == null ? "tool.drill" : weapon.id();
        float angle = (float) Math.toDegrees(Math.atan2(p.aimY() - b.centerY(), p.aimX() - b.centerX()));
        turned(sprites.icon(held), b.centerX() - left, b.centerY() + 2 - top, 4, 4, angle, p.facingLeft());
    }

    /** Stands a sprite on the feet of a body. Sprites carry a one pixel outline. */
    private void body(TextureRegion r, Body b) {
        image(r, Math.round(b.centerX() - r.getRegionWidth() / 2f), Math.round(b.footY()) + 1 - r.getRegionHeight(),
                r.getRegionWidth(), r.getRegionHeight());
    }

    /** At a world position. */
    private void image(TextureRegion r, float x, float y, float w, float h) {
        batch.draw(r.getTexture(), x - left, y - top, w, h, r.getU(), r.getV(), r.getU2(), r.getV2());
    }

    private void turned(TextureRegion r, float x, float y, float pivotX, float pivotY, float degrees, boolean flip) {
        batch.draw(r.getTexture(), Math.round(x - pivotX), Math.round(y - pivotY), pivotX, pivotY, r.getRegionWidth(),
                r.getRegionHeight(), 1, flip ? -1 : 1, degrees, r.getRegionX(), r.getRegionY(), r.getRegionWidth(),
                r.getRegionHeight(), false, true);
    }

    private void compose(RunView run) {
        CellWorld world = run.world();
        int ground = run.layout().groundY() + 6;
        for (int y = 0; y < H; y++) {
            int wy = top + y;
            int wall = wy < ground ? Palette.mix(0x3a3358, 0xc4614a, Math.clamp((wy / 24 * 24 - 100) / 300f, 0, 1))
                    : Palette.mix(0x18202a, 0x0c0a10, Math.clamp((wy - ground) / 200f, 0, 1));
            for (int x = 0; x < W; x++) {
                int wx = left + x;
                pixels[y * W + x] = Palette.rgba(pixel(world, wx, wy, wall), 255);
            }
        }
        imageInts.clear();
        imageInts.put(pixels);
        cells.bind();
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, W, H, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, image.getPixels());
    }

    private int pixel(CellWorld world, int x, int y, int wall) {
        int c = world.get(x, y);
        int m = c & Cell.MAT_MASK;
        if (m == Mat.AIR) {
            return wall;
        }
        float level = 0;
        if (Materials.KIND[m] == Kind.SOLID || Materials.KIND[m] == Kind.POWDER) {
            level += open(world, x, y - 1) ? 1.6f : 0;
            level += open(world, x - 1, y) ? 0.6f : 0;
            level -= open(world, x, y + 1) ? 0.9f : 0;
        } else if (open(world, x, y - 1)) {
            level += 1.5f;
        }
        return colors.of(m, Cell.shade(c), level);
    }

    private static boolean open(CellWorld world, int x, int y) {
        Kind k = Materials.KIND[world.mat(x, y)];
        return k == Kind.EMPTY || k == Kind.GAS || k == Kind.FIRE;
    }

    @Override
    public void dispose() {
        batch.dispose();
        shader.dispose();
        target.dispose();
        cells.dispose();
        image.dispose();
    }
}
