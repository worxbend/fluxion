package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import java.util.List;

/** Asked once, before anything can flash: whether the player wants fewer flashes. */
final class FirstStartScreen extends UiScreen {
    /** Somebody who has been to the settings has answered there. */
    private boolean chosen;

    FirstStartScreen(Services services) {
        super(services);
    }

    @Override
    void layout(int w, int h) {
        Settings s = services.settings();
        int step = h < 220 ? 16 : 18;
        int x = w / 2 - 80;
        int y = top(h) + 26 + lines(w).size() * PixelFont.LINE + 12;
        if (chosen) {
            buttons.text("go", "Go on with these settings", x, y, this::done);
        } else {
            buttons.text("reduce", "Reduce flashes and shaking", x, y, () -> answer(true));
            buttons.text("full", "Play with all effects", x, y += step, () -> answer(false));
        }
        y += step + 5;
        buttons.text("large", s.largeText ? "Text size: large" : "Text size: normal", x, y, () -> s.largeText = !s.largeText);
        buttons.text("captions", "Captions: " + onOff(s.captions), x, y += step, () -> s.captions = !s.captions);
        buttons.text("outline", "Outline enemies: " + onOff(s.outlineEnemies), x, y += step, () -> s.outlineEnemies = !s.outlineEnemies);
        buttons.text("more", "More settings", x, y += step, () -> {
            chosen = true;
            buttons.focus("go");
            services.screens().push(new SettingsScreen(services, "ACCESS"));
        });
    }

    private static String onOff(boolean on) {
        return on ? "on" : "off";
    }

    private static int top(int h) {
        return h < 220 ? 8 : h / 2 - 84;
    }

    private static List<String> lines(int w) {
        return PixelFont.wrap("Explosions, lava and gunfire flash and shake the picture. You can change this later in the settings.",
                Math.min(300, w - 40));
    }

    private void answer(boolean fewer) {
        services.settings().reduceFlashes = fewer;
        services.settings().shake = fewer ? 0.3f : 1;
        done();
    }

    private void done() {
        services.settings().asked = true;
        services.saveSettings();
        services.screens().show(TitleScreen.first(services));
    }

    /** Nobody gets flashing lights by leaving a question open: it stays until it is answered. */
    @Override
    void back() {
        services.audio().ui("sfx.ui_deny");
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 1);
    }

    @Override
    void paint(Canvas c) {
        int y = top(c.h());
        c.textCentered("Before you go down", c.w() / 2f, y, Palette.EMBER[5], 2);
        int row = y + 26;
        for (String line : lines(c.w())) {
            c.textCentered(line, c.w() / 2f, row, Palette.BONE[4], 1);
            row += PixelFont.LINE;
        }
    }
}
