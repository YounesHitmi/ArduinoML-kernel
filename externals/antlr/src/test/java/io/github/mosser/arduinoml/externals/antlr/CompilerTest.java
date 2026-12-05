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
        for (String example : new String[] {"red_button.arduinoml", "dual_check_alarm.arduinoml", "xor.arduinoml",
                "very_simple_alarm.arduinoml", "blink.arduinoml", "temporal_alarm.arduinoml",
                "state_based_alarm.arduinoml", "multi_state_alarm.arduinoml", "state_based_alarm_edges.arduinoml",
                "time_window.arduinoml", "dual_check_alarm_not.arduinoml"}) {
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

    /*****************
     ** Edge events **
     *****************/

    @Test
    public void edgesAreTranslatedIntoTheEdgesOfTheKernel() {
        Compiler.Result result = compile(
                "application edges\n" +
                "sensor button : 8\n" +
                "actuator led : 11\n" +
                "-> off { led <= LOW  button pressed => on }\n" +
                "on { led <= HIGH  button released => off }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("if( buttonRising) {"));
        assertTrue(result.getCode(), result.getCode().contains("if( buttonFalling) {"));
    }

    @Test
    public void unknownEdgeIsReportedWithItsPosition() {
        assertError(compile(
                "application typo\n" +
                "sensor button : 8\n" +
                "actuator led : 11\n" +
                "-> off { led <= LOW  button presed => off }\n"), "line 4:28 unknown edge 'presed' (expected pressed or released)");
    }

    @Test
    public void edgeWordsAreNotReserved() {
        // as for time units, 'pressed' and 'released' remain usable as names (e.g. the state of temporal_alarm)
        Compiler.Result result = compile(
                "application names\n" +
                "sensor button : 8\n" +
                "actuator led : 11\n" +
                "-> idle { led <= LOW  button pressed => released }\n" +
                "released { led <= HIGH  button released => idle }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
    }

    @Test
    public void edgeOnAnActuatorIsReported() {
        assertError(compile(
                "application wrongKind\n" +
                "sensor button : 8\n" +
                "actuator led : 11\n" +
                "-> off { led <= LOW  led pressed => off  button is HIGH => off }\n"), "'led' is an actuator");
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

    /***************************
     ** Configurable debounce **
     ***************************/

    private static final String DEBOUNCE_STATES =
            "actuator led : 12\n" +
            "-> off { led <= LOW  button is HIGH => on }\n" +
            "on { led <= HIGH  button is LOW => off }\n";

    @Test
    public void debounceInMillisecondsIsUsedInTheGeneratedCode() {
        Compiler.Result result = compile("application d\nsensor button : 8 debounce 50 ms\n" + DEBOUNCE_STATES);
        assertTrue(result.getErrors().toString(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("millis() - buttonLastDebounceTime > 50;"));
    }

    @Test
    public void debounceInSecondsIsConvertedInMilliseconds() {
        Compiler.Result result = compile("application d\nsensor button : 8 debounce 1 s\n" + DEBOUNCE_STATES);
        assertTrue(result.getErrors().toString(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("millis() - buttonLastDebounceTime > 1000;"));
    }

    @Test
    public void sensorWithoutDebounceKeepsTheDefaultDelay() {
        Compiler.Result result = compile("application d\nsensor button : 8\n" + DEBOUNCE_STATES);
        assertTrue(result.getErrors().toString(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("millis() - buttonLastDebounceTime > debounce;"));
    }

    @Test
    public void debounceWithAnUnknownUnitIsAnError() {
        assertError(compile("application d\nsensor button : 8 debounce 50 min\n" + DEBOUNCE_STATES),
                "unknown time unit 'min'");
    }

    @Test
    public void debounceWithoutUnitIsASyntaxError() {
        assertFalse(compile("application d\nsensor button : 8 debounce 50\n" + DEBOUNCE_STATES).succeeded());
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

    /**************************
     ** Temporal transitions **
     **************************/

    @Test
    public void delayIsConvertedInMillisecondsInTheGeneratedCode() throws IOException {
        Compiler.Result result = compileExample("blink.arduinoml");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("millis() - stateEntryTime >= 500"));
        assertTrue(result.getCode(), result.getCode().contains("millis() - stateEntryTime >= 1000")); // 1 s
    }

    @Test
    public void stateCanMixSensorsAndTimers() {
        Compiler.Result result = compile(
                "application mixed\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  button is HIGH => on }\n" +
                "on { led <= HIGH  button is LOW => off  after 800 ms => off }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        String code = result.getCode();
        assertTrue(code, code.indexOf("digitalRead(8) == LOW") < code.indexOf(">= 800")); // declaration order kept
    }

    @Test
    public void msAndSRemainValidNames() {
        Compiler.Result result = compile(
                "application units\n" +
                "sensor s : 8\n" +
                "actuator ms : 12\n" +
                "-> off { ms <= LOW  s is HIGH => on }\n" +
                "on { ms <= HIGH  after 2 s => off }\n");
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
    }

    @Test
    public void unknownTimeUnitIsReportedWithItsPosition() {
        assertError(compile(
                "application badUnit\n" +
                "actuator led : 12\n" +
                "-> on { led <= HIGH  after 3 sec => on }\n"), "line 3:29 unknown time unit 'sec'");
    }

    @Test
    public void tooLargeDelayIsReported() {
        assertError(compile(
                "application tooLong\n" +
                "actuator led : 12\n" +
                "-> on { led <= HIGH  after 9999999 s => on }\n"), "is too large");
    }

    @Test
    public void nullDelayIsReportedByTheValidator() {
        assertError(compile(
                "application noDelay\n" +
                "actuator led : 12\n" +
                "-> on { led <= HIGH  after 0 ms => on }\n"), "delay of 0 ms");
    }

    @Test
    public void delayWithoutUnitIsASyntaxError() {
        Compiler.Result result = compile(
                "application noUnit\n" +
                "actuator led : 12\n" +
                "-> on { led <= HIGH  after 800 => on }\n");
        assertFalse(result.succeeded());
        assertTrue(result.getErrors().toString(), result.getErrors().get(0).startsWith("line 3:"));
    }

    /************************
     ** Conditional timers **
     ************************/

    private static String window(String transitions) {
        return "application window\n" +
                "sensor button : 8\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  button pressed => armed }\n" +
                "armed { led <= HIGH\n" +
                transitions + "\n" +
                "}\n";
    }

    @Test
    public void conditionIsCheckedInsideTheTimeWindow() {
        Compiler.Result result = compile(window("after 800 ms, button is HIGH within 500 ms => off  after 2 s => off"));
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains(
                "millis() - stateEntryTime >= 800 && millis() - stateEntryTime < 1300 && digitalRead(8) == HIGH"));
    }

    @Test
    public void edgesAndCombinedConditionsAreAcceptedInAWindow() {
        Compiler.Result result = compile(window(
                "after 1 s, (button pressed or button released) within 1 s => off  after 2 s => off"));
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("millis() - stateEntryTime < 2000 && (buttonRising || buttonFalling)"));
    }

    @Test
    public void conditionWithoutWindowIsASyntaxError() {
        Compiler.Result result = compile(window("after 800 ms, button is HIGH => off  after 2 s => off"));
        assertFalse(result.succeeded());
        assertTrue(result.getErrors().toString(), result.getErrors().get(0).contains("within"));
    }

    @Test
    public void missingFallbackIsReportedByTheValidator() {
        assertError(compile(window("after 800 ms, button is HIGH within 500 ms => off")), "no fallback");
    }

    @Test
    public void unknownUnitOfAWindowIsReported() {
        assertError(compile(window("after 800 ms, button is HIGH within 5 sec => off  after 2 s => off")),
                "unknown time unit 'sec'");
    }

    @Test
    public void unknownSensorInAWindowIsReported() {
        assertError(compile(window("after 800 ms, buton is HIGH within 500 ms => off  after 2 s => off")),
                "unknown sensor 'buton'");
    }

    /*********
     ** Not **
     *********/

    private static String negation(String condition) {
        return "application negation\n" +
                "sensor a : 8\n" +
                "sensor b : 9\n" +
                "actuator led : 12\n" +
                "-> off { led <= LOW  " + condition + " => on }\n" +
                "on { led <= HIGH  a is LOW and b is LOW => off }\n";
    }

    private static void assertCondition(String condition, String expected) {
        Compiler.Result result = compile(negation(condition));
        assertTrue(result.getErrors() + " " + result.getDiagnostics(), result.succeeded());
        assertTrue(result.getCode(), result.getCode().contains("if( " + expected + " && "));
    }

    @Test
    public void levelsAndGroupsCanBeNegated() {
        assertCondition("not a is HIGH", "!(digitalRead(8) == HIGH)");
        assertCondition("not (a is HIGH and b is HIGH)", "!((digitalRead(8) == HIGH && digitalRead(9) == HIGH))");
        assertCondition("not not a is HIGH", "!(!(digitalRead(8) == HIGH))");
    }

    @Test
    public void notBindsTighterThanAndAndOr() {
        assertCondition("not a is HIGH and b is HIGH", "(!(digitalRead(8) == HIGH) && digitalRead(9) == HIGH)");
        assertCondition("a is HIGH or not b is HIGH", "(digitalRead(8) == HIGH || !(digitalRead(9) == HIGH))");
    }

    @Test
    public void negatedEdgeIsRejected() {
        assertError(compile(negation("not a pressed")), "'not' is applied to an edge");
        assertError(compile(negation("not (b is HIGH or a released)")), "'not' is applied to an edge");
    }
}
