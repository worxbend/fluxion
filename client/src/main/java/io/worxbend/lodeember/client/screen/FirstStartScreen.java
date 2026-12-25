package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;

/** Asked once, before anything can flash: whether the player wants fewer flashes. */
final class FirstStartScreen extends UiScreen {
    FirstStartScreen(Services services) {
        super(services);
    }

    @Override
    void layout(int w, int h) {
        int y = h / 2 + 12;
        buttons.text("reduce", "Reduce flashes and shaking", w / 2 - 80, y, () -> answer(true));
        buttons.text("full", "Play with all effects", w / 2 - 80, y + 18, () -> answer(false));
        buttons.text("large", services.settings().largeText ? "Text size: large" : "Text size: normal", w / 2 - 80, y + 36,
                () -> services.settings().largeText = !services.settings().largeText);
    }

    private void answer(boolean fewer) {
        services.settings().reduceFlashes = fewer;
        services.settings().shake = fewer ? 0.3f : 1;
        services.settings().asked = true;
        services.saveSettings();
        services.screens().show(TitleScreen.first(services));
    }

    @Override
    void back() {
        answer(false);
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 1);
    }

    @Override
    void paint(Canvas c) {
        int y = c.h() / 2 - 60;
        c.textCentered("Before you go down", c.w() / 2f, y, Palette.EMBER[5], 2);
        int row = y + 26;
        for (String line : PixelFont.wrap("Explosions, lava and gunfire flash and shake the picture. You can change this later in the settings.",
                Math.min(300, c.w() - 40))) {
            c.textCentered(line, c.w() / 2f, row, Palette.BONE[4], 1);
            row += PixelFont.LINE;
        }
    }
}
