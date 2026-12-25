package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunSummary;

/** Baseline end of a run: how it ended and the seed. */
public final class SummaryScreen implements Screen {
    private final Services services;
    private final RunPhase end;
    private final RunSpec spec;
    private final RunSummary summary;

    public SummaryScreen(Services services, RunPhase end, RunSpec spec, RunSummary summary) {
        this.services = services;
        this.end = end;
        this.spec = spec;
        this.summary = summary;
    }

    @Override
    public void tick(InputState in) {
        if (in.pressed(Action.CONFIRM) || in.clicked()) {
            services.screens().show(new TitleScreen(services));
        }
    }

    @Override
    public void draw(Canvas c) {
        c.fill(0, 0, Canvas.W, Canvas.H, Palette.INK[1], 1);
        String title = switch (end) {
            case EXTRACTED -> "Extracted";
            case FAILED -> "Lost in the deep";
            default -> "Expedition left";
        };
        c.textCentered(title, Canvas.W / 2f, 90, Palette.EMBER[5], 2);
        c.textCentered("Seed " + spec.seed(), Canvas.W / 2f, 124, Palette.BONE[3], 1);
        c.textCentered(summary.kills() + " kills, " + summary.banked() + " units banked", Canvas.W / 2f, 140, Palette.BONE[3], 1);
        c.textCentered("Press Enter", Canvas.W / 2f, 200, Palette.BONE[4], 1);
    }
}
