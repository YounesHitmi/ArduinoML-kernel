package io.github.mosser.arduinoml.kernel;

import io.github.mosser.arduinoml.kernel.behavioral.NormalState;
import io.github.mosser.arduinoml.kernel.behavioral.State;
import io.github.mosser.arduinoml.kernel.generator.Visitable;
import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.Brick;

import java.util.ArrayList;
import java.util.List;

public class App implements NamedElement, Visitable {

	private String name;
	private List<Brick> bricks = new ArrayList<Brick>();
	private List<State> states = new ArrayList<State>();
	/** A NormalState: an error state cannot be initial (as in the grammar, where only a normal state takes '->'). */
	private NormalState initial;
	/** Exception throwing extension: the LED blinking the code of the error states (null if not used). */
	private Actuator errorLed;

	@Override
	public String getName() {
		return name;
	}

	@Override
	public void setName(String name) {
		this.name = name;
	}

	public List<Brick> getBricks() {
		return bricks;
	}

	public void setBricks(List<Brick> bricks) {
		this.bricks = bricks;
	}

	public List<State> getStates() {
		return states;
	}

	public void setStates(List<State> states) {
		this.states = states;
	}

	public NormalState getInitial() {
		return initial;
	}

	public void setInitial(NormalState initial) {
		this.initial = initial;
	}

	/** @return the actuator (one of the bricks) that signals errors by blinking, or null if there is none */
	public Actuator getErrorLed() {
		return errorLed;
	}

	public void setErrorLed(Actuator errorLed) {
		this.errorLed = errorLed;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
