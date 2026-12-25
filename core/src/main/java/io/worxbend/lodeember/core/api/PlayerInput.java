package io.worxbend.lodeember.core.api;

/**
 * One tick of held buttons and the aim point in world px. Together with {@link Command}s this is everything that
 * enters the simulation, so a recording of both replays a run.
 */
public record PlayerInput(int buttons, float aimX, float aimY) {
    public static final int LEFT = 1;
    public static final int RIGHT = 1 << 1;
    /** Jump, and jetpack while held in the air. */
    public static final int JUMP = 1 << 2;
    /** Drop through platforms. */
    public static final int DOWN = 1 << 3;
    public static final int FIRE = 1 << 4;
    public static final int DRILL = 1 << 5;
    /** The equipped utility tool: satchel or siphon. */
    public static final int UTILITY = 1 << 6;
    public static final int INTERACT = 1 << 7;
    public static final int RELOAD = 1 << 8;
    /** Hold for the emergency recall. */
    public static final int RECALL = 1 << 9;

    public static final PlayerInput NONE = new PlayerInput(0, 0, 0);

    public boolean is(int button) {
        return (buttons & button) != 0;
    }
}
