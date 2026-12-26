package io.worxbend.lodeember.core.meta;

import static io.worxbend.lodeember.core.api.Bonus.add;
import static io.worxbend.lodeember.core.api.Bonus.percent;
import static io.worxbend.lodeember.core.meta.UpgradeDef.Rarity.COMMON;
import static io.worxbend.lodeember.core.meta.UpgradeDef.Rarity.EPIC;
import static io.worxbend.lodeember.core.meta.UpgradeDef.Rarity.RARE;

import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.UpgradeDef.Needs;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;

/** The table of game-design.md section 13. */
public final class Upgrades {
    /** Offered only when fewer than three real cards are left. */
    public static final String FILLER = "up.field_ration";

    public static final Registry<UpgradeDef> ALL = new Registry<>("upgrade", UpgradeDef::id);

    private static final Needs EXPLOSIVES = Needs.anyOf("wpn.mortar", "tool.satchel");
    /** The guns that roll for an effect on every hit; the two streams have their own. */
    private static final Needs SHOTS = Needs.anyOf("wpn.rivet_gun", "wpn.scattergun", "wpn.mortar", "wpn.arc_coil");

    static {
        card("up.hot_loads", "Hot Loads", "+15% weapon damage", COMMON, 3, percent(Stat.WEAPON_DAMAGE, 0.15f));
        card("up.quick_hands", "Quick Hands", "+12% fire rate, -15% reload time", COMMON, 3,
                percent(Stat.FIRE_RATE, 0.12f), percent(Stat.RELOAD_TIME, -0.15f));
        card("up.deep_mags", "Deep Magazines", "+30% magazine", COMMON, 2, percent(Stat.MAGAZINE, 0.30f));
        card("up.diamond_bit", "Diamond Bit", "+20% drill power", COMMON, 3, percent(Stat.DRILL_POWER, 0.20f));
        card("up.wide_bore", "Wide Bore", "+2 drill radius, +15% drill power", RARE, 2, add(Stat.DRILL_RADIUS, 2),
                percent(Stat.DRILL_POWER, 0.15f));
        card("up.iron_lungs", "Iron Lungs", "+8 s air. Smoke and steam do nothing", COMMON, 1, add(Stat.AIR_SECONDS, 8));
        card("up.thick_hide", "Thick Hide", "+20 max health, heals 20", COMMON, 3, add(Stat.MAX_HEALTH, 20));
        card("up.light_boots", "Light Boots", "+10% walk speed and air control", COMMON, 2,
                percent(Stat.WALK_SPEED, 0.10f), percent(Stat.AIR_ACCEL, 0.10f));
        card("up.big_tank", "Big Tank", "+0.5 s jetpack fuel", COMMON, 3, add(Stat.JET_FUEL, 0.5f));
        card("up.deep_pockets", "Deep Pockets", "+30 bag", COMMON, 2, add(Stat.BAG, 30));
        card("up.magnet", "Lodestone", "+20 pickup radius", COMMON, 2, add(Stat.PICKUP_RADIUS, 20));
        card("up.fireproof", "Asbestos Weave", "-40% damage from fire and lava", RARE, 2, percent(Stat.FIRE_TAKEN, -0.40f));
        card("up.combustor", "Combustor", "Hits ignite, 25% chance", RARE, 2, SHOTS, add(Stat.IGNITE_CHANCE, 0.25f));
        card("up.cold_snap", "Cold Snap", "Hits chill for 1 s, 25% chance", RARE, 2, SHOTS, add(Stat.CHILL_CHANCE, 0.25f));
        card("up.conductor", "Conductor", "Kills arc 15 damage to 2 enemies nearby", RARE, 1);
        card("up.demolitionist", "Demolitionist", "+25% blast radius, half self-damage", RARE, 2, EXPLOSIVES,
                percent(Stat.BLAST_RADIUS, 0.25f), percent(Stat.SELF_BLAST, -0.50f));
        card("up.clean_break", "Clean Break", "Explosions recover 85% of ore, 60% of blastspar", RARE, 1, EXPLOSIVES,
                Bonus.set(Stat.BLASTED_ORE, 0.85f), Bonus.set(Stat.BLASTED_SPAR, 0.60f));
        card("up.prospector", "Prospector's Eye", "Ore within 220 px glows through rock", RARE, 1);
        card("up.rich_seam", "Rich Seam", "+12% ore yield", RARE, 2, percent(Stat.ORE_YIELD, 0.12f));
        card("up.foreman", "Foreman", "Structures: +40% health, work 30% faster", RARE, 2,
                Needs.built("bld.drafting", "bld.ramparts"),
                percent(Stat.STRUCTURE_HEALTH, 0.40f), percent(Stat.STRUCTURE_SPEED, 0.30f));
        card("up.blood_iron", "Blood Iron", "Every 10 units mined heal 2", EPIC, 1);
        card("up.ember_heart", "Ember Heart", "While burning: +40% damage, and burning cannot kill", EPIC, 1);
        card("up.exhaust_burn", "Exhaust Burn", "The jetpack burns what is below it", EPIC, 1);
        card("up.rock_shield", "Rock Shield", "Digging builds a shield, up to 25", EPIC, 1);
        overclock("up.oc_rivet", "Live Rivets", "Rivets in rock shock what comes near for 3 s", "wpn.rivet_gun");
        overclock("up.oc_scatter", "Shrapnel", "Sand and liquid it blows away fly as extra pellets", "wpn.scattergun");
        overclock("up.oc_mortar", "Cluster Shell", "Three small shells instead of one", "wpn.mortar");
        overclock("up.oc_flamer", "Slow Burn", "What dies burning spills burning oil", "wpn.flamer");
        overclock("up.oc_cryo", "Shatter", "What dies frozen bursts: 40 cold damage nearby", "wpn.cryo_lance");
        overclock("up.oc_arc", "Conductive", "Jumps to 6, at full strength between the wet", "wpn.arc_coil");
        card(FILLER, "Field Ration", "Heals 30 and gives 10 iron", COMMON, 99);
    }

    private Upgrades() {}

    /** Changes what one weapon does. Not among the first cards, so that it is the turn of a run and not its start. */
    private static void overclock(String id, String name, String about, String weapon) {
        card(id, name, about, EPIC, 1, Needs.anyOf(weapon).fromLevel(3));
    }

    private static void card(String id, String name, String about, UpgradeDef.Rarity rarity, int ranks, Bonus... bonuses) {
        card(id, name, about, rarity, ranks, Needs.NOTHING, bonuses);
    }

    private static void card(String id, String name, String about, UpgradeDef.Rarity rarity, int ranks, Needs needs,
            Bonus... bonuses) {
        ALL.add(new UpgradeDef(id, name, about, rarity, ranks, List.of(bonuses), needs));
    }
}
