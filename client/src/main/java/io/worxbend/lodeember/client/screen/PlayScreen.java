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
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.scenario.Scenario;

/** Drives a run and shows it with the HUD on top. */
public final class PlayScreen implements Screen {
    private final Services services;
    private final Run run;
    private final Scenario.Script script;
    private final GameRenderer renderer;
    private final RunAudio audio;
    private final Hud hud;
    private TextureRegion picture;

    /** @param script plays instead of the person at the keyboard; may be null */
    public PlayScreen(Services services, Run run, Scenario.Script script) {
        this.services = services;
        this.run = run;
        this.script = script;
        renderer = GameRenderer.create(services.sprites(), services.settings());
        audio = new RunAudio(services.audio());
        hud = new Hud(run);
    }

    @Override
    public void tick(InputState in) {
        if (in.pressed(Action.PAUSE)) {
            run.command(new Command.Pause(true));
            services.screens().push(new PauseScreen(services, run));
            return;
        }
        if (in.pressed(Action.WEAPON_1)) {
            run.command(new Command.SelectWeapon(0));
        }
        if (in.pressed(Action.WEAPON_2)) {
            run.command(new Command.SelectWeapon(1));
        }
        if (renderer.holdsTime()) {
            return;
        }
        PlayerInput input = script != null ? script.input(run.tick(), run)
                : in.toPlayer(renderer.worldX(in.mouseX()), renderer.worldY(in.mouseY()));
        run.tick(input);
        run.drain(e -> {
            renderer.event(e);
            audio.event(e, run);
            hud.event(e);
            services.screens().report(e);
        });
        renderer.tick(run);
        audio.tick(run);
        if (run.phase().ended()) {
            services.screens().show(new SummaryScreen(services, run.phase(), run.spec(), run.summary()));
        }
    }

    @Override
    public void prepare() {
        picture = renderer.draw(run);
    }

    @Override
    public void draw(Canvas c) {
        c.image(picture, 0, 0);
        hud.draw(c);
        reticle(c, run.player().aimX() - renderer.worldX(0), run.player().aimY() - renderer.worldY(0));
    }

    private static void reticle(Canvas c, float aimX, float aimY) {
        int x = Math.round(aimX);
        int y = Math.round(aimY);
        c.fill(x, y, 1, 1, Palette.BONE[5], 1);
        c.fill(x - 7, y, 4, 1, Palette.BONE[4], 1);
        c.fill(x + 4, y, 4, 1, Palette.BONE[4], 1);
        c.fill(x, y - 7, 1, 4, Palette.BONE[4], 1);
        c.fill(x, y + 4, 1, 4, Palette.BONE[4], 1);
    }

    @Override
    public RunView run() {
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
