package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.LayeredWorldGen;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.util.Rng;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Generates the world on another thread, then starts playing. */
public final class LoadingScreen implements Screen {
    private static final String[] TIPS = {
            "Water makes blastspar harmless for ten seconds. That is long enough.",
            "Molten gold pays half again, if you can catch it.",
            "Loot in the bag is a promise. Loot in the Vault is yours.",
            "Cranking a gate is free. It is also loud.",
            "Ember cools under water. So does the Mother Furnace.",
            "A coal vein burns for half a minute. Melt something on it.",
            "Quartz stops borers. Stand on it.",
            "Iron conducts. So do you, when you are wet.",
            "The Deep wakes when the work is done, not before. Pack first."};

    private final Services services;
    private final RunSpec spec;
    private final Profile profile;
    private final CompletableFuture<Expedition> run;
    private volatile double progress;
    private boolean handedOver;
    private float shown;

    public LoadingScreen(Services services, RunSpec spec, Profile profile) {
        this(services, spec, profile, new LayeredWorldGen());
    }

    LoadingScreen(Services services, RunSpec spec, Profile profile, WorldGen gen) {
        this.services = services;
        this.spec = spec;
        this.profile = profile;
        RunSetup setup = new RunSetup(spec, profile, services.saves(), gen);
        run = CompletableFuture.supplyAsync(() -> Expedition.start(setup, p -> progress = p));
        services.audio().music("mus.title", 0);
    }

    @Override
    public void tick(InputState in) {
        shown += ((float) progress - shown) * 0.2f;
        if (!run.isDone()) {
            return;
        }
        handedOver = true;
        try {
            services.screens().show(new PlayScreen(services, run.join(), null));
        } catch (CompletionException e) {
            services.screens().show(new ErrorScreen(services, "The mountain fell in", "World " + spec.seed()
                    + " could not be made. Nothing of yours is lost.", e,
                    // Any other seed will do.
                    () -> services.screens().show(new LoadingScreen(services, spec.withSeed(Rng.mix(spec.seed())), profile))));
        }
    }

    @Override
    public void draw(Canvas c) {
        c.dim(Palette.INK[0], 1);
        float middle = c.w() / 2f;
        int y = c.h() / 2;
        c.textCentered("Digging out a mountain", middle, y - 26, Palette.BONE[5], 2);
        c.textCentered(ContractTypes.ALL.get(spec.contractId()).name() + ", seed " + spec.seed(), middle, y - 4, Palette.BONE[3], 1);
        c.bar(middle - 70, y + 10, 140, 3, shown, Palette.EMBER);
        int row = y + 30;
        for (String line : PixelFont.wrap(TIPS[(int) Long.remainderUnsigned(spec.seed(), TIPS.length)], c.w() - 40)) {
            c.textCentered(line, middle, row, Palette.BRASS[4], 1);
            row += PixelFont.LINE;
        }
    }

    @Override
    public void dispose() {
        if (!handedOver) {
            run.thenAccept(Expedition::close);
        }
    }
}
