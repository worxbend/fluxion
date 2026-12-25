package io.worxbend.lodeember.client.input;

/** Everything a key or mouse button can do, with its default codes: keys as in libGDX, mouse buttons as {@link Bindings#mouse}. */
public enum Action {
    LEFT("Walk left"),
    RIGHT("Walk right"),
    JUMP("Jump, jetpack"),
    DOWN("Drop through"),
    FIRE("Fire"),
    DRILL("Drill"),
    UTILITY("Use tool"),
    SWAP_UTILITY("Swap tool"),
    RELOAD("Reload"),
    INTERACT("Interact"),
    RECALL("Emergency recall"),
    WEAPON_1("Weapon 1"),
    WEAPON_2("Weapon 2"),
    NEXT_WEAPON("Next weapon"),
    BUILD("Build mode"),
    ROTATE("Rotate structure"),
    MAP("Map"),
    PAUSE("Pause, back"),
    MENU_UP("Menu up"),
    MENU_DOWN("Menu down"),
    MENU_LEFT("Menu left"),
    MENU_RIGHT("Menu right"),
    CONFIRM("Confirm"),
    REROLL("Reroll cards");

    /** Shown in the settings. */
    public final String title;

    /** Works in menus only, so it may share a key with an action of the game. */
    public final boolean menu;

    Action(String title) {
        this.title = title;
        menu = name().startsWith("MENU_") || name().equals("CONFIRM") || name().equals("REROLL");
    }
}
