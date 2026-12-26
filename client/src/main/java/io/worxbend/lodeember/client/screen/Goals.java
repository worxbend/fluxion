package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What to buy next at the base, said the same way by the guide, the HUD and the summary. */
final class Goals {
    /** The Hearth opens everything else; then what keeps a newcomer alive, then what makes the work quicker. */
    static final List<String> ORDER = List.of("bld.hearth", "bld.medbay", "bld.forge", "bld.vault", "bld.workshop", "bld.drafting",
            "bld.gatehouse", "bld.ramparts");
    /** What a missing Seal weighs against missing ore: about what a contract brings home. */
    private static final int SEAL = 60;

    private Goals() {}

    /** The first in {@link #ORDER} that can be bought right now, or null. */
    static BuildingDef affordable(Profile profile) {
        return ORDER.stream().map(Buildings.ALL::get).filter(d -> BuildingScreen.refusal(d, profile) == null).findFirst().orElse(null);
    }

    /** "You can afford the Medbay: 10 more health", or null if there is nothing to buy. */
    static String offer(Profile profile) {
        BuildingDef d = affordable(profile);
        return d == null ? null : "You can afford the " + named(d, profile) + ": " + gain(d, profile.level(d.id()) + 1);
    }

    /** The offer, or else what is missing for the nearest level: "1 more Seal and 9 coal: Hearth 2". Null with nothing left to build. */
    static String next(Profile profile) {
        String offer = offer(profile);
        if (offer != null) {
            return offer;
        }
        BuildingDef best = nearest(profile);
        if (best == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        int seals = seals(best, profile);
        if (seals > 0) {
            parts.add(seals + " more Seal" + (seals > 1 ? "s" : ""));
        }
        parts.addAll(ores(missing(best, profile)));
        if (seals == 0) {
            parts.set(0, parts.getFirst().replaceFirst(" ", " more "));
        }
        return and(parts) + ": " + named(best, profile);
    }

    /** How much of what {@link #next} speaks of is there already, 0 to 1. */
    static float share(Profile profile) {
        BuildingDef d = affordable(profile) == null ? nearest(profile) : null;
        if (d == null) {
            return 1;
        }
        int level = profile.level(d.id()) + 1;
        int price = d.cost(level).units().values().stream().mapToInt(i -> i).sum()
                + (d.id().equals("bld.hearth") ? Buildings.HEARTH_SEALS.get(level) * SEAL : 0);
        return 1 - far(d, profile) / (float) Math.max(1, price);
    }

    private static int far(BuildingDef d, Profile profile) {
        return seals(d, profile) * SEAL + missing(d, profile).values().stream().mapToInt(i -> i).sum();
    }

    /** The one that lacks least, or null with nothing left to build. */
    private static BuildingDef nearest(Profile profile) {
        BuildingDef best = null;
        int least = Integer.MAX_VALUE;
        for (String id : ORDER) {
            BuildingDef d = Buildings.ALL.get(id);
            int level = profile.level(id);
            if (level >= d.maxLevel() || !id.equals("bld.hearth") && level >= profile.level("bld.hearth")) {
                continue;
            }
            int far = far(d, profile);
            if (far < least) {
                least = far;
                best = d;
            }
        }
        return best;
    }

    /** What a building says when one stands before it: "Forge: level 2 ready", "Forge 2: after Hearth 2". */
    static String prompt(BuildingDef d, Profile profile) {
        int level = profile.level(d.id());
        String refusal = BuildingScreen.refusal(d, profile);
        if (refusal == null) {
            return d.name() + ": " + (level == 0 ? "ready to build" : "level " + (level + 1) + " ready");
        }
        if (level >= d.maxLevel()) {
            return d.name() + ": fully upgraded";
        }
        int seals = seals(d, profile);
        if (seals > 0) {
            return named(d, profile) + ": after " + seals + " more Seal" + (seals > 1 ? "s" : "");
        }
        if (!refusal.startsWith("Not enough")) {
            return named(d, profile) + ": after Hearth " + (level + 1);
        }
        List<String> ores = ores(missing(d, profile));
        return named(d, profile) + ": " + (ores.size() > 2 ? "a little more ore" : and(ores)) + " to go";
    }

    /** "Medbay" while it is not there, "Medbay 2" for a level. */
    private static String named(BuildingDef d, Profile profile) {
        int level = profile.level(d.id()) + 1;
        return d.name() + (level == 1 ? "" : " " + level);
    }

    private static int seals(BuildingDef d, Profile profile) {
        return d.id().equals("bld.hearth") ? Math.max(0, Buildings.HEARTH_SEALS.get(profile.level(d.id()) + 1) - profile.seals()) : 0;
    }

    private static Map<String, Integer> missing(BuildingDef d, Profile profile) {
        Map<String, Integer> out = new LinkedHashMap<>();
        d.cost(profile.level(d.id()) + 1).units().forEach((id, n) -> {
            if (n > profile.banked(id)) {
                out.put(id, n - profile.banked(id));
            }
        });
        return out;
    }

    private static List<String> ores(Map<String, Integer> units) {
        return units.entrySet().stream().map(e -> e.getValue() + " " + Resources.ALL.get(e.getKey()).name().toLowerCase(Locale.ROOT)).toList();
    }

    private static String and(List<String> parts) {
        int n = parts.size();
        return n < 2 ? String.join("", parts) : String.join(", ", parts.subList(0, n - 1)) + " and " + parts.get(n - 1);
    }

    /** In a few words what a level is good for. */
    static String gain(BuildingDef d, int level) {
        return switch (d.id()) {
            case "bld.hearth" -> level <= 4 ? "contracts of tier " + level : "every building up to level " + level;
            case "bld.medbay" -> more(d, level, Stat.MAX_HEALTH) + " more health";
            case "bld.forge" -> Math.round(100 * grown(d, level, Stat.WEAPON_DAMAGE)) + "% more damage";
            case "bld.vault" -> "room for " + more(d, level, Stat.BAG) + " more ore";
            case "bld.workshop" -> "a stronger drill";
            case "bld.drafting" -> level == 1 ? "things to build" : "more to build";
            case "bld.gatehouse" -> "gates for less ore";
            case "bld.ramparts" -> level == 1 ? "a turret for the siege" : "a stronger wall";
            default -> d.about();
        };
    }

    /** By how much a stat grows with this level. */
    private static String more(BuildingDef d, int level, Stat stat) {
        return Texts.number(grown(d, level, stat));
    }

    private static float grown(BuildingDef d, int level, Stat stat) {
        return value(d, level, stat) - value(d, level - 1, stat);
    }

    private static float value(BuildingDef d, int level, Stat stat) {
        for (Bonus b : d.bonuses(level)) {
            if (b.stat() == stat) {
                return b.op() == Bonus.Op.PERCENT ? stat.base * (1 + b.amount()) : b.amount();
            }
        }
        return stat.base;
    }
}
