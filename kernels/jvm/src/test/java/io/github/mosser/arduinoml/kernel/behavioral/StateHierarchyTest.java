package io.github.mosser.arduinoml.kernel.behavioral;

import io.github.mosser.arduinoml.kernel.App;
import org.junit.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.Assert.*;

/**
 * Structure of the states, mirroring the grammar ("state : normalState | errorState",
 * "errorState : fatalError | recoverableError"): the constraints of the exception throwing extension are carried
 * by the types, not by validation rules.
 */
public class StateHierarchyTest {

	@Test
	public void aStateIsEitherNormalOrError() {
		assertTrue(Modifier.isAbstract(State.class.getModifiers()));
		assertTrue(State.class.isAssignableFrom(NormalState.class));
		assertTrue(State.class.isAssignableFrom(ErrorState.class));
	}

	@Test
	public void anErrorIsEitherFatalOrRecoverable() {
		assertTrue(Modifier.isAbstract(ErrorState.class.getModifiers()));
		assertTrue(ErrorState.class.isAssignableFrom(FatalErrorState.class));
		assertTrue(ErrorState.class.isAssignableFrom(RecoverableErrorState.class));
	}

	@Test
	public void onlyNormalStatesAndRecoverableErrorsHaveTransitions() {
		assertTrue(TransitionOwner.class.isAssignableFrom(NormalState.class));
		assertTrue(TransitionOwner.class.isAssignableFrom(RecoverableErrorState.class));
		assertFalse(TransitionOwner.class.isAssignableFrom(FatalErrorState.class));
		for (Method method : FatalErrorState.class.getMethods()) { // includes the methods inherited from State
			assertFalse("a fatal error is a sink, it must not offer " + method.getName(),
					method.getName().contains("Transition"));
		}
	}

	@Test
	public void onlyANormalStateCanBeInitial() throws NoSuchMethodException {
		assertEquals(NormalState.class, App.class.getMethod("getInitial").getReturnType());
	}

	@Test
	public void anErrorStateCanBeTheTargetOfATransition() {
		ErrorState violation = new FatalErrorState("violation", 3);
		NormalState closed = new NormalState();
		closed.getTransitions().add(new TimeTransition(violation, 1000));
		assertSame(violation, closed.getTransitions().get(0).getNext());
	}

	@Test
	public void aRecoverableErrorLeadsBackOrGetsWorse() {
		NormalState closed = new NormalState();
		FatalErrorState violation = new FatalErrorState("violation", 3);
		RecoverableErrorState leftOpen = new RecoverableErrorState("leftOpen", 2);
		leftOpen.getTransitions().add(new TimeTransition(violation, 60000)); // gets worse
		leftOpen.getTransitions().add(new TimeTransition(closed, 1000));     // recovers
		assertEquals(2, leftOpen.getErrorCode());
		assertSame(violation, leftOpen.getTransitions().get(0).getNext());
		assertSame(closed, leftOpen.getTransitions().get(1).getNext());
	}
}
