package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.PlayerView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Everything that can hurt, in words: what it is called, how a death by it reads and what helps. The handbook and the
 * summary both take their text from here, so the advice after a death is the advice one could have read before.
 */
final class Causes {
    /**
     * @param id as in {@code GameEvent.PlayerHurt.by}
     * @param name in a list of damage, lower case
     * @param death the headline after dying of it
     * @param title heading in the handbook, or null if another entry covers it
     * @param about what it is
     * @param counter what to do about it, one or two short sentences
     */
    record Cause(String id, String name, String death, String title, String about, String counter) {
        String text() {
            return about + " " + counter;
        }
    }

    static final List<Cause> CREATURES = List.of(
            new Cause("enm.skitterling", "skitterlings", "Killed by a skitterling swarm", "Skitterling", "Many, small, on walls and ceilings.",
                    "Fight them where the way is narrow, and keep moving."),
            new Cause("enm.borer", "borers", "Killed by a borer", "Borer", "Comes through the rock.",
                    "Step aside when the wall shakes."),
            new Cause("enm.cindertick", "cinderticks", "Killed by a cindertick", "Cindertick", "Runs at you and bursts into fire.",
                    "Shoot it early, near its friends. Water makes it a dud."),
            new Cause("enm.gasbag", "gasbags", "Killed by a gasbag", "Gasbag", "Leaks gas that burns.",
                    "Pop it from far away."),
            new Cause("enm.spitter", "sludge spitters", "Killed by a sludge spitter", "Sludge Spitter", "Lobs acid from a distance.",
                    "Get close to it, or behind rock."),
            new Cause("enm.rimeback", "rimebacks", "Killed by a rimeback", "Rimeback", "Armoured in front.",
                    "Hit it from behind, or with fire. Fly up when it rears."),
            new Cause("enm.magmaw", "magmaws", "Killed by a magmaw", "Magmaw", "Swims in lava and leaps out of it.",
                    "Stay off the shore. Cold hardens it: then it takes double damage and leaves no lava."),
            new Cause("enm.lodeback", "lodebacks", "Killed by an angry lodeback", "Lodeback", "Eats ore and leaves you alone until you shoot. Drops all it ate.",
                    "Fly over its charge, or keep a hole between you."),
            new Cause("boss.mother_furnace", "the Mother Furnace", "Killed by the Mother Furnace", "Mother Furnace", "Waits at the bottom, armoured in heat.",
                    "Pour water on her, then shoot. When she breathes in, get out of the way."));

    static final List<Cause> HAZARDS = List.of(
            new Cause("mat.lava", "lava", "Burnt up in lava", "Lava", "Three seconds in it are too many.",
                    "Fly out at once. Water turns it to rock."),
            new Cause("mat.fire", "fire", "Burnt to death", "Fire", "Burning rock and coal set you alight.",
                    "Step out of the flames and into water, which puts you out."),
            new Cause("fx.burning", "burning", "Burnt to death", null, "", "Water puts you out at once. Stay away from oil."),
            new Cause("mat.acid", "acid", "Dissolved in acid", "Acid", "Eats rock, and goes on eating you after you leave it.",
                    "Do not wade through it. Dig a drain, or fly over."),
            new Cause("mat.water", "drowning", "Drowned", "Drowning", "Eight seconds of air, then it hurts.",
                    "Come up for air. A hole below lets the water out."),
            new Cause("cave_in", "falling rock", "Crushed by falling rock", "Falling rock", "Sand, gravel and icicles come down when nothing holds them.",
                    "Never dig straight up below loose ground."),
            new Cause("mat.methane", "gas", "Killed by cave gas", "Gas", "It chokes, and one spark blows it up.",
                    "Light it from far away before you go in."),
            new Cause("mat.blastspar", "blastspar", "Killed by exploding blastspar", "Exploding ore", "A whole vein of blastspar goes off at once.",
                    "Tap the drill, or wet the vein first."),
            new Cause("self", "your own weapons", "Killed by your own weapon", "Your own blasts", "They hurt you as well.",
                    "Keep your distance, and rock between you and the blast."),
            new Cause("mat.steam", "steam", "Scalded by steam", null, "", "Let the steam clear before you go in."),
            new Cause("mat.smoke", "smoke", "Choked on smoke", null, "", "Smoke gathers under the roof. Stay low, or dig a way out for it."),
            new Cause("mat.molten_gold", "molten gold", "Drowned in molten gold", null, "", "Catch it with a siphon, or let it set."),
            new Cause("mat.ember", "ember", "Burnt by ember", null, "", "Pour water on it, then drill."),
            new Cause("mat.oil", "oil", "Drowned in oil", null, "", "Come up for air. A hole below lets the oil out."),
            new Cause("mat.cryo", "cryo", "Drowned in cryo", null, "", "Come up for air. A hole below lets it out."));

    /** What has buried the player, if the head is in it. */
    private static final Cause BURIED = new Cause("buried", "being buried", "Buried alive", null, "", "Drill upwards at once, and stay clear of loose ground.");
    private static final Cause UNKNOWN = new Cause("?", "the mountain", "Killed by the mountain", null, "", "Break away before you are nearly dead: health comes back up to one half.");

    private Causes() {}

    /** Never null. */
    static Cause of(String id) {
        for (List<Cause> list : List.of(CREATURES, HAZARDS)) {
            for (Cause c : list) {
                if (c.id().equals(id)) {
                    return c;
                }
            }
        }
        return id != null && id.startsWith("mat.") ? BURIED : UNKNOWN;
    }

    /** True if someone has found words for exactly this. */
    static boolean known(String id) {
        return of(id) != UNKNOWN && of(id) != BURIED;
    }

    /** @param own what the player carries that can hurt its owner, named, or null if there are several */
    static String death(String id, String own) {
        return "self".equals(id) && own != null ? "Killed by your own " + own : of(id).death();
    }

    /** The one thing in the player's hands that can hurt its owner, or null if there is none or more than one. */
    static String own(PlayerView p) {
        List<String> found = new ArrayList<>();
        for (PlayerView.WeaponView w : p.weapons()) {
            if (w != null && w.id().equals("wpn.mortar")) {
                found.add("mortar");
            } else if (w != null && w.id().equals("wpn.arc_coil")) {
                found.add("arc coil");
            }
        }
        if ("tool.satchel".equals(p.utility())) {
            found.add("satchel charge");
        }
        return found.size() == 1 ? found.getFirst() : null;
    }

    /** The largest sources of damage: "skitterlings 64, fire 22". What reads the same is added up. */
    static String most(Map<String, Integer> hurtBy, int howMany) {
        Map<String, Integer> named = new TreeMap<>();
        hurtBy.forEach((id, amount) -> named.merge(of(id).name(), amount, Integer::sum));
        return named.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())).limit(howMany)
                .map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
    }
}
