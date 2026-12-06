package main.groovy.groovuinoml.dsl

import io.github.mosser.arduinoml.kernel.NamedElement
import io.github.mosser.arduinoml.kernel.behavioral.Action
import io.github.mosser.arduinoml.kernel.behavioral.BinaryCondition
import io.github.mosser.arduinoml.kernel.behavioral.BlinkAction
import io.github.mosser.arduinoml.kernel.behavioral.Condition
import io.github.mosser.arduinoml.kernel.behavioral.EDGE
import io.github.mosser.arduinoml.kernel.behavioral.EdgeCondition
import io.github.mosser.arduinoml.kernel.behavioral.ErrorState
import io.github.mosser.arduinoml.kernel.behavioral.FatalErrorState
import io.github.mosser.arduinoml.kernel.behavioral.LOGICAL
import io.github.mosser.arduinoml.kernel.behavioral.NormalState
import io.github.mosser.arduinoml.kernel.behavioral.NotCondition
import io.github.mosser.arduinoml.kernel.behavioral.SensorCondition
import io.github.mosser.arduinoml.kernel.behavioral.SignalTransition
import io.github.mosser.arduinoml.kernel.behavioral.State
import io.github.mosser.arduinoml.kernel.behavioral.TimeTransition
import io.github.mosser.arduinoml.kernel.behavioral.TransitionOwner
import io.github.mosser.arduinoml.kernel.structural.Actuator
import io.github.mosser.arduinoml.kernel.structural.Sensor
import io.github.mosser.arduinoml.kernel.structural.SIGNAL

abstract class GroovuinoMLBasescript extends Script {

	// sensor "name" pin n [debounce delay]
	def sensor(String name) {
		def declare = { n ->
			Sensor sensor = ((GroovuinoMLBinding)this.getBinding()).getGroovuinoMLModel().createSensor(name, n)
			// configurable debounce: debounce 50.ms | debounce 0.1.s (200 ms when omitted)
			[debounce: { delay ->
				if (!(delay instanceof Delay)) {
					throw new IllegalArgumentException("Missing time unit in 'debounce ${delay}' of sensor '${name}': write debounce ${delay}.ms or debounce ${delay}.s")
				}
				sensor.setDebounce(((Delay) delay).getInMillis())
			}]
		}
		[pin: declare, onPin: declare]
	}
	
	// actuator "name" pin n [signals errors]
	def actuator(String name) {
		[pin: { n ->
			((GroovuinoMLBinding)this.getBinding()).getGroovuinoMLModel().createActuator(name, n)
			// exception throwing: this actuator is the error LED, blinking the code of the error states
			[signals: { role ->
				if (role != 'errors') {
					throw new IllegalArgumentException("Unknown role '${role}' for actuator '${name}': write ${name} pin ${n} signals errors")
				}
				((GroovuinoMLBinding)this.getBinding()).getGroovuinoMLModel().setErrorLed(name)
			}]
		}]
	}

	// state "name" means actuator becomes signal [and actuator becomes signal]*n
	def state(String name) {
		List<Action> actions = new ArrayList<Action>()
		((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().createState(name, actions)
		[means: actionChain(actions)]
	}

	// error "name" code n [means actuator becomes signal [and actuator becomes signal]*n]
	// exception throwing: a sink state where the error LED blinks n times, then stays off, and so on
	def error(String name) {
		[code: { n ->
			List<Action> actions = new ArrayList<Action>()
			((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().createErrorState(name, errorCode(name, n), actions)
			[means: actionChain(actions)]
		}]
	}

	// recoverableError "name" code n [means actuator becomes signal [and actuator becomes signal]*n]
	// exception throwing: an error state that is left by its transitions, declared with 'from' as for a normal state
	def recoverableError(String name) {
		[code: { n ->
			List<Action> actions = new ArrayList<Action>()
			((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().createRecoverableErrorState(name, errorCode(name, n), actions)
			[means: actionChain(actions)]
		}]
	}

	protected Integer errorCode(String name, n) {
		if (!(n instanceof Integer)) {
			throw new IllegalArgumentException("The code of error state '${name}' must be an integer, not '${n}'")
		}
		(Integer) n
	}

	// actuator becomes signal [and actuator becomes signal]*n : each pair is added to 'actions'
	// temporal action: actuator blinks 250.ms (HIGH then LOW, switched every 250 ms), anywhere in the chain
	protected def actionChain(List<Action> actions) {
		// recursive closure to allow multiple and statements
		def closure
		closure = { actuator ->
			[becomes: { signal ->
				Action action = new Action()
				action.setActuator(actuator instanceof String ? (Actuator)((GroovuinoMLBinding)this.getBinding()).getVariable(actuator) : (Actuator)actuator)
				action.setValue(asSignal(signal))
				actions.add(action)
				[and: closure]
			},
			blinks: { period ->
				if (!(period instanceof Delay)) {
					throw new IllegalArgumentException("Missing time unit in 'blinks ${period}': write blinks ${period}.ms or blinks ${period}.s")
				}
				Object target = actuator instanceof String ? ((GroovuinoMLBinding)this.getBinding()).getVariable(actuator) : actuator
				if (!(target instanceof Actuator)) {
					String name = target instanceof NamedElement ? ((NamedElement) target).getName() : String.valueOf(target)
					throw new IllegalArgumentException("'${name}' is not an actuator: only an actuator can blink")
				}
				actions.add(new BlinkAction((Actuator) target, ((Delay) period).getInMillis()))
				[and: closure]
			}]
		}
		closure
	}
	
	// initial state
	def initial(state) {
		((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().setInitialState(asNormalState(state, "cannot be the initial state (only a normal state can be initial)"))
	}

	// any state, given by its name or by itself: the target of a transition can be a normal or an error state
	protected State asState(state) {
		state instanceof String ? (State)((GroovuinoMLBinding)this.getBinding()).getVariable(state) : (State)state
	}

	// a normal state: only a normal state can be initial (as in the kernel and the grammar)
	protected NormalState asNormalState(state, String forbidden) {
		State s = asState(state)
		if (s instanceof ErrorState) {
			throw new IllegalArgumentException("Error state '${s.getName()}' ${forbidden}")
		}
		(NormalState) s
	}

	// the source of a transition: a normal state or a recoverable error (a fatal error is a sink)
	protected TransitionOwner asTransitionOwner(state) {
		State s = asState(state)
		if (s instanceof FatalErrorState) {
			throw new IllegalArgumentException("Error state '${s.getName()}' cannot have outgoing transitions "
					+ "(a fatal error is a sink: declare it with recoverableError to be able to leave it)")
		}
		(TransitionOwner) s
	}
	
	// from state1 to state2 when <condition>
	// from state1 to state2 after delay [when <condition> within window]
	//
	// <condition> ::= <term> [(and|or) <term>]*      ('and' binds tighter than 'or')
	// <term>      ::= sensor becomes signal           (a level: holds as long as the sensor has this value)
	//               | sensor becomes pressed|released (an edge event: holds once, when the sensor has just changed)
	//               | allOf(sensor: signal, ...)      (all must hold, i.e. a parenthesized 'and' group)
	//               | anyOf(sensor: signal, ...)      (one must hold, i.e. a parenthesized 'or' group)
	//               | not(sensor: signal) | not(group)  (negation of a level or of a group, but not of an edge)
	def from(state1) {
		[to: { state2 ->
			[when: { term ->
				SignalTransition transition = ((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().createSignalTransition(
						asTransitionOwner(state1), asState(state2))
				ConditionChain chain = new ConditionChain(transition)
				readTerm(term, { Condition c -> chain.first(c) }, chain)
			},
			// temporal transition: after 800.ms | after 2.s (the unit is mandatory, as in the external DSL)
			after: { delay ->
				if (!(delay instanceof Delay)) {
					throw new IllegalArgumentException("Missing time unit in 'after ${delay}': write after ${delay}.ms or after ${delay}.s")
				}
				TimeTransition transition = ((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().createTransition(
						asTransitionOwner(state1), asState(state2),
						((Delay) delay).getInMillis())
				// optional condition, checked during a time window: after 800.ms when <condition> within 500.ms
				[when: { term ->
					ConditionChain chain = new ConditionChain(transition)
					readTerm(term, { Condition c -> chain.first(c) }, chain)
				}]
			}]
		}]
	}

	// reads one term of a condition, gives it to 'consumer', then offers the 'and' / 'or' connectors
	protected def readTerm(term, Closure consumer, ConditionChain chain) {
		if (term instanceof Condition) { // allOf(...) / anyOf(...)
			consumer(term)
			return connectors(chain)
		}
		Sensor sensor = asSensor(term)
		[becomes: { value ->
			consumer(leaf(sensor, value))
			connectors(chain)
		}]
	}

	protected def connectors(ConditionChain chain) {
		[and:    { term -> readTerm(term, { Condition c -> chain.and(c) }, chain) },
		 or:     { term -> readTerm(term, { Condition c -> chain.or(c) }, chain) },
		 within: { window -> setWindow(chain.getTimer(), window) }]
	}

	// within 500.ms : ends the condition of a temporal transition (a missing window is reported by the validator)
	protected void setWindow(TimeTransition timer, window) {
		if (timer == null) {
			throw new IllegalArgumentException("'within' only applies to temporal transitions: from a to b after 800.ms when <condition> within 500.ms")
		}
		if (!(window instanceof Delay)) {
			throw new IllegalArgumentException("Missing time unit in 'within ${window}': write within ${window}.ms or within ${window}.s")
		}
		timer.setWindow(((Delay) window).getInMillis())
	}

	// allOf(button1: high, button2: high) <=> (button1 is high and button2 is high)
	// sub-groups can be given as positional arguments: anyOf(allOf(b1: high, b2: high), door: high)
	def allOf(Map sensorValues, Object... subConditions) {
		combine(LOGICAL.AND, sensorValues, subConditions)
	}

	def allOf(Object... subConditions) {
		combine(LOGICAL.AND, [:], subConditions)
	}

	// anyOf(button1: low, button2: low) <=> (button1 is low or button2 is low)
	def anyOf(Map sensorValues, Object... subConditions) {
		combine(LOGICAL.OR, sensorValues, subConditions)
	}

	def anyOf(Object... subConditions) {
		combine(LOGICAL.OR, [:], subConditions)
	}

	// not(button: high), not(anyOf(button1: high, button2: high)) : negates exactly one condition
	// (a negated edge is reported by the validator, as in the external DSL)
	def not(Map sensorValues, Object... subConditions) {
		negate(sensorValues, subConditions)
	}

	def not(Object... subConditions) {
		negate([:], subConditions)
	}

	protected Condition negate(Map sensorValues, Object[] subConditions) {
		if (sensorValues.size() + subConditions.length != 1) {
			throw new IllegalArgumentException("not: exactly one condition is expected, write not(sensor: signal), not(allOf(...)) or not(anyOf(...))")
		}
		if (sensorValues) {
			Map.Entry only = sensorValues.entrySet().first()
			return new NotCondition(leaf(asSensor(only.key), only.value))
		}
		if (!(subConditions[0] instanceof Condition)) {
			def given = subConditions[0]
			String name = (given instanceof NamedElement) ? ((NamedElement) given).getName() : String.valueOf(given)
			throw new IllegalArgumentException("not: '${name}' is not a condition (write not(sensor: signal), not(allOf(...)) or not(anyOf(...)))")
		}
		new NotCondition((Condition) subConditions[0])
	}

	protected Condition combine(LOGICAL operator, Map sensorValues, Object[] subConditions) {
		List<Condition> terms = []
		sensorValues.each { sensor, value -> terms.add(leaf(asSensor(sensor), value)) }
		subConditions.each { c ->
			if (!(c instanceof Condition)) {
				throw new IllegalArgumentException("${operator == LOGICAL.AND ? 'allOf' : 'anyOf'}: '${c}' is not a condition (expected sensor: signal or allOf/anyOf)")
			}
			terms.add((Condition) c)
		}
		if (terms.isEmpty()) {
			throw new IllegalArgumentException("${operator == LOGICAL.AND ? 'allOf' : 'anyOf'}: at least one condition is expected")
		}
		terms.tail().inject(terms.head()) { Condition acc, Condition c -> new BinaryCondition(acc, operator, c) }
	}

	protected Sensor asSensor(sensor) {
		Object value = sensor
		if (sensor instanceof String) {
			GroovuinoMLBinding binding = (GroovuinoMLBinding) this.getBinding()
			value = binding.hasVariable(sensor) ? binding.getVariable(sensor) : null
		}
		if (value instanceof Sensor) {
			return (Sensor) value
		}
		String name = (sensor instanceof NamedElement) ? ((NamedElement) sensor).getName() : String.valueOf(sensor)
		throw new IllegalArgumentException(value == null
				? "Unknown sensor '${name}' (sensors must be declared with: sensor \"${name}\" pin n)"
				: "'${name}' is not a sensor")
	}

	// value of an action: an actuator can only become high or low
	protected SIGNAL asSignal(signal) {
		Object value = resolveWord(signal)
		if (value instanceof SIGNAL) {
			return (SIGNAL) value
		}
		if (value instanceof EDGE) {
			throw new IllegalArgumentException("'${EDGE_WORDS[value]}' is an edge, it can only be read on a sensor: an actuator becomes high or low")
		}
		checkNotShadowed(value)
		throw new IllegalArgumentException("Unknown signal '${signal}' (expected high or low)")
	}

	// a leaf of a condition: sensor becomes high|low (a level) or sensor becomes pressed|released (an edge event)
	protected Condition leaf(Sensor sensor, value) {
		Object word = resolveWord(value)
		if (word instanceof SIGNAL) {
			return new SensorCondition(sensor, (SIGNAL) word)
		}
		if (word instanceof EDGE) {
			return new EdgeCondition(sensor, (EDGE) word)
		}
		checkNotShadowed(word)
		throw new IllegalArgumentException("Unknown signal '${value}' (expected high, low, pressed or released)")
	}

	// the words of the DSL, as written by the user ('pressed' is the rising edge, 'released' the falling one)
	protected static final Map<EDGE, String> EDGE_WORDS = [(EDGE.RISING): 'pressed', (EDGE.FALLING): 'released']
	protected static final Map<String, String> SIGNAL_WORDS = [high: 'a signal', low: 'a signal', pressed: 'an edge', released: 'an edge']

	// a word given with quotes ("high") is looked up like the same word without quotes (high)
	protected Object resolveWord(word) {
		GroovuinoMLBinding binding = (GroovuinoMLBinding) this.getBinding()
		word instanceof String && binding.hasVariable(word) ? binding.getVariable(word) : word
	}

	/**
	 * The words of the DSL (high, low, pressed, released) are variables, like the names declared by the user:
	 * declaring 'state "released"' replaces the edge by the state in the rest of the script.
	 * Reading such an element where a signal or an edge is expected deserves a clear message.
	 */
	protected void checkNotShadowed(value) {
		if (value instanceof NamedElement && SIGNAL_WORDS.containsKey(((NamedElement) value).getName())) {
			String name = ((NamedElement) value).getName()
			String kind = value instanceof State ? 'state' : value instanceof Sensor ? 'sensor' : 'actuator'
			throw new IllegalArgumentException("'${name}' is a ${kind} here, so it cannot be used as ${SIGNAL_WORDS[name]}: rename the ${kind}")
		}
	}

	// export name: validates the model and generates its code (written by the GroovuinoML main)
	def export(String name) {
		((GroovuinoMLBinding) this.getBinding()).getGroovuinoMLModel().export(name)
	}
	
	// disable run method while running
	int count = 0
	abstract void scriptBody()
	def run() {
		if(count == 0) {
			count++
			scriptBody()
		} else {
			println "Run method is disabled"
		}
	}
}
