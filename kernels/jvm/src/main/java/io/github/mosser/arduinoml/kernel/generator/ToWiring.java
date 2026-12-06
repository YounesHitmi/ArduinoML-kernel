package io.github.mosser.arduinoml.kernel.generator;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.structural.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Quick and dirty visitor to support the generation of Wiring code
 */
public class ToWiring extends Visitor<StringBuffer> {
	enum PASS {ONE, TWO}

	/**
	 * Context key: true if the application contains at least one temporal transition, one error state or one
	 * blinking actuator (temporal action).
	 * Only such applications get the extra code (time of entry in the current state),
	 * so that the code of the other applications is unchanged.
	 */
	private static final String TIMED = "timed";

	/**
	 * Exception throwing extension: timing of the error LED. In each period, the LED blinks as many times
	 * as the error code (BLINK_MS on, BLINK_MS off), then stays off for PAUSE_MS.
	 */
	static final int BLINK_MS = 250;
	static final int PAUSE_MS = 1500;
	/** Name of the generated helper that blinks the error code (reserved, see ModelValidator). */
	public static final String BLINK_FUNCTION = "blinkErrorCode";
	/** Context key: the application being generated (error states need its error LED). */
	private static final String APP = "app";
	/**
	 * Context key: true while the transitions of a recoverable error are written. Leaving the error must switch the
	 * error LED off, as the system may leave in the middle of a blink (the LED would then stay on).
	 */
	private static final String LEAVING_ERROR = "leavingError";

	/**
	 * Edge events: context key of the sensors read on an edge, in the order of the bricks (empty if none).
	 * Only these sensors get the extra code (debounced value, edges), so that the code of the other
	 * applications is unchanged.
	 */
	private static final String EDGE_SENSORS = "edgeSensors";
	/**
	 * Edge events: a new reading of a sensor is only accepted once it has been stable for this time (ms).
	 * A mechanical contact bounces for a few ms when it is pushed or released: without this filter, the bounces
	 * of a single push would be seen as several edges (the LED of the state-based alarm would toggle twice).
	 */
	static final int EDGE_DEBOUNCE_MS = 50;
	/** Name of the generated constant holding EDGE_DEBOUNCE_MS (reserved, see ModelValidator). */
	public static final String EDGE_DEBOUNCE = "edgeDebounce";


	public ToWiring() {
		this.result = new StringBuffer();
	}

	private void w(String s) {
		result.append(String.format("%s",s));
	}

	private boolean isTimed() {
		return Boolean.TRUE.equals(context.get(TIMED));
	}

	private static boolean hasTimeTransition(App app) {
		for (State state : app.getStates()) {
			if (!(state instanceof TransitionOwner)) {
				continue; // fatal error states have no transition
			}
			for (Transition transition : ((TransitionOwner) state).getTransitions()) {
				if (transition instanceof TimeTransition) {
					return true;
				}
			}
		}
		return false;
	}

	/** Temporal actions: true if an actuator blinks in at least one state (of any kind). */
	private static boolean hasBlinkAction(App app) {
		for (State state : app.getStates()) {
			for (Action action : state.getActions()) {
				if (action instanceof BlinkAction) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean hasErrorState(App app) {
		for (State state : app.getStates()) {
			if (state instanceof ErrorState) {
				return true;
			}
		}
		return false;
	}

	/** Edge events: the sensors read on an edge somewhere in the application, in the order of the bricks. */
	private static List<Sensor> edgeSensors(App app) {
		Set<Sensor> found = new LinkedHashSet<Sensor>();
		for (State state : app.getStates()) {
			if (!(state instanceof TransitionOwner)) {
				continue; // fatal error states have no transition
			}
			for (Transition transition : ((TransitionOwner) state).getTransitions()) {
				if (transition instanceof SignalTransition) {
					collectSensors(((SignalTransition) transition).getCondition(), EdgeCondition.class, found);
				} else if (transition instanceof TimeTransition) {
					collectSensors(((TimeTransition) transition).getCondition(), EdgeCondition.class, found);
				}
			}
		}
		List<Sensor> ordered = new ArrayList<Sensor>();
		for (Brick brick : app.getBricks()) {
			if (found.contains(brick)) {
				ordered.add((Sensor) brick);
			}
		}
		return ordered;
	}

	/**
	 * Collects the sensors of the leaves of the given kind (SensorCondition: read on a level, EdgeCondition:
	 * read on an edge), in order of appearance and without duplicates, as Condition#getSensors does.
	 */
	private static void collectSensors(Condition condition, Class<? extends Condition> leafKind, Set<Sensor> into) {
		if (condition instanceof BinaryCondition) {
			collectSensors(((BinaryCondition) condition).getLeft(), leafKind, into);
			collectSensors(((BinaryCondition) condition).getRight(), leafKind, into);
		} else if (condition instanceof NotCondition) {
			collectSensors(((NotCondition) condition).getOperand(), leafKind, into);
		} else if (leafKind.isInstance(condition)) {
			into.addAll(condition.getSensors());
		}
	}

	@SuppressWarnings("unchecked")
	private List<Sensor> getEdgeSensors() {
		Object sensors = context.get(EDGE_SENSORS);
		return sensors == null ? new ArrayList<Sensor>() : (List<Sensor>) sensors;
	}

	@Override
	public void visit(App app) {
		// error states and blinking actuators also need the time of entry: their blinking starts when they are entered
		context.put(TIMED, hasTimeTransition(app) || hasErrorState(app) || hasBlinkAction(app));
		context.put(APP, app);
		context.put(EDGE_SENSORS, edgeSensors(app));

		//first pass, create global vars
		context.put("pass", PASS.ONE);
		w("// Wiring code generated from an ArduinoML model\n");
		w(String.format("// Application name: %s\n", app.getName())+"\n");

		// default debounce delay, used by the sensors whose delay is not given in the model
		w(String.format("long debounce = %d;\n", Sensor.DEFAULT_DEBOUNCE));
		if (!getEdgeSensors().isEmpty()) {
			w(String.format("long %s = %d; // edge events: a new reading must be stable this long (ms) to be accepted\n",
					EDGE_DEBOUNCE, EDGE_DEBOUNCE_MS));
		}

		w("\nenum STATE {");
		String sep ="";
		for(State state: app.getStates()){
			w(sep);
			state.accept(this);
			sep=", ";
		}
		w("};\n");
		if (app.getInitial() != null) {
			w("STATE currentState = " + app.getInitial().getName()+";\n");
		}
		if (isTimed()) {
			// temporal transitions measure the time spent in the current state (non-blocking, no delay())
			w("unsigned long stateEntryTime = 0;\n");
		}

		for(Brick brick: app.getBricks()){
			brick.accept(this);
		}
		if (hasErrorState(app)) {
			writeBlinkFunction();
		}

		//second pass, setup and loop
		context.put("pass",PASS.TWO);
		w("\nvoid setup(){\n");
		for(Brick brick: app.getBricks()){
			brick.accept(this);
		}
		if (isTimed()) {
			w("  stateEntryTime = millis(); // entering the initial state\n");
		}
		w("}\n");

		w("\nvoid loop() {\n");
		for (Sensor sensor : getEdgeSensors()) {
			writeEdgeDetection(sensor);
		}
		w("\tswitch(currentState){\n");
		for(State state: app.getStates()){
			state.accept(this);
		}
		w("\t}\n" +
			"}");
	}

	@Override
	public void visit(Actuator actuator) {
		if(context.get("pass") == PASS.ONE) {
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			w(String.format("  pinMode(%d, OUTPUT); // %s [Actuator]\n", actuator.getPin(), actuator.getName()));
			return;
		}
	}


	@Override
	public void visit(Sensor sensor) {
		String name = sensor.getName();
		boolean readOnEdges = getEdgeSensors().contains(sensor);
		if(context.get("pass") == PASS.ONE) {
			w(String.format("\nboolean %sBounceGuard = false;\n", name));
			w(String.format("long %sLastDebounceTime = 0;\n", name));
			if (readOnEdges) {
				w(String.format("int %sState = LOW; // edge events: debounced value of %s\n", name, name));
				w(String.format("int %sLastReading = LOW; // edge events: last raw reading\n", name));
				w(String.format("unsigned long %sLastChange = 0; // edge events: time of the last change of the raw reading\n", name));
			}
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			w(String.format("  pinMode(%d, INPUT);  // %s [Sensor]\n", sensor.getPin(), name));
			if (readOnEdges) {
				// the value at power-up is not an edge: a button held during the reset does not trigger anything
				w(String.format("  %sState = digitalRead(%d);\n", name, sensor.getPin()));
				w(String.format("  %sLastReading = %sState;\n", name, name));
			}
			return;
		}
	}

	/**
	 * Edge events: at the beginning of each iteration of loop(), whatever the current state, the sensor is read
	 * once and debounced. Its edges are local variables that hold during this iteration only, so that an edge
	 * is never seen twice, and is never seen late by a state entered afterwards.
	 */
	private void writeEdgeDetection(Sensor sensor) {
		String s = sensor.getName();
		w(String.format("\t// edge events: debounced reading of %s; %sRising / %sFalling hold during this iteration only\n", s, s, s));
		w(String.format("\tint %sReading = digitalRead(%d);\n", s, sensor.getPin()));
		w(String.format("\tif (%sReading != %sLastReading) {\n", s, s));
		w(String.format("\t\t%sLastReading = %sReading;\n", s, s));
		w(String.format("\t\t%sLastChange = millis();\n", s));
		w("\t}\n");
		w(String.format("\tboolean %sRising = false;\n", s));
		w(String.format("\tboolean %sFalling = false;\n", s));
		w(String.format("\tif (millis() - %sLastChange >= %s && %sReading != %sState) {\n", s, EDGE_DEBOUNCE, s, s));
		w(String.format("\t\t%sState = %sReading;\n", s, s));
		w(String.format("\t\t%sRising = (%sState == HIGH);\n", s, s));
		w(String.format("\t\t%sFalling = (%sState == LOW);\n", s, s));
		w("\t}\n");
	}

	@Override
	public void visit(NormalState state) {
		if(context.get("pass") == PASS.ONE){
			w(state.getName());
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			writeCaseAndActions(state);

			for(Transition transition : state.getTransitions()){
				if (transition != null) {
					transition.accept(this);
				}
			}
			w("\t\tbreak;\n");
			return;
		}

	}

	/** Common to every kind of state (normal or error): the case of the switch, then the actions of the state. */
	private void writeCaseAndActions(State state) {
		w("\t\tcase " + state.getName() + ":\n");
		for (Action action : state.getActions()) {
			action.accept(this);
		}
	}

	/**
	 * Exception throwing extension: non-blocking blinking of the error code, computed from the time spent in the
	 * error state (no delay(), so that loop() keeps running and the actions of the error state keep being applied).
	 */
	private void writeBlinkFunction() {
		int slot = 2 * BLINK_MS;
		w(String.format("\n// Error states: the error LED blinks <code> times (%d ms on, %d ms off), then stays off %d ms, and so on\n",
				BLINK_MS, BLINK_MS, PAUSE_MS));
		w(String.format("void %s(int pin, unsigned long code) {\n", BLINK_FUNCTION));
		w(String.format("  unsigned long t = (millis() - stateEntryTime) %% (code * %d + %d);\n", slot, PAUSE_MS));
		w(String.format("  digitalWrite(pin, (t < code * %d && t %% %d < %d) ? HIGH : LOW);\n", slot, slot, BLINK_MS));
		w("}\n");
	}

	@Override
	public void visit(FatalErrorState state) {
		if(context.get("pass") == PASS.ONE){
			w(state.getName());
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			writeErrorCaseAndSignal(state);
			// sink state (it has no transition): the system stays here and signals the error
			w("\t\tbreak;\n");
		}
	}

	@Override
	public void visit(RecoverableErrorState state) {
		if(context.get("pass") == PASS.ONE){
			w(state.getName());
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			writeErrorCaseAndSignal(state);
			// the error is signalled as long as the system stays here; its transitions are tested as in a normal state
			context.put(LEAVING_ERROR, true);
			for (Transition transition : state.getTransitions()) {
				if (transition != null) {
					transition.accept(this);
				}
			}
			context.remove(LEAVING_ERROR);
			w("\t\tbreak;\n");
		}
	}

	/** Common to every kind of error state: the case of the switch, the actions, then the blinking of the code. */
	private void writeErrorCaseAndSignal(ErrorState state) {
		Actuator led = errorLed(state);
		writeCaseAndActions(state);
		w(String.format("\t\t\t%s(%d, %d); // error %d, signalled by %s\n", BLINK_FUNCTION,
				led.getPin(), state.getErrorCode(), state.getErrorCode(), led.getName()));
	}

	private Actuator errorLed(ErrorState state) {
		App app = (App) context.get(APP);
		if (app == null || app.getErrorLed() == null) {
			throw new IllegalStateException("Error state '" + state.getName() + "' but no error LED in the application");
		}
		return app.getErrorLed();
	}

	/**
	 * Recoverable errors: when one of their transitions fires, the error LED is switched off, as the system may leave
	 * in the middle of a blink. If the next state is another error, its own blinking takes the LED over at once.
	 */
	private void writeErrorLedOffIfLeavingError() {
		if (Boolean.TRUE.equals(context.get(LEAVING_ERROR))) {
			Actuator led = ((App) context.get(APP)).getErrorLed();
			w(String.format("\t\t\t\tdigitalWrite(%d,LOW); // leaving the error: %s is switched off\n", led.getPin(), led.getName()));
		}
	}

	@Override
	public void visit(SignalTransition transition) {
		if(context.get("pass") == PASS.ONE) {
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			Condition condition = transition.getCondition();
			if (condition == null) {
				throw new IllegalStateException("Signal transition to state '"
						+ transition.getNext().getName() + "' has no condition");
			}
			Set<Sensor> sensors = guardedSensors(condition);
			writeGuards(sensors);
			w("\t\t\tif( ");
			condition.accept(this);
			writeGuardChecks(sensors);
			w(") {\n");
			writeFiring(sensors, transition.getNext());
			return;
		}
	}

	/**
	 * The sensors of a condition to debounce: every sensor read on a level, with its own delay (none if it is 0 ms).
	 * Sensors read on an edge are not: their edges are already debounced (see writeEdgeDetection), and a guard would
	 * lose the edges occurring during it.
	 */
	private static Set<Sensor> guardedSensors(Condition condition) {
		Set<Sensor> sensors = new LinkedHashSet<Sensor>();
		collectSensors(condition, SensorCondition.class, sensors);
		sensors.removeIf(sensor -> sensor.getEffectiveDebounce() <= 0);
		return sensors;
	}

	private void writeGuards(Set<Sensor> sensors) {
		for (Sensor sensor : sensors) {
			w(String.format("\t\t\t%sBounceGuard = millis() - %sLastDebounceTime > %s;\n",
					sensor.getName(), sensor.getName(), debounceOf(sensor)));
		}
	}

	private void writeGuardChecks(Set<Sensor> sensors) {
		for (Sensor sensor : sensors) {
			w(String.format(" && %sBounceGuard", sensor.getName()));
		}
	}

	/** The body of a transition that fires, common to every kind of transition. Closes the "if". */
	private void writeFiring(Set<Sensor> sensors, State next) {
		for (Sensor sensor : sensors) {
			w(String.format("\t\t\t\t%sLastDebounceTime = millis();\n", sensor.getName()));
		}
		writeErrorLedOffIfLeavingError();
		if (isTimed()) {
			// the next state may own a temporal transition: its time starts now
			w("\t\t\t\tstateEntryTime = millis();\n");
		}
		w("\t\t\t\tcurrentState = " + next.getName() + ";\n");
		w("\t\t\t\tbreak;\n");
		w("\t\t\t}\n");
	}

	/**
	 * The debounce delay of a sensor, as written in the guard: the global 'debounce' variable when the model does not
	 * give one (so that the code of the existing applications is unchanged), the value of the model otherwise.
	 */
	private static String debounceOf(Sensor sensor) {
		return sensor.getDebounce() == null ? "debounce" : String.valueOf(sensor.getDebounce());
	}

	@Override
	public void visit(SensorCondition condition) {
		// leaf: reads the sensor
		w(String.format("digitalRead(%d) == %s", condition.getSensor().getPin(), condition.getValue()));
	}

	@Override
	public void visit(EdgeCondition condition) {
		// leaf: the edge computed at the beginning of this iteration of loop() (see writeEdgeDetection)
		w(String.format("%s%s", condition.getSensor().getName(), condition.getEdge() == EDGE.RISING ? "Rising" : "Falling"));
	}

	@Override
	public void visit(BinaryCondition condition) {
		// node: combines both sub-conditions, parenthesized to preserve the shape of the tree
		w("(");
		condition.getLeft().accept(this);
		w(condition.getOperator() == LOGICAL.AND ? " && " : " || ");
		condition.getRight().accept(this);
		w(")");
	}

	@Override
	public void visit(NotCondition condition) {
		// unary node: parenthesized, as a leaf is a comparison (the debounce guards stay outside the negation)
		w("!(");
		condition.getOperand().accept(this);
		w(")");
	}

	@Override
	public void visit(TimeTransition transition) {
		if(context.get("pass") == PASS.ONE) {
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			// non-blocking: the other transitions of the state are still tested while waiting
			Condition condition = transition.getCondition();
			if (condition == null) {
				w(String.format("\t\t\tif( millis() - stateEntryTime >= %d ) {\n", transition.getDelay()));
				writeFiring(new LinkedHashSet<Sensor>(), transition.getNext());
				return;
			}
			// conditional timer: the condition is only checked inside the time window [delay, delay + window[
			Set<Sensor> sensors = guardedSensors(condition);
			writeGuards(sensors);
			w(String.format("\t\t\tif( millis() - stateEntryTime >= %d && millis() - stateEntryTime < %d && ",
					transition.getDelay(), (long) transition.getDelay() + transition.getWindow()));
			condition.accept(this);
			writeGuardChecks(sensors);
			w(" ) {\n");
			writeFiring(sensors, transition.getNext());
			return;
		}
	}

	@Override
	public void visit(Action action) {
		if(context.get("pass") == PASS.ONE) {
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			w(String.format("\t\t\tdigitalWrite(%d,%s);\n",action.getActuator().getPin(),action.getValue()));
			return;
		}
	}

	/**
	 * Temporal action: the level of the actuator is computed from the time spent in the state, at each iteration of
	 * loop() (non-blocking, as the error codes). It starts HIGH at the entry in the state, and stateEntryTime is not
	 * modified, so that the temporal transitions of the state keep counting from the entry.
	 */
	@Override
	public void visit(BlinkAction action) {
		if(context.get("pass") == PASS.ONE) {
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			Actuator actuator = action.getActuator();
			w(String.format("\t\t\tdigitalWrite(%d, (millis() - stateEntryTime) %% %d < %d ? HIGH : LOW); // %s blinks every %d ms\n",
					actuator.getPin(), 2L * action.getPeriod(), action.getPeriod(), actuator.getName(), action.getPeriod()));
		}
	}

}
