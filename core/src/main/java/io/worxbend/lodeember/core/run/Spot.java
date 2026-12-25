package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Prop;

/**
 * A prop and what E does there.
 *
 * @param reach how far to the side of its centre the player may stand; 0 if it is only to look at
 * @param use what core does when E is pressed; null if the client opens something instead
 */
record Spot(Prop prop, int reach, Runnable use) {
    static Spot scenery(Prop prop) {
        return new Spot(prop, 0, null);
    }
}
