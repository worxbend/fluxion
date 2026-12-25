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
import java.util.List;
import java.util.Map;

/** A base building: what the next level brings and costs, and for some what can be made there. */
final class BuildingScreen extends UiScreen {
    private static final int W = 220;
    /** Ticks to hold before paying. */
    private static final int HOLD = 24;
    private static final int ROW = 24;

    private final PlayScreen play;
    private final BuildingDef def;
    private int left;
    private int top;
    private int height;
    /** Where the next thing goes, from the top of what scrolls. */
    private int next;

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
            change(Texts.stat(b.stat()), null, Texts.value(b));
        }
        special(level);
        text("Fully upgraded", Palette.BRASS[4]);
        next += 4;
    }

    private void change(String name, String from, String to) {
        line(PixelFont.LINE, (c, x, y, _) -> {
            c.text(name, x, y + 1, Palette.BONE[4]);
            int end = Math.round(x) + W - 24;
            c.textRight(to, end, y + 1, Palette.BONE[5]);
            if (from != null) {
                int at = end - PixelFont.width(to) - 12;
                c.text(">", at + 3, y + 1, Palette.EMBER[5]);
                c.textRight(from, at, y + 1, Palette.BONE[3]);
            }
        });
    }

    private void upgrade(int level) {
        List<Bonus> before = def.bonuses(level);
        List<Bonus> after = def.bonuses(level + 1);
        for (int i = 0; i < after.size(); i++) {
            String from = level == 0 ? null : Texts.value(before.get(i));
            String to = Texts.value(after.get(i));
            if (!to.equals(from) && !(level == 0 && to.matches("0%?"))) {
                change(Texts.stat(after.get(i).stat()), from, to);
            }
        }
        special(level + 1);
        next += 4;
        String refusal = refusal(def, profile());
        cost(def.cost(level + 1));
        boolean open = refusal == null;
        String label = open ? (level == 0 ? "Hold to build" : "Hold for level " + (level + 1)) : refusal;
        int w = W - 24;
        buttons.add("upgrade", left + 10, next + 2, w, 16, () -> play.command(new Command.UpgradeBuilding(def.id())))
                .enabled(open).hold(HOLD).paint((c, x, y, on) -> hold(c, x, y, w, label, open, on));
        next += 24;
    }

    /** What a level changes besides numbers. */
    private void special(int level) {
        switch (def.id()) {
            case "bld.hearth" -> {
                if (level <= 4) {
                    text("Contracts of tier " + level, Palette.BONE[4]);
                }
                text("Other buildings up to level " + level, Palette.BONE[4]);
            }
            case "bld.gatehouse" -> {
                if (level == 2) {
                    text("Gates within 600 px show on the map", Palette.BONE[4]);
                }
            }
            case "bld.forge" -> Weapons.ALL.all().stream().filter(w -> opens(w.unlock(), level))
                    .forEach(w -> text("Recipe: " + w.name(), Palette.BONE[4]));
            case "bld.workshop" -> Tools.ALL.all().stream().filter(t -> opens(t.unlock(), level))
                    .forEach(t -> text("Recipe: " + t.name(), Palette.BONE[4]));
            case "bld.drafting" -> StructureTypes.ALL.all().stream().filter(s -> s.draftingLevel() == level)
                    .forEach(s -> text("Structure: " + s.name(), Palette.BONE[4]));
            default -> { }
        }
    }

    private boolean opens(Unlock unlock, int level) {
        return unlock != null && unlock.buildingId().equals(def.id()) && unlock.level() == level;
    }

    /** The button to hold, filling up. */
    private void hold(Canvas c, float x, float y, int w, String label, boolean open, boolean on) {
        c.fill(x, y, w, 16, open ? Palette.BRASS[1] : Palette.INK[2], 1);
        if (on) {
            c.fill(x, y, w * buttons.held01(), 16, Palette.EMBER[3], 1);
        }
        String text = open ? "{INTERACT} " + label : label;
        Rich.centered(c, services.bindings(), text, x + w / 2f, y + 4, open ? Palette.BONE[5] : Palette.FLESH[5]);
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
        boolean owned = unlock == null || profile().unlocked().contains(id);
        boolean open = owned || profile().level(unlock.buildingId()) >= unlock.level();
        boolean affordable = owned || open && unlock.cost().coveredBy(profile().bank());
        if (owned) {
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
        } else if (!open) {
            row(id, name, "Needs " + def.name() + " level " + unlock.level(), false);
        } else {
            buttons.add(id, left + 10, y0, w, ROW - 2, () -> play.command(new Command.Craft(id))).enabled(affordable).hold(HOLD)
                    .paint((c, x, y, on) -> {
                        c.fill(x, y, w, ROW - 2, Palette.INK[2], 0.6f);
                        if (on) {
                            c.fill(x, y, w * buttons.held01(), ROW - 2, Palette.EMBER[3], 1);
                        }
                        c.image(services.sprites().icon(id), x + 3, y + 3);
                        c.text(name, x + 23, y + 2, Palette.BONE[5]);
                        if (on) {
                            Rich.cost(c, unlock.cost(), profile().bank(), x + 23, y + 12);
                        } else {
                            c.text(PixelFont.fit(about, w - 26), x + 23, y + 12, Palette.BONE[3]);
                        }
                        if (!on) {
                            c.textRight("Make", x + w - 4, y + 2, affordable ? Palette.EMBER[5] : Palette.FLESH[5]);
                        }
                    });
        }
        next = y0 + ROW;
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

    private void structure(StructureDef s) {
        boolean open = profile().level("bld.drafting") >= s.draftingLevel();
        row(s.id(), s.name(), open ? s.about() : "Needs level " + s.draftingLevel(), open);
        next += ROW;
    }

    @Override
    public void tick(InputState in) {
        play.watch();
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
            c.textRight(profile().seals() + " Seals", left + W - 10, top + height - 16, Palette.BRASS[4]);
        }
        bank(c, left);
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
