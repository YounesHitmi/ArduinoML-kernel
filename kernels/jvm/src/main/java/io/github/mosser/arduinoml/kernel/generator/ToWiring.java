package io.github.mosser.arduinoml.kernel.generator;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.structural.*;

import java.util.List;

/**
 * Quick and dirty visitor to support the generation of Wiring code
 */
public class ToWiring extends Visitor<StringBuffer> {
	enum PASS {ONE, TWO}

	/**
	 * Context key: true if the application contains at least one temporal transition.
	 * Only such applications get the extra code (time of entry in the current state),
	 * so that the code of the other applications is unchanged.
	 */
	private static final String TIMED = "timed";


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
			for (Transition transition : state.getTransitions()) {
				if (transition instanceof TimeTransition) {
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public void visit(App app) {
		context.put(TIMED, hasTimeTransition(app));

		//first pass, create global vars
		context.put("pass", PASS.ONE);
		w("// Wiring code generated from an ArduinoML model\n");
		w(String.format("// Application name: %s\n", app.getName())+"\n");

		w("long debounce = 200;\n");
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
	public void visit(State state) {
		if(context.get("pass") == PASS.ONE){
			w(state.getName());
			return;
		}
		if(context.get("pass") == PASS.TWO) {
			w("\t\tcase " + state.getName() + ":\n");
			for (Action action : state.getActions()) {
				action.accept(this);
			}

			for(Transition transition : state.getTransitions()){
				if (transition != null) {
					transition.accept(this);
				}
			}
			w("\t\tbreak;\n");
			return;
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
			// every sensor involved in the condition is debounced
			List<Sensor> sensors = condition.getSensors();
			for (Sensor sensor : sensors) {
				w(String.format("\t\t\t%sBounceGuard = millis() - %sLastDebounceTime > debounce;\n",
						sensor.getName(), sensor.getName()));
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
