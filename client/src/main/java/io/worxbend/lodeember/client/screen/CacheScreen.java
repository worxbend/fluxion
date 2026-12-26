package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.meta.Caches;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.ArrayList;
import java.util.List;

/** An old chest: ore, a card, or a rest. Going away leaves it shut. */
final class CacheScreen extends UiScreen {
    /** One of the three. */
    private record Offer(String title, List<String> lines, String icon, int color, int ground) {}

    private final PlayScreen play;
    private final Prop cache;
    private final List<Offer> offers = new ArrayList<>();

    CacheScreen(Services services, PlayScreen play, Prop cache) {
        super(services);
        this.play = play;
        this.cache = cache;
        ContractTypes.Quota ore = Caches.ore(tier());
        PlayerView p = play.run().player();
        int hurt = Math.round(p.maxHealth() - p.health());
        int room = play.run().bag().capacity() - play.run().bag().used();
        String name = Resources.ALL.get(ore.resourceId()).name();
        offers.add(new Offer(ore.units() + " " + name, List.of(room < ore.units() ? "The bag has room for " + Math.max(0, room) : "Falls out of the chest"),
                ore.resourceId(), Palette.BRASS[4], Palette.BRASS[0]));
        offers.add(new Offer("A card", List.of("Choose one of three upgrades"), null, Palette.RIME[3], Palette.RIME[0]));
        offers.add(new Offer("A rest", List.of(hurt > 0 ? "Heals " + hurt : "You are not hurt", Caches.GLIMMER + " glimmer"),
                "up.field_ration", Palette.HEALTH[4], Palette.EMBER[0]));
        buttons.focus("choice.0");
    }

    private int tier() {
        return play.run().layout().tierAt(cache.x(), cache.y());
    }

    @Override
    void layout(int w, int h) {
        boolean compact = w < 400;
        int cardW = compact ? (w - 28) / 3 : 124;
        int cardH = compact ? 92 : 112;
        int gap = compact ? 6 : 12;
        int x = (w - offers.size() * cardW - (offers.size() - 1) * gap) / 2;
        int y = compact ? 36 : 78;
        for (int i = 0; i < offers.size(); i++) {
            int n = i;
            buttons.add("choice." + i, x + i * (cardW + gap), y, cardW, cardH, () -> take(n)).plain()
                    .paint((c, bx, by, on) -> card(c, offers.get(n), n + 1, bx, by, cardW, cardH, on));
        }
        String back = "Leave it shut";
        buttons.text("back", back, (w - PixelFont.width(back)) / 2, y + cardH + (compact ? 25 : 30), this::back);
    }

    @Override
    public void tick(InputState in) {
        if (age < LevelUpScreen.DEAF) {
            // Nobody should choose while still shooting.
            age++;
            in.spend();
            return;
        }
        super.tick(in);
    }

    @Override
    void update(InputState in) {
        int n = in.digit();
        if (n > 0 && n <= offers.size()) {
            take(n - 1);
        }
    }

    private void take(int choice) {
        play.command(new Command.OpenCache(cache.id(), choice));
        services.screens().pop();
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.55f);
    }

    @Override
    void paint(Canvas c) {
        boolean compact = c.w() < 400;
        c.labelCentered("An old cache", c.w() / 2f, compact ? 10 : 46, Palette.EMBER[5], 2);
        c.labelCentered("Take one of them. Opening it is loud", c.w() / 2f, compact ? 139 : 201, Palette.BONE[4], 1);
    }

    private void card(Canvas c, Offer offer, int number, float x, float y, int w, int h, boolean on) {
        c.fill(x + 3, y + 3, w, h, Palette.INK[0], 0.6f);
        c.fill(x, y, w, h, Palette.mix(offer.ground, Palette.INK[1], on ? 0.1f : 0.5f), 1);
        c.frame(x, y, w, h, Palette.mix(offer.color, Palette.INK[0], on ? 0 : 0.3f));
        if (on) {
            c.focus(x, y, w, h);
        }
        float middle = x + w / 2f;
        float row = y + 12;
        c.fill(middle - 18, row - 6, 36, 36, Palette.INK[1], 1);
        c.frame(middle - 18, row - 6, 36, 36, Palette.mix(offer.color, Palette.INK[0], 0.6f));
        if (offer.icon == null) {
            // Three cards in a fan.
            for (int i = 0; i < 3; i++) {
                c.fill(middle - 10 + i * 6, row + 7 - i * 3, 9, 13, Palette.INK[0], 1);
                c.fill(middle - 9 + i * 6, row + 8 - i * 3, 7, 11, i == 2 ? Palette.EMBER[4] : i == 1 ? Palette.RIME[3] : Palette.STEEL[4], 1);
            }
        } else {
            TextureRegion icon = services.sprites().icon(offer.icon);
            c.image(icon, middle - icon.getRegionWidth(), row + 12 - icon.getRegionHeight(), 2 * icon.getRegionWidth(),
                    2 * icon.getRegionHeight(), 0xffffff, 1);
        }
        row += 37;
        c.textCentered(PixelFont.fit(offer.title, w - 6), middle, row, Palette.BONE[5], 1);
        row += 13;
        for (String text : offer.lines) {
            for (String line : PixelFont.wrap(text, w - 10)) {
                c.textCentered(line, middle, row, Palette.BONE[4], 1);
                row += 10;
            }
        }
        Rich.cap(c, Keys.NUM_0 + number, x + 4, y + h - 14);
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
