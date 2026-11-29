package io.github.mosser.arduinoml.externals.antlr;

import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import org.antlr.v4.runtime.CharStreams;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Exception throwing extension in the external DSL: syntax, name resolution, validation and generation.
 */
public class ExceptionThrowingTest {

    private static final String BRICKS =
            "sensor button : 8\n" +
            "actuator led : 11\n" +
            "actuator red : 12 signals errors\n";

    private static Compiler.Result compile(String source) {
        return Compiler.compile(CharStreams.fromString(source));
    }

    private static void assertError(Compiler.Result result, String fragment) {
        assertFalse("no code must be generated", result.succeeded());
        for (String e : result.getErrors()) {
            if (e.contains(fragment)) { return; }
        }
        for (Diagnostic d : result.getDiagnostics()) {
            if (d.isError() && d.getMessage().contains(fragment)) { return; }
        }
        fail("Expected an error containing \"" + fragment + "\" but got " + result.getErrors() + " " + result.getDiagnostics());
    }

    @Test
    public void acceptanceScenarioCompilesWithoutWarning() throws IOException {
        Compiler.Result result = Compiler.compile(CharStreams.fromPath(Paths.get("src/main/resources", "double_door.arduinoml")));
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        assertTrue(result.getDiagnostics().toString(), result.getDiagnostics().isEmpty());
        String code = result.getCode();
        assertTrue(code, code.contains("enum STATE {closed, opened, violation};"));
        assertTrue(code, code.contains("blinkErrorCode(12, 3);"));
        assertTrue(code, code.contains("pinMode(12, OUTPUT); // redLed [Actuator]"));
    }

    @Test
    public void errorStateWithoutBlockAndWithBlock() {
        Compiler.Result result = compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 2\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());

        result = compile("application e\n" + BRICKS +
                "-> idle { led <= HIGH  button is HIGH => failed }\n" +
                "error failed code 2 { led <= LOW }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        String failedCase = result.getCode().substring(result.getCode().indexOf("case failed:"));
        assertTrue(failedCase, failedCase.contains("digitalWrite(11,LOW);"));
    }

    @Test
    public void errorStateCanBeUsedBeforeBeingDeclared() {
        Compiler.Result result = compile("application e\n" + BRICKS +
                "error failed code 1\n" +
                "-> idle { led <= LOW  button is HIGH => failed }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
    }

    @Test
    public void transitionOutOfAnErrorStateIsASyntaxError() {
        Compiler.Result result = compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 1 { button is LOW => idle }\n");
        assertFalse(result.succeeded());
        assertTrue(result.getErrors().toString(), result.getErrors().get(0).startsWith("line 6:"));
    }

    @Test
    public void errorStateCannotBeInitial() {
        Compiler.Result result = compile("application e\n" + BRICKS +
                "-> error failed code 1\n");
        assertFalse(result.succeeded());
    }

    @Test
    public void errorStatesNeedAnErrorLed() {
        assertError(compile("application e\n" +
                "sensor button : 8\n" +
                "actuator led : 11\n" +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 1\n"), "no error LED");
    }

    @Test
    public void onlyOneErrorLed() {
        assertError(compile("application e\n" + BRICKS +
                "actuator red2 : 13 signals errors\n" +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 1\n"), "line 5:19 'red2' signals errors, but 'red' already does");
    }

    @Test
    public void nullCodeIsReportedByTheValidator() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 0\n"), "has the code 0");
    }

    @Test
    public void tooLargeCodeIsReported() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 99999999999\n"), "error code '99999999999' is too large");
    }

    @Test
    public void errorStateCannotSetTheErrorLed() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 1 { red <= HIGH }\n"), "sets the error LED 'red'");
    }

    @Test
    public void unknownActuatorInAnErrorStateIsReported() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "error failed code 1 { buzzer <= LOW }\n"), "unknown actuator 'buzzer'");
    }
}
