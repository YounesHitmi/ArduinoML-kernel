package io.github.mosser.arduinoml.kernel.behavioral;

import java.util.List;

/**
 * A state that owns outgoing transitions: a NormalState, or a RecoverableErrorState (exception throwing extension).
 * Both kinds are in different branches of the State hierarchy (a recoverable error is an error, for its code), hence
 * this interface, used wherever transitions are built, followed or checked.
 * A FatalErrorState does not implement it: it has no transition at all, by construction.
 */
public interface TransitionOwner {

	/** @return the outgoing transitions, tested in their order of declaration (the first one that fires wins) */
	List<Transition> getTransitions();
}
