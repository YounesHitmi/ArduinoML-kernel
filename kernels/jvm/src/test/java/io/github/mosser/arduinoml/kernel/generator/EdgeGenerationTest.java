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
 * Code generation of edge events.
 * Model: the state-based alarm (scenario 3) with edges: off --button pressed--> on --button pressed--> off.
 */
public class EdgeGenerationTest {

	private App app;
	private Sensor button, door;
	private NormalState off, on;

	@Before
	public void buildModel() {
		button = sensor("button", 8);
		door = sensor("door", 9);
		Actuator led = new Actuator();
		led.setName("led");
		led.setPin(11);

		off = state("off", led, SIGNAL.LOW);
		on = state("on", led, SIGNAL.HIGH);
		off.getTransitions().add(signal(on, new EdgeCondition(button, EDGE.RISING)));
		on.getTransitions().add(signal(off, new EdgeCondition(button, EDGE.RISING)));

		app = new App();
		app.setName("StateBasedAlarmEdges");
		app.getBricks().add(button);
		app.getBricks().add(led);
		app.getStates().add(off);
		app.getStates().add(on);
		app.setInitial(off);
	}

	@Test
	public void appWithoutEdgeHasNoEdgeCode() {
		off.getTransitions().set(0, signal(on, new SensorCondition(button, SIGNAL.HIGH)));
		on.getTransitions().set(0, signal(off, new SensorCondition(button, SIGNAL.LOW)));
		String code = generate();
		assertFalse(code, code.contains("edgeDebounce"));
		assertFalse(code, code.contains("Rising"));
		assertFalse(code, code.contains("buttonState"));
	}

	@Test
	public void edgeTransitionTestsTheEdgeComputedInThisIteration() {
		String code = generate();
		assertTrue(code, code.contains("if( buttonRising) {"));
		String loop = code.substring(code.indexOf("void loop()"));
		// the sensor is read and its edges computed once, before the switch, whatever the current state
		assertTrue(loop, loop.indexOf("int buttonReading = digitalRead(8);") < loop.indexOf("switch(currentState)"));
		assertEquals(loop, 1, count(loop, "digitalRead(8)"));
		assertTrue(loop, loop.contains("boolean buttonRising = false;"));
	}

	@Test
	public void edgesAreDebouncedByStability() {
		String code = generate();
		assertTrue(code, code.contains("long edgeDebounce = " + ToWiring.EDGE_DEBOUNCE_MS + ";"));
		assertTrue(code, code.contains("if (millis() - buttonLastChange >= edgeDebounce && buttonReading != buttonState) {"));
	}

	@Test
	public void edgeSensorIsNotGuardedByTheLevelDebounce() {
		// the 200 ms guard would lose a second push made less than 200 ms after the first one
		String loop = loop(generate());
		assertFalse(loop, loop.contains("buttonBounceGuard"));
		assertFalse(loop, loop.contains("buttonLastDebounceTime = millis();"));
	}

	@Test
	public void valueAtPowerUpIsNotAnEdge() {
		String code = generate();
		String setup = code.substring(code.indexOf("void setup()"), code.indexOf("void loop()"));
		assertTrue(setup, setup.contains("buttonState = digitalRead(8);"));
		assertTrue(setup, setup.contains("buttonLastReading = buttonState;"));
	}

	@Test
	public void releasedIsTheFallingEdge() {
		on.getTransitions().set(0, signal(off, new EdgeCondition(button, EDGE.FALLING)));
		assertTrue(generate().contains("if( buttonFalling) {"));
	}

	@Test
	public void edgeAndLevelCanBeCombined() {
		app.getBricks().add(door);
		off.getTransitions().set(0, signal(on, new BinaryCondition(
				new EdgeCondition(button, EDGE.RISING), LOGICAL.AND, new SensorCondition(door, SIGNAL.HIGH))));
		String code = generate();
		String loop = loop(code);
		assertTrue(code, code.contains("if( (buttonRising && digitalRead(9) == HIGH) && doorBounceGuard) {"));
		assertTrue(loop, loop.contains("doorLastDebounceTime = millis();")); // the level sensor keeps its guard
		assertFalse(loop, loop.contains("buttonBounceGuard"));
		assertFalse(code, code.contains("doorState")); // only the sensors read on an edge are sampled
		assertEquals(code, count(code, "{"), count(code, "}"));
	}

	/*************
	 ** Helpers **
	 *************/

	private String generate() {
		ToWiring generator = new ToWiring();
		app.accept(generator);
		return generator.getResult().toString();
	}

	private static String loop(String code) {
		return code.substring(code.indexOf("void loop()"));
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

	private static SignalTransition signal(State next, Condition condition) {
		SignalTransition t = new SignalTransition();
		t.setNext(next);
		t.setCondition(condition);
		return t;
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
