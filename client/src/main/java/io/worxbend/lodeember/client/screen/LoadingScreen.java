package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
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
            "Molten gold pays double, if you can catch it.",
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
    /** The first time there is something to read, and the run waits for the reader. */
    private final boolean briefing;
    private boolean read;

    private static final Glyph[] BRIEF_GLYPHS = {Glyph.VEIN, Glyph.HOME, Glyph.CHECK, Glyph.SEAL};
    private static final String[] BRIEF = {
            "Dig for ore. The mountain is new every time.",
            "Carry it home. What is in your bag is lost if you die.",
            "Build up the base. That stays, whatever happens.",
            "Fill the quota, then get out before the lava gets you."};

    public LoadingScreen(Services services, RunSpec spec, Profile profile) {
        this(services, spec, profile, new LayeredWorldGen());
    }

    LoadingScreen(Services services, RunSpec spec, Profile profile, WorldGen gen) {
        this.services = services;
        this.spec = spec;
        this.profile = profile;
        briefing = spec.firstRun() && profile.runs() == 0;
        RunSetup setup = new RunSetup(spec, profile, services.saves(), gen, services.settings().damage());
        run = CompletableFuture.supplyAsync(() -> Expedition.start(setup, p -> progress = p));
        services.audio().music("mus.title", 0);
    }

    @Override
    public void tick(InputState in) {
        shown += ((float) progress - shown) * 0.2f;
        read |= in.pressed(Action.CONFIRM) || in.clicked();
        if (!run.isDone() || briefing && !run.isCompletedExceptionally() && !read) {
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
        if (briefing) {
            brief(c, middle, y);
            return;
        }
        c.textCentered("Digging out a mountain", middle, y - 26, Palette.BONE[5], 2);
        c.textCentered(ContractTypes.ALL.get(spec.contractId()).name() + ", seed " + spec.seed(), middle, y - 4, Palette.BONE[3], 1);
        int row = y + 10;
        if (spec.condition() != null) {
            c.textCentered(PixelFont.fit(ContractCard.about(spec), c.w() - 16), middle, row, Palette.EMBER[5], 1);
            row += 16;
        }
        c.bar(middle - 70, row, 140, 3, shown, Palette.EMBER);
        row += 20;
        for (String line : PixelFont.wrap(TIPS[(int) Long.remainderUnsigned(spec.seed(), TIPS.length)], c.w() - 40)) {
            c.textCentered(line, middle, row, Palette.BRASS[4], 1);
            row += PixelFont.LINE;
        }
    }

    private void brief(Canvas c, float middle, int y) {
        c.textCentered("Your first shift", middle, y - 74, Palette.EMBER[5], 2);
        int w = Math.min(300, c.w() - 30);
        int left = Math.round(middle - w / 2f);
        int row = y - 44;
        for (int i = 0; i < BRIEF.length; i++) {
            c.glyph(BRIEF_GLYPHS[i], left, row);
            for (String line : PixelFont.wrap(BRIEF[i], w - 18)) {
                c.text(line, left + 18, row, Palette.BONE[4]);
                row += PixelFont.LINE;
            }
            row += 5;
        }
        c.textCentered("A guide in the top right corner leads you through", middle, row + 4, Palette.BRASS[4], 1);
        if (run.isDone()) {
            Rich.centered(c, services.bindings(), "{CONFIRM} or click to go down", middle, row + 24, Palette.BONE[5]);
        } else {
            c.bar(middle - 70, row + 27, 140, 3, shown, Palette.EMBER);
        }
    }

    @Override
    public void dispose() {
        if (!handedOver) {
            run.thenAccept(Expedition::close);
        }
    }
}
