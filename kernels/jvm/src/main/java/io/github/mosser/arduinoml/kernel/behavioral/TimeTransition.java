package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

/**
 * Transition triggered a given amount of time after entering its source state (temporal transition extension).
 * The delay is always stored in milliseconds: the DSLs convert the unit written by the user (see {@link TimeUnit}).
 *
 * The transition can carry an optional condition, with a time window: it is then taken only if the condition holds
 * while "delay <= time spent in the state < delay + window". Without condition, it is a plain timer.
 */
public class TimeTransition extends Transition {

    private int delayInMS;
    private Condition condition; // null for a plain timer
    private int windowInMS;      // only meaningful with a condition

    public TimeTransition() { }

    public TimeTransition(State next, int delayInMS) {
        this.next = next;
        this.delayInMS = delayInMS;
    }

    public TimeTransition(State next, int delayInMS, Condition condition, int windowInMS) {
        this(next, delayInMS);
        this.condition = condition;
        this.windowInMS = windowInMS;
    }

    /** @return the delay, in milliseconds, after which the transition is taken */
    public int getDelay() {
        return delayInMS;
    }

    public void setDelay(int newDelay) {
        this.delayInMS = newDelay;
    }

    /** @return the condition to check during the time window, or null for a plain timer */
    public Condition getCondition() {
        return condition;
    }

    public void setCondition(Condition condition) {
        this.condition = condition;
    }

    /** @return the duration, in milliseconds, during which the condition is checked once the delay has elapsed */
    public int getWindow() {
        return windowInMS;
    }

    public void setWindow(int newWindow) {
        this.windowInMS = newWindow;
    }

    @Override
    public void accept(Visitor visitor) {
        visitor.visit(this);
    }
}
