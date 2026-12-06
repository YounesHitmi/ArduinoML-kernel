package io.github.mosser.arduinoml.kernel.generator;

import io.github.mosser.arduinoml.kernel.behavioral.*;
import io.github.mosser.arduinoml.kernel.structural.*;
import io.github.mosser.arduinoml.kernel.App;

import java.util.HashMap;
import java.util.Map;

public abstract class Visitor<T> {

	public abstract void visit(App app);

	public abstract void visit(NormalState state);
	public abstract void visit(FatalErrorState state);
	public abstract void visit(RecoverableErrorState state);
	public abstract void visit(SignalTransition transition);
	public abstract void visit(TimeTransition transition);
	public abstract void visit(SensorCondition condition);
	public abstract void visit(EdgeCondition condition);
	public abstract void visit(BinaryCondition condition);
	public abstract void visit(NotCondition condition);
	public abstract void visit(Action action);
	public abstract void visit(BlinkAction action);

	public abstract void visit(Actuator actuator);
	public abstract void visit(Sensor sensor);


	/***********************
	 ** Helper mechanisms **
	 ***********************/

	protected Map<String,Object> context = new HashMap<>();

	protected T result;

	public T getResult() {
		return result;
	}

}

