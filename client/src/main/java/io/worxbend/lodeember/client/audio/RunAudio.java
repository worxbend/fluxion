package io.worxbend.lodeember.client.audio;

import io.worxbend.lodeember.client.app.Rewards;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Turns what happens in a run into sound: one-shots from events and cues, placed around the player, and once per tick
 * the loops, the bed of the place and the music.
 *
 * <p>Several systems may report the same thing, one as an event and one as a cue. That is fine: the same id twice within
 * two ticks sounds once.
 */
public final class RunAudio {
    private static final float EARSHOT = 420;
    private static final int HOLD = 10;
    private static final int COMBO_TICKS = 50;
    /** Half tones above the first pickup, along D dorian. */
    private static final int[] SCALE = {0, 2, 3, 5, 7, 8, 10, 12};
    /** Pure tones: these keep their pitch. */
    private static final Set<String> TUNED = Set.of("sfx.pickup", "sfx.glimmer", "sfx.gate_power", "sfx.gate_dead", "sfx.gate_travel",
            "sfx.gate_arrive", "sfx.level_up", "sfx.upgrade", "sfx.bank_done", "sfx.bank_tick", "sfx.surge_horn", "sfx.wake",
            "sfx.extracted", "sfx.recall_charge", "sfx.revive", "sfx.blastspar_fizz", "sfx.vein_found",
            "sfx.chain_tick", "sfx.chain_step", "sfx.vein_done", "sfx.haul_step");
    private static final Set<String> ARMORED = Set.of("enm.rimeback", "enm.lodeback", "boss.mother_furnace");
    /** Ticks without danger before the motif leaves. */
    private static final int QUIET_AFTER = 40 * 60;
    private static final int SETTLE = 150;
    /** The chain is heard from this kill on, one note higher every {@link #CHAIN_NOTE} kills. */
    private static final int CHAIN_FROM = 3;
    private static final int CHAIN_NOTE = 3;
    private static final int CHAIN_GAP = 4;
    /** Notes a cleared vein can climb above the first one. */
    private static final int VEIN_NOTES = 5;
    private static final int BANK_EVERY = 4;

    private final AudioOut out;
    private final Captions captions = new Captions();
    /** For small differences of pitch and loudness only, so the simulation never sees it. */
    private final Rng vary = new Rng(3);
    /** Loops asked for by events that do not come every tick, with the tick they run out. */
    private final Map<String, Long> held = new HashMap<>();
    private final Nearby nearby = new Nearby();
    private long tick;
    private long lastDug = -100;
    private String drillLoop = "sfx.drill_bite_loop";
    private long lastPickup = -1000;
    private int combo;
    private final Rewards.Haul haul = new Rewards.Haul();
    private long lastChain = -1000;
    /** Ticks a banking still counts, and how long it counts in all. */
    private int bankLeft;
    private int bankTicks;
    private long lastDanger = -QUIET_AFTER;
    private long lastHurt = -1;
    private boolean leaving;
    private boolean arriving;
    private String track;
    private String nextTrack;
    private long nextSince;
    private boolean wasSurge;
    private long tideTold = -10_000;

    public RunAudio(AudioOut out) {
        this.out = out;
    }

    public Captions captions() {
        return captions;
    }

    public void event(GameEvent event, RunView run) {
        Body me = run.player().body();
        switch (event) {
            case GameEvent.Cue c -> cue(c, run);
            case GameEvent.Dug d -> dug(d, run);
            case GameEvent.Exploded e -> {
                at("sfx.explosion_" + (e.radius() < 12 ? "s" : e.radius() < 22 ? "m" : "l"), e.x(), e.y(), 1, run);
                if (e.radius() >= 18) {
                    out.duck();
                }
            }
            case GameEvent.Reaction r -> reaction(r, run);
            case GameEvent.Beam b -> beam(b);
            case GameEvent.EnemyHurt h -> at(armored(h.enemyId(), run) ? "sfx.hit_armor" : "sfx.hit_flesh", h.x(), h.y(), 0.8f, run);
            case GameEvent.EnemyKilled k -> {
                at(deathOf(k.type()), k.x(), k.y(), 1, run);
                chain(run.chain());
            }
            case GameEvent.PlayerHurt h -> {
                lastDanger = tick;
                if (lastHurt == tick) {
                    return;
                }
                // Several causes may be told at once; one cry is enough.
                lastHurt = tick;
                out.play(h.kind() == Damage.Kind.DROWNING ? "sfx.drown_tick" : "sfx.hurt",
                        Math.clamp(0.5f + h.amount() / 30, 0.5f, 1), 0, natural());
            }
            case GameEvent.PlayerDied _ -> out.play("sfx.death", 1, 0, 1);
            case GameEvent.PickedUp p -> {
                boolean glimmer = p.resourceId().equals("res.glimmer");
                pickup(glimmer ? "sfx.glimmer" : "sfx.pickup");
                int step = glimmer ? 0 : haul.add(p.units());
                if (step > 0) {
                    out.play("sfx.haul_step", 1, 0, note(step - 1));
                }
            }
            case GameEvent.Banked b -> {
                if (b.units() > 0) {
                    bankTicks = Rewards.bankTicks(b.units());
                    bankLeft = bankTicks;
                }
            }
            case GameEvent.LevelUp _ -> out.play("sfx.level_up", 1, 0, 1);
            case GameEvent.Acquired a -> acquired(a);
            case GameEvent.GateFound _ -> out.play("sfx.gate_power", 0.35f, 0, 1.5f);
            case GameEvent.GatePowered _ -> out.play("sfx.gate_power", 1, 0, 1);
            case GameEvent.Teleported _ -> arriving = true;
            case GameEvent.StructureBuilt s -> at("sfx.build", s.x(), s.y(), 1, run);
            case GameEvent.StructureLost s -> at("sfx.dismantle", s.x(), s.y(), 1, run);
            case GameEvent.PhaseChanged p -> phase(p.to());
            case GameEvent.BeatChanged b -> beat(b.beat());
            case GameEvent.Notice n -> notice(n.id(), me, run);
            // Kinds of events added later are silent until someone gives them a sound.
            default -> { }
        }
    }

    private void cue(GameEvent.Cue c, RunView run) {
        String id = c.id();
        int strength = Math.round(c.strength());
        switch (id) {
            case "vfx.chain" -> out.play("sfx.chain_step", 1, 0, note(strength / 10));
            case "vfx.multi" -> at("sfx.multi", c.x(), c.y(), Math.min(1, 0.5f + 0.07f * strength), run);
            case "vfx.vein_done" -> out.play("sfx.vein_done", 1, 0, note(Math.min(VEIN_NOTES, strength - 1)));
            default -> { }
        }
        if (!id.startsWith("sfx.") || id.equals("sfx.card_pick")) {
            // The pick of a card is told by Acquired, which knows how rare it was.
            return;
        }
        if (id.endsWith("_loop")) {
            held.put(id, tick + 30);
            return;
        }
        switch (id) {
            case "sfx.pickup", "sfx.glimmer" -> pickup(id);
            case "sfx.gate_travel" -> leaving = true;
            case "sfx.step" -> at("sfx.step_" + surface(run.player().body().groundMat), c.x(), c.y(), c.strength(), run);
            case "sfx.explosion" -> at("sfx.explosion_l", c.x(), c.y(), c.strength(), run);
            case "sfx.gate_crank" -> play(id, c.x(), c.y(), 1, 0.7f + 0.6f * c.strength(), run);
            default -> at(id, c.x(), c.y(), c.strength(), run);
        }
        String means = switch (id) {
            case "sfx.borer_rumble" -> "Something digs";
            case "sfx.tick_fuse" -> "A fuse burns";
            case "sfx.glutton_chew" -> "Something chews";
            case "sfx.blastspar_fizz" -> "Blastspar fizzes";
            case "sfx.boss_inhale" -> "The Furnace breathes in";
            default -> null;
        };
        if (means != null) {
            Body b = run.player().body();
            float dx = c.x() - b.centerX();
            float dy = c.y() - b.centerY();
            if (dx * dx + dy * dy < EARSHOT * EARSHOT) {
                captions.say(means, dx, dy);
            }
        }
    }

    private void dug(GameEvent.Dug d, RunView run) {
        lastDug = tick;
        drillLoop = switch (d.mat()) {
            case Mat.LOAM, Mat.CLAY, Mat.SAND, Mat.GRAVEL, Mat.SNOW, Mat.ASH, Mat.MOSS, Mat.ROOT -> "sfx.drill_soft_loop";
            case Mat.ICE, Mat.RIMEGLASS -> "sfx.drill_ice_loop";
            case Mat.QUARTZ, Mat.OBSIDIAN, Mat.GOLD, Mat.EMBER, Mat.BASALT -> "sfx.drill_hard_loop";
            default -> "sfx.drill_bite_loop";
        };
        if (Resources.ofOre(d.mat()) != null && vary.chance(0.45f)) {
            at("sfx.ore_chip", d.x(), d.y(), 0.8f, run);
        }
    }

    private void reaction(GameEvent.Reaction r, RunView run) {
        switch (r.type()) {
            case SIZZLE, QUENCHED -> at("sfx.sizzle", r.x(), r.y(), 0.7f, run);
            case ORE_MELTED -> at("sfx.gold_pour", r.x(), r.y(), 0.5f, run);
            default -> { }
        }
    }

    private void beam(GameEvent.Beam b) {
        String loop = switch (b.id()) {
            case "vfx.flame" -> "sfx.flamer_loop";
            case "vfx.cryo" -> "sfx.cryo_loop";
            case "vfx.siphon" -> "sfx.siphon_loop";
            default -> null;
        };
        if (loop != null) {
            held.put(loop, tick + HOLD);
        }
    }

    private static boolean armored(int id, RunView run) {
        for (EnemyView e : run.enemies()) {
            if (e.id() == id) {
                return ARMORED.contains(e.type()) && e.variant() == 0;
            }
        }
        return false;
    }

    private static String deathOf(String type) {
        return switch (type) {
            case "enm.gasbag" -> "sfx.gasbag_pop";
            case "enm.lodeback" -> "sfx.lodeback_die";
            case "boss.mother_furnace" -> "sfx.boss_die";
            case "enm.glutton" -> "sfx.glutton_die";
            default -> "sfx.skitter_die";
        };
    }

    private void acquired(GameEvent.Acquired a) {
        if (!Upgrades.ALL.has(a.id())) {
            out.play("sfx.upgrade", 1, 0, 1);
            return;
        }
        UpgradeDef.Rarity rarity = Upgrades.ALL.get(a.id()).rarity();
        out.play(switch (rarity) {
            case COMMON -> "sfx.card_pick";
            case RARE -> "sfx.card_pick_rare";
            case EPIC -> "sfx.card_pick_epic";
        }, 1, 0, 1);
    }

    private void phase(RunPhase to) {
        switch (to) {
            case SURGE -> {
                out.play("sfx.wake", 1, 0, 1);
                out.duck();
                captions.say("The Deep wakes", 0, 1);
            }
            case SIEGE -> horn();
            case EXTRACTED -> out.play("sfx.extracted", 1, 0, 1);
            default -> { }
        }
    }

    private void beat(DirectorView.Beat beat) {
        if (beat == DirectorView.Beat.SURGE) {
            horn();
        } else if (wasSurge) {
            out.calm();
        }
        wasSurge = beat == DirectorView.Beat.SURGE;
    }

    private void horn() {
        out.play("sfx.surge_horn", 1, 0, 1);
        out.duck();
        captions.say("Horn: the swarm comes", 0, 0);
    }

    private void notice(String id, Body me, RunView run) {
        switch (id) {
            case "msg.bag_full" -> out.play("sfx.bag_full", 1, 0, 1);
            case "msg.vein_found" -> out.play("sfx.vein_found", 0.8f, 0, 1);
            case "msg.wake_warning" -> at("sfx.collapse", me.centerX(), me.footY() + 60, 0.8f, run);
            default -> {
                if (id.startsWith("msg.wave_")) {
                    // The rock stirs before the horn.
                    at("sfx.collapse", me.centerX(), me.footY() + 60, 0.6f, run);
                } else if (!id.startsWith("msg.siege_") && !id.startsWith("msg.com.") && !id.startsWith("msg.joy.")) {
                    // The siege has its horn, a commission its bells and good news its own cue. All else says no.
                    out.play("sfx.ui_deny", 1, 0, 1);
                }
            }
        }
    }

    private void chain(int kills) {
        if (kills >= CHAIN_FROM && tick - lastChain >= CHAIN_GAP) {
            lastChain = tick;
            out.play("sfx.chain_tick", 1, 0, note((kills - CHAIN_FROM) / CHAIN_NOTE));
        }
    }

    /** Pitch of the nth note of the scale; the last one if there are not so many. */
    private static float note(int n) {
        return (float) Math.pow(2, SCALE[Math.clamp(n, 0, SCALE.length - 1)] / 12.0);
    }

    /** One tick after the other while the loot is counted, then the chord. */
    private void bank() {
        if (bankLeft == 0) {
            return;
        }
        int done = bankTicks - bankLeft;
        if (done % BANK_EVERY == 0) {
            out.play("sfx.bank_tick", 1, 0, note(done * SCALE.length / bankTicks));
        }
        bankLeft--;
        if (bankLeft == 0) {
            out.play("sfx.bank_done", 1, 0, 1);
        }
    }

    /** For who does not wait until the loot is counted: the chord now, if it is still to come. */
    public void closeBank() {
        if (bankLeft > 0) {
            bankLeft = 0;
            out.play("sfx.bank_done", 1, 0, 1);
        }
    }

    private void pickup(String id) {
        if (tick - lastPickup < VoicePool.GAP) {
            return;
        }
        combo = tick - lastPickup < COMBO_TICKS ? Math.min(combo + 1, SCALE.length - 1) : 0;
        lastPickup = tick;
        out.play(id, 1, 0, note(combo));
    }

    static String surface(int mat) {
        return switch (mat) {
            case Mat.ICE, Mat.SNOW, Mat.RIMEGLASS -> "ice";
            case Mat.BUILT_METAL, Mat.PLATFORM, Mat.IRON -> "metal";
            case Mat.LOAM, Mat.CLAY, Mat.SAND, Mat.GRAVEL, Mat.ASH, Mat.MOSS, Mat.ROOT -> "soft";
            default -> "stone";
        };
    }

    private void at(String id, float x, float y, float gain, RunView run) {
        boolean tuned = TUNED.contains(id);
        play(id, x, y, tuned ? gain : gain * vary.range(0.84f, 1.19f), tuned ? 1 : natural(), run);
    }

    private float natural() {
        return vary.range(0.94f, 1.06f);
    }

    private void play(String id, float x, float y, float gain, float pitch, RunView run) {
        float heard = gain * reach(x, y, run);
        if (heard > 0.01f) {
            out.play(id, heard, pan(x, run), pitch);
        }
    }

    private static float pan(float x, RunView run) {
        return Math.clamp((x - run.player().body().centerX()) / 240, -1, 1);
    }

    /** Share of a sound that arrives at the player: distance, and rock in between. */
    private static float reach(float x, float y, RunView run) {
        Body b = run.player().body();
        float dx = x - b.centerX();
        float dy = y - b.centerY();
        float d2 = dx * dx + dy * dy;
        if (d2 >= EARSHOT * EARSHOT) {
            return 0;
        }
        return (rockBetween(run.world(), b.centerX(), b.centerY(), x, y) ? 0.5f : 1) / (1 + d2 / 14400);
    }

    static boolean rockBetween(CellWorld world, float x0, float y0, float x1, float y1) {
        int steps = (int) (Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) / 6);
        int hits = 0;
        // The last bit does not count: a sound made on rock is not behind it.
        for (int i = 1; i < steps - 1; i++) {
            float t = i / (float) steps;
            Kind k = Materials.KIND[world.mat((int) (x0 + (x1 - x0) * t), (int) (y0 + (y1 - y0) * t))];
            hits += k == Kind.SOLID ? 1 : 0;
        }
        return hits >= 3;
    }

    /** Loops, ambience and music, once per tick. */
    public void tick(RunView run) {
        tick++;
        captions.tick();
        haul.tick();
        bank();
        if (leaving || arriving) {
            out.play(arriving ? "sfx.gate_arrive" : "sfx.gate_travel", 1, 0, 1);
            leaving = false;
            arriving = false;
        }
        PlayerView p = run.player();
        Body b = p.body();
        if (!p.dead() && !run.phase().ended()) {
            hands(run, p);
        }
        held.values().removeIf(until -> until < tick);
        held.keySet().forEach(id -> out.loop(id, 1, 0, 1));
        out.muffle(b.submerged > 0.8f);
        surroundings(run, b);
        int tier = run.layout().tierAt((int) b.centerX(), (int) b.centerY());
        out.ambience(Biomes.BY_TIER.get(tier).id());
        music(run, tier);
    }

    private void hands(RunView run, PlayerView p) {
        if (p.anim().equals("fly")) {
            out.loop("sfx.jet_loop", 1, 0, 1.15f - 0.15f * p.fuel());
        }
        if (p.drilling()) {
            boolean biting = tick - lastDug < 8;
            out.loop(biting ? drillLoop : "sfx.drill_idle_loop", biting ? 1 : 0.8f, 0, 1);
        }
        if (p.health() < p.maxHealth() * 0.25f) {
            out.loop("sfx.low_health_loop", 1, 0, 1);
        }
        if (run.phase() == RunPhase.SIEGE && run.siegeLeft() > 0) {
            out.loop("sfx.ascender_loop", 0.7f, 0, 1.6f - 0.6f * Math.min(1, run.siegeLeft() / 75));
        }
    }

    private void surroundings(RunView run, Body b) {
        nearby.look(run.world(), b, tick);
        nearby.sound(out);
        for (GateView g : run.gates()) {
            float d = Math.abs(g.x() - b.centerX()) + Math.abs(g.y() - 30 - b.centerY());
            if (d < 200 && !g.dead()) {
                out.loop("sfx.gate_hum_loop", (g.powered() ? 0.9f : 0.45f) * (1 - d / 200), pan(g.x(), run), g.powered() ? 1 : 0.75f);
            }
        }
        if (run.tideY() != Integer.MAX_VALUE) {
            float gap = run.tideY() - b.footY();
            if (gap < 700) {
                out.loop("sfx.tide_loop", Math.clamp(1 - gap / 700, 0, 1), 0, 1);
                if (tick - tideTold > 400) {
                    tideTold = tick;
                    captions.say("Lava rises", 0, 1);
                }
            }
        }
    }

    private void music(RunView run, int tier) {
        boolean boss = run.enemies().stream().anyMatch(e -> e.type().startsWith("boss."));
        DirectorView.Beat beat = run.director().beat();
        Body b = run.player().body();
        int near = 0;
        for (EnemyView e : run.enemies()) {
            float dx = e.body().centerX() - b.centerX();
            float dy = e.body().centerY() - b.centerY();
            near += dx * dx + dy * dy < 300 * 300 ? 1 : 0;
        }
        if (near > 0 || beat == DirectorView.Beat.BUILD || beat == DirectorView.Beat.SURGE) {
            lastDanger = tick;
        }
        String wish;
        int layers;
        if (run.phase() == RunPhase.SIEGE && run.siegeLeft() == 0) {
            // The charge is up and nobody new comes: a breath before the bell or the way home.
            wish = "mus.base";
            layers = 1;
        } else if (run.phase() == RunPhase.SIEGE) {
            wish = "mus.siege";
            layers = 3;
        } else if (boss) {
            wish = "mus.boss";
            layers = 3;
        } else if (tier == 0) {
            wish = "mus.base";
            layers = run.phase() == RunPhase.SURGE ? 2 : 1;
        } else {
            wish = "mus." + Biomes.BY_TIER.get(tier).id().substring("biome.".length());
            layers = run.phase() == RunPhase.SURGE || beat == DirectorView.Beat.SURGE ? 3
                    : beat == DirectorView.Beat.BUILD || near >= 6 ? 2 : tick - lastDanger < QUIET_AFTER ? 1 : 0;
        }
        if (!wish.equals(nextTrack)) {
            nextTrack = wish;
            nextSince = tick;
        }
        // Fights change the music at once; walking over a border has to last a little.
        if (track == null || wish.equals("mus.siege") || wish.equals("mus.boss") || tick - nextSince >= SETTLE) {
            track = wish;
        }
        out.music(track, layers);
    }

    /** What flows and burns around the player, found by looking at a coarse grid of cells now and then. */
    private static final class Nearby {
        private static final String[] LOOPS = {"sfx.water_loop", "sfx.lava_loop", "sfx.fire_loop", "sfx.sand_loop"};
        private static final int EVERY = 12;
        private static final int STEP = 10;
        private final float[] loud = new float[LOOPS.length];
        private final float[] side = new float[LOOPS.length];
        private final float[] goal = new float[LOOPS.length];

        void look(CellWorld world, Body b, long tick) {
            if (tick % EVERY == 1) {
                scan(world, (int) b.centerX(), (int) b.centerY());
            }
            for (int i = 0; i < loud.length; i++) {
                loud[i] += (goal[i] - loud[i]) * 0.08f;
            }
        }

        private void scan(CellWorld world, int cx, int cy) {
            float[] sum = new float[LOOPS.length];
            float[] pull = new float[LOOPS.length];
            for (int dy = -140; dy <= 140; dy += STEP) {
                for (int dx = -240; dx <= 240; dx += STEP) {
                    int cell = world.get(cx + dx, cy + dy);
                    int kind = kindOf(cell, world.awake(Math.clamp(cx + dx, 0, world.w - 1) >> CellWorld.CHUNK_SHIFT,
                            Math.clamp(cy + dy, 0, world.h - 1) >> CellWorld.CHUNK_SHIFT));
                    if (kind >= 0) {
                        float w = 1 / (1 + (dx * dx + dy * dy) / 6400f);
                        sum[kind] += w;
                        pull[kind] += w * dx;
                    }
                }
            }
            for (int i = 0; i < goal.length; i++) {
                goal[i] = Math.min(1, sum[i] / 6);
                side[i] = sum[i] == 0 ? side[i] : Math.clamp(pull[i] / sum[i] / 240, -1, 1);
            }
        }

        /** Index of the loop a cell feeds, or -1. Water and sand are heard only while they move. */
        private static int kindOf(int cell, boolean awake) {
            int fall = Cell.aux(cell) & 0xF;
            return switch (Cell.mat(cell)) {
                case Mat.WATER, Mat.MOLTEN_GOLD, Mat.ACID -> awake && fall > 1 ? 0 : -1;
                case Mat.LAVA -> 1;
                case Mat.FIRE -> 2;
                case Mat.SAND, Mat.GRAVEL -> awake && Cell.aux(cell) > 1 ? 3 : -1;
                default -> Cell.burning(cell) ? 2 : -1;
            };
        }

        void sound(AudioOut out) {
            for (int i = 0; i < loud.length; i++) {
                if (loud[i] > 0.03f) {
                    out.loop(LOOPS[i], loud[i], side[i], 1);
                }
            }
        }
    }
}
