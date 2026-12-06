package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

import java.util.ArrayList;
import java.util.List;

/**
 * Recoverable error (grammar rule 'recoverableError', written 'recoverable error <name> code <n> { ... }'): the error
 * LED blinks the code as in any error state, but the state owns transitions, like a normal state. They lead either
 * back to a normal state when the incident is over (recovery), or to another error (the incident gets worse).
 */
public class RecoverableErrorState extends ErrorState implements TransitionOwner {

	private List<Transition> transitions = new ArrayList<Transition>();

	public RecoverableErrorState() { }

	public RecoverableErrorState(String name, int errorCode) {
		super(name, errorCode);
	}

	@Override
	public List<Transition> getTransitions() {
		return this.transitions;
	}

	public void setTransitions(List<Transition> transitions) {
		this.transitions = transitions;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
