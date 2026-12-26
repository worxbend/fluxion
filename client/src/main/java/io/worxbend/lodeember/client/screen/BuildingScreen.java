package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Input.Keys;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.build.StructureDef;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.player.ToolDef;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.WeaponDef;
import io.worxbend.lodeember.core.player.Weapons;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A base building: what the next level brings and costs, and for some what can be made there. */
final class BuildingScreen extends UiScreen {
    private static final int W = 220;
    /** Ticks to hold before paying. */
    private static final int HOLD = 24;
    private static final int ROW = 24;
    /** Ticks the new building is seen before the panel is back, and lines said about it. */
    private static final int SHOW = 90;
    private static final int MOST_LINES = 4;
    /** Height of one bar of the details with its words. */
    private static final int BAR = 17;

    private final PlayScreen play;
    private final BuildingDef def;
    private int left;
    private int top;
    private int height;
    /** Where the next thing goes, from the top of what scrolls. */
    private int next;
    /** What the last purchase brought, and how long that is still shown instead of the panel. */
    private String built;
    private List<Change> changes = List.of();
    private int showing;

    /** @param from null for something new */
    private record Change(String name, String from, String to) {}

    BuildingScreen(Services services, PlayScreen play, String id) {
        super(services);
        this.play = play;
        def = Buildings.ALL.get(id);
    }

    private Profile profile() {
        return play.run().profile();
    }

    /** Why the next level cannot be bought right now, or null if it can. */
    static String refusal(BuildingDef def, Profile profile) {
        int level = profile.level(def.id());
        if (level >= def.maxLevel()) {
            return "Fully upgraded";
        }
        if (def.id().equals("bld.hearth")) {
            int seals = Buildings.HEARTH_SEALS.get(level + 1);
            if (profile.seals() < seals) {
                return "Needs " + seals + " Seals";
            }
        } else if (level >= profile.level("bld.hearth")) {
            return "Needs Hearth level " + (level + 1);
        }
        return def.cost(level + 1).coveredBy(profile.bank()) ? null : "Not enough ore";
    }

    @Override
    void layout(int w, int h) {
        height = Math.min(230, h - 20);
        left = w - W - 8;
        top = Math.min(20, (h - height) / 2);
        buttons.scroll(left + 8, top + 42, W - 20, height - 42 - 22, 0);
        next = 0;
        int level = profile().level(def.id());
        if (level < def.maxLevel()) {
            upgrade(level);
        } else {
            now(level);
        }
        switch (def.id()) {
            case "bld.forge" -> Weapons.ALL.all().forEach(this::weapon);
            case "bld.workshop" -> Tools.ALL.all().stream().filter(t -> t.unlock() != null).forEach(this::tool);
            case "bld.drafting" -> StructureTypes.ALL.all().forEach(this::structure);
            default -> { }
        }
        buttons.still();
        buttons.text("back", "Back", left + 13, top + height - 16, this::back);
    }

    private void line(int h, Buttons.Painter painter) {
        buttons.note(left + 10, next, W - 24, h, painter);
        next += h;
    }

    private void text(String text, int rgb) {
        for (String part : PixelFont.wrap(text, W - 24)) {
            line(PixelFont.LINE, (c, x, y, _) -> c.text(part, x, y + 1, rgb));
        }
    }

    /** All it does at its last level. */
    private void now(int level) {
        for (Bonus b : def.bonuses(level)) {
            change(new Change(Texts.stat(b.stat()), null, Texts.value(b)));
        }
        specials(level).forEach(t -> text(t, Palette.BONE[4]));
        text("Fully upgraded", Palette.BRASS[4]);
        next += 4;
    }

    private void change(Change what) {
        String from = what.from();
        String to = what.to();
        line(PixelFont.LINE, (c, x, y, _) -> {
            c.text(what.name(), x, y + 1, Palette.BONE[4]);
            int end = Math.round(x) + W - 24;
            c.textRight(to, end, y + 1, Palette.BONE[5]);
            if (from != null) {
                int at = end - PixelFont.width(to) - 12;
                c.text(">", at + 3, y + 1, Palette.EMBER[5]);
                c.textRight(from, at, y + 1, Palette.BONE[3]);
            }
        });
    }

    /** The numbers that the level after this one changes. */
    private List<Change> changes(int level) {
        List<Change> all = new ArrayList<>();
        List<Bonus> before = def.bonuses(level);
        List<Bonus> after = def.bonuses(level + 1);
        for (int i = 0; i < after.size(); i++) {
            Stat stat = after.get(i).stat();
            String from = Texts.value(level > 0 ? before.get(i) : after.get(i).op() == Bonus.Op.PERCENT ? Bonus.percent(stat, 0) : Bonus.set(stat, stat.base));
            String to = Texts.value(after.get(i));
            if (!to.equals(from)) {
                all.add(new Change(Texts.stat(after.get(i).stat()), from, to));
            }
        }
        return all;
    }

    private void upgrade(int level) {
        changes(level).forEach(this::change);
        specials(level + 1).forEach(t -> text(t, Palette.BONE[4]));
        next += 4;
        String refusal = refusal(def, profile());
        cost(def.cost(level + 1));
        boolean open = refusal == null;
        // To be short of ore is a lack; that something else comes first is only an order.
        boolean later = !open && !refusal.startsWith("Not enough");
        String label = open ? (level == 0 ? "Hold to build" : "Hold for level " + (level + 1)) : refusal;
        int w = W - 24;
        buttons.add("upgrade", left + 10, next + 2, w, 16, () -> {
            play.command(new Command.UpgradeBuilding(def.id()));
            if (profile().level(def.id()) > level) {
                built(level);
            }
        }).enabled(open).hold(HOLD).paint((c, x, y, on) -> hold(c, x, y, w, label, open ? Palette.BONE[5] : later ? Palette.BONE[3] : Palette.FLESH[5], open, on));
        next += 24;
    }

    /** Takes the panel away for a moment: what was paid for is behind it. */
    void built(int before) {
        built = def.name() + (before == 0 ? " built" : " level " + (before + 1));
        changes = new ArrayList<>(changes(before));
        specials(before + 1).forEach(t -> changes.add(new Change(t, null, "")));
        showing = SHOW;
    }

    /** What a level changes besides numbers. */
    private List<String> specials(int level) {
        List<String> all = new ArrayList<>();
        switch (def.id()) {
            case "bld.hearth" -> {
                if (level <= 4) {
                    all.add("Contracts of tier " + level);
                }
                all.add("Other buildings up to level " + level);
            }
            case "bld.gatehouse" -> {
                if (level == 2) {
                    all.add("Gates within 600 px show on the map");
                }
            }
            case "bld.forge" -> Weapons.ALL.all().stream().filter(w -> opens(w.unlock(), level))
                    .forEach(w -> all.add("Recipe: " + w.name()));
            case "bld.workshop" -> Tools.ALL.all().stream().filter(t -> opens(t.unlock(), level))
                    .forEach(t -> all.add("Recipe: " + t.name()));
            case "bld.drafting" -> StructureTypes.ALL.all().stream().filter(s -> s.draftingLevel() == level)
                    .forEach(s -> all.add("Structure: " + s.name()));
            default -> { }
        }
        return all;
    }

    private boolean opens(Unlock unlock, int level) {
        return unlock != null && unlock.buildingId().equals(def.id()) && unlock.level() == level;
    }

    /** The button to hold, filling up. */
    private void hold(Canvas c, float x, float y, int w, String label, int rgb, boolean open, boolean on) {
        c.fill(x, y, w, 16, open ? Palette.BRASS[1] : Palette.INK[2], 1);
        if (on) {
            c.fill(x, y, w * buttons.held01(), 16, Palette.EMBER[3], 1);
        }
        String text = open ? "{INTERACT} " + label : label;
        Rich.centered(c, services.bindings(), text, x + w / 2f, y + 4, rgb);
    }

    /** Two columns of have / need. */
    private void cost(Cost cost) {
        int i = 0;
        for (Map.Entry<String, Integer> e : cost.units().entrySet()) {
            int column = i % 2 * ((W - 24) / 2);
            int have = profile().banked(e.getKey());
            int missing = e.getValue() - have;
            buttons.note(left + 10 + column, next, (W - 24) / 2, 11, (c, x, y, _) -> {
                c.glyph(Glyph.ofResource(e.getKey()), x, y + 1);
                String text = have + "/" + e.getValue();
                c.text(text, x + 11, y + 1, missing > 0 ? Palette.BONE[3] : Palette.BONE[5]);
                if (missing > 0) {
                    c.text("-" + missing, x + 16 + PixelFont.width(text), y + 1, Palette.FLESH[5]);
                }
            });
            next += i % 2 == 1 ? 11 : 0;
            i++;
        }
        next += i % 2 == 1 ? 11 : 0;
    }

    private void weapon(WeaponDef w) {
        recipe(w.id(), w.name(), w.about(), w.unlock(), new String[] {"slot.0", "slot.1"});
    }

    private void tool(ToolDef t) {
        recipe(t.id(), t.name(), t.about(), t.unlock(), new String[] {"slot.2"});
    }

    /** Not open yet, for sale, or owned with one small button per slot. */
    private void recipe(String id, String name, String about, Unlock unlock, String[] slots) {
        int w = W - 24;
        int y0 = next;
        if (unlock == null || profile().unlocked().contains(id)) {
            row(id, name, about, true);
            for (int i = 0; i < slots.length; i++) {
                int slot = slots.length == 1 ? 2 : i;
                boolean in = id.equals(profile().loadout().get(slots[i]));
                int cell = slots.length == 1 ? 34 : 16;
                String text = slots.length == 1 ? in ? "In use" : "Use" : Integer.toString(i + 1);
                int x0 = left + 10 + w - (slots.length - i) * (cell + 2);
                buttons.add(id + "." + slot, x0, y0 + 1, cell, 11, () -> play.command(new Command.Equip(slot, id))).paint((c, x, y, _) -> {
                    c.fill(x, y, cell, 11, in ? Palette.EMBER[3] : Palette.INK[2], 1);
                    c.frame(x, y, cell, 11, in ? Palette.EMBER[5] : Palette.STEEL[3]);
                    c.textCentered(text, x + cell / 2f, y + 2, in ? Palette.BONE[5] : Palette.BONE[4], 1);
                });
            }
        } else {
            boolean open = profile().level(unlock.buildingId()) >= unlock.level();
            boolean affordable = open && unlock.cost().coveredBy(profile().bank());
            // Even a locked one can be looked at: what it needs is a goal.
            buttons.add(id, left + 10, y0, w, ROW - 2, () -> play.command(new Command.Craft(id))).enabled(affordable).hold(HOLD)
                    .paint((c, x, y, on) -> {
                        c.fill(x, y, w, ROW - 2, Palette.INK[2], open ? 0.6f : 0.4f);
                        if (on) {
                            c.fill(x, y, w * buttons.held01(), ROW - 2, Palette.EMBER[3], 1);
                        }
                        c.image(services.sprites().icon(id), x + 3, y + 3, 16, 16, 0xffffff, open ? 1 : 0.45f);
                        c.text(name, x + 23, y + 2, open ? Palette.BONE[5] : Palette.BONE[3]);
                        price(c, unlock.cost(), x + 23, y + 12);
                        if (open) {
                            c.textRight("Make", x + w - 4, y + 2, affordable ? Palette.EMBER[5] : Palette.FLESH[5]);
                        } else {
                            c.textRight("Level " + unlock.level(), x + w - 14, y + 2, Palette.FLESH[5]);
                            c.glyph(Glyph.LOCK, x + w - 10, y + 2);
                        }
                    });
        }
        next = y0 + ROW;
    }

    /** The whole price in a line; what the Vault cannot pay in red. */
    private void price(Canvas c, Cost cost, float x, float y) {
        float at = x;
        for (Map.Entry<String, Integer> e : cost.units().entrySet()) {
            String units = e.getValue().toString();
            c.glyph(Glyph.ofResource(e.getKey()), at, y);
            c.text(units, at + 9, y, profile().banked(e.getKey()) < e.getValue() ? Palette.FLESH[5] : Palette.BONE[4]);
            at += PixelFont.width(units) + 17;
        }
    }

    private void row(String id, String name, String about, boolean open) {
        int w = W - 24;
        buttons.note(left + 10, next, w, ROW - 2, (c, x, y, _) -> {
            c.fill(x, y, w, ROW - 2, Palette.INK[2], 0.4f);
            c.image(services.sprites().icon(id), x + 3, y + 3, 16, 16, 0xffffff, open ? 1 : 0.35f);
            c.text(name, x + 23, y + 2, open ? Palette.BONE[5] : Palette.BONE[3]);
            c.text(PixelFont.fit(about, w - 26), x + 23, y + 12, Palette.BONE[3]);
            if (!open) {
                c.glyph(Glyph.LOCK, x + w - 10, y + 3);
            }
        });
    }

    /** Damage per second over a whole magazine and the reload after it. */
    static float perSecond(WeaponDef w) {
        return w.damage() * w.pellets() * w.magazine() / (w.magazine() / w.rate() + w.reload());
    }

    /** The weapon in the player's hands, or null. */
    private WeaponDef inHand() {
        List<PlayerView.WeaponView> all = play.run().player().weapons();
        int slot = play.run().player().weaponSlot();
        PlayerView.WeaponView w = slot < all.size() ? all.get(slot) : null;
        return w != null && Weapons.ALL.has(w.id()) ? Weapons.ALL.get(w.id()) : null;
    }

    /** Everything about the recipe with the focus, beside the panel. False if there is none. */
    private boolean details(Canvas c, int x, int w) {
        String at = buttons.focus();
        if (at == null) {
            return false;
        }
        for (WeaponDef d : Weapons.ALL.all()) {
            if (def.id().equals("bld.forge") && (at.equals(d.id()) || at.startsWith(d.id() + "."))) {
                WeaponDef hand = inHand();
                details(c, x, w, d.name(), d.about() + (d.blastRadius() > 0 && w > 100 ? ". Its blast hurts you too" : ""), d.unlock(), d.id(), d, hand == d ? null : hand);
                return true;
            }
        }
        for (ToolDef d : Tools.ALL.all()) {
            if (def.id().equals("bld.workshop") && (at.equals(d.id()) || at.startsWith(d.id() + "."))) {
                details(c, x, w, d.name(), d.about(), d.unlock(), d.id(), null, null);
                return true;
            }
        }
        return false;
    }

    private void details(Canvas c, int x, int w, String name, String about, Unlock unlock, String id, WeaponDef weapon, WeaponDef hand) {
        List<String> title = PixelFont.wrap(name, w - 12);
        List<String> text = PixelFont.wrap(about + ".", w - 12);
        boolean sale = unlock != null && !profile().unlocked().contains(id);
        List<String> need = !sale || profile().level(unlock.buildingId()) >= unlock.level() ? List.of()
                : PixelFont.wrap("Needs " + def.name() + " level " + unlock.level(), w - 12);
        List<String> against = weapon == null || hand == null || w < 100 && !need.isEmpty() ? List.of() : PixelFont.wrap("Pale: " + hand.name() + ", in hand", w - 12);
        int h = 12 + (title.size() + text.size() + need.size() + against.size()) * PixelFont.LINE + (weapon == null ? 0 : 3 * BAR + 2)
                + (sale ? unlock.cost().units().size() * PixelFont.LINE + 2 : 0);
        c.panel(x, top, w, h);
        int y = lines(c, title, x + 6, top + 6, Palette.EMBER[5]);
        if (weapon != null) {
            float factor = play.run().stats().get(Stat.WEAPON_DAMAGE);
            y = bar(c, x + 6, y, w - 12, "Damage", "/s", perSecond(weapon) * factor, hand == null ? -1 : perSecond(hand) * factor, 60 * factor);
            y = bar(c, x + 6, y, w - 12, "Reach", " m", weapon.reach(), hand == null ? -1 : hand.reach(), 400);
            y = bar(c, x + 6, y, w - 12, "Magazine", "", weapon.magazine(), hand == null ? -1 : hand.magazine(), 60) + 2;
        }
        y = lines(c, text, x + 6, y, Palette.BONE[4]);
        y = lines(c, against, x + 6, y, Palette.BONE[3]);
        y = lines(c, need, x + 6, y, Palette.FLESH[5]) + 2;
        if (sale) {
            for (Map.Entry<String, Integer> e : unlock.cost().units().entrySet()) {
                int have = profile().banked(e.getKey());
                c.glyph(Glyph.ofResource(e.getKey()), x + 6, y);
                c.text(have + "/" + e.getValue(), x + 17, y, have < e.getValue() ? Palette.FLESH[5] : Palette.BONE[5]);
                y += PixelFont.LINE;
            }
        }
    }

    private static int lines(Canvas c, List<String> lines, int x, int y, int rgb) {
        int row = y;
        for (String l : lines) {
            c.text(l, x, row, rgb);
            row += PixelFont.LINE;
        }
        return row;
    }

    /** A number with its bar and, below it in pale, the one of the weapon in hand. @param hand below 0 for none */
    private static int bar(Canvas c, int x, int y, int w, String name, String unit, float value, float hand, float full) {
        c.text(name, x, y, Palette.BONE[3]);
        c.textRight(Math.round(value) + unit, x + w, y, hand < 0 ? Palette.BONE[5] : value >= hand ? Palette.FUNGUS[5] : Palette.FLESH[5]);
        c.fill(x, y + 9, w, 3, Palette.INK[0], 1);
        c.fill(x, y + 9, w * Math.min(1, value / full), 3, Palette.EMBER[4], 1);
        if (hand >= 0) {
            c.fill(x, y + 13, w * Math.min(1, hand / full), 1, Palette.BONE[3], 1);
        }
        return y + BAR;
    }

    private void structure(StructureDef s) {
        boolean open = profile().level("bld.drafting") >= s.draftingLevel();
        row(s.id(), s.name(), open ? s.about() : "Needs level " + s.draftingLevel(), open);
        next += ROW;
    }

    @Override
    public void tick(InputState in) {
        play.watch();
        if (showing > 0) {
            showing--;
            if (in.fresh() != 0) {
                showing = 0;
                in.spend();
            }
            return;
        }
        super.tick(in);
    }

    @Override
    void update(InputState in) {
        // E is for holding here, so it cannot close the panel too.
        if (in.pressedKey(Keys.BACKSPACE) || in.pressed(Action.MAP)) {
            back();
        }
    }

    @Override
    void back() {
        close();
    }

    @Override
    public void draw(Canvas c) {
        if (showing == 0) {
            super.draw(c);
            return;
        }
        // A strip across the top: the base stands in the middle.
        int lines = Math.min(MOST_LINES, changes.size());
        int h = 28 + lines * PixelFont.LINE;
        c.fill(0, 8, c.w(), h, Palette.INK[0], 0.8f);
        c.fill(0, 8, c.w(), 1, Palette.BRASS[3], 1);
        c.fill(0, 7 + h, c.w(), 1, Palette.BRASS[3], 1);
        c.textCentered(built, c.w() / 2f, 14, Palette.EMBER[5], 2);
        for (int i = 0; i < lines; i++) {
            Change what = changes.get(i);
            boolean more = i == lines - 1 && changes.size() > lines;
            String text = more ? "and " + (changes.size() - i) + " more" : what.from() == null ? what.name() : what.name() + " " + what.from() + " > " + what.to();
            c.textCentered(text, c.w() / 2f, 33 + i * PixelFont.LINE, Palette.BONE[5], 1);
        }
    }

    @Override
    void paint(Canvas c) {
        c.panel(left, top, W, height);
        c.text(def.name(), left + 10, top + 8, Palette.EMBER[5], 2);
        int level = profile().level(def.id());
        for (int i = 0; i < def.maxLevel(); i++) {
            int x = left + W - 10 - (def.maxLevel() - i) * 9;
            c.frame(x, top + 10, 7, 9, Palette.BRASS[3]);
            if (i < level) {
                c.fill(x + 2, top + 12, 3, 5, Palette.EMBER[5], 1);
            }
        }
        c.text(PixelFont.fit(def.about(), W - 20), left + 10, top + 28, Palette.BONE[3]);
        if (def.id().equals("bld.hearth")) {
            c.textRight((profile().seals() == 1 ? "1 Seal" : profile().seals() + " Seals"), left + W - 10, top + height - 16, Palette.BRASS[4]);
        }
        // With large text there is room for one of the two: the details name what the Vault has of each price.
        boolean wide = left > 200;
        if (!details(c, wide ? 8 : 4, wide ? left - 78 - 14 : left - 8) || wide) {
            bank(c, left);
        }
    }

    /** What the Vault holds, down the free side of the panel. */
    private void bank(Canvas c, int right) {
        List<String> held = Resources.ALL.all().stream().map(ResourceDef::id).filter(id -> profile().banked(id) > 0).toList();
        int h = 18 + Math.max(1, held.size()) * 11;
        c.panel(right - 78, top, 72, h);
        c.text("Vault", right - 73, top + 4, Palette.BRASS[4]);
        int y = top + 15;
        for (String id : held) {
            c.glyph(Glyph.ofResource(id), right - 73, y);
            c.textRight(Integer.toString(profile().banked(id)), right - 11, y, Palette.BONE[4]);
            y += 11;
        }
        if (held.isEmpty()) {
            c.text("Empty", right - 73, y, Palette.BONE[3]);
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
