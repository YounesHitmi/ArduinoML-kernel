package main.groovy.groovuinoml.dsl;

import io.github.mosser.arduinoml.kernel.behavioral.BinaryCondition;
import io.github.mosser.arduinoml.kernel.behavioral.Condition;
import io.github.mosser.arduinoml.kernel.behavioral.LOGICAL;
import io.github.mosser.arduinoml.kernel.behavioral.SignalTransition;
import io.github.mosser.arduinoml.kernel.behavioral.TimeTransition;

import java.util.function.Consumer;

/**
 * Builds the condition tree of a transition (signal, or temporal with a time window) from a flat chain of terms
 * ("t1 and t2 or t3 ..."), giving 'and' precedence over 'or' (both left-associative).
 *
 * The transition is updated after each term, as the end of a Groovy command chain cannot be detected.
 */
public class ConditionChain {

	private final Consumer<Condition> target;
	private final TimeTransition timer; // null for a signal transition
	private Condition disjunction; // terms already combined with 'or' (null if none yet)
	private Condition conjunction; // current 'and' group

	public ConditionChain(SignalTransition transition) {
		this.target = transition::setCondition;
		this.timer = null;
	}

	public ConditionChain(TimeTransition transition) {
		this.target = transition::setCondition;
		this.timer = transition;
	}

	/** The temporal transition whose condition is being read, or null for a signal transition. */
	public TimeTransition getTimer() {
		return timer;
	}

	public void first(Condition term) {
		conjunction = term;
		update();
	}

	public void and(Condition term) {
		conjunction = new BinaryCondition(conjunction, LOGICAL.AND, term);
		update();
	}

	public void or(Condition term) {
		disjunction = (disjunction == null) ? conjunction : new BinaryCondition(disjunction, LOGICAL.OR, conjunction);
		conjunction = term;
		update();
	}

	private void update() {
		target.accept(disjunction == null ? conjunction : new BinaryCondition(disjunction, LOGICAL.OR, conjunction));
	}
}
