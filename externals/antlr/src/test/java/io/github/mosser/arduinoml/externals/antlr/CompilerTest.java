package io.github.mosser.arduinoml.externals.antlr;

import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import org.antlr.v4.runtime.CharStreams;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Checks the whole chain of the external DSL: syntax, name resolution, validation and generation.
 */
public class CompilerTest {

    private static Compiler.Result compile(String source) {
        return Compiler.compile(CharStreams.fromString(source));
    }

    private static Compiler.Result compileExample(String name) throws IOException {
        return Compiler.compile(CharStreams.fromPath(Paths.get("src/main/resources", name)));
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

    /**************
     ** Examples **
     **************/

    @Test
    public void examplesOfTheRepositoryCompile() throws IOException {
        for (String example : new String[] {"red_button.arduinoml", "dual_check_alarm.arduinoml", "xor.arduinoml"}) {
            Compiler.Result result = compileExample(example);
            assertTrue(example + ": " + result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        }
    }

    @Test
    public void syntaxErrorIsReportedWithItsPosition() throws IOException {
        Compiler.Result result = compileExample("syntax_error.arduinoml");
        assertFalse(result.succeeded());
        assertEquals(1, result.getErrors().size());
        assertTrue(result.getErrors().get(0), result.getErrors().get(0).startsWith("line 4:"));
    }

    /*************
     ** Grammar **
     *************/

    @Test
    public void grammarAcceptsUnderscoresAndShortNamesAndStatesWithoutAction() {
        Compiler.Result result = compile(
                "application my_app\n" +
                "sensor b : 8\n" +
                "actuator red_led : 12\n" +
                "-> idle_1 { b is HIGH => lit }\n" +
                "lit { red_led <= HIGH  b is LOW => idle_1 }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
    }

    @Test
    public void stateWithoutTransitionIsOnlyAWarning() {
        Compiler.Result result = compile(
                "application finalState\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  button is HIGH => done }\n" +
                "done { led <= HIGH }\n");
        assertTrue(result.succeeded());
        assertTrue(result.getDiagnostics().toString(), result.getDiagnostics().toString().contains("no outgoing transition"));
    }

    @Test
    public void invalidPinIsReportedByTheValidator() {
        assertError(compile(
                "application badPin\n" +
                "sensor button : 42\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  button is HIGH => off }\n"), "pin 42");
    }

    /*********************
     ** Name resolution **
     *********************/

    @Test
    public void unknownActuatorIsReportedWithItsName() {
        Compiler.Result result = compile(
                "application typo\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off {\n" +
                "  ledd <= LOW\n" +
                "  button is HIGH => off\n" +
                "}\n");
        assertError(result, "line 5:2 unknown actuator 'ledd'");
    }

    @Test
    public void unknownSensorAndUnknownStateAreAllReported() {
        Compiler.Result result = compile(
                "application typos\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  buton is HIGH => onn }\n");
        assertEquals(result.getErrors().toString(), 2, result.getErrors().size());
        assertError(result, "unknown sensor 'buton'");
        assertError(result, "unknown state 'onn'");
    }

    @Test
    public void sensorCannotBeSetAndActuatorCannotBeRead() {
        Compiler.Result result = compile(
                "application wrongKind\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off { button <= LOW  led is HIGH => off }\n");
        assertError(result, "'button' is a sensor");
        assertError(result, "'led' is an actuator");
    }

    @Test
    public void onlyOneInitialStateIsAllowed() {
        assertError(compile(
                "application twoInitials\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  button is HIGH => on }\n" +
                "-> on { led <= HIGH  button is HIGH => off }\n"), "only one initial state");
    }

    @Test
    public void missingInitialStateIsReported() {
        assertError(compile(
                "application noInitial\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "off { led <= LOW  button is HIGH => off }\n"), "no initial state");
    }

    /****************
     ** Validation **
     ****************/

    @Test
    public void validationErrorPreventsGeneration() {
        assertError(compile(
                "application samePin\n" +
                "sensor button : 12\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  button is HIGH => off }\n"), "Pin 12 is used by both");
    }
}
