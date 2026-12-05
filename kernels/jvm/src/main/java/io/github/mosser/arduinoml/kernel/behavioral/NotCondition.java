package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.Sensor;

import java.util.List;

/**
 * Composite condition: "not operand", the only unary node.
 * The operand can be any condition on levels, including another negation. It cannot contain an edge event: an edge
 * holds during a single iteration of loop(), so its negation would hold almost all the time (see ModelValidator).
 */
public class NotCondition extends Condition {

	private Condition operand;

	public NotCondition() { }

	public NotCondition(Condition operand) {
		this.operand = operand;
	}

	public Condition getOperand() {
		return operand;
	}

	public void setOperand(Condition operand) {
		this.operand = operand;
	}

	@Override
	public List<Sensor> getSensors() {
		return operand.getSensors();
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
