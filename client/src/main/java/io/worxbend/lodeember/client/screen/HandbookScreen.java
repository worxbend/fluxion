package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.Set;

/** Everything a new prospector asks, on a few short pages. From the title and from the pause menu. */
final class HandbookScreen extends UiScreen {
    /**
     * @param picture sprite or icon id to show instead of the glyph, or null
     * @param text may name keys as {@code {ACTION}}
     */
    record Entry(Glyph glyph, String picture, String title, String text) {
        Entry(Glyph glyph, String title, String text) {
            this(glyph, null, title, text);
        }
    }

    /** Stands for the share a recall costs, which the Gatehouse lowers. */
    private static final String RECALL = "[share]";

    enum Page {
        JOB("The job", List.of(
                new Entry(Glyph.VEIN, "Dig", "{DRILL} drills through anything. Ore glints: drill it and walk over the nuggets."),
                new Entry(Glyph.GATE, "Wake a gate", "Feed it 20 ore with {INTERACT}, or stay close and it cranks by itself, loudly. Then it takes "
                        + "you to the base and back."),
                new Entry(Glyph.HOME, "Bank it", "Step on the Vault pad. What is in the Vault is yours for good. What is in the bag is gone "
                        + "if you die."),
                new Entry(Glyph.CHECK, "Build up", "{INTERACT} at a building spends what is in the Vault. Upgrades work at once and stay for ever."),
                new Entry(Glyph.SKULL, "Wake the Deep", "Finishing the contract does it: gates lose their power and lava climbs after you. "
                        + "Finish when you are ready, not before."),
                new Entry(Glyph.SEAL, "Get out", "Start the Ascender at the base, hold out while it charges, then board it. Only that pays the "
                        + "reward and the Seals that raise your Hearth."),
                new Entry(Glyph.CLOCK, "One more vein?", "Later contracts have a side job: a little of another ore for three quarters more pay. "
                        + "And once the Ascender is ready, the bell starts shifts for more pay. Your crate is safe by then, but death takes the bag and all pay."),
                new Entry(Glyph.CACHE, "Caches and shrines", "A cache gives one of three things: ore, an upgrade or a rest. Opening it is loud. "
                        + "A shrine gives a good upgrade, once its guardian is dead or far away."))),
        SURVIVE("Staying alive", List.of(
                new Entry(Glyph.HEART, "Catch your breath", "Four seconds without a scratch, and health comes back up to one half. Break away before "
                        + "you are nearly dead."),
                new Entry(Glyph.HEART, "Heal", "Glow caps in the caves heal 20, a level 15, and the base heals all of it. The Medbay raises "
                        + "how much you have."),
                new Entry(Glyph.CLOCK, "Listen for the horn", "The swarm comes in waves. Top right shows when. Be in a tunnel, not in the "
                        + "middle of a cave: they can only come from two sides."),
                new Entry(Glyph.FUEL, "Fly less", "Fuel returns quickly on the ground and slowly in the air."),
                new Entry(Glyph.ARROW_UP, "Stuck?", "Hold {RECALL} to be pulled home. It costs " + RECALL + " the bag.")), Causes.HAZARDS),
        ORES("Ores", List.of(
                new Entry(Glyph.IRON, "Iron", "Harmless. Everything is built from it."),
                new Entry(Glyph.COAL, "Coal", "Burns, and so does everything beside it. Counts double as gate fuel."),
                new Entry(Glyph.GOLD, "Gold", "Melts in heat. It pays double if you siphon it while it runs."),
                new Entry(Glyph.BLASTSPAR, "Blastspar", "Explodes when the drill gets it hot. Tap, wait, tap again, or wet it first."),
                new Entry(Glyph.RIMEGLASS, "Rimeglass", "Shatters in fire. Blast it or drill it."),
                new Entry(Glyph.EMBER, "Ember", "Too hot to touch. Pour water on it, then drill."))),
        CREATURES("Creatures", Stream.concat(Causes.CREATURES.stream().map(c -> new Entry(Glyph.SKULL, c.id(), c.title(), c.text())),
                Stream.of(new Entry(Glyph.CACHE, "enm.glutton", "Glutton", "Harmless, and full of ore. It runs, stops for breath and digs "
                        + "itself in. Every hit shakes some out. Burnt, it gives less ore and more glimmer."))).toList()),
        CONTRACTS("Contracts", List.of(
                new Entry(Glyph.TARGET, "msn.haul", "Ore Quota", "Bring together a quota of one ore. What you banked counts, and so does what is in your bag."),
                new Entry(Glyph.TARGET, "msn.boilers", "Cold Boilers", "Three boilers. Each wants coal first, then water, then a light: {INTERACT}. Other ore burns "
                        + "in place of coal, twice as much. Stay close "
                        + "until it holds. If it stalls, drill it."),
                new Entry(Glyph.TARGET, "msn.crucible", "The Pour", "Fill the crucible with molten gold: melt a vein, take it up with the siphon, pour it in, for "
                        + "up to half more pay. Solid gold can be thrown in too, but fills half as much and adds nothing."),
                new Entry(Glyph.TARGET, "msn.queen", "Quench the Mother", "The last one, at the bottom. Water cracks her armour for some seconds: shoot then."),
                new Entry(Glyph.SEAL, "Seals and tiers", "Contracts pay Seals. Seals raise the Hearth, and the Hearth opens deeper contracts, which pay more."),
                new Entry(Glyph.BURNING, "Conditions", "Some contracts have one: more gas, more water, richer veins, a broken network. The card says what "
                        + "changes, and the pay follows."),
                new Entry(Glyph.VEIN, "Changed layers", "A layer is not always the same: Dust Galleries have a loose roof, Blackdamp Works more gas "
                        + "and oil, Drowned Halls more water, Glass Deep slow rock and less lava. The card and the map say so."),
                new Entry(Glyph.CHECK, "Commissions", "The guild has three wishes at a time, on a tab of the contract board. Each pays once. The pause "
                        + "menu shows how far you are."),
                new Entry(Glyph.SEAL, "Feats and tasks", "Feats are earned once and count over all expeditions, lost ones too. Below the contract stands "
                        + "a short task or two: they pay glimmer, and nothing happens if you leave them."))),
        TOOLS("Tools and building", List.of(
                new Entry(Glyph.CLOCK, "tool.drill", "Drill", "{DRILL}. Needs no fuel. Harder rock takes longer; the Workshop makes it stronger."),
                new Entry(Glyph.CLOCK, "tool.satchel", "Satchel Charge", "{UTILITY} throws a charge that sticks, once more sets it off. Get behind rock first."),
                new Entry(Glyph.CLOCK, "tool.siphon", "Siphon", "Hold {UTILITY} at a liquid to fill it, elsewhere to pour. One liquid at a time. {SWAP_UTILITY} "
                        + "changes tools."),
                new Entry(Glyph.CLOCK, "tool.fabricator", "Build", "{BUILD} opens the plans, {ROTATE} turns, {FIRE} places. Paid with ore from your bag. The "
                        + "Drafting Hall has the plans."),
                new Entry(Glyph.CLOCK, "str.bulwark", "Bulwark", "Blocks enemies, lava and water. Good across a tunnel."),
                new Entry(Glyph.CLOCK, "str.turret", "Rivet Turret", "Shoots what it can see. Give it a clear view, and a wall in front."),
                new Entry(Glyph.CLOCK, "str.smelter", "Smelter", "Heats all around it for 90 seconds: melts gold, lights coal."),
                new Entry(Glyph.CLOCK, "str.bore_rig", "Bore Rig", "Mines ore nearby while you do something else. Loud."),
                new Entry(Glyph.CLOCK, "str.relay_gate", "Relay Gate", "A gate of your own, where you want it."))),
        CONTROLS("Controls", List.of());

        final String title;
        final List<Entry> entries;

        Page(String title, List<Entry> entries) {
            this(title, entries, List.of());
        }

        /** @param more dangers that come after the entries */
        Page(String title, List<Entry> entries, List<Causes.Cause> more) {
            this.title = title;
            List<Entry> all = new ArrayList<>(entries);
            more.stream().filter(c -> c.title() != null).forEach(c -> all.add(new Entry(sign(c.id()), c.title(), c.text())));
            this.entries = List.copyOf(all);
        }

        private static Glyph sign(String cause) {
            return switch (cause) {
                case "mat.lava", "mat.fire" -> Glyph.BURNING;
                case "mat.acid" -> Glyph.CORRODED;
                case "mat.water", "mat.methane" -> Glyph.AIR;
                case "mat.blastspar" -> Glyph.BLASTSPAR;
                default -> Glyph.SKULL;
            };
        }
    }

    /** From the left edge of an entry to its words. */
    private static final int TEXT = 34;

    private final boolean fromTitle;
    private Page page;
    private boolean forgotten;
    private final String recall;
    private int left;
    private int width;

    HandbookScreen(Services services, boolean fromTitle) {
        this(services, fromTitle, Page.JOB);
    }

    HandbookScreen(Services services, boolean fromTitle, Page page) {
        super(services);
        this.fromTitle = fromTitle;
        this.page = page;
        recall = Hints.recallCost(recallLoss());
        buttons.focus("page." + page);
    }

    private float recallLoss() {
        BuildingDef gatehouse = Buildings.ALL.get("bld.gatehouse");
        return gatehouse.bonuses(services.saves().load().profile().level(gatehouse.id())).stream().filter(b -> b.stat() == Stat.RECALL_LOSS)
                .findFirst().map(Bonus::amount).orElse(Stat.RECALL_LOSS.base);
    }

    @Override
    void layout(int w, int h) {
        width = Math.min(380, w - 20);
        left = (w - width) / 2;
        int x = left + 6;
        int row = 30;
        for (Page p : Page.values()) {
            int wide = PixelFont.width(p.title) + 10;
            if (x + wide > left + width - 5) {
                x = left + 6;
                row += 16;
            }
            buttons.add("page." + p, x, row, wide, 14, () -> open(p)).plain().paint((c, bx, by, on) -> {
                c.fill(bx, by, wide, 14, p == page ? Palette.BRASS[1] : Palette.INK[2], 1);
                c.text(p.title, bx + 5, by + 4, p == page || on ? Palette.BONE[5] : Palette.BONE[3]);
                if (on) {
                    c.focus(bx, by, wide, 14);
                }
            });
            x += wide + 3;
        }
        buttons.scroll(left + 6, row + 20, width - 16, h - row - 20 - 30, 0);
        if (page == Page.CONTROLS) {
            controls();
        }
        int y = 2;
        int column = width - 22;
        for (Entry e : page.entries) {
            List<String> lines = Rich.wrap(services.bindings(), e.text().replace(RECALL, recall), column - TEXT - 6);
            int tall = 16 + lines.size() * 12;
            buttons.add("entry." + e.title(), left + 8, y, column, tall, () -> { }).plain().paint((c, bx, by, on) -> {
                c.fill(bx, by, column, tall, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
                if (e.picture() == null) {
                    c.glyph(e.glyph(), bx + TEXT / 2f - 4, by + 5);
                } else {
                    picture(c, e.picture(), bx + 2, by + 2, TEXT - 6, tall - 4);
                }
                c.text(e.title(), bx + TEXT, by + 4, Palette.EMBER[5]);
                for (int i = 0; i < lines.size(); i++) {
                    Rich.draw(c, services.bindings(), lines.get(i), bx + TEXT, by + 16 + i * 12, Palette.BONE[4]);
                }
            });
            y += tall + 2;
        }
        buttons.still();
        buttons.text("back", "Back", left + 11, h - 22, this::back);
        if (fromTitle) {
            String again = forgotten ? "All hints will show again" : "Show all hints again";
            buttons.text("hints", again, left + width - 11 - PixelFont.width(again), h - 22, this::forget).enabled(!forgotten);
        }
    }

    /** The first picture of a creature or thing, made smaller if it must be. */
    private void picture(Canvas c, String id, float x, float y, int w, int h) {
        TextureRegion r = services.sprites().icon(id);
        float fit = Math.min(1, Math.min(w / (float) r.getRegionWidth(), h / (float) r.getRegionHeight()));
        float pw = r.getRegionWidth() * fit;
        float ph = r.getRegionHeight() * fit;
        c.image(r, Math.round(x + (w - pw) / 2), Math.round(y + (Math.min(h, 24) - Math.min(24, ph)) / 2), pw, ph, 0xffffff, 1);
    }

    /** Every action with the keys it has right now. */
    private void controls() {
        int column = width - 22;
        int y = 2;
        for (Action a : Action.values()) {
            int[] codes = services.bindings().codes(a);
            buttons.add("key." + a, left + 8, y, column, 14, () -> { }).plain().paint((c, bx, by, on) -> {
                c.fill(bx, by, column, 14, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
                c.text(a.title, bx + 6, by + 3, Palette.BONE[4]);
                float at = bx + column / 2f;
                for (int code : codes) {
                    Rich.cap(c, code, at, by + 3);
                    at += Rich.capWidth(code) + 8;
                }
            });
            y += 15;
        }
    }

    private void open(Page p) {
        if (page != p) {
            page = p;
            buttons.toTop();
        }
    }

    private void forget() {
        services.settings().hints = true;
        services.saveSettings();
        try {
            services.saves().save(services.saves().load().profile().withHints(Set.of()));
            forgotten = true;
        } catch (IOException e) {
            services.screens().push(new ConfirmScreen(services, "Not saved", Texts.message("msg.save_failed"), "Fine", () -> services.screens().pop()));
        }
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
        c.panel(left, 26, width, c.h() - 26 - 28);
        c.text("How to play", left + 2, 6, Palette.EMBER[5], 2);
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
