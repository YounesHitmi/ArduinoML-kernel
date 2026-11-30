package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.generator.ToWiring;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.SIGNAL;
import io.github.mosser.arduinoml.kernel.structural.Sensor;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

/**
 * Scenario 2 (dual-check alarm), checked at the model level:
 * the buzzer sounds if and only if both buttons are pushed; releasing one of them stops it.
 */
public class ConditionTest {

	private Sensor button1;
	private Sensor button2;
	private NormalState idle;
	private NormalState alarm;
	private SignalTransition idle2alarm;
	private SignalTransition alarm2idle;
	private App app;

	@Before
	public void buildDualCheckAlarm() {
		button1 = sensor("button1", 8);
		button2 = sensor("button2", 9);
		Actuator buzzer = new Actuator();
		buzzer.setName("buzzer");
		buzzer.setPin(12);

		idle = state("idle", buzzer, SIGNAL.LOW);
		alarm = state("alarm", buzzer, SIGNAL.HIGH);

		idle2alarm = new SignalTransition();
		idle2alarm.setNext(alarm);
		idle2alarm.setCondition(new BinaryCondition(
				new SensorCondition(button1, SIGNAL.HIGH), LOGICAL.AND, new SensorCondition(button2, SIGNAL.HIGH)));
		idle.getTransitions().add(idle2alarm);

		alarm2idle = new SignalTransition();
		alarm2idle.setNext(idle);
		alarm2idle.setCondition(new BinaryCondition(
				new SensorCondition(button1, SIGNAL.LOW), LOGICAL.OR, new SensorCondition(button2, SIGNAL.LOW)));
		alarm.getTransitions().add(alarm2idle);

		app = new App();
		app.setName("DualCheckAlarm");
		app.setBricks(Arrays.asList(button1, button2, buzzer));
		app.setStates(Arrays.asList(idle, alarm));
		app.setInitial(idle);
	}

	@Test
	public void atomicConditionReadsOneSensor() {
		SensorCondition atomic = new SensorCondition(button1, SIGNAL.HIGH);
		assertSame(button1, atomic.getSensor());
		assertEquals(SIGNAL.HIGH, atomic.getValue());
		assertEquals(Arrays.asList(button1), atomic.getSensors());
	}

	@Test
	public void compositeConditionCombinesBothButtons() {
		BinaryCondition both = (BinaryCondition) idle2alarm.getCondition();
		assertEquals(LOGICAL.AND, both.getOperator());
		assertSensorIs(both.getLeft(), button1, SIGNAL.HIGH);
		assertSensorIs(both.getRight(), button2, SIGNAL.HIGH);

		BinaryCondition oneReleased = (BinaryCondition) alarm2idle.getCondition();
		assertEquals(LOGICAL.OR, oneReleased.getOperator());
		assertSensorIs(oneReleased.getLeft(), button1, SIGNAL.LOW);
		assertSensorIs(oneReleased.getRight(), button2, SIGNAL.LOW);
	}

	@Test
	public void sensorsOfNestedConditionsAreListedOnce() {
		// (button1 HIGH and button2 LOW) or (button1 LOW and button2 HIGH)
		Condition xor = new BinaryCondition(
				new BinaryCondition(new SensorCondition(button1, SIGNAL.HIGH), LOGICAL.AND, new SensorCondition(button2, SIGNAL.LOW)),
				LOGICAL.OR,
				new BinaryCondition(new SensorCondition(button1, SIGNAL.LOW), LOGICAL.AND, new SensorCondition(button2, SIGNAL.HIGH)));
		assertEquals(Arrays.asList(button1, button2), xor.getSensors());
	}

	@Test
	public void transitionsLinkTheTwoStates() {
		assertSame(idle, app.getInitial());
		assertSame(alarm, idle.getTransitions().get(0).getNext());
		assertSame(idle, alarm.getTransitions().get(0).getNext());
	}

	@Test
	public void generatedCodeChecksBothButtons() {
		ToWiring generator = new ToWiring();
		app.accept(generator);
		String code = generator.getResult().toString();
		assertTrue(code.contains("if( (digitalRead(8) == HIGH && digitalRead(9) == HIGH) && button1BounceGuard && button2BounceGuard) {"));
		assertTrue(code.contains("if( (digitalRead(8) == LOW || digitalRead(9) == LOW) && button1BounceGuard && button2BounceGuard) {"));
	}

	private static void assertSensorIs(Condition condition, Sensor sensor, SIGNAL value) {
		assertTrue(condition instanceof SensorCondition);
		assertSame(sensor, ((SensorCondition) condition).getSensor());
		assertEquals(value, ((SensorCondition) condition).getValue());
	}

	private static Sensor sensor(String name, int pin) {
		Sensor sensor = new Sensor();
		sensor.setName(name);
		sensor.setPin(pin);
		return sensor;
	}

	private static NormalState state(String name, Actuator actuator, SIGNAL value) {
		Action action = new Action();
		action.setActuator(actuator);
		action.setValue(value);
		NormalState state = new NormalState();
		state.setName(name);
		state.setActions(Arrays.asList(action));
		return state;
	}
}
