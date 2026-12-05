package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitable;
import io.github.mosser.arduinoml.kernel.structural.Sensor;

import java.util.List;

/**
 * Boolean condition guarding a SignalTransition (Composite pattern).
 * Leaves (SensorCondition) read sensors, nodes combine (BinaryCondition) or negate
 * (NotCondition) sub-conditions.
 */
public abstract class Condition implements Visitable {

	/**
	 * @return the sensors read by this condition, in order of appearance and without duplicates
	 *         (used to debounce every sensor involved in a transition).
	 */
	public abstract List<Sensor> getSensors();
}
