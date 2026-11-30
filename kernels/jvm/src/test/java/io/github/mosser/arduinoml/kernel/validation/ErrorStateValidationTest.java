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
 * Validation rules of the exception throwing extension, each checked on a broken variant of a valid model
 * (the double door: pushing both buttons sends the system in error 3).
 */
public class ErrorStateValidationTest {

	private App app;
	private Sensor door1, door2;
	private Actuator openLed, redLed;
	private State closed, open;
	private ErrorState violation;

	@Before
	public void buildValidModel() {
		door1 = sensor("door1", 8);
		door2 = sensor("door2", 9);
		openLed = actuator("openLed", 11);
		redLed = actuator("redLed", 12);

		closed = state("closed", openLed, SIGNAL.LOW);
		open = state("open", openLed, SIGNAL.HIGH);
		violation = new ErrorState("violation", 3);

		closed.getTransitions().add(signal(violation, both(SIGNAL.HIGH, LOGICAL.AND)));
		closed.getTransitions().add(signal(open, both(SIGNAL.HIGH, LOGICAL.OR)));
		open.getTransitions().add(signal(violation, both(SIGNAL.HIGH, LOGICAL.AND)));
		open.getTransitions().add(signal(closed, both(SIGNAL.LOW, LOGICAL.AND)));

		app = new App();
		app.setName("DoubleDoor");
		app.getBricks().add(door1);
		app.getBricks().add(door2);
		app.getBricks().add(openLed);
		app.getBricks().add(redLed);
		app.getStates().add(closed);
		app.getStates().add(open);
		app.getStates().add(violation);
		app.setInitial(closed);
		app.setErrorLed(redLed);
	}

	/*****************
	 ** Valid model **
	 *****************/

	@Test
	public void validModelHasNoDiagnostic() {
		// in particular: no "never used" warning for the red LED, no "no outgoing transition" warning for the sink
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertTrue(diagnostics.toString(), diagnostics.isEmpty());
	}

	@Test
	public void errorStateCanSwitchOtherActuatorsOff() {
		violation.getActions().add(action(openLed, SIGNAL.LOW));
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void stateWithoutTransitionIsStillReportedWhenItIsNotAnErrorState() {
		open.getTransitions().clear();
		assertDiagnostic(Severity.WARNING, "State 'open' has no outgoing transition");
	}

	/************
	 ** Errors **
	 ************/

	@Test
	public void errorStateIsASink() {
		violation.getTransitions().add(signal(closed, new SensorCondition(door1, SIGNAL.LOW)));
		assertDiagnostic(Severity.ERROR, "Error state 'violation' has an outgoing transition");
	}

	@Test
	public void errorStateCannotLeaveAfterADelay() {
		violation.getTransitions().add(new TimeTransition(closed, 5000));
		assertDiagnostic(Severity.ERROR, "error states are sinks");
	}

	@Test
	public void nullErrorCodeIsAnError() {
		violation.setErrorCode(0);
		assertDiagnostic(Severity.ERROR, "has the code 0");
	}

	@Test
	public void negativeErrorCodeIsAnError() {
		violation.setErrorCode(-2);
		assertDiagnostic(Severity.ERROR, "must be positive");
	}

	@Test
	public void errorStatesNeedAnErrorLed() {
		app.setErrorLed(null);
		assertDiagnostic(Severity.ERROR, "no error LED");
	}

	@Test
	public void errorLedMustBeDeclared() {
		app.setErrorLed(actuator("ghost", 13));
		assertDiagnostic(Severity.ERROR, "error LED 'ghost' is not declared");
	}

	@Test
	public void errorStateCannotDriveTheErrorLed() {
		violation.getActions().add(action(redLed, SIGNAL.HIGH));
		assertDiagnostic(Severity.ERROR, "sets the error LED 'redLed'");
	}

	@Test
	public void errorLedSharesThePinRulesOfEveryBrick() {
		redLed.setPin(11);
		assertDiagnostic(Severity.ERROR, "Pin 11 is used by both 'openLed' and 'redLed'");
	}

	@Test
	public void blinkFunctionNameIsReserved() {
		open.setName("blinkErrorCode");
		assertDiagnostic(Severity.ERROR, "reserved");
	}

	/**************
	 ** Warnings **
	 **************/

	@Test
	public void errorLedWithoutErrorStateIsAWarning() {
		closed.getTransitions().remove(0);
		open.getTransitions().remove(0);
		app.getStates().remove(violation);
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertFalse(ModelValidator.hasErrors(diagnostics));
		assertDiagnostic(Severity.WARNING, "signals errors, but the application has no error state");
	}

	@Test
	public void sameCodeTwiceIsAWarning() {
		ErrorState other = new ErrorState("jammed", 3);
		open.getTransitions().add(signal(other, new SensorCondition(door1, SIGNAL.LOW)));
		app.getStates().add(other);
		assertDiagnostic(Severity.WARNING, "have the same code 3");
	}

	@Test
	public void tooManyBlinksIsAWarning() {
		violation.setErrorCode(12);
		assertDiagnostic(Severity.WARNING, "hard to count");
		assertFalse(ModelValidator.hasErrors(ModelValidator.validate(app)));
	}

	@Test
	public void initialErrorStateIsAWarning() {
		app.setInitial(violation);
		assertDiagnostic(Severity.WARNING, "initial state 'violation' is an error state");
	}

	@Test
	public void unreachableErrorStateIsAWarning() {
		closed.getTransitions().remove(0);
		open.getTransitions().remove(0);
		assertDiagnostic(Severity.WARNING, "State 'violation' can never be reached");
	}

	/*************
	 ** Helpers **
	 *************/

	/** door1 is value (operator) door2 is value */
	private Condition both(SIGNAL value, LOGICAL operator) {
		return new BinaryCondition(new SensorCondition(door1, value), operator, new SensorCondition(door2, value));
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

	private static Action action(Actuator actuator, SIGNAL value) {
		Action action = new Action();
		action.setActuator(actuator);
		action.setValue(value);
		return action;
	}

	private static State state(String name, Actuator actuator, SIGNAL value) {
		State s = new State();
		s.setName(name);
		s.getActions().add(action(actuator, value));
		return s;
	}

	private static SignalTransition signal(State next, Condition condition) {
		SignalTransition t = new SignalTransition();
		t.setNext(next);
		t.setCondition(condition);
		return t;
	}
}
