package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.NamedElement;
import io.github.mosser.arduinoml.kernel.generator.Visitable;

import java.util.ArrayList;
import java.util.List;

/**
 * A state of the machine: a name and the actions applied while the system is in it.
 * Abstract, as in the grammar (rule 'state'): a state is either a NormalState, which owns outgoing transitions,
 * or an ErrorState (exception throwing extension), which signals an error code: a fatal one is a sink, without any
 * transition, a recoverable one owns transitions (see TransitionOwner).
 * Transitions and the application refer to State, so that an error state can be the target of a transition.
 */
public abstract class State implements NamedElement, Visitable {

	private String name;
	private List<Action> actions = new ArrayList<Action>();

	@Override
	public String getName() {
		return name;
	}

	@Override
	public void setName(String name) {
		this.name = name;
	}

	public List<Action> getActions() {
		return actions;
	}

	public void setActions(List<Action> actions) {
		this.actions = actions;
	}
}
