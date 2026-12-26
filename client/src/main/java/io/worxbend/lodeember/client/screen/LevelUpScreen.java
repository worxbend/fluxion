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

/**
 * Three cards, one choice, and what has been taken so far. Rarity shows in frame, background and the number of marked
 * corners.
 */
final class LevelUpScreen extends UiScreen {
    /** Input is ignored this long, so that nobody picks a card while still shooting. */
    static final int DEAF = 15;
    /** Ticks from one card to the next, for one to arrive, and px it comes from below. */
    private static final int NEXT_CARD = 5;
    private static final int ARRIVE = 8;
    private static final int RISE = 14;
    /** Ticks a light takes around the frame of a rare card. */
    private static final int ROUND = 36;
    /** Half tones of the cards as they arrive. */
    private static final int[] NOTES = {0, 3, 7, 10, 12};
    /** The key after those of the three cards. */
    private static final int SKIP_KEY = Keys.NUM_4;

    private final PlayScreen play;
    private List<Card> shown = List.of();
    /** Top of the row of cards already taken. */
    private int ownedY;
    /** Ticks since this hand was dealt. */
    private int dealt;
    /** Cards that have made their sound. */
    private int told;
    /** A new hand in place of another lies there at once. */
    private boolean again;

    LevelUpScreen(Services services, PlayScreen play) {
        super(services);
        this.play = play;
        buttons.focus("card.1");
    }

    static int color(UpgradeDef.Rarity rarity) {
        return switch (rarity) {
            case COMMON -> Palette.STEEL[5];
            case RARE -> Palette.RIME[3];
            case EPIC -> Palette.EMBER[5];
        };
    }

    /** Behind the text: grey, night blue, ember dark. */
    private static int ground(UpgradeDef.Rarity rarity, boolean on) {
        return switch (rarity) {
            case COMMON -> on ? Palette.INK[3] : Palette.INK[2];
            case RARE -> on ? Palette.RIME[1] : Palette.RIME[0];
            case EPIC -> Palette.mix(Palette.EMBER[0], Palette.EMBER[1], on ? 0.8f : 0.2f);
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
        int cardH = compact ? h - 78 : 150;
        int gap = compact ? 6 : 12;
        int x = (w - shown.size() * cardW - (shown.size() - 1) * gap) / 2;
        int y = compact ? 24 : 54;
        for (int i = 0; i < shown.size(); i++) {
            int n = i;
            Card card = shown.get(i);
            buttons.add("card." + i, x + i * (cardW + gap), y, cardW, cardH, () -> pick(n)).plain().paint((c, bx, by, on) -> {
                int since = dealt - arrival(n);
                if (since > -ARRIVE) {
                    float far = since >= 0 ? 0 : since / (float) ARRIVE;
                    float down = Math.round(RISE * far * far);
                    card(c, card, n + 1, bx, by + down, cardW, cardH, on);
                    shine(c, Upgrades.ALL.get(card.upgradeId()).rarity(), since, bx, by + down, cardW, cardH);
                }
            });
        }
        int left = play.run().rerollsLeft();
        String again = "{REROLL} Reroll, " + left + " left";
        String none = "Skip, heals 20";
        int againW = Rich.width(services.bindings(), again) + 12;
        int noneW = Rich.capWidth(SKIP_KEY) + PixelFont.width(none) + 17;
        int row = y + cardH + (compact ? 6 : 9);
        int at = (w - againW - noneW - 10) / 2;
        buttons.add("reroll", at, row, againW, 16, this::reroll).enabled(left > 0).paint((c, bx, by, on) ->
                Rich.draw(c, services.bindings(), again, bx + 6, by + 4, left == 0 ? Palette.BONE[2] : on ? Palette.BONE[5] : Palette.BONE[4]));
        buttons.add("skip", at + againW + 10, row, noneW, 16, this::skip).paint((c, bx, by, on) -> {
            Rich.cap(c, SKIP_KEY, bx + 6, by + 4);
            c.label(none, bx + 11 + Rich.capWidth(SKIP_KEY), by + 4, on ? Palette.BONE[5] : Palette.BONE[4]);
        });
        ownedY = row + (compact ? 21 : 23);
    }

    @Override
    public void tick(InputState in) {
        dealt++;
        arrive();
        if (age < deaf()) {
            age++;
            in.spend();
            return;
        }
        super.tick(in);
    }

    private boolean still() {
        return again || services.settings().reduceMotion;
    }

    /** The tick at which a card has reached its place. */
    private int arrival(int card) {
        return still() ? 0 : NEXT_CARD * card + ARRIVE;
    }

    /** Nobody is asked before the last card can be read. */
    private int deaf() {
        return Math.max(DEAF, arrival(play.run().offer().size() - 1) + 2);
    }

    /** Each card is heard as it comes, the better ones more. */
    private void arrive() {
        List<Card> hand = play.run().offer();
        while (told < hand.size() && dealt >= arrival(told) - ARRIVE / 2) {
            float pitch = (float) Math.pow(2, NOTES[Math.min(told, NOTES.length - 1)] / 12.0);
            services.audio().play("sfx.card_hover", 1, 0, pitch);
            switch (Upgrades.ALL.get(hand.get(told).upgradeId()).rarity()) {
                case COMMON -> { }
                case RARE -> services.audio().play("sfx.card_rare_show", 1, 0, 1);
                case EPIC -> services.audio().play("sfx.card_epic_show", 1, 0, 1);
            }
            told++;
        }
    }

    private void deal(boolean another) {
        again = another;
        dealt = 0;
        told = 0;
    }

    @Override
    void update(InputState in) {
        int n = in.digit();
        if (n > 0 && n <= shown.size()) {
            pick(n - 1);
        } else if (in.pressed(Action.REROLL)) {
            buttons.press("reroll");
        } else if (n == shown.size() + 1) {
            buttons.press("skip");
        }
    }

    private void pick(int index) {
        play.command(new Command.PickCard(index));
        next();
    }

    private void skip() {
        play.command(new Command.SkipCards());
        next();
    }

    private void next() {
        if (play.run().offer().isEmpty()) {
            services.screens().pop();
        } else {
            // Another level was waiting.
            age = 0;
            deal(false);
            buttons.focus("card.1");
        }
    }

    private void reroll() {
        play.command(new Command.RerollCards());
        deal(true);
        age = deaf() - 6;
        // Back to the cards: the button is spent, and the next key means one of them.
        buttons.focus("card.1");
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
        c.labelCentered(play.run().offerFree() ? "A free card" : "Level " + play.run().level(), c.w() / 2f, c.w() < 400 ? 3 : 24, Palette.EMBER[5], 2);
        owned(c);
    }

    /** The cards taken so far; those the card in question builds on are lit. */
    private void owned(Canvas c) {
        List<UpgradeDef> all = Upgrades.ALL.all().stream().filter(u -> play.run().stats().rank(u.id()) > 0).toList();
        if (all.isEmpty()) {
            c.labelCentered("No cards yet", c.w() / 2f, ownedY + 4, Palette.BONE[3], 1);
            return;
        }
        String focus = buttons.focus();
        int at = focus != null && focus.startsWith("card.") ? Integer.parseInt(focus.substring(5)) : -1;
        UpgradeDef asked = at >= 0 && at < shown.size() ? Upgrades.ALL.get(shown.get(at).upgradeId()) : null;
        int step = Math.min(21, (c.w() - 24) / all.size());
        float x = (c.w() - (all.size() - 1) * step - 16) / 2f;
        for (UpgradeDef u : all) {
            boolean lit = asked != null && CardText.related(asked, u);
            c.fill(x - 1, ownedY - 1, 18, 21, lit ? Palette.BRASS[1] : Palette.INK[1], 0.9f);
            c.frame(x - 1, ownedY - 1, 18, 21, lit ? Palette.BRASS[5] : Palette.mix(color(u.rarity()), Palette.INK[0], 0.6f));
            c.image(services.sprites().icon(u.id()), x, ownedY, 16, 16, 0xffffff, 1);
            int rank = Math.min(5, play.run().stats().rank(u.id()));
            for (int i = 0; i < rank; i++) {
                c.fill(x + 8 - rank * 1.5f + i * 3, ownedY + 17, 2, 2, lit ? Palette.BRASS[6] : Palette.BONE[4], 1);
            }
            x += step;
        }
    }

    private void card(Canvas c, Card card, int number, float x, float y, int w, int h, boolean on) {
        UpgradeDef u = Upgrades.ALL.get(card.upgradeId());
        int frame = color(u.rarity());
        frame(c, u.rarity(), x, y, w, h, on);
        if (on) {
            c.focus(x, y, w, h);
        }
        boolean roomy = h >= 130;
        float middle = x + w / 2f;
        float size = roomy ? 32 : 16;
        float row = y + (roomy ? 13 : 6);
        c.fill(middle - size / 2 - 3, row - 3, size + 6, size + 6, Palette.INK[1], 1);
        c.frame(middle - size / 2 - 3, row - 3, size + 6, size + 6, Palette.mix(frame, Palette.INK[0], 0.6f));
        TextureRegion icon = services.sprites().icon(u.id());
        float iw = icon.getRegionWidth() * size / 16;
        float ih = icon.getRegionHeight() * size / 16;
        c.image(icon, middle - iw / 2, row + (size - ih) / 2, iw, ih, 0xffffff, 1);
        gear(c, u, middle + size / 2 + 6, row + size - 14);
        row += size + (roomy ? 9 : 6);
        c.textCentered(PixelFont.fit(u.name(), w - 6), middle, row, Palette.BONE[5], 1);
        row += roomy ? 11 : 10;
        if (roomy) {
            c.textCentered(word(u.rarity()), middle, row, frame, 1);
            row += 14;
        }
        int step = roomy ? PixelFont.LINE : 9;
        List<CardText.Change> changes = CardText.changes(u, play.run().stats());
        for (CardText.Change n : changes) {
            boolean oneLine = PixelFont.width(n.name() + "  " + n.values()) <= w - 12;
            if (oneLine) {
                float wide = PixelFont.width(n.name() + "  " + n.values());
                c.text(n.name(), middle - wide / 2, row, Palette.BONE[4]);
                c.text(n.values(), middle + wide / 2 - PixelFont.width(n.values()), row, Palette.FUNGUS[5]);
            } else {
                c.textCentered(PixelFont.fit(n.name(), w - 6), middle, row, Palette.BONE[4], 1);
                row += step - 1;
                c.textCentered(PixelFont.fit(n.values(), w - 6), middle, row, Palette.FUNGUS[5], 1);
            }
            row += step + 1;
        }
        String rule = CardText.rule(u);
        if (rule != null) {
            for (String line : PixelFont.wrap(rule, w - 10)) {
                c.textCentered(line, middle, row, Palette.BONE[4], 1);
                row += step;
            }
        }
        if (u.ranks() > 1 && u.ranks() < 10) {
            float px = middle - u.ranks() * 4;
            for (int i = 0; i < u.ranks(); i++) {
                c.fill(px + i * 8, y + h - 12, 6, 5, i < card.rank() ? frame : Palette.INK[0], 1);
            }
        }
        Rich.cap(c, Keys.NUM_0 + number, x + 4, y + h - 14);
    }

    /** The weapon or tool in hand that a card works with. */
    private void gear(Canvas c, UpgradeDef u, float x, float y) {
        for (String item : u.needs().items()) {
            if (play.run().profile().loadout().containsValue(item)) {
                c.fill(x - 1, y - 1, 18, 18, Palette.INK[0], 0.5f);
                c.image(services.sprites().icon(item), x, y, 16, 16, 0xffffff, 1);
                return;
            }
        }
    }

    /** Common: a thin steel line. Rare: cyan on blue, two lines, one corner. Epic: a thick ember band, all corners. */
    private static void frame(Canvas c, UpgradeDef.Rarity rarity, float x, float y, int w, int h, boolean on) {
        int rgb = color(rarity);
        c.fill(x + 3, y + 3, w, h, Palette.INK[0], 0.6f);
        c.fill(x, y, w, h, ground(rarity, on), 1);
        c.frame(x, y, w, h, rarity == UpgradeDef.Rarity.COMMON ? Palette.mix(rgb, Palette.INK[0], 0.45f)
                // Not as bright as the focus, which is ember too.
                : rarity == UpgradeDef.Rarity.EPIC ? Palette.EMBER[3] : rgb);
        if (rarity == UpgradeDef.Rarity.COMMON) {
            return;
        }
        c.frame(x + 2, y + 2, w - 4, h - 4, Palette.mix(rgb, Palette.INK[0], 0.55f));
        if (rarity == UpgradeDef.Rarity.RARE) {
            corner(c, x + 2, y + 2, 1, rgb);
            return;
        }
        c.frame(x + 1, y + 1, w - 2, h - 2, Palette.EMBER[2]);
        c.fill(x + 3, y + 3, w - 6, 3, Palette.EMBER[2], 1);
        corner(c, x + 2, y + 2, 1, rgb);
        corner(c, x + w - 3, y + 2, -1, rgb);
        for (int i = 0; i < 4; i++) {
            c.fill(x + 2, y + h - 3 - i, 4 - i, 1, rgb, 1);
            c.fill(x + w - 6 + i, y + h - 3 - i, 4 - i, 1, rgb, 1);
        }
    }

    /** A rare card has a light running round it once, an epic one embers rising from it. Still, both have a brighter frame. */
    private void shine(Canvas c, UpgradeDef.Rarity rarity, int since, float x, float y, int w, int h) {
        if (rarity == UpgradeDef.Rarity.COMMON || since < 0) {
            return;
        }
        int rgb = rarity == UpgradeDef.Rarity.RARE ? Palette.RIME[5] : Palette.EMBER[6];
        if (services.settings().reduceMotion || services.settings().reduceFlashes) {
            c.frame(x, y, w, h, Palette.mix(color(rarity), rgb, 0.5f));
            return;
        }
        if (rarity == UpgradeDef.Rarity.RARE) {
            if (since < ROUND) {
                float head = since * 2f * (w + h) / ROUND;
                for (int i = 0; i < 40; i++) {
                    float[] at = around(head - i, w, h);
                    c.fill(x + Math.min(at[0], w - 2), y + Math.min(at[1], h - 2), 2, 2, rgb, 1 - i / 40f);
                }
            }
            return;
        }
        for (int i = 0; i < 12; i++) {
            int life = 50 + i * 7 % 23;
            int t = since + i * 17;
            int turn = t / life;
            float up = t % life / (float) life;
            float side = (i * 37 + turn * 53) % 100 / 100f;
            // Along the two edges, where no text stands.
            float px = side < 0.5f ? 1 + side * 5 : w - 2 - (side - 0.5f) * 5;
            c.fill(x + px, y + h - 4 - up * (h - 8), 1, 1, Palette.EMBER[up < 0.4f ? 6 : up < 0.7f ? 5 : 4], 1 - up);
        }
    }

    /** A point on the edge of a w x h box, clockwise from the top left corner. */
    private static float[] around(float way, int w, int h) {
        float at = Math.floorMod(Math.round(way), 2 * (w + h) - 4);
        if (at < w) {
            return new float[] {at, 0};
        }
        at -= w;
        if (at < h - 1) {
            return new float[] {w - 1, at + 1};
        }
        at -= h - 1;
        return at < w - 1 ? new float[] {w - 2 - at, h - 1} : new float[] {0, h - 2 - (at - w + 1)};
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
