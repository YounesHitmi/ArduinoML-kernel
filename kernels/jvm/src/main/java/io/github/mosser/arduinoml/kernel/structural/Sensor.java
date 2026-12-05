package io.github.mosser.arduinoml.kernel.structural;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

public class Sensor extends Brick {

	/** Debounce delay used when the model does not give one (the historical value of the generated code). */
	public static final int DEFAULT_DEBOUNCE = 200;

	/** Debounce delay of this sensor, in ms; null means DEFAULT_DEBOUNCE. */
	private Integer debounce;

	public Integer getDebounce() {
		return debounce;
	}

	public void setDebounce(Integer debounce) {
		this.debounce = debounce;
	}

	/** The debounce delay actually applied, in ms. */
	public int getEffectiveDebounce() {
		return debounce == null ? DEFAULT_DEBOUNCE : debounce;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
