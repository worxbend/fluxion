package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** Glimmer, in-run levels and the cards they offer, game-design.md section 13. */
final class LevelSystem {
    private static final int CARDS = 3;

    private final Expedition run;
    private final Rng rng;
    private int level = 1;
    private int glimmer;
    /** Choices earned and not made yet, the open one included. */
    private int choices;
    private int rerollsUsed;
    private List<Card> offer = List.of();

    LevelSystem(Expedition run) {
        this.run = run;
        rng = run.rng("cards");
    }

    /** A level also patches the player up a little, so that fighting on is worth it. */
    private static final int HEAL = 15;

    static int glimmerFor(int level) {
        return 14 + 5 * (level - 1);
    }

    void gain(int units) {
        glimmer += units;
        while (glimmer >= glimmerFor(level)) {
            glimmer -= glimmerFor(level);
            level++;
            choices++;
            run.player().heal(HEAL);
            run.events().emit(new GameEvent.LevelUp(level));
            run.events().cue("sfx.level_up", run.player().body().centerX(), run.player().body().centerY());
        }
        open();
    }

    /** A choice without a level, from a shrine. */
    void freeChoice() {
        choices++;
        open();
    }

    private void open() {
        if (choices > 0 && offer.isEmpty()) {
            offer = deal();
        }
    }

    private List<Card> deal() {
        List<Card> hand = new ArrayList<>();
        List<UpgradeDef> left = new ArrayList<>(Upgrades.ALL.all().stream()
                .filter(u -> !u.id().equals(Upgrades.FILLER) && run.stats().rank(u.id()) < u.ranks()).toList());
        while (hand.size() < CARDS) {
            UpgradeDef next = left.isEmpty() ? Upgrades.ALL.get(Upgrades.FILLER) : draw(left);
            left.remove(next);
            hand.add(new Card(next.id(), run.stats().rank(next.id()) + 1));
        }
        return List.copyOf(hand);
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
        offer = List.of();
        choices--;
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
        offer = deal();
    }

    int rerollsLeft() {
        return Math.max(0, Math.round(run.stats().get(Stat.REROLLS)) - rerollsUsed);
    }

    boolean choosing() {
        return !offer.isEmpty();
    }

    List<Card> offer() {
        return offer;
    }

    int level() {
        return level;
    }

    float progress01() {
        return glimmer / (float) glimmerFor(level);
    }
}
