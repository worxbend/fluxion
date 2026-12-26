package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.meta.Commissions;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Menu on the left, what this run has made of the player on the right. */
public final class PauseScreen extends UiScreen {
    private final PlayScreen play;
    private final Run run;
    private final List<FeatView> feats;

    PauseScreen(Services services, PlayScreen play) {
        super(services);
        this.play = play;
        run = play.run();
        feats = run.feats();
    }

    @Override
    void layout(int w, int h) {
        int x = w * 40 / Canvas.W;
        // Seven rows have to fit below the title, with large text too.
        boolean compact = w < 400;
        int row = compact ? 14 : 16;
        int y = h * 70 / Canvas.H + (compact ? 36 : 40);
        buttons.text("resume", "Resume", x, y, this::back);
        buttons.text("map", "Map", x, y + row, () -> services.screens().push(new MapScreen(services, play, false)));
        buttons.text("feats", FeatsScreen.title(feats), x, y + 2 * row, () -> services.screens().push(new FeatsScreen(services, feats)));
        buttons.text("handbook", "How to play", x, y + 3 * row, () -> services.screens().push(new HandbookScreen(services, false)));
        buttons.text("settings", "Settings", x, y + 4 * row, () -> services.screens().push(new SettingsScreen(services)));
        buttons.text("leave", "Leave the expedition", x, y + 5 * row, () -> ask("Leave now?", "Leave", () -> {
            run.command(new Command.Abandon());
            services.screens().pop();
            services.screens().pop();
        }));
        buttons.text("title", "Quit to the title", x, y + 6 * row, () -> ask("Quit now?", "Quit", () -> {
            run.command(new Command.Abandon());
            services.screens().show(new TitleScreen(services));
        }));
    }

    private void ask(String title, String yes, Runnable action) {
        services.screens().push(new ConfirmScreen(services, title, loss(run), yes, action));
    }

    /** Exactly what leaving costs right now. */
    static String loss(Run run) {
        boolean home = run.layout().inBase(run.player().body().centerX(), run.player().body().footY());
        int units = run.bag().contents().values().stream().mapToInt(Integer::intValue).sum();
        String crate = home || run.crate().isEmpty() ? "" : " and the sealed crate: " + run.crate().entrySet().stream()
                .map(e -> e.getValue() + " " + Resources.ALL.get(e.getKey()).name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
        String bag = units == 0 && !crate.isEmpty() ? "You lose" + crate.substring(4) + "." : units == 0 ? "Your bag is empty." : home ? "Your bag is banked first: " + units + " units."
                : "You lose the " + units + " units in your bag" + crate + ".";
        return "The contract fails and pays nothing. " + bag + " What is in the Vault, and all you have built, stays.";
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.6f);
    }

    @Override
    void paint(Canvas c) {
        int x = c.w() * 40 / Canvas.W;
        int up = c.h() * 70 / Canvas.H;
        c.panel(x - 12, up - 8, PixelFont.width("Leave the expedition") + 26, Math.min(166, c.h() - up + 6));
        c.text("Paused", x, c.h() * 70 / Canvas.H, Palette.EMBER[5], 2);
        c.text(PixelFont.fit(run.mission().title(), PixelFont.width("Leave the expedition") + 6), x, up + 20, Palette.BONE[3]);
        List<UpgradeDef> owned = Upgrades.ALL.all().stream().filter(u -> run.stats().rank(u.id()) > 0).toList();
        int w = Math.min(214, c.w() / 2 - 10);
        int left = c.w() - w - 14;
        int columns = owned.size() > 9 || c.h() < 220 && owned.size() > 5 ? 2 : 1;
        int rows = (owned.size() + columns - 1) / columns;
        int h = Math.max(1, rows) * 20 + 26;
        // What the guild would like stands below the upgrades, if there is room.
        List<CommissionView> jobs = run.commissions();
        List<List<String>> tasks = jobs.stream().map(j -> PixelFont.wrap(Commissions.ALL.get(j.id()).about(), w - 46)).toList();
        int tall = tasks.stream().mapToInt(t -> t.size() * 10 + 2).sum() + 10;
        int below = jobs.isEmpty() || h + tall + 24 > c.h() ? 0 : tall + 4;
        int top = Math.max(10, (c.h() - h - below) / 2);
        if (below > 0) {
            c.panel(left, top + h + 4, w, tall);
            int y = top + h + 10;
            for (int i = 0; i < jobs.size(); i++) {
                CommissionView j = jobs.get(i);
                int rgb = j.finished() ? Palette.FUNGUS[4] : Palette.BONE[4];
                c.textRight(j.finished() ? "Done" : j.target() > 1 ? j.done() + "/" + j.target() : "", left + w - 8, y, rgb);
                for (String line : tasks.get(i)) {
                    c.text(line, left + 8, y, rgb);
                    y += 10;
                }
                y += 2;
            }
        }
        c.panel(left, top, w, h);
        c.text("Level " + run.level(), left + 8, top + 8, Palette.BRASS[4]);
        c.textRight("Seed " + run.spec().seed(), left + w - 8, top + 8, Palette.BONE[3]);
        if (owned.isEmpty()) {
            c.text("No upgrades yet", left + 8, top + 26, Palette.BONE[3]);
        }
        int cell = (w - 12) / columns;
        for (int i = 0; i < owned.size(); i++) {
            UpgradeDef u = owned.get(i);
            int ux = left + 8 + i / rows * cell;
            int uy = top + 23 + i % rows * 20;
            c.image(services.sprites().icon(u.id()), ux, uy);
            int rank = run.stats().rank(u.id());
            String name = u.name() + (u.ranks() > 1 && rank < 99 ? " " + rank : "");
            c.text(PixelFont.fit(name, cell - 24), ux + 20, uy + (columns == 1 ? 0 : 5), LevelUpScreen.color(u.rarity()));
            if (columns == 1) {
                c.text(PixelFont.fit(u.about(), cell - 24), ux + 20, uy + 9, Palette.BONE[3]);
            }
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
