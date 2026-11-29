package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;
import io.github.mosser.arduinoml.kernel.structural.Sensor;

import java.util.ArrayList;
import java.util.List;

/**
 * Composite condition: "left AND right" or "left OR right".
 * As left and right are conditions, binary conditions can be nested to form a tree.
 */
public class BinaryCondition extends Condition {

	private LOGICAL operator;
	private Condition left;
	private Condition right;

	public BinaryCondition() { }

	public BinaryCondition(Condition left, LOGICAL operator, Condition right) {
		this.left = left;
		this.operator = operator;
		this.right = right;
	}

	public LOGICAL getOperator() {
		return operator;
	}

	public void setOperator(LOGICAL operator) {
		this.operator = operator;
	}

	public Condition getLeft() {
		return left;
	}

	public void setLeft(Condition left) {
		this.left = left;
	}

	public Condition getRight() {
		return right;
	}

	public void setRight(Condition right) {
		this.right = right;
	}

	@Override
	public List<Sensor> getSensors() {
		List<Sensor> result = new ArrayList<Sensor>(left.getSensors());
		for (Sensor s : right.getSensors()) {
			if (!result.contains(s)) {
				result.add(s);
			}
		}
		return result;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
