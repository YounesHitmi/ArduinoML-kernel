package io.github.mosser.arduinoml.kernel.generator;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.structural.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Quick and dirty visitor to support the generation of Wiring code
 */
public class ToWiring extends Visitor<StringBuffer> {
	enum PASS {ONE, TWO}

	/**
	 * Context key: true if the application contains at least one temporal transition or one error state.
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
			if (!(state instanceof NormalState)) {
				continue; // error states have no transition
			}
			for (Transition transition : ((NormalState) state).getTransitions()) {
				if (transition instanceof TimeTransition) {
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

	@Override
	public void visit(App app) {
		// error states also need the time of entry: their blinking starts when they are entered
		context.put(TIMED, hasTimeTransition(app) || hasErrorState(app));
		context.put(APP, app);

		//first pass, create global vars
		context.put("pass", PASS.ONE);
		w("// Wiring code generated from an ArduinoML model\n");
		w(String.format("// Application name: %s\n", app.getName())+"\n");

		// default debounce delay, used by the sensors whose delay is not given in the model
		w(String.format("long debounce = %d;\n", Sensor.DEFAULT_DEBOUNCE));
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

		w("\nvoid loop() {\n" +
			"\tswitch(currentState){\n");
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
		if(context.get("pass") == PASS.ONE) {
			w(String.format("\nboolean %sBounceGuard = false;\n", sensor.getName()));
			w(String.format("long %sLastDebounceTime = 0;\n", sensor.getName()));
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			w(String.format("  pinMode(%d, INPUT);  // %s [Sensor]\n", sensor.getPin(), sensor.getName()));
			return;
		}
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
	public void visit(ErrorState state) {
		if(context.get("pass") == PASS.ONE){
			w(state.getName());
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			App app = (App) context.get(APP);
			if (app == null || app.getErrorLed() == null) {
				throw new IllegalStateException("Error state '" + state.getName() + "' but no error LED in the application");
			}
			writeCaseAndActions(state);
			// sink state (it has no transition): the system stays here and signals the error
			w(String.format("\t\t\t%s(%d, %d); // error %d, signalled by %s\n", BLINK_FUNCTION,
					app.getErrorLed().getPin(), state.getErrorCode(), state.getErrorCode(), app.getErrorLed().getName()));
			w("\t\tbreak;\n");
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
			// every sensor involved in the condition is debounced, with its own delay (none if it is 0 ms)
			List<Sensor> sensors = new ArrayList<Sensor>();
			for (Sensor sensor : condition.getSensors()) {
				if (sensor.getEffectiveDebounce() > 0) {
					sensors.add(sensor);
				}
			}
			for (Sensor sensor : sensors) {
				w(String.format("\t\t\t%sBounceGuard = millis() - %sLastDebounceTime > %s;\n",
						sensor.getName(), sensor.getName(), debounceOf(sensor)));
			}
			w("\t\t\tif( ");
			condition.accept(this);
			for (Sensor sensor : sensors) {
				w(String.format(" && %sBounceGuard", sensor.getName()));
			}
			w(") {\n");
			for (Sensor sensor : sensors) {
				w(String.format("\t\t\t\t%sLastDebounceTime = millis();\n", sensor.getName()));
			}
			if (isTimed()) {
				// the next state may own a temporal transition: its time starts now
				w("\t\t\t\tstateEntryTime = millis();\n");
			}
			w("\t\t\t\tcurrentState = " + transition.getNext().getName() + ";\n");
			w("\t\t\t\tbreak;\n");
			w("\t\t\t}\n");
			return;
		}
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
	public void visit(BinaryCondition condition) {
		// node: combines both sub-conditions, parenthesized to preserve the shape of the tree
		w("(");
		condition.getLeft().accept(this);
		w(condition.getOperator() == LOGICAL.AND ? " && " : " || ");
		condition.getRight().accept(this);
		w(")");
	}

	@Override
	public void visit(TimeTransition transition) {
		if(context.get("pass") == PASS.ONE) {
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			// non-blocking: the other transitions of the state are still tested while waiting
			w(String.format("\t\t\tif( millis() - stateEntryTime >= %d ) {\n", transition.getDelay()));
			w("\t\t\t\tstateEntryTime = millis();\n");
			w("\t\t\t\tcurrentState = " + transition.getNext().getName() + ";\n");
			w("\t\t\t\tbreak;\n");
			w("\t\t\t}\n");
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

}
