package io.github.mosser.arduinoml.kernel.behavioral;

/**
 * Edge events: the two changes of a digital signal (see {@link EdgeCondition}).
 * The DSLs name them after the user's intention, for a button wired with a pull-down resistor
 * (released = LOW, pushed = HIGH): 'pressed' is the rising edge, 'released' the falling one.
 */
public enum EDGE {
	/** LOW -> HIGH, written 'pressed' in the DSLs */
	RISING,
	/** HIGH -> LOW, written 'released' in the DSLs */
	FALLING
}
