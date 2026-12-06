package io.github.mosser.arduinoml.externals.antlr;

import io.github.mosser.arduinoml.externals.antlr.grammar.*;


import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.behavioral.Action;
import io.github.mosser.arduinoml.kernel.behavioral.BinaryCondition;
import io.github.mosser.arduinoml.kernel.behavioral.BlinkAction;
import io.github.mosser.arduinoml.kernel.behavioral.Condition;
import io.github.mosser.arduinoml.kernel.behavioral.EDGE;
import io.github.mosser.arduinoml.kernel.behavioral.EdgeCondition;
import io.github.mosser.arduinoml.kernel.behavioral.ErrorState;
import io.github.mosser.arduinoml.kernel.behavioral.FatalErrorState;
import io.github.mosser.arduinoml.kernel.behavioral.LOGICAL;
import io.github.mosser.arduinoml.kernel.behavioral.NormalState;
import io.github.mosser.arduinoml.kernel.behavioral.NotCondition;
import io.github.mosser.arduinoml.kernel.behavioral.RecoverableErrorState;
import io.github.mosser.arduinoml.kernel.behavioral.SensorCondition;
import io.github.mosser.arduinoml.kernel.behavioral.SignalTransition;
import io.github.mosser.arduinoml.kernel.behavioral.State;
import io.github.mosser.arduinoml.kernel.behavioral.TimeTransition;
import io.github.mosser.arduinoml.kernel.behavioral.TimeUnit;
import io.github.mosser.arduinoml.kernel.behavioral.Transition;
import io.github.mosser.arduinoml.kernel.behavioral.TransitionOwner;
import io.github.mosser.arduinoml.kernel.structural.Actuator;
import io.github.mosser.arduinoml.kernel.structural.Brick;
import io.github.mosser.arduinoml.kernel.structural.SIGNAL;
import io.github.mosser.arduinoml.kernel.structural.Sensor;
import org.antlr.v4.runtime.Token;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the kernel model (an App) from the parse tree.
 *
 * Names are resolved here (sensors, actuators, states). Every unresolved name is reported in
 * {@link #getErrors()} with its position in the source file, instead of stopping at the first one.
 * The other rules (pins, duplicates, reachability...) are checked afterwards by the kernel validator.
 */
public class ModelBuilder extends ArduinomlBaseListener {

    /********************
     ** Business Logic **
     ********************/

    private App theApp = null;
    private boolean built = false;
    private final List<String> errors = new ArrayList<>();

    public App retrieve() {
        if (built) { return theApp; }
        throw new RuntimeException("Cannot retrieve a model that was not created!");
    }

    /** Name resolution errors, as "line L:C message". Empty if every name was resolved. */
    public List<String> getErrors() {
        return errors;
    }

    private void error(Token token, String message, Object... args) {
        errors.add(String.format("line %d:%d %s", token.getLine(), token.getCharPositionInLine(),
                String.format(message, args)));
    }

    /*******************
     ** Symbol tables **
     *******************/

    private Map<String, Sensor>   sensors   = new HashMap<>();
    private Map<String, Actuator> actuators = new HashMap<>();
    private Map<String, State>    states  = new HashMap<>(); // every state, as any of them can be a target
    // transitions to build, per owner (a normal state or a recoverable error), in the order of the source file
    private Map<TransitionOwner, List<Binding>> bindings = new LinkedHashMap<>();

    private class Binding { // used to support state resolution for transitions
        Token to; // name of the next state, as its instance might not have been compiled yet
        Condition condition; // for a signal transition, or a temporal one with a time window (null otherwise)
        Integer delayInMS;   // for a temporal transition (null for a signal transition)
        int windowInMS;      // for a temporal transition with a condition
    }

    private State currentState = null;             // the state being read, of any kind (owner of the actions)
    private TransitionOwner currentOwner = null;   // the same when it owns transitions (normal state, recoverable error)
    private NormalState currentNormalState = null; // the same when it is a normal state (the only kind that can be initial)

    /**************************
     ** Listening mechanisms **
     **************************/

    @Override
    public void enterRoot(ArduinomlParser.RootContext ctx) {
        built = false;
        theApp = new App();
    }

    @Override public void exitRoot(ArduinomlParser.RootContext ctx) {
        // Resolving states in transitions (a state can be used before being declared)
        bindings.forEach((owner, stateBindings) -> {
            for (Binding binding : stateBindings) { // keeps the source order, i.e. the priority order
                State next = states.get(binding.to.getText());
                if (next == null) {
                    error(binding.to, "unknown state '%s' (every state used in a transition must be declared)",
                            binding.to.getText());
                }
                Transition t;
                if (binding.delayInMS != null) {
                    t = new TimeTransition(next, binding.delayInMS, binding.condition, binding.windowInMS);
                } else {
                    SignalTransition signal = new SignalTransition();
                    signal.setCondition(binding.condition);
                    signal.setNext(next);
                    t = signal;
                }
                owner.getTransitions().add(t);
            }
        });
        if (theApp.getInitial() == null && !theApp.getStates().isEmpty()) {
            error(ctx.getStart(), "no initial state (put '->' in front of the initial state)");
        }
        this.built = true;
    }

    @Override
    public void enterDeclaration(ArduinomlParser.DeclarationContext ctx) {
        theApp.setName(ctx.name.getText());
    }

    @Override
    public void enterSensor(ArduinomlParser.SensorContext ctx) {
        Sensor sensor = new Sensor();
        declareBrick(sensor, ctx.location());
        if (ctx.debounce != null) { // configurable debounce; its range is checked by the validator
            sensor.setDebounce(toMillis(ctx.delay, ctx.unit));
        }
        sensors.put(sensor.getName(), sensor);
    }

    @Override
    public void enterActuator(ArduinomlParser.ActuatorContext ctx) {
        Actuator actuator = new Actuator();
        declareBrick(actuator, ctx.location());
        actuators.put(actuator.getName(), actuator);
        if (ctx.signals != null) { // exception throwing: this actuator is the error LED
            if (theApp.getErrorLed() != null) {
                error(ctx.signals, "'%s' signals errors, but '%s' already does (only one error LED is allowed)",
                        actuator.getName(), theApp.getErrorLed().getName());
            } else {
                theApp.setErrorLed(actuator);
            }
        }
    }

    /** Exception throwing: a fatal error has actions (read by enterAction) but no transition, and cannot be initial. */
    @Override
    public void enterFatalError(ArduinomlParser.FatalErrorContext ctx) {
        declareErrorState(new FatalErrorState(), ctx.name, ctx.code);
    }

    /** Exception throwing: a recoverable error has actions and transitions (read as in a normal state), but cannot be initial. */
    @Override
    public void enterRecoverableError(ArduinomlParser.RecoverableErrorContext ctx) {
        RecoverableErrorState local = new RecoverableErrorState();
        declareErrorState(local, ctx.name, ctx.code);
        this.currentOwner = local;
    }

    /** Common to both kinds of error: the name and the error code. */
    private void declareErrorState(ErrorState local, Token name, Token code) {
        local.setName(name.getText());
        try {
            local.setErrorCode(Integer.parseInt(code.getText()));
        } catch (NumberFormatException e) {
            error(code, "error code '%s' is too large", code.getText());
        }
        this.currentState = local;
        this.states.put(local.getName(), local);
    }

    private void declareBrick(Brick brick, ArduinomlParser.LocationContext location) {
        brick.setName(location.id.getText());
        try {
            brick.setPin(Integer.parseInt(location.port.getText()));
        } catch (NumberFormatException e) {
            error(location.port, "pin number '%s' is too large", location.port.getText());
            brick.setPin(-1);
        }
        this.theApp.getBricks().add(brick);
    }

    @Override
    public void enterNormalState(ArduinomlParser.NormalStateContext ctx) {
        NormalState local = new NormalState();
        local.setName(ctx.name.getText());
        this.currentState = local;
        this.currentOwner = local;
        this.currentNormalState = local;
        this.states.put(local.getName(), local);
    }

    /** Common to both kinds of state (rule 'state'): the state that has just been read joins the application. */
    @Override
    public void exitState(ArduinomlParser.StateContext ctx) {
        this.theApp.getStates().add(this.currentState);
        this.currentState = null;
        this.currentOwner = null;
        this.currentNormalState = null;
    }

    @Override
    public void enterSetAction(ArduinomlParser.SetActionContext ctx) {
        Action action = new Action();
        action.setActuator(resolveActuator(ctx.receiver));
        action.setValue(SIGNAL.valueOf(ctx.value.getText()));
        currentState.getActions().add(action);
    }

    /** Temporal action: 'led blinks every 250 ms'. The positivity of the period is checked by the validator. */
    @Override
    public void enterBlinkAction(ArduinomlParser.BlinkActionContext ctx) {
        BlinkAction action = new BlinkAction(resolveActuator(ctx.receiver), toMillis(ctx.period, ctx.unit));
        currentState.getActions().add(action);
    }

    /** The actuator driven by an action (set or blink); unknown names are reported. */
    private Actuator resolveActuator(Token receiver) {
        Actuator actuator = actuators.get(receiver.getText());
        if (actuator == null) {
            error(receiver, sensors.containsKey(receiver.getText())
                    ? "'%s' is a sensor, only actuators can be set in a state"
                    : "unknown actuator '%s' (actuators must be declared before being used)",
                    receiver.getText());
        }
        return actuator;
    }

    @Override
    public void enterConditionTransition(ArduinomlParser.ConditionTransitionContext ctx) {
        // Creating a placeholder as the next state might not have been compiled yet.
        Binding toBeResolvedLater = new Binding();
        toBeResolvedLater.to      = ctx.next;
        toBeResolvedLater.condition = buildCondition(ctx.condition());
        bindings.computeIfAbsent(currentOwner, k -> new ArrayList<>()).add(toBeResolvedLater);
    }

    @Override
    public void enterTimedTransition(ArduinomlParser.TimedTransitionContext ctx) {
        Binding toBeResolvedLater = new Binding();
        toBeResolvedLater.to = ctx.next;
        toBeResolvedLater.delayInMS = toMillis(ctx.delay, ctx.unit);
        if (ctx.condition() != null) { // the grammar requires a window with a condition
            toBeResolvedLater.condition = buildCondition(ctx.condition());
            toBeResolvedLater.windowInMS = toMillis(ctx.window, ctx.windowUnit);
        }
        bindings.computeIfAbsent(currentOwner, k -> new ArrayList<>()).add(toBeResolvedLater);
    }

    /**
     * Converts "800 ms" or "2 s" into milliseconds, with the units of the kernel.
     * Wrong units and too large delays are reported; the positivity of the delay is checked by the validator.
     */
    private int toMillis(Token delay, Token unit) {
        TimeUnit timeUnit;
        try {
            timeUnit = TimeUnit.valueOf(unit.getText());
        } catch (IllegalArgumentException e) {
            error(unit, "unknown time unit '%s' (expected ms or s)", unit.getText());
            return 0;
        }
        try {
            return Math.multiplyExact(Integer.parseInt(delay.getText()), timeUnit.inMillis);
        } catch (NumberFormatException | ArithmeticException e) {
            error(delay, "delay '%s %s' is too large", delay.getText(), unit.getText());
            return 0;
        }
    }

    /**
     * Recursively translates a condition of the parse tree into a kernel Condition tree.
     * The shape of the parse tree (operator precedence and parentheses) is kept as is.
     */
    private Condition buildCondition(ArduinomlParser.ConditionContext ctx) {
        if (ctx instanceof ArduinomlParser.ParenthesizedConditionContext) {
            return buildCondition(((ArduinomlParser.ParenthesizedConditionContext) ctx).condition());
        }
        if (ctx instanceof ArduinomlParser.NotConditionContext) {
            return new NotCondition(buildCondition(((ArduinomlParser.NotConditionContext) ctx).condition()));
        }
        if (ctx instanceof ArduinomlParser.AndConditionContext) {
            ArduinomlParser.AndConditionContext and = (ArduinomlParser.AndConditionContext) ctx;
            return new BinaryCondition(buildCondition(and.left), LOGICAL.AND, buildCondition(and.right));
        }
        if (ctx instanceof ArduinomlParser.OrConditionContext) {
            ArduinomlParser.OrConditionContext or = (ArduinomlParser.OrConditionContext) ctx;
            return new BinaryCondition(buildCondition(or.left), LOGICAL.OR, buildCondition(or.right));
        }
        if (ctx instanceof ArduinomlParser.EdgeConditionContext) {
            ArduinomlParser.EdgeConditionContext edge = (ArduinomlParser.EdgeConditionContext) ctx;
            return new EdgeCondition(resolveSensor(edge.trigger), toEdge(edge.edge));
        }
        ArduinomlParser.SensorConditionContext leaf = (ArduinomlParser.SensorConditionContext) ctx;
        return new SensorCondition(resolveSensor(leaf.trigger), SIGNAL.valueOf(leaf.value.getText()));
    }

    private Sensor resolveSensor(Token trigger) {
        Sensor sensor = sensors.get(trigger.getText());
        if (sensor == null) {
            error(trigger, actuators.containsKey(trigger.getText())
                    ? "'%s' is an actuator, only sensors can be read in a condition"
                    : "unknown sensor '%s' (sensors must be declared before being used)",
                    trigger.getText());
        }
        return sensor;
    }

    /**
     * Edge events: 'pressed' is the rising edge, 'released' the falling one (button wired with a pull-down).
     * As for time units, the grammar accepts any identifier here, so that these words are not reserved.
     */
    private EDGE toEdge(Token edge) {
        switch (edge.getText()) {
            case "pressed":  return EDGE.RISING;
            case "released": return EDGE.FALLING;
            default:
                error(edge, "unknown edge '%s' (expected pressed or released)", edge.getText());
                return null;
        }
    }

    @Override
    public void enterInitial(ArduinomlParser.InitialContext ctx) {
        if (this.theApp.getInitial() != null) {
            error(ctx.getStart(), "state '%s' is marked as initial, but '%s' already is (only one initial state is allowed)",
                    this.currentState.getName(), this.theApp.getInitial().getName());
            return;
        }
        this.theApp.setInitial(this.currentNormalState); // the grammar only allows '->' in a normal state
    }

}
