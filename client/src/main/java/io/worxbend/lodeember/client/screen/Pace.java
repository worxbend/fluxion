package io.worxbend.lodeember.client.screen;

/** Slows a run down by leaving out ticks, evenly spread. The run itself never knows. */
final class Pace {
    private float owed;

    /** Once per tick of the clock. @param speed 1 for all of them @return true if the run ticks now */
    boolean due(float speed) {
        owed += speed;
        if (owed < 0.999f) {
            return false;
        }
        owed -= 1;
        return true;
    }
}
