package io.github.mosser.arduinoml.kernel.generator;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.SIGNAL;
import io.github.mosser.arduinoml.kernel.structural.Sensor;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Code generation of the exception throwing extension, on its acceptance scenario (double door):
 * the two buttons must be used exclusively; pushing both sends the system in error 3, where the red LED blinks.
 */
public class ErrorStateGenerationTest {

	private App app;
	private NormalState closed;
	private ErrorState violation;
	private Actuator redLed;

	@Before
	public void buildDoubleDoor() {
		Sensor door1 = sensor("door1", 8);
		Sensor door2 = sensor("door2", 9);
		Actuator openLed = actuator("openLed", 11);
		redLed = actuator("redLed", 12);

		closed = state("closed", openLed, SIGNAL.LOW);
		violation = new FatalErrorState("violation", 3);
		closed.getTransitions().add(signal(violation, new BinaryCondition(
				new SensorCondition(door1, SIGNAL.HIGH), LOGICAL.AND, new SensorCondition(door2, SIGNAL.HIGH))));

		app = new App();
		app.setName("DoubleDoor");
		app.getBricks().add(door1);
		app.getBricks().add(door2);
		app.getBricks().add(openLed);
		app.getBricks().add(redLed);
		app.getStates().add(closed);
		app.getStates().add(violation);
		app.setInitial(closed);
		app.setErrorLed(redLed);
	}

	@Test
	public void errorStateIsAStateOfTheMachine() {
		String code = generate();
		assertTrue(code, code.contains("enum STATE {closed, violation};"));
		assertTrue(code, code.contains("case violation:"));
	}

	@Test
	public void errorLedBlinksTheErrorCode() {
		String code = generate();
		assertTrue(code, code.contains("void blinkErrorCode(int pin, unsigned long code) {"));
		assertTrue(code, code.contains("blinkErrorCode(12, 3);"));

		violation.setErrorCode(5);
		assertTrue(generate().contains("blinkErrorCode(12, 5);"));
	}

	@Test
	public void errorLedIsAnOutput() {
		assertTrue(generate().contains("pinMode(12, OUTPUT); // redLed [Actuator]"));
	}

	@Test
	public void blinkingIsNonBlockingAndStartsWhenEnteringTheErrorState() {
		String code = generate();
		assertFalse(code, code.contains("delay("));
		assertTrue(code, code.contains("unsigned long stateEntryTime = 0;"));
		// the transition closed -> violation resets the time of entry, so that the first blink is complete
		String closedCase = code.substring(code.indexOf("case closed:"), code.indexOf("case violation:"));
		assertTrue(closedCase, closedCase.contains("stateEntryTime = millis();"));
	}

	@Test
	public void errorStateIsASink() {
		String code = generate();
		String violationCase = code.substring(code.indexOf("case violation:"));
		assertFalse(violationCase, violationCase.contains("currentState ="));
	}

	@Test
	public void actionsOfTheErrorStateAreKept() {
		violation.getActions().add(action((Actuator) app.getBricks().get(2), SIGNAL.LOW));
		String code = generate();
		String violationCase = code.substring(code.indexOf("case violation:"));
		assertTrue(violationCase, violationCase.indexOf("digitalWrite(11,LOW);") < violationCase.indexOf("blinkErrorCode(12"));
	}

	@Test
	public void appWithoutErrorStateHasNoErrorCode() {
		app.getStates().remove(violation);
		closed.getTransitions().clear();
		app.setErrorLed(null);
		String code = generate();
		assertFalse(code, code.contains("blinkErrorCode"));
		assertFalse(code, code.contains("stateEntryTime"));
	}

	@Test
	public void generatedCodeIsBalanced() {
		String code = generate();
		assertEquals(code, count(code, "{"), count(code, "}"));
		assertEquals(code, count(code, "("), count(code, ")"));
	}

	@Test(expected = IllegalStateException.class)
	public void errorStateWithoutErrorLedCannotBeGenerated() {
		app.setErrorLed(null);
		generate();
	}

	/*************
	 ** Helpers **
	 *************/

	private String generate() {
		ToWiring generator = new ToWiring();
		app.accept(generator);
		return generator.getResult().toString();
	}

	private static int count(String text, String fragment) {
		int n = 0;
		for (int i = text.indexOf(fragment); i >= 0; i = text.indexOf(fragment, i + fragment.length())) {
			n++;
		}
		return n;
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
