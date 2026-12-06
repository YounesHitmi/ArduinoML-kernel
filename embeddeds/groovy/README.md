# GroovuinoML 
# ArduinoML implementation using Groovy

This project is a quick and dirty implementation of the ArduinoML language using Groovy as a host language.
(Note: groovy means fashionable and exciting)

## Intentions

  * Have the easiest syntax possible, undestandable by any "domain" person (ie. knows what is a sensor, button...)
  * Mix Java and Groovy code to proove it can be used in a Java based application
  * Use method chaining and Groovy's flexible syntax
  * The code could have been shorter in a single file but it is always better to separate the different key parts of the DSL

## Limitations

  * Code completion will not be supported by default by Eclipse. But it is possible to create the associated DSL Descriptor (https://spring.io/blog/2011/05/09/better-dsl-support-in-groovy-eclipse). The DSLD file that you can find in this project works but is not complete. This is more an example than a perfect implementation.
  * The syntax could be improved by using some meta-programming capabilities of Groovy and redefining some reserved keywords like 
  `is`

## Syntax

```Groovy
// bricks: sensors (inputs) and actuators (outputs), each bound to a digital pin
sensor "button1" pin 8
sensor "button2" pin 9
actuator "buzzer" pin 11

// states and their actions: actuator becomes high | low [and ...]
state "idle" means buzzer becomes low
state "alarm" means buzzer becomes high

// the initial state (exactly one)
initial idle

// transitions: from <state> to <state> when <condition>
from idle to alarm when button1 becomes high and button2 becomes high
from alarm to idle when button1 becomes low or button2 becomes low

// validates the model and generates the code of the application
export "DualCheckAlarm"
```

  * Bricks and states must be declared before being used. Names are written between quotes when they are
    declared, and without quotes afterwards (quotes are also accepted: `"led" becomes "high"`).
  * Names must be valid identifiers (letters, digits and `_`, not starting with a digit), and pins are
    digital pins of an Arduino Uno: `0`-`13`, and `14`-`19` for `A0`-`A5`.
  * A state may have several transitions (one `from` line each). They are tested in their order of
    declaration: the first one whose condition holds is taken.
  * Conditions combine `sensor becomes high|low` with `and` and `or`; `and` binds tighter than `or`.
    Groups are written with `allOf(...)` (all must hold) and `anyOf(...)` (one must hold):

```Groovy
// the LED is on iff exactly one of the two buttons is pushed
from ledOff to ledOn when button1 becomes high and button2 becomes low or button1 becomes low and button2 becomes high
from ledOn to ledOff when allOf(button1: high, button2: high) or allOf(button1: low, button2: low)
```

  * `not(...)` negates exactly one condition: a level `not(button: high)`, a group `not(anyOf(...))` or another
    `not(...)`. It cannot negate an edge (`not(button: pressed)` is rejected by the validator, as in the external DSL).
    Several sensors need a group: `not(allOf(button1: high, button2: high))`.

```Groovy
// the buzzer stops as soon as the two buttons are no longer pushed together
from alarm to idle when not(allOf(button1: high, button2: high))
```

  * Edge events (enrichment of scenario 3): `sensor becomes pressed` and `sensor becomes released` hold **once**, in
    the iteration of `loop()` where the sensor has just changed, whereas `sensor becomes high` tests a level, which
    holds as long as the button is held. Holding the button therefore triggers the transition only once. The sensor
    is read once at the beginning of each iteration, and a new value is only accepted after 50 ms of stability, so
    that the bounces of the contact are not seen as several pushes. `pressed` is the rising edge (`low` to `high`)
    and `released` the falling one, for a button wired with a pull-down resistor. Edges can be combined with levels,
    and used in groups: `allOf(button: pressed, door: high)`. The same rules as in the external DSL apply (both edges
    of a sensor at once is an error, the edges of two sensors at once is a warning).
    `pressed` and `released` are words of the DSL, like `high` and `low`: an element declared with one of these
    names (e.g. `state "released"`) replaces the word in the rest of the script, and using it where an edge is
    expected is reported: `'released' is a state here, so it cannot be used as an edge: rename the state`.

```Groovy
// scenario 3 in two states: one push, one toggle
from off to on when button becomes pressed
from on to off when button becomes pressed
```

  * Temporal transitions (extension): `from <state> to <state> after <delay>`, where the delay is a number followed
    by its unit, `.ms` or `.s` (mandatory; decimals are allowed: `0.5.s`). The time is counted from the entry in the
    state, without blocking the board: the other transitions of the state are still tested while waiting, in their
    order of declaration. Only the shortest timer of a state can fire (the validator warns about the others).

```Groovy
// the LED is switched on for 500 ms, then off for 1 s, and so on
from lightOn to lightOff after 500.ms
from lightOff to lightOn after 1.s
```

  * Conditional temporal transitions: `from <state> to <state> after <delay> when <condition> within <window>` takes
    the transition if the condition holds while `delay <= time in the state < delay + window`. The condition is written
    as after `when` above, and `within` (a number and its unit) is mandatory. Such a state needs a fallback, i.e. a
    temporal transition without condition, after at least `delay + window`. For `pressed` / `released`, the window is
    in practice shifted 50 ms earlier, as in the external DSL. There is no comma before `when`, unlike in the external
    DSL: in a Groovy command chain, a comma separates arguments.

```Groovy
from armed to confirmed after 800.ms when button becomes pressed within 500.ms
from armed to idle after 1300.ms   // fallback: nothing happened in the window
```

  * Temporal actions (extension, `blinks`): `<actuator> blinks <period>` makes the actuator blink while the system is
    in the state (`HIGH` at the entry, then switched every period), anywhere in the `means` chain. The period has a
    mandatory unit, as for `after`. The blinking does not disturb the timers of the state, and the same rules as in the
    external DSL apply (positive period; warnings when the actuator is also driven by another action of the state, or
    when a next state does not set it). `every` is not written: in a Groovy command chain, words alternate between
    methods and arguments, so `blinks every 250.ms` would not be a valid chain.

```Groovy
// stair light: on for 10 s, then blinks for 3 s before switching off (a push restarts the timer)
state "warning" means light blinks 250.ms
from on to warning after 10.s
from warning to on when button becomes pressed
from warning to off after 3.s
```

  * Exception throwing (extension): `actuator "name" pin n signals errors` declares the error LED (at most one).
    `error "name" code n` declares an error state, optionally followed by its actions with `means`, as for a state.
    It can be the target of `from ... to` lines, but it is a sink: `from <error state> ...` and
    `initial <error state>` are rejected as soon as the line is read (in the kernel, a fatal error owns no
    transition and only a normal state can be initial). While the system is in it, the error LED blinks `n` times (250 ms on, 250 ms off), stays off 1.5 s,
    and so on, without blocking the board. The same rules as in the external DSL apply (positive integer code, an
    error LED is required, the error state cannot set the error LED; warnings for duplicated codes or codes above 9).

```Groovy
// the two buttons of a double door must be used exclusively: pushing both is error 3
actuator "redLed" pin 12 signals errors
error "violation" code 3 means openLed becomes low
from closed to violation when door1 becomes high and door2 becomes high
```

  * Recoverable errors (exception throwing): `recoverableError "name" code n` declares an error state that can be
    left, optionally followed by its actions with `means`. Its transitions are declared with `from ... to`, as for a
    normal state: back to a normal state (the error is recovered) or to another error state (the error gets worse).
    Its code is blinked until one of them fires, and the error LED is switched off when the system leaves it. The
    validator checks that a normal state can be reached again from it; it cannot be initial. `error` alone keeps its
    meaning (a fatal error, i.e. a sink).

```Groovy
// a door left open for more than 10 s is the recoverable error 2
recoverableError "leftOpen" code 2
from opened to leftOpen after 10.s
from leftOpen to violation when door1 becomes high and door2 becomes high   // gets worse
from leftOpen to closed when door1 becomes low and door2 becomes low        // recovered
```

More examples are in the `GroovuinoML/scripts` directory.

In a BNF like form (each line of a script is a Groovy command chain: `sensor "b" pin 8` is the call
`sensor("b").pin(8)`; a name declared between quotes is used afterwards without quotes):

```
<script>     ::= <statement>* "export" <string>
<statement>  ::= <brick> | <state> | <initial> | <transition>
<brick>      ::= "sensor" <string> ("pin" | "onPin") <pin>
               | "actuator" <string> "pin" <pin> ["signals" "errors"]
<state>      ::= "state" <string> "means" <actions>
               | "error" <string> "code" <number> ["means" <actions>]
               | "recoverableError" <string> "code" <number> ["means" <actions>]
<actions>    ::= <action> ("and" <action>)*
<action>     ::= <name> "becomes" <signal> | <name> "blinks" <duration>
<initial>    ::= "initial" <name>
<transition> ::= "from" <name> "to" <name> "when" <condition>
               | "from" <name> "to" <name> "after" <duration> ["when" <condition> "within" <duration>]
<duration>   ::= <number> ("." "ms" | "." "s")
<condition>  ::= <term> (("and" | "or") <term>)*          ("and" binds tighter than "or")
<term>       ::= <name> "becomes" <value> | <group> | <negation>
<negation>   ::= "not" "(" <member> ")"
<group>      ::= ("allOf" | "anyOf") "(" <member> ("," <member>)* ")"   (all must hold | one must hold)
<member>     ::= <name> ":" <value> | <group> | <negation>
<value>      ::= <signal> | <edge>
<signal>     ::= "high" | "low"
<edge>       ::= "pressed" | "released"
```

## Running the compiler

  1. From the root of the repository, install the kernel in your local Maven repository
     (to do again after each change in the kernel):
     * `mvn install -DskipTests -pl kernels/jvm`
  2. From the `GroovuinoML` directory, run a script:
     * `mvn -q compile exec:java "-Dexec.args=<script.groovy> [output.ino]"`

```
# prints the code on the standard output
mvn -q compile exec:java "-Dexec.args=scripts/DualCheckAlarm.groovy"

# writes the code in a file (parent directories are created)
mvn -q compile exec:java "-Dexec.args=scripts/DualCheckAlarm.groovy ../../../scenarios/dual_check_alarm/dual_check_alarm.ino"
```

The quotes around `-Dexec.args=...` are mandatory in PowerShell.
An executable jar can also be built with `mvn clean compile assembly:single`, then run with
`java -jar target/dsl-groovy-1.0-jar-with-dependencies.jar <script.groovy> [output.ino]`
(or with the `build.bat` and `run.bat` files on Windows).

When the script calls `export`, the model is checked by the kernel validator before any code is generated:

  * **errors** (a pin used twice, a pin that does not exist on the board, a missing initial state...)
    stop the compilation, and no code is generated;
  * **warnings** (an unreachable state, an unused sensor...) are printed, and the code is still generated.

Unknown names are also reported, with their line: `Unknown identifier 'on' (Alarm.groovy, line 5)`.
Errors and warnings are printed on the standard error, so that they never end up in the generated code.
The exit status is `0` when code was generated and `1` otherwise.

## Requirements

  * The project is delivered as a maven 3 artefact
  * The code relies on the JVM kernel defined in this repository (`kernels/jvm`), which must be installed
    before compiling or running this project (see above)
