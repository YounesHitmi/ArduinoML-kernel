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
 * Validation rules of the recoverable errors, each checked on a broken variant of a valid model (the secure airlock:
 * a door left open more than 10 s is the recoverable error 2, both doors open is the fatal error 3).
 */
public class RecoverableErrorValidationTest {

	private App app;
	private Sensor door1, door2;
	private Actuator openLed, redLed;
	private NormalState closed, opened;
	private FatalErrorState violation;
	private RecoverableErrorState leftOpen;

	@Before
	public void buildValidModel() {
		door1 = sensor("door1", 8);
		door2 = sensor("door2", 9);
		openLed = actuator("openLed", 11);
		redLed = actuator("redLed", 12);

		closed = state("closed", openLed, SIGNAL.LOW);
		opened = state("opened", openLed, SIGNAL.HIGH);
		violation = new FatalErrorState("violation", 3);
		leftOpen = new RecoverableErrorState("leftOpen", 2);
		leftOpen.getActions().add(action(openLed, SIGNAL.HIGH));

		closed.getTransitions().add(signal(violation, both(SIGNAL.HIGH, LOGICAL.AND)));
		closed.getTransitions().add(signal(opened, both(SIGNAL.HIGH, LOGICAL.OR)));
		opened.getTransitions().add(signal(violation, both(SIGNAL.HIGH, LOGICAL.AND)));
		opened.getTransitions().add(signal(closed, both(SIGNAL.LOW, LOGICAL.AND)));
		opened.getTransitions().add(new TimeTransition(leftOpen, 10000));
		leftOpen.getTransitions().add(signal(violation, both(SIGNAL.HIGH, LOGICAL.AND)));
		leftOpen.getTransitions().add(signal(closed, both(SIGNAL.LOW, LOGICAL.AND)));

		app = new App();
		app.setName("Airlock");
		app.getBricks().add(door1);
		app.getBricks().add(door2);
		app.getBricks().add(openLed);
		app.getBricks().add(redLed);
		app.getStates().add(closed);
		app.getStates().add(opened);
		app.getStates().add(violation);
		app.getStates().add(leftOpen);
		app.setInitial(closed);
		app.setErrorLed(redLed);
	}

	/*****************
	 ** Valid model **
	 *****************/

	@Test
	public void validModelHasNoDiagnostic() {
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertTrue(diagnostics.toString(), diagnostics.isEmpty());
	}

	@Test
	public void recoveryCanGoThroughAnotherRecoverableError() {
		// leftOpen -> alarm -> closed: leftOpen is recovered through alarm
		RecoverableErrorState alarm = new RecoverableErrorState("alarm", 4);
		alarm.getTransitions().add(signal(closed, both(SIGNAL.LOW, LOGICAL.AND)));
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(new TimeTransition(alarm, 30000));
		app.getStates().add(alarm);
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertTrue(diagnostics.toString(), diagnostics.isEmpty());
	}

	@Test
	public void errorLedIsUsedByARecoverableErrorAlone() {
		closed.getTransitions().remove(0);
		opened.getTransitions().remove(0);
		leftOpen.getTransitions().remove(0);
		app.getStates().remove(violation);
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertTrue(diagnostics.toString(), diagnostics.isEmpty());
	}

	/************
	 ** Errors **
	 ************/

	@Test
	public void recoverableErrorWithoutTransitionIsAnError() {
		leftOpen.getTransitions().clear();
		assertDiagnostic(Severity.ERROR, "Recoverable error state 'leftOpen' never leads back to a normal state");
	}

	@Test
	public void recoverableErrorThatOnlyGetsWorseIsAnError() {
		leftOpen.getTransitions().remove(1); // only "leftOpen -> violation" is left
		assertDiagnostic(Severity.ERROR, "Recoverable error state 'leftOpen' never leads back to a normal state");
	}

	@Test
	public void recoverableErrorsThatOnlyLeadToEachOtherAreErrors() {
		RecoverableErrorState alarm = new RecoverableErrorState("alarm", 4);
		alarm.getTransitions().add(new TimeTransition(leftOpen, 1000));
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(new TimeTransition(alarm, 1000));
		app.getStates().add(alarm);
		assertDiagnostic(Severity.ERROR, "Recoverable error state 'leftOpen' never leads back");
		assertDiagnostic(Severity.ERROR, "Recoverable error state 'alarm' never leads back");
	}

	@Test
	public void recoverableErrorCodeMustBePositive() {
		leftOpen.setErrorCode(0);
		assertDiagnostic(Severity.ERROR, "Error state 'leftOpen' has the code 0");
	}

	@Test
	public void recoverableErrorCannotDriveTheErrorLed() {
		leftOpen.getActions().add(action(redLed, SIGNAL.LOW));
		assertDiagnostic(Severity.ERROR, "sets the error LED 'redLed'");
	}

	@Test
	public void recoverableErrorsNeedAnErrorLed() {
		app.setErrorLed(null);
		assertDiagnostic(Severity.ERROR, "no error LED");
	}

	@Test
	public void transitionsOfARecoverableErrorAreChecked() {
		leftOpen.getTransitions().add(signal(new NormalState(), new SensorCondition(door1, SIGNAL.LOW)));
		assertDiagnostic(Severity.ERROR, "A transition of state 'leftOpen' leads to");
	}

	@Test
	public void conditionsOfARecoverableErrorAreChecked() {
		leftOpen.getTransitions().add(signal(closed, new SensorCondition(sensor("ghost", 7), SIGNAL.LOW)));
		assertDiagnostic(Severity.ERROR, "A condition of state 'leftOpen' reads sensor 'ghost', which is not declared");
	}

	/**************
	 ** Warnings **
	 **************/

	@Test
	public void sameCodeForAFatalAndARecoverableErrorIsAWarning() {
		leftOpen.setErrorCode(3);
		assertDiagnostic(Severity.WARNING, "have the same code 3");
	}

	@Test
	public void shadowedTimersOfARecoverableErrorAreAWarning() {
		leftOpen.getTransitions().add(new TimeTransition(closed, 5000));
		leftOpen.getTransitions().add(new TimeTransition(violation, 60000));
		assertDiagnostic(Severity.WARNING, "In state 'leftOpen', the transition after 60000 ms can never be taken");
	}

	@Test
	public void conditionalTimerOfARecoverableErrorNeedsAFallback() {
		// conditional time transitions (extension 1) are checked in a recoverable error as in a normal state
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(new TimeTransition(closed, 5000, both(SIGNAL.LOW, LOGICAL.AND), 3000));
		assertDiagnostic(Severity.ERROR, "State 'leftOpen' has a time transition with a condition but no fallback");
	}

	@Test
	public void conditionalTimerOfARecoverableErrorWithAFallbackIsValid() {
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(new TimeTransition(closed, 5000, both(SIGNAL.LOW, LOGICAL.AND), 3000));
		leftOpen.getTransitions().add(new TimeTransition(violation, 60000));
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertTrue(diagnostics.toString(), diagnostics.isEmpty());
	}

	@Test
	public void unreachableRecoverableErrorIsAWarning() {
		opened.getTransitions().remove(2);
		assertDiagnostic(Severity.WARNING, "State 'leftOpen' can never be reached");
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

	private static NormalState state(String name, Actuator actuator, SIGNAL value) {
		NormalState s = new NormalState();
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
