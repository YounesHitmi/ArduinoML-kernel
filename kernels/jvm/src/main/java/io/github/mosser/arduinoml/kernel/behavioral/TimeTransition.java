package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

/**
 * Transition triggered a given amount of time after entering its source state (temporal transition extension).
 * The delay is always stored in milliseconds: the DSLs convert the unit written by the user (see {@link TimeUnit}).
 */
public class TimeTransition extends Transition {

    private int delayInMS;

    public TimeTransition() { }

    public TimeTransition(State next, int delayInMS) {
        this.next = next;
        this.delayInMS = delayInMS;
    }

    /** @return the delay, in milliseconds, after which the transition is taken */
    public int getDelay() {
        return delayInMS;
    }

    public void setDelay(int newDelay) {
        this.delayInMS = newDelay;
    }

    @Override
    public void accept(Visitor visitor) {
        visitor.visit(this);
    }
}
