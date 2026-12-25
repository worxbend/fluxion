package io.worxbend.lodeember.core.api;

/** Every shot in flight, friendly or hostile. */
public interface Projectiles {
    /**
     * @param sprite id in the sprite bank, for example {@code shot.rivet}
     * @param gravity share of normal gravity
     * @param digEnergy E spent on the cells it hits
     * @param blastRadius explodes on impact when above 0, with {@code blastPower} E per cell at the centre
     * @param statusSeconds how long {@code status} lasts, 0 for the usual time
     * @param sticks stays where it hits rock until its life runs out or {@link #detonate} is called, instead of being
     *     spent: rivets, satchel charges. A stuck shot has no speed; it hurts nobody by touch
     * @param spillMat material left where it lands, {@code spillCells} of it
     */
    record Spec(String sprite, float gravity, float radius, int lifeTicks, float damage, Damage.Kind kind, int status,
            float statusSeconds, boolean sticks, float digEnergy, int blastRadius, float blastPower, int spillMat, int spillCells) {}

    /** @param source target id of the shooter */
    void fire(Spec spec, Team team, int source, float x, float y, float vx, float vy);

    /** Blows up every stuck shot of this shooter that has a blast radius. Returns how many there were. */
    int detonate(int source);

    int count();

    Spec spec(int i);

    Team team(int i);

    float x(int i);

    float y(int i);

    float vx(int i);

    float vy(int i);
}
