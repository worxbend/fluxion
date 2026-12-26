package io.worxbend.lodeember.client.render;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.sprite.Sprites;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.phys.Body;

/** Ties the parts of the picture together. The work is in {@link WorldPainter}, {@link LightGrid}, {@link Actors} and {@link Pipeline}. */
final class LitRenderer implements GameRenderer {
    /** Light above this makes a place known. */
    private static final float SEEN = 0.12f;
    private static final int LIGHT_ROUNDS = 4;

    private final Settings settings;
    private final Camera camera = new Camera();
    private final Effects effects;
    private final Actors actors;
    private final Lights lights = new Lights();
    private final WorldPainter painter = new WorldPainter();
    private final LightGrid grid = new LightGrid();
    private final Lamp lamp = new Lamp();
    private final Pipeline pipeline = new Pipeline();
    private final Pipeline.Look look = new Pipeline.Look();
    private Explored explored;
    private final Variant[] variants = new Variant[5];
    private boolean ticked;
    private int frame;
    private final Repaint repaint = new Repaint();
    /** The last picture. Nothing but {@link #paint} draws into its buffer, so it stays good. */
    private TextureRegion picture;

    LitRenderer(Sprites sprites, Settings settings) {
        this.settings = settings;
        effects = new Effects(settings);
        actors = new Actors(sprites, settings, effects);
    }

    @Override
    public void event(GameEvent event) {
        effects.event(event);
        repaint.changed();
    }

    @Override
    public void tick(RunView run) {
        RunView seen = Staged.of(run);
        Staged.cues(run, effects);
        camera.follow(seen.player(), seen.world());
        effects.tick(seen, camera.left, camera.top);
        actors.tick(seen);
        ticked = true;
        repaint.changed();
    }

    @Override
    public boolean holdsTime() {
        boolean holds = effects.impact.holds();
        if (holds) {
            // The world stands still, but the shake does not.
            repaint.changed();
        }
        return holds;
    }

    @Override
    public boolean explored(int worldX, int worldY) {
        return explored != null && explored.seen(worldX, worldY);
    }

    @Override
    public float worldX(float canvasX) {
        return camera.left + canvasX;
    }

    @Override
    public float worldY(float canvasY) {
        return camera.top + canvasY;
    }

    @Override
    public TextureRegion draw(RunView run) {
        if (repaint.due(System.nanoTime())) {
            picture = paint(run);
        }
        return picture;
    }

    private TextureRegion paint(RunView run) {
        RunView seen = Staged.of(run);
        if (!ticked) {
            camera.follow(seen.player(), seen.world());
        }
        CellWorld world = seen.world();
        if (explored == null) {
            explored = new Explored(world);
            for (int tier = 0; tier < variants.length; tier++) {
                variants[tier] = seen.layout().variant(tier);
            }
            painter.variants(variants);
        }
        int left = Math.clamp(camera.left + effects.impact.offsetX(), 0, Math.max(0, world.w - WorldPainter.W));
        int top = Math.clamp(camera.top + effects.impact.offsetY(), 0, Math.max(0, world.h - WorldPainter.H));
        light(seen, left, top);
        painter.paint(world, grid, scene(seen, left, top), settings);
        describe(seen, left, top);

        SpriteBatch batch = pipeline.beginScene(painter);
        actors.draw(seen, batch, left, top);
        pipeline.endScene();
        batch = pipeline.beginHalos();
        TextureRegion halo = pipeline.square();
        for (Lights.Light l : lights.all()) {
            batch.setColor((l.rgb() >> 16 & 255) / 255f, (l.rgb() >> 8 & 255) / 255f, (l.rgb() & 255) / 255f, Math.min(1, l.glow()));
            batch.draw(halo, l.x() - left - l.radius(), l.y() - top - l.radius(), l.radius() * 2, l.radius() * 2);
        }
        pipeline.endHalos();
        batch = pipeline.beginOverlay(grid, explored, lamp, look);
        actors.numbers(batch, left, top);
        frame++;
        return pipeline.endOverlay();
    }

    private void light(RunView run, int left, int top) {
        PlayerView p = run.player();
        Body b = p.body();
        lights.clear();
        actors.lights(run, lights);
        effects.lights(lights);
        // On the low setting light spreads half as well, and only every other frame.
        if (!settings.lowLight || frame % 2 == 0 || grid.x0 != (left - LightGrid.MARGIN & -LightGrid.CELL)
                || grid.y0 != (top - LightGrid.MARGIN & -LightGrid.CELL)) {
            grid.read(run.world(), left, top);
            for (Lights.Light l : lights.all()) {
                grid.source(l.x(), l.y(), l.rgb(), l.reach());
            }
            grid.flow(settings.lowLight ? LIGHT_ROUNDS / 2 : LIGHT_ROUNDS);
        }
        float side = p.facingLeft() ? -1 : 1;
        lamp.shine(run.world(), b.centerX() + side * 3, b.y + 3, Aim.angle(p));
        remember(run, left, top);
    }

    private void remember(RunView run, int left, int top) {
        int ground = run.layout().groundY();
        for (int gy = top >> 2; gy <= top + WorldPainter.H >> 2; gy++) {
            for (int gx = left >> 2; gx <= left + WorldPainter.W >> 2; gx++) {
                // The formula of the lamp is dear, and most of the view has been known for long.
                if (explored.settled(gx, gy)) {
                    continue;
                }
                float x = gx * 4 + 2;
                float y = gy * 4 + 2;
                if (y < ground + 12 || grid.at(x, y) * 1.8f > SEEN || lamp.at(x, y) > SEEN) {
                    explored.lit(gx, gy);
                }
            }
        }
    }

    private static WorldPainter.Scene scene(RunView run, int left, int top) {
        Body b = run.player().body();
        int evening = Math.clamp((int) (run.director().minute() / 4), 0, 3);
        boolean ablaze = run.phase() == RunPhase.SIEGE || run.phase() == RunPhase.SURGE;
        return new WorldPainter.Scene(left, top, run.layout().groundY(), run.tick(), evening, ablaze,
                run.stats().rank("up.prospector") > 0, b.centerX(), b.centerY());
    }

    private void describe(RunView run, int left, int top) {
        PlayerView p = run.player();
        int ground = run.layout().groundY();
        look.groundY = ground;
        look.left = left;
        look.top = top;
        look.tick = run.tick();
        BiomeLook.ambient(ground, top, variants, look.ambientTop);
        BiomeLook.ambient(ground, top + WorldPainter.H, variants, look.ambientBottom);
        float bright = settings.brighterCaves ? 1.6f : 1;
        float dusk = 1 - 0.09f * Math.clamp((int) (run.director().minute() / 4), 0, 3);
        for (int k = 0; k < 3; k++) {
            look.ambientTop[k] *= bright * (top < ground ? dusk : 1);
            look.ambientBottom[k] *= bright;
        }
        // The deep glows red before the tide is in sight.
        float gap = run.tideY() == Integer.MAX_VALUE ? 1e6f : Math.max(0, run.tideY() - p.body().footY());
        float dread = Math.clamp(1 - gap / 500, 0, 1);
        look.ambientTop[0] += 0.10f * dread;
        look.ambientBottom[0] += 0.22f * dread;
        look.tideY = run.tideY() == Integer.MAX_VALUE ? 1e9f : run.tideY();
        look.lampPower = p.dead() ? 0.25f : 1;
        look.shimmer = !settings.reduceMotion;
        int head = run.world().mat((int) p.body().centerX(), (int) p.body().y + 3);
        float under = WorldPainter.liquid(head) ? 1 : 0;
        look.under = settings.reduceMotion ? 0 : look.under + (under - look.under) * 0.2f;
        float health = p.health() / Math.max(1, p.maxHealth());
        float pulse = settings.reduceMotion ? 1 : 0.8f + 0.2f * (float) Math.sin(run.tick() * 0.05);
        look.danger = health < 0.25f && !p.dead() ? (0.35f + (0.25f - health) * 1.6f) * pulse : 0;
    }

    @Override
    public void dispose() {
        pipeline.dispose();
    }
}
