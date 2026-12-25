package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import java.util.List;

/** Three cards, one choice. Rarity shows in the frame and in the number of marked corners. */
final class LevelUpScreen extends UiScreen {
    /** Input is ignored this long, so that nobody picks a card while still shooting. */
    static final int DEAF = 15;

    private final PlayScreen play;
    private List<Card> shown = List.of();

    LevelUpScreen(Services services, PlayScreen play) {
        super(services);
        this.play = play;
        buttons.focus("card.1");
    }

    static int color(UpgradeDef.Rarity rarity) {
        return switch (rarity) {
            case COMMON -> Palette.STEEL[5];
            case RARE -> Palette.BRASS[4];
            case EPIC -> Palette.EMBER[5];
        };
    }

    private static String word(UpgradeDef.Rarity rarity) {
        return switch (rarity) {
            case COMMON -> "Common";
            case RARE -> "Rare";
            case EPIC -> "Epic";
        };
    }

    @Override
    void layout(int w, int h) {
        shown = play.run().offer();
        boolean compact = w < 400;
        int cardW = compact ? (w - 28) / 3 : 124;
        int cardH = compact ? h - 66 : 150;
        int gap = compact ? 6 : 12;
        int x = (w - shown.size() * cardW - (shown.size() - 1) * gap) / 2;
        int y = compact ? 34 : 60;
        for (int i = 0; i < shown.size(); i++) {
            int n = i;
            Card card = shown.get(i);
            buttons.add("card." + i, x + i * (cardW + gap), y, cardW, cardH, () -> pick(n)).plain()
                    .paint((c, bx, by, on) -> card(c, card, n + 1, bx, by, cardW, cardH, on));
        }
        int left = play.run().rerollsLeft();
        String text = "{REROLL} Reroll, " + left + " left";
        int width = Rich.width(services.bindings(), text) + 12;
        buttons.add("reroll", (w - width) / 2, y + cardH + 11, width, 16, this::reroll).enabled(left > 0).paint((c, bx, by, on) ->
                Rich.draw(c, services.bindings(), text, bx + 6, by + 4, left == 0 ? Palette.BONE[2] : on ? Palette.BONE[5] : Palette.BONE[4]));
    }

    @Override
    public void tick(InputState in) {
        if (age < DEAF) {
            age++;
            in.spend();
            return;
        }
        super.tick(in);
    }

    @Override
    void update(InputState in) {
        int n = in.digit();
        if (n > 0 && n <= shown.size()) {
            pick(n - 1);
        } else if (in.pressed(Action.REROLL)) {
            buttons.press("reroll");
        }
    }

    private void pick(int index) {
        play.command(new Command.PickCard(index));
        if (play.run().offer().isEmpty()) {
            services.screens().pop();
        } else {
            // Another level was waiting.
            age = 0;
        }
    }

    private void reroll() {
        play.command(new Command.RerollCards());
        age = DEAF - 6;
    }

    /** There is no way around choosing. */
    @Override
    void back() {
        services.audio().ui("sfx.ui_deny");
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.SLATE[1], 0.35f);
        c.dim(Palette.INK[0], 0.45f);
    }

    @Override
    void paint(Canvas c) {
        c.labelCentered("Level " + play.run().level(), c.w() / 2f, c.w() < 400 ? 8 : 26, Palette.EMBER[5], 2);
    }

    private void card(Canvas c, Card card, int number, float x, float y, int w, int h, boolean on) {
        UpgradeDef u = Upgrades.ALL.get(card.upgradeId());
        int frame = color(u.rarity());
        c.fill(x + 3, y + 3, w, h, Palette.INK[0], 0.6f);
        c.fill(x, y, w, h, on ? Palette.INK[3] : Palette.INK[2], 1);
        c.frame(x, y, w, h, Palette.mix(frame, Palette.INK[0], 0.45f));
        c.fill(x, y, w, 1, frame, 1);
        // Rarity without colour: no corner, one, or two.
        if (u.rarity() != UpgradeDef.Rarity.COMMON) {
            corner(c, x + 2, y + 2, 1, frame);
        }
        if (u.rarity() == UpgradeDef.Rarity.EPIC) {
            corner(c, x + w - 3, y + 2, -1, frame);
        }
        if (on) {
            c.focus(x, y, w, h);
        }
        boolean roomy = h >= 130;
        float middle = x + w / 2f;
        float row = y + (roomy ? 14 : 7);
        float size = 32;
        c.fill(middle - 19, row - 3, 38, 38, Palette.INK[1], 1);
        c.frame(middle - 19, row - 3, 38, 38, Palette.mix(frame, Palette.INK[0], 0.6f));
        TextureRegion icon = services.sprites().icon(u.id());
        float iw = icon.getRegionWidth() * size / 16;
        float ih = icon.getRegionHeight() * size / 16;
        c.image(icon, middle - iw / 2, row + (size - ih) / 2, iw, ih, 0xffffff, 1);
        row += roomy ? 44 : 40;
        c.textCentered(PixelFont.fit(u.name(), w - 6), middle, row, Palette.BONE[5], 1);
        row += roomy ? 11 : 10;
        if (roomy) {
            c.textCentered(word(u.rarity()), middle, row, frame, 1);
            row += 15;
        }
        for (String line : PixelFont.wrap(u.about(), w - 12)) {
            c.textCentered(line, middle, row, Palette.BONE[4], 1);
            row += roomy ? PixelFont.LINE : 9;
        }
        if (u.ranks() > 1 && u.ranks() < 10) {
            float px = middle - u.ranks() * 4;
            for (int i = 0; i < u.ranks(); i++) {
                c.fill(px + i * 8, y + h - 12, 6, 5, i < card.rank() ? frame : Palette.INK[0], 1);
            }
        }
        Rich.cap(c, Keys.NUM_0 + number, x + 4, y + h - 14);
    }

    private static void corner(Canvas c, float x, float y, int side, int rgb) {
        for (int i = 0; i < 6; i++) {
            c.fill(side > 0 ? x : x - 5 + i, y + i, 6 - i, 1, rgb, 1);
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
