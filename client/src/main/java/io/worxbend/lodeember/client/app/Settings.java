package io.worxbend.lodeember.client.app;

/**
 * Player preferences, art-audio.md 9.3. Kept apart from the profile. Fields change at once; readers must not cache.
 * {@link SettingsFile} saves every public field by its name, so a new one needs nothing but a line here.
 */
public final class Settings {
    public enum Press { HOLD, TOGGLE }

    public float shake = 1;
    public boolean reduceFlashes;
    public boolean reduceMotion;
    public boolean largeText;
    public float panelOpacity = 0.84f;
    public boolean outlineEnemies;
    public boolean outlineOre;
    public boolean brighterCaves;
    public boolean damageNumbers = true;
    public boolean captions;
    public boolean hints = true;
    public boolean lowLight;
    public boolean fullscreen;
    public boolean vsync = true;
    public boolean mono;
    public float volume = 0.8f;
    public float effectsVolume = 1;
    public float musicVolume = 0.7f;
    public float ambienceVolume = 0.8f;
    public Press drill = Press.HOLD;
    public Press jetpack = Press.HOLD;
    public Press fire = Press.HOLD;
    /** 0 small, 1 normal, 2 large. */
    public int reticleSize = 1;
    /** Index into the colours the HUD offers. */
    public int reticleColor;
    /** The question about flashing lights was answered. */
    public boolean asked;
}
