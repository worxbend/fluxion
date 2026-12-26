package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.audio.AudioOut;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Purchases;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.player.Weapons;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.scenario.Arena;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** What the screens say, checked without a window. */
class PlayTextsTest {
    private static final int LARGE_W = 320;

    private final Arena arena = new Arena();
    private final Expedition real = Expedition.start(new RunSetup(RunSpec.first(1), Profile.fresh(1), SaveStores.memory(Profile.fresh(1)), arena),
            _ -> { });

    @AfterEach
    void close() {
        real.close();
    }

    private record Bag(Map<String, Integer> contents, int used, int capacity) implements BagView {
        @Override
        public int count(String id) {
            return contents.getOrDefault(id, 0);
        }
    }

    @Test
    void aTipMakesRoomAfterAWhile() {
        Hints hints = new Hints(real, _ -> { });
        for (int i = 0; i < 60; i++) {
            hints.tick();
        }
        String first = hints.current();
        assertTrue(first.contains("to walk"), first);
        for (int i = 0; i < 1000; i++) {
            hints.tick();
        }
        assertNotEquals(first, hints.current());
    }

    @Test
    void markersAtTheEdgeNeverCoverEachOther() {
        List<float[]> taken = new ArrayList<>();
        for (float[] want : new float[][] {{240, 194}, {238, 194}, {250, 194}, {454, 100}, {454, 110}, {26, 62}, {27, 62}}) {
            float[] at = Hud.makeRoom(taken, want[0], want[1], 26, 454, 62, 194);
            taken.add(new float[] {at[0], at[1], Hud.POINTER_W / 2f, Hud.POINTER_H / 2f});
        }
        assertEquals(240, taken.getFirst()[0], "the first stays where it points");
        for (float[] a : taken) {
            assertTrue(a[0] >= 26 && a[0] <= 454 && a[1] >= 62 && a[1] <= 194);
            for (float[] b : taken) {
                assertTrue(a == b || Math.abs(a[0] - b[0]) >= Hud.POINTER_W || Math.abs(a[1] - b[1]) >= Hud.POINTER_H);
            }
        }
    }

    @Test
    void markersLeaveThePromptFree() {
        float[] prompt = {240, 62, 80, 9};
        float[] at = Hud.makeRoom(List.of(prompt), 250, 62, 26, 454, 62, 194);
        assertTrue(Math.abs(at[0] - 240) >= 80 + Hud.POINTER_W / 2f, "moved beside it, not under it");
        assertEquals(62, at[1]);
    }

    @Test
    void arrowsStayOffThePanelsWithLargeText() {
        // The contract panel with a whole step of the guide below it, on the 320 x 180 canvas.
        List<float[]> taken = new ArrayList<>(List.of(Hud.box(166, 0, 154, 120), Hud.box(0, 0, 70, 64)));
        for (float[] want : new float[][] {{294, 80}, {294, 100}, {200, 62}, {26, 62}, {160, 62}}) {
            float[] at = Hud.makeRoom(taken, want[0], want[1], 26, 294, 62, 100);
            for (float[] o : taken) {
                assertTrue(Math.abs(o[0] - at[0]) >= o[2] + Hud.POINTER_W / 2f || Math.abs(o[1] - at[1]) >= o[3] + Hud.POINTER_H / 2f,
                        at[0] + "," + at[1] + " for " + want[0] + "," + want[1]);
            }
        }
    }

    private record Director(Beat beat, float untilSurge, float minute) implements DirectorView {}

    @Test
    void nobodyCountsDownToNothing() {
        assertEquals("Quiet for now", Hud.wave(real.director()), "at the base the swarm is off");
        assertEquals("Wave in 0:42", Hud.wave(new Director(DirectorView.Beat.BUILD, 42, 1)));
        assertEquals("Wave", Hud.wave(new Director(DirectorView.Beat.SURGE, 0, 1)));
    }

    @Test
    void theNearestTaskComesFirstAndTheWayHomeOnlyInTheFlight() {
        int x = Math.round(real.player().body().centerX());
        int y = Math.round(real.player().body().centerY());
        List<Marker> all = List.of(new Marker("home", x, y), new Marker("objective", x + 900, y), new Marker("vein", x - 300, y), new Marker("objective", x + 100, y));
        Staged s = new Staged(real).with("markers", all).with("phase", RunPhase.OBJECTIVE);
        assertEquals(List.of(all.get(3), all.get(2), all.get(1)), Hud.tasks(s.run()));
        assertEquals(List.of(all.get(0)), Hud.tasks(s.with("phase", RunPhase.SURGE).run()));
    }

    @Test
    void theMapShowsWhatHasBeenSeen() {
        int y = arena.groundY();
        Prop chest = new Prop(1, "poi.cache", null, 400, y + 100, 20, 14, "idle", 0, null);
        Prop shrine = new Prop(2, "poi.shrine", null, 460, y + 100, 20, 14, "open", 0, null);
        Prop unseen = new Prop(3, "poi.cache", null, 900, y + 100, 20, 14, "idle", 0, null);
        Run run = new Staged(real).with("props", List.of(chest, shrine, unseen)).with("gates", List.of())
                .with("markers", List.of(new Marker("vein", 500, y + 10))).run();
        List<String> said = MapScreen.things(run, (wx, _) -> wx < 800).stream().map(t -> t.said(y)).toList();
        assertEquals(List.of("Cache, 100 m deep", "Shrine, used, 100 m deep", "New vein, 10 m deep"), said);
        real.player().teleport(480, y);
        assertEquals(chest, Hud.find(run, (wx, _) -> wx < 800), "the shrine is used");
        assertNull(Hud.find(run, (_, _) -> false));
    }

    @Test
    void aMarkGoesOnTheSecondClickAndWhenReached() {
        Waypoint mark = new Waypoint();
        mark.toggle(500, 500, 56);
        assertTrue(mark.isSet());
        mark.toggle(900, 500, 56);
        assertEquals(900, mark.x(), "there is one mark: it moves");
        mark.toggle(910, 505, 56);
        assertFalse(mark.isSet());
        mark.toggle(500, 500, 56);
        real.player().teleport(560, 500);
        mark.tick(real.player().body());
        assertTrue(mark.isSet());
        real.player().teleport(520, 510);
        mark.tick(real.player().body());
        assertFalse(mark.isSet());
    }

    @Test
    void numbersReadWell() {
        assertEquals("0:42", Texts.clock(41.2f));
        assertEquals("1:05", Texts.clock(65));
        assertEquals("0:00", Texts.clock(0));
        assertEquals("1.3", Texts.number(1.3f));
        assertEquals("+10%", Texts.value(Bonus.percent(Stat.WEAPON_DAMAGE, 0.1f)));
        assertEquals("-20%", Texts.value(Bonus.percent(Stat.STRUCTURE_COST, -0.2f)));
        assertEquals("25%", Texts.value(Bonus.set(Stat.RECALL_LOSS, 0.25f)));
        assertEquals("msg.from_the_future", Texts.message("msg.from_the_future"));
    }

    @Test
    void everyBuildingBonusHasAName() {
        for (BuildingDef d : Buildings.ALL.all()) {
            for (int level = 1; level <= d.maxLevel(); level++) {
                for (Bonus b : d.bonuses(level)) {
                    String name = Texts.stat(b.stat());
                    assertTrue(Character.isUpperCase(name.charAt(0)), b.stat() + " is shown as " + name);
                }
            }
        }
    }

    @Test
    void cluesOnCardsNameTheGoal() {
        assertEquals("Bring together 120 iron", ContractCard.objective(RunSpec.first(1)));
        ContractTypes.ALL.all().forEach(d -> assertFalse(
                ContractCard.objective(new RunSpec(1, d.id(), 4, "res.gold", 3, 1, false)).isBlank()));
    }

    @Test
    void aGateCostsLessTheMoreItWasCranked() {
        assertEquals(20, GateScreen.units(20, 0, false));
        assertEquals(10, GateScreen.units(20, 0, true));
        assertEquals(5, GateScreen.units(20, 0.75f, false));
        assertEquals(1, GateScreen.units(4, 0.99f, true));
    }

    @Test
    void buildingsSayWhatIsMissing() {
        BuildingDef vault = Buildings.ALL.get("bld.vault");
        Profile poor = Profile.fresh(1).withBuildings(Map.of("bld.hearth", 2));
        assertEquals("Not enough ore", BuildingScreen.refusal(vault, poor));
        assertNull(BuildingScreen.refusal(vault, poor.withBank(Map.of("res.iron", 80, "res.coal", 30))));
        assertEquals("Needs Hearth level 2", BuildingScreen.refusal(vault, Profile.fresh(1).withBank(Map.of("res.iron", 999, "res.coal", 999))));
        assertEquals("Needs 2 Seals", BuildingScreen.refusal(Buildings.ALL.get("bld.hearth"), poor.withBuildings(Map.of())));
        assertEquals("Fully upgraded", BuildingScreen.refusal(vault, poor.withBuildings(Map.of("bld.vault", 5))));
        assertNull(BuildingScreen.refusal(Buildings.ALL.get("bld.medbay"), Profile.fresh(1).withBank(Map.of("res.iron", 40, "res.coal", 20))));
    }

    @Test
    void damagePerSecondCountsTheReload() {
        // 24 rivets of 9 in 4 s, then 1.1 s of reloading.
        assertEquals(24 * 9 / 5.1f, BuildingScreen.perSecond(Weapons.ALL.get("wpn.rivet_gun")), 1e-3);
        assertEquals(4 * 60 / 5.8f, BuildingScreen.perSecond(Weapons.ALL.get("wpn.mortar")), 1e-3);
    }

    @Test
    void leavingTellsWhereTheBagGoes() {
        Run run = new Staged(real).with("bag", new Bag(Map.of("res.iron", 12, "res.coal", 5), 17, 100)).run();
        assertTrue(PauseScreen.loss(run).contains("banked first: 17 units"));
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        assertTrue(PauseScreen.loss(run).contains("You lose the 17 units"));
        assertTrue(PauseScreen.loss(new Staged(real).with("bag", new Bag(Map.of(), 0, 100)).run()).contains("Your bag is empty"));
    }

    @Test
    void theSealedCrateIsNamedWhereItIsLost() {
        Staged s = new Staged(real).with("bag", new Bag(Map.of("res.iron", 40), 40, 100)).with("crate", Map.of("res.iron", 60));
        assertFalse(PauseScreen.loss(s.run()).contains("crate"), "safe at the base");
        assertTrue(SummaryScreen.Outcome.of(s.with("phase", RunPhase.FAILED).run()).crate());
        assertFalse(SummaryScreen.Outcome.of(s.with("phase", RunPhase.ABANDONED).run()).crate());
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        assertTrue(PauseScreen.loss(s.run()).contains("You lose the 40 units in your bag and the sealed crate: 60 iron."), PauseScreen.loss(s.run()));
        SummaryScreen.Outcome left = SummaryScreen.Outcome.of(s.run());
        assertEquals(Map.of("res.iron", 100), left.lost());
        assertTrue(left.crate());
        s.with("bag", new Bag(Map.of(), 0, 100));
        assertTrue(PauseScreen.loss(s.run()).contains("You lose the sealed crate: 60 iron."), PauseScreen.loss(s.run()));
        assertEquals(Map.of(), SummaryScreen.Outcome.of(s.with("phase", RunPhase.EXTRACTED).run()).lost());
    }

    @Test
    void hintsFitTheScreenWithLargeText() {
        Bindings bindings = new Bindings();
        for (String text : new Hints(real, _ -> { }).texts()) {
            List<String> lines = Rich.width(bindings, text) <= LARGE_W - 20 ? List.of(text) : Hud.halves(text);
            for (String line : lines) {
                assertTrue(Rich.width(bindings, line) <= LARGE_W - 4, line + " is " + Rich.width(bindings, line));
            }
        }
    }

    @Test
    void keysInTextsFollowTheBindings() {
        Bindings bindings = new Bindings();
        int before = Rich.width(bindings, "{INTERACT} opens");
        bindings.bind(Action.INTERACT, com.badlogic.gdx.Input.Keys.SPACE);
        assertNotEquals(before, Rich.width(bindings, "{INTERACT} opens"));
    }

    @Test
    void theGuideFitsAndFollowsThePlayer() {
        Bindings bindings = new Bindings();
        Guide fresh = new Guide(real);
        for (Guide.Step s : fresh.steps()) {
            List<String> lines = Rich.wrap(bindings, s.text(), 134);
            assertTrue(lines.size() <= 5, s.title() + " takes " + lines.size() + " lines");
            for (String line : lines) {
                assertTrue(Rich.width(bindings, line) <= 134, line);
            }
        }
        assertEquals("Try your legs", fresh.now().title());
        // Somebody who starts by banking ore needs no word about drilling and gates.
        Guide quick = new Guide(new Staged(real).with("phase", RunPhase.SIEGE).with("siegeLeft", 40f).run());
        for (int i = 0; i < 12; i++) {
            quick.tick();
        }
        assertEquals("Hold the base", quick.now().title());
    }

    @Test
    void theHandbookFitsLargeText() {
        Bindings bindings = new Bindings();
        for (HandbookScreen.Page p : HandbookScreen.Page.values()) {
            for (HandbookScreen.Entry e : p.entries) {
                Rich.wrap(bindings, e.text(), 252).forEach(l -> assertTrue(Rich.width(bindings, l) <= 252, l));
            }
        }
    }

    @Test
    void aSlowerGameLeavesOutTicksEvenly() {
        for (int percent = 60; percent <= 100; percent += 10) {
            Pace pace = new Pace();
            int ran = 0;
            int waits = 0;
            for (int i = 0; i < 600; i++) {
                boolean due = pace.due(percent / 100f);
                ran += due ? 1 : 0;
                waits = due ? 0 : waits + 1;
                assertTrue(waits <= 1, "never two in a row");
            }
            assertEquals(6 * percent, ran, 1);
        }
    }

    @Test
    void theSummaryNamesTheAssists() {
        assertNull(SummaryScreen.assist(1, 1));
        assertEquals("Assist: damage 50%, speed 80%", SummaryScreen.assist(0.5f, 0.8f));
        assertEquals("Assist: speed 60%", SummaryScreen.assist(1, 0.6f));
    }

    @Test
    void theSummaryAddsUpWhatFeatsPaid() {
        List<FeatView> feats = List.of(new FeatView("feat.dig", 0, 200, 200, true, true, Cost.of("20 Fe 10 Co")), new FeatView("feat.bank", 40, 40, 40, true, false),
                new FeatView("feat.queen", 0, 1, 1, true, true, Cost.of("60 Fe")), new FeatView("feat.chain", 0, 20, 20, true, true, Cost.of("40 Fe 20 Co")));
        SummaryScreen.Outcome out = SummaryScreen.Outcome.of(new Staged(real).with("feats", feats).with("profile", profile(Map.of(), Map.of("bld.hearth", 3), 0)).run());
        assertEquals(List.of("feat.queen", "feat.chain", "feat.dig"), out.fresh().stream().map(FeatView::id).toList(), "gold first, the old one not at all");
        // The queen fell before the third Hearth was built: what was paid counts, not what it would pay now.
        assertEquals(Map.of("res.iron", 120, "res.coal", 30), out.featPay().units());
    }

    @Test
    void featsWonByWinningAreSeenFirstAndTheLookWaitsForAll() {
        List<String> rung = new ArrayList<>();
        AudioOut ear = (AudioOut) Proxy.newProxyInstance(AudioOut.class.getClassLoader(), new Class<?>[] {AudioOut.class}, (_, m, args) -> {
            if (m.getName().equals("ui")) {
                rung.add((String) args[0]);
            }
            return null;
        });
        FeatPlate plate = new FeatPlate(new Services(null, null, ear, null, null, null, null, null));
        plate.take("msg.joy.feat.level");
        plate.take("msg.joy.feat.win");
        int left = 2;
        int ticks = 0;
        while (left > 0) {
            left = plate.celebrate(++ticks);
            assertEquals(ticks <= 60 ? "feat.win" : ticks <= 120 ? "feat.level" : null, plate.shown(), "tick " + ticks);
        }
        assertEquals(121, ticks);
        assertEquals(List.of("sfx.feat"), rung, "the core rang for the first");
        assertTrue(PlayScreen.winLasts(100, 0) && !PlayScreen.winLasts(101, 0));
        assertTrue(PlayScreen.winLasts(101, 1) && PlayScreen.winLasts(280, 1) && !PlayScreen.winLasts(281, 1));
    }

    @Test
    void whatIsOfferedCanBeBought() {
        Map<String, Integer> plenty = Map.of("res.iron", 900, "res.coal", 900, "res.gold", 900, "res.blastspar", 900, "res.rimeglass", 900, "res.ember", 900);
        for (Profile p = profile(plenty, Map.of("bld.hearth", 1), 6); ; ) {
            for (BuildingDef d : Buildings.ALL.all()) {
                assertEquals(BuildingScreen.refusal(d, p) == null, Purchases.building(p, d.id()) != null, d.id());
            }
            BuildingDef next = Goals.affordable(p);
            if (next == null) {
                assertTrue(p.buildings().size() >= 4 && p.level("bld.hearth") == 3, "bought a lot: " + p.buildings());
                break;
            }
            p = Purchases.building(p, next.id());
        }
    }

    @Test
    void aLossComesWithAdvice() {
        var failed = RunPhase.FAILED;
        assertTrue(SummaryScreen.advice(failed, RunSpec.first(1), 0, "9 coal: Hearth 2", 45).startsWith("Bank earlier"));
        Profile rich = Profile.fresh(1).withBank(Map.of("res.iron", 60, "res.coal", 20));
        assertEquals("You can afford the Medbay: 10 more health",
                SummaryScreen.advice(failed, RunSpec.first(1), 60, Goals.next(rich), 5));
        assertEquals("9 coal: Hearth 2",
                SummaryScreen.advice(RunPhase.EXTRACTED, new RunSpec(1, "msn.haul", 2, "res.gold", 3, 1, false), 9, "9 coal: Hearth 2", 0));
    }

    private static Profile profile(Map<String, Integer> bank, Map<String, Integer> buildings, int seals) {
        return Profile.fresh(1).withBank(bank).withBuildings(buildings).withSeals(seals);
    }

    @Test
    void theNearestGoalIsNamed() {
        Map<String, Integer> most = Map.of("bld.medbay", 1, "bld.drafting", 1, "bld.ramparts", 1);
        assertEquals("1 more Seal and 9 coal: Hearth 2", Goals.next(profile(Map.of("res.iron", 200, "res.coal", 51), most, 1)));
        assertEquals("You can afford the Hearth 2: contracts of tier 2", Goals.offer(profile(Map.of("res.iron", 200, "res.coal", 90), Map.of(), 2)));
        assertEquals("You can afford the Medbay: 10 more health", Goals.offer(profile(Map.of("res.iron", 200, "res.coal", 90), Map.of(), 1)));
        assertNull(Goals.offer(Profile.fresh(1)));
        assertEquals("30 more iron and 10 coal: Drafting Hall", Goals.next(Profile.fresh(1).withBank(Map.of())));
        for (String id : Goals.ORDER) {
            BuildingDef d = Buildings.ALL.get(id);
            for (int level = d.startLevel() + 1; level <= d.maxLevel(); level++) {
                assertFalse(Goals.gain(d, level).startsWith("0"), id + " " + level);
            }
        }
    }

    @Test
    void buildingsSayInFrontOfThemWhatTheyWait() {
        BuildingDef forge = Buildings.ALL.get("bld.forge");
        assertEquals("Forge 2: after Hearth 2", Goals.prompt(forge, Profile.fresh(1)));
        Map<String, Integer> two = Map.of("bld.hearth", 2);
        assertEquals("Forge 2: 40 iron and 20 coal to go", Goals.prompt(forge, profile(Map.of("res.iron", 50, "res.coal", 30), two, 2)));
        assertEquals("Forge: level 2 ready", Goals.prompt(forge, profile(Map.of("res.iron", 90, "res.coal", 50), two, 2)));
        assertEquals("Hearth 2: after 2 more Seals", Goals.prompt(Buildings.ALL.get("bld.hearth"), Profile.fresh(1)));
    }

    private static Guide.Step after(Guide g) {
        for (int i = 0; i < 12; i++) {
            g.tick();
        }
        return g.now();
    }

    @Test
    void theGuideCatchesUpWithWhoeverRunsAhead() {
        Run outside = new Staged(real).with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1)).run();
        Guide g = new Guide(outside);
        assertEquals("Try your legs", after(g).title());
        assertTrue(g.silent().contains("hint.coal"), "ores can wait");
        g.event(new GameEvent.Dug(Mat.STONE, 150, 0, 0));
        assertEquals("Fill your pockets", after(g).title(), "who digs has legs");
        assertFalse(g.silent().contains("hint.coal"));
        g.event(new GameEvent.GatePowered("gate.t1_a"));
        assertEquals("Take it home", after(g).title());
        g.event(new GameEvent.Banked(40));
        assertEquals("Finish the quota", after(g).title(), "nothing to buy");
    }

    @Test
    void aChestNearbyIsPointedOutUntilItIsOpenOrFarAway() {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        Body b = real.player().body();
        for (int far : new int[] {150, 230, 300}) {
            Prop shut = new Prop(1000, "poi.cache", "res.iron", (int) b.centerX() + far, (int) b.centerY(), 20, 14, "idle", 0, "Open");
            Staged stage = new Staged(real).with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1));
            Guide g = new Guide(stage.with("props", List.of(shut)).run());
            assertEquals(far < 200 ? "A chest" : "Try your legs", after(g).title());
            assertEquals(far < 200, g.count().isEmpty());
        }
        Prop open = new Prop(1000, "poi.cache", "res.iron", (int) b.centerX() + 50, (int) b.centerY(), 20, 14, "open", 0, null);
        Guide g = new Guide(new Staged(real).with("phase", RunPhase.OBJECTIVE).with("props", List.of(open)).run());
        assertEquals("Try your legs", after(g).title());
    }

    @Test
    void aFullVaultIsSpentFirst() {
        Profile rich = profile(Map.of("res.iron", 60, "res.coal", 20), Map.of(), 0);
        Guide g = new Guide(new Staged(real).with("phase", RunPhase.BRIEF).with("profile", rich).run());
        assertEquals("Spend it", after(g).title());
        assertTrue(g.now().text().contains("Medbay: 10 more health"), g.now().text());
        assertEquals("guide", g.now().where().get().type(), "an arrow leads there");
        g.event(new GameEvent.Acquired("bld.medbay", 1));
        assertEquals("Try your legs", after(g).title(), "buying does not teach walking");
    }

    private static void ticks(Hints h, int n) {
        for (int i = 0; i < n; i++) {
            h.tick();
        }
    }

    @Test
    void aHintStaysUntilItIsFollowedAndNeverComesBack() {
        List<String> learned = new ArrayList<>();
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        Hints h = new Hints(new Staged(real).with("phase", RunPhase.OBJECTIVE)
                .with("profile", new Profile(Map.of(), Map.of(), Set.of(), Map.of(), 0, 0, 0, 1, Set.of("hint.move"), 1)).run(), learned::add);
        ticks(h, 20);
        assertEquals("Hold {DRILL} to drill", h.current(), "walking was learnt in an earlier run");
        h.event(new GameEvent.Dug(Mat.STONE, 60, 0, 0));
        ticks(h, 600);
        assertEquals("Hold {DRILL} to drill", h.current());
        h.event(new GameEvent.Dug(Mat.STONE, 60, 0, 0));
        ticks(h, 20);
        assertEquals(List.of("hint.drill"), learned);
        assertNotEquals("Hold {DRILL} to drill", h.current());
    }

    private Hints wise(Staged s, List<String> learned) {
        // Everything else is known.
        Set<String> all = Set.of("hint.move", "hint.wake", "hint.siege", "hint.shoot", "hint.drill", "hint.ore", "hint.gate", "hint.bag", "hint.coal",
                "hint.gold", "hint.recall", "hint.build");
        return new Hints(s.with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1).withHints(all)).run(), learned::add);
    }

    @Test
    void aBoilerIsExplainedOneThingAtATime() {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        real.player().equip(2, "tool.siphon");
        int x = arena.baseX() + 330;
        Staged s = new Staged(real);
        List<String> learned = new ArrayList<>();
        Hints h = wise(s, learned);
        s.with("props", List.of(new Prop(5000, "prop.boiler", null, x, arena.groundY(), 40, 40, "idle", 0, "Put in coal, 20 missing")));
        ticks(h, 20);
        assertEquals("A boiler wants coal first. {INTERACT} puts it in", h.current());
        s.with("props", List.of(new Prop(5000, "prop.boiler", null, x, arena.groundY(), 40, 40, "idle", 0, "Needs water, 300 more: pour it with {UTILITY}")));
        ticks(h, 20);
        assertEquals("Now water: pour it in, or dig it a channel", h.current());
        s.with("props", List.of(new Prop(5000, "prop.boiler", null, x, arena.groundY(), 40, 40, "work", 0.2f, null)));
        ticks(h, 20);
        assertEquals("Stay close until it holds. Drill it if it stalls", h.current());
        s.with("props", List.of(new Prop(5000, "prop.boiler", null, x, arena.groundY(), 40, 40, "open", 1, null)));
        ticks(h, 20);
        assertNull(h.current());
        assertEquals(List.of("hint.boiler_coal", "hint.boiler_water", "hint.boiler_hold"), learned);
    }

    @Test
    void theSiphonIsExplainedBesideWaterUntilItHasPoured() {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        real.player().equip(2, "tool.siphon");
        List<String> learned = new ArrayList<>();
        Staged s = new Staged(real);
        Hints h = wise(s, learned);
        ticks(h, 20);
        assertNull(h.current(), "nothing to suck");
        // The tip looks at every fifth cell.
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < 6; j++) {
                real.world().put(arena.baseX() + 340 + i, arena.groundY() + 5 + j, Mat.WATER);
            }
        }
        ticks(h, 20);
        assertEquals("Hold {UTILITY} at water to fill the siphon, elsewhere to pour", h.current());
        assertEquals(List.of(), learned);
    }

    private void putCoal() {
        for (int i = 0; i < 20; i++) {
            for (int j = 0; j < 20; j++) {
                real.world().put(arena.baseX() + 340 + i, arena.groundY() + 5 + j, Mat.COAL);
            }
        }
    }

    private Hints learningCoal(Staged s) {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        putCoal();
        Set<String> known = Set.of("hint.move", "hint.drill", "hint.recall", "hint.wake", "hint.siege", "hint.shoot");
        return new Hints(s.with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1).withHints(known)).run(), _ -> { });
    }

    private static final String COAL = "Coal burns. One spark sets the vein alight";

    @Test
    void anOreIsExplainedBrieflyAndTwice() {
        Hints h = learningCoal(new Staged(real));
        int longest = 0;
        int row = 0;
        int times = 0;
        for (int i = 0; i < 120 * 60; i++) {
            h.tick();
            row = COAL.equals(h.current()) ? row + 1 : 0;
            times += row == 1 ? 1 : 0;
            longest = Math.max(longest, row);
        }
        assertEquals(2, times);
        assertTrue(longest > 200 && longest <= 300, "ticks: " + longest);
    }

    @Test
    void noOreIsExplainedInAFightOrOnceTheDeepIsAwake() {
        Staged s = new Staged(real);
        Hints h = learningCoal(s);
        ticks(h, 20);
        assertEquals(COAL, h.current());
        s.with("phase", RunPhase.SURGE);
        assertNull(h.current(), "at once, without lingering");
        ticks(h, 400);
        assertNull(h.current());
        Staged fight = new Staged(real);
        Hints other = learningCoal(fight);
        real.swarm().spawn("enm.skitterling", arena.baseX() + 360, arena.groundY());
        ticks(other, 60);
        assertNull(other.current());
    }

    @Test
    void nobodyIsToldToFeedAGateThatTakesNothing() {
        int x = arena.baseX() + 300;
        real.player().teleport(x, arena.groundY());
        Set<String> known = Set.of("hint.move", "hint.wake", "hint.siege", "hint.shoot", "hint.drill", "hint.ore");
        Staged s = new Staged(real).with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1).withHints(known))
                .with("gates", List.of(new GateView("gate.t1_a", x + 50, arena.groundY(), true, false, 0, false)));
        Hints h = new Hints(s.run(), _ -> { });
        h.event(new GameEvent.GateFound("gate.t1_a"));
        ticks(h, 20);
        assertTrue(h.current().startsWith("Feed it ore"), h.current());
        s.with("phase", RunPhase.SURGE);
        ticks(h, 20);
        assertEquals("Stand by the gate to crank it. Cranking is loud", h.current());
    }

    @Test
    void whoStandsAtABoilerIsNotStuck() {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        List<Prop> boiler = List.of(new Prop(5000, "prop.boiler", null, arena.baseX() + 330, arena.groundY(), 40, 40, "idle", 0, null));
        Set<String> known = Set.of("hint.move", "hint.wake", "hint.siege", "hint.shoot", "hint.drill", "hint.ore", "hint.boiler_water");
        Staged s = new Staged(real).with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1).withHints(known)).with("props", boiler);
        Hints h = new Hints(s.run(), _ -> { });
        for (int i = 0; i < 90 * 60; i++) {
            h.tick();
            assertNull(h.current());
        }
        s.with("props", List.of());
        ticks(h, 39 * 60);
        assertNull(h.current());
        ticks(h, 2 * 60);
        assertTrue(h.current().startsWith("Stuck?"), h.current());
        s.with("props", boiler);
        ticks(h, 15);
        assertNull(h.current());
    }

    @Test
    void whoHasWonIsSentToTheAscender() {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        putCoal();
        Staged s = new Staged(real).with("phase", RunPhase.SIEGE).with("siegeLeft", 0f);
        Hints h = new Hints(s.run(), _ -> { });
        ticks(h, 20);
        assertEquals("You have won. Board the Ascender to be paid", h.current());
    }

    @Test
    void theWordAboutFightingGivesWay() {
        real.player().teleport(arena.baseX() + 300, arena.groundY());
        real.swarm().spawn("enm.skitterling", arena.baseX() + 360, arena.groundY());
        Staged s = new Staged(real).with("phase", RunPhase.OBJECTIVE).with("profile", Profile.fresh(1));
        Guide g = new Guide(s.run());
        g.event(new GameEvent.Dug(Mat.STONE, 150, 0, 0));
        assertEquals("Defend yourself", after(g).title());
        g.event(new GameEvent.EnemyKilled("enm.glutton", 1, 0, 0));
        assertEquals(0, g.now().share().get(), "a glutton is no practice");
        int x = arena.baseX() + 300;
        s.with("gates", List.of(new GateView("gate.t1_a", x + 50, arena.groundY(), true, false, 0, false)));
        assertEquals("Fill your pockets", after(g).title(), "a gate at hand");
        s.with("gates", List.of());
        assertEquals("Defend yourself", after(g).title());
        for (int i = 0; i < 12 * 60; i++) {
            g.tick();
        }
        assertEquals("Fill your pockets", g.now().title(), "said for long enough");
        Guide other = new Guide(s.run());
        other.event(new GameEvent.GatePowered("gate.t1_a"));
        assertEquals("Take it home", after(other).title());
    }

    @Test
    void theSiegeCountsItsWaves() {
        Staged s = new Staged(real).with("phase", RunPhase.SIEGE).with("siegeLeft", 75f);
        Guide g = new Guide(s.run());
        assertTrue(after(g).text().startsWith("Wave 1 of 3."), g.now().text());
        s.with("siegeLeft", 49f);
        assertTrue(after(g).text().startsWith("Wave 2 of 3."), g.now().text());
        s.with("siegeLeft", 1f);
        assertTrue(after(g).text().startsWith("Wave 3 of 3."), g.now().text());
        assertEquals(74 / 75f, g.now().share().get(), 0.001f);
    }

    private record Goal(String title, String task, int done, int target) implements MissionView {}

    @Test
    void feedingAGateShowsWhatItCostsTheQuota() {
        Staged s = new Staged(real).with("mission", new Goal("", "", 122, 200));
        assertEquals("Quota 122 > 102", GateScreen.quota(s.run(), "res.iron", 20));
        assertEquals("", GateScreen.quota(s.run(), "res.coal", 10));
        assertEquals("", GateScreen.quota(s.with("spec", new RunSpec(1, "msn.boilers", 1, "res.coal", 3, 1, false)).run(), "res.coal", 10));
    }

    @Test
    void warningsComeBeforePraise() {
        assertEquals(Notices.Rank.WARNING, Notices.rank("msg.siege_all"));
        assertEquals(Notices.Rank.WARNING, Notices.rank("msg.wave_flood"));
        assertEquals(Notices.Rank.WARNING, Notices.rank("msg.wake_warning"));
        assertEquals(Notices.Rank.PRAISE, Notices.rank("msg.joy.seen.enm.borer"));
        assertEquals(Notices.Rank.NEWS, Notices.rank("msg.joy.layer_dust"));
        assertEquals(Notices.Rank.NEWS, Notices.rank("msg.bag_full"));
        Notices n = new Notices();
        for (String praise : List.of("Gate found", "The gate has power", "First kill: Borer", "One too many")) {
            n.say(praise, 0, Notices.Rank.PRAISE);
        }
        assertEquals(List.of("Gate found"), said(n));
        for (int i = 0; i <= 150; i++) {
            n.tick();
        }
        assertEquals(List.of("The gate has power"), said(n), "the next one after the first has gone");
        n.say("Bag full", 0, Notices.Rank.NEWS);
        assertEquals(List.of("Bag full", "The gate has power"), said(n));
        n.say("All of them now", 0, Notices.Rank.WARNING);
        assertEquals(List.of("All of them now", "Bag full"), said(n), "out of the way");
        for (int i = 0; i <= 150; i++) {
            n.tick();
        }
        assertEquals(List.of(), said(n), "nor does it come back");
    }

    private static List<String> said(Notices n) {
        return n.shown().stream().map(Notices.Line::text).toList();
    }

    @Test
    void aRecallCostsWhatTheGatehouseSays() {
        assertEquals("half", Hints.recallCost(0.5f));
        assertEquals("a quarter of", Hints.recallCost(0.25f));
    }

    @Test
    void oreNearbyIsExplainedForAsLongAsItIsNear() {
        Profile skilled = new Profile(Map.of(), Map.of(), Set.of(), Map.of(), 0, 0, 0, 1, Set.of("hint.move", "hint.drill"), 1);
        Hints h = new Hints(new Staged(real).with("phase", RunPhase.OBJECTIVE).with("profile", skilled).run(), _ -> { });
        ticks(h, 20);
        assertNull(h.current());
        for (int x = 0; x < 20; x++) {
            for (int y = 0; y < 20; y++) {
                real.world().put(arena.baseX() + 40 + x, arena.groundY() + 5 + y, Mat.BLASTSPAR);
            }
        }
        ticks(h, 20);
        assertEquals("Heat sets it off. Wet it, or tap the drill", h.current());
        real.player().teleport(arena.baseX() - 200, arena.groundY());
        ticks(h, 400);
        assertNull(h.current());
    }

    @Test
    void volumesMoveInTenths() {
        assertEquals(0.6f, SettingsScreen.step(0.7f, -1, 0), 1e-6);
        assertEquals(0, SettingsScreen.step(0, -1, 0));
        assertEquals(1, SettingsScreen.step(1, 1, 0));
        assertEquals(0.6f, SettingsScreen.step(0.6f, -1, 0.6f), 1e-6);
        assertEquals(0.8f, SettingsScreen.step(0.84f, 0, 0), 1e-6);
    }
}
