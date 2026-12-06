package io.github.mosser.arduinoml.kernel.validation;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.SIGNAL;
import io.github.mosser.arduinoml.kernel.structural.Sensor;
import io.github.mosser.arduinoml.kernel.validation.Diagnostic.Severity;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

/**
 * Validation rules of the temporal actions (blinks), each checked on a broken variant of a valid model (the stair
 * light: on for 10 s, then the light blinks every 250 ms for 3 s before switching off).
 */
public class BlinkActionValidationTest {

	private App app;
	private Sensor button;
	private Actuator light, red;
	private NormalState off, on, warning;

	@Before
	public void buildValidModel() {
		button = sensor("button", 8);
		light = actuator("light", 11);
		red = actuator("red", 12);

		off = state("off", set(light, SIGNAL.LOW));
		on = state("on", set(light, SIGNAL.HIGH));
		warning = state("warning", new BlinkAction(light, 250));

		off.getTransitions().add(signal(on, SIGNAL.HIGH));
		on.getTransitions().add(new TimeTransition(warning, 10000));
		warning.getTransitions().add(signal(on, SIGNAL.HIGH));
		warning.getTransitions().add(new TimeTransition(off, 3000));

		app = new App();
		app.setName("StairLight");
		app.getBricks().add(button);
		app.getBricks().add(light);
		app.getStates().add(off);
		app.getStates().add(on);
		app.getStates().add(warning);
		app.setInitial(off);
	}

	/*****************
	 ** Valid model **
	 *****************/

	@Test
	public void validModelHasNoDiagnostic() {
		assertNoDiagnostic();
	}

	@Test
	public void severalActuatorsCanBlinkInTheSameState() {
		Actuator buzzer = actuator("buzzer", 10);
		app.getBricks().add(buzzer);
		warning.getActions().add(new BlinkAction(buzzer, 500));
		on.getActions().add(set(buzzer, SIGNAL.LOW));
		off.getActions().add(set(buzzer, SIGNAL.LOW));
		assertNoDiagnostic();
	}

	@Test
	public void aStateCanGoBackToItselfWhileBlinking() {
		warning.getTransitions().add(0, signal(warning, SIGNAL.LOW));
		assertNoDiagnostic();
	}

	@Test
	public void nextStateCanMakeTheActuatorBlinkToo() {
		warning.getTransitions().clear();
		NormalState faster = state("faster", new BlinkAction(light, 100));
		faster.getTransitions().add(new TimeTransition(off, 1000));
		warning.getTransitions().add(new TimeTransition(faster, 3000));
		app.getStates().add(faster);
		assertNoDiagnostic();
	}

	/************
	 ** Errors **
	 ************/

	@Test
	public void periodMustBePositive() {
		warning.getActions().set(0, new BlinkAction(light, 0));
		assertDiagnostic(Severity.ERROR, "In state 'warning', actuator 'light' blinks every 0 ms: the period must be positive.");
	}

	@Test
	public void blinkingActuatorMustBeDeclared() {
		warning.getActions().set(0, new BlinkAction(actuator("ghost", 7), 250));
		assertDiagnostic(Severity.ERROR, "targets actuator 'ghost', which is not declared");
	}

	@Test
	public void anErrorStateCannotMakeTheErrorLedBlink() {
		// rule of the exception throwing extension, which applies to every action, blinks included
		app.getBricks().add(red);
		app.setErrorLed(red);
		FatalErrorState failure = new FatalErrorState("failure", 2);
		failure.getActions().add(new BlinkAction(red, 100));
		app.getStates().add(failure);
		warning.getTransitions().add(signal(failure, SIGNAL.LOW));
		assertDiagnostic(Severity.ERROR, "Error state 'failure' sets the error LED 'red'");
	}

	/**************
	 ** Warnings **
	 **************/

	@Test
	public void blinkingAndSettingTheSameActuatorIsAWarning() {
		warning.getActions().add(set(light, SIGNAL.LOW));
		assertDiagnostic(Severity.WARNING, "State 'warning' makes actuator 'light' blink, but also drives it with another action");
	}

	@Test
	public void settingThenBlinkingTheSameActuatorIsAWarning() {
		warning.getActions().add(0, set(light, SIGNAL.HIGH));
		assertDiagnostic(Severity.WARNING, "State 'warning' makes actuator 'light' blink, but also drives it with another action");
	}

	@Test
	public void blinkingTwiceTheSameActuatorIsAWarning() {
		warning.getActions().add(new BlinkAction(light, 100));
		assertDiagnostic(Severity.WARNING, "State 'warning' makes actuator 'light' blink, but also drives it with another action");
	}

	@Test
	public void nextStateThatDoesNotSetTheActuatorIsAWarning() {
		off.getActions().clear();
		assertDiagnostic(Severity.WARNING,
				"In state 'warning', actuator 'light' blinks, but state 'off' does not set it: it will keep the level it had when leaving");
	}

	@Test
	public void blinkInARecoverableErrorIsChecked() {
		app.getBricks().add(red);
		app.setErrorLed(red);
		RecoverableErrorState stuck = new RecoverableErrorState("stuck", 2);
		stuck.getActions().add(new BlinkAction(light, 100));
		stuck.getTransitions().add(new TimeTransition(off, 5000));
		app.getStates().add(stuck);
		warning.getTransitions().add(0, signal(stuck, SIGNAL.LOW));
		assertNoDiagnostic();
		off.getActions().clear();
		assertDiagnostic(Severity.WARNING, "In state 'stuck', actuator 'light' blinks, but state 'off' does not set it");
	}

	/*************
	 ** Helpers **
	 *************/

	private void assertNoDiagnostic() {
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertTrue(diagnostics.toString(), diagnostics.isEmpty());
	}

	private void assertDiagnostic(Severity severity, String fragment) {
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		for (Diagnostic d : diagnostics) {
			if (d.getSeverity() == severity && d.getMessage().contains(fragment)) {
				return;
			}
		}
		fail("Expected a " + severity + " containing \"" + fragment + "\" but got " + diagnostics);
	}

	private static Sensor sensor(String name, int pin) {
		Sensor s = new Sensor();
		s.setName(name);
		s.setPin(pin);
		return s;
	}

	private static Actuator actuator(String name, int pin) {
		Actuator a = new Actuator();
		a.setName(name);
		a.setPin(pin);
		return a;
	}

	private static Action set(Actuator actuator, SIGNAL value) {
		Action action = new Action();
		action.setActuator(actuator);
		action.setValue(value);
		return action;
	}

	private static NormalState state(String name, Action action) {
		NormalState s = new NormalState();
		s.setName(name);
		s.getActions().add(action);
		return s;
	}

	/** A transition when the button has the given level. */
	private SignalTransition signal(State next, SIGNAL level) {
		SignalTransition t = new SignalTransition();
		t.setNext(next);
		t.setCondition(new SensorCondition(button, level));
		return t;
	}
}
