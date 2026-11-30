package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.App;
import org.junit.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.Assert.*;

/**
 * Structure of the states, mirroring the grammar ("state : normalState | errorState"):
 * the constraints of the exception throwing extension are carried by the types, not by validation rules.
 */
public class StateHierarchyTest {

	@Test
	public void aStateIsEitherNormalOrError() {
		assertTrue(Modifier.isAbstract(State.class.getModifiers()));
		assertTrue(State.class.isAssignableFrom(NormalState.class));
		assertTrue(State.class.isAssignableFrom(ErrorState.class));
	}

	@Test
	public void onlyNormalStatesHaveTransitions() throws NoSuchMethodException {
		assertNotNull(NormalState.class.getMethod("getTransitions"));
		for (Method method : ErrorState.class.getMethods()) { // includes the methods inherited from State
			assertFalse("an error state is a sink, it must not offer " + method.getName(),
					method.getName().contains("Transition"));
		}
	}

	@Test
	public void onlyANormalStateCanBeInitial() throws NoSuchMethodException {
		assertEquals(NormalState.class, App.class.getMethod("getInitial").getReturnType());
	}

	@Test
	public void anErrorStateCanBeTheTargetOfATransition() {
		ErrorState violation = new ErrorState("violation", 3);
		NormalState closed = new NormalState();
		closed.getTransitions().add(new TimeTransition(violation, 1000));
		assertSame(violation, closed.getTransitions().get(0).getNext());
	}
}
