package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

import java.util.ArrayList;
import java.util.List;

/**
 * A regular state (grammar rule 'normalState'): its outgoing transitions are tested in their order of declaration,
 * the first one that fires leads to the next state.
 */
public class NormalState extends State implements TransitionOwner {

	private List<Transition> transitions = new ArrayList<Transition>();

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
