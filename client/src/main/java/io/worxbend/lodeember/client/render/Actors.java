package io.worxbend.lodeember.client.render;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.sprite.Sprites;
import io.worxbend.lodeember.client.sprite.TileNoise;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Debris;
import java.util.Arrays;

/** Draws everything that is not a cell, and says which lights it carries. */
final class Actors {
    private static final int LINKS = 7;
    /** What enemies and loot shine by themselves: nobody should be bitten by something that cannot be seen. */
    private static final float LIFT = 0.6f;
    /** The lit upper edge of every creature. */
    private static final int RIM = Palette.BONE[3];
    private static final float RIM_GLOW = 0.4f;
    /** Vertex alpha that asks the shader for the picture with its own glow. */
    private static final float PICTURE = 1;
    private static final int BUILD_IN = 8;
    /** The player's own gate is drawn as the structure it is. */
    private static final String RELAY = "gate.relay";

    private final Sprites sprites;
    private final Settings settings;
    private final Effects effects;
    /** The scarf: linked points that lag behind the neck. */
    private final float[] scarfX = new float[LINKS];
    private final float[] scarfY = new float[LINKS];
    private boolean scarfPlaced;
    /** Smoothed height of the drawn player, so that ledges do not jolt. */
    private float lag;
    private float lastFoot;
    private int recoil;
    private int muzzlesSeen;
    private SpriteBatch batch;
    private int left;
    private int top;

    Actors(Sprites sprites, Settings settings, Effects effects) {
        this.sprites = sprites;
        this.settings = settings;
        this.effects = effects;
    }

    // ---- every tick

    void tick(RunView run) {
        PlayerView p = run.player();
        Body b = p.body();
        float step = lastFoot - b.footY();
        if (b.onGround && Math.abs(step) >= 1 && Math.abs(step) <= 5) {
            lag = Math.clamp(lag + step, -6, 6);
        }
        lag *= 0.72f;
        lastFoot = b.footY();
        recoil = Math.max(0, recoil - 1);
        if (effects.muzzles.size() > muzzlesSeen) {
            recoil = 8;
        }
        muzzlesSeen = effects.muzzles.size();
        scarf(p);
    }

    private void scarf(PlayerView p) {
        Body b = p.body();
        float side = p.facingLeft() ? 1 : -1;
        float neckX = b.centerX() + side * 3;
        float neckY = b.y + 7 + lag;
        if (!scarfPlaced || Math.hypot(scarfX[0] - neckX, scarfY[0] - neckY) > 60) {
            scarfPlaced = true;
            Arrays.fill(scarfX, neckX);
            Arrays.fill(scarfY, neckY);
        }
        scarfX[0] = neckX;
        scarfY[0] = neckY;
        boolean flying = p.anim().equals("fly");
        for (int i = 1; i < LINKS; i++) {
            float wave = (float) Math.sin(effects.now() * 0.16 - i * 0.9) * (0.25f + Math.min(1, Math.abs(b.vx) / 90) * 0.35f);
            scarfX[i] += side * 0.55f - b.vx * 0.006f;
            scarfY[i] += (flying ? -0.1f : 0.42f) - b.vy * 0.004f + wave;
            float dx = scarfX[i] - scarfX[i - 1];
            float dy = scarfY[i] - scarfY[i - 1];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float most = 2.4f;
            if (d > most) {
                scarfX[i] = scarfX[i - 1] + dx / d * most;
                scarfY[i] = scarfY[i - 1] + dy / d * most;
            }
        }
    }

    // ---- light

    void lights(RunView run, Lights out) {
        PlayerView p = run.player();
        Body b = p.body();
        long t = run.tick();
        if (p.anim().equals("fly")) {
            float side = p.facingLeft() ? 1 : -1;
            float flicker = 0.9f + 0.2f * (TileNoise.at((int) (t / 2), 3, 1) - 0.5f);
            out.add(b.centerX() + side * 6, b.footY() + 4, 34, Palette.EMBER[4], 0.5f * flicker, 0.9f * flicker);
        }
        if ((p.status() & Status.BURNING) != 0) {
            out.add(b.centerX(), b.centerY(), 34, Palette.EMBER[4], 0.4f, 0.8f);
        }
        for (GateView g : run.gates()) {
            if (g.id().equals(RELAY)) {
                continue;
            }
            if (g.powered() && !g.dead()) {
                float swell = 1 + 0.12f * (float) Math.sin(t * 2 * Math.PI * 0.3 / 60);
                out.add(g.x(), g.y() - 36, 110, Palette.FUNGUS[4], 0.42f * swell, 1.15f * swell);
            } else if (g.crank01() > 0 && !g.dead()) {
                out.add(g.x(), g.y() - 36, 60, Palette.EMBER[5], 0.2f + 0.3f * g.crank01(), 0.4f + 0.5f * g.crank01());
            }
        }
        for (Prop prop : run.props()) {
            propLight(run, prop, t, out);
        }
        for (StructureView s : run.structures()) {
            boolean broken = "broken".equals(s.state());
            switch (s.type()) {
                case "str.smelter" -> {
                    if (!broken && !"idle".equals(s.state())) {
                        out.add(s.x() + 8, s.y() + 8, 60, Palette.EMBER[4], 0.5f, 1);
                    }
                }
                case "str.relay_gate" -> out.add(s.x() + 12, s.y() + 11, 70, Palette.FUNGUS[4], 0.4f, 0.9f);
                case "str.turret", "str.rampart_turret" -> out.add(s.x() + 6, s.y() + 3, 16, Palette.EMBER[5], 0.2f, 0.3f);
                default -> { }
            }
        }
        for (EnemyView e : run.enemies()) {
            enemyLight(e, out);
        }
        Projectiles shots = run.projectiles();
        for (int i = 0; i < Math.min(shots.count(), 60); i++) {
            if (!stuck(shots, i)) {
                out.add(shots.x(i), shots.y(i), 15, shotColor(shots.spec(i).sprite()), 0.35f, 0.5f);
            }
        }
        for (Nugget n : run.nuggets()) {
            if (n.resourceId().equals("res.ember") || n.resourceId().equals("res.heartstone")) {
                out.add(n.x(), n.y(), 22, Palette.EMBER[4], 0.3f, 0.6f);
            }
        }
        Debris debris = run.debris();
        MaterialTiles tiles = MaterialTiles.get();
        for (int i = 0; i < debris.count(); i += 4) {
            int c = debris.cell(i);
            if (c != 0 && (Cell.burning(c) || tiles.glow[Cell.mat(c)] > 0.5f)) {
                out.add(debris.x(i), debris.y(i), 14, Cell.burning(c) ? Palette.EMBER[4] : tiles.shine[Cell.mat(c)], 0.12f, 0.6f);
            }
        }
    }

    private void enemyLight(EnemyView e, Lights out) {
        float x = e.body().centerX();
        float y = e.body().centerY();
        switch (e.type()) {
            case "enm.cindertick" -> {
                boolean fuse = "fuse".equals(e.anim());
                boolean bright = e.animTick() / 4 % 2 == 0 || settings.reduceFlashes;
                if (!"dud".equals(e.anim())) {
                    out.add(x, y, fuse ? 34 : 20, Palette.EMBER[4], fuse && bright ? 0.7f : 0.3f, fuse ? 0.8f : 0.45f);
                }
            }
            // What it has eaten shows through its belly.
            case "enm.glutton" -> out.add(x, y, 22, Palette.BRASS[5], 0.3f, 0.6f);
            case "enm.magmaw" -> {
                if (e.variant() == 0) {
                    out.add(x, y, 28, Palette.EMBER[4], 0.35f, 0.7f);
                }
            }
            case "boss.mother_furnace" -> {
                if (e.variant() != 1 && !"die".equals(e.anim())) {
                    float side = e.facingLeft() ? -1 : 1;
                    out.add(x + side * 30, y + 6, 90, Palette.EMBER[4], 0.55f, 1.2f);
                    out.add(x, y - 10, 80, Palette.EMBER[4], e.variant() == 2 ? 0.6f : 0.25f, 0.9f);
                }
            }
            default -> { }
        }
        if ((e.status() & Status.BURNING) != 0) {
            out.add(x, y, 30, Palette.EMBER[4], 0.35f, 0.7f);
        }
    }

    private void propLight(RunView run, Prop p, long t, Lights out) {
        float flicker = 1 + 0.08f * (TileNoise.at((int) (t / 5), p.id(), 2) - 0.5f);
        int level = p.type().startsWith("bld.") ? run.profile().level(p.type()) : 0;
        switch (p.type()) {
            case "bld.hearth" -> {
                out.add(p.x(), p.y() - 6, 90, Palette.EMBER[4], 0.55f * flicker, 1.2f);
                out.add(p.x() - 20, p.y() - 16, 40, Palette.EMBER[5], 0.3f * flicker, 0.8f);
                out.add(p.x() + 20, p.y() - 16, 40, Palette.EMBER[5], 0.3f * flicker, 0.8f);
                if (level >= 5) {
                    out.add(p.x(), p.y() - 56, 70, Palette.EMBER[5], 0.5f, 1);
                }
            }
            case "bld.vault", "bld.workshop", "bld.drafting" -> {
                if (level > 0) {
                    out.add(p.x(), p.y() - 16, 50, Palette.EMBER[5], 0.32f * flicker, 0.8f);
                }
            }
            case "bld.forge" -> out.add(p.x() + 2, p.y() - 14, 60, Palette.EMBER[4], 0.45f * flicker, 1);
            case "bld.medbay" -> {
                if (level > 0) {
                    out.add(p.x(), p.y() - 22, 50, Palette.FUNGUS[4], 0.35f, 0.8f);
                }
            }
            case "bld.ascender" -> {
                out.add(p.x() - 25, p.y() - 98, 58, Palette.EMBER[5], 0.4f * flicker, 1);
                out.add(p.x() + 25, p.y() - 98, 58, Palette.EMBER[5], 0.4f * flicker, 1);
            }
            case "prop.glowcap" -> {
                if (!gone(p)) {
                    out.add(p.x(), p.y() - 7, 24, Palette.FUNGUS[4], 0.3f, 0.6f);
                }
            }
            case "poi.shrine" -> {
                if (!gone(p)) {
                    out.add(p.x(), p.y() - 24, 60, Palette.EMBER[5], 0.45f, 1);
                }
            }
            case "poi.cache" -> {
                if (!gone(p)) {
                    out.add(p.x(), p.y() - 6, 20, Palette.BRASS[4], 0.2f, 0.4f);
                }
            }
            case "prop.boiler" -> {
                if ("work".equals(p.state()) || "open".equals(p.state())) {
                    out.add(p.x(), p.y() - 9, 60, Palette.EMBER[4], 0.5f * flicker, 1.1f);
                }
            }
            case "prop.vault_pad" -> out.add(p.x(), p.y() - 3, 26, Palette.EMBER[5], 0.3f, 0.5f);
            default -> { }
        }
    }

    private static boolean gone(Prop p) {
        return p.state() != null && (p.state().equals("open") || p.state().equals("broken") || p.state().equals("empty"));
    }

    // ---- pictures

    void draw(RunView run, SpriteBatch into, int viewLeft, int viewTop) {
        batch = into;
        left = viewLeft;
        top = viewTop;
        for (Prop p : run.props()) {
            prop(run, p);
        }
        for (GateView g : run.gates()) {
            gate(run, g);
        }
        for (StructureView s : run.structures()) {
            structure(run, s);
        }
        lift(LIFT);
        for (Nugget n : run.nuggets()) {
            nugget(run, n);
        }
        for (EnemyView e : run.enemies()) {
            if (!covers(e, run.player().body())) {
                enemy(e);
            }
        }
        lift(0);
        player(run);
        // What sits on the player must be seen to be shaken off.
        lift(LIFT);
        for (EnemyView e : run.enemies()) {
            if (covers(e, run.player().body())) {
                enemy(e);
            }
        }
        lift(0);
        shots(run);
        debris(run.debris());
        effects.particles.draw(this::fill);
        flourishes(run);
    }

    private static boolean covers(EnemyView e, Body b) {
        Body o = e.body();
        // Large ones would hide the player instead.
        return o.w * o.h <= 2 * b.w * b.h && o.x < b.x + b.w && o.x + o.w > b.x && o.y < b.y + b.h && o.y + o.h > b.y;
    }

    /** Least glow of the pictures drawn from now on. */
    private void lift(float glow) {
        batch.flush();
        batch.getShader().setUniformf("u_lift", glow);
    }

    /** A plain rectangle in world px. */
    private void fill(int x, int y, int w, int h, int rgb, float glow) {
        int sx = x - left;
        int sy = y - top;
        if (sx > -w && sy > -h && sx < WorldPainter.W && sy < WorldPainter.H) {
            color(rgb, Math.clamp(glow, 0, 0.99f) * 0.49f);
            batch.draw(sprites.dot(), sx, sy, w, h);
        }
    }

    private void color(int rgb, float alpha) {
        batch.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
    }

    /** At world px, upright, only the given rows; {@code rgb} multiplies. */
    private void picture(TextureRegion r, int x, int y, int rgb, float alpha, int fromRow) {
        int w = r.getRegionWidth();
        int h = r.getRegionHeight();
        if (x + w <= left || y + h <= top || x >= left + WorldPainter.W || y >= top + WorldPainter.H) {
            return;
        }
        color(rgb, alpha);
        float v = r.getV() + (r.getV2() - r.getV()) * fromRow / h;
        batch.draw(r.getTexture(), x - left, y - top + fromRow, w, h - fromRow, r.getU(), v, r.getU2(), r.getV2());
    }

    private void picture(TextureRegion r, int x, int y) {
        picture(r, x, y, 0xffffff, PICTURE, 0);
    }

    /** Stands on the ground, centred. */
    private void standing(TextureRegion r, int x, int groundY) {
        picture(r, x - r.getRegionWidth() / 2, groundY - r.getRegionHeight());
    }

    /** Turned about a pivot inside the picture that lies on a world position. */
    private void turned(TextureRegion r, float x, float y, float pivotX, float pivotY, float radians, boolean upsideDown,
            int rgb, float alpha) {
        color(rgb, alpha);
        batch.draw(r.getTexture(), Math.round(x - left - pivotX), Math.round(y - top - pivotY), pivotX, pivotY,
                r.getRegionWidth(), r.getRegionHeight(), 1, upsideDown ? -1 : 1, (float) Math.toDegrees(radians), r.getRegionX(),
                r.getRegionY(), r.getRegionWidth(), r.getRegionHeight(), false, true);
    }

    private void prop(RunView run, Prop p) {
        String type = p.type();
        if (type.equals("prop.gate") || type.equals("prop.crucible")) {
            if (type.equals("prop.crucible")) {
                fillGauge(p);
            }
            return;
        }
        if (type.equals("bld.ascender")) {
            standing(sprites.frame("prop.ascender", null, 0, false), p.x(), p.y());
            return;
        }
        if (type.equals("prop.ascender")) {
            // The lift creeps up while it charges and leaves with the player.
            int rise = run.phase() == RunPhase.EXTRACTED ? 80 : Math.round(p.value01() * 14);
            standing(sprites.frame("prop.ascender.lift", null, 0, false), p.x(), p.y() - 4 - rise);
            return;
        }
        if (type.equals("prop.boiler")) {
            fillGauge(p);
        }
        if (type.startsWith("bld.")) {
            standing(sprites.frame(type + "@" + Math.clamp(run.profile().level(type), 0, 5), null, run.tick(), false), p.x(), p.y());
            return;
        }
        standing(sprites.frame(type, p.state(), run.tick(), false), p.x(), p.y());
    }

    /** Five lamps on the ground in front, lit as it fills. */
    private void fillGauge(Prop p) {
        for (int k = 0; k < 5; k++) {
            boolean on = p.value01() >= (k + 1) / 5f - 0.001f;
            int x = p.x() - 14 + k * 6;
            fill(x, p.y() - 1, 4, 3, Palette.INK[0], 0);
            fill(x + 1, p.y(), 2, 1, on ? Palette.EMBER[5] : Palette.EMBER[1], on ? 0.99f : 0);
        }
    }

    private void gate(RunView run, GateView g) {
        if (g.id().equals(RELAY)) {
            return;
        }
        TextureRegion ring = sprites.frame("prop.gate@" + (g.dead() ? 0 : g.powered() ? 5 : Math.clamp((int) (g.crank01() * 5), 0, 4)),
                null, 0, false);
        // The plinth's top is flush with the ground.
        standing(ring, g.x(), g.y() + 6);
        if (g.powered() && !g.dead()) {
            standing(sprites.frame("prop.gate.swirl", null, run.tick(), false), g.x(), g.y() + 6);
        }
    }

    private void structure(RunView run, StructureView s) {
        String id = s.type();
        int w = 0;
        int h = 0;
        TextureRegion r;
        switch (id) {
            case "str.bulwark" -> {
                int worn = s.health01() > 0.66f ? 0 : s.health01() > 0.33f ? 1 : 2;
                r = sprites.frame(id + "@" + (worn + (s.rotation() % 2 != 0 ? 3 : 0)), null, 0, false);
            }
            case "str.rampart_wall" -> r = sprites.frame(id + "@" + Math.clamp(run.profile().level("bld.ramparts"), 1, 5), null, 0, false);
            case "str.rampart_turret" -> r = sprites.frame("str.turret", s.state(), run.tick(), false);
            default -> r = sprites.frame(id, s.state(), run.tick(), false);
        }
        if (id.equals("str.rampart_wall")) {
            w = StructureTypes.RAMPART_WALL.w();
            h = StructureTypes.RAMPART_WALL.h();
        } else if (id.equals("str.rampart_turret") || !StructureTypes.ALL.has(id)) {
            w = StructureTypes.RAMPART_TURRET.w();
            h = StructureTypes.RAMPART_TURRET.h();
        } else {
            boolean lying = s.rotation() % 2 != 0;
            w = lying ? StructureTypes.ALL.get(id).h() : StructureTypes.ALL.get(id).w();
            h = lying ? StructureTypes.ALL.get(id).w() : StructureTypes.ALL.get(id).h();
        }
        boolean flush = id.equals("str.platform");
        int x = s.x() + (w - r.getRegionWidth()) / 2;
        int y = flush ? s.y() : s.y() + h - r.getRegionHeight();
        int age = effects.builtFor(s.id());
        int hidden = age < BUILD_IN ? r.getRegionHeight() * (BUILD_IN - age) / BUILD_IN : 0;
        picture(r, x, y, 0xffffff, PICTURE, hidden);
        if (id.endsWith("turret") && hidden == 0) {
            TextureRegion head = sprites.frame("str.turret.head", null, 0, false);
            float step = (float) (Math.PI / 8);
            float aim = Math.round(s.aim() / step) * step;
            boolean back = Math.abs(aim) > Math.PI / 2 + 0.01;
            boolean kick = effects.muzzles.stream().anyMatch(m -> Math.hypot(m.x() - s.x() - 6, m.y() - s.y() - 4) < 14);
            float pull = kick ? 2 : 0;
            turned(head, s.x() + w / 2f - (float) Math.cos(aim) * pull, s.y() + 4 - (float) Math.sin(aim) * pull, 6, 3, aim, back,
                    0xffffff, PICTURE);
        }
    }

    private void nugget(RunView run, Nugget n) {
        int x = Math.round(n.x());
        int y = Math.round(n.y());
        if (n.resourceId().equals("res.glimmer")) {
            boolean bright = (run.tick() + x) / 6 % 4 == 0;
            fill(x - 1, y - 1, 2, 2, Palette.EMBER[bright ? 7 : 5], 0.9f);
            fill(x, y, 1, 1, Palette.EMBER[4], 0.9f);
            return;
        }
        String kind = "pick." + n.resourceId().substring(n.resourceId().indexOf('.') + 1);
        TextureRegion r = sprites.frame(kind, null, 0, false);
        picture(r, x - r.getRegionWidth() / 2, y - r.getRegionHeight() / 2);
        long blink = (run.tick() + x * 13L) % 170;
        if (blink < 8) {
            twinkle(x + 1, y - 1, (int) blink, Palette.BRASS);
        }
    }

    /** A small star of light that opens and closes within 9 ticks. */
    private void twinkle(int x, int y, int age, int[] ramp) {
        int bright = ramp[ramp.length - 1];
        int arm = age < 3 || age > 6 ? 1 : 2;
        fill(x, y, 1, 1, bright, 0.9f);
        for (int k = 1; k <= arm; k++) {
            int rgb = ramp[ramp.length - 1 - k];
            fill(x + k, y, 1, 1, rgb, 0.7f);
            fill(x - k, y, 1, 1, rgb, 0.7f);
            fill(x, y + k, 1, 1, rgb, 0.7f);
            fill(x, y - k, 1, 1, rgb, 0.7f);
        }
    }

    // ---- bodies

    private void enemy(EnemyView e) {
        String id = e.variant() == 0 && !e.type().equals("enm.lodeback") ? e.type() : e.type() + "@" + e.variant();
        TextureRegion r = sprites.frame(id, e.anim(), e.animTick(), e.facingLeft());
        Body b = e.body();
        int tint = tint(e.status());
        boolean struck = effects.justStruck(e.id(), 2);
        if (settings.outlineEnemies) {
            for (int k = 0; k < 4; k++) {
                body(r, b, e.upX(), e.upY(), k == 0 ? 1 : k == 1 ? -1 : 0, k == 2 ? 1 : k == 3 ? -1 : 0, Palette.HOSTILE, 0.35f);
            }
        } else {
            // A dark rim for light rock, and light on the upper edge for dark rock: one of them always stands out.
            for (int k = 0; k < 3; k++) {
                body(r, b, e.upX(), e.upY(), k == 0 ? 1 : k == 1 ? -1 : 0, k == 2 ? 1 : 0, Palette.INK[0], 0.2f);
            }
            body(r, b, e.upX(), e.upY(), 0, -1, RIM, RIM_GLOW);
        }
        if (struck) {
            body(r, b, e.upX(), e.upY(), 0, 0, Palette.BONE[5], 0.3f);
        } else {
            body(r, b, e.upX(), e.upY(), 0, 0, tint, PICTURE);
        }
        afflictions(e.status(), b, e.id());
    }

    private static int tint(int status) {
        if ((status & Status.FROZEN) != 0) {
            return 0x8cc8f0;
        }
        if ((status & Status.CHILLED) != 0) {
            return 0xb4d8f8;
        }
        if ((status & Status.CORRODED) != 0) {
            return 0xd0ec90;
        }
        return (status & Status.OILED) != 0 ? 0x8a7c78 : 0xffffff;
    }

    /** Feet on the surface it clings to. The outline row sinks into the surface. */
    private void body(TextureRegion r, Body b, int upX, int upY, int dx, int dy, int rgb, float alpha) {
        int w = r.getRegionWidth();
        int h = r.getRegionHeight();
        if (upX == 0 && upY <= 0) {
            picture(r, Math.round(b.centerX() - w / 2f) + dx, Math.round(b.footY()) + 1 - h + dy, rgb, alpha, 0);
            return;
        }
        float angle = (float) Math.atan2(upX, -upY);
        boolean wall = upX != 0;
        // Where the feet touch, then the middle of the picture above it. Edges must fall on whole px.
        float footX = b.centerX() - upX * b.w / 2f;
        float footY = b.centerY() - upY * b.h / 2f;
        float cx = footX + upX * (h / 2f - 1);
        float cy = footY + upY * (h / 2f - 1);
        float halfX = (wall ? h : w) / 2f;
        float halfY = (wall ? w : h) / 2f;
        cx = Math.round(cx - halfX) + halfX + dx - left;
        cy = Math.round(cy - halfY) + halfY + dy - top;
        if (cx < -h || cy < -h || cx > WorldPainter.W + h || cy > WorldPainter.H + h) {
            return;
        }
        color(rgb, alpha);
        batch.draw(r.getTexture(), cx - w / 2f, cy - h / 2f, w / 2f, h / 2f, w, h, 1, 1, (float) Math.toDegrees(angle),
                r.getRegionX(), r.getRegionY(), w, h, false, true);
    }

    /** Small moving signs of status effects, the same for everyone. */
    private void afflictions(int status, Body b, int seed) {
        long t = effects.now();
        if ((status & Status.BURNING) != 0) {
            for (int k = 0; k < 2 + b.w / 3; k++) {
                long phase = t / 3 + k * 5L;
                int x = Math.round(b.x) + (int) (TileNoise.at((int) (phase / 4), k + seed, 3) * b.w);
                int y = Math.round(b.y + b.h * TileNoise.at((int) (phase / 4), k + seed, 4)) - (int) (phase % 4) * 2;
                fill(x, y, 1, 3, Palette.EMBER[3 + k % 3], 0.95f);
                fill(x, y + 2, 2, 2, Palette.EMBER[5], 0.95f);
            }
        }
        if ((status & (Status.WET | Status.OILED | Status.CORRODED)) != 0) {
            int[] ramp = (status & Status.CORRODED) != 0 ? Palette.ACID : (status & Status.OILED) != 0 ? Palette.CHITIN : Palette.WATER;
            for (int k = 0; k < 3; k++) {
                int phase = (int) ((t + k * 9 + seed * 5L) % 26);
                int x = Math.round(b.x) + (int) (TileNoise.at(k, seed, 6) * b.w);
                fill(x, Math.round(b.y + b.h * 0.5f + phase * 0.4f), 1, 2, ramp[4], ramp == Palette.ACID ? 0.5f : 0.1f);
            }
        }
        if ((status & Status.FROZEN) != 0) {
            for (int k = 0; k < 6; k++) {
                int x = Math.round(b.x) - 1 + (int) (TileNoise.at(k, seed, 7) * (b.w + 2));
                int y = Math.round(b.y) + (int) (TileNoise.at(k, seed, 8) * b.h);
                fill(x, y, 1, 2, Palette.ICE[k % 2 == 0 ? 6 : 5], 0.4f);
            }
        }
    }

    private void player(RunView run) {
        PlayerView p = run.player();
        Body b = p.body();
        boolean back = p.facingLeft();
        boolean dying = p.anim().equals("die");
        int x = Math.round(b.centerX());
        int foot = Math.round(b.footY() - lag);
        if (dying && p.animTick() > 30) {
            // What is left is the helmet, rolling away.
            int age = p.animTick() - 30;
            float roll = 26 * (1 - (float) Math.exp(-age / 24.0)) * (back ? -1 : 1);
            TextureRegion helmet = sprites.frame("item.helmet", null, 0, back);
            turned(helmet, x + roll, foot - 5, helmet.getRegionWidth() / 2f, helmet.getRegionHeight() / 2f, Aim.stepped(roll / 6), false,
                    0xffffff, PICTURE);
        }
        if (!dying && !p.anim().equals("teleport")) {
            drawScarf();
        }
        if (p.anim().equals("fly")) {
            jet(run.tick(), x + (back ? 5 : -5), foot - 3);
        }
        TextureRegion r = sprites.frame("prospector", p.anim(), p.animTick(), back);
        boolean hurt = p.anim().equals("hurt") && p.animTick() < 3;
        picture(r, x - r.getRegionWidth() / 2, foot + 1 - r.getRegionHeight(), hurt ? Palette.BONE[5] : tint(p.status()),
                hurt ? 0.2f : PICTURE, 0);
        if (p.barrier() > 0) {
            rockShield(run.tick(), b, p.barrier());
        }
        if (!dying && !p.anim().equals("teleport") && !p.anim().equals("crank")) {
            held(p, x, foot);
        }
        afflictions(p.status(), b, 0);
    }

    private void drawScarf() {
        for (int i = LINKS - 1; i > 0; i--) {
            int thick = i < 3 ? 3 : i < 5 ? 2 : 1;
            for (int s = 0; s < 3; s++) {
                float t = s / 3f;
                int x = Math.round(scarfX[i] + (scarfX[i - 1] - scarfX[i]) * t);
                int y = Math.round(scarfY[i] + (scarfY[i - 1] - scarfY[i]) * t);
                fill(x, y - 1, 1, thick + 2, Palette.EMBER[0], 0);
            }
        }
        for (int i = LINKS - 1; i > 0; i--) {
            int thick = i < 3 ? 3 : i < 5 ? 2 : 1;
            for (int s = 0; s < 3; s++) {
                float t = s / 3f;
                int x = Math.round(scarfX[i] + (scarfX[i - 1] - scarfX[i]) * t);
                int y = Math.round(scarfY[i] + (scarfY[i - 1] - scarfY[i]) * t);
                for (int k = 0; k < thick; k++) {
                    fill(x, y + k, 1, 1, Palette.EMBER[k == 0 ? 4 : k == 1 ? 3 : 2], 0.12f);
                }
            }
        }
    }

    private void jet(long tick, int x, int y) {
        for (int k = 0; k < 17; k++) {
            int half = k < 4 ? 1 : k < 10 ? 2 - (k & 1) : 1;
            for (int i = -half; i <= half; i++) {
                float luck = TileNoise.at(i + k * 7, (int) (tick / 2), 12);
                if (k > 7 && luck < (k - 7) / 11f) {
                    continue;
                }
                int level = Math.max(3, 7 - (k + 2) / 4 - Math.abs(i));
                fill(x + i, y + k, 1, 1, Palette.EMBER[level], 0.99f);
            }
        }
    }

    private void rockShield(long tick, Body b, float points) {
        int stones = Math.clamp(Math.round(points / 4), 1, 7);
        for (int k = 0; k < stones; k++) {
            double a = tick * 0.03 + k * 2 * Math.PI / stones;
            int x = (int) Math.round(b.centerX() + Math.cos(a) * 14);
            int y = (int) Math.round(b.centerY() + Math.sin(a) * 13);
            fill(x - 1, y - 1, 3, 3, Palette.SLATE[1], 0);
            fill(x - 1, y - 1, 2, 2, Palette.SLATE[5], 0.1f);
        }
    }

    private void held(PlayerView p, int x, int foot) {
        PlayerView.WeaponView weapon = p.weapons().get(p.weaponSlot());
        boolean drill = p.drilling() || weapon == null;
        String id = drill ? "tool.drill" : weapon.id();
        float angle = Aim.stepped(Aim.angle(p));
        boolean back = Math.cos(angle) < 0;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float push = recoil > 6 ? 3 : recoil * 0.4f;
        float handX = x + cos * (2 - push);
        float handY = foot - b2(p) + sin * (2 - push);
        if (!drill && weapon.reload01() > 0) {
            // The muzzle dips while the magazine is changed.
            angle += (back ? -1 : 1) * 0.35f * (float) Math.sin(weapon.reload01() * Math.PI);
        }
        if (p.drilling()) {
            handX += TileNoise.at((int) effects.now(), 1, 2) > 0.5f ? 1 : 0;
            handY += TileNoise.at((int) effects.now(), 2, 2) > 0.5f ? 1 : 0;
        }
        TextureRegion r = sprites.frame(id, p.drilling() ? "drill" : null, effects.now(), false);
        turned(r, handX, handY, 6, 4, angle, back, 0xffffff, PICTURE);
        // Hands.
        fill(Math.round(handX - cos), Math.round(handY - sin) + 1, 2, 2, Palette.LEATHER[4], 0);
        fill(Math.round(handX + cos * 5), Math.round(handY + sin * 5) + 1, 1, 1, Palette.LEATHER[5], 0);
    }

    private static float b2(PlayerView p) {
        return p.body().h / 2f - Aim.SHOULDER;
    }

    // ---- shots and sparks

    private static boolean stuck(Projectiles shots, int i) {
        return Math.abs(shots.vx(i)) + Math.abs(shots.vy(i)) < 1;
    }

    private static int shotColor(String id) {
        if (id.contains("acid") || id.contains("spit")) {
            return Palette.ACID[4];
        }
        return Effects.cold(id) || id.contains("ice") || id.contains("icicle") ? Palette.ICE[5] : Palette.EMBER[4];
    }

    private void shots(RunView run) {
        Projectiles shots = run.projectiles();
        for (int i = 0; i < shots.count(); i++) {
            String id = shots.spec(i).sprite();
            float x = shots.x(i);
            float y = shots.y(i);
            float vx = shots.vx(i);
            float vy = shots.vy(i);
            boolean still = stuck(shots, i);
            boolean fast = !still && (id.equals("shot.rivet") || id.equals("shot.turret") || id.equals("shot.pellet") || !sprites.has(id));
            if (fast) {
                // A tracer: cooling tail, white head.
                double speed = Math.hypot(vx, vy);
                int length = id.equals("shot.rivet") ? 15 : 9;
                for (int k = length; k >= 0; k--) {
                    int rgb = Palette.EMBER[k < 5 ? 7 : k < 7 ? 6 : 4];
                    fill((int) Math.floor(x - vx / speed * k), (int) Math.floor(y - vy / speed * k), 1, 1, rgb, 0.99f);
                }
                continue;
            }
            if (still && !id.contains("satchel")) {
                fill(Math.round(x) - 1, Math.round(y), 3, 1, Palette.STEEL[5], 0);
                fill(Math.round(x) - 1, Math.round(y) + 1, 3, 1, Palette.STEEL[2], 0);
                continue;
            }
            TextureRegion r = sprites.frame(id, null, run.tick(), false);
            float angle = still ? 0 : id.contains("mortar") || id.contains("shell") || id.contains("satchel") || id.contains("slag") || id.contains("acid")
                    ? Aim.stepped(run.tick() * 0.2f) : Aim.stepped((float) Math.atan2(vy, vx));
            turned(r, x, y, r.getRegionWidth() / 2f, r.getRegionHeight() / 2f, angle, false, 0xffffff, PICTURE);
        }
    }

    private void debris(Debris d) {
        MaterialTiles tiles = MaterialTiles.get();
        for (int i = 0; i < d.count(); i++) {
            int c = d.cell(i);
            int x = (int) Math.floor(d.x(i));
            int y = (int) Math.floor(d.y(i));
            if (c == 0) {
                fill(x, y, 1, 1, d.rgba(i) >>> 8, 0.9f);
            } else if (Cell.burning(c)) {
                fill(x, y, 1, 1, Palette.EMBER[4 + (i & 1)], 0.95f);
            } else {
                int m = Cell.mat(c);
                boolean ore = WorldPainter.ore(m) && m != Mat.COAL;
                int rgba = tiles.color[m << 6 | (ore ? MaterialTiles.ORE << 4 : 0) | Math.clamp(3 + (Cell.shade(c) >> 2), 0, 15)];
                fill(x, y, 1, 1, rgba >>> 8, (rgba & 255) / 255f);
            }
        }
    }

    private void flourishes(RunView run) {
        long now = effects.now();
        for (Effects.Glint g : effects.glints) {
            twinkle(g.x(), g.y(), (int) (now - g.born()), Palette.BRASS);
        }
        for (Effects.Disc d : effects.discs) {
            int age = (int) (now - d.born());
            float r = d.radius() * (age < 2 ? 0.75f : 0.75f + age * 0.08f);
            disc(d.x(), d.y(), r, age);
        }
        for (Effects.Ring r : effects.rings) {
            float t = (now - r.born() + 1f) / r.life();
            ring(r.x(), r.y(), r.radius() * (float) Math.sqrt(t), r.ramp(), t);
        }
        for (Effects.Muzzle m : effects.muzzles) {
            muzzle(m, (int) (now - m.born()));
        }
        for (Effects.Bolt b : effects.bolts) {
            if (b.id().contains("arc")) {
                lightning(b, (int) (now - b.born()));
            } else if (b.id().contains("siphon")) {
                sucked(b, run.player().utilityMat());
            } else {
                stream(b);
            }
        }
    }

    private void disc(float cx, float cy, float radius, int age) {
        int r = Math.round(radius);
        for (int y = -r; y <= r; y++) {
            int half = (int) Math.sqrt(Math.max(0, r * r - y * y));
            if (age < 2) {
                fill(Math.round(cx) - half, Math.round(cy) + y, half * 2 + 1, 1, Palette.EMBER[settings.reduceFlashes ? 5 : 7], 0.95f);
                continue;
            }
            // Then a torn ball of fire.
            for (int x = -half; x <= half; x++) {
                float d = (float) Math.sqrt(x * x + y * y) / radius;
                float v = TileNoise.at((x + 64) / 2, (y + 64) / 2, 60 + age) * 0.7f + d;
                if (v < 1.25f - age * 0.12f && d > (age - 2) * 0.22f) {
                    fill(Math.round(cx) + x, Math.round(cy) + y, 1, 1, Palette.at(Palette.EMBER, 7.4f - v * 3 - age * 0.4f), 0.95f);
                }
            }
        }
    }

    private void ring(float cx, float cy, float radius, int[] ramp, float t) {
        int rgb = Palette.at(ramp, ramp.length - 1 - t * 3);
        int steps = Math.max(8, Math.round(radius * 6.3f));
        for (int k = 0; k < steps; k++) {
            if (t > 0.6f && TileNoise.at(k, 1, 9) < (t - 0.6f) * 2.2f) {
                continue;
            }
            double a = k * 2 * Math.PI / steps;
            fill((int) Math.round(cx + Math.cos(a) * radius), (int) Math.round(cy + Math.sin(a) * radius), 1, 1, rgb, 0.8f * (1 - t * 0.6f));
        }
    }

    private void muzzle(Effects.Muzzle m, int age) {
        int size = m.size() + 1 - age;
        for (int k = 0; k < 9; k++) {
            double a = m.angle() + (k - 4) * 0.33;
            int length = Math.round((k == 4 ? 13 : 5 + k * 5 % 4) * (m.size() / 4f) * (1 - age * 0.3f));
            for (int s = 1; s < length; s++) {
                fill((int) Math.round(m.x() + Math.cos(a) * s), (int) Math.round(m.y() + Math.sin(a) * s), 1, 1, Palette.EMBER[k == 4 ? 7 : 5],
                        0.99f);
            }
        }
        for (int y = -size; y <= size; y++) {
            int half = (int) Math.sqrt(Math.max(0, size * size - y * y));
            fill(Math.round(m.x()) - half, Math.round(m.y()) + y, half * 2 + 1, 1, Palette.EMBER[age == 0 ? 7 : 6], 0.99f);
        }
    }

    private void lightning(Effects.Bolt b, int age) {
        double dx = b.x1() - b.x0();
        double dy = b.y1() - b.y0();
        double length = Math.max(1, Math.hypot(dx, dy));
        int steps = (int) length;
        int seed = (int) (b.born() * 31 + b.x1() * 7) + age / 2;
        for (int strand = 0; strand < 2; strand++) {
            for (int s = 0; s <= steps; s++) {
                double t = s / length;
                // Jagged but pinned at both ends.
                int joint = s / 7;
                double u = s % 7 / 7.0;
                double off = (TileNoise.at(joint, strand, seed) * (1 - u) + TileNoise.at(joint + 1, strand, seed) * u - 0.5) * 13
                        * Math.min(1, Math.min(t, 1 - t) * 5);
                int x = (int) Math.round(b.x0() + dx * t - dy / length * off);
                int y = (int) Math.round(b.y0() + dy * t + dx / length * off);
                if (strand == 0) {
                    fill(x, y, 1, 1, age < 2 ? Palette.ICE[6] : 0xbfe8ff, 0.99f);
                    if (age < 3) {
                        fill(x, y + 1, 1, 1, Palette.ICE[4], 0.9f);
                    }
                } else if (age < 3) {
                    fill(x, y, 1, 1, Palette.ICE[3], 0.9f);
                }
            }
        }
    }

    /** Drops of the pumped liquid on their way into the siphon. */
    private void sucked(Effects.Bolt b, int mat) {
        int m = mat == 0 ? Mat.WATER : mat;
        MaterialTiles tiles = MaterialTiles.get();
        for (int k = 0; k < 14; k++) {
            float t = ((effects.now() * 0.05f + k / 14f) % 1);
            float wave = (float) Math.sin(t * 9 + k) * 3 * (1 - t);
            int rgba = tiles.color[m << 6 | 3 + k % 3];
            fill(Math.round(b.x0() + (b.x1() - b.x0()) * t), Math.round(b.y0() + (b.y1() - b.y0()) * t + wave), k % 3 == 0 ? 2 : 1, 1, rgba >>> 8,
                    Math.max(0.15f, (rgba & 255) / 255f));
        }
    }

    private void stream(Effects.Bolt b) {
        boolean cold = Effects.cold(b.id());
        int[] ramp = cold ? Palette.ICE : Palette.EMBER;
        double dx = b.x1() - b.x0();
        double dy = b.y1() - b.y0();
        double length = Math.max(1, Math.hypot(dx, dy));
        long t = effects.now();
        boolean cone = b.id().contains("cone");
        for (int s = 0; s < length; s++) {
            double far = s / length;
            int half = (int) Math.round(cold ? 1 + far * 2 : (cone ? 4 : 1) + far * (cone ? 14 : 6));
            for (int i = -half; i <= half; i++) {
                float n = TileNoise.at((int) (s - t * 4) / 3, i + 40, 70);
                if (n < 0.25 + far * 0.45) {
                    continue;
                }
                int x = (int) Math.round(b.x0() + dx * far - dy / length * i);
                int y = (int) Math.round(b.y0() + dy * far + dx / length * i);
                fill(x, y, 1, 1, Palette.at(ramp, (float) (ramp.length - 1 - Math.abs(i) * 0.7 - far * 2.4)), cold ? 0.6f : 0.95f);
            }
        }
    }

    // ---- drawn at full brightness, after the light

    /** Where the panels begin with large text and how far down they reach, in px of the picture. */
    private static final int PANELS_X = 249;
    private static final int PANELS_H = 150;

    void numbers(SpriteBatch into, int viewLeft, int viewTop) {
        batch = into;
        left = viewLeft;
        top = viewTop;
        for (Effects.Number n : effects.numbers) {
            // The setting is about numbers; words tell what was achieved.
            if (n.word == null && !settings.damageNumbers) {
                continue;
            }
            String text = n.text();
            int x = Math.round(n.x - PixelFont.width(text) / 2f);
            int y = Math.round(n.y - n.rise()) - 7;
            if (n.word != null && settings.largeText && y - top < PANELS_H) {
                // The panels at the top right reach to the middle there.
                x = Math.min(x, left + PANELS_X - PixelFont.width(text));
            }
            boolean fading = n.fading();
            write(text, x + 1, y + 1, Palette.INK[0], fading ? 0.5f : 1);
            write(text, x, y, n.ramp[n.color()], fading ? 0.6f : 1);
        }
    }

    private void write(String text, int x, int y, int rgb, float alpha) {
        color(rgb, alpha);
        int cx = x - left;
        for (int i = 0; i < text.length(); i++) {
            String[] rows = PixelFont.glyph(text.charAt(i));
            for (int gy = 0; gy < rows.length && text.charAt(i) != ' '; gy++) {
                for (int gx = 0; gx < rows[gy].length(); gx++) {
                    if (rows[gy].charAt(gx) == '#') {
                        batch.draw(sprites.dot(), cx + gx, y - top + gy, 1, 1);
                    }
                }
            }
            cx += PixelFont.advance(text.charAt(i));
        }
    }
}
