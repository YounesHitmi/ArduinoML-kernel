package main.groovy.groovuinoml.dsl;

import io.github.mosser.arduinoml.kernel.validation.Diagnostic;

import java.util.List;

/**
 * Raised by {@code export} when the model described by the script is not realizable on the board.
 * It carries every diagnostic (errors and warnings) found by the kernel validator.
 */
public class InvalidModelException extends RuntimeException {

	private final List<Diagnostic> diagnostics;

	public InvalidModelException(List<Diagnostic> diagnostics) {
		super("The model is not valid, no code generated");
		this.diagnostics = diagnostics;
	}

	public List<Diagnostic> getDiagnostics() {
		return diagnostics;
	}
}
