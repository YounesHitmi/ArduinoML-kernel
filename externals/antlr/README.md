# ArduinoML ANTLR4 implementation

  * Author: [Sebastien Mosser](mailto?mosser@i3s.unice.fr)
  * Version: 1.0

This is a quick and dirty implementation of the ArduinoML kernel, using the Java language.

## Organization

  * The `pom.xml` file models the directory as a Maven project. It triggers the ANTLR4 code generation plugin during 
    the build phase to generate the Java code associated to the grammar. It also make possible to run the compiler
    from the command line
  * The `src/main/antlr4` directory contains the grammar (using java convention to implement packages as directories)
  * The `src/main/java` directory contains the compiler code


## Running the compiler

  1. From the root of the repository, install the kernel in your local Maven repository
     (to do again after each change in the kernel):
     * `mvn install -DskipTests -pl kernels/jvm`
  2. From this `externals/antlr` directory, run the compiler:
     * `mvn -q compile exec:java "-Dexec.args=<input.arduinoml> [output.ino]"`

```
# prints the code on the standard output
mvn -q compile exec:java "-Dexec.args=src/main/resources/dual_check_alarm.arduinoml"

# writes the code in a file (parent directories are created)
mvn -q compile exec:java "-Dexec.args=src/main/resources/dual_check_alarm.arduinoml ../../scenarios/dual_check_alarm/dual_check_alarm.ino"
```

The quotes around `-Dexec.args=...` are mandatory in PowerShell.

The compiler runs the whole chain and stops at the first step that fails, so that no code is
generated from a wrong model:

  1. **Syntax** (ANTLR parser): `line 4:0 mismatched input 'sensore' expecting {'sensor', 'actuator'}`
  2. **Names** (`ModelBuilder`): every unknown sensor, actuator or state is reported with its position,
     e.g. `line 5:2 unknown actuator 'ledd'`, as well as a missing or duplicated initial state
  3. **Validation** (kernel `ModelValidator`): errors such as a pin used twice or a pin that does not
     exist on the board; warnings such as an unreachable state or an unused sensor
  4. **Generation** (kernel `ToWiring`)

Errors and warnings are printed on the standard error, so that they never end up in the generated code.
The exit status is `0` when code was generated and `1` otherwise. Warnings do not prevent the generation.

## Language syntax

```
application dualCheckAlarm          # the name of the application

# bricks: sensors (inputs) and actuators (outputs), each bound to a digital pin
sensor   button1 : 8
sensor   button2 : 9
actuator buzzer  : 11

# states: '->' marks the initial state (exactly one)
-> idle {
    buzzer <= LOW                                   # actions: actuator <= HIGH | LOW
    button1 is HIGH and button2 is HIGH => alarm    # transitions: condition => next state
}

alarm {
    buzzer <= HIGH
    button1 is LOW or button2 is LOW => idle
    after 10 s => idle                              # temporal transition: leaves the state after 10 s
}
```

  * Names start with a lowercase letter and contain letters, digits and `_` (`button1`, `red_led`).
  * Pins are digital pins of an Arduino Uno: `0`-`13`, and `14`-`19` for `A0`-`A5`
    (`0` and `1` are accepted but share the USB serial port).
  * A state contains its actions, then its transitions. Both are optional: a state without action keeps
    the outputs as they are, a state without transition is final (the validator warns about it).
  * Transitions are tested in their order of declaration: the first one whose condition holds is taken.
  * Conditions combine `sensor is HIGH|LOW` with `not`, `and`, `or` and parentheses; `not` binds tighter than `and`,
    which binds tighter than `or` (`not a is HIGH and b is HIGH` negates only `a is HIGH`). `not` negates levels,
    groups and other negations, but not edges: `not button pressed` would hold almost all the time, so the validator
    rejects it. `not` is a keyword.
  * Edge events (enrichment of scenario 3): `sensor pressed` and `sensor released` hold **once**, in the iteration of
    `loop()` where the sensor has just changed, whereas `sensor is HIGH` holds as long as the button is held. Holding
    the button therefore triggers the transition only once. The sensor is read once at the beginning of each
    iteration, and a new value is only accepted after 50 ms of stability, so that the bounces of the contact are not
    seen as several pushes. `pressed` is the rising edge (`LOW` to `HIGH`) and `released` the falling one, for a button
    wired with a pull-down resistor. Edges can be combined with levels (`button pressed and door is HIGH`). The
    validator reports a condition that requires both edges of a sensor at once (it can never hold, error), or the
    edges of two sensors at once (they would have to happen in the same iteration, warning). As for time units,
    `pressed` and `released` are not keywords: they remain usable as names.

```
-> off { led <= LOW   button pressed => on }        # scenario 3 in two states: one push, one toggle
on     { led <= HIGH  button pressed => off }
```

  * Temporal transitions (extension): `after <delay> <unit> => state`, with the unit `ms` or `s` (mandatory).
    The time is counted from the entry in the state, without blocking the board: the other transitions of the
    state are still tested while waiting, in their order of declaration. A state can own several timers, but only
    the shortest one can fire (the validator warns about the others); the delay must be positive.
  * Conditional temporal transitions: `after <delay> <unit>, <condition> within <window> <unit> => state` takes the
    transition if the condition holds while `delay <= time in the state < delay + window`. The condition is any of the
    conditions above, and `within` is mandatory. Such a state needs a fallback, i.e. a temporal transition without
    condition, after at least `delay + window` (checked by the validator). An edge is only seen once the signal has
    been stable for 50 ms, so for `pressed` / `released` the window is in practice shifted 50 ms earlier.
    `within` is a keyword.

```
armed {
    led <= HIGH
    after 800 ms, button pressed within 500 ms => confirmed
    after 1300 ms => idle                           # fallback: nothing happened in the window
}
```

  * Temporal actions (extension, `blinks`): `<actuator> blinks every <period> <unit>` makes the actuator blink while
    the system is in the state: `HIGH` at the entry, then switched every period (`every 250 ms`: 250 ms on, 250 ms
    off), without blocking the board. The blinking is computed from the time of entry in the state, so it does not
    disturb the temporal transitions of the state (`after 3 s` still counts from the entry). It is an action like
    `<=`: it can be mixed with other actions, and it is allowed in every kind of state, error states included. The
    validator requires a positive period, and warns when an actuator that blinks is also driven by another action
    of the state, or when a next state does not set it (it would keep the level it had when leaving, HIGH or LOW).
    `blinks` and `every` are keywords.

```
warning {                                           # stair light: blinks 3 s before switching off
    light blinks every 250 ms
    button pressed => on                            # a push restarts the timer
    after 3 s => off                                # counted from the entry, despite the blinking
}
```

  * Exception throwing (extension): an actuator declared with `signals errors` is the error LED (at most one).
    An error state is written `error <name> code <n>`, optionally followed by `{ <action>* }`; it can be the target
    of transitions, but it is a sink: it has no transition and cannot be initial (both are syntax errors, and the
    kernel has the same structure: `State` is abstract, a `FatalErrorState` owns no transition, only a `NormalState`
    can be initial). While
    the system is in it, the error LED blinks `n` times (250 ms on, 250 ms off), stays off 1.5 s, and so on,
    without blocking the board. The validator requires an error LED as soon as there is an error state and a
    positive code, forbids an error state to set the error LED itself, and warns about two error states with the
    same code or a code above 9 (hard to count). `error`, `code`, `signals` and `errors` are keywords.

```
actuator redLed : 12 signals errors

-> closed {
    door1 is HIGH and door2 is HIGH => violation
    ...
}
error violation code 3 { openLed <= LOW }           # the double door was violated
```

  * Recoverable errors (exception throwing): `recoverable error <name> code <n> { <action>* <transition>+ }` is an
    error state that can be left. Its code is blinked as for a fatal error, until one of its transitions fires: back
    to a normal state (the error is recovered) or to another error state (the error gets worse). The error LED is
    switched off when the system leaves it. At least one transition is required (syntax), and the validator checks
    that a normal state can be reached again from it (otherwise it is a fatal error in disguise). It cannot be
    initial either. `error` alone keeps its meaning (a fatal error, i.e. a sink). `recoverable` is a keyword.

```
opened {
    ...
    after 10 s => leftOpen
}
recoverable error leftOpen code 2 {                  # a door left open is an incident...
    door1 is HIGH and door2 is HIGH => violation     # ...that can get worse
    door1 is LOW and door2 is LOW => closed          # ...or be recovered
}
```

  * Comments start with `#`.

In a BNF like form:

```
<app>         ::= "application" <name> <brick>+ <state>+
<brick>       ::= "sensor" <name> ":" <pin>
                | "actuator" <name> ":" <pin> ["signals" "errors"]
<state>       ::= <normalState> | <errorState>
<normalState> ::= ["->"] <name> "{" <action>* <transition>* "}"
<errorState>  ::= <fatalError> | <recoverableError>
<fatalError>  ::= "error" <name> "code" <number> ["{" <action>* "}"]
<recoverableError> ::= "recoverable" "error" <name> "code" <number> "{" <action>* <transition>+ "}"
<action>     ::= <name> "<=" <signal>
               | <name> "blinks" "every" <period> <unit>
<transition> ::= <condition> "=>" <name>
               | "after" <delay> <unit> ["," <condition> "within" <window> <unit>] "=>" <name>
<condition>  ::= <condition> "and" <condition> | <condition> "or" <condition>
               | "not" <condition>
               | "(" <condition> ")" | <name> "is" <signal>
               | <name> <edge>
<signal>     ::= "HIGH" | "LOW"
<edge>       ::= "pressed" | "released"
<unit>       ::= "ms" | "s"
```

`<edge>` and `<unit>` are written as names in the grammar (rule `IDENTIFIER`) and checked by the `ModelBuilder`, so that
these words are not reserved.
    
## Code Description

### The G4 Grammar

The grammar `ArduinoML.g4` defines two elements:

  1. _Lexer_ rules that translates a stream of characters into legible tokens;
  2. _Parser_ rules that translates a stream of tokens into abstract syntax tree nodes.

In addition to these elements, we define at the end of the grammar some helper rules that will skip whitespaces or comments and give name such as `LOWERCASE` to regular expressions used elsewhere in the grammar.


### Implementing a Listener

Based on the grammar, ANTLR build an _Abstract Syntax Tree_ (AST) associated to the grammar. We need to translate this AST into the semantic model associated to the ArduinoML case study (basically, Java classes defined in the `kernel` module).

To perform such a classical task, ANTLR provides a listener-based mechanism. Using this mechanism, you delegate the traversal of the AST and simply register methods that react when entering or exiting nodes of the AST. This is the opposite of a classical visitor, where you control the visiting process. One can ask ANTLR to generate a visitor using a special compilation argument, but for the sake of the example we consider here the usage of the listener approach.

### Executing the compilation process

The compilation chain is implemented in `Compiler.java`, and `Main.java` is only the command line around it.

First, the lexer and the parser turn the input into a parse tree; any syntax error stops the compilation (`StopErrorListener`). Then, the `ModelBuilder` listener walks the tree to build an instance of `App`, the representation defined by the kernel to model an ArduinoML application, and collects the names it cannot resolve. The model is then checked by the kernel validator (`ModelValidator`). Finally, if no error was found, we trigger a visit of this model (`ToWiring`) to generate the code to be executed on the Arduino board.

The tests of the chain are in `src/test/java` (`CompilerTest`).

### Importing in IntelliJ

For the IntelliJ IDE, do not forget to right-click on the `antlr4` directory inside the `target` one (obtained after running the ANTLR tool on the g4 grammar) ans select _"mark directory as generated source root"_. It will allow IntelliJ to deal with the generated source easily.

