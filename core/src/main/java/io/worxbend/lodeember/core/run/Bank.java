package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;
import java.util.Map;
import java.util.TreeMap;

/** The profile while a run is on: what is banked, built and owned, and when it goes to disk. */
final class Bank {
    private final StatSheet stats;
    private final ProfileWriter writer;
    /** Units brought home in this run, by resource; spending does not lower it. */
    private final Map<String, Integer> broughtHome = new TreeMap<>();
    private Profile profile;

    Bank(Profile profile, SaveStore saves, StatSheet stats) {
        this.profile = profile;
        this.stats = stats;
        writer = new ProfileWriter(saves);
    }

    Profile profile() {
        return profile;
    }

    /** Swaps the profile without writing it. */
    void change(Profile next) {
        profile = next;
        stats.use(next);
    }

    /** Swaps the profile and writes it soon. */
    void commit(Profile next) {
        change(next);
        writer.save(next);
    }

    /** Carried loot arrives at the Vault. */
    void bringHome(Map<String, Integer> units) {
        units.forEach((id, n) -> broughtHome.merge(id, n, Integer::sum));
        commit(plus(units));
    }

    /** The guild pays. */
    void reward(Cost pay, int seals) {
        commit(plus(pay.units()).withSeals(profile.seals() + seals));
    }

    private Profile plus(Map<String, Integer> units) {
        Map<String, Integer> sum = new TreeMap<>(profile.bank());
        units.forEach((id, n) -> sum.merge(id, n, Integer::sum));
        return profile.withBank(sum);
    }

    /** The profile after paying. The caller has checked that the bank covers it. */
    Profile minus(Cost cost) {
        Map<String, Integer> rest = new TreeMap<>(profile.bank());
        cost.units().forEach((id, n) -> rest.merge(id, -n, Integer::sum));
        rest.values().removeIf(n -> n == 0);
        return profile.withBank(rest);
    }

    int broughtHome(String resourceId) {
        return broughtHome.getOrDefault(resourceId, 0);
    }

    int broughtHome() {
        return broughtHome.values().stream().mapToInt(Integer::intValue).sum();
    }

    boolean takeFailure() {
        return writer.takeFailure();
    }

    void flush() {
        writer.flush();
    }

    void close() {
        writer.close();
    }
}
