package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.phys.Yield;
import java.util.List;

/** From broken ore cells to nuggets, bag and bank. */
public interface Loot {
    /** How ore was won; decides the yield and is counted for the summary. */
    enum Method { DRILLED, MELTED, BLASTED, RIG, SHOT }

    void tick();

    /** Turns broken cells into nuggets at a point, by the yield rules. Cells that are not ore are ignored. */
    void mined(Yield yield, Method method, float x, float y);

    /** Ore destroyed for nothing, by enemies or the tide. Only counted for the summary. */
    void wasted(Yield yield);

    void drop(String resourceId, int units, float x, float y);

    /** Straight into the bag, for molten gold from the siphon; counts as {@link Method#MELTED}. Returns what fitted. */
    int stow(String resourceId, int units);

    /** Takes a cost from the bag, and at the base also from the bank. False, and nothing taken, if it cannot be paid. */
    boolean pay(Cost cost);

    boolean canPay(Cost cost);

    BagView bag();

    List<Nugget> nuggets();
}
