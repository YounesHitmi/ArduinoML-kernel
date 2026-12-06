package io.github.mosser.arduinoml.externals.antlr;

import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import org.antlr.v4.runtime.CharStreams;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Temporal actions ('led blinks every 250 ms') in the external DSL: syntax, units, name resolution, validation and
 * generation, alone and combined with the other extensions.
 */
public class BlinkActionTest {

    private static final String BRICKS =
            "sensor button : 8\n" +
            "actuator led : 11\n";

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
        Compiler.Result result = Compiler.compile(CharStreams.fromPath(Paths.get("src/main/resources", "stair_light.arduinoml")));
        assertSucceeds(result);
        assertTrue(result.getDiagnostics().toString(), result.getDiagnostics().isEmpty());
        String warning = caseOf(result.getCode(), "warning");
        assertTrue(warning, warning.contains("digitalWrite(11, (millis() - stateEntryTime) % 500 < 250 ? HIGH : LOW); // light blinks every 250 ms"));
        assertTrue(warning, warning.contains("if( millis() - stateEntryTime >= 3000 ) {"));
        assertTrue(warning, warning.contains("currentState = on;"));
    }

    @Test
    public void periodCanBeGivenInSeconds() {
        Compiler.Result result = compile("application b\n" + BRICKS +
                "-> blinking { led blinks every 2 s  button is HIGH => idle }\n" +
                "idle { led <= LOW  button is LOW => blinking }\n");
        assertSucceeds(result);
        assertTrue(result.getCode(), result.getCode().contains("(millis() - stateEntryTime) % 4000 < 2000 ? HIGH : LOW"));
    }

    @Test
    public void blinksAndSetsCanBeMixedInAState() {
        Compiler.Result result = compile("application b\n" +
                "sensor button : 8\nactuator led : 11\nactuator buzzer : 12\n" +
                "-> idle { led <= LOW  buzzer <= LOW  button is HIGH => alarm }\n" +
                "alarm { led <= HIGH  buzzer blinks every 500 ms  button is LOW => idle }\n");
        assertSucceeds(result);
        String alarm = caseOf(result.getCode(), "alarm");
        assertTrue(alarm, alarm.contains("digitalWrite(11,HIGH);"));
        assertTrue(alarm, alarm.contains("digitalWrite(12, (millis() - stateEntryTime) % 1000 < 500 ? HIGH : LOW);"));
    }

    @Test
    public void unknownUnitIsReported() {
        assertError(compile("application b\n" + BRICKS +
                "-> blinking { led blinks every 250 h  button is HIGH => blinking }\n"), "unknown time unit 'h'");
    }

    @Test
    public void missingEveryIsASyntaxError() {
        Compiler.Result result = compile("application b\n" + BRICKS +
                "-> blinking { led blinks 250 ms  button is HIGH => blinking }\n");
        assertFalse(result.succeeded());
        assertFalse(result.getErrors().isEmpty());
    }

    @Test
    public void aSensorCannotBlink() {
        assertError(compile("application b\n" + BRICKS +
                "-> blinking { button blinks every 250 ms  button is HIGH => blinking }\n"), "'button' is a sensor");
    }

    @Test
    public void nullPeriodIsReported() {
        assertError(compile("application b\n" + BRICKS +
                "-> blinking { led blinks every 0 ms  button is HIGH => blinking }\n"), "the period must be positive");
    }

    @Test
    public void nextStateThatDoesNotSetTheActuatorIsAWarning() {
        Compiler.Result result = compile("application b\n" + BRICKS +
                "-> blinking { led blinks every 250 ms  button is HIGH => idle }\n" +
                "idle { button is LOW => blinking }\n");
        assertSucceeds(result);
        assertTrue(result.getDiagnostics().toString(),
                result.getDiagnostics().toString().contains("state 'idle' does not set it"));
    }

    @Test
    public void anActuatorBlinksInAnErrorState() {
        // composition with the exception throwing extension: a siren beeps while the error code is signalled
        Compiler.Result result = compile("application b\n" +
                "sensor button : 8\nactuator siren : 11\nactuator red : 12 signals errors\n" +
                "-> idle { siren <= LOW  button is HIGH => intrusion }\n" +
                "error intrusion code 4 { siren blinks every 500 ms }\n");
        assertSucceeds(result);
        String intrusion = caseOf(result.getCode(), "intrusion");
        assertTrue(intrusion, intrusion.contains("digitalWrite(11, (millis() - stateEntryTime) % 1000 < 500 ? HIGH : LOW);"));
        assertTrue(intrusion, intrusion.contains("blinkErrorCode(12, 4);"));
    }

    @Test
    public void theErrorLedCannotBlinkInAnErrorState() {
        assertError(compile("application b\n" +
                "sensor button : 8\nactuator red : 12 signals errors\n" +
                "-> idle { button is HIGH => failed }\n" +
                "recoverable error failed code 2 { red blinks every 100 ms  button is LOW => idle }\n"),
                "sets the error LED 'red'");
    }
}
