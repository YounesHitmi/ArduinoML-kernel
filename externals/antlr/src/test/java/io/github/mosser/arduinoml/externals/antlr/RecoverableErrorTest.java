package io.github.mosser.arduinoml.externals.antlr;

import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import org.antlr.v4.runtime.CharStreams;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Recoverable errors (exception throwing extension) in the external DSL: syntax, name resolution, validation
 * and generation. The fatal errors keep their syntax and meaning (see ExceptionThrowingTest).
 */
public class RecoverableErrorTest {

    private static final String BRICKS =
            "sensor button : 8\n" +
            "actuator led : 11\n" +
            "actuator red : 12 signals errors\n";

    private static Compiler.Result compile(String source) {
        return Compiler.compile(CharStreams.fromString(source));
    }

    private static void assertSucceeds(Compiler.Result result) {
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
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

    private static String caseOf(String code, String state) {
        String rest = code.substring(code.indexOf("case " + state + ":"));
        int next = rest.indexOf("\t\tcase ", 1);
        return next < 0 ? rest : rest.substring(0, next);
    }

    @Test
    public void acceptanceScenarioCompilesWithoutWarning() throws IOException {
        Compiler.Result result = Compiler.compile(CharStreams.fromPath(Paths.get("src/main/resources", "airlock.arduinoml")));
        assertSucceeds(result);
        assertTrue(result.getDiagnostics().toString(), result.getDiagnostics().isEmpty());
        String code = result.getCode();
        assertTrue(code, code.contains("enum STATE {closed, opened, leftOpen, violation};"));
        String leftOpen = caseOf(code, "leftOpen");
        assertTrue(leftOpen, leftOpen.contains("blinkErrorCode(12, 2);"));
        assertTrue(leftOpen, leftOpen.contains("currentState = violation;"));
        assertTrue(leftOpen, leftOpen.contains("currentState = closed;"));
        assertTrue(leftOpen, leftOpen.contains("digitalWrite(12,LOW); // leaving the error"));
        assertFalse(caseOf(code, "violation").contains("currentState ="));
    }

    @Test
    public void recoverableErrorWithAndWithoutActions() {
        assertSucceeds(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "recoverable error failed code 2 { button is LOW => idle }\n"));
        Compiler.Result result = compile("application e\n" + BRICKS +
                "-> idle { led <= HIGH  button is HIGH => failed }\n" +
                "recoverable error failed code 2 { led <= LOW  after 5 s => idle }\n");
        assertSucceeds(result);
        String failed = caseOf(result.getCode(), "failed");
        assertTrue(failed, failed.contains("digitalWrite(11,LOW);"));
        assertTrue(failed, failed.contains("if( millis() - stateEntryTime >= 5000 ) {"));
    }

    @Test
    public void recoverableErrorCanGetWorse() {
        assertSucceeds(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => warning }\n" +
                "recoverable error warning code 1 { button is LOW => idle  after 10 s => failed }\n" +
                "error failed code 2\n"));
    }

    @Test
    public void recoverableErrorCanBeUsedBeforeBeingDeclared() {
        assertSucceeds(compile("application e\n" + BRICKS +
                "recoverable error failed code 1 { button is LOW => idle }\n" +
                "-> idle { led <= LOW  button is HIGH => failed }\n"));
    }

    @Test
    public void recoverableErrorWithoutTransitionIsASyntaxError() {
        Compiler.Result result = compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "recoverable error failed code 1 { led <= LOW }\n");
        assertFalse(result.succeeded());
        assertTrue(result.getErrors().toString(), result.getErrors().get(0).startsWith("line 6:"));
    }

    @Test
    public void recoverableErrorCannotBeInitial() {
        assertFalse(compile("application e\n" + BRICKS +
                "-> recoverable error failed code 1 { button is LOW => failed }\n").succeeded());
    }

    @Test
    public void recoverableErrorThatNeverLeadsBackIsReported() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => warning }\n" +
                "recoverable error warning code 1 { after 10 s => failed }\n" +
                "error failed code 2\n"), "Recoverable error state 'warning' never leads back to a normal state");
    }

    @Test
    public void unknownTargetOfARecoverableErrorIsReported() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "recoverable error failed code 1 { button is LOW => ghost }\n"), "line 6:51 unknown state 'ghost'");
    }

    @Test
    public void unknownSensorInARecoverableErrorIsReported() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "recoverable error failed code 1 { key is LOW => idle }\n"), "unknown sensor 'key'");
    }

    @Test
    public void recoverableErrorCannotSetTheErrorLed() {
        assertError(compile("application e\n" + BRICKS +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "recoverable error failed code 1 { red <= LOW  button is LOW => idle }\n"), "sets the error LED 'red'");
    }

    @Test
    public void recoverableErrorsNeedAnErrorLed() {
        assertError(compile("application e\n" +
                "sensor button : 8\n" +
                "actuator led : 11\n" +
                "-> idle { led <= LOW  button is HIGH => failed }\n" +
                "recoverable error failed code 1 { button is LOW => idle }\n"), "no error LED");
    }
}
