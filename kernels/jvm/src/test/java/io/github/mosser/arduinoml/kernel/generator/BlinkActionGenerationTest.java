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
 * Code generation of the temporal actions (blinks), on the stair light: a push switches the light on for 10 s, then
 * it blinks every 250 ms for 3 s to warn that it is about to switch off. A push restarts the 10 s.
 */
public class BlinkActionGenerationTest {

	private static final String BLINK = "digitalWrite(11, (millis() - stateEntryTime) % 500 < 250 ? HIGH : LOW); // light blinks every 250 ms";

	private App app;
	private Sensor button;
	private Actuator light;
	private NormalState off, on, warning;

	@Before
	public void buildStairLight() {
		button = sensor("button", 8);
		light = actuator("light", 11);

		off = state("off");
		off.getActions().add(set(light, SIGNAL.LOW));
		on = state("on");
		on.getActions().add(set(light, SIGNAL.HIGH));
		warning = state("warning");
		warning.getActions().add(new BlinkAction(light, 250));

		off.getTransitions().add(signal(on, new EdgeCondition(button, EDGE.RISING)));
		on.getTransitions().add(signal(on, new EdgeCondition(button, EDGE.RISING)));
		on.getTransitions().add(new TimeTransition(warning, 10000));
		warning.getTransitions().add(signal(on, new EdgeCondition(button, EDGE.RISING)));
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

	@Test
	public void blinkingIsComputedFromTheTimeSpentInTheState() {
		String warningCase = caseOf("warning");
		assertTrue(warningCase, warningCase.contains(BLINK));
		assertTrue("the actuator blinks before the transitions are tested",
				warningCase.indexOf(BLINK) < warningCase.indexOf("if( "));
	}

	@Test
	public void periodIsInMilliseconds() {
		warning.getActions().set(0, new BlinkAction(light, 2000));
		assertTrue(caseOf("warning").contains("digitalWrite(11, (millis() - stateEntryTime) % 4000 < 2000 ? HIGH : LOW);"));
	}

	@Test
	public void blinkingDoesNotResetTheTimerOfTheState() {
		// 'after 3 s' must count from the entry in 'warning', not from the last switch of the light
		String warningCase = caseOf("warning");
		assertEquals("stateEntryTime is only reset when a transition fires",
				2, count(warningCase, "stateEntryTime = millis();"));
		assertTrue(warningCase, warningCase.contains("if( millis() - stateEntryTime >= 3000 ) {"));
	}

	@Test
	public void aBlinkAloneMakesTheApplicationTimed() {
		// no temporal transition: the blink still needs the time of entry in the state
		on.getTransitions().clear();
		on.getTransitions().add(signal(warning, new EdgeCondition(button, EDGE.RISING)));
		warning.getTransitions().clear();
		warning.getTransitions().add(signal(off, new EdgeCondition(button, EDGE.RISING)));
		String code = generate();
		assertTrue(code, code.contains("unsigned long stateEntryTime = 0;"));
		assertTrue(code, code.contains("stateEntryTime = millis(); // entering the initial state"));
		assertTrue(caseOf("on"), caseOf("on").contains("stateEntryTime = millis();"));
	}

	@Test
	public void setActionsAreUnchanged() {
		assertTrue(caseOf("on").contains("digitalWrite(11,HIGH);"));
		assertTrue(caseOf("off").contains("digitalWrite(11,LOW);"));
	}

	@Test
	public void anActuatorBlinksInAFatalError() {
		// composition with the exception throwing extension: a siren blinks while the error code is signalled
		Actuator red = actuator("red", 12);
		app.getBricks().add(red);
		app.setErrorLed(red);
		FatalErrorState failure = new FatalErrorState("failure", 2);
		failure.getActions().add(new BlinkAction(light, 100));
		app.getStates().add(failure);
		warning.getTransitions().add(0, signal(failure, new SensorCondition(button, SIGNAL.HIGH)));
		String failureCase = caseOf("failure");
		assertTrue(failureCase, failureCase.contains("digitalWrite(11, (millis() - stateEntryTime) % 200 < 100 ? HIGH : LOW);"));
		assertTrue(failureCase, failureCase.contains("blinkErrorCode(12, 2);"));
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

	private static Action set(Actuator actuator, SIGNAL value) {
		Action action = new Action();
		action.setActuator(actuator);
		action.setValue(value);
		return action;
	}

	private static NormalState state(String name) {
		NormalState s = new NormalState();
		s.setName(name);
		return s;
	}

	private static SignalTransition signal(State next, Condition condition) {
		SignalTransition t = new SignalTransition();
		t.setNext(next);
		t.setCondition(condition);
		return t;
	}
}
