import io.github.mosser.arduinoml.externals.antlr.Compiler;
import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import org.antlr.v4.runtime.CharStreams;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Command line of the external DSL.
 *
 *   Main <input.arduinoml> [output.ino]
 *
 * Without an output file, the code is printed on the standard output.
 * Messages (errors, warnings) always go to the standard error, so that they never end up in the code.
 * Exit status: 0 if the code was generated, 1 otherwise.
 */
public class Main {

    public static void main(String[] args) {
        if (args.length < 1 || args.length > 2) {
            System.err.println("Usage: Main <input.arduinoml> [output.ino]");
            System.exit(1);
        }
        Path input = Paths.get(new File(args[0]).toURI());
        String fileName = input.getFileName().toString();

        Compiler.Result result;
        try {
            result = Compiler.compile(CharStreams.fromPath(input));
        } catch (IOException e) {
            System.err.println("Cannot read " + input + ": " + e.getMessage());
            System.exit(1);
            return;
        }

        for (String error : result.getErrors()) {
            System.err.println(fileName + ": error: " + error);
        }
        for (Diagnostic diagnostic : result.getDiagnostics()) {
            System.err.println(fileName + ": " + (diagnostic.isError() ? "error: " : "warning: ") + diagnostic.getMessage());
        }
        if (!result.succeeded()) {
            System.err.println(fileName + ": no code generated.");
            System.exit(1);
        }

        if (args.length == 2) {
            Path output = Paths.get(new File(args[1]).toURI());
            try {
                if (output.getParent() != null) {
                    Files.createDirectories(output.getParent());
                }
                Files.write(output, result.getCode().getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                System.err.println("Cannot write " + output + ": " + e.getMessage());
                System.exit(1);
            }
            System.err.println(fileName + ": code generated in " + output);
        } else {
            System.out.println(result.getCode());
        }
    }
}
