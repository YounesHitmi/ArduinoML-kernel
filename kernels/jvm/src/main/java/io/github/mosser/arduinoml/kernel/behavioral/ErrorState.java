package io.github.mosser.arduinoml.kernel.behavioral;

/**
 * Error state (exception throwing extension, grammar rule 'errorState'): a state associated to a numerical
 * error code. While the system is in this state, the error LED of the application (see App#getErrorLed) blinks
 * as many times as the error code, then stays off for a while, and so on.
 *
 * It is a State, so that it can be the target of transitions and own actions (e.g. switching a buzzer off).
 * Abstract, as in the grammar ("errorState : fatalError | recoverableError"):
 * - a FatalErrorState is a sink, it has no transition at all (only a reset of the board leaves it);
 * - a RecoverableErrorState owns transitions, to recover (back to a normal state) or to get worse (another error).
 */
public abstract class ErrorState extends State {

	private int errorCode;

	protected ErrorState() { }

	protected ErrorState(String name, int errorCode) {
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
}
