package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.Enemies;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.EventBus;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Gates;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.Placement;
import io.worxbend.lodeember.core.api.Player;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunSummary;
import io.worxbend.lodeember.core.api.Stats;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.Structures;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.build.StructureSystem;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.CellSim;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.GridCellSim;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.SimWindow;
import io.worxbend.lodeember.core.combat.ProjectileSystem;
import io.worxbend.lodeember.core.enemy.Swarm;
import io.worxbend.lodeember.core.enemy.SwarmDirector;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.BlastQueue;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Debris;
import io.worxbend.lodeember.core.phys.FlyingDebris;
import io.worxbend.lodeember.core.phys.GridTerrain;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.player.Prospector;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * A running expedition: builds every system, owns the tick order and applies commands. Keep rules out of this class;
 * each belongs to one system.
 *
 * <p>Still to do (progression workstream): phases after OBJECTIVE, most commands, props, level-ups, tide and siege.
 */
public final class Expedition implements Run, RunContext {
    private final RunSpec spec;
    private final CellWorld world;
    private final Layout layout;
    private final EventBus events = new EventBus();
    private final Queue<Command> commands = new ArrayDeque<>();
    private final List<HeatZone> heat = new ArrayList<>();
    private final CellSim cells;
    private final Terrain terrain;
    private final Debris debris;
    private final StatSheet stats;
    private final LootSystem loot;
    private final GateSystem gates;
    private final MissionSystem mission;
    private final Player player;
    private final Enemies swarm;
    private final Director director;
    private final Structures structures;
    private final ProjectileSystem projectiles;
    private final BlastQueue blasts;
    private final TargetGroup targets;
    private Profile profile;
    private RunPhase phase = RunPhase.DEPLOY;
    private boolean paused;
    private long tick;
    private PlayerInput input = PlayerInput.NONE;

    private Expedition(RunSetup setup, WorldGen.Result made) {
        spec = setup.spec();
        profile = setup.profile();
        world = made.world();
        layout = made.layout();
        cells = new GridCellSim(world, Rng.mix(spec.seed()));
        debris = new FlyingDebris(world);
        terrain = new GridTerrain(world, debris, rng("terrain"));
        stats = new StatSheet(profile);
        loot = new LootSystem(this);
        gates = new GateSystem(this);
        mission = new MissionSystem(this);
        player = new Prospector(this);
        swarm = new Swarm(this);
        director = new SwarmDirector(this);
        structures = new StructureSystem(this);
        projectiles = new ProjectileSystem(this);
        blasts = new BlastQueue(this);
        targets = new TargetRouter(player, structures, swarm);
        profile.loadout().forEach((slot, item) -> player.equip(Integer.parseInt(slot.substring(5)), item));
        player.teleport(layout.baseX(), layout.groundY());
    }

    /** Generates the world and starts. Slow; call it off the render thread. */
    public static Expedition start(RunSetup setup, DoubleConsumer progress) {
        return new Expedition(setup, setup.gen().generate(setup.spec(), progress));
    }

    @Override
    public void tick(PlayerInput now) {
        applyCommands();
        if (paused || phase.ended()) {
            return;
        }
        input = now;
        player.tick(input);
        director.tick();
        swarm.tick();
        structures.tick();
        projectiles.tick();
        blasts.tick();
        debris.tick(DT);
        Body at = player.body();
        cells.step(SimWindow.around(world, (int) at.centerX(), (int) at.centerY()), heat);
        heat.clear();
        report(cells.events());
        loot.tick();
        gates.tick();
        mission.tick();
        advancePhase();
        tick++;
    }

    private void report(CellEvents list) {
        for (int i = 0; i < list.size(); i++) {
            events.emit(new GameEvent.Reaction(list.type(i), list.x(i), list.y(i), list.mat(i)));
        }
    }

    private void advancePhase() {
        if (player.dead()) {
            enter(RunPhase.FAILED);
        } else if (phase == RunPhase.DEPLOY && !layout.inBase(player.body().centerX(), player.body().footY())) {
            enter(RunPhase.OBJECTIVE);
            director.mode(Director.Mode.CYCLE);
        }
    }

    private void enter(RunPhase next) {
        RunPhase from = phase;
        phase = next;
        events.emit(new GameEvent.PhaseChanged(from, next));
    }

    @Override
    public void command(Command command) {
        commands.add(command);
        if (paused) {
            applyCommands();
        }
    }

    private void applyCommands() {
        while (!commands.isEmpty()) {
            apply(commands.remove());
        }
    }

    private void apply(Command command) {
        switch (command) {
            case Command.Pause p -> paused = p.on();
            case Command.SelectWeapon s -> player.selectWeapon(s.slot());
            case Command.Build b -> notice(structures.build(b.structureId(), b.x(), b.y(), b.rotation()));
            case Command.Dismantle d -> structures.dismantle(d.structureId());
            case Command.Abandon _ -> enter(RunPhase.ABANDONED);
            case Command.PickCard _, Command.RerollCards _, Command.UpgradeBuilding _, Command.Craft _, Command.Equip _,
                    Command.SwapUtility _, Command.FuelGate _, Command.Teleport _, Command.HintDone _ ->
                    notice("msg.not_ready");
        }
    }

    private void notice(String id) {
        if (id != null) {
            events.emit(new GameEvent.Notice(id));
        }
    }

    @Override
    public void drain(Consumer<GameEvent> sink) {
        events.drain(sink);
    }

    @Override
    public long hash() {
        long h = Rng.mix(world.hash() ^ tick << 8 ^ phase.ordinal());
        h = mix(h, player.body());
        h = mix(h, player.health(), player.fuel(), player.air(), player.status(), player.utilityAmount());
        h = mix(h, director.minute(), director.untilSurge(), siegeLeft(), tideY(), level(), xp01());
        for (EnemyView e : swarm.living()) {
            h = mix(mix(h, e.body()), e.id(), e.health01(), e.status());
        }
        for (int i = 0; i < projectiles.count(); i++) {
            h = mix(h, projectiles.x(i), projectiles.y(i), projectiles.vx(i), projectiles.vy(i));
        }
        for (int i = 0; i < debris.count(); i++) {
            h = mix(h, debris.x(i), debris.y(i), debris.cell(i));
        }
        // Records of plain numbers and strings, so their hash codes repeat.
        return Rng.mix(h ^ structures.all().hashCode() * 31L ^ loot.nuggets().hashCode() * 961L
                ^ gates.all().hashCode() * 29791L ^ loot.bag().contents().hashCode());
    }

    private static long mix(long h, Body b) {
        return mix(h, b.x, b.y, b.vx, b.vy);
    }

    private static long mix(long h, float... values) {
        for (float f : values) {
            h = Rng.mix(h ^ Float.floatToIntBits(f));
        }
        return h;
    }

    @Override
    public void close() {
        cells.close();
    }

    @Override
    public Rng rng(String stream) {
        return Rng.of(spec.seed(), stream);
    }

    @Override
    public void blast(Blast blast) {
        blasts.add(blast);
    }

    @Override
    public void heat(HeatZone zone) {
        heat.add(zone);
    }

    @Override
    public PlayerInput input() {
        return input;
    }

    @Override
    public EventBus events() {
        return events;
    }

    @Override
    public Terrain terrain() {
        return terrain;
    }

    @Override
    public TargetGroup targets() {
        return targets;
    }

    @Override
    public Player player() {
        return player;
    }

    @Override
    public Enemies swarm() {
        return swarm;
    }

    @Override
    public Director director() {
        return director;
    }

    @Override
    public Structures builder() {
        return structures;
    }

    @Override
    public Loot loot() {
        return loot;
    }

    @Override
    public Gates gateNetwork() {
        return gates;
    }

    @Override
    public RunSpec spec() {
        return spec;
    }

    @Override
    public long tick() {
        return tick;
    }

    @Override
    public RunPhase phase() {
        return phase;
    }

    @Override
    public boolean paused() {
        return paused;
    }

    @Override
    public CellWorld world() {
        return world;
    }

    @Override
    public Layout layout() {
        return layout;
    }

    @Override
    public List<? extends EnemyView> enemies() {
        return swarm.living();
    }

    @Override
    public Projectiles projectiles() {
        return projectiles;
    }

    @Override
    public Debris debris() {
        return debris;
    }

    @Override
    public List<StructureView> structures() {
        return structures.all();
    }

    @Override
    public Placement plan(String structureId, int x, int y, int rotation) {
        return structures.plan(structureId, x, y, rotation);
    }

    @Override
    public List<Nugget> nuggets() {
        return loot.nuggets();
    }

    @Override
    public List<GateView> gates() {
        return gates.all();
    }

    @Override
    public List<Prop> props() {
        return List.of();
    }

    @Override
    public Prop focus() {
        return null;
    }

    @Override
    public RunSummary summary() {
        return new RunSummary(Map.of(), 0, 0, 0, Cost.FREE, 0);
    }

    @Override
    public MissionView mission() {
        return mission;
    }

    @Override
    public BagView bag() {
        return loot.bag();
    }

    @Override
    public Stats stats() {
        return stats;
    }

    @Override
    public int level() {
        return 1;
    }

    @Override
    public float xp01() {
        return 0;
    }

    @Override
    public List<Card> offer() {
        return List.of();
    }

    @Override
    public int rerollsLeft() {
        return 0;
    }

    @Override
    public Profile profile() {
        return profile;
    }

    @Override
    public int tideY() {
        return Integer.MAX_VALUE;
    }

    @Override
    public float siegeLeft() {
        return 0;
    }
}
