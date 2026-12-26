package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Commissions;
import io.worxbend.lodeember.core.meta.ContractDef;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.WeaponDef;
import io.worxbend.lodeember.core.player.Weapons;
import java.util.List;

/** What has been built and earned so far, and what the next level of each building wants. Only to look at. */
final class RecordsScreen extends UiScreen {
    private final Profile profile;
    private int left;
    private int width;
    /** With large text the price goes below the name. */
    private int row;

    RecordsScreen(Services services, Profile profile) {
        super(services);
        this.profile = profile;
    }

    @Override
    void layout(int w, int h) {
        width = Math.min(440, w - 20);
        left = (w - width) / 2;
        buttons.scroll(left + 6, 48, width - 18, h - 48 - 30, 0);
        row = w < 400 ? 33 : 22;
        int y = 2;
        int column = width - 22;
        for (BuildingDef d : Buildings.ALL.all()) {
            if (d.maxLevel() > 1) {
                // Rows can have the focus, so that the keyboard can scroll.
                buttons.add(d.id(), left + 8, y, column, row - 2, () -> { })
                        .paint((c, x, by, on) -> building(c, d, x, by, column, on));
                y += row;
            }
        }
        y += 4;
        buttons.add("gear", left + 8, y, column, 22, () -> { }).paint((c, x, by, on) -> gear(c, x, by, column, on));
        y += 28;
        for (Commissions.Commission m : Commissions.ALL.all()) {
            buttons.add(m.id(), left + 8, y, column, row - 2, () -> { }).paint((c, x, by, on) -> commission(c, m, x, by, column, on));
            y += row;
        }
        y += 6;
        for (ContractDef d : ContractTypes.ALL.all()) {
            buttons.add(d.id(), left + 8, y, column, row - 2, () -> { }).paint((c, x, by, on) -> best(c, d, x, by, column, on));
            y += row;
        }
        buttons.still();
        buttons.text("back", "Back", left + 11, h - 22, this::back);
    }

    private void building(Canvas c, BuildingDef d, float x, float y, int w, boolean on) {
        c.fill(x, y, w, row - 2, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
        c.image(services.sprites().icon(d.id()), x + 2, y + 2);
        int level = profile.level(d.id());
        c.text(d.name(), x + 22, y + 6, level > 0 ? Palette.BONE[5] : Palette.BONE[3]);
        for (int i = 0; i < d.maxLevel(); i++) {
            c.fill(x + 96 + i * 7, y + 7, 5, 6, i < level ? Palette.EMBER[5] : Palette.INK[0], 1);
        }
        if (level == d.maxLevel()) {
            c.text("Fully upgraded", row > 22 ? x + 22 : x + 140, row > 22 ? y + 19 : y + 6, Palette.BRASS[4]);
        } else {
            Rich.cost(c, d.cost(level + 1), profile.bank(), row > 22 ? x + 22 : x + 140, row > 22 ? y + 19 : y + 6);
        }
    }

    private void commission(Canvas c, Commissions.Commission m, float x, float y, int w, boolean on) {
        c.fill(x, y, w, row - 2, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
        boolean done = Commissions.finished(profile, m);
        c.fill(x + 5, y + 5, 10, 10, Palette.INK[0], 1);
        if (done) {
            c.glyph(Glyph.CHECK, x + 7, y + 7);
        }
        c.text(m.name(), x + 22, y + 6, done ? Palette.FUNGUS[5] : Palette.BONE[5]);
        boolean two = row > 22;
        c.text(PixelFont.fit(m.about(), w - (two ? 26 : 120)), x + (two ? 22 : 118), y + (two ? 18 : 6), Palette.BONE[3]);
    }

    /** The best time at each tier, whatever the Hazard. */
    private void best(Canvas c, ContractDef d, float x, float y, int w, boolean on) {
        c.fill(x, y, w, row - 2, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
        c.image(services.sprites().icon(d.id()), x + 2, y + 2);
        c.text(d.name(), x + 22, y + 6, Palette.BONE[5]);
        boolean two = row > 22;
        float at = x + (two ? 22 : 118);
        float line = y + (two ? 18 : 6);
        boolean any = false;
        for (int tier = d.minTier(); tier <= d.maxTier(); tier++) {
            int least = Integer.MAX_VALUE;
            for (int hazard = 1; hazard <= 3; hazard++) {
                least = Math.min(least, profile.records().getOrDefault(Commissions.best(d.id(), tier, hazard), Integer.MAX_VALUE));
            }
            if (least < Integer.MAX_VALUE) {
                String text = "T" + tier + " " + Texts.clock(least);
                c.text(text, at, line, Palette.BRASS[4]);
                at += PixelFont.width(text) + 12;
                any = true;
            }
        }
        if (!any) {
            c.text("Not completed yet", at, line, Palette.BONE[3]);
        }
    }

    private void gear(Canvas c, float x, float y, int w, boolean on) {
        c.fill(x, y, w, 22, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
        c.text("Gear", x + 6, y + 7, Palette.BONE[4]);
        float at = x + 40;
        for (WeaponDef d : Weapons.ALL.all()) {
            at = icon(c, d.id(), d.unlock(), at, y + 3);
        }
        at += 8;
        for (var d : Tools.ALL.all()) {
            at = icon(c, d.id(), d.unlock(), at, y + 3);
        }
    }

    private float icon(Canvas c, String id, Unlock unlock, float x, float y) {
        boolean owned = unlock == null || profile.unlocked().contains(id);
        c.image(services.sprites().icon(id), x, y, 16, 16, 0xffffff, owned ? 1 : 0.25f);
        if (!owned) {
            c.glyph(Glyph.LOCK, x + 11, y + 9);
        }
        return x + 20;
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.75f);
    }

    @Override
    void paint(Canvas c) {
        c.panel(left, 44, width, c.h() - 44 - 28);
        c.text("Upgrades and records", left + 2, 6, Palette.EMBER[5], c.w() < 400 ? 1 : 2);
        String runs = profile.runs() + (profile.runs() == 1 ? " expedition, " : " expeditions, ") + profile.extractions() + " completed";
        c.textRight(runs, left + width - 2, c.w() < 400 ? 8 : 6, Palette.BONE[4]);
        c.textRight(profile.seals() + " Seals, Hazard " + profile.hazardUnlocked() + " open", left + width - 2, 18, Palette.BRASS[4]);
        float x = left + 2;
        List<String> banked = Resources.ALL.all().stream().map(r -> r.id()).filter(id -> profile.banked(id) > 0).toList();
        for (String id : banked) {
            String n = Integer.toString(profile.banked(id));
            c.glyph(Glyph.ofResource(id), x, 32);
            c.text(n, x + 10, 32, Palette.BONE[4]);
            x += 10 + PixelFont.width(n) + 8;
        }
        if (banked.isEmpty()) {
            c.text("The Vault is empty", x, 32, Palette.BONE[3]);
        }
        c.textRight("Upgrades are bought at the base", left + width - 2, c.h() - 22, Palette.BONE[3]);
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
