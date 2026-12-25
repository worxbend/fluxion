package io.worxbend.lodeember.client.app;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import io.worxbend.lodeember.client.audio.AudioOut;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.client.render.RenderScenarios;
import io.worxbend.lodeember.client.screen.PlayScreen;
import io.worxbend.lodeember.client.screen.UiScenarios;
import io.worxbend.lodeember.client.sprite.Sprites;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import io.worxbend.lodeember.core.util.Registry;

/** The application: one loop, one stack of screens. */
public final class GameApp extends ApplicationAdapter {
    /**
     * @param scenario opens this instead of the title; may be null
     * @param stepped one tick per frame whatever the clock says, for captures
     * @param interactive the person or tool at the controls plays a scenario instead of its script
     */
    public record Options(SaveStore saves, Scenario scenario, long seed, boolean stepped, boolean interactive) {}

    private final Options options;
    private final FixedStep clock = new FixedStep();
    private final Bindings bindings = new Bindings();
    private final InputState input = new InputState(bindings);
    private Services services;

    public GameApp(Options options) {
        this.options = options;
    }

    /** Core scenarios plus those that need the client. */
    public static Registry<Scenario> scenarios() {
        Registry<Scenario> all = Scenarios.all();
        RenderScenarios.register(all);
        UiScenarios.register(all);
        return all;
    }

    @Override
    public void create() {
        services = new Services(new Canvas(), new Sprites(), AudioOut.silent(), new Settings(), bindings, options.saves(),
                new Navigator());
        Gdx.input.setInputProcessor(input);
        Gdx.input.setCatchKey(com.badlogic.gdx.Input.Keys.TAB, true);
        Scenario s = options.scenario();
        if (s != null && s.screen() == null) {
            services.screens().show(new PlayScreen(services, s.start(options.seed()), options.interactive() ? null : s.script()));
        } else {
            services.screens().show(UiScenarios.open(s == null ? "title" : s.screen(), services, s, options.seed()));
        }
    }

    @Override
    public void render() {
        poll();
        advance(options.stepped() ? 1 : clock.advance(Gdx.graphics.getDeltaTime()));
        draw();
    }

    /** Reads the pointer. Part of {@link #render}, as are the next two; the control mode calls them one by one. */
    public void poll() {
        input.poll(services.canvas());
    }

    /** Runs this many ticks now, whatever the clock says. */
    public void advance(int ticks) {
        for (int i = 0; i < ticks; i++) {
            services.screens().tick(input);
            services.audio().tick();
            input.endTick();
        }
    }

    /** Draws the current state without advancing it. */
    public void draw() {
        services.screens().draw(services.canvas());
        services.canvas().present();
    }

    /** The open screens, for tools that look at the game from outside. */
    public Navigator screens() {
        return services.screens();
    }

    /** For captures: presses a key as if by hand. */
    public InputState input() {
        return input;
    }

    @Override
    public void pause() {
        input.releaseAll();
    }

    @Override
    public void dispose() {
        services.screens().closeAll();
        services.audio().dispose();
        services.sprites().dispose();
        services.canvas().dispose();
    }
}
