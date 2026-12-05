package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.Sensor;

import java.util.ArrayList;
import java.util.List;

/**
 * Leaf condition on an edge event: "sensor has just changed" (written 'button pressed' in the DSLs).
 *
 * A SensorCondition tests a level ("the button is pushed"): it holds at every iteration of loop() as long as the
 * button is held. An EdgeCondition tests an event ("the button has just been pushed"): it holds during a single
 * iteration of loop(), the one where the (debounced) value of the sensor changes. Holding the button therefore
 * triggers the transition only once.
 */
public class EdgeCondition extends Condition {

	private Sensor sensor;
	private EDGE edge;

	public EdgeCondition() { }

	public EdgeCondition(Sensor sensor, EDGE edge) {
		this.sensor = sensor;
		this.edge = edge;
	}

	public Sensor getSensor() {
		return sensor;
	}

	public void setSensor(Sensor sensor) {
		this.sensor = sensor;
	}

	public EDGE getEdge() {
		return edge;
	}

	public void setEdge(EDGE edge) {
		this.edge = edge;
	}

	@Override
	public List<Sensor> getSensors() {
		List<Sensor> result = new ArrayList<Sensor>();
		result.add(sensor);
		return result;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
