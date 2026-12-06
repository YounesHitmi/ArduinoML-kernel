package io.github.mosser.arduinoml.kernel.validation;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.generator.ToWiring;
import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.*;
import io.github.mosser.arduinoml.kernel.validation.Diagnostic.Severity;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Checks that a model is realizable on an Arduino Uno before generating code.
 * Implemented as a visitor, so that both DSLs (external and embedded) share the same rules.
 *
 * Usage: {@code List<Diagnostic> diagnostics = ModelValidator.validate(app);}
 */
public class ModelValidator extends Visitor<List<Diagnostic>> {

	/** Digital pins of an Arduino Uno: D0-D13, and A0-A5 used as digital pins (14-19). */
	static final int MIN_PIN = 0;
	static final int MAX_PIN = 19;
	/** D0 and D1 are shared with the serial port (USB). */
	static final Set<Integer> SERIAL_PINS = new HashSet<Integer>(Arrays.asList(0, 1));

	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

	/** Names that would clash with C++ keywords, Arduino identifiers or the generated code. */
	static final Set<String> RESERVED = new HashSet<String>(Arrays.asList(
			// C/C++ keywords
			"auto", "bool", "break", "case", "catch", "char", "class", "const", "continue", "default",
			"delete", "do", "double", "else", "enum", "extern", "false", "float", "for", "goto", "if",
			"int", "long", "namespace", "new", "operator", "private", "protected", "public", "register",
			"return", "short", "signed", "sizeof", "static", "struct", "switch", "template", "this",
			"throw", "true", "try", "typedef", "union", "unsigned", "using", "virtual", "void",
			"volatile", "while",
			// Arduino types, constants and functions
			"boolean", "byte", "word", "String", "HIGH", "LOW", "INPUT", "OUTPUT", "INPUT_PULLUP",
			"LED_BUILTIN", "A0", "A1", "A2", "A3", "A4", "A5", "setup", "loop", "millis", "delay",
			"pinMode", "digitalRead", "digitalWrite",
			// identifiers produced by the code generator
			"debounce", "currentState", "STATE", "stateEntryTime", ToWiring.BLINK_FUNCTION, ToWiring.EDGE_DEBOUNCE));

	/** Above this debounce delay (ms), a short press of the button may be missed. */
	static final int MAX_REASONABLE_DEBOUNCE = 1000;

	/** Exception throwing: above this code, the blinks are hard to count by a human. */
	static final int MAX_READABLE_ERROR_CODE = 9;

	private App app;
	private State currentState;
	private final Set<Sensor> usedSensors = new HashSet<Sensor>();
	private final Set<Actuator> usedActuators = new HashSet<Actuator>();

	public ModelValidator() {
		this.result = new ArrayList<Diagnostic>();
	}

	/** Validates the given application and returns every diagnostic found (empty if the model is fine). */
	public static List<Diagnostic> validate(App app) {
		ModelValidator validator = new ModelValidator();
		app.accept(validator);
		return validator.getResult();
	}

	/** True if at least one diagnostic is an error, i.e. no code must be generated. */
	public static boolean hasErrors(List<Diagnostic> diagnostics) {
		for (Diagnostic d : diagnostics) {
			if (d.isError()) {
				return true;
			}
		}
		return false;
	}

	private void error(String message, Object... args) {
		result.add(new Diagnostic(Severity.ERROR, String.format(message, args)));
	}

	private void warning(String message, Object... args) {
		result.add(new Diagnostic(Severity.WARNING, String.format(message, args)));
	}

	/*****************
	 ** Application **
	 *****************/

	@Override
	public void visit(App app) {
		this.app = app;

		// structure: every brick is checked, then names and pins must be unique
		Map<String, Brick> brickNames = new HashMap<String, Brick>();
		Map<Integer, Brick> pins = new HashMap<Integer, Brick>();
		for (Brick brick : app.getBricks()) {
			brick.accept(this);
			if (brick.getName() == null) {
				continue;
			}
			if (brickNames.containsKey(brick.getName())) {
				error("Brick name '%s' is declared twice.", brick.getName());
			}
			brickNames.put(brick.getName(), brick);
			if (pins.containsKey(brick.getPin())) {
				error("Pin %d is used by both '%s' and '%s'.",
						brick.getPin(), pins.get(brick.getPin()).getName(), brick.getName());
			} else {
				pins.put(brick.getPin(), brick);
			}
		}

		// behavior: at least one state, unique valid names, a declared initial state
		if (app.getStates().isEmpty()) {
			error("The application must define at least one state.");
		}
		Set<String> stateNames = new HashSet<String>();
		for (State state : app.getStates()) {
			checkName(state.getName(), "State");
			if (state.getName() != null && !stateNames.add(state.getName())) {
				error("State name '%s' is declared twice.", state.getName());
			}
		}
		if (app.getInitial() == null) {
			error("No initial state is defined.");
		} else if (!app.getStates().contains(app.getInitial())) {
			error("The initial state '%s' is not one of the states of the application.", app.getInitial().getName());
		}

		for (State state : app.getStates()) {
			currentState = state;
			state.accept(this);
		}
		currentState = null;

		checkBehavior();
		checkUnusedBricks();
		checkErrorSignalling();
	}

	private boolean hasErrorStates() {
		for (State state : app.getStates()) {
			if (state instanceof ErrorState) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Exception throwing: error states need a declared error LED to blink on, and their codes should be
	 * distinguishable. (That fatal errors are sinks and that no error can be initial is guaranteed by the types.)
	 */
	private void checkErrorSignalling() {
		Actuator led = app.getErrorLed();
		boolean hasErrors = hasErrorStates();
		if (led != null && !app.getBricks().contains(led)) {
			error("The error LED '%s' is not declared in the application.", led.getName());
		}
		if (hasErrors && led == null) {
			error("The application has error states but no error LED to signal them (declare an actuator that signals errors).");
		}
		if (!hasErrors && led != null) {
			warning("Actuator '%s' signals errors, but the application has no error state.", led.getName());
		}
		Map<Integer, ErrorState> codes = new HashMap<Integer, ErrorState>();
		for (State state : app.getStates()) {
			if (state instanceof ErrorState) {
				ErrorState errorState = (ErrorState) state;
				ErrorState other = codes.put(errorState.getErrorCode(), errorState);
				if (other != null) {
					warning("Error states '%s' and '%s' have the same code %d: they cannot be told apart.",
							other.getName(), errorState.getName(), errorState.getErrorCode());
				}
			}
		}
	}

	/**
	 * Termination and reachability: a state that cannot be reached from the initial state is dead code,
	 * and a state without outgoing transition blocks the system forever.
	 */
	private void checkBehavior() {
		if (app.getInitial() != null && app.getStates().contains(app.getInitial())) {
			Set<State> reachable = new HashSet<State>();
			Deque<State> toVisit = new ArrayDeque<State>();
			toVisit.push(app.getInitial());
			while (!toVisit.isEmpty()) {
				State state = toVisit.pop();
				if (!reachable.add(state) || !(state instanceof TransitionOwner)) {
					continue; // already visited, or a fatal error state (no transition to follow)
				}
				for (Transition transition : ((TransitionOwner) state).getTransitions()) {
					if (transition != null && transition.getNext() != null) {
						toVisit.push(transition.getNext());
					}
				}
			}
			for (State state : app.getStates()) {
				if (!reachable.contains(state)) {
					warning("State '%s' can never be reached from the initial state '%s'.",
							state.getName(), app.getInitial().getName());
				}
			}
		}
		for (State state : app.getStates()) {
			// only normal states are concerned: fatal errors are sinks on purpose, and recoverable errors are checked
			// by checkRecoveries (exception throwing extension)
			if (state instanceof NormalState && ((NormalState) state).getTransitions().isEmpty()) {
				warning("State '%s' has no outgoing transition: the system stays blocked in it.", state.getName());
			}
		}
		checkRecoveries();
	}

	/**
	 * Exception throwing: a recoverable error must be able to lead back to a normal state, directly or through other
	 * recoverable errors. Otherwise it can never be recovered, which contradicts its declaration.
	 */
	private void checkRecoveries() {
		for (State state : app.getStates()) {
			if (state instanceof RecoverableErrorState && !leadsBackToANormalState((RecoverableErrorState) state)) {
				error("Recoverable error state '%s' never leads back to a normal state: it can never be recovered "
						+ "(declare it as a fatal error if this is intended).", state.getName());
			}
		}
	}

	private static boolean leadsBackToANormalState(RecoverableErrorState start) {
		Set<State> visited = new HashSet<State>();
		Deque<State> toVisit = new ArrayDeque<State>();
		toVisit.push(start);
		while (!toVisit.isEmpty()) {
			State state = toVisit.pop();
			if (state instanceof NormalState) {
				return true;
			}
			if (!visited.add(state) || !(state instanceof TransitionOwner)) {
				continue; // already visited, or a fatal error (no way out)
			}
			for (Transition transition : ((TransitionOwner) state).getTransitions()) {
				if (transition != null && transition.getNext() != null) {
					toVisit.push(transition.getNext());
				}
			}
		}
		return false;
	}

	private void checkUnusedBricks() {
		for (Brick brick : app.getBricks()) {
			if (brick instanceof Sensor && !usedSensors.contains(brick)) {
				warning("Sensor '%s' is never used in a transition.", brick.getName());
			}
			// the error LED is used by the error states, even if no action sets it
			boolean signalsErrors = brick == app.getErrorLed() && hasErrorStates();
			if (brick instanceof Actuator && !usedActuators.contains(brick) && !signalsErrors) {
				warning("Actuator '%s' is never used in an action.", brick.getName());
			}
		}
	}

	/** Names end up in the generated code (enum values, variables), so they must be valid C identifiers. */
	private void checkName(String name, String kind) {
		if (name == null || name.isEmpty()) {
			error("%s without a name.", kind);
		} else if (!IDENTIFIER.matcher(name).matches()) {
			error("%s name '%s' is not a valid identifier (letters, digits and '_', not starting with a digit).", kind, name);
		} else if (RESERVED.contains(name)) {
			error("%s name '%s' is reserved by C++ or Arduino, please rename it.", kind, name);
		}
	}

	/****************
	 ** Structural **
	 ****************/

	@Override
	public void visit(Sensor sensor) {
		checkBrick(sensor, "Sensor");
		Integer debounce = sensor.getDebounce();
		if (debounce == null) {
			return; // default delay
		}
		if (debounce < 0) {
			error("Sensor '%s' has a debounce delay of %d ms: it must be positive or zero.", sensor.getName(), debounce);
		} else if (debounce > MAX_REASONABLE_DEBOUNCE) {
			warning("Sensor '%s' has a debounce delay of %d ms: changes of this sensor are ignored for that long after a transition.",
					sensor.getName(), debounce);
		}
	}

	@Override
	public void visit(Actuator actuator) {
		checkBrick(actuator, "Actuator");
	}

	private void checkBrick(Brick brick, String kind) {
		checkName(brick.getName(), kind);
		int pin = brick.getPin();
		if (pin < MIN_PIN || pin > MAX_PIN) {
			error("%s '%s' uses pin %d, which is not a digital pin of an Arduino Uno (0-13, or 14-19 for A0-A5).",
					kind, brick.getName(), pin);
		} else if (SERIAL_PINS.contains(pin)) {
			warning("%s '%s' uses pin %d, which is shared with the serial port (USB upload may fail).",
					kind, brick.getName(), pin);
		}
	}

	/****************
	 ** Behavioral **
	 ****************/

	@Override
	public void visit(NormalState state) {
		checkActions(state);
		checkTransitions(state);
	}

	/** Exception throwing: a fatal error has actions like every state, and a positive code. */
	@Override
	public void visit(FatalErrorState state) {
		checkErrorState(state);
	}

	/** Exception throwing: a recoverable error is an error (actions, code) that also owns transitions. */
	@Override
	public void visit(RecoverableErrorState state) {
		checkErrorState(state);
		checkTransitions(state);
	}

	/** Rules of the transitions, common to every state that owns some (normal state or recoverable error). */
	private <S extends State & TransitionOwner> void checkTransitions(S state) {
		for (Transition transition : state.getTransitions()) {
			if (transition == null) {
				error("State '%s' contains an empty transition.", state.getName());
				continue;
			}
			if (transition.getNext() == null) {
				error("A transition of state '%s' leads to an unknown state.", state.getName());
			} else if (!app.getStates().contains(transition.getNext())) {
				error("A transition of state '%s' leads to state '%s', which is not declared in the application.",
						state.getName(), transition.getNext().getName());
			}
			transition.accept(this);
		}
		checkShadowedTimers(state);
		checkTimeWindows(state);
		checkBlinkingActuatorsAreSetAfter(state);
	}

	/**
	 * Temporal actions: when the system leaves a state, an actuator that blinks in it keeps the level it had at that
	 * moment (HIGH or LOW, depending on the time). Each next state should hence set it (or make it blink too).
	 */
	private <S extends State & TransitionOwner> void checkBlinkingActuatorsAreSetAfter(S state) {
		Set<String> reported = new HashSet<String>();
		for (Action action : state.getActions()) {
			if (!(action instanceof BlinkAction) || action.getActuator() == null) {
				continue;
			}
			Actuator actuator = action.getActuator();
			for (Transition transition : state.getTransitions()) {
				State next = transition == null ? null : transition.getNext();
				if (next == null || next == state || !app.getStates().contains(next) || drives(next, actuator)) {
					continue;
				}
				if (reported.add(actuator.getName() + "->" + next.getName())) {
					warning("In state '%s', actuator '%s' blinks, but state '%s' does not set it: it will keep the level it had when leaving (HIGH or LOW).",
							state.getName(), actuator.getName(), next.getName());
				}
			}
		}
	}

	/** True if one of the actions of the state drives the actuator (sets it or makes it blink). */
	private static boolean drives(State state, Actuator actuator) {
		for (Action action : state.getActions()) {
			if (action != null && action.getActuator() == actuator) {
				return true;
			}
		}
		return false;
	}

	/** Exception throwing: rules common to every kind of error state (actions, positive code, error LED). */
	private void checkErrorState(ErrorState state) {
		checkActions(state);
		if (state.getErrorCode() <= 0) {
			error("Error state '%s' has the code %d: an error code must be positive (it is the number of blinks).",
					state.getName(), state.getErrorCode());
		} else if (state.getErrorCode() > MAX_READABLE_ERROR_CODE) {
			warning("Error state '%s' has the code %d: more than %d blinks are hard to count.",
					state.getName(), state.getErrorCode(), MAX_READABLE_ERROR_CODE);
		}
		for (Action action : state.getActions()) {
			if (action != null && action.getActuator() != null && action.getActuator() == app.getErrorLed()) {
				error("Error state '%s' sets the error LED '%s': it is already blinking the error code.",
						state.getName(), action.getActuator().getName());
			}
		}
	}

	/** Rules of the actions, common to every kind of state (normal or error). */
	private void checkActions(State state) {
		Map<Actuator, SIGNAL> values = new HashMap<Actuator, SIGNAL>();
		Set<Actuator> blinking = new HashSet<Actuator>(); // temporal actions
		Set<Actuator> reported = new HashSet<Actuator>();
		for (Action action : state.getActions()) {
			if (action == null) {
				error("State '%s' contains an empty action.", state.getName());
				continue;
			}
			action.accept(this);
			Actuator actuator = action.getActuator();
			if (actuator == null) {
				continue;
			}
			// temporal actions: an actuator that blinks is driven by no other action of the state
			boolean blinks = action instanceof BlinkAction;
			boolean conflict = blinks ? values.containsKey(actuator) || !blinking.add(actuator) : blinking.contains(actuator);
			if (conflict && reported.add(actuator)) {
				warning("State '%s' makes actuator '%s' blink, but also drives it with another action: only the last one is kept.",
						state.getName(), actuator.getName());
			}
			if (!blinks && action.getValue() != null) {
				SIGNAL previous = values.put(actuator, action.getValue());
				if (previous != null && previous != action.getValue()) {
					warning("State '%s' sets actuator '%s' to both %s and %s: only the last one is kept.",
							state.getName(), actuator.getName(), previous, action.getValue());
				}
			}
		}
	}

	/**
	 * Temporal transitions of a state all count from the entry in the state, and transitions are tested in their
	 * order of declaration. Hence only one plain timer of a state can fire: the shortest one (the first declared
	 * one in case of a tie). The other ones are reported. Conditional timers are not concerned (see checkTimeWindows).
	 */
	private <S extends State & TransitionOwner> void checkShadowedTimers(S state) {
		List<TimeTransition> timers = plainTimers(state);
		TimeTransition winner = shortest(timers);
		for (TimeTransition timer : timers) {
			if (timer != winner) {
				warning("In state '%s', the transition after %d ms can never be taken: the one after %d ms always fires first.",
						state.getName(), timer.getDelay(), winner.getDelay());
			}
		}
	}

	/**
	 * A conditional timer may never be taken (its condition may not hold during the window), so the state needs a
	 * fallback: a plain timer, which must not fire before the end of the window.
	 */
	private <S extends State & TransitionOwner> void checkTimeWindows(S state) {
		TimeTransition fallback = shortest(plainTimers(state));
		for (Transition transition : state.getTransitions()) {
			if (!(transition instanceof TimeTransition) || ((TimeTransition) transition).getCondition() == null) {
				continue;
			}
			TimeTransition timer = (TimeTransition) transition;
			long end = (long) timer.getDelay() + timer.getWindow();
			if (fallback == null) {
				error("State '%s' has a time transition with a condition but no fallback: add a time transition without condition, after at least %d ms.",
						state.getName(), end);
			} else if (timer.getWindow() > 0 && fallback.getDelay() < end) {
				error("In state '%s', the fallback after %d ms cuts the time window short: it must be after at least %d ms.",
						state.getName(), fallback.getDelay(), end);
			}
		}
	}

	/** The timers without condition of a state, with a valid delay, in their order of declaration. */
	private static List<TimeTransition> plainTimers(TransitionOwner state) {
		List<TimeTransition> timers = new ArrayList<TimeTransition>();
		for (Transition transition : state.getTransitions()) {
			if (transition instanceof TimeTransition) {
				TimeTransition timer = (TimeTransition) transition;
				if (timer.getCondition() == null && timer.getDelay() > 0) {
					timers.add(timer);
				}
			}
		}
		return timers;
	}

	/** The timer with the shortest delay (the first one in case of a tie), or null if there is none. */
	private static TimeTransition shortest(List<TimeTransition> timers) {
		TimeTransition winner = null;
		for (TimeTransition timer : timers) {
			if (winner == null || timer.getDelay() < winner.getDelay()) {
				winner = timer;
			}
		}
		return winner;
	}

	@Override
	public void visit(Action action) {
		Actuator actuator = action.getActuator();
		if (actuator == null) {
			error("An action of state '%s' targets an unknown actuator.", currentState.getName());
		} else if (!app.getBricks().contains(actuator)) {
			error("An action of state '%s' targets actuator '%s', which is not declared in the application.",
					currentState.getName(), actuator.getName());
		} else {
			usedActuators.add(actuator);
		}
		if (action.getValue() == null) {
			error("An action of state '%s' has no value (HIGH or LOW).", currentState.getName());
		}
	}

	/** Temporal action: checked as any action (declared actuator), plus a positive period. */
	@Override
	public void visit(BlinkAction action) {
		visit((Action) action);
		if (action.getPeriod() <= 0) {
			error("In state '%s', actuator '%s' blinks every %d ms: the period must be positive.",
					currentState.getName(), action.getActuator() == null ? "?" : action.getActuator().getName(), action.getPeriod());
		}
	}

	@Override
	public void visit(SignalTransition transition) {
		if (transition.getCondition() == null) {
			error("A transition of state '%s' has no condition.", currentState.getName());
			return;
		}
		transition.getCondition().accept(this);
		checkEdgeConjunctions(transition.getCondition(), false);
	}

	/**
	 * Edge events: an edge holds during a single iteration of loop(). Edges required together (by 'and') must
	 * therefore happen in the very same iteration: the two edges of one sensor never do (error), the edges of two
	 * different sensors practically never do (warning). Each group of 'and' is checked once, from its top node;
	 * an 'or' inside it does not require its edges, and is checked on its own.
	 */
	private void checkEdgeConjunctions(Condition condition, boolean insideAnd) {
		if (!(condition instanceof BinaryCondition)) {
			return;
		}
		BinaryCondition binary = (BinaryCondition) condition;
		boolean isAnd = binary.getOperator() == LOGICAL.AND;
		if (isAnd && !insideAnd) {
			List<EdgeCondition> edges = new ArrayList<EdgeCondition>();
			collectRequiredEdges(binary, edges);
			checkSimultaneousEdges(edges);
		}
		checkEdgeConjunctions(binary.getLeft(), isAnd);
		checkEdgeConjunctions(binary.getRight(), isAnd);
	}

	private static void collectRequiredEdges(Condition condition, List<EdgeCondition> into) {
		if (condition instanceof EdgeCondition) {
			into.add((EdgeCondition) condition);
		} else if (condition instanceof BinaryCondition && ((BinaryCondition) condition).getOperator() == LOGICAL.AND) {
			collectRequiredEdges(((BinaryCondition) condition).getLeft(), into);
			collectRequiredEdges(((BinaryCondition) condition).getRight(), into);
		}
	}

	private void checkSimultaneousEdges(List<EdgeCondition> edges) {
		Map<Sensor, Set<EDGE>> edgesBySensor = new LinkedHashMap<Sensor, Set<EDGE>>();
		for (EdgeCondition edge : edges) {
			if (edge.getSensor() != null && edge.getEdge() != null) {
				edgesBySensor.computeIfAbsent(edge.getSensor(), k -> EnumSet.noneOf(EDGE.class)).add(edge.getEdge());
			}
		}
		for (Map.Entry<Sensor, Set<EDGE>> entry : edgesBySensor.entrySet()) {
			if (entry.getValue().size() > 1) {
				error("In state '%s', a condition requires sensor '%s' to be pressed and released at the same time: it can never hold.",
						currentState.getName(), entry.getKey().getName());
			}
		}
		if (edgesBySensor.size() > 1) {
			List<String> names = new ArrayList<String>();
			for (Sensor sensor : edgesBySensor.keySet()) {
				names.add("'" + sensor.getName() + "'");
			}
			warning("In state '%s', a condition requires edges of %s at the same time: they would have to happen in the "
					+ "same iteration of loop(), which almost never happens (test the level of all but one sensor instead).",
					currentState.getName(), String.join(" and ", names));
		}
	}

	@Override
	public void visit(TimeTransition transition) {
		if (transition.getDelay() <= 0) {
			error("A time transition of state '%s' has a delay of %d ms, it must be positive.",
					currentState.getName(), transition.getDelay());
		}
		Condition condition = transition.getCondition();
		if (condition == null) {
			return; // plain timer
		}
		if (transition.getWindow() <= 0) {
			error("A time transition of state '%s' has a condition but no positive time window (within).",
					currentState.getName());
		}
		condition.accept(this);
		checkEdgeConjunctions(condition, false);
	}

	@Override
	public void visit(SensorCondition condition) {
		Sensor sensor = condition.getSensor();
		if (sensor == null) {
			error("A condition of state '%s' reads an unknown sensor.", currentState.getName());
		} else if (!app.getBricks().contains(sensor)) {
			error("A condition of state '%s' reads sensor '%s', which is not declared in the application.",
					currentState.getName(), sensor.getName());
		} else {
			usedSensors.add(sensor);
		}
		if (condition.getValue() == null) {
			error("A condition of state '%s' has no expected value (HIGH or LOW).", currentState.getName());
		}
	}

	@Override
	public void visit(EdgeCondition condition) {
		Sensor sensor = condition.getSensor();
		if (sensor == null) {
			error("A condition of state '%s' reads an unknown sensor.", currentState.getName());
		} else if (!app.getBricks().contains(sensor)) {
			error("A condition of state '%s' reads sensor '%s', which is not declared in the application.",
					currentState.getName(), sensor.getName());
		} else {
			usedSensors.add(sensor);
		}
		if (condition.getEdge() == null) {
			error("An edge condition of state '%s' has no edge (pressed or released).", currentState.getName());
		}
	}

	@Override
	public void visit(BinaryCondition condition) {
		if (condition.getOperator() == null) {
			error("A combined condition of state '%s' has no operator (AND or OR).", currentState.getName());
		}
		if (condition.getLeft() == null || condition.getRight() == null) {
			error("A combined condition of state '%s' is missing one of its operands.", currentState.getName());
			return;
		}
		condition.getLeft().accept(this);
		condition.getRight().accept(this);
	}

	@Override
	public void visit(NotCondition condition) {
		if (condition.getOperand() == null) {
			error("A negated condition of state '%s' has no operand.", currentState.getName());
			return;
		}
		if (containsEdge(condition.getOperand())) {
			error("In state '%s', 'not' is applied to an edge (pressed or released): the result would hold almost all the time. "
					+ "Negate levels only (is HIGH / LOW).", currentState.getName());
		}
		condition.getOperand().accept(this);
	}

	private static boolean containsEdge(Condition condition) {
		if (condition instanceof BinaryCondition) {
			return containsEdge(((BinaryCondition) condition).getLeft())
					|| containsEdge(((BinaryCondition) condition).getRight());
		}
		if (condition instanceof NotCondition) {
			return containsEdge(((NotCondition) condition).getOperand());
		}
		return condition instanceof EdgeCondition;
	}
}
