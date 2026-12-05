package main.groovy.groovuinoml.dsl;

import java.util.*;

import groovy.lang.Binding;
import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.generator.ToWiring;
import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import io.github.mosser.arduinoml.kernel.validation.ModelValidator;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.Brick;
import io.github.mosser.arduinoml.kernel.structural.Sensor;

public class GroovuinoMLModel {
	private List<Brick> bricks;
	private List<State> states;
	private NormalState initialState;
	private Actuator errorLed; // exception throwing extension

	private String generatedCode;
	private List<Diagnostic> diagnostics = new ArrayList<Diagnostic>();

	private Binding binding;
	
	public GroovuinoMLModel(Binding binding) {
		this.bricks = new ArrayList<Brick>();
		this.states = new ArrayList<State>();
		this.binding = binding;
	}
	
	/** Returns the new sensor, so that the script can go on configuring it (debounce delay). */
	public Sensor createSensor(String name, Integer pinNumber) {
		Sensor sensor = new Sensor();
		sensor.setName(name);
		sensor.setPin(pinNumber);
		this.bricks.add(sensor);
		this.binding.setVariable(name, sensor);
		return sensor;
	}
	
	public void createActuator(String name, Integer pinNumber) {
		Actuator actuator = new Actuator();
		actuator.setName(name);
		actuator.setPin(pinNumber);
		this.bricks.add(actuator);
		this.binding.setVariable(name, actuator);
	}
	
	public void createState(String name, List<Action> actions) {
		NormalState state = new NormalState();
		state.setName(name);
		state.setActions(actions);
		this.states.add(state);
		this.binding.setVariable(name, state);
	}
	
	/** Exception throwing: a fatal error state, i.e. a sink state whose code is blinked by the error LED. */
	public void createErrorState(String name, Integer code, List<Action> actions) {
		addErrorState(new FatalErrorState(name, code), actions);
	}

	/** Exception throwing: a recoverable error state, whose code is blinked until one of its transitions fires. */
	public void createRecoverableErrorState(String name, Integer code, List<Action> actions) {
		addErrorState(new RecoverableErrorState(name, code), actions);
	}

	private void addErrorState(ErrorState state, List<Action> actions) {
		state.setActions(actions);
		this.states.add(state);
		this.binding.setVariable(state.getName(), state);
	}

	/** Exception throwing: the (already declared) actuator that blinks the code of the error states. */
	public void setErrorLed(String actuatorName) {
		Actuator actuator = (Actuator) this.binding.getVariable(actuatorName);
		if (this.errorLed != null) {
			throw new IllegalArgumentException("'" + actuatorName + "' signals errors, but '" + this.errorLed.getName()
					+ "' already does (only one error LED is allowed)");
		}
		this.errorLed = actuator;
	}

	// the condition is set afterwards, while the DSL reads the 'when' clause (see ConditionChain)
	// only a normal state or a recoverable error owns transitions; the target can be any state (an error state in particular)
	public SignalTransition createSignalTransition(TransitionOwner from, State to) {
		SignalTransition transition = new SignalTransition();
		transition.setNext(to);
		from.getTransitions().add(transition);
		return transition;
	}

	public TimeTransition createTransition(TransitionOwner from, State to, int delay) {
		TimeTransition transition = new TimeTransition();
		transition.setNext(to);
		transition.setDelay(delay);
		from.getTransitions().add(transition);
		return transition;
	}
	
	public void setInitialState(NormalState state) {
		this.initialState = state;
	}
	
	/**
	 * Builds the application, validates it, then generates its code.
	 * Throws an InvalidModelException (and generates nothing) if the validator finds an error;
	 * warnings are kept and available through getDiagnostics().
	 */
	public String export(String appName) {
		App app = new App();
		app.setName(appName);
		app.setBricks(this.bricks);
		app.setStates(this.states);
		app.setInitial(this.initialState);
		app.setErrorLed(this.errorLed);

		this.diagnostics = ModelValidator.validate(app);
		if (ModelValidator.hasErrors(this.diagnostics)) {
			throw new InvalidModelException(this.diagnostics);
		}

		ToWiring codeGenerator = new ToWiring();
		app.accept(codeGenerator);
		this.generatedCode = codeGenerator.getResult().toString();
		return this.generatedCode;
	}

	/** The code produced by the last export, or null if the script did not export anything. */
	public String getGeneratedCode() {
		return generatedCode;
	}

	/** Diagnostics (warnings) found by the validator during the last export. */
	public List<Diagnostic> getDiagnostics() {
		return diagnostics;
	}
}
