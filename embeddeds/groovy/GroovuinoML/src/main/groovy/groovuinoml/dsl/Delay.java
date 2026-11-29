package main.groovy.groovuinoml.dsl;

import io.github.mosser.arduinoml.kernel.behavioral.TimeUnit;

/**
 * A duration written in a script, such as {@code 800.ms} or {@code 0.5.s} (see GroovuinoMLDSL, which adds the
 * {@code ms} and {@code s} properties to numbers). It is converted in milliseconds, the unit of the kernel.
 */
public class Delay {

	private final int inMillis;
	private final String text;

	public Delay(Number amount, TimeUnit unit) {
		this.text = amount + "." + unit.name();
		double millis = Math.rint(amount.doubleValue() * unit.inMillis);
		if (millis > Integer.MAX_VALUE || millis < Integer.MIN_VALUE) {
			throw new IllegalArgumentException("Delay '" + text + "' is too large");
		}
		this.inMillis = (int) millis;
	}

	public int getInMillis() {
		return inMillis;
	}

	@Override
	public String toString() {
		return text;
	}
}
