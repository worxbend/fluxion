package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.app.Rewards;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.render.Particles.Kind;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns events into particles, flashes, numbers, shake and hit-stop, by the recipes of art-audio.md section 7. No GL. */
final class Effects {
    /** A number that rises over an enemy, loot picked up, or a word or two about something that was achieved. */
    static final class Number {
        final int enemyId;
        final String prefix;
        final int[] ramp;
        /** Shown instead of the amount, or null. */
        final String word;
        final int life;
        float amount;
        float x;
        float y;
        int age;

        Number(int enemyId, String prefix, int[] ramp, float amount, float x, float y) {
            this(enemyId, prefix, null, ramp, NUMBER_TICKS, amount, x, y);
        }

        private Number(int enemyId, String prefix, String word, int[] ramp, int life, float amount, float x, float y) {
            this.enemyId = enemyId;
            this.prefix = prefix;
            this.word = word;
            this.ramp = ramp;
            this.life = life;
            this.amount = amount;
            this.x = x;
            this.y = y;
        }

        String text() {
            return word != null ? word : prefix + Math.max(1, Math.round(amount));
        }

        /** Level of the ramp: the newest is the brightest, and a haul shines more the larger it is. */
        int color() {
            if (prefix.equals("+")) {
                return amount >= 40 ? ramp.length - 1 : amount >= 15 ? ramp.length - 2 : ramp.length - 3;
            }
            return age < 3 ? ramp.length - 1 : ramp.length - 2;
        }

        /** px it has risen. A haul stays above the head. */
        float rise() {
            return prefix.equals("+") ? 0 : 10 * (1 - (float) Math.pow(1 - Math.min(1, age / (float) NUMBER_TICKS), 2));
        }

        boolean fading() {
            return age > life - 6;
        }
    }

    /** A light that burns out. */
    private record Flash(float x, float y, float radius, int[] ramp, float strength, long born, int life, boolean blink) {}

    record Ring(float x, float y, float radius, int[] ramp, long born, int life) {}

    record Disc(float x, float y, float radius, long born) {}

    record Bolt(String id, float x0, float y0, float x1, float y1, long born, int life) {}

    /** A muzzle flash. */
    record Muzzle(float x, float y, float angle, int size, long born) {}

    record Glint(int x, int y, long born) {}

    private static final int NUMBER_TICKS = 30;
    private static final int MERGE_TICKS = 6;
    private static final int MOST_NUMBERS = 40;
    /** px of a haul and of a level above the head. */
    private static final int HAUL_Y = 26;
    private static final int LEVEL_Y = 40;
    private static final int MOST_COINS = 90;
    /** Ticks a coin flies from the bag to the Vault. */
    private static final int COIN_FLIGHT = 27;
    private static final int ORE_COINS = 4;
    /** Ticks a contract that was fulfilled is celebrated. */
    static final int WIN = 100;

    private static final Kind SPARK = new Kind(Palette.EMBER, 7, 3, 1, -6, 0.15f, 0.90f, true);
    private static final Kind CINDER = new Kind(Palette.EMBER, 5.4f, 2.6f, 0.9f, 1, 0.3f, 0.985f, true);
    private static final Kind RISING = new Kind(Palette.EMBER, 5, 2.6f, 0.95f, 1, -0.035f, 0.985f, true);
    private static final Kind SMOKE = new Kind(Palette.STEEL, 2.6f, 0.6f, 0, 2, -0.05f, 0.94f, true);
    private static final Kind CHIMNEY = new Kind(Palette.STEEL, 3.4f, 1.6f, 0, 2, -0.004f, 0.995f, false);
    private static final Kind DUST = new Kind(Palette.BONE, 2.2f, 0.4f, 0, 2, -0.01f, 0.92f, true);
    private static final Kind GORE = new Kind(Palette.FLESH, 4, 2, 0, 1, 0.8f, 0.99f, true);
    private static final Kind SHELL = new Kind(Palette.CHITIN, 5, 2, 0, 2, 0.8f, 0.99f, true);
    private static final Kind STEAM = new Kind(Palette.STEEL, 5.4f, 2.6f, 0.1f, 2, -0.09f, 0.95f, true);
    private static final Kind FROST = new Kind(Palette.ICE, 6, 3, 0.6f, 1, 0.12f, 0.93f, true);
    private static final Kind TEAL = new Kind(Palette.FUNGUS, 6, 3, 1, 1, -0.05f, 0.97f, false);
    private static final Kind COIN = new Kind(Palette.BRASS, 6, 4, 0.7f, 1, 0.6f, 0.98f, true);
    private static final Kind ARC = new Kind(Palette.ICE, 6, 3, 1, -4, 0, 0.88f, true);
    private static final Kind BITS = new Kind(Palette.STEEL, 5, 2, 0, 1, 1, 0.99f, true);
    private static final Kind BRASS_BITS = new Kind(Palette.BRASS, 5, 2, 0.1f, 1, 0.9f, 0.99f, true);
    private static final Kind DROP = new Kind(Palette.WATER, 5, 3, 0.15f, 1, 0.9f, 0.99f, true);
    private static final Kind SNOW = new Kind(Palette.BONE, 4.6f, 3.6f, 0.35f, 1, 0, 0.999f, false);
    private static final Kind MOTE = new Kind(Palette.BONE, 3, 2, 0.03f, 1, 0, 1, true);
    private static final Kind HAZE = new Kind(Palette.OCHRE, 3, 1, 0.03f, 1, 0, 1, true);
    private static final Kind FALLING_FROST = new Kind(Palette.ICE, 5.4f, 3.6f, 0.3f, 1, 0, 0.999f, true);
    private static final Kind ASH = new Kind(Palette.STEEL, 3.4f, 2.2f, 0.05f, 1, 0, 0.999f, true);
    private static final Kind BREATH = new Kind(Palette.ICE, 4.6f, 2, 0.05f, 2, -0.01f, 0.9f, false);

    final Particles particles = new Particles();
    final Impact impact;
    final List<Number> numbers = new ArrayList<>();
    final List<Ring> rings = new ArrayList<>();
    final List<Disc> discs = new ArrayList<>();
    final List<Bolt> bolts = new ArrayList<>();
    final List<Muzzle> muzzles = new ArrayList<>();
    final List<Glint> glints = new ArrayList<>();
    private final List<Flash> flashes = new ArrayList<>();
    /** Tick at which each enemy was last hit. */
    private final Map<Integer, Long> struck = new HashMap<>();
    private final Map<Integer, Long> built = new HashMap<>();
    private final Settings settings;
    private final Rng rng = Rng.of(1, "render.effects");
    private final Kind[] chips = new Kind[Mat.MAX];
    /** Coins still to fly from the bag to the Vault, the ticks they have for it, and when the last one lands. */
    private int streaming;
    private int streamTicks;
    private long bankedAt = -1;
    private Number haul;
    private final Rewards.Haul hauled = new Rewards.Haul();
    /** Coins that sprang from ore in this tick. */
    private int oreCoins;
    private long wonAt = -WIN;
    private int glintIn = 60;
    private long now;
    private int puffs;
    private RunView run;

    Effects(Settings settings) {
        this.settings = settings;
        impact = new Impact(settings);
        MaterialColors colors = new MaterialColors();
        for (int m = 1; m < Mat.MAX; m++) {
            if (colors.ramp(m) != null) {
                chips[m] = new Kind(colors.ramp(m), 4, 2, MaterialTiles.get().glow[m] * 0.6f, 1, 0.8f, 0.985f, true);
            }
        }
    }

    boolean justStruck(int enemyId, int within) {
        Long at = struck.get(enemyId);
        return at != null && now - at < within;
    }

    /** Ticks since a structure went up, large if long ago. */
    int builtFor(int structureId) {
        Long at = built.get(structureId);
        return at == null ? Integer.MAX_VALUE : (int) (now - at);
    }

    // ---- events

    void event(GameEvent event) {
        switch (event) {
            case GameEvent.Cue c -> cue(c);
            case GameEvent.Dug d -> dug(d);
            case GameEvent.Exploded e -> explosion(e.x(), e.y(), e.radius());
            case GameEvent.Reaction r -> reaction(r);
            case GameEvent.Beam b -> beam(b);
            case GameEvent.EnemyHurt h -> hurt(h);
            case GameEvent.EnemyKilled k -> killed(k);
            case GameEvent.PlayerHurt h -> playerHurt(h);
            case GameEvent.PlayerDied _ -> impact.shake(0.8f);
            case GameEvent.PickedUp p -> pickedUp(p);
            case GameEvent.Banked b -> {
                streaming = Math.min(MOST_COINS, streaming + b.units());
                int ticks = Rewards.bankTicks(b.units());
                streamTicks = Math.max(1, ticks - COIN_FLIGHT);
                bankedAt = now + Math.max(ticks, COIN_FLIGHT);
            }
            case GameEvent.LevelUp l -> levelUp(l.level());
            case GameEvent.Acquired a -> acquired(a.id());
            case GameEvent.GatePowered g -> gate(g.gateId(), true);
            case GameEvent.Teleported g -> gate(g.gateId(), false);
            case GameEvent.StructureBuilt s -> {
                built.put(s.id(), now);
                burst(DUST, s.x(), s.y(), 8, 30, 20);
            }
            case GameEvent.StructureLost s -> {
                built.remove(s.id());
                burst(BITS, s.x(), s.y(), 18, 110, 40);
                burst(BRASS_BITS, s.x(), s.y(), 6, 90, 40);
                burst(SMOKE, s.x(), s.y(), 8, 25, 40);
            }
            case GameEvent.PhaseChanged p -> {
                if (p.to() == RunPhase.SURGE || p.to() == RunPhase.SIEGE) {
                    impact.shake(0.5f);
                } else if (p.to() == RunPhase.EXTRACTED) {
                    won();
                }
            }
            case GameEvent.BeatChanged b -> {
                if (b.beat() == DirectorView.Beat.SURGE) {
                    impact.shake(0.5f);
                }
            }
            case GameEvent.GateFound g -> found(g.gateId());
            case GameEvent.Notice _ -> { }
        }
    }

    private void cue(GameEvent.Cue c) {
        String id = c.id();
        switch (id) {
            case "sfx.rivet_shot" -> shot(c, 0.04f, 3);
            case "sfx.turret_shot" -> shot(c, 0, 2);
            case "sfx.scatter_shot" -> shot(c, 0.16f, 5);
            case "sfx.mortar_shot" -> shot(c, 0.20f, 4);
            case "sfx.boss_step" -> impact.shake(0.18f);
            case "sfx.rimeback_slam" -> {
                impact.shake(0.25f);
                burst(FROST, c.x(), c.y(), 24, 120, 24);
                burst(DUST, c.x(), c.y(), 8, 60, 24);
            }
            case "sfx.boss_quench" -> {
                impact.shake(0.6f);
                impact.stop(6);
                burst(STEAM, c.x(), c.y(), 90, 150, 60);
            }
            case "sfx.land" -> {
                for (int i = 0; i < 4; i++) {
                    particles.add(DUST, c.x() + rng.range(-4, 4), c.y() - 1, rng.range(-26, 26), rng.range(-12, 0), 16);
                }
            }
            case "sfx.wake" -> impact.shake(0.5f);
            case "sfx.collapse" -> burst(DUST, c.x(), c.y(), 14, 50, 40);
            case "sfx.freeze" -> burst(FROST, c.x(), c.y(), 14, 50, 26);
            case "sfx.shatter" -> burst(FROST, c.x(), c.y(), 26, 130, 26);
            case "vfx.spark" -> sparks(c.x(), c.y(), away(c.x(), c.y()), 9);
            case "vfx.steam" -> burst(STEAM, c.x(), c.y(), 6, 30, 40);
            case "vfx.dust" -> burst(DUST, c.x(), c.y(), 8, 30, 30);
            case "vfx.heal" -> burst(TEAL, c.x(), c.y(), 12, 40, 40);
            case "vfx.revive" -> {
                burst(CINDER, c.x(), c.y(), 60, 170, 50);
                rings.add(new Ring(c.x(), c.y(), 50, Palette.EMBER, now, 18));
                flash(c.x(), c.y(), 140, Palette.EMBER, 0.9f, 24, false);
            }
            case "vfx.cold_burst" -> {
                burst(FROST, c.x(), c.y(), 30, 130, 28);
                rings.add(new Ring(c.x(), c.y(), 24, Palette.ICE, now, 10));
            }
            case "vfx.frost" -> burst(FROST, c.x(), c.y(), 16, 80, 26);
            case "vfx.chain" -> {
                rings.add(new Ring(c.x(), c.y(), 22, Palette.BRASS, now, 12));
                word("x" + Math.round(c.strength()), Palette.BRASS, 40, c.x(), c.y() - 24);
            }
            case "vfx.multi" -> multi(c);
            case "vfx.vein_done" -> {
                rings.add(new Ring(c.x(), c.y(), 26, Palette.BRASS, now, 10));
                rings.add(new Ring(c.x(), c.y(), 44, Palette.BRASS, now, 18));
                burst(COIN, c.x(), c.y(), 24, 120, 40);
                flash(c.x(), c.y(), 80, Palette.BRASS, 0.5f, 24, true);
                impact.shake(0.12f);
                word("Vein cleared", Palette.BRASS, 45, c.x(), c.y() - 12);
            }
            case "vfx.coin" -> burst(COIN, c.x(), c.y(), 8, 70, 30);
            case "vfx.gore" -> burst(GORE, c.x(), c.y(), 8, 80, 40);
            case "vfx.teal" -> burst(TEAL, c.x(), c.y(), 16, 50, 40);
            case "vfx.shift_done" -> {
                burst(COIN, c.x(), c.y(), 24 + 4 * Math.min(6, (int) c.strength()), 140, 40);
                rings.add(new Ring(c.x(), c.y(), 46, Palette.BRASS, now, 18));
            }
            default -> { }
        }
    }

    /** Several died at one blow: the picture catches its breath. */
    private void multi(GameEvent.Cue c) {
        int n = Math.round(c.strength());
        impact.stop(n >= 8 ? 4 : n >= 5 ? 3 : 2);
        impact.shake(Math.min(0.3f, 0.05f * n));
        rings.add(new Ring(c.x(), c.y(), Math.min(60, 20 + 4 * n), Palette.EMBER, now, 12));
    }

    /** A word or two that rises, above any other that is already there. */
    private void word(String text, int[] ramp, int life, float x, float y) {
        float at = y;
        for (int tries = 0; tries < 6; tries++) {
            float free = at;
            for (Number n : numbers) {
                // It will rise past a haul, so it starts above it. An older word has slowed down: this one gains on it.
                int room = n == haul ? 24 : 14;
                if ((n.word != null || n == haul) && Math.abs(n.x - x) < 60 && Math.abs(n.y - at) < room) {
                    free = Math.min(free, n.y - (n == haul ? 10 : 14));
                }
            }
            if (free == at) {
                break;
            }
            at = free;
        }
        numbers.add(new Number(0, "", text, ramp, life, 0, x, at));
    }

    /** The Ascender leaves: one warm light, steam below it, embers from above. */
    private void won() {
        wonAt = now;
        impact.shake(0.4f);
        ascender(run, (x, y) -> {
            rings.add(new Ring(x, y - 40, 90, Palette.BRASS, now, 24));
            flash(x, y - 40, 260, Palette.EMBER, 0.8f, WIN, true);
            burst(STEAM, x, y - 4, 60, 130, 70);
        });
    }

    private interface Spot {
        void at(float x, float y);
    }

    private static void ascender(RunView view, Spot then) {
        if (view != null) {
            view.props().stream().filter(p -> p.type().equals("bld.ascender")).findFirst().ifPresent(p -> then.at(p.x(), p.y()));
        }
    }

    private void celebrate(RunView view, int left, int top) {
        long since = now - wonAt;
        if (since >= WIN) {
            return;
        }
        for (int i = 0; i < (settings.reduceMotion ? 1 : 4); i++) {
            particles.add(CINDER, left + rng.range(0, WorldPainter.W), top - 2 + rng.range(0, 20), rng.range(-12, 12), rng.range(50, 130), rng.between(90, 170));
        }
        if (since < WIN * 2 / 3) {
            ascender(view, (x, y) -> {
                for (int i = 0; i < 3; i++) {
                    float side = rng.range(-1, 1);
                    particles.add(STEAM, x + side * 24, y - 3, side * 90, rng.range(-40, -6), rng.between(30, 70));
                }
            });
        }
    }

    /** Direction from a hit back to where the player stands. */
    private float away(float x, float y) {
        if (run == null) {
            return (float) -Math.PI / 2;
        }
        return (float) Math.atan2(run.player().body().centerY() - y, run.player().body().centerX() - x);
    }

    private void shot(GameEvent.Cue c, float trauma, int size) {
        impact.shake(trauma);
        float x = c.x();
        float y = c.y();
        float angle = 0;
        if (run != null) {
            PlayerView p = run.player();
            boolean own = Math.hypot(p.body().centerX() - x, p.body().centerY() - y) < 24;
            if (own) {
                angle = Aim.angle(p);
                x = p.body().centerX() + (float) Math.cos(angle) * 15;
                y = p.body().centerY() + Aim.SHOULDER + (float) Math.sin(angle) * 15;
                particles.add(BRASS_BITS, p.body().centerX(), p.body().centerY(), p.facingLeft() ? 40 : -40, -90, 40);
            }
        }
        muzzles.add(new Muzzle(x, y, angle, size, now));
        flash(x, y, 55, Palette.EMBER, 0.55f, 3, true);
    }

    private void flash(float x, float y, float radius, int[] ramp, float strength, int life, boolean blink) {
        if (flashes.size() < 48) {
            flashes.add(new Flash(x, y, radius, ramp, strength, now, life, blink));
        }
    }

    private void sparks(float x, float y, float back, int count) {
        for (int i = 0; i < count; i++) {
            float a = back + rng.range(-1.13f, 1.13f);
            float speed = rng.range(60, 210);
            particles.add(SPARK, x, y, (float) Math.cos(a) * speed, (float) Math.sin(a) * speed, rng.between(4, 9));
        }
    }

    private void burst(Kind k, float x, float y, int count, float speed, int life) {
        for (int i = 0; i < count; i++) {
            float a = rng.range(0, 6.283f);
            float v = speed * rng.range(0.2f, 1);
            particles.add(k, x + rng.range(-2, 2), y + rng.range(-2, 2), (float) Math.cos(a) * v, (float) Math.sin(a) * v,
                    Math.round(life * rng.range(0.5f, 1)));
        }
    }

    private void dug(GameEvent.Dug d) {
        boolean ore = WorldPainter.ore(d.mat());
        impact.rumble(ore ? 0.12f : 0.08f);
        Kind k = d.mat() > 0 && d.mat() < Mat.MAX ? chips[d.mat()] : null;
        if (k == null) {
            return;
        }
        float back = away(d.x(), d.y());
        for (int i = 0; i < Math.min(14, 1 + d.cells() / 3); i++) {
            float a = back + rng.range(-1, 1);
            float v = rng.range(30, 130);
            particles.add(k, d.x() + rng.range(-5, 5), d.y() + rng.range(-5, 5), (float) Math.cos(a) * v,
                    (float) Math.sin(a) * v - 30, rng.between(14, 34));
        }
        if (rng.below(20) < d.cells()) {
            particles.add(DUST, d.x() + rng.range(-6, 6), d.y() + rng.range(-6, 6), rng.range(-12, 12), rng.range(-14, 2), 26);
        }
        for (int i = 0; ore && oreCoins < ORE_COINS && i < 1 + d.cells() / 4; i++) {
            oreCoins++;
            particles.add(COIN, d.x(), d.y(), rng.range(-60, 60), rng.range(-100, -20), rng.between(16, 26));
        }
    }

    private void explosion(int x, int y, int radius) {
        impact.shake(Math.min(0.8f, radius / 40f));
        if (radius >= 18) {
            impact.stop(2);
        }
        discs.add(new Disc(x, y, radius * 0.8f, now));
        rings.add(new Ring(x, y, radius * 1.25f, Palette.EMBER, now, 9));
        flash(x, y, radius * 4, Palette.EMBER, 1, 14, true);
        int sparks = Math.min(70, 14 + radius * 2);
        for (int i = 0; i < sparks; i++) {
            float a = rng.range(0, 6.283f);
            float v = rng.range(40, 90 + radius * 7);
            particles.add(i % 3 == 0 ? SPARK : CINDER, x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v - 40, rng.between(14, 50));
        }
        for (int i = 0; i < Math.min(40, radius); i++) {
            float a = rng.range(0, 6.283f);
            float r = rng.range(0, radius * 0.8f);
            particles.add(SMOKE, x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, (float) Math.cos(a) * 26,
                    (float) Math.sin(a) * 26 - 12, rng.between(30, 80));
        }
    }

    private void reaction(GameEvent.Reaction r) {
        // A lake meeting lava reports hundreds of cells a tick; a few puffs show it.
        if (++puffs > 12) {
            return;
        }
        float x = r.x() + 0.5f;
        float y = r.y() + 0.5f;
        switch (r.type()) {
            case SIZZLE -> particles.add(STEAM, x, y, rng.range(-14, 14), rng.range(-50, -15), rng.between(24, 60));
            case QUENCHED -> particles.add(FROST, x, y, rng.range(-20, 20), rng.range(-50, -10), 24);
            case ORE_SET, ORE_MELTED -> particles.add(COIN, x, y, rng.range(-20, 20), rng.range(-50, -10), 20);
            case ORE_BURNT -> particles.add(CINDER, x, y, rng.range(-16, 16), rng.range(-50, -10), 30);
            case GAS_IGNITED, FUSE_BLOWN -> sparks(x, y, (float) -Math.PI / 2, 4);
        }
    }

    private void beam(GameEvent.Beam b) {
        boolean arc = b.id().contains("arc");
        bolts.removeIf(o -> !arc && o.id.equals(b.id()) && Math.hypot(o.x0 - b.x0(), o.y0 - b.y0()) < 24);
        if (bolts.size() < 60) {
            bolts.add(new Bolt(b.id(), b.x0(), b.y0(), b.x1(), b.y1(), now, arc ? 5 : b.id().contains("siphon") ? 8 : 3));
        }
        if (b.id().contains("siphon")) {
            return;
        }
        if (arc) {
            flash(b.x1(), b.y1(), 60, Palette.ICE, 0.5f, 3, true);
            burst(ARC, b.x1(), b.y1(), 6, 130, 7);
        } else if (cold(b.id())) {
            stream(FROST, b, 5, 40);
        } else {
            stream(CINDER, b, 5, 46);
        }
    }

    static boolean cold(String beamId) {
        return beamId.contains("cryo") || beamId.contains("frost") || beamId.contains("cold");
    }

    private void stream(Kind k, GameEvent.Beam b, int count, float spread) {
        for (int i = 0; i < count; i++) {
            float t = rng.unit();
            particles.add(k, b.x0() + (b.x1() - b.x0()) * t, b.y0() + (b.y1() - b.y0()) * t,
                    (b.x1() - b.x0()) * 0.8f + rng.range(-spread, spread), (b.y1() - b.y0()) * 0.8f + rng.range(-spread, spread),
                    rng.between(8, 20));
        }
    }

    private void hurt(GameEvent.EnemyHurt h) {
        struck.put(h.enemyId(), now);
        float back = away(h.x(), h.y());
        for (int i = 0; i < 3; i++) {
            float a = back + (float) Math.PI + rng.range(-0.8f, 0.8f);
            particles.add(GORE, h.x(), h.y(), (float) Math.cos(a) * rng.range(30, 120), (float) Math.sin(a) * rng.range(30, 120) - 40,
                    rng.between(16, 40));
        }
        if (h.amount() < 0.5f) {
            return;
        }
        for (Number n : numbers) {
            if (n.enemyId == h.enemyId() && n.age <= MERGE_TICKS) {
                n.amount += h.amount();
                n.x = h.x();
                return;
            }
        }
        if (numbers.size() < MOST_NUMBERS) {
            numbers.add(new Number(h.enemyId(), "", Palette.EMBER, h.amount(), h.x() + rng.range(-8, 8), h.y() - 8));
        }
    }

    private void killed(GameEvent.EnemyKilled k) {
        boolean boss = k.type().startsWith("boss.");
        boolean elite = boss || k.type().equals("enm.lodeback");
        if (boss) {
            impact.shake(1);
            impact.stopForBoss(20);
            burst(STEAM, k.x(), k.y(), 120, 160, 90);
            flash(k.x(), k.y(), 220, Palette.EMBER, 1, 40, false);
        } else {
            impact.shake(elite ? 0.30f : 0.03f);
            impact.stop(elite ? 4 : 0);
        }
        int size = Math.min(60, 8 + k.cost() * 3);
        burst(k.type().equals("enm.magmaw") || k.type().equals("enm.cindertick") ? CINDER : GORE, k.x(), k.y(), size, 130, 44);
        burst(SHELL, k.x(), k.y(), 3 + size / 5, 110, 50);
        burst(SMOKE, k.x(), k.y(), 3, 14, 26);
    }

    private void playerHurt(GameEvent.PlayerHurt h) {
        boolean hit = h.kind() == Damage.Kind.BULLET || h.kind() == Damage.Kind.BLAST || h.kind() == Damage.Kind.MELEE
                || h.kind() == Damage.Kind.CRUSH || h.kind() == Damage.Kind.ARC;
        impact.shake(hit ? 0.35f : 0.12f);
        impact.stop(hit ? 3 : 0);
        if (run != null) {
            float x = run.player().body().centerX();
            float y = run.player().body().centerY();
            switch (h.kind()) {
                case FIRE -> burst(CINDER, x, y, 8, 60, 24);
                case COLD -> burst(FROST, x, y, 8, 60, 24);
                case DROWNING -> burst(DROP, x, y - 6, 6, 30, 30);
                default -> burst(GORE, x, y, 12, 110, 30);
            }
        }
    }

    private void pickedUp(GameEvent.PickedUp p) {
        rings.add(new Ring(p.x(), p.y(), 5, p.resourceId().equals("res.glimmer") ? Palette.EMBER : Palette.BRASS, now, 7));
        if (p.resourceId().equals("res.glimmer")) {
            return;
        }
        int step = hauled.add(p.units());
        if (haul == null || !numbers.contains(haul)) {
            haul = new Number(0, "+", null, Palette.BRASS, Rewards.Haul.PAUSE, 0, p.x(), p.y() - 10);
            numbers.add(haul);
            follow();
        }
        haul.amount = hauled.units();
        haul.age = 0;
        if (step > 0 && run != null) {
            rings.add(new Ring(run.player().body().centerX(), run.player().body().centerY(), 12 + 4 * step, Palette.BRASS, now, 12));
        }
    }

    /** The haul goes where the player goes. */
    private void follow() {
        if (haul != null && run != null) {
            haul.x = run.player().body().centerX();
            haul.y = run.player().body().y - HAUL_Y;
            for (Number n : numbers) {
                float far = haul.y - (n.y - n.rise());
                if (n.word != null && Math.abs(n.x - haul.x) < 60 && Math.abs(far) < 9) {
                    // Slips below a word it would run into.
                    haul.y += 9 - far;
                }
            }
        }
    }

    private void levelUp(int level) {
        if (run != null) {
            float x = run.player().body().centerX();
            float y = run.player().body().centerY();
            rings.add(new Ring(x, y, 40, Palette.BRASS, now, 16));
            rings.add(new Ring(x, y, 28, Palette.EMBER, now, 12));
            rings.add(new Ring(x, y, 90, Palette.BRASS, now, 22));
            burst(COIN, x, y, 40, 150, 40);
            for (int i = 0; i < 48; i++) {
                double a = Math.PI / 4 * (i % 8) + 0.39;
                float v = 60 + i * 5;
                particles.add(CINDER, x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v, rng.between(16, 30));
            }
            flash(x, y, 90, Palette.EMBER, 0.6f, 16, true);
            impact.shake(0.2f);
            word("Level " + level, Palette.BRASS, 45, x, run.player().body().y - LEVEL_Y);
        }
    }

    private void acquired(String id) {
        if (run == null || !id.startsWith("bld.")) {
            return;
        }
        for (Prop p : run.props()) {
            if (p.type().equals(id)) {
                impact.shake(0.45f);
                for (int i = 0; i < 70; i++) {
                    float side = rng.range(-0.6f, 0.6f);
                    particles.add(DUST, p.x() + side * p.w(), p.y() - rng.range(0, 4), side * 120, rng.range(-34, 0), rng.between(20, 60));
                }
                burst(COIN, p.x(), p.y() - p.h() / 2f, 30, 140, 50);
                flash(p.x(), p.y() - p.h() / 2f, 90, Palette.EMBER, 0.7f, 20, false);
            }
        }
    }

    private void found(String id) {
        if (run != null) {
            run.gates().stream().filter(g -> g.id().equals(id)).findFirst()
                    .ifPresent(g -> rings.add(new Ring(g.x(), g.y() - 34, 44, Palette.BRASS, now, 20)));
        }
    }

    private void gate(String id, boolean powered) {
        if (run == null) {
            return;
        }
        run.gates().stream().filter(g -> g.id().equals(id)).findFirst().ifPresent(g -> {
            float y = g.y() - 34;
            rings.add(new Ring(g.x(), y, powered ? 60 : 34, Palette.FUNGUS, now, 18));
            flash(g.x(), y, 160, Palette.FUNGUS, 0.8f, 30, false);
            if (powered) {
                impact.shake(0.3f);
                burst(TEAL, g.x(), y, 70, 170, 60);
            } else {
                // Pixels spiral out of the gate where the traveller arrives.
                for (int i = 0; i < 120; i++) {
                    float a = i * 0.21f;
                    float r = 4 + i * 0.16f;
                    particles.add(TEAL, g.x() + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, (float) -Math.sin(a) * 70,
                            (float) Math.cos(a) * 70, rng.between(20, 50));
                }
            }
        });
    }

    // ---- every tick

    void tick(RunView view, int left, int top) {
        run = view;
        now++;
        puffs = 0;
        oreCoins = 0;
        hauled.tick();
        impact.calm();
        particles.tick(view.world());
        flashes.removeIf(f -> now - f.born >= f.life);
        rings.removeIf(r -> now - r.born >= r.life);
        discs.removeIf(d -> now - d.born >= 5);
        bolts.removeIf(b -> now - b.born >= b.life);
        muzzles.removeIf(m -> now - m.born >= 3);
        numbers.forEach(n -> n.age++);
        numbers.removeIf(n -> n.age >= n.life);
        follow();
        if (now % 256 == 0) {
            struck.values().removeIf(t -> now - t > 60);
        }
        player(view.player());
        bank(view);
        glint(view);
        smoke(view);
        weather(view, left, top);
        celebrate(view, left, top);
        lavaSurface(view, left, top);
    }

    private void player(PlayerView p) {
        float x = p.body().centerX();
        float foot = p.body().footY();
        if (p.anim().equals("fly")) {
            float side = p.facingLeft() ? 1 : -1;
            for (int i = 0; i < 2; i++) {
                float a = 1.57f + rng.range(-0.45f, 0.45f);
                float v = rng.range(60, 150);
                particles.add(CINDER, x + side * 5, foot - 4, (float) Math.cos(a) * v, (float) Math.sin(a) * v, rng.between(12, 34));
            }
        } else if (p.anim().equals("run") && p.animTick() % 15 == 5) {
            particles.add(DUST, x, foot - 1, rng.range(-10, 10), rng.range(-14, -4), 14);
        } else if (p.anim().equals("teleport")) {
            for (int i = 0; i < 4; i++) {
                float a = now * 0.3f + i * 1.57f;
                particles.add(TEAL, x + (float) Math.cos(a) * 14, p.body().centerY() + (float) Math.sin(a) * 16,
                        (float) -Math.cos(a) * 50, (float) -Math.sin(a) * 50, 16);
            }
        }
    }

    private void bank(RunView view) {
        if (now == bankedAt) {
            view.props().stream().filter(p -> p.type().equals("bld.vault")).findFirst()
                    .ifPresent(p -> rings.add(new Ring(p.x(), p.y() - 14, 34, Palette.BRASS, now, 16)));
        }
        if (streaming == 0) {
            return;
        }
        int coins = Math.ceilDiv(streaming, Math.max(1, streamTicks--));
        streaming -= coins;
        for (Prop p : view.props()) {
            if (p.type().equals("bld.vault")) {
                for (int i = 0; i < coins; i++) {
                    float x = view.player().body().centerX();
                    float y = view.player().body().centerY();
                    float time = 0.45f;
                    float vx = (p.x() - x) / time;
                    float vy = (p.y() - 14 - y) / time - 0.5f * COIN.fall() * Particles.GRAVITY * time;
                    particles.add(COIN, x, y, vx * 1.25f * rng.range(0.94f, 1.06f), vy * 1.2f * rng.range(0.96f, 1.04f), COIN_FLIGHT);
                }
            }
        }
    }

    /** The Hearth is always lit. */
    private void smoke(RunView view) {
        if (now % 9 != 0) {
            return;
        }
        for (Prop p : view.props()) {
            if (p.type().equals("bld.hearth")) {
                particles.add(CHIMNEY, p.x() + 14 + rng.range(-3, 3), p.y() - 68, rng.range(4, 12), rng.range(-14, -8), rng.between(90, 170));
            }
        }
    }

    /** One ore pixel nearby catches the light now and then, also in the dark. */
    private void glint(RunView view) {
        if (--glintIn > 0) {
            return;
        }
        float cx = view.player().body().centerX();
        float cy = view.player().body().centerY();
        for (int i = 0; i < 40; i++) {
            int x = (int) (cx + rng.range(-90, 90));
            int y = (int) (cy + rng.range(-80, 80));
            if (WorldPainter.ore(view.world().mat(x, y))) {
                glints.add(new Glint(x, y, now));
                glintIn = rng.between(120, 240) / 2;
                return;
            }
        }
        glintIn = 20;
    }

    private void weather(RunView view, int left, int top) {
        glints.removeIf(g -> now - g.born >= 9);
        int ground = view.layout().groundY();
        float x = left + rng.range(-20, WorldPainter.W + 20);
        float y = top + rng.range(0, WorldPainter.H);
        int tier = Math.max(BiomeLook.tierAt(ground, (int) y), y > ground ? 1 : 0);
        boolean free = view.world().get((int) x, (int) y) == 0;
        float drift = (float) Math.sin(now * 0.01) * 8;
        switch (tier) {
            case 0 -> {
                if (now % 5 == 0) {
                    particles.add(SNOW, x, top - 2, drift - 6, rng.range(14, 30), 700);
                }
            }
            case 1 -> {
                if (now % 9 == 0 && free) {
                    particles.add(MOTE, x, y, rng.range(-5, 5), rng.range(-4, 5), rng.between(120, 240));
                }
            }
            case 2 -> {
                if (now % 7 == 0 && free) {
                    particles.add(HAZE, x, y, rng.range(2, 9), rng.range(-3, 3), rng.between(120, 240));
                }
            }
            case 3 -> {
                if (now % 5 == 0 && free) {
                    particles.add(FALLING_FROST, x, y, drift * 0.5f, rng.range(8, 20), rng.between(120, 260));
                }
                if (now % 180 < 4) {
                    PlayerView p = view.player();
                    float side = p.facingLeft() ? -1 : 1;
                    particles.add(BREATH, p.body().centerX() + side * 6, p.body().y + 4, side * rng.range(8, 26), rng.range(-8, 0), 30);
                }
            }
            default -> {
                if (now % 3 == 0 && free) {
                    particles.add(RISING, x, y, rng.range(-8, 8), rng.range(-26, -8), rng.between(60, 160));
                }
                if (now % 11 == 0 && free) {
                    particles.add(ASH, x, y, rng.range(-6, 6), rng.range(6, 16), 200);
                }
            }
        }
        float gap = view.tideY() == Integer.MAX_VALUE ? 1e9f : view.tideY() - view.player().body().footY();
        if (gap < 500) {
            particles.add(ASH, left + rng.range(0, WorldPainter.W), top - 2, rng.range(-10, 10), rng.range(20, 50), 300);
            if (gap < 260) {
                particles.add(RISING, x, Math.min(view.tideY(), top + WorldPainter.H) - 2, rng.range(-12, 12), rng.range(-90, -30), 90);
            }
        }
    }

    /** Sparks leap from lava. Looks at two columns a tick. */
    private void lavaSurface(RunView view, int left, int top) {
        for (int i = 0; i < 2; i++) {
            int x = left + rng.below(WorldPainter.W);
            int before = view.world().mat(x, top);
            for (int y = top + 1; y < top + WorldPainter.H + 8; y++) {
                int m = view.world().mat(x, y);
                if (m == Mat.LAVA && before == Mat.AIR) {
                    particles.add(RISING, x + 0.5f, y - 1, rng.range(-12, 12), rng.range(-70, -14), rng.between(40, 170));
                    break;
                }
                before = m;
            }
        }
    }

    // ---- light

    void lights(Lights out) {
        for (Flash f : flashes) {
            float done = (now - f.born) / (float) f.life;
            float strength = f.strength * (1 - done) * (f.blink && settings.reduceFlashes ? 0.4f : 1);
            int top = f.ramp == Palette.EMBER ? 6 : 5;
            out.add(f.x, f.y, f.radius, Palette.at(f.ramp, top - done * 3), strength, strength * 1.1f);
        }
        for (Bolt b : bolts) {
            if (!b.id.contains("arc") && !b.id.contains("siphon")) {
                int rgb = cold(b.id) ? Palette.ICE[5] : Palette.EMBER[4];
                out.add((b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2, 40, rgb, 0.4f, 0.8f);
                out.add(b.x1, b.y1, 34, rgb, 0.35f, 0.7f);
            }
        }
    }

    long now() {
        return now;
    }

}
