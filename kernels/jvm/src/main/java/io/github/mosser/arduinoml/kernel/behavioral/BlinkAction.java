package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.SIGNAL;

/**
 * Temporal action (grammar rule 'action', alternative 'blinkAction', written 'led blinks every 250 ms'): while the
 * system is in the state, the actuator is switched every periodInMS, without blocking the board (no delay()).
 * The blinking is computed from the time of entry in the state, as the temporal transitions: it starts on the value of
 * the action (HIGH), and does not disturb the timers of the state ('after 3 s' still counts from the entry).
 *
 * It is an Action: it drives one actuator of a state, the value being the level at the entry in the state. Hence every
 * rule and every piece of code written for the actions (e.g. an error state cannot drive the error LED) also applies.
 */
public class BlinkAction extends Action {

	private int periodInMS;

	public BlinkAction() {
		setValue(SIGNAL.HIGH);
	}

	public BlinkAction(Actuator actuator, int periodInMS) {
		this();
		setActuator(actuator);
		this.periodInMS = periodInMS;
	}

	/** Time between two switches: with 250 ms, the actuator is HIGH for 250 ms, then LOW for 250 ms, and so on. */
	public int getPeriod() {
		return periodInMS;
	}

	public void setPeriod(int periodInMS) {
		this.periodInMS = periodInMS;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
