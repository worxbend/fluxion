package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Run;
import java.util.List;

/** Baseline pause menu. */
public final class PauseScreen implements Screen {
    private final Services services;
    private final Run run;
    private final Menu menu;

    public PauseScreen(Services services, Run run) {
        this.services = services;
        this.run = run;
        menu = new Menu(40, 110, List.of(
                new Menu.Item("Resume", this::resume),
                new Menu.Item("Leave expedition", () -> {
                    run.command(new Command.Abandon());
                    resume();
                })));
    }

    private void resume() {
        run.command(new Command.Pause(false));
        services.screens().pop();
    }

    @Override
    public void tick(InputState in) {
        if (in.pressed(Action.PAUSE)) {
            resume();
            return;
        }
        menu.tick(in);
    }

    @Override
    public void draw(Canvas c) {
        c.fill(0, 0, Canvas.W, Canvas.H, Palette.INK[0], 0.6f);
        c.text("Paused", 40, 70, Palette.BONE[5], 2);
        menu.draw(c);
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
