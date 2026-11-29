package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

/**
 * Error state (exception throwing extension): a sink state associated to a numerical error code.
 * While the system is in this state, the error LED of the application (see App#getErrorLed) blinks
 * as many times as the error code, then stays off for a while, and so on.
 *
 * It is a State, so that it can be the target of transitions and own actions (e.g. switching a buzzer off),
 * but it must not have any outgoing transition (checked by the validator).
 */
public class ErrorState extends State {

	private int errorCode;

	public ErrorState() { }

	public ErrorState(String name, int errorCode) {
		setName(name);
		this.errorCode = errorCode;
	}

	/** @return the error code, i.e. the number of blinks of the error LED in each period */
	public int getErrorCode() {
		return errorCode;
	}

	public void setErrorCode(int errorCode) {
		this.errorCode = errorCode;
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
