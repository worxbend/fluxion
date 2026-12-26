package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.audio.Captions;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.render.GameRenderer;
import io.worxbend.lodeember.client.render.MaterialColors;
import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.SideJob;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.player.Tools;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/** Everything over the picture while playing, laid out as in art-audio.md 9.1. Reads the run and changes nothing. */
final class Hud {
    private static final int SLOT = 25;
    private static final int BANNER = 120;
    private static final float TANK = 400;
    /** Room for an arrow, its icon and a distance of four digits. */
    static final int POINTER_W = 36;
    static final int POINTER_H = 30;
    private static final int THREAT = 14;
    /** Contracts whose task line changes as they go on, so it stays. */
    private static final Set<String> LONG_TASKS = Set.of("msn.boilers", "msn.crucible");
    /** Ticks after which a step of the guide folds away where the interface is large. */
    private static final int FOLD = 360;
    private static final float FULL_BAG = 0.6f;
    private static final int TASK_ARROWS = 2;
    /** How far away a cache or shrine that has been seen still gets an arrow. */
    private static final int FIND = 300;
    /** Ticks the line and arrow to the shop stay after coming home. */
    private static final int OFFER = 25 * 60;

    /** Ticks in front of a building of the first expedition before it says its name. */
    private static final int LOOKING = 60;

    private final Services services;
    private final Run run;
    private final GameRenderer view;
    private final Captions captions;
    private final BuildMode build;
    private final Hints hints;
    /** Only on the first expedition, else null. */
    private final Guide guide;
    private final SideJob side;
    private final MaterialColors colors = new MaterialColors();
    private final Dangers dangers = new Dangers();
    private final Notices notices = new Notices();
    /** Where the panels at the left end. */
    private int vitalsEnd;
    /** What the player stands at, and for how many ticks. */
    private String lookedAt;
    private int looked;
    /** The prompt as last drawn, which markers leave free. */
    private float[] promptAt;
    /** Panels of this frame, in the same form. */
    private final List<float[]> panels = new ArrayList<>();
    /** Hints and captions as last drawn, in the same form. */
    private final List<float[]> texts = new ArrayList<>();
    /** Steps of the guide that have been open once. */
    private final Set<Guide.Step> seen = new HashSet<>();
    private int stepAge;
    /** What this frame's edge markers must not cover: middle x and y, half width, half height. */
    private final List<float[]> pointed = new ArrayList<>();
    private String banner;
    private String bannerAbout;
    private int bannerAge;
    private int levelAge = 1000;
    private int hitAge = 1000;
    private int taskAge;
    private int offerAge;
    private final Waypoint waypoint = new Waypoint();
    private final Payday payday = new Payday();
    /** The panel of the payday as last drawn, which arrows leave free, or null. */
    private float[] paydayAt;
    private final FeatPlate plate;
    private int fullAge = 1000;
    private String task = "";
    private float ghost = 1;
    private float spread;
    private int lastAmmo = -1;
    private float siegeLength;
    private int shift;
    private long tick;

    Hud(Services services, Run run, GameRenderer view, Captions captions, BuildMode build) {
        this.services = services;
        this.run = run;
        this.view = view;
        this.captions = captions;
        this.build = build;
        hints = new Hints(run, id -> run.command(new Command.HintDone(id)));
        guide = run.spec().firstRun() ? new Guide(run) : null;
        side = SideJob.of(run.spec());
        plate = new FeatPlate(services);
    }

    void event(GameEvent event) {
        hints.event(event);
        if (guide != null) {
            guide.event(event);
        }
        payday.event(event);
        switch (event) {
            case GameEvent.Notice n -> notice(n.id());
            case GameEvent.LevelUp _ -> levelAge = 0;
            case GameEvent.EnemyHurt _ -> hitAge = 0;
            case GameEvent.PlayerHurt h -> dangers.hurt(h);
            case GameEvent.Banked b -> {
                if (!payday.bank(b.units())) {
                    notices.say("+" + b.units() + " in the Vault", Palette.FUNGUS[4], Notices.Rank.NEWS);
                }
            }
            case GameEvent.GateFound _ -> notices.say("Gate found", Palette.FUNGUS[4], Notices.Rank.PRAISE);
            case GameEvent.GatePowered _ -> notices.say("The gate has power", Palette.FUNGUS[4], Notices.Rank.PRAISE);
            case GameEvent.PhaseChanged p -> phase(p.to());
            default -> { }
        }
    }

    private void phase(RunPhase to) {
        if (to == RunPhase.SURGE) {
            banner("The Deep is awake", "Get back to the base. Gates have to be cranked");
        } else if (to == RunPhase.SIEGE) {
            banner("Hold the base", "The Ascender needs time. Stay close to it");
        }
    }

    private void banner(String text, String about) {
        banner = text;
        bannerAbout = about;
        bannerAge = 0;
    }

    private void notice(String id) {
        if (plate.take(id)) {
            return;
        }
        if (id.equals("msg.bag_full")) {
            fullAge = 0;
        }
        boolean recall = id.equals("msg.not_ready") && run.recallWait() > 0 && run.focus() == null;
        notices.say(recall ? "Recall ready in " + Texts.clock(run.recallWait()) : Texts.message(id),
                id.equals("msg.vein_found") ? Palette.BRASS[5] : Palette.EMBER[6], Notices.rank(id));
    }

    /** Once per tick of the run, after its events. */
    void tick() {
        tick++;
        hints.tick();
        dangers.tick();
        payday.tick(run);
        if (guide != null && guide.tick()) {
            services.audio().ui("sfx.bank_tick");
        }
        stepAge++;
        if (guide != null && guide.now() != null && seen.add(guide.now())) {
            stepAge = 0;
        }
        // Whoever turns hints off half way is left alone at once.
        hints.leaveOut(guiding() ? guide.silent() : Set.of());
        shopping();
        waypoint.tick(run.player().body());
        PlayerView p = run.player();
        float health = p.health() / p.maxHealth();
        ghost = health >= ghost ? health : Math.max(health, ghost - 1 / 30f);
        levelAge++;
        hitAge++;
        fullAge++;
        bannerAge++;
        if (!announcing()) {
            // Behind a banner nobody can read them, so their time does not run.
            notices.tick();
        }
        Prop at = run.focus();
        looked = at != null && at.type().equals(lookedAt) ? looked + 1 : 0;
        lookedAt = at == null ? null : at.type();
        String now = run.mission().task();
        if (!now.equals(task)) {
            task = now;
            taskAge = 0;
        }
        taskAge++;
        if (run.shift() != shift) {
            shift = run.shift();
            siegeLength = 0;
        }
        siegeLength = run.phase() == RunPhase.SIEGE ? Math.max(siegeLength, run.siegeLeft()) : 0;
        PlayerView.WeaponView w = weapon(p.weaponSlot());
        int ammo = w == null ? -1 : w.ammo();
        if (ammo >= 0 && ammo < lastAmmo) {
            spread = Math.min(5, spread + 1.5f);
        }
        lastAmmo = ammo;
        spread = Math.max(0, spread - 0.25f);
    }

    /** Whoever comes home rich, or starts rich, is told once per visit what to spend it on. */
    private void shopping() {
        Body b = run.player().body();
        boolean open = run.phase() == RunPhase.BRIEF || run.phase() == RunPhase.DEPLOY || run.phase() == RunPhase.OBJECTIVE;
        if (!open || !services.settings().hints || guiding() || !run.layout().inBase(b.centerX(), b.footY())) {
            offerAge = 0;
            return;
        }
        if (offerAge < OFFER) {
            offerAge++;
        }
    }

    Waypoint waypoint() {
        return waypoint;
    }

    /** What to buy now, or null. */
    private BuildingDef offered() {
        return offerAge == 0 || offerAge == OFFER ? null : Goals.affordable(run.profile());
    }

    private boolean guiding() {
        return guide != null && services.settings().hints && guide.now() != null;
    }

    private PlayerView.WeaponView weapon(int slot) {
        List<PlayerView.WeaponView> all = run.player().weapons();
        return slot < all.size() ? all.get(slot) : null;
    }

    private float screenX(Canvas c, float worldX) {
        return (worldX - view.worldX(0)) * c.zoom();
    }

    private float screenY(Canvas c, float worldY) {
        return (worldY - view.worldY(0)) * c.zoom();
    }

    void draw(Canvas c) {
        int w = c.w();
        int h = c.h();
        boolean compact = w < 400;
        lowHealth(c);
        panels.clear();
        vitals(c);
        int tasks = contract(c);
        panels.add(box(c.w() - 154, 0, 154, tasks));
        if (!announcing()) {
            pointers(c);
        }
        promptAt = null;
        texts.clear();
        if (!compact || !build.on()) {
            slots(c, 5, h - 29);
        }
        bag(c, w - 141, h - 20);
        int above = boss(c, compact ? h - 40 : h - 20) - (compact ? 15 : 14);
        int below = messages(c);
        if (build.on()) {
            above = build.draw(c, view, h - 5);
        } else {
            channel(c);
            above = prompt(c, below, above, tasks);
            above = hint(c, above);
        }
        captions(c, Math.min(h - 42, compact ? above - 14 : h));
        payday(c, tasks);
        Body b = run.player().body();
        dangers.draw(c, b, screenX(c, b.centerX()), screenY(c, b.centerY()), services.settings().reduceFlashes);
        plate.draw(c, run.profile(), tick, announcing(), compact ? Math.min(above + (build.on() ? 0 : 13), h - 32) : h - 33, texts);
        reticle(c);
    }

    /** Above the bag and above any line of text that reaches so far; arrows over what can be bought now. */
    private void payday(Canvas c, int roof) {
        int x = c.w() - 5 - Payday.W;
        paydayAt = null;
        int bottom = c.h() - 23;
        int high = payday.height(bottom - roof);
        if (high > 0) {
            List<float[]> lines = new ArrayList<>(texts);
            if (promptAt != null) {
                lines.add(promptAt);
            }
            for (int pass = 0; pass < lines.size(); pass++) {
                for (float[] t : lines) {
                    if (t[0] + t[2] > x && t[1] + t[3] > bottom - high && t[1] - t[3] < bottom + 1) {
                        bottom = Math.round(t[1] - t[3]) - 3;
                    }
                }
            }
            high = payday.height(bottom - roof - 2);
        }
        if (high > 0) {
            payday.draw(c, run, x, bottom - high, high);
            paydayAt = box(x, bottom - high, Payday.W, high);
        }
        if (guiding() || build.on()) {
            return;
        }
        BuildingDef told = offered();
        for (Prop p : payday.shops()) {
            // The one with the prompt says so itself, and the one of the hint line has its own mark.
            if (told != null && p.type().equals(told.id()) || run.focus() != null && run.focus().type().equals(p.type())) {
                continue;
            }
            float ax = Math.round(screenX(c, p.x())) - 3;
            float ay = Math.round(screenY(c, p.y() - p.h())) - 14;
            boolean covered = promptAt != null && Math.abs(promptAt[0] - ax - 3) < promptAt[2] + 5 && Math.abs(promptAt[1] - ay - 3) < promptAt[3] + 6;
            if (!covered && inView(c, ax, ay)) {
                ay += services.settings().reduceMotion ? 0 : Math.round(Math.sin(tick * 0.08) * 1.5);
                c.glyph(Glyph.ARROW_DOWN, ax + 1, ay + 1, Palette.INK[0], 0.8f);
                c.glyph(Glyph.ARROW_DOWN, ax, ay, Palette.BRASS[5], 1);
            }
        }
    }

    // Top left

    private void vitals(Canvas c) {
        PlayerView p = run.player();
        c.bar(0, 0, c.w(), 3, run.xp01(), Palette.EMBER);
        if (levelAge < 40) {
            c.fill(0, 0, c.w(), 3, Palette.EMBER[6], (services.settings().reduceFlashes ? 0.4f : 1) * (1 - levelAge / 40f));
        }
        float health = p.health() / p.maxHealth();
        c.glyph(Glyph.HEART, 6, 8);
        c.fill(16, 8, 76, 7, Palette.INK[0], 1);
        c.bar(17, 9, 74, 5, 0, Palette.HEALTH);
        c.fill(17, 9, 74 * ghost, 5, Palette.BONE[4], 1);
        float full = Math.round(74 * Math.clamp(health, 0, 1));
        c.fill(17, 9, full, 5, Palette.HEALTH[Palette.HEALTH.length - 3], 1);
        c.fill(17, 9, full, 1, Palette.HEALTH[Palette.HEALTH.length - 2], 1);
        c.label(Integer.toString((int) Math.ceil(p.health())), 95, 8, Palette.BONE[5]);
        c.glyph(Glyph.FUEL, 6, 18);
        c.fill(16, 18, 60, 7, Palette.INK[0], 1);
        c.bar(17, 19, 58, 5, p.fuel(), p.fuel() < 0.2f ? Palette.FLESH : Palette.EMBER);
        String level = "Lv " + run.level();
        c.label(level, 5, 29, Palette.EMBER[5]);
        int x = 5 + PixelFont.width(level) + 8;
        if (p.barrier() > 0) {
            c.glyph(Glyph.SHIELD, x, 29);
            c.label(Integer.toString((int) Math.ceil(p.barrier())), x + 10, 29, Palette.STEEL[5]);
        }
        int y = 42;
        y += ChainMeter.draw(c, run, 5, y);
        if (p.air() < 1) {
            c.glyph(Glyph.AIR, 6, y);
            c.fill(16, y, 42, 6, Palette.INK[0], 1);
            c.bar(17, y + 1, 40, 4, p.air(), p.air() < 0.25f ? Palette.FLESH : Palette.WATER);
            y += 11;
        }
        y = status(c, y, Status.BURNING, Glyph.BURNING, "Burning");
        y = status(c, y, Status.OILED, Glyph.OILED, "Oiled");
        y = status(c, y, Status.WET, Glyph.WET, "Wet");
        y = status(c, y, Status.CHILLED, Glyph.CHILLED, "Chilled");
        y = status(c, y, Status.CORRODED, Glyph.CORRODED, "Corroded");
        vitalsEnd = y;
        panels.add(box(0, 0, y > 42 ? 70 : 0, y));
        if (paydayAt != null) {
            panels.add(paydayAt);
        }
    }

    /** Middle and half sizes of a rectangle. */
    static float[] box(float x, float y, float w, float h) {
        return new float[] {x + w / 2, y + h / 2, w / 2, h / 2};
    }

    private int status(Canvas c, int y, int bit, Glyph glyph, String name) {
        if ((run.player().status() & bit) == 0) {
            return y;
        }
        c.glyph(glyph, 6, y);
        c.label(name, 17, y, Palette.BONE[4]);
        return y + 11;
    }

    // Top right

    /** Returns where it ends, the task below the panel included. */
    private int contract(Canvas c) {
        MissionView m = run.mission();
        int w = 146;
        int x = c.w() - 5 - w;
        c.panel(x, 6, w, 33);
        String count = m.target() > 1 ? m.done() + "/" + m.target() : "";
        int room = w - 10 - PixelFont.width(count) - 4;
        c.text(PixelFont.fit(m.title(), room), x + 5, 10, Palette.BONE[5]);
        c.textRight(count, x + w - 5, 10, Palette.EMBER[5]);
        Body b = run.player().body();
        int depth = Math.max(0, Math.round(b.footY()) - run.layout().groundY());
        c.textRight(depth + " m", x + w - 5, 27, Palette.WATER[5]);
        float share = m.progress01();
        String left;
        int rgb = Palette.BONE[3];
        if (run.phase() == RunPhase.SIEGE) {
            share = siegeLength == 0 ? 1 : 1 - run.siegeLeft() / siegeLength;
            boolean here = run.layout().inBase(b.centerX(), b.footY());
            left = run.siegeLeft() == 0 ? run.spec().firstRun() ? "Board the Ascender" : "Board, or ring the bell"
                    : (shift > 0 ? "Shift " + shift : "Ascender") + (here ? " " + Texts.clock(run.siegeLeft()) : " waits for you");
            rgb = here ? Palette.EMBER[5] : Palette.FLESH[5];
        } else if (run.phase() == RunPhase.SURGE) {
            left = run.tideY() == Integer.MAX_VALUE ? "The Deep is awake" : "Lava " + Math.max(0, Math.round(run.tideY() - b.footY())) + " m below";
            rgb = Palette.FLESH[5];
        } else if (run.phase() == RunPhase.BRIEF || run.phase() == RunPhase.DEPLOY) {
            left = "Safe at the base";
        } else {
            left = wave(run.director());
            rgb = run.director().beat() == DirectorView.Beat.SURGE ? Palette.FLESH[5] : rgb;
        }
        c.bar(x + 5, 21, w - 10, 2, share, Palette.EMBER);
        c.text(left, x + 5, 27, rgb);
        // What to do now comes first, then what may be done besides.
        int y = step(c, x, 43, w);
        if (side != null && run.phase() != RunPhase.BRIEF) {
            int have = m.sideDone();
            boolean done = have >= side.units();
            String text = done ? "Side job done" : "Side job: " + Resources.ALL.get(side.resourceId()).name().toLowerCase(Locale.ROOT) + " " + have + "/" + side.units();
            int wide = PixelFont.width(text) + 11;
            c.fill(x + w - wide - 3, y - 2, wide + 6, 11, Palette.INK[0], 0.55f);
            c.glyph(done ? Glyph.CHECK : Glyph.ofResource(side.resourceId()), x + w - wide, y);
            c.textRight(text, x + w, y, done ? Palette.FUNGUS[4] : Palette.BRASS[4]);
            y += 12;
        }
        return tasks(c, x + w, y);
    }

    /** The step of the guide or of the contract, below the panel. Returns where it ends. */
    private int step(Canvas c, int x, int top, int w) {
        int y = top;
        if (guiding() && !announcing()) {
            return steps(c, x, y, w);
        }
        if (!announcing() && (taskAge < 600 || LONG_TASKS.contains(run.spec().contractId()) || run.phase() == RunPhase.SURGE || run.phase() == RunPhase.SIEGE)) {
            for (String line : PixelFont.wrap(task, w)) {
                int wide = PixelFont.width(line);
                c.fill(x + w - wide - 3, y - 2, wide + 6, 10, Palette.INK[0], 0.55f);
                c.textRight(line, x + w, y, Palette.BONE[5]);
                y += 10;
            }
            y += 2;
        }
        return y;
    }

    /** The short tasks of the moment, ending at x. One line where there is little room. Returns where it ends. */
    private int tasks(Canvas c, int right, int top) {
        List<CommissionView> all = run.tasks();
        boolean narrow = c.w() < 400;
        if (narrow && announcing()) {
            return top;
        }
        boolean one = narrow || guiding() || LONG_TASKS.contains(run.spec().contractId());
        int y = top;
        for (CommissionView t : all.subList(0, Math.min(all.size(), one ? 1 : 2))) {
            String count = t.finished() || t.target() == 1 ? "" : "  " + t.done() + "/" + t.target();
            int wide = PixelFont.width(t.name() + count) + 11;
            c.fill(right - wide - 3, y - 2, wide + 6, 12, Palette.INK[0], 0.55f);
            if (t.finished()) {
                c.glyph(Glyph.CHECK, right - wide, y);
            } else {
                c.fill(right - wide + 2, y + 2, 3, 3, Palette.BONE[3], 1);
            }
            c.text(t.name(), right - wide + 11, y, t.finished() ? Palette.FUNGUS[4] : Palette.BONE[4]);
            c.textRight(count, right, y, Palette.EMBER[5]);
            if (t.target() > 1) {
                c.bar(right - wide + 11, y + 9, wide - 11, 1, t.done() / (float) t.target(), t.finished() ? Palette.FUNGUS : Palette.EMBER);
            }
            y += 13;
        }
        return y;
    }

    /** What the swarm is up to. "Surge" is only what comes after the contract; what comes again and again is a wave. */
    static String wave(DirectorView director) {
        return switch (director.beat()) {
            // The director is off, as at the start of a first expedition: there is nothing to count down to.
            case CALM -> "Quiet for now";
            case SURGE -> "Wave";
            case LULL, BUILD -> "Wave in " + Texts.clock(director.untilSurge());
        };
    }

    /** The step of the first expedition. Returns where it ends. */
    private int steps(Canvas c, int x, int y, int w) {
        Guide.Step step = guide.now();
        List<String> lines = Rich.wrap(services.bindings(), step.text(), w - 12);
        if (c.w() < 400 && (stepAge > FOLD || paydayAt != null)) {
            lines = List.of();
        }
        int tall = (lines.isEmpty() ? 16 : 20) + lines.size() * 12 + (step.share() == null ? 0 : 5);
        c.panel(x, y, w, tall);
        // Lights up when a step is done, so that the eye finds the next one.
        float glow = 1 - guide.sinceStep() / 60f;
        if (glow > 0 && !services.settings().reduceFlashes) {
            c.fill(x + 1, y + 1, w - 2, tall - 2, Palette.EMBER[4], 0.35f * glow);
        }
        c.frame(x, y, w, tall, guide.sinceStep() < 60 ? Palette.EMBER[5] : Palette.BRASS[3]);
        String count = guide.count();
        c.text(PixelFont.fit(step.title(), w - 16 - PixelFont.width(count)), x + 6, y + 5, Palette.EMBER[5]);
        c.textRight(count, x + w - 6, y + 5, Palette.BONE[3]);
        int row = y + (lines.isEmpty() ? 15 : 18);
        for (String line : lines) {
            Rich.draw(c, services.bindings(), line, x + 6, row, Palette.BONE[5]);
            row += 12;
        }
        if (step.share() != null) {
            c.bar(x + 6, row, w - 12, 2, Math.clamp(step.share().get(), 0, 1), Palette.FUNGUS);
        }
        return y + tall + 4;
    }

    // Bottom

    private void slots(Canvas c, int x, int y) {
        PlayerView p = run.player();
        for (int i = 0; i < 2; i++) {
            PlayerView.WeaponView w = weapon(i);
            int left = x + i * (SLOT + 2);
            slot(c, left, y, w == null ? null : w.id(), p.weaponSlot() == i);
            key(c, i == 0 ? Action.WEAPON_1 : Action.WEAPON_2, left, y, p.weaponSlot() == i ? Palette.EMBER[5] : Palette.BONE[3]);
            if (w == null) {
                continue;
            }
            if (w.reload01() > 0) {
                float covered = Math.round(22 * (1 - w.reload01()));
                c.fill(left + 1, y + 1, SLOT - 2, covered, Palette.INK[0], 0.75f);
                c.fill(left + 1, y + 1 + covered, SLOT - 2, 1, Palette.EMBER[5], 1);
            } else {
                small(c, w.ammo(), left + SLOT - 2, y + 14, w.ammo() * 4 <= w.magazine() ? Palette.FLESH[5] : Palette.BONE[5]);
            }
        }
        int drill = x + 2 * (SLOT + 2);
        slot(c, drill, y, "tool.drill", p.drilling());
        key(c, Action.DRILL, drill, y, Palette.BONE[3]);
        int tool = x + 3 * (SLOT + 2);
        slot(c, tool, y, p.utility(), false);
        if (p.utility() != null) {
            key(c, Action.UTILITY, tool, y, Palette.BONE[3]);
        }
        if ("tool.siphon".equals(p.utility())) {
            float level = Math.min(1, p.utilityAmount() / TANK);
            c.fill(tool + SLOT - 5, y + 3, 3, 18, Palette.INK[0], 1);
            if (p.utilityMat() != 0) {
                float high = Math.max(1, Math.round(18 * level));
                c.fill(tool + SLOT - 5, y + 21 - high, 3, high, colors.of(p.utilityMat(), 0, 1), 1);
            }
        } else if (p.utility() != null) {
            small(c, p.utilityAmount(), tool + SLOT - 2, y + 14, p.utilityAmount() == 0 ? Palette.FLESH[5] : Palette.BONE[5]);
        }
    }

    /** Which key a slot answers to, in its corner, as it is bound now. */
    private void key(Canvas c, Action action, int x, int y, int rgb) {
        int code = services.bindings().codes(action)[0];
        if (code != 0) {
            Rich.tag(c, code, x + 2, y + 2, SLOT - 4, rgb);
        }
    }

    private void slot(Canvas c, int x, int y, String id, boolean lit) {
        c.panel(x, y, SLOT, 24);
        if (lit) {
            c.frame(x, y, SLOT, 24, Palette.EMBER[4]);
        }
        if (id != null) {
            c.image(services.sprites().icon(id), x + 4, y + 4);
        }
    }

    /** A number in a corner, ending at x, readable over an icon. */
    private static void small(Canvas c, int n, float x, float y, int rgb) {
        String text = Integer.toString(n);
        c.fill(x - PixelFont.width(text) - 2, y - 1, PixelFont.width(text) + 3, 9, Palette.INK[0], 0.8f);
        c.textRight(text, x, y, rgb);
    }

    private void bag(Canvas c, int x, int y) {
        BagView bag = run.bag();
        c.panel(x, y, 136, 15);
        boolean full = bag.used() >= bag.capacity();
        boolean heavy = bag.used() >= 0.7f * bag.capacity();
        String total = bag.used() + "/" + bag.capacity();
        if (full) {
            total = "Bag full  " + total;
        }
        boolean bright = !full || fullAge < 60 && fullAge / 8 % 2 == 0 || tick / 30 % 2 == 0;
        c.textRight(total, x + 131, y + 4, !heavy ? Palette.BONE[5] : bright ? Palette.EMBER[5] : Palette.EMBER[4]);
        float at = x + 4;
        float end = x + 131 - PixelFont.width(total) - 5;
        if (bag.contents().isEmpty()) {
            c.text("Bag", at, y + 4, Palette.BONE[3]);
        }
        for (Map.Entry<String, Integer> e : bag.contents().entrySet().stream().limit(3).toList()) {
            String n = e.getValue().toString();
            if (at + 9 + PixelFont.width(n) > end) {
                break;
            }
            c.glyph(Glyph.ofResource(e.getKey()), at, y + 4);
            c.text(n, at + 9, y + 4, Palette.BONE[4]);
            at += 9 + PixelFont.width(n) + 5;
        }
    }

    /** Returns the top edge of what is in the bottom middle. */
    private int boss(Canvas c, int y) {
        for (EnemyView e : run.enemies()) {
            if (e.type().startsWith("boss.")) {
                int w = Math.min(210, c.w() - 40);
                int x = (c.w() - w) / 2 - (c.w() < 400 ? 0 : 15);
                c.fill(x - 1, y - 1, w + 2, 10, Palette.INK[0], 1);
                c.bar(x, y, w, 8, e.health01(), Palette.HEALTH);
                // Where a phase of hers ends, game-design.md 8.2.
                for (float at : new float[] {0.65f, 0.3f}) {
                    c.fill(x + Math.round(w * at) - 1, y, 3, 8, Palette.INK[0], 1);
                    c.fill(x + Math.round(w * at), y, 1, 8, Palette.BONE[5], 1);
                }
                c.labelCentered(EnemyTypes.ALL.get(e.type()).name(), x + w / 2f, y - 12, Palette.BONE[5], 1);
                return y - 14;
            }
        }
        return c.w() < 400 ? c.h() - 29 : c.h() - 34;
    }

    // Middle

    private boolean announcing() {
        return banner != null && bannerAge < BANNER;
    }

    /**
     * News stands beside the panels, not over the fight: between them at the top, or with large text below those at the
     * left. Returns where it ends.
     */
    private int messages(Canvas c) {
        boolean compact = c.w() < 400;
        if (announcing()) {
            float middle = c.w() / 2f;
            int y = compact ? 46 : 66;
            c.labelCentered(banner, middle, y, Palette.EMBER[5], 2);
            c.labelCentered(bannerAbout, middle, y + 21, Palette.BONE[4], 1);
            return y + 32;
        }
        int right = c.w() - 154 - 4;
        int left = compact ? 5 : 118;
        int y = compact ? vitalsEnd + 2 : 9;
        for (Notices.Line l : notices.shown()) {
            List<String> lines = PixelFont.wrap(l.text(), right - left - 10);
            int wide = lines.stream().mapToInt(PixelFont::width).max().orElse(0) + 10;
            int tall = lines.size() * PixelFont.LINE + 3;
            float x = compact ? left : Math.round((left + right - wide) / 2f);
            c.fill(x, y - 3, wide, tall, Palette.INK[0], 0.6f);
            texts.add(box(x, y - 3, wide, tall));
            for (String line : lines) {
                c.label(line, x + 5, y, l.color());
                y += PixelFont.LINE;
            }
            y += 4;
        }
        return Math.max(y, 48);
    }

    /** What E does here: over the thing itself, or with large text in the hint line, where it covers nothing. */
    private int prompt(Canvas c, int below, int line, int roof) {
        Prop f = run.focus();
        Channel ch = run.channel();
        // While cards are on their way E does nothing, and the new level stands where the prompt would be.
        if (f == null || f.prompt() == null || !run.offer().isEmpty() || ch != null && !ch.id().equals("crank")) {
            return line;
        }
        boolean compact = c.w() < 400;
        String says = f.prompt();
        boolean locked = false;
        if (Buildings.ALL.has(f.type()) && !f.type().equals("bld.ascender")) {
            BuildingDef d = Buildings.ALL.get(f.type());
            // A newcomer walking past is not told what all they cannot have, and nobody shops in the siege.
            locked = guide != null && BuildingScreen.refusal(d, run.profile()) != null;
            if (locked && (looked < LOOKING || run.phase() == RunPhase.SURGE || run.phase() == RunPhase.SIEGE)) {
                return line;
            }
            says = locked ? "Look at the " + d.name() : Goals.prompt(d, run.profile());
        }
        String text = "{INTERACT} " + says;
        int words = Rich.width(services.bindings(), text);
        int w = words + (locked ? 11 : 0);
        float x = compact ? (c.w() - w) / 2f : Math.clamp(screenX(c, f.x()) - w / 2f, 8, Math.max(8, c.w() - w - 8));
        float y = compact ? line : Math.clamp(screenY(c, f.y() - f.h()) - 18, below + 6, c.h() - 74);
        if (!compact && y - 4 < roof) {
            // Beside the panels at the right, or below them if it is too long for that.
            float most = c.w() - 154 - w - 8;
            if (most >= 8) {
                x = Math.min(x, most);
            } else {
                y = roof + 6;
            }
        }
        c.fill(x - 5, y - 4, w + 9, 16, Palette.INK[0], 0.75f);
        if (locked) {
            c.glyph(Glyph.LOCK, x + words + 4, y);
        }
        Rich.draw(c, services.bindings(), text, x, y, Palette.BONE[5]);
        promptAt = new float[] {x + w / 2f, y + 4, w / 2f + 5, 9};
        return compact ? line - 17 : line;
    }

    private void channel(Canvas c) {
        Channel ch = run.channel();
        if (ch == null) {
            return;
        }
        Body b = run.player().body();
        float x = screenX(c, b.centerX());
        float y = screenY(c, b.footY()) + 8;
        c.labelCentered(Texts.channel(ch.id()), x, y + 6, Palette.BONE[5], 1);
        c.fill(x - 31, y - 1, 62, 5, Palette.INK[0], 1);
        c.bar(x - 30, y, 60, 3, ch.progress01(), Palette.FUNGUS);
    }

    /** Returns the top edge of what it wrote. */
    private int hint(Canvas c, int y) {
        String text = services.settings().hints ? hints.current() : null;
        if (text == null && offered() != null) {
            text = Goals.offer(run.profile());
        }
        if (text == null) {
            return y + 13;
        }
        int w = Rich.width(services.bindings(), text);
        List<String> lines = w <= c.w() - 20 ? List.of(text) : halves(text);
        int row = y - (lines.size() - 1) * 13;
        for (String line : lines) {
            int width = Rich.width(services.bindings(), line);
            c.fill((c.w() - width) / 2f - 5, row - 3, width + 10, 13, Palette.INK[0], 0.6f);
            texts.add(box((c.w() - width) / 2f - 5, row - 3, width + 10, 13));
            Rich.centered(c, services.bindings(), line, c.w() / 2f, row, Palette.BONE[5]);
            row += 13;
        }
        return y - (lines.size() - 1) * 13;
    }

    /** Splits at the space nearest to the middle that is not inside a key. */
    static List<String> halves(String text) {
        int best = -1;
        for (int i = 1; i < text.length() - 1; i++) {
            if (text.charAt(i) == ' ' && Math.abs(i - text.length() / 2) < Math.abs(best - text.length() / 2)) {
                best = i;
            }
        }
        return best < 0 ? List.of(text) : List.of(text.substring(0, best), text.substring(best + 1));
    }

    private void captions(Canvas c, int bottom) {
        if (!services.settings().captions) {
            return;
        }
        int y = bottom;
        for (Captions.Line l : captions.lines()) {
            boolean arrow = l.toX() != 0 || l.toY() != 0;
            int w = PixelFont.width(l.text()) + (arrow ? 11 : 0) + 6;
            c.fill(5, y - 2, w, 12, Palette.INK[0], 0.8f);
            texts.add(box(5, y - 2, w, 12));
            c.text(l.text(), 8, y, Palette.BONE[5]);
            if (arrow) {
                c.glyph(Glyph.arrow(l.toX(), l.toY()), w - 5, y, Palette.EMBER[5], 1);
            }
            y -= 13;
        }
    }

    /** A red edge that breathes slowly; it never flashes. */
    private void lowHealth(Canvas c) {
        PlayerView p = run.player();
        float health = p.health() / p.maxHealth();
        if (health >= 0.25f) {
            return;
        }
        float breath = services.settings().reduceMotion ? 1 : 0.85f + 0.15f * (float) Math.sin(tick * 0.05);
        float strength = (0.4f + 0.6f * (1 - health * 4)) * breath;
        for (int i = 0; i < 10; i++) {
            float alpha = strength * 0.07f;
            int wide = 3 + i * 3;
            c.fill(0, 0, wide, c.h() + 1, Palette.FLESH[3], alpha);
            c.fill(c.w() + 1 - wide, 0, wide, c.h() + 1, Palette.FLESH[3], alpha);
            c.fill(0, 0, c.w() + 1, wide * 0.7f, Palette.FLESH[3], alpha);
            c.fill(0, c.h() + 1 - wide * 0.7f, c.w() + 1, wide * 0.7f, Palette.FLESH[3], alpha);
        }
    }

    // Pointing out places

    private void pointers(Canvas c) {
        Body b = run.player().body();
        pointed.clear();
        pointed.addAll(panels);
        pointed.addAll(texts);
        if (promptAt != null) {
            pointed.add(promptAt);
        }
        // Nothing may stand in front of the player.
        pointed.add(box(screenX(c, b.centerX()) - 18, screenY(c, b.centerY()) - 20, 36, 40));
        threats(c);
        if (waypoint.isSet()) {
            point(c, waypoint.x(), waypoint.y(), Glyph.MARK, Palette.WATER[5], true);
        }
        Marker lead = guiding() ? guide.now().where().get() : null;
        BuildingDef shop = offered();
        if (lead == null && shop != null) {
            lead = run.props().stream().filter(p -> p.type().equals(shop.id())).findFirst().map(p -> new Marker("guide", p.x(), p.y() - p.h()))
                    .orElse(null);
        }
        if (lead != null) {
            // One arrow at a time while learning.
            point(c, lead.x(), lead.y() - 6, Glyph.TARGET, Palette.EMBER[6], true);
            return;
        }
        boolean fleeing = run.phase() == RunPhase.SURGE;
        int shown = 0;
        for (Marker m : tasks(run)) {
            if (shown == TASK_ARROWS) {
                break;
            }
            shown++;
            boolean home = m.type().equals("home");
            boolean vein = m.type().equals("vein");
            float y = m.y() - (home ? 20 : vein ? 0 : 10);
            Glyph glyph = home ? Glyph.HOME : vein ? Glyph.VEIN : Glyph.TARGET;
            int rgb = home ? Palette.FUNGUS[4] : vein ? Palette.BRASS[5] : Palette.EMBER[5];
            if (shown == 1) {
                point(c, m.x(), y, glyph, rgb, home, home ? null : remaining());
            } else {
                small(c, m.x(), y, glyph, rgb);
            }
        }
        if (fleeing || run.bag().used() >= FULL_BAG * run.bag().capacity() || run.player().health() < 0.5f * run.player().maxHealth()) {
            GateView next = gate(b, fleeing);
            if (next != null) {
                point(c, next.x(), next.y() - 30, Glyph.GATE, Palette.FUNGUS[4], false);
            }
        }
        Prop find = fleeing ? null : find(run, view::explored);
        if (find != null && !inView(c, screenX(c, find.x()), screenY(c, find.y() - 6))) {
            small(c, find.x(), find.y() - 6, MapScreen.sign(find), Palette.BONE[4]);
        }
    }

    /** What the contract asks to go to, nearest first; on the run only the way home. */
    static List<Marker> tasks(RunView run) {
        Body b = run.player().body();
        boolean fleeing = run.phase() == RunPhase.SURGE;
        return run.markers().stream().filter(m -> m.type().equals("home") == fleeing)
                .sorted(Comparator.comparingDouble(m -> Math.hypot(m.x() - b.centerX(), m.y() - b.centerY()))).toList();
    }

    /** The nearest cache or shrine that has been seen and not used, or null. */
    static Prop find(RunView run, BiPredicate<Integer, Integer> explored) {
        Body b = run.player().body();
        Prop best = null;
        double least = FIND;
        for (Prop p : run.props()) {
            double d = Math.hypot(p.x() - b.centerX(), p.y() - b.centerY());
            if (d < least && MapScreen.sign(p) != null && !MapScreen.used(p) && explored.test(p.x(), p.y() - 4)) {
                least = d;
                best = p;
            }
        }
        return best;
    }

    /** "2 left" where the same has to be done in several places. */
    private String remaining() {
        int left = run.mission().target() - run.mission().done();
        return run.spec().contractId().equals("msn.boilers") && left > 1 ? left + " left" : null;
    }

    /** Before the Deep wakes the nearest gate of this layer that is or can be powered, after that any that can still be cranked. */
    private GateView gate(Body b, boolean fleeing) {
        GateView next = null;
        float nearest = Float.MAX_VALUE;
        int tier = run.layout().tierAt((int) b.centerX(), (int) b.centerY());
        for (GateView g : run.gates()) {
            boolean wanted = fleeing ? g.found() && !g.dead() && g.y() < b.footY() + 60 && !g.id().equals("gate.base")
                    : !g.dead() && tier > 0 && run.layout().tierAt(g.x(), g.y() - 8) == tier;
            float d = (float) Math.hypot(g.x() - b.centerX(), g.y() - b.centerY());
            if (wanted && d < nearest) {
                nearest = d;
                next = g;
            }
        }
        return next;
    }

    /** Attacks from outside the picture. They come first, so everything else has to make room for them. */
    private void threats(Canvas c) {
        for (EnemyView e : Dangers.threats(run, view.worldX(0), view.worldY(0), view.worldX(0) + Canvas.W, view.worldY(0) + Canvas.H)) {
            float dx = screenX(c, e.body().centerX()) - c.w() / 2f;
            float dy = screenY(c, e.body().centerY()) - c.h() / 2f;
            float[] at = edge(c, dx, dy, THREAT, THREAT);
            pointed.add(new float[] {at[0], at[1], THREAT / 2f, THREAT / 2f});
            plate(c, at[0] - 6, at[1] - 6, 13, 13);
            c.glyph(Glyph.arrow(dx, dy), at[0] - 3, at[1] - 3, Palette.HOSTILE, 1);
        }
    }

    /** Where at the edge something of this size can stand that points along dx, dy and covers nothing. */
    private float[] edge(Canvas c, float dx, float dy, int w, int h) {
        int marginX = 26;
        int top = 62;
        // Above the build legend, with large text only just above the slots: hints are kept free one by one.
        int bottom = c.h() - (c.w() < 400 ? 48 : 76) - (h - POINTER_H) / 2;
        float cx = c.w() / 2f;
        float cy = c.h() / 2f;
        // At most 1: what is in the picture but below a panel is pointed at from beside the panel.
        float t = Math.min(1, Math.min(dx == 0 ? 9 : (cx - marginX) / Math.abs(dx), dy == 0 ? 9 : (dy < 0 ? cy - top : bottom - cy) / Math.abs(dy)));
        return makeRoom(pointed, cx + dx * t, cy + dy * t, marginX, c.w() - marginX, top, bottom, w, h);
    }

    private void point(Canvas c, float worldX, float worldY, Glyph glyph, int rgb, boolean always) {
        point(c, worldX, worldY, glyph, rgb, always, null);
    }

    /**
     * At the edge an arrow, the icon and the distance; in view a small bobbing icon, unless the thing shows itself.
     *
     * @param note one more line below the distance, or null
     */
    private void point(Canvas c, float worldX, float worldY, Glyph glyph, int rgb, boolean always, String note) {
        float x = screenX(c, worldX);
        float y = screenY(c, worldY);
        if (inView(c, x, y)) {
            if (glyph != Glyph.GATE || always) {
                float bob = services.settings().reduceMotion ? 0 : Math.round(Math.sin(tick * 0.08) * 1.5);
                c.glyph(glyph, x - 3, y - 14 + bob);
            }
            return;
        }
        Body b = run.player().body();
        String far = Math.round(Math.hypot(worldX - b.centerX(), worldY - b.centerY())) + " m";
        float dx = x - c.w() / 2f;
        float dy = y - c.h() / 2f;
        int high = POINTER_H + (note == null ? 0 : 10);
        int wide = Math.max(POINTER_W, note == null ? 0 : PixelFont.width(note) + 6);
        float[] free = edge(c, dx, dy, wide, high);
        float ex = free[0];
        float ey = free[1] - high / 2f + POINTER_H / 2f;
        pointed.add(new float[] {free[0], free[1], wide / 2f, high / 2f});
        int text = Math.max(PixelFont.width(far), note == null ? 0 : PixelFont.width(note));
        plate(c, ex - text / 2f - 3, ey - 16, text + 6, high);
        c.glyph(Glyph.arrow(dx, dy), ex - 4, ey - 14, rgb, 1);
        c.glyph(glyph, ex - 4, ey - 4);
        c.labelCentered(far, ex, ey + 6, rgb, 1);
        if (note != null) {
            c.labelCentered(note, ex, ey + 16, Palette.BONE[4], 1);
        }
    }

    /** The same for what comes second: only a dim arrow and the icon, and nothing in view but the icon. */
    private void small(Canvas c, float worldX, float worldY, Glyph glyph, int rgb) {
        float x = screenX(c, worldX);
        float y = screenY(c, worldY);
        if (inView(c, x, y)) {
            c.glyph(glyph, x - 3, y - 14);
            return;
        }
        float dx = x - c.w() / 2f;
        float dy = y - c.h() / 2f;
        float[] at = edge(c, dx, dy, 22, 13);
        pointed.add(new float[] {at[0], at[1], 11, 6.5f});
        plate(c, at[0] - 10, at[1] - 5, 20, 11);
        c.glyph(Glyph.arrow(dx, dy), at[0] - 8, at[1] - 3, Palette.mix(rgb, Palette.INK[1], 0.35f), 1);
        c.glyph(glyph, at[0] + 1, at[1] - 3);
    }

    /** In the picture and not below a panel. */
    private boolean inView(Canvas c, float x, float y) {
        boolean inside = x > 8 && x < c.w() - 8 && y > 8 && y < c.h() - 8;
        for (float[] p : panels) {
            inside &= Math.abs(p[0] - x) > p[2] || Math.abs(p[1] - y + 10) > p[3];
        }
        return inside;
    }

    /** The dark ground that makes a colour readable on any rock, as behind prompts. */
    private static void plate(Canvas c, float x, float y, float w, float h) {
        c.fill(x, y, w, h, Palette.INK[0], 0.75f);
    }

    /** The nearest place along the edge where an arrow with its distance covers nothing of what is taken: middle x and y, half width, half height. */
    static float[] makeRoom(List<float[]> taken, float x, float y, float left, float right, float top, float bottom) {
        return makeRoom(taken, x, y, left, right, top, bottom, POINTER_W, POINTER_H);
    }

    /** The same for something w wide and h high. */
    static float[] makeRoom(List<float[]> taken, float x, float y, float left, float right, float top, float bottom, int w, int h) {
        boolean sideways = y <= top + 1 || y >= bottom - 1;
        for (int step = 0; step < 400; step++) {
            int off = (step & 1) == 0 ? step / 2 : -(step + 1) / 2;
            float ax = sideways ? x + off : x;
            float ay = sideways ? y : y + off;
            boolean free = ax >= left && ax <= right && ay >= top && ay <= bottom;
            for (float[] o : taken) {
                free &= Math.abs(o[0] - ax) >= o[2] + w / 2f || Math.abs(o[1] - ay) >= o[3] + h / 2f;
            }
            if (free) {
                return new float[] {ax, ay};
            }
        }
        // No room along the edge, as beside a tall panel: the nearest place further in.
        float[] best = {x, y};
        float least = Float.MAX_VALUE;
        for (float ay = top; ay <= bottom; ay += 2) {
            for (float ax = left; ax <= right; ax += 2) {
                float far = Math.abs(ax - x) + Math.abs(ay - y);
                boolean free = far < least;
                for (int i = 0; free && i < taken.size(); i++) {
                    float[] o = taken.get(i);
                    free = Math.abs(o[0] - ax) >= o[2] + w / 2f || Math.abs(o[1] - ay) >= o[3] + h / 2f;
                }
                if (free) {
                    least = far;
                    best = new float[] {ax, ay};
                }
            }
        }
        return best;
    }

    private void reticle(Canvas c) {
        PlayerView p = run.player();
        if (p.dead() || build.on()) {
            return;
        }
        Settings s = services.settings();
        int rgb = SettingsScreen.RETICLES[Math.clamp(s.reticleColor, 0, SettingsScreen.RETICLES.length - 1)];
        float x = Math.round(screenX(c, p.aimX()));
        float y = Math.round(screenY(c, p.aimY()));
        int length = 3 + s.reticleSize;
        float gap = 2 + s.reticleSize + spread - (hitAge < 6 ? 1.5f : 0);
        if (p.drilling()) {
            drillReach(c, p, rgb);
        }
        if (p.drillHeat() > 0) {
            // Dry blastspar under the bit: when this is full, it blows.
            c.fill(x - 9, y + 12, 19, 4, Palette.INK[0], 0.8f);
            c.bar(x - 8, y + 13, 17, 2, p.drillHeat(), p.drillHeat() > 0.7f ? Palette.FLESH : Palette.EMBER);
        }
        int[][] arms = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int pass = 0; pass < 2; pass++) {
            int color = pass == 0 ? Palette.INK[0] : hitAge < 6 ? Palette.EMBER[6] : rgb;
            int off = pass == 0 ? 1 : 0;
            c.fill(x + off, y + off, 1, 1, color, 1);
            for (int[] a : arms) {
                float ax = x + a[0] * gap - (a[0] < 0 ? length - 1 : 0);
                float ay = y + a[1] * gap - (a[1] < 0 ? length - 1 : 0);
                c.fill(ax + off, ay + off, a[0] != 0 ? length : 1, a[1] != 0 ? length : 1, color, pass == 0 ? 0.7f : 1);
            }
        }
    }

    /** Dots along the arc the drill can get to, on the side it points to. */
    private void drillReach(Canvas c, PlayerView p, int rgb) {
        Body b = p.body();
        double aim = Math.atan2(p.aimY() - b.centerY(), p.aimX() - b.centerX());
        int reach = Tools.ALL.get("tool.drill").reach();
        for (int i = -5; i <= 5; i++) {
            double a = aim + i * 0.17;
            float x = screenX(c, b.centerX() + (float) Math.cos(a) * reach);
            float y = screenY(c, b.centerY() + (float) Math.sin(a) * reach);
            c.fill(x, y, 1, 1, rgb, 0.8f - Math.abs(i) * 0.12f);
        }
    }

    /** One tick after a win, when nothing else of the HUD is there. Returns how many feats are still to be seen. */
    int celebrateTick() {
        tick++;
        return plate.celebrate(tick);
    }

    /** Feats earned by winning, or not shown before it. */
    void celebrate(Canvas c) {
        plate.paint(c, run.profile(), tick, c.h() - (c.w() < 400 ? 10 : 33), List.of());
    }
}
