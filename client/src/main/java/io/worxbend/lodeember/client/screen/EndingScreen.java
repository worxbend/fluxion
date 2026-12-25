package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.util.Rng;

/** After the Mother Furnace fell at Hazard 3: a quiet card, embers going out over cold rock. */
final class EndingScreen extends UiScreen {
    private static final String[] TEXT = {
            "The Mother Furnace is cold.",
            "For the first time in a hundred years the mountain is silent, and the snow stays on it.",
            "The guild has nothing left to teach you. The mountain still has ore."};

    private final long ticks;

    EndingScreen(Services services, long ticks) {
        super(services);
        this.ticks = ticks;
        services.audio().music("mus.title", 2);
    }

    @Override
    void layout(int w, int h) {
        if (age > 60) {
            buttons.text("title", "Thank you for playing", w / 2 - PixelFont.width("Thank you for playing") / 2, h - 30, this::back);
        }
    }

    @Override
    void back() {
        services.screens().show(new TitleScreen(services));
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 1);
        int w = c.w();
        int h = c.h();
        for (int i = 0; i < 24; i++) {
            c.fill(0, h - 24 + i, w + 1, 1, Palette.EMBER[1], i / 40f);
        }
        long t = services.settings().reduceMotion ? 0 : age;
        for (int i = 0; i < 70; i++) {
            long r = Rng.mix(i * 31L + 7);
            float life = 240 + (r & 255);
            float at = ((t + (r >> 8 & 511)) % life) / life;
            float x = (r >> 20 & 1023) / 1023f * w + (float) Math.sin(at * 9 + i) * 7;
            float y = h + 4 - at * h * 0.9f;
            c.fill(x, y, 1, 1, at < 0.3f ? Palette.EMBER[6] : at < 0.6f ? Palette.EMBER[4] : Palette.EMBER[2], 1 - at);
        }
    }

    @Override
    void paint(Canvas c) {
        int y = c.h() / 2 - 60;
        for (int i = 0; i < TEXT.length; i++) {
            float seen = Math.clamp((age - 20 - i * 50) / 40f, 0, 1);
            for (String line : PixelFont.wrap(TEXT[i], Math.min(300, c.w() - 30))) {
                if (seen > 0) {
                    c.textCentered(line, c.w() / 2f, y, Palette.mix(Palette.INK[0], i == 0 ? Palette.EMBER[5] : Palette.BONE[4], seen), 1);
                }
                y += 13;
            }
            y += 10;
        }
        c.textCentered("Hazard 3, " + Texts.clock(ticks / 60f), c.w() / 2f, y + 4, Palette.BRASS[4], 1);
    }
}
