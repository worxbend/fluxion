package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.SideJob;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.phys.Body;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/** Where the run stands, from the first step to one of the three ends: game-design.md sections 15 and 16. */
final class PhaseSystem {
    private static final float CHARGE = 75;
    private static final float FIRST_CHARGE = 60;
    /** For a player who was at home already and had no climb. */
    private static final float LONG_CHARGE = 100;
    private static final float LEAVE_HOLD = 2;
    /** Seconds of a shift after the siege. {@link ContractTypes#shiftPay} says what it adds to the pay. */
    static final float SHIFT = 30;
    /** Every second shift brings a card, a rare one from the sixth on. */
    private static final int RARE_FROM = 6;
    /** Left of the Ascender: to the right of it stands the rampart. */
    static final int BELL = -34;
    /** The first expedition leaves the player alone until some ore is in the bag, but not for ever. */
    private static final float GRACE = 120;
    private static final int FIRST_POCKET = 15;

    private final Expedition run;
    private final Tide tide;
    private RunPhase phase = RunPhase.BRIEF;
    private float charge;
    /** Seconds the present siege needs in all. */
    private float length;
    private int act;
    /** Shifts finished after the siege, and whether one is running. */
    private int shifts;
    private boolean overtime;
    /** Where the first act of the siege comes from. */
    private final int side;
    /** Seconds the first expedition stays quiet at most. */
    private float grace;
    private float leaving;
    /** The mission crate: weightless, not to be spent, lost only by death during the surge or the siege. */
    private String crateOre;
    private int crateUnits;
    private Cost reward = Cost.FREE;
    private int seals;
    /** Layers the player has been in, one bit for each. */
    private int visited;

    PhaseSystem(Expedition run) {
        this.run = run;
        tide = new Tide(run);
        side = run.rng("siege").below(2) * 2 - 1;
    }

    RunPhase phase() {
        return phase;
    }

    Tide tide() {
        return tide;
    }

    float siegeLeft() {
        return phase == RunPhase.SIEGE ? charge : 0;
    }

    /** The running shift from 1, else 0. */
    int shift() {
        return overtime ? shifts + 1 : 0;
    }

    Cost reward() {
        return reward;
    }

    int seals() {
        return seals;
    }

    Map<String, Integer> crate() {
        return crateUnits > 0 ? Map.of(crateOre, crateUnits) : Map.of();
    }

    void seal(String ore, int units) {
        crateOre = ore;
        crateUnits = units;
    }

    /** Before anything else moves in a tick. */
    void begin() {
        if (phase == RunPhase.BRIEF) {
            enter(RunPhase.DEPLOY);
        }
    }

    void tick() {
        if (run.player().dead()) {
            end(RunPhase.FAILED);
            return;
        }
        look();
        if (phase == RunPhase.DEPLOY && !run.atBase()) {
            enter(RunPhase.OBJECTIVE);
            grace = run.spec().firstRun() ? GRACE : 0;
            threaten();
        } else if (phase == RunPhase.OBJECTIVE && grace > 0) {
            grace = learnt() ? 0 : grace - RunContext.DT;
            threaten();
        }
        if ((phase == RunPhase.DEPLOY || phase == RunPhase.OBJECTIVE) && run.contract().complete()) {
            wakeTheDeep();
        }
        if (phase == RunPhase.SIEGE && charge > 0 && run.atBase()) {
            charge = Math.max(0, charge - RunContext.DT);
            if (charge == 0) {
                rest();
            } else if (!overtime) {
                play();
            }
        }
        leaveEarly();
    }

    /** Says what is different about a layer on the first step into it. */
    private void look() {
        Body b = run.player().body();
        int tier = run.layout().tierAt((int) b.centerX(), (int) b.footY());
        if ((visited & 1 << tier) == 0) {
            visited |= 1 << tier;
            run.notice(run.layout().variant(tier).notice);
        }
    }

    /** A newcomer has filled a pocket: time for company. */
    private boolean learnt() {
        return run.bag().used() >= FIRST_POCKET || run.bank().broughtHome() > 0;
    }

    private void threaten() {
        if (grace <= 0) {
            run.director().mode(Director.Mode.CYCLE);
        }
    }

    private void wakeTheDeep() {
        run.gateSystem().powerDown();
        tide.start();
        run.events().cue("sfx.wake", run.player().body().centerX(), run.player().body().centerY());
        if (run.atBase()) {
            besiege(run.spec().firstRun() ? FIRST_CHARGE : LONG_CHARGE);
        } else {
            enter(RunPhase.SURGE);
            run.director().mode(Director.Mode.FLIGHT);
        }
    }

    private void besiege(float seconds) {
        charge = seconds;
        length = seconds;
        enter(RunPhase.SIEGE);
        run.director().mode(Director.Mode.SIEGE);
        play();
    }

    /** The act of the siege follows what is left of the charge, so leaving the base holds it up too. */
    private void play() {
        int now = charge > length * 2 / 3 ? 1 : charge > length / 3 ? 2 : 3;
        if (now != act) {
            act = now;
            run.director().act(now, side);
        }
    }

    /** The charge is up, or a shift: nobody new comes until the bell is rung. */
    private void rest() {
        run.director().mode(Director.Mode.OFF);
        act = 0;
        if (!overtime) {
            // The work is done: whoever stays for more risks the pay for it, not this.
            if (crateUnits > 0) {
                bringCrate();
                run.notice("msg.joy.crate");
                run.events().cue("sfx.bank_done", run.layout().baseX() + Base.ASCENDER, run.layout().groundY());
            }
            return;
        }
        overtime = false;
        shifts++;
        Body b = run.player().body();
        run.events().cue("sfx.shift_done", b.centerX(), b.centerY());
        run.events().emit(new GameEvent.Cue("vfx.shift_done", b.centerX(), b.centerY(), shifts));
        run.notice(shifts <= ContractTypes.PAID_SHIFTS ? "msg.joy.shift" : "msg.joy.shift_unpaid");
        if (shifts % 2 == 0) {
            run.levels().freeChoice(shifts >= RARE_FROM ? UpgradeDef.Rarity.RARE : UpgradeDef.Rarity.COMMON);
        }
    }

    /** E at the bell: one more shift, harder than the last. */
    private void ring() {
        if (phase != RunPhase.SIEGE || charge > 0) {
            return;
        }
        overtime = true;
        charge = SHIFT;
        length = SHIFT;
        act = 1 + shifts % 3;
        run.director().mode(Director.Mode.SIEGE);
        run.director().overtime(shifts + 1);
        // Left and right in turn, whenever they come from one side.
        run.director().act(act, shifts / 3 % 2 == 0 ? -side : side);
        run.events().cue("sfx.bell_toll", run.layout().baseX() + Base.ASCENDER + BELL, run.layout().groundY() - 12);
    }

    private void enter(RunPhase next) {
        RunPhase from = phase;
        phase = next;
        run.events().emit(new GameEvent.PhaseChanged(from, next));
    }

    /** E at the Ascender. */
    private void useAscender() {
        if (phase == RunPhase.SURGE) {
            besiege(run.spec().firstRun() ? FIRST_CHARGE : CHARGE);
        } else if (phase == RunPhase.SIEGE && charge == 0) {
            bringCrate();
            run.base().deposit();
            Cost pay = ContractTypes.reward(run.spec());
            float bonus = run.contract().bonus();
            reward = bonus > 0 ? pay.plus(pay.times(bonus)) : pay;
            if (shifts > 0) {
                reward = reward.plus(ContractTypes.shiftPay(run.spec(), shifts));
            }
            SideJob side = SideJob.of(run.spec());
            if (side != null && run.contractView().sideDone() >= side.units()) {
                reward = reward.plus(side.pay());
            }
            seals = ContractTypes.seals(run.spec());
            run.bank().change(run.profile().withExtraction());
            run.bank().reward(reward, seals);
            run.events().cue("sfx.extracted", run.player().body().centerX(), run.player().body().centerY());
            end(RunPhase.EXTRACTED);
        }
    }

    /** Before the objective is done the Ascender takes a player home who holds E long enough to mean it. */
    private void leaveEarly() {
        boolean early = phase == RunPhase.DEPLOY || phase == RunPhase.OBJECTIVE;
        Prop focus = early && run.input().is(PlayerInput.INTERACT) ? run.focus() : null;
        if (focus == null || !focus.type().equals("prop.ascender")) {
            leaving = 0;
            return;
        }
        leaving += RunContext.DT;
        if (leaving >= LEAVE_HOLD) {
            abandon();
        }
    }

    /** Leaving or quitting. At the base the bag is safe, and so is what the crate holds. */
    void abandon() {
        if (phase.ended()) {
            return;
        }
        if (run.atBase() && !run.player().dead()) {
            bringCrate();
            run.base().deposit();
        }
        end(RunPhase.ABANDONED);
    }

    private void bringCrate() {
        if (crateUnits > 0) {
            run.bank().bringHome(Map.of(crateOre, crateUnits));
            crateUnits = 0;
        }
    }

    private void end(RunPhase how) {
        run.director().mode(Director.Mode.OFF);
        enter(how);
        // Seen by nobody as a hitch, and the next screen reads the file.
        run.bank().commit(run.profile());
        run.bank().flush();
        run.reportFailedSave();
    }

    Channel channel() {
        return leaving > 0 && !phase.ended() ? new Channel("leave", leaving / LEAVE_HOLD) : null;
    }

    void spots(List<Spot> out) {
        int x = run.layout().baseX() + Base.ASCENDER;
        int y = run.layout().groundY();
        String prompt = switch (phase) {
            case BRIEF, DEPLOY, OBJECTIVE -> "Hold to leave early";
            case SURGE -> "Start the Ascender";
            case SIEGE -> charge == 0 ? "Board the Ascender" : null;
            default -> null;
        };
        String state = phase != RunPhase.SIEGE ? "idle" : charge > 0 && !overtime ? "work" : "open";
        float value = phase != RunPhase.SIEGE ? 0 : overtime || length <= 0 ? 1 : 1 - charge / length;
        out.add(new Spot(new Prop(50, "prop.ascender", null, x, y, 40, 40, state, value, prompt), 20, this::useAscender));
        if (crateUnits > 0 && phase == RunPhase.SIEGE) {
            // Loaded once the lift is ready, which leaves room for the bell.
            out.add(Spot.scenery(new Prop(51, "prop.mission_crate", crateOre, charge == 0 || overtime ? x + 11 : x - 30, y, 16, 12, "idle", 1, null)));
        }
        if (phase == RunPhase.SIEGE && !run.spec().firstRun() && (charge == 0 || overtime)) {
            out.add(new Spot(new Prop(52, "prop.bell", null, x + BELL, y, 14, 18, overtime ? "work" : "idle", 0,
                    overtime ? null : offer()), 10, this::ring));
        }
    }

    /** What the bell promises. By the difference, so that the promises add up to what is paid. */
    private String offer() {
        if (shifts >= ContractTypes.PAID_SHIFTS) {
            return "One more shift: adds no pay; death loses all pay";
        }
        Map<String, Integer> now = ContractTypes.shiftPay(run.spec(), shifts).units();
        StringJoiner more = new StringJoiner(", ", "One more shift: +", "; death loses all pay");
        ContractTypes.shiftPay(run.spec(), shifts + 1).units().forEach((id, n) ->
                more.add(n - now.getOrDefault(id, 0) + " " + Resources.ALL.get(id).name().toLowerCase(Locale.ROOT)));
        return more.toString();
    }

    int hiddenState() {
        int h = ((tide.hiddenState() * 31 + Float.floatToIntBits(grace)) * 31 + Float.floatToIntBits(leaving)) * 31 + crateUnits;
        return ((((h * 31 + Float.floatToIntBits(charge)) * 31 + Float.floatToIntBits(length)) * 31 + act) * 31 + visited) * 31
                + shifts * 2 + (overtime ? 1 : 0);
    }
}
