package io.github.mosser.arduinoml.kernel.samples;

import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.generator.ToWiring;
import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.*;

import java.util.Arrays;

/**
 * Dual-check alarm: the buzzer sounds if and only if both buttons are pushed at the same time.
 * Releasing at least one of the buttons stops the sound.
 */
public class DualCheckAlarm {

	public static void main(String[] args) {

		// Declaring elementary bricks
		Sensor button1 = new Sensor();
		button1.setName("button1");
		button1.setPin(8);

		Sensor button2 = new Sensor();
		button2.setName("button2");
		button2.setPin(9);

		Actuator buzzer = new Actuator();
		buzzer.setName("buzzer");
		buzzer.setPin(12);

		// Declaring states
		NormalState idle = new NormalState();
		idle.setName("idle");

		NormalState alarm = new NormalState();
		alarm.setName("alarm");

		// Creating actions
		Action buzzerOff = new Action();
		buzzerOff.setActuator(buzzer);
		buzzerOff.setValue(SIGNAL.LOW);

		Action buzzerOn = new Action();
		buzzerOn.setActuator(buzzer);
		buzzerOn.setValue(SIGNAL.HIGH);

		idle.setActions(Arrays.asList(buzzerOff));
		alarm.setActions(Arrays.asList(buzzerOn));

		// Creating transitions
		// idle -> alarm when button1 is HIGH and button2 is HIGH
		SignalTransition idle2alarm = new SignalTransition();
		idle2alarm.setNext(alarm);
		idle2alarm.setCondition(new BinaryCondition(
				new SensorCondition(button1, SIGNAL.HIGH),
				LOGICAL.AND,
				new SensorCondition(button2, SIGNAL.HIGH)));

		// alarm -> idle when button1 is LOW or button2 is LOW
		SignalTransition alarm2idle = new SignalTransition();
		alarm2idle.setNext(idle);
		alarm2idle.setCondition(new BinaryCondition(
				new SensorCondition(button1, SIGNAL.LOW),
				LOGICAL.OR,
				new SensorCondition(button2, SIGNAL.LOW)));

		idle.getTransitions().add(idle2alarm);
		alarm.getTransitions().add(alarm2idle);

		// Building the App
		App app = new App();
		app.setName("DualCheckAlarm");
		app.setBricks(Arrays.asList(button1, button2, buzzer));
		app.setStates(Arrays.asList(idle, alarm));
		app.setInitial(idle);

		// Generating Code
		Visitor codeGenerator = new ToWiring();
		app.accept(codeGenerator);

		// Printing the generated code on the console
		System.out.println(codeGenerator.getResult());
	}

}
