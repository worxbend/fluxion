package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Stats;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Upgrades;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Works out every {@link Stat} as (base or set value + additions) x (1 + sum of percentages). */
public final class StatSheet implements Stats {
    private final Map<String, Integer> ranks = new LinkedHashMap<>();
    private final float[] value = new float[Stat.values().length];
    private Profile profile;

    public StatSheet(Profile profile) {
        this.profile = profile;
        recompute();
    }

    @Override
    public float get(Stat stat) {
        return value[stat.ordinal()];
    }

    @Override
    public int rank(String upgradeId) {
        return ranks.getOrDefault(upgradeId, 0);
    }

    @Override
    public Stats with(String upgradeId) {
        StatSheet next = new StatSheet(profile);
        next.ranks.putAll(ranks);
        next.addRank(upgradeId);
        return next;
    }

    /** Call after a building was upgraded. */
    public void use(Profile newProfile) {
        profile = newProfile;
        recompute();
    }

    public void addRank(String upgradeId) {
        ranks.merge(Upgrades.ALL.get(upgradeId).id(), 1, Integer::sum);
        recompute();
    }

    private void recompute() {
        float[] flat = new float[value.length];
        float[] percent = new float[value.length];
        for (Stat s : Stat.values()) {
            value[s.ordinal()] = s.base;
        }
        Arrays.fill(percent, 1);
        for (BuildingDef b : Buildings.ALL.all()) {
            b.bonuses(profile.level(b.id())).forEach(x -> apply(x, 1, flat, percent));
        }
        ranks.forEach((id, n) -> Upgrades.ALL.get(id).bonuses().forEach(x -> apply(x, n, flat, percent)));
        for (int i = 0; i < value.length; i++) {
            value[i] = (value[i] + flat[i]) * Math.max(0, percent[i]);
        }
    }

    private void apply(Bonus b, int times, float[] flat, float[] percent) {
        int i = b.stat().ordinal();
        switch (b.op()) {
            case SET -> value[i] = b.amount();
            case ADD -> flat[i] += times * b.amount();
            case PERCENT -> percent[i] += times * b.amount();
        }
    }
}
