package main.groovy.groovuinoml.main;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import main.groovy.groovuinoml.dsl.GroovuinoMLDSL;
import main.groovy.groovuinoml.dsl.GroovuinoMLModel;
import main.groovy.groovuinoml.dsl.InvalidModelException;

/**
 * Command line of the embedded DSL.
 *
 *   GroovuinoML <script.groovy> [output.ino]
 *
 * The script is run, its model is validated when it calls {@code export}, then the code is generated.
 * Without an output file, the code is printed on the standard output.
 * Messages (errors, warnings) always go to the standard error, so that they never end up in the code.
 * Exit status: 0 if the code was generated, 1 otherwise.
 *
 * "We've Got A Groovy Thing Goin'"!
 *
 * @author Thomas Moreau
 */
public class GroovuinoML {
	public static void main(String[] args) {
		if (args.length < 1 || args.length > 2) {
			System.err.println("Usage: GroovuinoML <script.groovy> [output.ino]");
			System.exit(1);
		}
		File script = new File(args[0]);
		String name = script.getName();
		if (!script.isFile()) {
			System.err.println(name + ": error: file not found (" + script.getAbsolutePath() + ")");
			System.exit(1);
		}

		GroovuinoMLDSL dsl = new GroovuinoMLDSL();
		try {
			dsl.eval(script);
		} catch (InvalidModelException e) {
			printDiagnostics(name, e.getDiagnostics());
			System.err.println(name + ": no code generated.");
			System.exit(1);
		} catch (Exception e) {
			// unknown identifiers, wrong signals, Groovy syntax errors...
			System.err.println(name + ": error: " + e.getMessage());
			System.err.println(name + ": no code generated.");
			System.exit(1);
		}

		GroovuinoMLModel model = dsl.getModel();
		printDiagnostics(name, model.getDiagnostics());
		String code = model.getGeneratedCode();
		if (code == null) {
			System.err.println(name + ": error: the script never calls export \"<application name>\", no code generated.");
			System.exit(1);
		}

		if (args.length == 2) {
			Path output = new File(args[1]).toPath().toAbsolutePath();
			try {
				if (output.getParent() != null) {
					Files.createDirectories(output.getParent());
				}
				Files.write(output, code.getBytes(StandardCharsets.UTF_8));
			} catch (IOException e) {
				System.err.println("Cannot write " + output + ": " + e.getMessage());
				System.exit(1);
			}
			System.err.println(name + ": code generated in " + output);
		} else {
			System.out.println(code);
		}
	}

	private static void printDiagnostics(String name, Iterable<Diagnostic> diagnostics) {
		for (Diagnostic d : diagnostics) {
			System.err.println(name + ": " + (d.isError() ? "error: " : "warning: ") + d.getMessage());
		}
	}
}
