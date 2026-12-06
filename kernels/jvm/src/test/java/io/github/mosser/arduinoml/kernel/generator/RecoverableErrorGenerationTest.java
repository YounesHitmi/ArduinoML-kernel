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
 * Code generation of the recoverable errors (exception throwing extension), on the secure airlock: a door left open
 * more than 10 s is the recoverable error 2 (back to normal once the doors are closed), and both doors open at the
 * same time is the fatal error 3 (only a reset leaves it), also reached when the incident gets worse.
 */
public class RecoverableErrorGenerationTest {

	private App app;
	private Sensor door1, door2;
	private NormalState closed, opened;
	private FatalErrorState violation;
	private RecoverableErrorState leftOpen;

	@Before
	public void buildAirlock() {
		door1 = sensor("door1", 8);
		door2 = sensor("door2", 9);
		Actuator openLed = actuator("openLed", 11);
		Actuator redLed = actuator("redLed", 12);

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
		leftOpen.getTransitions().add(signal(violation, both(SIGNAL.HIGH, LOGICAL.AND))); // gets worse
		leftOpen.getTransitions().add(signal(closed, both(SIGNAL.LOW, LOGICAL.AND)));     // recovers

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

	@Test
	public void recoverableErrorIsAStateOfTheMachine() {
		String code = generate();
		assertTrue(code, code.contains("enum STATE {closed, opened, violation, leftOpen};"));
		assertTrue(code, code.contains("case leftOpen:"));
	}

	@Test
	public void recoverableErrorBlinksItsCodeBeforeTestingItsTransitions() {
		String leftOpenCase = caseOf("leftOpen");
		assertTrue(leftOpenCase, leftOpenCase.contains("digitalWrite(11,HIGH);"));
		assertTrue(leftOpenCase, leftOpenCase.contains("blinkErrorCode(12, 2); // error 2, signalled by redLed"));
		assertTrue(leftOpenCase, leftOpenCase.indexOf("blinkErrorCode(12, 2)") < leftOpenCase.indexOf("if( "));
	}

	@Test
	public void recoverableErrorTestsItsTransitionsInTheirOrder() {
		String leftOpenCase = caseOf("leftOpen");
		int worse = leftOpenCase.indexOf("currentState = violation;");
		int recovered = leftOpenCase.indexOf("currentState = closed;");
		assertTrue(leftOpenCase, worse > 0 && recovered > 0);
		assertTrue("the first declared transition has the priority", worse < recovered);
	}

	@Test
	public void leavingTheErrorSwitchesTheErrorLedOff() {
		String leftOpenCase = caseOf("leftOpen");
		assertEquals(leftOpenCase, 2, count(leftOpenCase, "digitalWrite(12,LOW); // leaving the error: redLed is switched off"));
		int off = leftOpenCase.lastIndexOf("digitalWrite(12,LOW);");
		assertTrue(leftOpenCase, off < leftOpenCase.indexOf("currentState = closed;"));
	}

	@Test
	public void leavingANormalStateDoesNotTouchTheErrorLed() {
		assertFalse(caseOf("closed").contains("digitalWrite(12"));
		assertFalse(caseOf("opened").contains("digitalWrite(12"));
	}

	@Test
	public void fatalErrorIsStillASink() {
		String violationCase = caseOf("violation");
		assertTrue(violationCase, violationCase.contains("blinkErrorCode(12, 3);"));
		assertFalse(violationCase, violationCase.contains("currentState ="));
	}

	@Test
	public void recoveryCanBeTemporal() {
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(new TimeTransition(closed, 30000));
		String leftOpenCase = caseOf("leftOpen");
		assertTrue(leftOpenCase, leftOpenCase.contains("if( millis() - stateEntryTime >= 30000 ) {"));
		assertTrue(leftOpenCase, leftOpenCase.contains("digitalWrite(12,LOW); // leaving the error"));
		assertTrue(leftOpenCase, leftOpenCase.contains("currentState = closed;"));
	}

	@Test
	public void recoveryCanBeAConditionalTimer() {
		// conditional time transitions (extension 1): recovered if both doors are closed between 5 s and 8 s
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(new TimeTransition(closed, 5000, both(SIGNAL.LOW, LOGICAL.AND), 3000));
		leftOpen.getTransitions().add(new TimeTransition(violation, 60000));
		String leftOpenCase = caseOf("leftOpen");
		assertTrue(leftOpenCase, leftOpenCase.contains("if( millis() - stateEntryTime >= 5000 && millis() - stateEntryTime < 8000 && "));
		assertEquals("the error LED is switched off on every way out, the conditional timer included",
				2, count(leftOpenCase, "digitalWrite(12,LOW); // leaving the error"));
	}

	@Test
	public void recoveryCanBeAnEdge() {
		Sensor key = sensor("key", 10);
		app.getBricks().add(key);
		leftOpen.getTransitions().clear();
		leftOpen.getTransitions().add(signal(closed, new EdgeCondition(key, EDGE.RISING)));
		String code = generate();
		assertTrue("the edges of a sensor read only in a recoverable error are computed",
				code.contains("int keyReading = digitalRead(10);"));
		assertTrue(code, caseOf("leftOpen").contains("if( keyRising) {"));
	}

	@Test
	public void generatedCodeIsBalanced() {
		String code = generate();
		assertEquals(code, count(code, "{"), count(code, "}"));
		assertEquals(code, count(code, "("), count(code, ")"));
	}

	/*************
	 ** Helpers **
	 *************/

	private String generate() {
		ToWiring generator = new ToWiring();
		app.accept(generator);
		return generator.getResult().toString();
	}

	/** The code of one case of the switch, up to the next case (or the end of the switch). */
	private String caseOf(String stateName) {
		String code = generate();
		int start = code.indexOf("case " + stateName + ":");
		assertTrue("no case for " + stateName, start >= 0);
		int next = code.indexOf("\t\tcase ", start + 1);
		return code.substring(start, next < 0 ? code.length() : next);
	}

	/** door1 is value (operator) door2 is value */
	private Condition both(SIGNAL value, LOGICAL operator) {
		return new BinaryCondition(new SensorCondition(door1, value), operator, new SensorCondition(door2, value));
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
