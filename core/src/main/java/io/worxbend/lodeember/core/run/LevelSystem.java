package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.Commissions;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Glimmer, in-run levels and the cards they offer, game-design.md section 13. */
final class LevelSystem {
    private static final int CARDS = 3;
    /** The first two levels are cheap, so that a new expedition has a card in its hand at once. */
    private static final int[] FIRST = {6, 10};
    /** Every so many levels a hand without common cards. */
    private static final int BETTER_EVERY = 5;
    /** Ticks of fighting between two hands of cards in the siege. */
    static final int SIEGE_BREAK = 240;

    private final Expedition run;
    private final Rng rng;
    private int level = 1;
    private int glimmer;
    /** Choices earned and not made yet, the open one first: the least rarity each deals. */
    private final Deque<UpgradeDef.Rarity> choices = new ArrayDeque<>();
    /** For each of {@link #choices}: did it come without a level? */
    private final Deque<Boolean> free = new ArrayDeque<>();
    /** One reroll more for those the guild knows well. */
    private final int thanks;
    private int rerollsUsed;
    private List<Card> offer = List.of();
    /** Ticks until the next hand may open, see {@link #SIEGE_BREAK}. */
    private int rest;

    LevelSystem(Expedition run) {
        this.run = run;
        rng = run.rng("cards");
        thanks = Commissions.finished(run.profile()) >= Commissions.REROLL_AFTER ? 1 : 0;
    }

    /** A level also patches the player up a little, so that fighting on is worth it. */
    private static final int HEAL = 15;
    /** For those who want none of the cards. */
    private static final int SKIP_HEAL = 20;

    static int glimmerFor(int level) {
        return level <= FIRST.length ? FIRST[level - 1] : 12 + 4 * (level - 1);
    }

    void gain(int units) {
        glimmer += units;
        while (glimmer >= glimmerFor(level)) {
            glimmer -= glimmerFor(level);
            level++;
            choices.add(level % BETTER_EVERY == 0 ? UpgradeDef.Rarity.RARE : UpgradeDef.Rarity.COMMON);
            free.add(false);
            // The cards lie on the table before anybody hears of the level, unless the siege makes them wait.
            open();
            run.player().heal(HEAL);
            run.events().emit(new GameEvent.LevelUp(level));
            run.events().cue("sfx.level_up", run.player().body().centerX(), run.player().body().centerY());
        }
    }

    /** A choice without a level. */
    void freeChoice() {
        freeChoice(UpgradeDef.Rarity.COMMON);
    }

    /** @param least no card below this, as long as there are enough others */
    void freeChoice(UpgradeDef.Rarity least) {
        choices.add(least);
        free.add(true);
        open();
    }

    /** Opens a hand that had to wait: when its time has come, or at once when the siege is over. */
    void tick() {
        rest = fighting() ? Math.max(0, rest - 1) : 0;
        if (!choices.isEmpty() && offer.isEmpty() && rest == 0) {
            open();
            run.events().cue("sfx.level_up", run.player().body().centerX(), run.player().body().centerY());
        }
    }

    private boolean fighting() {
        return run.phase() == RunPhase.SIEGE && run.siegeLeft() > 0;
    }

    /** The hand is played. In the siege the next one waits, so that cards do not chop up the fight. */
    private void close() {
        offer = List.of();
        choices.remove();
        free.remove();
        rest = fighting() ? SIEGE_BREAK : 0;
    }

    private void open() {
        if (!choices.isEmpty() && offer.isEmpty() && rest == 0) {
            offer = deal(Set.of());
        }
    }

    /** @param not cards to leave out if there are enough without them */
    private List<Card> deal(Set<String> not) {
        List<Card> hand = new ArrayList<>();
        // The loadout can change during a run, so it is looked up for every hand.
        List<UpgradeDef> left = Upgrades.ALL.all().stream().filter(u -> !u.id().equals(Upgrades.FILLER)
                && run.stats().rank(u.id()) < u.ranks() && u.needs().met(run.profile(), level)).toList();
        left = narrowed(left, u -> u.rarity().compareTo(choices.getFirst()) >= 0);
        left = new ArrayList<>(narrowed(left, u -> !not.contains(u.id())));
        while (hand.size() < CARDS) {
            UpgradeDef next = left.isEmpty() ? Upgrades.ALL.get(Upgrades.FILLER) : draw(left);
            left.remove(next);
            hand.add(new Card(next.id(), run.stats().rank(next.id()) + 1));
        }
        return List.copyOf(hand);
    }

    private static List<UpgradeDef> narrowed(List<UpgradeDef> from, Predicate<UpgradeDef> wanted) {
        List<UpgradeDef> some = from.stream().filter(wanted).toList();
        return some.size() >= CARDS ? some : from;
    }

    /** Rarity first, among those that still have cards, then any card of it. */
    private UpgradeDef draw(List<UpgradeDef> left) {
        int total = 0;
        for (UpgradeDef.Rarity r : UpgradeDef.Rarity.values()) {
            total += has(left, r) ? r.weight : 0;
        }
        int at = rng.below(total);
        for (UpgradeDef.Rarity r : UpgradeDef.Rarity.values()) {
            if (has(left, r)) {
                at -= r.weight;
                if (at < 0) {
                    List<UpgradeDef> same = left.stream().filter(u -> u.rarity() == r).toList();
                    return same.get(rng.below(same.size()));
                }
            }
        }
        throw new IllegalStateException("Rarity weights do not add up");
    }

    private static boolean has(List<UpgradeDef> left, UpgradeDef.Rarity rarity) {
        return left.stream().anyMatch(u -> u.rarity() == rarity);
    }

    void pick(int index) {
        if (index < 0 || index >= offer.size()) {
            return;
        }
        Card card = offer.get(index);
        close();
        run.sheet().addRank(card.upgradeId());
        float x = run.player().body().centerX();
        float y = run.player().body().centerY();
        switch (card.upgradeId()) {
            case "up.thick_hide" -> run.player().heal(20);
            case Upgrades.FILLER -> {
                run.player().heal(30);
                run.loot().drop("res.iron", 10, x, y);
            }
            default -> { }
        }
        run.events().emit(new GameEvent.Acquired(card.upgradeId(), card.rank()));
        run.events().cue("sfx.card_pick", x, y);
        open();
    }

    /** None of them: a little health instead. */
    void skip() {
        if (offer.isEmpty()) {
            return;
        }
        close();
        run.player().heal(SKIP_HEAL);
        float x = run.player().body().centerX();
        float y = run.player().body().centerY();
        run.events().cue("vfx.heal", x, y);
        run.events().cue("sfx.pickup", x, y);
        open();
    }

    void reroll() {
        if (offer.isEmpty()) {
            return;
        }
        if (rerollsLeft() == 0) {
            run.notice("msg.limit_reached");
            return;
        }
        rerollsUsed++;
        dealAgain();
    }

    void dealAgain() {
        offer = deal(offer.stream().map(Card::upgradeId).collect(Collectors.toUnmodifiableSet()));
    }

    int rerollsLeft() {
        return Math.max(0, Math.round(run.stats().get(Stat.REROLLS)) + thanks - rerollsUsed);
    }

    /** Choices still waiting and how good each must be; the open hand is hashed by its cards. */
    int hiddenState() {
        int h = rerollsUsed * 31 + rest;
        for (UpgradeDef.Rarity least : choices) {
            h = h * 31 + least.ordinal() + 1;
        }
        for (boolean gift : free) {
            h = h * 31 + (gift ? 1 : 0);
        }
        return h;
    }

    boolean choosing() {
        return !offer.isEmpty();
    }

    List<Card> offer() {
        return offer;
    }

    /** Is the open hand one that no level brought? */
    boolean offerFree() {
        return !offer.isEmpty() && free.getFirst();
    }

    int level() {
        return level;
    }

    float progress01() {
        return glimmer / (float) glimmerFor(level);
    }
}
