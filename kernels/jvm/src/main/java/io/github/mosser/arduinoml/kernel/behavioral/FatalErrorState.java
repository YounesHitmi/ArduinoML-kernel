package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.generator.Visitor;

/**
 * Fatal error (grammar rule 'fatalError', written 'error <name> code <n>'): a sink. The system stays in it, the error
 * LED blinking the code, until the board is reset. Being a sink is guaranteed by the type: it has no transition.
 */
public class FatalErrorState extends ErrorState {

	public FatalErrorState() { }

	public FatalErrorState(String name, int errorCode) {
		super(name, errorCode);
	}

	@Override
	public void accept(Visitor visitor) {
		visitor.visit(this);
	}
}
