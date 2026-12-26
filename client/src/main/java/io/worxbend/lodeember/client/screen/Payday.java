package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Rewards;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Counts loot from the bag into the Vault, ore by ore, and afterwards shows which buildings that pays for. */
final class Payday {
    private static final int LIFE = 100;
    static final int W = 136;
    private static final int ROW = 11;
    private static final int MOST_ROWS = 5;
    private static final int MOST_ARROWS = 3;
    private static final int LOOK_EVERY = 30;

    private record Row(Glyph glyph, String name, int units, int left, long banked) {}

    /** The bag as it was, because the event only tells the sum. */
    private final Map<String, Integer> carried = new TreeMap<>();
    private Map<String, Integer> paid = Map.of();
    /** The part of it that came last. Only this is counted; what came before is in. */
    private Map<String, Integer> latest = Map.of();
    private int age = LIFE;
    private int length;
    /** What can be bought since the last banking of this visit. */
    private List<Prop> shops = List.of();
    private boolean banked;
    private long tick;

    /** Every event of the run, in order. */
    void event(GameEvent event) {
        if (event instanceof GameEvent.PickedUp p && Resources.ALL.has(p.resourceId())) {
            carried.merge(p.resourceId(), p.units(), Integer::sum);
        }
    }

    /** Returns false if nobody knows what the units were. */
    boolean bank(int units) {
        if (units <= 0) {
            return true;
        }
        if (carried.isEmpty()) {
            return false;
        }
        Map<String, Integer> sum = new LinkedHashMap<>();
        carried.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).forEach(e -> sum.put(e.getKey(), e.getValue()));
        latest = Map.copyOf(sum);
        if (age < LIFE) {
            paid.forEach((id, n) -> sum.merge(id, n, Integer::sum));
        }
        carried.clear();
        paid = sum;
        age = 0;
        length = Rewards.bankTicks(units);
        banked = true;
        return true;
    }

    /** Once per tick of the run, after its events. */
    void tick(RunView run) {
        tick++;
        if (age < LIFE) {
            age++;
        }
        carried.clear();
        carried.putAll(run.bag().contents());
        Body b = run.player().body();
        banked &= run.layout().inBase(b.centerX(), b.footY()) && run.phase() != RunPhase.SURGE && run.phase() != RunPhase.SIEGE;
        if (!banked || age < length) {
            shops = List.of();
        } else if (shops.isEmpty() && age == length || tick % LOOK_EVERY == 0) {
            shops = run.props().stream().filter(p -> Buildings.ALL.has(p.type())
                    && BuildingScreen.refusal(Buildings.ALL.get(p.type()), run.profile()) == null).limit(MOST_ARROWS).toList();
        }
    }

    List<Prop> shops() {
        return shops;
    }

    /** What is still on its way of so many units. */
    static int left(int units, int age, int length) {
        return age >= length ? 0 : units - (int) ((long) units * age / length);
    }

    /** What the Vault shows meanwhile. Whoever spends it before the count is over sees nothing below zero. */
    static long inVault(long banked, int left) {
        return Math.max(0, banked - left);
    }

    /** What is still on its way of this ore. */
    int coming(String id) {
        return left(latest.getOrDefault(id, 0), age, length);
    }

    /** px it takes of so much room, 0 when there is nothing to show or no room for a row. */
    int height(int room) {
        int rows = Math.min(Math.min(MOST_ROWS, paid.size()), (room - 6) / ROW);
        return age >= LIFE || rows < 1 ? 0 : 6 + ROW * rows;
    }

    /** Draws as many rows as this height has room for. The Vault total runs up to what is really in it. */
    void draw(Canvas c, RunView run, int x, int top, int high) {
        c.panel(x, top, W, high);
        int row = top + 4;
        for (Row r : rows(run, (high - 6) / ROW)) {
            boolean counting = r.left > 0;
            if (r.glyph != null) {
                c.glyph(r.glyph, x + 5, row);
            }
            c.text(PixelFont.fit(r.name, 50), x + 16, row, Palette.BONE[4]);
            c.textRight(counting ? Integer.toString(r.left) : "+" + r.units, x + 92, row, Palette.BRASS[counting ? 5 : 4]);
            c.textRight(Long.toString(inVault(r.banked, r.left)), x + W - 5, row, Palette.FUNGUS[counting ? 5 : 4]);
            row += ROW;
        }
    }

    /** The largest first; what has no room is added up in the last one. */
    private List<Row> rows(RunView run, int most) {
        List<Row> rows = new ArrayList<>();
        int others = 0;
        int othersLeft = 0;
        long othersBanked = 0;
        boolean all = paid.size() <= most;
        for (Map.Entry<String, Integer> e : paid.entrySet()) {
            int has = run.profile().banked(e.getKey());
            if (all || rows.size() < most - 1) {
                rows.add(new Row(Glyph.ofResource(e.getKey()), Resources.ALL.get(e.getKey()).name(), e.getValue(), coming(e.getKey()), has));
            } else {
                others += e.getValue();
                othersLeft += coming(e.getKey());
                othersBanked += has;
            }
        }
        if (!all) {
            rows.add(new Row(null, "Other ore", others, othersLeft, othersBanked));
        }
        return rows;
    }
}
