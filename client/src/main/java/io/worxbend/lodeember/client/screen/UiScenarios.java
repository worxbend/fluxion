package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Input.Keys;
import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunSummary;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Stats;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.LayeredWorldGen;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Purchases;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.util.Registry;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * One scenario per screen, and the way to open a screen by name. Every one exists with normal and with large text, as
 * {@code NAME} and {@code NAME-large}. Owned by the interface workstream.
 */
public final class UiScenarios {
    private static final String LARGE = "-large";
    private static final Map<String, String> SCREENS = new LinkedHashMap<>();

    static {
        SCREENS.put("title", "The title screen");
        SCREENS.put("contracts", "The contract board with three cards");
        SCREENS.put("summary", "The summary after a death");
        SCREENS.put("ui-extracted", "The summary after an extraction, with Seals");
        SCREENS.put("ui-bought", "The same just after a purchase");
        SCREENS.put("ui-first-win", "The summary of the first contract");
        SCREENS.put("ui-lost-early", "The summary of somebody who left with nothing");
        SCREENS.put("ui-feats", "The list of feats");
        SCREENS.put("ui-feat", "The plate of a feat, two tasks and the side job");
        SCREENS.put("ui-ending", "The card after the last boss");
        SCREENS.put("ui-first", "The question at the first start");
        SCREENS.put("ui-error", "A world that could not be made");
        SCREENS.put("ui-loading", "Digging out a mountain");
        SCREENS.put("ui-records", "Upgrades and records");
        SCREENS.put("ui-video", "Settings, video");
        SCREENS.put("ui-sound", "Settings, sound");
        SCREENS.put("ui-controls", "Settings, controls");
        SCREENS.put("ui-assists", "Settings, assists");
        SCREENS.put("ui-key-taken", "A key that has a job already");
        SCREENS.put("ui-access", "Settings, accessibility");
        SCREENS.put("ui-hud", "The HUD with everything lit");
        SCREENS.put("ui-hurt", "Hits from three sides and two attacks from outside the picture");
        SCREENS.put("ui-boilers", "Three boilers to find, the bag nearly full");
        SCREENS.put("ui-shop", "At the base with enough in the Vault for a purchase");
        SCREENS.put("ui-finds", "A mark set on the map and a cache that has been seen");
        SCREENS.put("ui-surge", "The HUD in the surge");
        SCREENS.put("ui-chain", "Kills in a row with everything below them, and the bag being counted");
        SCREENS.put("ui-payday", "Five kinds of ore on their way into the Vault");
        SCREENS.put("ui-siege", "The HUD in the siege, health low");
        SCREENS.put("ui-shift", "The HUD in the third shift after the siege");
        SCREENS.put("ui-bell", "The HUD between two shifts, at the bell");
        SCREENS.put("ui-gate", "Feeding a gate");
        SCREENS.put("ui-map", "The map");
        SCREENS.put("ui-travel", "Choosing where a gate leads");
        SCREENS.put("ui-build", "Build mode");
        SCREENS.put("ui-levelup", "Three cards");
        SCREENS.put("ui-levelup-guns", "Three cards, two of them for the gun in hand");
        SCREENS.put("ui-levelup-overclocks", "Cards that change a weapon");
        SCREENS.put("ui-contracts-changed", "The board with contracts in changed layers");
        SCREENS.put("ui-contracts-last", "The board with the queen on it");
        SCREENS.put("ui-cache", "Three things in an old cache");
        SCREENS.put("ui-commissions", "What the guild would like");
        SCREENS.put("ui-pause", "The pause menu");
        SCREENS.put("ui-leave", "What leaving costs");
        SCREENS.put("ui-briefing", "The board at the base");
        SCREENS.put("ui-handbook", "How to play, first page");
        SCREENS.put("ui-handbook-creatures", "Handbook, creatures");
        SCREENS.put("ui-handbook-tools", "Handbook, tools and building");
        SCREENS.put("ui-handbook-controls", "Handbook, controls");
        SCREENS.put("ui-handbook-ores", "How to play, ores");
        SCREENS.put("ui-first-shift", "What a newcomer reads before the first drop");
        SCREENS.put("ui-hearth", "Hearth panel");
        SCREENS.put("ui-vault", "Vault panel");
        SCREENS.put("ui-forge", "Forge panel");
        SCREENS.put("ui-recipe", "Forge panel, a recipe looked at");
        SCREENS.put("ui-recipe-far", "Forge panel, the mortar before it is open");
        SCREENS.put("ui-recipe-locked", "Workshop panel, a recipe that is not open yet");
        SCREENS.put("ui-workshop", "Workshop panel");
        SCREENS.put("ui-medbay", "Medbay panel, not built yet");
        SCREENS.put("ui-built", "The Medbay, just paid for");
        SCREENS.put("ui-drafting", "Drafting Hall panel");
        SCREENS.put("ui-gatehouse", "Gatehouse panel, fully upgraded");
    }

    private UiScenarios() {}

    public static void register(Registry<Scenario> all) {
        SCREENS.forEach((name, about) -> {
            all.add(Scenario.named(name, about).withScreen(name));
            all.add(Scenario.named(name + LARGE, about + ", large text").withScreen(name + LARGE));
        });
    }

    /** Opens a screen as it would look in the middle of a game. */
    public static Screen open(String screen, Services services, Scenario scenario, long seed) {
        String name = screen;
        if (name.endsWith(LARGE)) {
            name = name.substring(0, name.length() - LARGE.length());
            services.settings().largeText = true;
            services.canvas().style(true, services.settings().panelOpacity);
        }
        if (!SCREENS.containsKey(name)) {
            throw new IllegalArgumentException("Unknown screen: " + screen);
        }
        RunSpec spec = scenario.spec().withSeed(seed);
        return switch (name) {
            case "title" -> new TitleScreen(services);
            case "contracts" -> new ContractsScreen(services, veteran(), _ -> board(seed));
            case "summary" -> new SummaryScreen(services, new SummaryScreen.Outcome(RunPhase.FAILED, spec,
                    new RunSummary(Map.of("DRILLED", 142, "BLASTED", 19), 12, 64, 87, Cost.FREE, 0, "enm.skitterling",
                            Map.of("enm.skitterling", 64, "mat.fire", 22, "self", 11, "mat.acid", 4)),
                    Map.of("res.iron", 41, "res.gold", 17, "res.blastspar", 9, "res.coal", 3), veteran(), 60 * 731, null, 0.5f, true, List.of(),
                    career(Set.of("feat.hundred"), Set.of("feat.exterminator", "feat.cells")), Map.of("chain", 14, "best.chain", 9, "veins", 3, "best.kills", 71)));
            case "ui-extracted" -> new SummaryScreen(services, triumph(seed));
            case "ui-bought" -> {
                SummaryScreen won = new SummaryScreen(services, triumph(seed));
                won.hurry();
                won.bought("bld.medbay", Purchases.building(veteran(), "bld.medbay"));
                yield won;
            }
            case "ui-first-win" -> new SummaryScreen(services, new SummaryScreen.Outcome(RunPhase.EXTRACTED, RunSpec.first(seed),
                    new RunSummary(Map.of("DRILLED", 131, "BLASTED", 9), 7, 125, 96, Cost.of("40 Fe"), 1), Map.of(),
                    Profile.fresh(1).withBank(Map.of("res.iron", 225, "res.coal", 80)).withSeals(1), 60 * 402, null, 1, false, List.of(),
                    career(Set.of("feat.dig", "feat.bank", "feat.gate", "feat.win", "feat.level", "feat.pacifist"), Set.of()), Map.of("chain", 12, "veins", 2)));
            case "ui-lost-early" -> new SummaryScreen(services, new SummaryScreen.Outcome(RunPhase.ABANDONED, spec,
                    new RunSummary(Map.of("DRILLED", 12), 0, 0, 3, Cost.FREE, 0), Map.of("res.iron", 12),
                    Profile.fresh(1).withBank(Map.of("res.iron", 25, "res.coal", 20)), 60 * 95, null, 1, false, List.of(), Feats.all(Profile.fresh(1)), Map.of()));
            case "ui-feats" -> over(services, new FeatsScreen(services, career(Set.of(), Set.of())));
            case "ui-ending" -> new EndingScreen(services, 60 * 1711);
            case "ui-first" -> new FirstStartScreen(services);
            case "ui-loading" -> new LoadingScreen(services, board(seed).getFirst(), veteran(), (_, progress) -> {
                progress.accept(0.6);
                return slowly();
            });
            case "ui-contracts-changed" -> new ContractsScreen(services, veteran().withSeals(3), _ -> List.of(
                    new RunSpec(3, "msn.haul", 1, "res.iron", 60, 1, false, Conditions.GASSY),
                    new RunSpec(3, "msn.crucible", 3, "res.gold", 1200, 1, false),
                    new RunSpec(3, "msn.boilers", 4, "res.coal", 3, 2, false, Conditions.QUIET)));
            case "ui-contracts-last" -> new ContractsScreen(services, veteran().withSeals(3), _ -> List.of(
                    new RunSpec(seed, "msn.queen", 4, "res.heartstone", 1, 1, false),
                    new RunSpec(seed + 1, "msn.haul", 4, "res.ember", 120, 1, false, Conditions.HUNTED),
                    new RunSpec(seed + 2, "msn.boilers", 4, "res.coal", 3, 1, false, Conditions.QUIET)));
            case "ui-error" -> new ErrorScreen(services, "The mountain fell in", "World " + seed
                    + " could not be made. Nothing of yours is lost.", new IllegalStateException("no route from biome.rootloam to biome.tar_hollows"),
                    () -> { });
            case "ui-records" -> over(services, new RecordsScreen(services, veteran()));
            case "ui-commissions" -> new ContractsScreen(services, veteran(), _ -> board(seed)).onGuild();
            case "ui-handbook" -> over(services, new HandbookScreen(services, true));
            case "ui-handbook-creatures" -> over(services, new HandbookScreen(services, true, HandbookScreen.Page.CREATURES));
            case "ui-handbook-tools" -> over(services, new HandbookScreen(services, true, HandbookScreen.Page.TOOLS));
            case "ui-handbook-controls" -> over(services, new HandbookScreen(services, true, HandbookScreen.Page.CONTROLS));
            case "ui-handbook-ores" -> over(services, new HandbookScreen(services, true, HandbookScreen.Page.ORES));
            case "ui-first-shift" -> new LoadingScreen(services, RunSpec.first(seed), Profile.fresh(seed), (_, progress) -> {
                progress.accept(0.6);
                return slowly();
            });
            case "ui-video" -> over(services, new SettingsScreen(services, "VIDEO"));
            case "ui-sound" -> over(services, new SettingsScreen(services, "SOUND"));
            case "ui-controls" -> over(services, new SettingsScreen(services, "CONTROLS"));
            case "ui-key-taken" -> new Opening(services, new TitleScreen(services), () -> {
                services.bindings().set(Action.JUMP, 1, Keys.D);
                services.screens().push(new SettingsScreen(services, "CONTROLS"));
                services.screens().push(new KeyTakenScreen(services, Action.RELOAD, 0, Keys.D, Action.RIGHT));
            });
            case "ui-assists" -> {
                services.settings().damageTaken = 0.7f;
                services.settings().gameSpeed = 0.8f;
                yield over(services, new SettingsScreen(services, "ASSISTS"));
            }
            case "ui-access" -> over(services, new SettingsScreen(services, "ACCESS"));
            default -> play(name, services, seed);
        };
    }

    /** A menu with the title behind it. */
    private static Screen over(Services services, Screen top) {
        return new Opening(services, new TitleScreen(services), () -> services.screens().push(top));
    }

    /** Shows one screen and does something with it in the first tick, as if somebody had opened a menu. */
    private record Opening(Services services, Screen below, Runnable then) implements Screen {
        @Override
        public void tick(InputState in) {
            services.screens().show(below);
            then.run();
        }

        @Override
        public void draw(Canvas c) {}
    }

    private static WorldGen.Result slowly() {
        try {
            Thread.sleep(20_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw new IllegalStateException("only for show");
    }

    /** Somebody with a few hours behind them. */
    static Profile veteran() {
        return new Profile(Map.of("res.iron", 212, "res.coal", 95, "res.gold", 61, "res.blastspar", 28, "res.rimeglass", 17),
                Map.of("bld.hearth", 3, "bld.vault", 2, "bld.forge", 3, "bld.workshop", 2, "bld.drafting", 2, "bld.gatehouse", 5),
                Set.of("wpn.scattergun", "wpn.mortar", "tool.satchel"),
                Map.of("slot.0", "wpn.rivet_gun", "slot.1", "wpn.scattergun", "slot.2", "tool.satchel"), 7, 12, 8, 2, Set.of(), 5,
                Map.of("com.home", 1, "com.side_job", 1, "com.caches", 1, "com.blast", 1, "best.msn.haul.1.1", 342, "best.msn.haul.2.2", 401,
                        "best.msn.boilers.2.1", 611, "won.cond.gassy", 1, "sum.kills", 2380))
                .withRecord("sum.cells", 71_204).withRecord("sum.banked", 1240).withRecord("sum.chests", 6).withRecord("sum.shrines", 2)
                .withRecord("top.layer.1", 1).withRecord("top.layer.2", 1).withRecord("top.cards", 8).withRecord("feat.dig", 1).withRecord("feat.bank", 1)
                .withRecord("feat.gate", 1).withRecord("feat.building", 1).withRecord("feat.win", 1).withRecord("feat.level", 1)
                .withRecord("feat.hearth_3", 1).withRecord("feat.close", 1);
    }

    /** The feats of the veteran after a run that earned some and moved others. */
    private static List<FeatView> career(Set<String> fresh, Set<String> moved) {
        return Feats.all(veteran()).stream().map(v -> fresh.contains(v.id()) ? new FeatView(v.id(), 0, v.target(), v.target(), true, true, Feats.pay(Feats.ALL.get(v.id()), veteran()))
                : moved.contains(v.id()) ? new FeatView(v.id(), v.done() / 2, v.done(), v.target(), v.finished(), false) : v).toList();
    }

    /** A long run that went well. */
    private static SummaryScreen.Outcome triumph(long seed) {
        RunSpec spec = board(seed).get(2);
        return new SummaryScreen.Outcome(RunPhase.EXTRACTED, spec, new RunSummary(Map.of("DRILLED", 181, "MELTED", 66, "BLASTED", 48, "RIG", 40, "SHOT", 6),
                23, 341, 412, ContractTypes.reward(spec), 4), Map.of(), veteran(), 60 * 1343, null, 1, false, List.of("A nose for chests"),
                career(Set.of("feat.chain", "feat.clean", "feat.hundred", "feat.queen", "feat.shifts"), Set.of("feat.exterminator")),
                Map.of("chain", 23, "best.chain", 14, "veins", 6, "shifts", 2, "best.home", 260));
    }

    private static List<RunSpec> board(long seed) {
        return List.of(new RunSpec(seed + 11, "msn.boilers", 2, "res.coal", 3, 1, false, Conditions.BROKEN_GATES),
                new RunSpec(seed + 12, "msn.haul", 1, "res.iron", 300, 1, false),
                new RunSpec(seed + 13, "msn.crucible", 3, "res.gold", 1200, 1, false, Conditions.RICH));
    }

    // Moments of a run

    private record Mission(String title, String task, int done, int target) implements MissionView {}

    private record Threat(Beat beat, float untilSurge, float minute) implements DirectorView {}

    private record Bag(Map<String, Integer> contents, int used, int capacity) implements BagView {
        @Override
        public int count(String id) {
            return contents.getOrDefault(id, 0);
        }
    }

    private record Ranks(Stats base, Map<String, Integer> ranks) implements Stats {
        @Override
        public float get(Stat stat) {
            return base.get(stat);
        }

        @Override
        public int rank(String id) {
            return ranks.getOrDefault(id, 0);
        }

        @Override
        public Stats with(String id) {
            return base.with(id);
        }
    }

    /** An enemy in one pose. */
    private record Foe(String type, String anim, Body body) implements EnemyView {
        @Override
        public int id() {
            return 1_000_000 + anim.hashCode() % 1000;
        }

        @Override
        public float health01() {
            return 1;
        }

        @Override
        public int status() {
            return 0;
        }

        @Override
        public int animTick() {
            return 0;
        }

        @Override
        public boolean facingLeft() {
            return true;
        }

        @Override
        public int upX() {
            return 0;
        }

        @Override
        public int upY() {
            return -1;
        }
    }

    private static Body at(int x, int footY) {
        Body b = new Body(8, 6);
        b.placeFeet(x, footY);
        return b;
    }

    private static Screen looking(UiScreen screen, String at) {
        screen.buttons.focus(at);
        return screen;
    }

    private static Prop focus(Run run, String type) {
        return run.props().stream().filter(p -> p.type().equals(type)).findFirst().orElseThrow();
    }

    private static Bag bag() {
        Map<String, Integer> units = new LinkedHashMap<>();
        units.put("res.ember", 6);
        units.put("res.gold", 31);
        units.put("res.iron", 48);
        units.put("res.coal", 12);
        return new Bag(units, 103, 140);
    }

    private static Screen play(String name, Services services, long seed) {
        boolean wide = name.equals("ui-map") || name.equals("ui-travel");
        Arena arena = new Arena();
        WorldGen gen = wide ? new LayeredWorldGen() : arena;
        Profile profile = veteran();
        services.settings().captions = name.equals("ui-surge");
        Expedition real = Expedition.start(new RunSetup(name.equals("ui-briefing") ? board(seed).get(1).withCondition(Conditions.HUNTED) : RunSpec.first(seed),
                profile, SaveStores.memory(profile), gen), _ -> { });
        if (!wide && !Set.of("ui-siege", "ui-shop", "ui-shift", "ui-bell").contains(name)) {
            real.player().teleport(arena.baseX() + 250, arena.groundY());
        }
        if (wide) {
            Place first = real.layout().places(Place.Type.GATE).get(1);
            real.player().teleport(first.x(), first.y());
        }
        int x = Math.round(real.player().body().centerX());
        int y = Math.round(real.player().body().footY());
        Staged s = new Staged(real).with("bag", bag()).with("level", 7).with("xp01", 0.62f).with("rerollsLeft", 1)
                .with("mission", new Mission("Ore Quota: Iron", "Mine iron and bring it to the Vault", 36, 60))
                .with("director", new Threat(DirectorView.Beat.LULL, 42, 3)).with("phase", RunPhase.OBJECTIVE)
                .with("stats", new Ranks(real.stats(), Map.of("up.iron_lungs", 1, "up.conductor", 1, "up.blood_iron", 2, "up.prospector", 1)))
                .with("offer", List.of()).with("props", List.of()).with("markers", List.of());
        s.with("player", hero(real.player(), 0.72f, 0));
        s.with("gates", gates(real, x, y));
        Function<PlayScreen, Screen> top = _ -> null;
        List<GameEvent> events = new ArrayList<>();
        switch (name) {
            case "ui-hud" -> {
                s.with("player", hero(real.player(), 0.72f, Status.BURNING | Status.WET));
                s.with("focus", new Prop(1, "poi.cache", null, x + 60, y, 20, 14, "idle", 0, "Open the cache"));
                s.with("markers", List.of(new Marker("objective", x + 900, y + 300), new Marker("vein", x - 70, y)));
                events.add(new GameEvent.Notice("msg.cannot_pay"));
                events.add(new GameEvent.Banked(42));
            }
            case "ui-chain" -> {
                s.with("chain", 23).with("chainLeft01", 0.6f).with("player", hero(real.player(), 0.72f, Status.BURNING | Status.WET));
                s.with("focus", new Prop(1, "poi.cache", null, x + 90, y, 20, 14, "idle", 0, "Open the cache"));
                events.add(new GameEvent.Cue("vfx.chain", x + 40, y - 6, 20));
                events.add(new GameEvent.Cue("vfx.multi", x + 40, y - 6, 5));
                events.add(new GameEvent.PickedUp("res.gold", 21, x, y));
                events.add(new GameEvent.PickedUp("res.iron", 9, x, y));
                events.add(new GameEvent.Banked(30));
            }
            case "ui-payday" -> {
                List.of("res.iron", "res.gold", "res.coal", "res.blastspar", "res.rimeglass", "res.ember")
                        .forEach(id -> events.add(new GameEvent.PickedUp(id, 7 + id.length() * 3, x, y)));
                events.add(new GameEvent.Banked(170));
                s.with("profile", veteran().withBank(Map.of("res.iron", 1212, "res.coal", 95, "res.gold", 161, "res.blastspar", 128, "res.rimeglass", 117, "res.ember", 40)));
                s.with("props", real.props()).with("spec", board(seed).get(1));
                real.player().teleport(arena.baseX(), arena.groundY());
            }
            case "ui-feat" -> {
                s.with("spec", board(seed).get(1)).with("tasks", List.of(new CommissionView("task.kills", "Kill 10", 7, 10, false),
                        new CommissionView("task.ore", "Mine 30 ore", 30, 30, true)));
                events.add(new GameEvent.Notice("msg.joy.feat.hundred"));
                events.add(new GameEvent.Notice("msg.joy.feat.queen"));
                events.add(new GameEvent.Notice("msg.joy.seen.enm.borer"));
                events.add(new GameEvent.Notice("msg.joy.lodeback"));
            }
            case "ui-hurt" -> {
                s.with("markers", List.of(new Marker("objective", x + 900, y + 10)));
                s.with("enemies", List.of(new Foe("enm.cindertick", "fuse", at(x + 250, y)), new Foe("enm.borer", "telegraph", at(x - 80, y - 210)),
                        new Foe("enm.skitterling", "run", at(x + 3, y)), new Foe("enm.skitterling", "run", at(x - 40, y))));
                events.add(new GameEvent.PlayerHurt(4, Damage.Kind.MELEE, "enm.skitterling", x - 40, y - 4));
                events.add(new GameEvent.PlayerHurt(18, Damage.Kind.BLAST, "enm.cindertick", x + 60, y - 50));
                events.add(new GameEvent.PlayerHurt(9, Damage.Kind.FIRE, "mat.lava", x, y + 8));
            }
            case "ui-boilers" -> {
                s.with("spec", new RunSpec(seed, "msn.boilers", 1, "res.coal", 3, 1, false));
                s.with("mission", new Mission("Cold Boilers", "Coal 4/20, water 120/400", 1, 3));
                s.with("markers", List.of(new Marker("objective", x + 700, y + 60), new Marker("objective", x - 420, y + 340)));
            }
            case "ui-shop" -> s.with("phase", RunPhase.BRIEF).with("props", real.props()).with("profile",
                    Profile.fresh(1).withBank(Map.of("res.iron", 44, "res.coal", 31)).withHints(Set.of("hint.move", "hint.ore", "hint.shoot")))
                    .with("spec", board(seed).get(0)).with("focus", focus(real, "bld.vault"));
            case "ui-surge" -> {
                s.with("phase", RunPhase.SURGE).with("tideY", y + 214).with("channel", new Channel("crank", 0.4f));
                s.with("mission", new Mission("Ore Quota: Iron", "Get back to the base and start the Ascender", 60, 60));
                s.with("markers", List.of(new Marker("home", x - 700, y - 500)));
                events.add(new GameEvent.PhaseChanged(RunPhase.OBJECTIVE, RunPhase.SURGE));
                events.add(new GameEvent.BeatChanged(DirectorView.Beat.SURGE));
            }
            case "ui-siege" -> {
                s.with("phase", RunPhase.SIEGE).with("siegeLeft", 31f).with("player", hero(real.player(), 0.17f, Status.CHILLED));
                s.with("mission", new Mission("Quench the Mother", "Hold the base until the Ascender is ready", 1, 1));
                s.with("bag", new Bag(bag().contents(), 140, 140));
                real.swarm().spawn("boss.mother_furnace", arena.baseX() + 130, arena.groundY());
                events.add(new GameEvent.Notice("msg.bag_full"));
            }
            case "ui-shift", "ui-bell" -> {
                boolean rung = name.equals("ui-shift");
                Prop bell = new Prop(52, "prop.bell", null, x + 34, y, 14, 18, rung ? "work" : "idle", 0,
                        rung ? null : "One more shift: +15 iron, 10 gold, 6 blastspar; death loses all pay");
                List<Prop> props = new ArrayList<>(real.props());
                props.add(bell);
                s.with("phase", RunPhase.SIEGE).with("siegeLeft", rung ? 18f : 0f).with("shift", rung ? 3 : 0).with("props", props);
                s.with("mission", new Mission("Ore Quota: Iron", rung ? "Hold the base" : "Board the Ascender", 60, 60));
                s.with("focus", rung ? null : bell).with("spec", board(seed).get(0));
                events.add(new GameEvent.Notice(rung ? "msg.siege_all" : "msg.joy.shift"));
            }
            case "ui-gate" -> top = p -> new GateScreen(services, p, "gate.t1_a");
            case "ui-map" -> {
                s.with("props", List.of(new Prop(1, "poi.cache", null, x + 420, y - 60, 20, 14, "idle", 0, null), new Prop(2, "poi.cache", null, x - 380, y + 120, 20, 14, "open", 0, null),
                        new Prop(3, "poi.shrine", null, x - 300, y - 260, 20, 30, "idle", 0, null)));
                s.with("markers", List.of(new Marker("home", real.layout().baseX() + 168, real.layout().groundY()), new Marker("objective", x + 240, y + 330),
                        new Marker("vein", x - 560, y - 40)));
                top = p -> {
                    p.waypoint().toggle(x + 600, y + 200, 0);
                    return new MapScreen(services, p, false);
                };
            }
            case "ui-finds" -> {
                s.with("props", List.of(new Prop(1, "poi.cache", null, x + 40, y + 260, 20, 14, "idle", 0, null)));
                s.with("markers", List.of(new Marker("objective", x + 700, y + 60)));
                s.with("spec", board(seed).get(1));
                top = p -> {
                    p.waypoint().toggle(x - 600, y + 20, 0);
                    return null;
                };
            }
            case "ui-travel" -> {
                s.with("focus", new Prop(1, "prop.gate", "gate.t1_b", x, y, 58, 60, "open", 1, "Travel"));
                top = p -> new MapScreen(services, p, true);
            }
            case "ui-cache" -> top = p -> new CacheScreen(services, p, new Prop(1, "poi.cache", "res.iron", x + 10, y, 20, 14, "idle", 0, "Open"));
            case "ui-levelup" -> {
                events.add(new GameEvent.LevelUp(7));
                events.add(new GameEvent.PickedUp("res.iron", 18, x, y));
                s.with("offer", List.of(new Card("up.demolitionist", 1), new Card("up.blood_iron", 1), new Card("up.thick_hide", 2)))
                    .with("stats", new Ranks(real.stats(), Map.of("up.hot_loads", 2, "up.conductor", 1, "up.thick_hide", 1, "up.quick_hands", 1)));
            }
            case "ui-levelup-guns" -> s.with("offer", List.of(new Card("up.combustor", 1), new Card("up.quick_hands", 2), new Card("up.rock_shield", 1)))
                    .with("stats", new Ranks(real.stats(), Map.of("up.hot_loads", 2, "up.conductor", 1, "up.thick_hide", 1, "up.quick_hands", 1)));
            case "ui-levelup-overclocks" -> s.with("offer", List.of(new Card("up.oc_rivet", 1), new Card("up.oc_scatter", 1), new Card("up.combustor", 2)))
                    .with("stats", new Ranks(real.stats(), Map.of("up.oc_mortar", 1, "up.oc_flamer", 1, "up.oc_cryo", 1, "up.oc_arc", 1, "up.oc_rivet", 1,
                            "up.combustor", 1)));
            case "ui-pause" -> {
                s.with("feats", career(Set.of(), Set.of()));
                s.with("commissions", List.of(new CommissionView("com.caches", "A nose for chests", 1, 3, false),
                        new CommissionView("com.shrine", "Old faith", 1, 1, true), new CommissionView("com.unhurt", "Steady hands", 0, 1, false)));
                top = p -> new PauseScreen(services, p);
            }
            case "ui-leave" -> {
                s.with("crate", Map.of("res.iron", 60));
                top = p -> new ConfirmScreen(services, "Leave now?", PauseScreen.loss(p.run()), "Leave", () -> { });
            }
            case "ui-briefing" -> top = p -> new BriefingScreen(services, p.run());
            case "ui-build" -> { }
            case "ui-built" -> top = p -> {
                BuildingScreen screen = new BuildingScreen(services, p, "bld.medbay");
                screen.built(0);
                return screen;
            };
            case "ui-recipe" -> top = p -> looking(new BuildingScreen(services, p, "bld.forge"), "wpn.flamer");
            case "ui-recipe-far" -> {
                s.with("profile", Profile.fresh(1).withBank(Map.of("res.iron", 90)));
                top = p -> looking(new BuildingScreen(services, p, "bld.forge"), "wpn.mortar");
            }
            case "ui-recipe-locked" -> {
                s.with("profile", Profile.fresh(1).withBank(Map.of("res.iron", 90)));
                top = p -> looking(new BuildingScreen(services, p, "bld.workshop"), "tool.siphon");
            }
            default -> top = p -> new BuildingScreen(services, p, "bld." + name.substring(3));
        }
        PlayScreen play = new PlayScreen(services, s.run(), (_, run) -> new PlayerInput(name.equals("ui-hud") ? PlayerInput.DRILL : 0,
                run.player().body().centerX() + 70, run.player().body().centerY() + 20));
        // What a player has seen after a while: a ragged band down to a little below.
        play.reveal((wx, wy) -> Math.abs(wx - x) < 700 - (wy - y) * 0.2f + 300 * BiomeStrip.noise(wx / 160.0, wy / 160.0, 1) && wy < y + 420);
        Function<PlayScreen, Screen> opened = top;
        return new Opening(services, play, () -> {
            events.forEach(play::event);
            Screen menu = opened.apply(play);
            if (menu != null) {
                services.screens().push(menu);
            } else if (name.equals("ui-build")) {
                play.buildMode().toggle();
            }
        });
    }

    /** The real prospector with other numbers. */
    private static PlayerView hero(PlayerView real, float health, int status) {
        List<PlayerView.WeaponView> weapons = List.of(new PlayerView.WeaponView("wpn.rivet_gun", 17, 24, 0),
                new PlayerView.WeaponView("wpn.scattergun", 0, 6, 0.4f));
        Map<String, Object> answers = Map.of("health", health * 120, "maxHealth", 120f, "status", status, "air", 0.55f, "fuel", 0.4f,
                "weapons", weapons, "utility", "tool.siphon", "utilityAmount", 240, "utilityMat", Mat.LAVA, "barrier", 20f);
        return (PlayerView) Proxy.newProxyInstance(PlayerView.class.getClassLoader(), new Class<?>[] {PlayerView.class}, (_, method, args) -> {
            Object answer = answers.get(method.getName());
            return answer != null ? answer : method.invoke(real, args);
        });
    }

    /** The gates of the world, some of them found; in a world without any, one far away and one here. */
    private static List<GateView> gates(Run run, int x, int y) {
        List<GateView> all = new ArrayList<>();
        all.add(new GateView("gate.base", run.layout().baseX() - 60, run.layout().groundY(), true, true, 1, false));
        int n = 0;
        for (Place p : run.layout().places(Place.Type.GATE)) {
            n++;
            all.add(new GateView(p.ref(), p.x(), p.y(), n < 6, n == 1 || n == 2 || n == 4, 0, n == 5));
        }
        if (n == 0) {
            all.add(new GateView("gate.t1_a", x - 1300, y + 40, false, false, 0.25f, false));
        }
        return all;
    }
}
