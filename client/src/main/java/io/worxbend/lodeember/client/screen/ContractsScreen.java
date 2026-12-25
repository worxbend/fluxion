package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.ContractBoard;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.ArrayList;
import java.util.List;

/** Baseline contract board: a plain list. */
public final class ContractsScreen implements Screen {
    private final Services services;
    private final Menu menu;

    public ContractsScreen(Services services, Profile profile) {
        this.services = services;
        List<Menu.Item> items = new ArrayList<>();
        for (RunSpec s : ContractBoard.offers(profile, 0)) {
            String text = ContractTypes.ALL.get(s.contractId()).name() + ": " + s.target() + " "
                    + Resources.ALL.get(s.resourceId()).name();
            items.add(new Menu.Item(text, () -> services.screens().show(new LoadingScreen(services, s, profile))));
        }
        menu = new Menu(40, 80, items);
    }

    @Override
    public void tick(InputState in) {
        if (in.pressed(Action.PAUSE)) {
            services.screens().show(new TitleScreen(services));
            return;
        }
        menu.tick(in);
    }

    @Override
    public void draw(Canvas c) {
        c.fill(0, 0, Canvas.W, Canvas.H, Palette.INK[1], 1);
        c.text("Contracts", 40, 40, Palette.EMBER[5], 2);
        menu.draw(c);
    }
}
