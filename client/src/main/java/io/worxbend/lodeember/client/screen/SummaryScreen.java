package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunSummary;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Feats.Feat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Purchases;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.phys.Body;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** The end of a run on paper: what it brought and what it cost. Counts up, unless the player is in a hurry. */
public final class SummaryScreen extends UiScreen {
    /** A key skips the counting from here on. */
    private static final int DEAF = 30;
    private static final int LINE_TICKS = 9;
    private static final int STAMP_TICKS = 24;

    /**
     * All the screen needs, copied so that the run can go.
     *
     * @param profile as the run left it: what is in the Vault, what can be bought, and what a feat pays
     * @param lost what was in the bag of a failed run
     * @param damageTaken the assist, 1 for none
     * @param crate the sealed crate is among the lost
     * @param own the one thing in hand that can hurt its owner, see {@link Causes#own}
     * @param goals commissions of the guild done in this run, by name
     * @param feats as they stand now
     * @param marks numbers of the run, see {@link RunView#marks}
     */
    record Outcome(RunPhase end, RunSpec spec, RunSummary summary, Map<String, Integer> lost, Profile profile, long ticks, String own,
            float damageTaken, boolean crate, List<String> goals, List<FeatView> feats, Map<String, Integer> marks) {
        static Outcome of(Run run) {
            Map<String, Integer> gone = new HashMap<>();
            Map<String, Integer> crate = crateLost(run);
            if (run.phase() != RunPhase.EXTRACTED) {
                gone.putAll(run.bag().contents());
                crate.forEach((ore, n) -> gone.merge(ore, n, Integer::sum));
            }
            return new Outcome(run.phase(), run.spec(), run.summary(), Map.copyOf(gone), run.profile(), run.tick(),
                    Causes.own(run.player()), run.damageTaken(), !crate.isEmpty(),
                    run.commissions().stream().filter(CommissionView::finished).map(CommissionView::name).toList(),
                    run.feats(), run.marks());
        }

        /** The sealed crate goes with whoever dies, or leaves from anywhere but the base. */
        static Map<String, Integer> crateLost(RunView run) {
            Body b = run.player().body();
            boolean safe = run.phase() == RunPhase.EXTRACTED || run.phase() == RunPhase.ABANDONED && run.layout().inBase(b.centerX(), b.footY());
            return safe ? Map.of() : run.crate();
        }

        /** The feats of this run, the proudest first. */
        List<Feat> fresh() {
            return feats.stream().filter(FeatView::fresh).map(v -> Feats.ALL.get(v.id())).sorted(Comparator.comparing(Feat::grade).reversed()).toList();
        }

        /** What they paid in all. */
        Cost featPay() {
            return fresh().stream().map(f -> Feats.pay(f, profile)).reduce(Cost.FREE, Cost::plus);
        }

        /** Shown once the last thing in the mountain is dead on its hardest day. */
        boolean finale() {
            return end == RunPhase.EXTRACTED && spec.contractId().equals("msn.queen") && spec.hazard() >= 3;
        }
    }

    static final List<String> ORDER = Resources.ALL.all().stream().map(ResourceDef::id).toList();

    /** A feat this far along that the run moved is worth a word. */
    private static final float NEARLY = 0.6f;
    private static final int LINE = 11;

    /** @param best more than in any expedition before */
    private record Row(String name, int count, int rgb, boolean best) {}

    /**
     * Something done in this run, or with a share something still to do.
     *
     * @param brief the same for a narrow place
     * @param pay what it brought, or null
     */
    private record Note(Glyph glyph, String text, String brief, int rgb, float share, Cost pay) {
        int height() {
            return share > 0 ? LINE + 1 : LINE - 1;
        }
    }

    /** A line about the next purchase. */
    private record Line(String text, int rgb) {}

    /** Ticks in which the Vault pays, and in which the title names what was built. */
    private static final int PAYING = 30;
    private static final int BUILT = 120;
    private static final int HOLD = 24;

    private final Outcome out;
    private final List<Row> rows = new ArrayList<>();
    private final List<Note> notes;
    /** A file of a newer version is not ours to spend from. */
    private final boolean mayBuy;
    /** Changes with every purchase made here. */
    private Profile profile;
    private Map<String, Integer> paidFrom;
    private String title;
    private String built;
    private int boughtAt = -1000;
    private int shown;

    SummaryScreen(Services services, Outcome out) {
        super(services);
        this.out = out;
        profile = out.profile();
        paidFrom = profile.bank();
        notes = notes(out);
        mayBuy = services.saves().load().source() != SaveStore.Source.TOO_NEW;
        method("Drilled", "DRILLED");
        method("Melted", "MELTED");
        method("Blasted", "BLASTED");
        method("Bore rigs", "RIG");
        method("Shot loose", "SHOT");
        // The first time there is enough to read, and nothing to learn from this.
        if (out.summary().unitsLost() > 0 && !out.spec().firstRun()) {
            rows.add(new Row(LOST, out.summary().unitsLost(), Palette.FLESH[3], false));
        }
        rows.add(new Row("Brought to the Vault", out.summary().banked(), Palette.FUNGUS[2], best("home")));
        rows.add(new Row("Kills", out.summary().kills(), Palette.INK[1], best("kills")));
        mark("Best chain", "chain");
        mark("Veins cleared", "veins");
        mark("Overtime shifts", "shifts");
        services.audio().music("mus.title", out.end() == RunPhase.EXTRACTED ? 1 : 0);
        services.audio().ambience(null);
    }

    private static final String LOST = "Ore lost to fire and enemies";

    private boolean best(String mark) {
        return out.marks().containsKey("best." + mark);
    }

    private void mark(String name, String key) {
        int n = out.marks().getOrDefault(key, 0);
        if (n > 0) {
            rows.add(new Row(name, n, Palette.INK[1], best(key)));
        }
    }

    private void method(String name, String key) {
        int n = out.summary().unitsByMethod().getOrDefault(key, 0);
        if (n > 0) {
            rows.add(new Row(name, n, Palette.INK[1], false));
        }
    }

    /** When the notes begin, and then the Seals. */
    private int noted() {
        return rows.size() * LINE_TICKS;
    }

    private int sealed() {
        return noted() + notes.size() * LINE_TICKS;
    }

    private boolean counted() {
        return shown > sealed() + out.summary().seals() * STAMP_TICKS + 10;
    }

    @Override
    void layout(int w, int h) {
        if (!counted()) {
            return;
        }
        int y = h - (w < 400 ? 14 : 22);
        String go = out.finale() ? "Go home" : "Next contract";
        BuildingDef offer = mayBuy ? Goals.affordable(profile) : null;
        int gap = 18;
        int home = PixelFont.width("Title");
        int on = PixelFont.width(go) + 12;
        int x = w / 2 + 8;
        if (offer != null) {
            int level = profile.level(offer.id()) + 1;
            String label = level == 1 ? "Hold to build the " + offer.name() : "Hold for " + offer.name() + " level " + level;
            Cost cost = offer.cost(level);
            int price = priceWidth(cost) + 6;
            int width = PixelFont.width(label) + 12;
            if (home + on + width + price + 2 * gap <= w - 16) {
                width += price;
            } else {
                price = 0;
            }
            // All three in the middle.
            x = (w - home - on - width - 2 * gap) / 2 + home + gap;
            buy(offer, label, price > 0 ? cost : null, x + on + gap, y - 4, width);
        }
        buttons.primary("next", go, x + 6, y, () -> services.screens().show(out.finale() ? new EndingScreen(services, out.ticks())
                : TitleScreen.play(services)));
        buttons.text("title", "Title", x - gap - home, y, this::back);
        if (buttons.focus() == null) {
            // Never the purchase: nobody should pay by accident.
            buttons.focus("next");
        }
    }

    private void buy(BuildingDef offer, String label, Cost cost, int x, int y, int w) {
        buttons.add("buy", x, y, w, 15, () -> buy(offer.id())).hold(HOLD).plain().paint((c, bx, by, on) -> {
            c.fill(bx - 1, by - 1, w + 2, 17, on ? Palette.EMBER[5] : Palette.INK[0], 1);
            c.fill(bx, by, w, 15, Palette.BRASS[1], 1);
            if (on) {
                c.fill(bx, by, w * buttons.held01(), 15, Palette.EMBER[3], 1);
            }
            c.text(label, bx + 6, by + 4, Palette.BONE[5]);
            if (cost != null) {
                price(c, cost, bx + w - 4, by + 4, Palette.BONE[5], false);
            }
        });
    }

    /** Pays from what is saved, not from what is shown: the file is the truth. */
    private void buy(String id) {
        Profile after = Purchases.building(services.saves().load().profile(), id);
        if (after == null) {
            services.audio().ui("sfx.ui_deny");
            return;
        }
        boolean safe = true;
        try {
            services.saves().save(after);
        } catch (IOException | RuntimeException e) {
            safe = false;
        }
        bought(id, after);
        services.audio().ui("sfx.upgrade");
        if (!safe) {
            PlayScreen.unsaved(services, "Your purchase is kept while the game is open, but the disk refused it.");
        }
    }

    /** Counts no longer. */
    void hurry() {
        shown = 100_000;
    }

    /** Shows a purchase that is done. */
    void bought(String id, Profile after) {
        BuildingDef def = Buildings.ALL.get(id);
        int level = after.level(id);
        title = def.name() + (level == 1 ? " built" : " level " + level);
        built = title + ": " + Goals.gain(def, level);
        paidFrom = profile.bank();
        profile = after;
        boughtAt = age;
    }

    /** Falls from what was there to what is left. */
    private Map<String, Integer> vault() {
        float t = services.settings().reduceMotion ? 1 : Math.clamp((age - boughtAt) / (float) PAYING, 0, 1);
        if (t == 1) {
            return profile.bank();
        }
        Map<String, Integer> now = new HashMap<>();
        paidFrom.forEach((ore, n) -> now.put(ore, Math.round(n + (profile.banked(ore) - n) * t)));
        return now;
    }

    @Override
    void back() {
        if (counted()) {
            services.screens().show(new TitleScreen(services));
        }
    }

    @Override
    public void tick(InputState in) {
        shown++;
        if (!counted()) {
            if (shown > DEAF && in.fresh() != 0) {
                hurry();
                in.spend();
            } else {
                sounds();
            }
        }
        super.tick(in);
    }

    private void sounds() {
        int counting = sealed();
        if (shown <= counting && shown % LINE_TICKS == 0) {
            int note = (shown - noted()) / LINE_TICKS - 1;
            // The sum of all feats rings, their names tick.
            services.audio().ui(note >= 0 && notes.get(note).text().startsWith(FEATS) ? "sfx.feat" : "sfx.bank_tick");
        } else if (shown > counting && (shown - counting) % STAMP_TICKS == 0 && (shown - counting) / STAMP_TICKS <= out.summary().seals()) {
            services.audio().ui("sfx.stamp");
        }
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 1);
        c.dim(out.end() == RunPhase.EXTRACTED ? Palette.EMBER[1] : Palette.SLATE[1], 0.35f);
    }

    @Override
    void paint(Canvas c) {
        boolean compact = c.w() < 400;
        String name = switch (out.end()) {
            case EXTRACTED -> "Contract fulfilled";
            case FAILED -> "Lost in the deep";
            default -> "Expedition left";
        };
        boolean fresh = age - boughtAt < BUILT;
        c.labelCentered(fresh ? title : name, c.w() / 2f, compact ? 5 : 12, fresh || out.end() == RunPhase.EXTRACTED ? Palette.EMBER[5] : Palette.BONE[4], 2);
        int w = Math.min(400, c.w() - 16);
        int x = (c.w() - w) / 2;
        int y = compact ? 26 : 38;
        int h = c.h() - y - (compact ? 23 : 34);
        c.fill(x + 3, y + 3, w, h, Palette.INK[0], 0.6f);
        c.fill(x, y, w, h, Palette.BONE[4], 1);
        c.frame(x, y, w, h, Palette.BONE[2]);
        c.text(ContractTypes.ALL.get(out.spec().contractId()).name() + ", tier " + out.spec().tier()
                + (out.spec().hazard() > 1 ? ", Hazard " + out.spec().hazard() : ""), x + 8, y + 6, Palette.LEATHER[3]);
        c.textRight(Texts.clock(out.ticks() / 60f), x + w - 8, y + 6, Palette.LEATHER[3]);
        c.fill(x + 8, y + 17, w - 16, 1, Palette.BONE[2], 1);
        int column = w / 2 - 14;
        int step = compact ? 10 : 12;
        boolean won = out.end() == RunPhase.EXTRACTED;
        boolean dead = out.summary().killedBy() != null;
        int right = x + w / 2 + 8;
        int row = y + 23;
        if (won) {
            row = list(c, "Reward", out.summary().reward().units(), right, row, x + w - 8, Palette.FUNGUS[2]) + 5;
        } else if (!out.lost().isEmpty()) {
            row = list(c, out.crate() ? "Lost: the bag and the crate" : "Lost with the bag", out.lost(), right, row, x + w - 8, Palette.FLESH[3]) + 5;
        }
        row = list(c, won ? "In the Vault" : "Safe in the Vault", vault(), right, row, x + w - 8, Palette.INK[1]) + (compact ? 0 : 5);
        int floor = y + h - (out.summary().seals() > 0 ? compact ? 28 : 34 : 5);
        if (!won) {
            floor = next(c, right, row, floor, x + w - 8 - right);
        }
        // What comes next, or what the end came from, always has its place, if need be instead of how the ore was won.
        List<Line> goal = won ? goal(column) : advised(column);
        int kept = won ? goal.size() * 10 + 7 : dead ? causeHeight(column) : 0;
        int room = (h - 18 - kept - 25) / step;
        int over = Math.max(0, notes.size() - fit(notes, floor - row));
        // Feats that find no room on the right go below the table, which then gives up how the ore was won.
        List<Row> table = shown(compact, dead ? room : Math.max(Math.min(room, 3), room - over));
        for (int i = 0; i < table.size(); i++) {
            float progress = Math.clamp((shown - i * LINE_TICKS) / (float) LINE_TICKS, 0, 1);
            if (progress > 0) {
                Row r = table.get(i);
                String count = Integer.toString(Math.round(r.count() * progress));
                c.text(r.name().equals(LOST) && PixelFont.width(LOST + count) + 6 > column ? "Ore lost" : r.name(), x + 8, y + 23 + i * step, Palette.INK[1]);
                c.textRight(count, x + 8 + column, y + 23 + i * step, r.rgb());
                if (r.best() && progress == 1) {
                    best(c, x + 8 + column - PixelFont.width(count) - 6, y + 23 + i * step);
                }
            }
        }
        int y1 = y + 25 + table.size() * step;
        if (counted() && dead) {
            y1 = cause(c, x + 8, y1, column);
        } else if (dead) {
            y1 += causeHeight(column);
        }
        String assist = assist(out.damageTaken(), services.settings().speed());
        String seed = "Seed " + out.spec().seed();
        String foot = assist == null ? seed : seed + "   " + assist;
        c.text(PixelFont.width(foot) > column ? PixelFont.fit(assist == null ? seed : assist, column) : foot, x + 8, y + h - 13, Palette.LEATHER[3]);
        int line = y + h - 18 - goal.size() * 10;
        boolean advise = line >= y1 && !goal.isEmpty();
        notes(c, right, row, x + w - 8 - right, floor, x + 8, y1 + 1, column, (advise ? line : y + h - 13) - 3);
        if (counted()) {
            // A cause of death says more than general advice.
            for (Line l : advise ? goal : List.<Line>of()) {
                c.text(l.text(), x + 8, line, l.rgb());
                line += 10;
            }
            if (won && Goals.next(profile) != null) {
                progress(c, x + 8, y + h - 18, column, Goals.share(profile));
            }
        }
        stamps(c, right, y + h - (compact ? 28 : 34));
    }

    /** What was bought here and what comes next. */
    private List<Line> goal(int width) {
        List<Line> all = new ArrayList<>();
        if (built != null) {
            PixelFont.wrap(built, width).forEach(l -> all.add(new Line(l, Palette.FUNGUS[2])));
        }
        String next = out.end() == RunPhase.EXTRACTED ? advice(out, Goals.next(profile)) : Goals.next(profile);
        if (next != null && services.canvas().w() < 400) {
            // Little room, and the button below says the rest.
            next = next.replaceFirst("^(Well done\\. )?You can afford the ", "");
        }
        if (next != null) {
            PixelFont.wrap(next, width).forEach(l -> all.add(new Line(l, Palette.EMBER[2])));
        }
        return all;
    }

    /** The next goal, at the bottom, for a run that did not end well. Returns where it begins. */
    private int next(Canvas c, int x, int above, int bottom, int width) {
        List<Line> lines = goal(width);
        if (bottom - lines.size() * 10 - 4 < above && built != null) {
            // The title has said what was built.
            lines = lines.stream().filter(l -> l.rgb() != Palette.FUNGUS[2]).toList();
        }
        int top = bottom - lines.size() * 10 - 4;
        if (lines.isEmpty() || top < above) {
            return bottom;
        }
        for (int i = 0; i < lines.size(); i++) {
            c.text(lines.get(i).text(), x, top + i * 10, lines.get(i).rgb());
        }
        progress(c, x, bottom - 4, width, Goals.share(profile));
        return top - 2;
    }

    /** How many of these fit one below the other. */
    private static int fit(List<Note> some, int height) {
        int left = height;
        int n = 0;
        while (n < some.size() && left >= some.get(n).height()) {
            left -= some.get(n).height();
            n++;
        }
        return n;
    }

    /** Commissions and feats of this run, then the feat that is nearly done: on the right, and what does not fit there on the left. */
    private void notes(Canvas c, int x, int top, int width, int bottom, int x2, int top2, int width2, int bottom2) {
        List<Note> some = folded(notes, bottom - top, bottom2 - top2);
        int first = fit(some, bottom - top);
        int room = first + fit(some.subList(first, some.size()), bottom2 - top2);
        int y = top;
        for (int i = 0; i < Math.min(room, some.size()); i++) {
            if (i == first) {
                y = top2;
            }
            if (shown >= noted() + (i + 1) * LINE_TICKS) {
                note(c, some.get(i), i < first ? x : x2, y, i < first ? width : width2);
            }
            y += some.get(i).height();
        }
    }

    /** As much of it as fits into two places of these heights, with a last line that says how many feats are missing. */
    private static List<Note> folded(List<Note> all, int height, int height2) {
        List<Note> some = new ArrayList<>(all);
        if (room(some, height, height2) < some.size() && some.getLast().share() > 0) {
            some.removeLast();
        }
        long feats = some.stream().filter(n -> n.glyph() == Glyph.SEAL).count();
        if (room(some, height, height2) < some.size() && feats == 1) {
            // The line of the only one says it all.
            some.removeIf(n -> n.text().startsWith(FEATS));
        }
        int room = room(some, height, height2);
        if (room == some.size() || room == 0 || feats == 0) {
            return some.subList(0, room);
        }
        Note sum = some.stream().filter(n -> n.text().startsWith(FEATS)).findFirst().orElse(some.getLast());
        some = new ArrayList<>(some.subList(0, room - 1));
        long named = some.stream().filter(n -> n.glyph() == Glyph.SEAL).count();
        String text = feats - named + (named > 0 ? " more" : "") + (feats - named > 1 ? " feats" : " feat");
        some.add(new Note(Glyph.SEAL, text, text, Palette.FUNGUS[2], 0, some.contains(sum) ? null : sum.pay()));
        return some;
    }

    private static int room(List<Note> some, int height, int height2) {
        int first = fit(some, height);
        return first + fit(some.subList(first, some.size()), height2);
    }

    private static void note(Canvas c, Note n, int x, int y, int width) {
        int from = n.glyph() == null ? 0 : 11;
        if (n.glyph() != null) {
            c.glyph(n.glyph(), x, y);
        }
        int pay = n.pay() == null ? 0 : priceWidth(n.pay()) + 4;
        boolean told = n.text().startsWith(FEATS);
        String text = PixelFont.width(n.text()) > width - from - (told ? 0 : pay) ? n.brief() : n.text();
        if (told && text.equals(n.text())) {
            pay = 0;
        }
        if (PixelFont.width(text) > width - from - pay) {
            // Which one it was says more than what it paid; the sum stands above.
            pay = 0;
        }
        c.text(PixelFont.fit(text, width - from), x + from, y, n.rgb());
        if (pay > 0) {
            price(c, n.pay(), x + width, y, n.rgb(), true);
        }
        if (n.share() > 0) {
            progress(c, x, y + 10, width, n.share());
        }
    }

    private static int priceWidth(Cost cost) {
        return cost.units().values().stream().mapToInt(n -> 10 + PixelFont.width(Integer.toString(n)) + 5).sum() - 5;
    }

    /** Marks and amounts in one line that ends at {@code right}. */
    private static void price(Canvas c, Cost cost, float right, float y, int rgb, boolean paper) {
        float x = right - priceWidth(cost);
        for (Map.Entry<String, Integer> e : cost.units().entrySet().stream().sorted(Comparator.comparingInt(e -> ORDER.indexOf(e.getKey()))).toList()) {
            String n = e.getValue().toString();
            if (paper) {
                c.fill(x - 1, y - 1, 9, 9, Palette.BONE[1], 1);
            }
            c.glyph(Glyph.ofResource(e.getKey()), x, y);
            c.text(n, x + 10, y, rgb);
            x += 15 + PixelFont.width(n);
        }
    }

    private static final String FEATS = "Feats";

    private static List<Note> notes(Outcome out) {
        List<Note> all = new ArrayList<>();
        out.goals().stream().limit(3).forEach(g -> all.add(new Note(Glyph.CHECK, "Commission: " + g, g, Palette.FUNGUS[2], 0, null)));
        List<Feat> fresh = out.fresh();
        if (!fresh.isEmpty()) {
            Cost sum = out.featPay();
            String told = sum.units().entrySet().stream().sorted(Comparator.comparingInt(e -> ORDER.indexOf(e.getKey()))).map(e -> e.getValue() + " " + Resources.ALL.get(e.getKey()).name().toLowerCase(Locale.ROOT))
                    .collect(Collectors.joining(", "));
            all.add(new Note(null, FEATS + " +" + told, FEATS + " +", Palette.LEATHER[3], 0, sum));
        }
        fresh.forEach(f -> all.add(new Note(Glyph.SEAL, f.name(), f.name(), Palette.FUNGUS[2], 0, Feats.pay(f, out.profile()))));
        FeatView near = nearly(out.feats());
        if (near != null) {
            String text = Feats.ALL.get(near.id()).name() + ": " + FeatsScreen.count(near);
            all.add(new Note(null, text, text, Palette.LEATHER[3], near.share(), null));
        }
        return all;
    }

    /** The feat nearest to done that this run brought closer, or null. */
    static FeatView nearly(List<FeatView> feats) {
        return FeatsScreen.nearest(feats).stream().filter(v -> v.moved() && v.share() >= NEARLY).findFirst().orElse(null);
    }

    /** A thin bar on paper. */
    private static void progress(Canvas c, int x, int y, int w, float share) {
        c.fill(x, y, w, 2, Palette.BONE[2], 1);
        c.fill(x, y, Math.round(w * Math.clamp(share, 0, 1)), 2, Palette.EMBER[3], 1);
    }

    /** The stamp beside a number that no earlier expedition reached, ending at x. */
    private static void best(Canvas c, int x, int y) {
        int w = PixelFont.width("Best") + 6;
        c.fill(x - w, y - 2, w, 11, Palette.FUNGUS[2], 1);
        c.text("Best", x - w + 3, y, Palette.BONE[5]);
    }

    /** "Assist: damage 50%, speed 80%", or null if none was used. */
    static String assist(float damage, float speed) {
        List<String> parts = new ArrayList<>();
        if (damage < 0.995f) {
            parts.add("damage " + Math.round(damage * 100) + "%");
        }
        if (speed < 0.995f) {
            parts.add("speed " + Math.round(speed * 100) + "%");
        }
        return parts.isEmpty() ? null : "Assist: " + String.join(", ", parts);
    }

    /** The last ones that fit: what was brought home and killed, and the marks. With large text a death leaves room for no more than one mark. */
    private List<Row> shown(boolean compact, int room) {
        List<Row> some = rows;
        if (compact) {
            int marks = rows.size() - marksFrom();
            Row extra = marks == 0 ? null : rows.subList(marksFrom(), rows.size()).stream().filter(Row::best).findFirst().orElse(rows.get(marksFrom()));
            some = new ArrayList<>(rows.subList(0, marksFrom()));
            if (extra != null && room > 2) {
                some.add(extra);
            }
        }
        int most = Math.max(2, room);
        return some.subList(Math.max(0, some.size() - most), some.size());
    }

    private int marksFrom() {
        int i = 0;
        while (!rows.get(i++).name().equals("Kills")) {
            // Kills are always there.
        }
        return i;
    }

    /** After a loss; the next goal stands on the right already. */
    private List<Line> advised(int column) {
        String next = Goals.next(profile);
        String advice = advice(out, next);
        return advice.equals(next) ? List.of() : PixelFont.wrap(advice, column).stream().map(l -> new Line(l, Palette.EMBER[2])).toList();
    }

    /** What did it, what helps against it, and what hurt most. Returns where it ends. */
    private int cause(Canvas c, int x, int y, int width) {
        String by = out.summary().killedBy();
        int row = y;
        for (String l : PixelFont.wrap(Causes.death(by, out.own()), width)) {
            c.text(l, x, row, Palette.FLESH[3]);
            row += 10;
        }
        for (String l : PixelFont.wrap(Causes.of(by).counter(), width)) {
            c.text(l, x, row, Palette.INK[1]);
            row += 10;
        }
        row += 2;
        for (String l : PixelFont.wrap("Most damage: " + Causes.most(out.summary().hurtBy(), 3), width)) {
            c.text(l, x, row, Palette.LEATHER[3]);
            row += 10;
        }
        return row;
    }

    private int causeHeight(int width) {
        String by = out.summary().killedBy();
        return 12 + 10 * (PixelFont.wrap(Causes.death(by, out.own()), width).size() + PixelFont.wrap(Causes.of(by).counter(), width).size()
                + PixelFont.wrap("Most damage: " + Causes.most(out.summary().hurtBy(), 3), width).size());
    }

    private static String advice(Outcome out, String next) {
        return advice(out.end(), out.spec(), out.summary().banked(), next, out.lost().values().stream().mapToInt(i -> i).sum());
    }

    /** One thing to do differently, or to do next. Null after a win with nothing left to build. */
    static String advice(RunPhase end, RunSpec spec, int banked, String next, int lost) {
        if (end == RunPhase.EXTRACTED) {
            return spec.firstRun() && next != null ? "Well done. " + next : next;
        }
        if (banked == 0) {
            return lost == 0 ? "Stay close to the shaft at first. The contract waits for you."
                    : "Bank earlier: at 40 ore wake a gate, go home and step on the Vault pad.";
        }
        return next != null && next.startsWith("You can afford") ? next : "Every banked bag makes the next run easier.";
    }

    /** Amounts in a grid of three columns. Returns where it ends. */
    private static int list(Canvas c, String title, Map<String, Integer> units, int x, int y, int right, int rgb) {
        c.text(title, x, y, Palette.LEATHER[3]);
        int row = y + 11;
        List<Map.Entry<String, Integer>> held = units.entrySet().stream().filter(e -> e.getValue() > 0 && Resources.ALL.has(e.getKey()))
                .sorted(Comparator.comparingInt(e -> ORDER.indexOf(e.getKey()))).toList();
        if (held.isEmpty()) {
            c.text("Nothing", x, row, Palette.LEATHER[3]);
            return row + 11;
        }
        int column = (right - x) / 3;
        for (int i = 0; i < held.size(); i++) {
            int at = x + i % 3 * column;
            int line = row + i / 3 * 11;
            c.fill(at - 1, line - 1, 9, 9, Palette.BONE[1], 1);
            c.glyph(Glyph.ofResource(held.get(i).getKey()), at, line);
            c.text(held.get(i).getValue().toString(), at + 11, line, rgb);
        }
        return row + (held.size() + 2) / 3 * 11;
    }

    /** Guild Seals come down one by one, large at first. */
    private void stamps(Canvas c, int x, int y) {
        int counting = sealed();
        for (int i = 0; i < out.summary().seals(); i++) {
            int since = shown - counting - (i + 1) * STAMP_TICKS + 5;
            if (since < 0) {
                continue;
            }
            int size = services.settings().reduceMotion || since > 5 ? 0 : 5 - since;
            int cx = x + 14 + i * 32;
            int cy = y + 12;
            int r = 12 + size;
            for (int dy = -r; dy <= r; dy++) {
                int half = (int) Math.sqrt(r * r - dy * dy);
                c.fill(cx - half, cy + dy, 2 * half + 1, 1, Math.abs(dy) > r - 2 ? Palette.EMBER[2] : Palette.EMBER[3], 1);
            }
            c.fill(cx - r + 3, cy, 2 * r - 5, 1, Palette.EMBER[2], 1);
            c.fill(cx - 5, cy - 5, 11, 11, Palette.EMBER[2], 1);
            c.glyph(Glyph.SEAL, cx - 3, cy - 3);
        }
    }
}
