package io.github.mosser.arduinoml.kernel.validation;

/**
 * A problem found while validating a model.
 * An ERROR makes the model not realizable on the board (no code must be generated),
 * a WARNING points at a suspicious but still realizable model.
 */
public class Diagnostic {

	public enum Severity { ERROR, WARNING }

	private final Severity severity;
	private final String message;

	public Diagnostic(Severity severity, String message) {
		this.severity = severity;
		this.message = message;
	}

	public Severity getSeverity() {
		return severity;
	}

	public String getMessage() {
		return message;
	}

	public boolean isError() {
		return severity == Severity.ERROR;
	}

	@Override
	public String toString() {
		return "[" + severity + "] " + message;
	}
}
