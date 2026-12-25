package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Gdx;
import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.meta.Profile;
import java.util.List;

/** Baseline title: name and menu on a dark ground. */
public final class TitleScreen implements Screen {
    private final Menu menu;

    public TitleScreen(Services services) {
        menu = new Menu(40, 130, List.of(
                new Menu.Item("Play", () -> {
                    Profile profile = services.saves().load().profile();
                    services.screens().show(new ContractsScreen(services, profile));
                }),
                new Menu.Item("Quit", () -> Gdx.app.exit())));
    }

    @Override
    public void tick(InputState in) {
        menu.tick(in);
    }

    @Override
    public void draw(Canvas c) {
        for (int band = 0; band < 9; band++) {
            c.fill(0, band * 30, Canvas.W, 30, Palette.mix(Palette.INK[2], Palette.EMBER[0], band / 8f), 1);
        }
        c.textCentered("Lode & Ember", Canvas.W / 2f, 56, Palette.EMBER[5], 3);
        menu.draw(c);
    }
}
