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
 * Each rule of the validator is checked on a broken variant of a valid model
 * (the dual-check alarm: the buzzer sounds iff both buttons are pushed).
 */
public class ModelValidatorTest {

	private App app;
	private Sensor button1, button2;
	private Actuator buzzer;
	private NormalState idle, alarm;

	@Before
	public void buildValidModel() {
		button1 = sensor("button1", 8);
		button2 = sensor("button2", 9);
		buzzer = actuator("buzzer", 12);

		idle = state("idle", buzzer, SIGNAL.LOW);
		alarm = state("alarm", buzzer, SIGNAL.HIGH);
		idle.getTransitions().add(signal(alarm, new BinaryCondition(
				new SensorCondition(button1, SIGNAL.HIGH), LOGICAL.AND, new SensorCondition(button2, SIGNAL.HIGH))));
		alarm.getTransitions().add(signal(idle, new BinaryCondition(
				new SensorCondition(button1, SIGNAL.LOW), LOGICAL.OR, new SensorCondition(button2, SIGNAL.LOW))));

		app = new App();
		app.setName("DualCheckAlarm");
		app.getBricks().add(button1);
		app.getBricks().add(button2);
		app.getBricks().add(buzzer);
		app.getStates().add(idle);
		app.getStates().add(alarm);
		app.setInitial(idle);
	}

	/*****************
	 ** Valid model **
	 *****************/

	@Test
	public void validModelHasNoDiagnostic() {
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void warningsAloneDoNotBlockGeneration() {
		app.getBricks().add(actuator("led", 11)); // unused, hence a warning only
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertFalse(diagnostics.isEmpty());
		assertFalse(ModelValidator.hasErrors(diagnostics));
	}

	/***************
	 ** Structure **
	 ***************/

	@Test
	public void pinOutsideTheBoardIsAnError() {
		buzzer.setPin(42);
		assertDiagnostic(Severity.ERROR, "pin 42");
	}

	@Test
	public void negativeDebounceIsAnError() {
		button1.setDebounce(-5);
		assertDiagnostic(Severity.ERROR, "debounce delay of -5 ms");
	}

	@Test
	public void veryLongDebounceIsAWarning() {
		button1.setDebounce(1500);
		assertDiagnostic(Severity.WARNING, "debounce delay of 1500 ms");
	}

	@Test
	public void usualDebounceValuesAreValid() {
		button1.setDebounce(0);
		button2.setDebounce(50);
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void serialPinIsAWarning() {
		buzzer.setPin(1);
		assertDiagnostic(Severity.WARNING, "serial port");
		assertFalse(ModelValidator.hasErrors(ModelValidator.validate(app)));
	}

	@Test
	public void analogPinUsedAsDigitalIsAccepted() {
		buzzer.setPin(14); // A0
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void twoBricksOnTheSamePinIsAnError() {
		button2.setPin(8);
		assertDiagnostic(Severity.ERROR, "Pin 8 is used by both 'button1' and 'button2'");
	}

	@Test
	public void twoBricksWithTheSameNameIsAnError() {
		button2.setName("button1");
		assertDiagnostic(Severity.ERROR, "Brick name 'button1' is declared twice");
	}

	@Test
	public void brickNameMustBeAnIdentifier() {
		button1.setName("my button");
		assertDiagnostic(Severity.ERROR, "not a valid identifier");
	}

	/**************
	 ** Behavior **
	 **************/

	@Test
	public void applicationWithoutStateIsAnError() {
		app.getStates().clear();
		app.setInitial(null);
		assertDiagnostic(Severity.ERROR, "at least one state");
	}

	@Test
	public void missingInitialStateIsAnError() {
		app.setInitial(null);
		assertDiagnostic(Severity.ERROR, "No initial state");
	}

	@Test
	public void initialStateMustBelongToTheApplication() {
		app.setInitial(state("elsewhere", buzzer, SIGNAL.LOW));
		assertDiagnostic(Severity.ERROR, "initial state 'elsewhere' is not one of the states");
	}

	@Test
	public void twoStatesWithTheSameNameIsAnError() {
		alarm.setName("idle");
		assertDiagnostic(Severity.ERROR, "State name 'idle' is declared twice");
	}

	@Test
	public void stateNameMustNotBeReserved() {
		alarm.setName("loop");
		assertDiagnostic(Severity.ERROR, "'loop' is reserved");
	}

	@Test
	public void actionOnUnknownActuatorIsAnError() {
		idle.getActions().get(0).setActuator(null);
		assertDiagnostic(Severity.ERROR, "targets an unknown actuator");
	}

	@Test
	public void actionOnUndeclaredActuatorIsAnError() {
		idle.getActions().get(0).setActuator(actuator("ghost", 11));
		assertDiagnostic(Severity.ERROR, "actuator 'ghost', which is not declared");
	}

	@Test
	public void actionWithoutValueIsAnError() {
		idle.getActions().get(0).setValue(null);
		assertDiagnostic(Severity.ERROR, "has no value");
	}

	@Test
	public void contradictoryActionsAreAWarning() {
		Action again = new Action();
		again.setActuator(buzzer);
		again.setValue(SIGNAL.HIGH);
		idle.getActions().add(again);
		assertDiagnostic(Severity.WARNING, "sets actuator 'buzzer' to both LOW and HIGH");
	}

	@Test
	public void transitionToUnknownStateIsAnError() {
		idle.getTransitions().get(0).setNext(null);
		assertDiagnostic(Severity.ERROR, "leads to an unknown state");
	}

	@Test
	public void transitionToUndeclaredStateIsAnError() {
		idle.getTransitions().get(0).setNext(state("nowhere", buzzer, SIGNAL.LOW));
		assertDiagnostic(Severity.ERROR, "leads to state 'nowhere', which is not declared");
	}

	@Test
	public void signalTransitionWithoutConditionIsAnError() {
		((SignalTransition) idle.getTransitions().get(0)).setCondition(null);
		assertDiagnostic(Severity.ERROR, "has no condition");
	}

	@Test
	public void conditionOnUnknownSensorIsAnError() {
		((SignalTransition) idle.getTransitions().get(0)).setCondition(new SensorCondition(null, SIGNAL.HIGH));
		assertDiagnostic(Severity.ERROR, "reads an unknown sensor");
	}

	@Test
	public void conditionOnUndeclaredSensorIsAnError() {
		((SignalTransition) idle.getTransitions().get(0)).setCondition(new SensorCondition(sensor("ghost", 10), SIGNAL.HIGH));
		assertDiagnostic(Severity.ERROR, "sensor 'ghost', which is not declared");
	}

	@Test
	public void combinedConditionMissingAnOperandIsAnError() {
		((SignalTransition) idle.getTransitions().get(0)).setCondition(
				new BinaryCondition(new SensorCondition(button1, SIGNAL.HIGH), LOGICAL.AND, null));
		assertDiagnostic(Severity.ERROR, "missing one of its operands");
	}

	@Test
	public void unreachableStateIsAWarning() {
		NormalState orphan = state("orphan", buzzer, SIGNAL.LOW);
		orphan.getTransitions().add(signal(idle, new SensorCondition(button1, SIGNAL.HIGH)));
		app.getStates().add(orphan);
		assertDiagnostic(Severity.WARNING, "State 'orphan' can never be reached");
	}

	@Test
	public void stateWithoutTransitionIsAWarning() {
		alarm.getTransitions().clear();
		assertDiagnostic(Severity.WARNING, "State 'alarm' has no outgoing transition");
	}

	@Test
	public void unusedSensorIsAWarning() {
		app.getBricks().add(sensor("unused", 10));
		assertDiagnostic(Severity.WARNING, "Sensor 'unused' is never used");
	}

	@Test
	public void nonPositiveDelayIsAnError() {
		TimeTransition timeout = new TimeTransition();
		timeout.setNext(idle);
		timeout.setDelay(0);
		alarm.getTransitions().add(timeout);
		assertDiagnostic(Severity.ERROR, "delay of 0 ms");
	}

	/**************************
	 ** Temporal transitions **
	 **************************/

	@Test
	public void timedModelIsValid() {
		alarm.getTransitions().add(new TimeTransition(idle, 800)); // the alarm stops by itself after 800 ms
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void negativeDelayIsAnError() {
		alarm.getTransitions().add(new TimeTransition(idle, -5));
		assertDiagnostic(Severity.ERROR, "delay of -5 ms");
	}

	@Test
	public void longerTimerDeclaredAfterIsShadowed() {
		alarm.getTransitions().add(new TimeTransition(idle, 300));
		alarm.getTransitions().add(new TimeTransition(idle, 800));
		assertDiagnostic(Severity.WARNING, "after 800 ms can never be taken");
	}

	@Test
	public void longerTimerDeclaredBeforeIsShadowedToo() {
		alarm.getTransitions().add(new TimeTransition(idle, 800));
		alarm.getTransitions().add(new TimeTransition(idle, 300));
		assertDiagnostic(Severity.WARNING, "after 800 ms can never be taken");
	}

	@Test
	public void timerWithTheSameDelayIsShadowed() {
		alarm.getTransitions().add(new TimeTransition(idle, 500));
		alarm.getTransitions().add(new TimeTransition(alarm, 500));
		List<Diagnostic> diagnostics = ModelValidator.validate(app);
		assertEquals(diagnostics.toString(), 1, diagnostics.size());
		assertTrue(diagnostics.get(0).getMessage().contains("after 500 ms can never be taken"));
	}

	@Test
	public void generatedTimeVariableIsReserved() {
		idle.setName("stateEntryTime");
		assertDiagnostic(Severity.ERROR, "reserved");
	}

	/*************
	 ** Helpers **
	 *************/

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

	private static NormalState state(String name, Actuator actuator, SIGNAL value) {
		NormalState s = new NormalState();
		s.setName(name);
		Action action = new Action();
		action.setActuator(actuator);
		action.setValue(value);
		s.getActions().add(action);
		return s;
	}

	private static SignalTransition signal(State next, Condition condition) {
		SignalTransition t = new SignalTransition();
		t.setNext(next);
		t.setCondition(condition);
		return t;
	}

	/************************
	 ** Conditional timers **
	 ************************/

	@Test
	public void conditionalTimerWithAFallbackIsValid() {
		alarm.getTransitions().add(conditionalTimer(800, 500));
		alarm.getTransitions().add(new TimeTransition(idle, 2000));
		assertTrue(ModelValidator.validate(app).toString(), ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void fallbackAtTheEndOfTheWindowIsAccepted() {
		alarm.getTransitions().add(conditionalTimer(800, 500));
		alarm.getTransitions().add(new TimeTransition(idle, 1300));
		assertFalse(ModelValidator.hasErrors(ModelValidator.validate(app)));
	}

	@Test
	public void plainTimerNeedsNoFallback() {
		alarm.getTransitions().add(new TimeTransition(idle, 800));
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void conditionalTimerWithoutFallbackIsAnError() {
		alarm.getTransitions().add(conditionalTimer(800, 500));
		assertDiagnostic(Severity.ERROR, "no fallback");
	}

	@Test
	public void fallbackInsideTheWindowIsAnError() {
		alarm.getTransitions().add(conditionalTimer(800, 500));
		alarm.getTransitions().add(new TimeTransition(idle, 1299));
		assertDiagnostic(Severity.ERROR, "must be after at least 1300 ms");
	}

	@Test
	public void conditionWithoutWindowIsAnError() {
		alarm.getTransitions().add(conditionalTimer(800, 0));
		alarm.getTransitions().add(new TimeTransition(idle, 1300));
		assertDiagnostic(Severity.ERROR, "no positive time window");
	}

	@Test
	public void conditionOfATimerIsValidatedToo() {
		alarm.getTransitions().add(new TimeTransition(idle, 800,
				new SensorCondition(sensor("ghost", 7), SIGNAL.HIGH), 500));
		alarm.getTransitions().add(new TimeTransition(idle, 1300));
		assertDiagnostic(Severity.ERROR, "reads sensor 'ghost'");
	}

	private TimeTransition conditionalTimer(int delay, int window) {
		return new TimeTransition(idle, delay, new SensorCondition(button1, SIGNAL.HIGH), window);
	}

	/*********
	 ** Not **
	 *********/

	@Test
	public void negatedLevelsAreValid() {
		negate(new BinaryCondition(new SensorCondition(button1, SIGNAL.HIGH), LOGICAL.AND,
				new NotCondition(new SensorCondition(button2, SIGNAL.LOW))));
		assertTrue(ModelValidator.validate(app).toString(), ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void negatedEdgeIsAnError() {
		negate(new EdgeCondition(button1, EDGE.RISING));
		assertDiagnostic(Severity.ERROR, "'not' is applied to an edge");
	}

	@Test
	public void edgeInsideANegatedGroupIsAnError() {
		negate(new BinaryCondition(new SensorCondition(button1, SIGNAL.HIGH), LOGICAL.OR,
				new EdgeCondition(button2, EDGE.FALLING)));
		assertDiagnostic(Severity.ERROR, "'not' is applied to an edge");
	}

	@Test
	public void negationWithoutOperandIsAnError() {
		negate(null);
		assertDiagnostic(Severity.ERROR, "has no operand");
	}

	@Test
	public void operandOfANegationIsValidatedToo() {
		negate(new SensorCondition(sensor("ghost", 7), SIGNAL.HIGH));
		assertDiagnostic(Severity.ERROR, "reads sensor 'ghost'");
	}

	/** Adds the transition "alarm -> idle when not operand". */
	private void negate(Condition operand) {
		alarm.getTransitions().add(signal(idle, new NotCondition(operand)));
	}
}
