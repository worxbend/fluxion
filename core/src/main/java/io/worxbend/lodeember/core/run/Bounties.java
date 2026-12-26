package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.phys.Body;

/** What some of the dead leave behind besides glimmer: game-design.md section 20. */
final class Bounties {
    static final String LODEBACK = "enm.lodeback";
    /** Records of the kinds killed at least once start with this and end with the id of the enemy. */
    static final String SEEN = "seen.";
    /** Lodebacks that carry something rare, in one expedition. */
    static final int RARE = 2;
    private static final int NEW_KIND = 8;

    private final Expedition run;
    private int lodebacks;
    /** Hands to deal at the end of the tick: nothing may stop the run in the middle of one. */
    private int owed;

    Bounties(Expedition run) {
        this.run = run;
        run.events().on(GameEvent.EnemyKilled.class, this::killed);
    }

    private void killed(GameEvent.EnemyKilled k) {
        if (k.type().equals(LODEBACK) && lodebacks < RARE) {
            lodebacks++;
            owed++;
        }
        String seen = SEEN + k.type();
        if (!run.profile().records().containsKey(seen)) {
            // Goes to disk with the next thing that does.
            run.bank().change(run.profile().withRecord(seen, 1));
            run.loot().drop(LootSystem.GLIMMER, NEW_KIND, k.x(), k.y());
            run.notice("msg.joy." + SEEN + k.type());
        }
    }

    void tick() {
        while (owed > 0) {
            owed--;
            Body b = run.player().body();
            // The cards lie on the table before anybody hears of them.
            run.levels().freeChoice(UpgradeDef.Rarity.RARE);
            run.notice("msg.joy.lodeback");
            run.events().cue("sfx.feat", b.centerX(), b.centerY());
        }
    }

    int hiddenState() {
        return lodebacks * 31 + owed;
    }
}
