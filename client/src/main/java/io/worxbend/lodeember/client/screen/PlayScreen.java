package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.audio.RunAudio;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.client.render.GameRenderer;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.List;
import java.util.function.BiPredicate;

/** Drives a run and shows it with the HUD on top. Menus over it hold the run still until they close. */
public final class PlayScreen implements Screen {
    /** What a press during a hit-stop must not lose. */
    private static final int PRESSES = PlayerInput.JUMP | PlayerInput.FIRE | PlayerInput.UTILITY | PlayerInput.INTERACT | PlayerInput.RELOAD;
    /** Ticks between death and the summary. */
    private static final int LAST_LOOK = 70;
    /** The same after a contract that was fulfilled, and from when on any key ends it. */
    private static final int WIN_LOOK = 100;
    private static final int WIN_SKIP = 15;
    /** With feats to show the look lasts longer, but not for ever. */
    private static final int WIN_LONGEST = 280;
    /** Ticks a new level or an opened chest is seen before the cards cover it, and the same with less motion. */
    private static final int BEFORE_CARDS = 14;
    private static final int BEFORE_CARDS_STILL = 4;

    private final Services services;
    private final Run run;
    private final Scenario.Script script;
    private final GameRenderer renderer;
    private final RunAudio audio;
    private final BuildMode build;
    private final Hud hud;
    private TextureRegion picture;
    /** A menu of ours holds the run. */
    private boolean halted;
    private boolean lostFocus;
    private BiPredicate<Integer, Integer> revealed = (_, _) -> false;
    private int kept;
    private final Pace pace = new Pace();
    private int sinceEnd;
    private int beforeCards;

    /** @param script plays instead of the person at the keyboard; may be null */
    public PlayScreen(Services services, Run run, Scenario.Script script) {
        this.services = services;
        this.run = run;
        this.script = script;
        renderer = GameRenderer.create(services.sprites(), services.settings());
        services.audio().seed(run.spec().seed());
        audio = new RunAudio(services.audio());
        build = new BuildMode(services, run);
        hud = new Hud(services, run, renderer, audio.captions(), build);
    }

    @Override
    public void tick(InputState in) {
        if (halted) {
            halted = false;
            run.command(new Command.Pause(false));
        }
        if (run.phase().ended()) {
            end(in);
            return;
        }
        if (!run.offer().isEmpty()) {
            build.off();
            // The run waits by itself while there are cards. Nothing here ticks it or gives it a command.
            if (beforeCards < (services.settings().reduceMotion ? BEFORE_CARDS_STILL : BEFORE_CARDS)) {
                beforeCards++;
                watch();
                audio.tick(run);
                return;
            }
            beforeCards = 0;
            // What was pressed before the cards came must not go off after them, a satchel least of all.
            kept = 0;
            services.screens().push(new LevelUpScreen(services, this));
            return;
        }
        beforeCards = 0;
        if (lostFocus) {
            lostFocus = false;
            open(new PauseScreen(services, this));
            return;
        }
        if (keys(in)) {
            return;
        }
        PlayerInput input = script != null ? script.input(run.tick(), run) : hands(in);
        if (renderer.holdsTime() || !pace.due(services.settings().speed())) {
            kept |= input.buttons() & PRESSES;
            return;
        }
        run.tick(new PlayerInput(input.buttons() | kept, input.aimX(), input.aimY()));
        kept = 0;
        drain();
        watch();
        hud.tick();
        audio.tick(run);
    }

    private PlayerInput hands(InputState in) {
        float x = pointerX(in);
        float y = pointerY(in);
        PlayerInput input = in.toPlayer(x, y, run.player().body().onGround, !build.on());
        if (!build.on()) {
            return input;
        }
        build.tick(in, x, y);
        return new PlayerInput(input.buttons() & ~PlayerInput.INTERACT, x, y);
    }

    private float pointerX(InputState in) {
        return renderer.worldX(in.mouseX() / services.canvas().zoom());
    }

    private float pointerY(InputState in) {
        return renderer.worldY(in.mouseY() / services.canvas().zoom());
    }

    /** True if something was opened. */
    private boolean keys(InputState in) {
        if (in.pressed(Action.PAUSE)) {
            if (build.on()) {
                build.toggle();
                return false;
            }
            open(new PauseScreen(services, this));
            return true;
        }
        if (in.pressed(Action.MAP)) {
            open(new MapScreen(services, this, false));
            return true;
        }
        if (in.pressed(Action.BUILD)) {
            build.toggle();
        }
        if (in.pressed(Action.SWAP_UTILITY)) {
            run.command(new Command.SwapUtility());
        }
        if (build.on()) {
            return false;
        }
        weapons(in);
        return in.pressed(Action.INTERACT) && use(run.focus());
    }

    private void weapons(InputState in) {
        List<PlayerView.WeaponView> all = run.player().weapons();
        int now = run.player().weaponSlot();
        int slot = now;
        if (in.pressed(Action.WEAPON_1)) {
            slot = 0;
        } else if (in.pressed(Action.WEAPON_2)) {
            slot = 1;
        } else if (in.wheel() != 0 || in.pressed(Action.NEXT_WEAPON)) {
            slot = 1 - now;
        }
        if (slot != now && slot < all.size() && all.get(slot) != null) {
            run.command(new Command.SelectWeapon(slot));
        }
    }

    /** Opens what E shows here. Everything that has no screen is the simulation's. */
    private boolean use(Prop focus) {
        if (focus == null) {
            return false;
        }
        if (focus.type().startsWith("bld.")) {
            open(new BuildingScreen(services, this, focus.type()));
            return true;
        }
        if (focus.type().equals("prop.board")) {
            open(new BriefingScreen(services, run));
            return true;
        }
        if (focus.type().equals("poi.cache") && focus.prompt() != null) {
            open(new CacheScreen(services, this, focus));
            return true;
        }
        if (!focus.type().equals("prop.gate")) {
            return false;
        }
        for (GateView g : run.gates()) {
            if (!g.id().equals(focus.ref()) || g.dead()) {
                continue;
            }
            if (g.powered()) {
                open(new MapScreen(services, this, true));
                return true;
            }
            if (Conditions.is(run.spec(), Conditions.BROKEN_GATES)) {
                // Nothing to choose here; the simulation says why.
                run.command(new Command.FuelGate(g.id(), "res.coal"));
                return false;
            }
            // Once the Deep is awake no fuel helps: E belongs to the crank.
            if (run.phase() != RunPhase.SURGE && run.phase() != RunPhase.SIEGE) {
                if (run.gateGift()) {
                    // Free, so there is nothing to choose.
                    run.command(new Command.FuelGate(g.id(), "res.iron"));
                    return false;
                }
                open(new GateScreen(services, this, g.id()));
                return true;
            }
        }
        return false;
    }

    /** Holds the run and puts a screen on top. */
    private void open(Screen screen) {
        run.command(new Command.Pause(true));
        // A running simulation takes commands at the start of a tick; a halted one does nothing else in it.
        run.tick(PlayerInput.NONE);
        halted = true;
        drain();
        services.screens().push(screen);
    }

    /** For the screens on top: carries out a decision and shows what comes of it. */
    void command(Command command) {
        run.command(command);
        drain();
    }

    /** Lets effects play on while the run is held. */
    void watch() {
        renderer.tick(run);
    }

    /** Has the player seen this spot? */
    boolean explored(int x, int y) {
        return revealed.test(x, y) || renderer.explored(x, y);
    }

    /** Shows more of the map than has been seen, for scenarios. */
    void reveal(BiPredicate<Integer, Integer> spots) {
        revealed = spots;
    }

    Waypoint waypoint() {
        return hud.waypoint();
    }

    BuildMode buildMode() {
        return build;
    }

    private void drain() {
        run.drain(this::event);
    }

    void event(GameEvent e) {
        renderer.event(e);
        audio.event(e, run);
        hud.event(e);
        services.screens().report(e);
    }

    private void end(InputState in) {
        boolean won = run.phase() == RunPhase.EXTRACTED;
        sinceEnd++;
        boolean look;
        if (won) {
            int feats = hud.celebrateTick();
            look = (sinceEnd <= WIN_SKIP || in.fresh() == 0) && winLasts(sinceEnd, feats);
        } else {
            look = run.phase() == RunPhase.FAILED && sinceEnd <= LAST_LOOK;
        }
        if (look) {
            watch();
            if (won) {
                audio.tick(run);
            }
            return;
        }
        if (won) {
            audio.closeBank();
        }
        services.screens().show(new SummaryScreen(services, SummaryScreen.Outcome.of(run)));
        if (services.saves().unsaved()) {
            unsaved(services, "Your progress is kept while the game is open, but the disk refused it.");
        }
    }

    /** Is a win still looked at after so many ticks, with so many feats to be seen? */
    static boolean winLasts(int ticks, int feats) {
        return ticks <= WIN_LOOK || feats > 0 && ticks <= WIN_LONGEST;
    }

    /** Says that the last save failed, over whatever is open, until it works or the player moves on. */
    static void unsaved(Services services, String text) {
        ConfirmScreen question = new ConfirmScreen(services, "Not saved yet", text, "Try again", "Go on", () -> {
            services.screens().pop();
            if (!services.saves().retry()) {
                services.audio().ui("sfx.ui_deny");
                unsaved(services, "Still refused. Is the disk full, or another copy of the game open? Your progress is kept while this one runs.");
            }
        });
        // Unlike other questions, yes is the safe answer here.
        question.buttons.focus("yes");
        services.screens().push(question);
    }

    @Override
    public boolean ownPointer() {
        return !build.on() && !run.phase().ended();
    }

    @Override
    public void away() {
        lostFocus = script == null && !run.phase().ended();
    }

    @Override
    public void prepare() {
        picture = renderer.draw(run);
    }

    @Override
    public void draw(Canvas c) {
        c.world(picture, 0xffffff);
        if (services.screens().top() == this && !run.phase().ended()) {
            hud.draw(c);
        } else if (run.phase() == RunPhase.FAILED) {
            c.dim(Palette.INK[0], Math.min(0.8f, sinceEnd / (float) LAST_LOOK));
        } else if (run.phase() == RunPhase.EXTRACTED && services.screens().top() == this) {
            // Above the tower, which stands in the middle now.
            c.labelCentered("Contract fulfilled", c.w() / 2f, c.w() < 400 ? 6 : 14, Palette.EMBER[5], 2);
            hud.celebrate(c);
        }
    }

    @Override
    public Run run() {
        return run;
    }

    @Override
    public float worldLeft() {
        return renderer.worldX(0);
    }

    @Override
    public float worldTop() {
        return renderer.worldY(0);
    }

    @Override
    public void dispose() {
        renderer.dispose();
        run.close();
    }
}
