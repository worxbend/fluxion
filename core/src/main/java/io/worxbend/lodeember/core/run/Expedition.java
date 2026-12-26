package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.Enemies;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.EventBus;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Gates;
import io.worxbend.lodeember.core.api.Marker;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * A running expedition: builds every system, owns the tick order and applies commands. Keep rules out of this class;
 * each belongs to one system. The systems of this package get the Expedition itself and reach each other through it.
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
    private final Bank bank;
    private final LootSystem loot;
    private final LevelSystem levels;
    private final GateSystem gates;
    private final KillChain chain;
    private final VeinTally veins;
    private final Pois pois;
    private final Base base;
    private final MissionSystem mission;
    private final PhaseSystem phases;
    private final CommissionTracker commissions;
    private final FeatTracker feats;
    private final Tasks tasks;
    private final Bounties bounties;
    private final PropSystem props;
    private final Player player;
    private final Enemies swarm;
    private final SwarmDirector director;
    private final Structures structures;
    private final ProjectileSystem projectiles;
    private final BlastQueue blasts;
    private final TargetGroup targets;
    /** The pause menu or a panel is open. A choice of cards pauses too, see {@link #paused}. */
    private boolean halted;
    private boolean closed;
    private long tick;
    private int kills;
    /** Assist: factor on all damage to the player. */
    private final float damageTaken;
    /** Health and shield lost, by cause. Told to the summary, never asked by the simulation. */
    private final Map<String, Float> hurtBy = new TreeMap<>();
    private String lastHurtBy;
    private String killedBy;
    private PlayerInput input = PlayerInput.NONE;

    private Expedition(RunSetup setup, WorldGen.Result made) {
        spec = setup.spec();
        damageTaken = setup.damageTaken();
        // Counted from here, so a crash after the first save is an expedition left early.
        Profile profile = setup.profile().withRunStarted();
        world = made.world();
        layout = made.layout();
        cells = new GridCellSim(world, Rng.mix(spec.seed()));
        debris = new FlyingDebris(world);
        terrain = new GridTerrain(world, debris, rng("terrain"));
        stats = new StatSheet(profile);
        bank = new Bank(profile, setup.saves(), stats);
        loot = new LootSystem(this);
        levels = new LevelSystem(this);
        gates = new GateSystem(this);
        chain = new KillChain(this);
        veins = new VeinTally(this);
        pois = new Pois(this);
        base = new Base(this);
        mission = new MissionSystem(this);
        phases = new PhaseSystem(this);
        commissions = new CommissionTracker(this);
        feats = new FeatTracker(this);
        tasks = new Tasks(this);
        bounties = new Bounties(this);
        props = new PropSystem(this);
        player = new Prospector(this);
        swarm = new Swarm(this);
        director = new SwarmDirector(this);
        structures = new StructureSystem(this);
        projectiles = new ProjectileSystem(this);
        blasts = new BlastQueue(this);
        targets = new TargetRouter(player, structures, swarm);
        events.on(GameEvent.EnemyKilled.class, _ -> kills++);
        events.on(GameEvent.PlayerHurt.class, this::count);
        events.on(GameEvent.PlayerDied.class, _ -> killedBy = lastHurtBy);
        base.welcome();
        base.outfit();
        player.teleport(layout.baseX(), layout.groundY());
    }

    /** Generates the world and starts. Slow; call it off the render thread. */
    public static Expedition start(RunSetup setup, DoubleConsumer progress) {
        return new Expedition(setup, setup.gen().generate(setup.spec(), progress));
    }

    @Override
    public void tick(PlayerInput now) {
        applyCommands();
        if (paused() || phase().ended()) {
            return;
        }
        phases.begin();
        input = now;
        player.tick(input);
        director.tick();
        swarm.tick();
        structures.tick();
        projectiles.tick();
        blasts.tick();
        debris.tick(DT);
        phases.tide().tick();
        Body at = player.body();
        cells.step(SimWindow.around(world, (int) at.centerX(), (int) at.centerY()), heat);
        heat.clear();
        report(cells.events());
        loot.tick();
        levels.tick();
        base.tick();
        pois.tick();
        gates.tick();
        chain.tick();
        veins.tick();
        mission.tick();
        props.tick();
        commissions.tick();
        feats.tick();
        tasks.tick();
        bounties.tick();
        phases.tick();
        reportFailedSave();
        tick++;
    }

    private void count(GameEvent.PlayerHurt h) {
        lastHurtBy = h.by();
        if (h.by() != null) {
            hurtBy.merge(h.by(), h.amount(), Float::sum);
        }
    }

    void reportFailedSave() {
        if (bank.takeFailure()) {
            notice("msg.save_failed");
        }
    }

    private void report(CellEvents list) {
        for (int i = 0; i < list.size(); i++) {
            events.emit(new GameEvent.Reaction(list.type(i), list.x(i), list.y(i), list.mat(i)));
        }
    }

    @Override
    public void command(Command command) {
        commands.add(command);
        if (paused()) {
            applyCommands();
        }
    }

    private void applyCommands() {
        while (!commands.isEmpty()) {
            Command next = commands.remove();
            if (!phase().ended()) {
                apply(next);
            }
        }
    }

    private void apply(Command command) {
        switch (command) {
            case Command.Pause p -> halted = p.on();
            case Command.PickCard c -> levels.pick(c.index());
            case Command.RerollCards _ -> levels.reroll();
            case Command.SkipCards _ -> levels.skip();
            case Command.UpgradeBuilding u -> base.upgrade(u.buildingId());
            case Command.Craft c -> base.craft(c.itemId());
            case Command.Equip e -> base.equip(e.slot(), e.itemId());
            case Command.SelectWeapon s -> player.selectWeapon(s.slot());
            case Command.SwapUtility _ -> base.swapUtility();
            case Command.Build b -> notice(structures.build(b.structureId(), b.x(), b.y(), b.rotation()));
            case Command.Dismantle d -> structures.dismantle(d.structureId());
            case Command.FuelGate f -> gates.feed(f.gateId(), f.resourceId());
            case Command.OpenCache o -> pois.open(o.poiId(), o.choice());
            case Command.Teleport t -> gates.travelTo(t.gateId());
            case Command.HintDone h -> {
                Set<String> done = new TreeSet<>(profile().hintsDone());
                done.add(h.hintId());
                bank.change(profile().withHints(done));
            }
            case Command.Abandon _ -> phases.abandon();
        }
    }

    /** One line for the player; null says nothing. */
    void notice(String id) {
        if (id != null) {
            events.emit(new GameEvent.Notice(id));
        }
    }

    Bank bank() {
        return bank;
    }

    Base base() {
        return base;
    }

    CommissionTracker commissionTracker() {
        return commissions;
    }

    @Override
    public List<CommissionView> commissions() {
        return commissions.all();
    }

    @Override
    public List<FeatView> feats() {
        return feats.all();
    }

    @Override
    public Map<String, Integer> marks() {
        Map<String, Integer> all = feats.marks();
        all.put("tasks", tasks.finished());
        return all;
    }

    @Override
    public List<CommissionView> tasks() {
        return tasks.all();
    }

    Pois pois() {
        return pois;
    }

    LevelSystem levels() {
        return levels;
    }

    PhaseSystem phases() {
        return phases;
    }

    GateSystem gateSystem() {
        return gates;
    }

    MissionSystem contractView() {
        return mission;
    }

    VeinTally veins() {
        return veins;
    }

    Contract contract() {
        return mission.contract();
    }

    StatSheet sheet() {
        return stats;
    }

    /** True while the player is in the 420 px of the base. */
    boolean atBase() {
        return layout.inBase(player.body().centerX(), player.body().footY());
    }

    /** True if a place lies well inside the simulated window. */
    boolean near(int x, int y) {
        Body b = player.body();
        return Math.abs(b.centerX() - x) < 440 && Math.abs(b.centerY() - y) < 310;
    }

    @Override
    public void drain(Consumer<GameEvent> sink) {
        events.drain(sink);
    }

    @Override
    public long hash() {
        long h = Rng.mix(world.hash() ^ tick << 8 ^ phase().ordinal());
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
                ^ gates.all().hashCode() * 29791L ^ loot.bag().contents().hashCode() ^ hiddenState() * 923521L);
    }

    private long hiddenState() {
        long h = loot.hiddenState();
        h = Rng.mix(h * 31 + chain.hiddenState()) * 31 + veins.hiddenState();
        for (int part : new int[] {levels.offer().hashCode(), levels.rerollsLeft(), levels.hiddenState(), gates.hiddenState(), pois.hiddenState(),
                contract().hiddenState(), phases.hiddenState(), director.hiddenState(), mission.done(), profile().hashCode()}) {
            h = Rng.mix(h * 31 + part);
        }
        h = Rng.mix(h * 31 + projectiles.hiddenState());
        h = Rng.mix(h * 31 + commissions.hiddenState());
        h = Rng.mix(h * 961 + (feats.hiddenState() * 31L + tasks.hiddenState()) * 31 + bounties.hiddenState());
        return h;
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

    /** Closing a run that goes on is the same as leaving it. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (tick > 0) {
            phases.abandon();
        }
        bank.close();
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
    public Map<String, Integer> crate() {
        return phases.crate();
    }

    @Override
    public float damageTaken() {
        return damageTaken;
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
    public LootSystem loot() {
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
        return phases.phase();
    }

    @Override
    public boolean paused() {
        return halted || levels.choosing();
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
    public boolean gateGift() {
        return gates.gift();
    }

    @Override
    public List<Prop> props() {
        return props.all();
    }

    @Override
    public Prop focus() {
        return props.focus();
    }

    @Override
    public List<Marker> markers() {
        return mission.markers();
    }

    @Override
    public Channel channel() {
        Channel[] all = {gates.channel(), mission.channel(), phases.channel()};
        for (Channel c : all) {
            if (c != null) {
                return c;
            }
        }
        return null;
    }

    @Override
    public float recallWait() {
        return gates.recallWait();
    }

    @Override
    public RunSummary summary() {
        Map<String, Integer> hurt = new TreeMap<>();
        hurtBy.forEach((by, amount) -> hurt.put(by, Math.max(1, Math.round(amount))));
        return new RunSummary(loot.wonByMethod(), loot.unitsLost(), bank.broughtHome(), kills, phases.reward(), phases.seals(), killedBy,
                Collections.unmodifiableMap(hurt));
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
        return levels.level();
    }

    @Override
    public float xp01() {
        return levels.progress01();
    }

    @Override
    public List<Card> offer() {
        return levels.offer();
    }

    @Override
    public boolean offerFree() {
        return levels.offerFree();
    }

    @Override
    public int rerollsLeft() {
        return levels.rerollsLeft();
    }

    @Override
    public int chain() {
        return chain.count();
    }

    /** The longest chain of this run. */
    int bestChain() {
        return chain.best();
    }

    @Override
    public float chainLeft01() {
        return chain.left01();
    }

    @Override
    public Profile profile() {
        return bank.profile();
    }

    @Override
    public int tideY() {
        return phases.tide().y();
    }

    @Override
    public float siegeLeft() {
        return phases.siegeLeft();
    }

    @Override
    public int shift() {
        return phases.shift();
    }
}
