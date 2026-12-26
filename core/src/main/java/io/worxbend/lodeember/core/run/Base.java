package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.player.ToolDef;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.WeaponDef;
import io.worxbend.lodeember.core.player.Weapons;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** The base on the surface: its buildings, the Vault pad, healing, purchases and equipment. */
final class Base {
    /** Offsets from the centre of the base. Widths are those of art-audio.md 5.3 and fill the 420 px. */
    static final int GATE = -129;
    static final int ASCENDER = 168;
    private static final int VAULT = 31;
    private static final int PAD_HALF = 12;
    private static final int BOARD = -53;

    private record Site(String id, int offset, int w, int h) {}

    private static final List<Site> SITES = List.of(
            new Site("bld.ramparts", -203, 14, 40),
            new Site("bld.medbay", -177, 36, 40),
            new Site("bld.gatehouse", GATE, 56, 64),
            new Site("bld.workshop", -77, 44, 48),
            new Site("bld.hearth", -23, 60, 60),
            new Site("bld.vault", VAULT, 44, 40),
            new Site("bld.forge", 79, 48, 44),
            new Site("bld.drafting", 122, 36, 48),
            new Site("bld.ascender", ASCENDER, 56, 96),
            new Site("bld.ramparts", 203, 14, 40));

    private final Expedition run;
    /** Utility tools lent for this run, not owned. */
    private final Set<String> lent = new TreeSet<>();

    Base(Expedition run) {
        this.run = run;
    }

    private int x() {
        return run.layout().baseX();
    }

    private int ground() {
        return run.layout().groundY();
    }

    /** The guild gives a newcomer what the first bag of iron cannot pay: the coal for a Medbay. */
    void welcome() {
        int coal = Buildings.ALL.get("bld.medbay").cost(1).units().get("res.coal");
        Profile p = run.profile();
        if (run.spec().firstRun() && p.level("bld.medbay") == 0 && p.banked("res.coal") < coal) {
            Map<String, Integer> bank = new TreeMap<>(p.bank());
            bank.put("res.coal", coal);
            run.bank().change(p.withBank(bank));
        }
    }

    /** Hands out what the profile has equipped. Ids this version does not know are left in the profile, unused. */
    void outfit() {
        run.profile().loadout().forEach((slot, item) -> {
            int place = slot.charAt(slot.length() - 1) - '0';
            if (place == 2 ? Tools.ALL.has(item) : Weapons.ALL.has(item)) {
                run.player().equip(place, item);
            }
        });
    }

    void tick() {
        if (!run.atBase() || run.player().dead()) {
            return;
        }
        // While the base is under attack there is no safe zone to heal in.
        if (run.phase() != RunPhase.SIEGE) {
            run.player().heal(run.stats().get(Stat.BASE_HEAL) * RunContext.DT);
        }
        Body b = run.player().body();
        if (b.onGround && Math.abs(b.centerX() - (x() + VAULT)) <= PAD_HALF + b.w / 2f) {
            deposit();
        }
    }

    /** Banks the bag. */
    void deposit() {
        Map<String, Integer> units = run.loot().empty();
        if (!units.isEmpty()) {
            run.bank().bringHome(units);
            run.events().emit(new GameEvent.Banked(units.values().stream().mapToInt(Integer::intValue).sum()));
            run.events().cue("sfx.bank_done", x() + VAULT, ground());
        }
    }

    void spots(List<Spot> out) {
        int id = 1;
        for (Site s : SITES) {
            BuildingDef def = Buildings.ALL.get(s.id());
            int level = run.profile().level(s.id());
            boolean upgradable = def.maxLevel() > 1 && !run.phase().ended();
            String prompt = !upgradable ? null : (level == 0 ? "Build " : level < def.maxLevel() ? "Upgrade " : "Look at ")
                    + def.name();
            Prop p = new Prop(id++, s.id(), s.id(), x() + s.offset(), ground(), s.w(), s.h(), level == 0 ? "broken" : "idle",
                    level / (float) def.maxLevel(), prompt);
            out.add(new Spot(p, upgradable ? s.w() / 2 : 0, null));
        }
        out.add(Spot.scenery(new Prop(id++, "prop.vault_pad", null, x() + VAULT, ground(), 2 * PAD_HALF, 4, "idle", 0, null)));
        out.add(new Spot(new Prop(id, "prop.board", null, x() + BOARD, ground(), 14, 18, "idle", 0, "Read the contract"), 8, null));
    }

    void upgrade(String buildingId) {
        if (!Buildings.ALL.has(buildingId)) {
            return;
        }
        Profile p = run.profile();
        BuildingDef def = Buildings.ALL.get(buildingId);
        int next = p.level(buildingId) + 1;
        boolean hearth = buildingId.equals("bld.hearth");
        if (!open()) {
            run.notice("msg.not_ready");
        } else if (next > def.maxLevel() || !hearth && next > p.level("bld.hearth")
                || hearth && p.seals() < Buildings.HEARTH_SEALS.get(next)) {
            run.notice("msg.limit_reached");
        } else if (buy(def.cost(next))) {
            Map<String, Integer> levels = new TreeMap<>(run.profile().buildings());
            levels.put(buildingId, next);
            Profile grown = run.profile().withBuildings(levels);
            run.bank().commit(hearth && next >= 3 ? grown.withHazard(2) : grown);
            obtained(buildingId, next);
        }
    }

    void craft(String itemId) {
        boolean tool = Tools.ALL.has(itemId);
        if (!tool && !Weapons.ALL.has(itemId)) {
            return;
        }
        Unlock recipe = recipe(itemId);
        Profile p = run.profile();
        if (!open()) {
            run.notice("msg.not_ready");
        } else if (p.owns(itemId, recipe) || p.level(recipe.buildingId()) < recipe.level()) {
            run.notice("msg.limit_reached");
        } else if (buy(recipe.cost())) {
            Set<String> recipes = new TreeSet<>(run.profile().unlocked());
            recipes.add(itemId);
            run.bank().commit(run.profile().withUnlocked(recipes));
            lent.remove(itemId);
            obtained(itemId, 1);
            // A new thing goes straight into an empty hand.
            String slot = tool ? "slot.2" : "slot.1";
            if (!run.profile().loadout().containsKey(slot)) {
                equip(tool ? 2 : 1, itemId);
            }
        }
    }

    private static Unlock recipe(String itemId) {
        if (Tools.ALL.has(itemId)) {
            ToolDef t = Tools.ALL.get(itemId);
            return t.unlock();
        }
        WeaponDef w = Weapons.ALL.get(itemId);
        return w.unlock();
    }

    private boolean open() {
        return run.atBase() && !run.phase().ended();
    }

    /** Buildings and recipes are paid from the bank alone. */
    private boolean buy(Cost cost) {
        if (!cost.coveredBy(run.profile().bank())) {
            run.notice("msg.cannot_pay");
            return false;
        }
        run.bank().change(run.bank().minus(cost));
        return true;
    }

    private void obtained(String id, int level) {
        run.events().emit(new GameEvent.Acquired(id, level));
        run.events().cue("sfx.upgrade", run.player().body().centerX(), run.player().body().centerY());
    }

    void equip(int slot, String itemId) {
        if (!open()) {
            run.notice("msg.not_ready");
            return;
        }
        if (slot < 0 || slot > 2 || itemId != null && !fits(slot, itemId)) {
            return;
        }
        Map<String, String> loadout = new HashMap<>(run.profile().loadout());
        String key = "slot." + slot;
        if (slot < 2) {
            // The other hand gets what this one held, so no weapon is there twice and one is always left.
            String other = "slot." + (1 - slot);
            if (itemId == null && !loadout.containsKey(other)) {
                return;
            }
            if (itemId != null && itemId.equals(loadout.get(other))) {
                put(loadout, other, loadout.get(key));
                run.player().equip(1 - slot, loadout.get(other));
            }
        }
        if (itemId == null || !lent.contains(itemId)) {
            put(loadout, key, itemId);
        }
        run.player().equip(slot, itemId);
        if (slot < 2) {
            run.player().selectWeapon(itemId == null ? 1 - slot : slot);
        }
        run.bank().commit(run.profile().withLoadout(loadout));
    }

    private static void put(Map<String, String> loadout, String slot, String item) {
        if (item == null) {
            loadout.remove(slot);
        } else {
            loadout.put(slot, item);
        }
    }

    private boolean fits(int slot, String itemId) {
        if (slot == 2) {
            return List.of("tool.satchel", "tool.siphon").contains(itemId) && ownsTool(itemId);
        }
        return Weapons.ALL.has(itemId) && run.profile().owns(itemId, recipe(itemId));
    }

    private boolean ownsTool(String id) {
        return lent.contains(id) || run.profile().owns(id, recipe(id));
    }

    /** Changes between satchel and siphon, anywhere. */
    void swapUtility() {
        String next = "tool.siphon".equals(run.player().utility()) ? "tool.satchel" : "tool.siphon";
        if (!ownsTool(next)) {
            run.notice("msg.not_ready");
            return;
        }
        run.player().equip(2, next);
        if (!lent.contains(next)) {
            Map<String, String> loadout = new HashMap<>(run.profile().loadout());
            loadout.put("slot.2", next);
            run.bank().change(run.profile().withLoadout(loadout));
        }
    }

    /** Some contracts need a siphon; whoever has none gets one for the run. */
    void lendSiphon() {
        if (!ownsTool("tool.siphon")) {
            lent.add("tool.siphon");
        }
        run.player().equip(2, "tool.siphon");
    }
}
