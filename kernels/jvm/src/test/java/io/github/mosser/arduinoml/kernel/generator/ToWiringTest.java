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
 * Code generation, focused on temporal transitions.
 * Model: idle --button HIGH--> on --after 800 ms--> idle (the acceptance scenario of the extension).
 */
public class ToWiringTest {

	private App app;
	private NormalState idle, on;

	@Before
	public void buildModel() {
		Sensor button = new Sensor();
		button.setName("button");
		button.setPin(8);
		Actuator led = new Actuator();
		led.setName("led");
		led.setPin(12);

		idle = state("idle", led, SIGNAL.LOW);
		on = state("on", led, SIGNAL.HIGH);
		SignalTransition push = new SignalTransition();
		push.setNext(on);
		push.setCondition(new SensorCondition(button, SIGNAL.HIGH));
		idle.getTransitions().add(push);

		app = new App();
		app.setName("Timed");
		app.getBricks().add(button);
		app.getBricks().add(led);
		app.getStates().add(idle);
		app.getStates().add(on);
		app.setInitial(idle);
	}

	@Test
	public void appWithoutTimerHasNoTimeCode() {
		on.getTransitions().add(release());
		String code = generate();
		assertFalse(code, code.contains("stateEntryTime"));
	}

	@Test
	public void timerIsGeneratedWithTheDelayOfTheModel() {
		on.getTransitions().add(new TimeTransition(idle, 800));
		String code = generate();
		assertTrue(code, code.contains("unsigned long stateEntryTime = 0;"));
		assertTrue(code, code.contains("if( millis() - stateEntryTime >= 800 ) {"));

		((TimeTransition) on.getTransitions().get(0)).setDelay(2000);
		assertTrue(generate().contains("if( millis() - stateEntryTime >= 2000 ) {"));
	}

	@Test
	public void timerIsNonBlocking() {
		on.getTransitions().add(new TimeTransition(idle, 800));
		String code = generate();
		assertFalse(code, code.contains("delay("));
	}

	@Test
	public void entryTimeIsResetOnEveryStateChange() {
		on.getTransitions().add(new TimeTransition(idle, 800));
		String code = generate();
		String setup = code.substring(code.indexOf("void setup()"), code.indexOf("void loop()"));
		assertTrue(setup, setup.contains("stateEntryTime = millis();"));
		// once in the signal transition idle -> on, once in the timed transition on -> idle
		assertEquals(code, 2, count(code.substring(code.indexOf("void loop()")), "stateEntryTime = millis();"));
	}

	@Test
	public void stateMixingButtonsAndTimersGeneratesBalancedCode() {
		on.getTransitions().add(release());
		on.getTransitions().add(new TimeTransition(idle, 800));
		String code = generate();
		assertEquals(code, count(code, "{"), count(code, "}"));
		assertTrue(code, code.indexOf("digitalRead(8) == LOW") < code.indexOf(">= 800")); // declaration order kept
	}

	/************************
	 ** Conditional timers **
	 ************************/

	@Test
	public void conditionIsOnlyCheckedInsideTheTimeWindow() {
		on.getTransitions().add(new TimeTransition(idle, 800, new SensorCondition(button(), SIGNAL.HIGH), 500));
		on.getTransitions().add(new TimeTransition(idle, 1300));
		String code = generate();
		assertTrue(code, code.contains("if( millis() - stateEntryTime >= 800 && millis() - stateEntryTime < 1300 "
				+ "&& digitalRead(8) == HIGH && buttonBounceGuard ) {"));
		assertTrue(code, code.contains("if( millis() - stateEntryTime >= 1300 ) {")); // the fallback is a plain timer
		assertEquals(code, count(code, "{"), count(code, "}"));
	}

	@Test
	public void edgeReadOnlyByATimerIsDetected() {
		SignalTransition push = (SignalTransition) idle.getTransitions().get(0);
		push.setCondition(new SensorCondition(button(), SIGNAL.LOW));
		on.getTransitions().add(new TimeTransition(idle, 800, new EdgeCondition(button(), EDGE.RISING), 500));
		on.getTransitions().add(new TimeTransition(idle, 1300));
		String code = generate();
		assertTrue(code, code.contains("boolean buttonRising = false;"));
		assertTrue(code, code.contains("millis() - stateEntryTime < 1300 && buttonRising ) {"));
	}

	/*********
	 ** Not **
	 *********/

	@Test
	public void negatedLevelKeepsItsDebounceGuardOutsideTheNegation() {
		SignalTransition push = (SignalTransition) idle.getTransitions().get(0);
		push.setCondition(new NotCondition(new SensorCondition(button(), SIGNAL.LOW)));
		String code = generate();
		assertTrue(code, code.contains("buttonBounceGuard = millis() - buttonLastDebounceTime > debounce;"));
		assertTrue(code, code.contains("if( !(digitalRead(8) == LOW) && buttonBounceGuard) {"));
	}

	@Test
	public void negatedGroupIsParenthesized() {
		SignalTransition push = (SignalTransition) idle.getTransitions().get(0);
		push.setCondition(new NotCondition(new BinaryCondition(new SensorCondition(button(), SIGNAL.HIGH),
				LOGICAL.OR, new SensorCondition(button(), SIGNAL.LOW))));
		String code = generate();
		assertTrue(code, code.contains("if( !((digitalRead(8) == HIGH || digitalRead(8) == LOW)) && buttonBounceGuard) {"));
		assertEquals(code, count(code, "("), count(code, ")"));
	}

	@Test
	public void negationCanBeUsedInATimeWindow() {
		on.getTransitions().add(new TimeTransition(idle, 800,
				new NotCondition(new SensorCondition(button(), SIGNAL.HIGH)), 500));
		on.getTransitions().add(new TimeTransition(idle, 1300));
		String code = generate();
		assertTrue(code, code.contains("millis() - stateEntryTime < 1300 && !(digitalRead(8) == HIGH) && buttonBounceGuard ) {"));
	}

	/*************************
	 ** Configurable debounce **
	 *************************/

	@Test
	public void sensorWithoutDebounceUsesTheDefaultDelay() {
		String code = generate();
		assertTrue(code, code.contains("long debounce = 200;"));
		assertTrue(code, code.contains("buttonBounceGuard = millis() - buttonLastDebounceTime > debounce;"));
	}

	@Test
	public void debounceOfTheSensorIsUsedInItsGuard() {
		button().setDebounce(50);
		String code = generate();
		assertTrue(code, code.contains("buttonBounceGuard = millis() - buttonLastDebounceTime > 50;"));
		assertTrue(code, code.contains("if( digitalRead(8) == HIGH && buttonBounceGuard) {"));
	}

	@Test
	public void zeroDebounceRemovesTheGuard() {
		button().setDebounce(0);
		String code = generate();
		String loop = code.substring(code.indexOf("void loop()"));
		assertFalse(loop, loop.contains("buttonBounceGuard"));
		assertFalse(loop, loop.contains("buttonLastDebounceTime"));
		assertTrue(loop, loop.contains("if( digitalRead(8) == HIGH) {"));
	}

	@Test
	public void eachSensorOfAConditionKeepsItsOwnDelay() {
		Sensor door = new Sensor();
		door.setName("door");
		door.setPin(9);
		door.setDebounce(80);
		app.getBricks().add(door);
		button().setDebounce(20);
		SignalTransition t = (SignalTransition) idle.getTransitions().get(0);
		t.setCondition(new BinaryCondition(t.getCondition(), LOGICAL.AND, new SensorCondition(door, SIGNAL.HIGH)));
		String code = generate();
		assertTrue(code, code.contains("buttonBounceGuard = millis() - buttonLastDebounceTime > 20;"));
		assertTrue(code, code.contains("doorBounceGuard = millis() - doorLastDebounceTime > 80;"));
	}

	/*************
	 ** Helpers **
	 *************/

	private Sensor button() {
		return (Sensor) app.getBricks().get(0);
	}

	/** on -> idle when the button is released. */
	private SignalTransition release() {
		SignalTransition t = new SignalTransition();
		t.setNext(idle);
		t.setCondition(new SensorCondition((Sensor) app.getBricks().get(0), SIGNAL.LOW));
		return t;
	}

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

	private static NormalState state(String name, Actuator actuator, SIGNAL value) {
		NormalState s = new NormalState();
		s.setName(name);
		Action action = new Action();
		action.setActuator(actuator);
		action.setValue(value);
		s.getActions().add(action);
		return s;
	}
}
