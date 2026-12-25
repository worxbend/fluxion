package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.LayeredWorldGen;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import java.util.concurrent.CompletableFuture;

/** Generates the world on another thread, then starts playing. */
public final class LoadingScreen implements Screen {
    private final Services services;
    private final CompletableFuture<Expedition> run;
    private volatile double progress;
    private boolean handedOver;

    public LoadingScreen(Services services, RunSpec spec, Profile profile) {
        this.services = services;
        RunSetup setup = new RunSetup(spec, profile, services.saves(), new LayeredWorldGen());
        run = CompletableFuture.supplyAsync(() -> Expedition.start(setup, p -> progress = p));
    }

    @Override
    public void tick(InputState in) {
        if (run.isDone()) {
            handedOver = true;
            services.screens().show(new PlayScreen(services, run.join(), null));
        }
    }

    @Override
    public void draw(Canvas c) {
        c.fill(0, 0, Canvas.W, Canvas.H, Palette.INK[0], 1);
        c.textCentered("Digging out a mountain", Canvas.W / 2f, 120, Palette.BONE[4], 1);
        c.bar(170, 138, 140, 3, (float) progress, Palette.EMBER);
    }

    @Override
    public void dispose() {
        if (!handedOver) {
            run.thenAccept(Expedition::close);
        }
    }
}
