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
 * Validation rules of edge events, checked on variants of a valid model:
 * off --b1 pressed--> on --b1 pressed--> off (scenario 3 with edges), with a second button b2.
 */
public class EdgeValidationTest {

	private App app;
	private Sensor b1, b2;
	private NormalState off, on;

	@Before
	public void buildValidModel() {
		b1 = sensor("b1", 8);
		b2 = sensor("b2", 9);
		Actuator led = new Actuator();
		led.setName("led");
		led.setPin(11);

		off = state("off", led, SIGNAL.LOW);
		on = state("on", led, SIGNAL.HIGH);
		off.getTransitions().add(signal(on, new EdgeCondition(b1, EDGE.RISING)));
		on.getTransitions().add(signal(off, new BinaryCondition(
				new EdgeCondition(b1, EDGE.RISING), LOGICAL.OR, new EdgeCondition(b2, EDGE.RISING))));

		app = new App();
		app.setName("Edges");
		app.getBricks().add(b1);
		app.getBricks().add(b2);
		app.getBricks().add(led);
		app.getStates().add(off);
		app.getStates().add(on);
		app.setInitial(off);
	}

	@Test
	public void validModelHasNoDiagnostic() {
		// also checks that a sensor read only on edges is not reported as unused
		assertTrue(ModelValidator.validate(app).toString(), ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void pressedAndReleasedAtOnceIsAnError() {
		off.getTransitions().set(0, signal(on, new BinaryCondition(
				new EdgeCondition(b1, EDGE.RISING), LOGICAL.AND, new EdgeCondition(b1, EDGE.FALLING))));
		assertDiagnostic(Severity.ERROR, "'b1' to be pressed and released at the same time");
	}

	@Test
	public void edgesOfTwoSensorsAtOnceIsAWarning() {
		off.getTransitions().set(0, signal(on, new BinaryCondition(
				new EdgeCondition(b1, EDGE.RISING), LOGICAL.AND, new EdgeCondition(b2, EDGE.RISING))));
		assertDiagnostic(Severity.WARNING, "edges of 'b1' and 'b2' at the same time");
	}

	@Test
	public void edgeAndLevelAtOnceIsFine() {
		off.getTransitions().set(0, signal(on, new BinaryCondition(
				new EdgeCondition(b1, EDGE.RISING), LOGICAL.AND, new SensorCondition(b2, SIGNAL.HIGH))));
		assertTrue(ModelValidator.validate(app).isEmpty());
	}

	@Test
	public void edgesInAnAndNestedInAnOrAreChecked() {
		// (b1 pressed and b2 pressed) or b2 is LOW: the 'and' group still requires two simultaneous edges
		off.getTransitions().set(0, signal(on, new BinaryCondition(
				new BinaryCondition(new EdgeCondition(b1, EDGE.RISING), LOGICAL.AND, new EdgeCondition(b2, EDGE.RISING)),
				LOGICAL.OR, new SensorCondition(b2, SIGNAL.LOW))));
		assertDiagnostic(Severity.WARNING, "edges of 'b1' and 'b2' at the same time");
	}

	@Test
	public void longAndGroupIsReportedOnce() {
		// b1 pressed and b2 pressed and b2 is HIGH: one group of 'and', hence one warning
		off.getTransitions().set(0, signal(on, new BinaryCondition(
				new BinaryCondition(new EdgeCondition(b1, EDGE.RISING), LOGICAL.AND, new EdgeCondition(b2, EDGE.RISING)),
				LOGICAL.AND, new SensorCondition(b2, SIGNAL.HIGH))));
		assertEquals(ModelValidator.validate(app).toString(), 1, ModelValidator.validate(app).size());
	}

	@Test
	public void edgeOnAnUndeclaredSensorIsAnError() {
		off.getTransitions().set(0, signal(on, new EdgeCondition(sensor("ghost", 10), EDGE.RISING)));
		assertDiagnostic(Severity.ERROR, "sensor 'ghost', which is not declared");
	}

	@Test
	public void edgeConditionWithoutEdgeIsAnError() {
		off.getTransitions().set(0, signal(on, new EdgeCondition(b1, null)));
		assertDiagnostic(Severity.ERROR, "has no edge");
	}

	@Test
	public void generatedConstantIsReserved() {
		on.setName("edgeDebounce");
		assertDiagnostic(Severity.ERROR, "'edgeDebounce' is reserved");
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
