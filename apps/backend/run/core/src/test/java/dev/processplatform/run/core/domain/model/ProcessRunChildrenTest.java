package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ChildClosed;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ChildStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

/**
 * A execução filha (ADR 0043): a gravação que herda da mãe, a mãe que espera
 * a filha numa ativação {@code child} e a recusa de pausar e retomar a
 * filha.
 */
class ProcessRunChildrenTest {

  private static final RunId CHILD = RunId.childOf(RUN, TOKEN_1);
  private static final ProcessRef CALLED = new ProcessRef("p-pay", 3);

  private static ChildStart start() {
    return new ChildStart(WORKSPACE, CHILD, new ParentRun(RUN, TOKEN_1),
        CALLED);
  }

  private static ProcessRun child() {
    return ProcessRun.startChild(start(), activeRun(),
        Optional.of("Pagamento"), bySystem("r-1.token-1/recorded")).state();
  }

  private static ProcessRun waiting() {
    return activeRun().project(new ChildStarted(TOKEN_1, "sp", "Pagar",
        CHILD, CALLED), bySystem("evt-1")).state();
  }

  @Test
  void theIdOfTheChildIsTheIdOfTheMotherAndOfTheActivation() {
    assertEquals(new RunId("r-1.token-1"), RunId.childOf(RUN, TOKEN_1));
  }

  @Test
  void theChildInheritsTheCardTheBoardAndTheBindingWithoutMilestones() {
    ProcessRun mother = activeRun();
    Change<ProcessRun> recorded = ProcessRun.startChild(start(), mother,
        Optional.of("Pagamento"), bySystem("r-1.token-1/recorded"));

    ProcessRun child = recorded.state();
    assertEquals(CHILD, child.id());
    assertEquals(mother.card(), child.card());
    assertEquals(mother.board(), child.board());
    assertEquals(mother.binding(), child.binding());
    assertEquals(mother.trigger(), child.trigger());
    assertEquals(mother.cardAssignee(), child.cardAssignee());
    assertEquals(CALLED, child.process());
    assertEquals(Optional.of("Pagamento"), child.processName());
    assertEquals(List.of(), child.milestones());
    assertEquals(Lifecycle.ACTIVE, child.lifecycle());
    assertEquals(Optional.of(new ParentRun(RUN, TOKEN_1)), child.parent());
    assertTrue(child.isChild());
    assertFalse(mother.isChild());
    assertEquals(List.of(new RunFact.RunStarted(new Occurrence("w-1",
        "r-1.token-1", "system", "r-1.token-1/recorded",
        "2026-12-10T12:00:00Z"), "c-1", "b-1", "p-pay", 3, "k-buy", 3,
        "column")), recorded.facts());
  }

  @Test
  void theChildRefusesThePauseAndTheResumptionButAcceptsTheCancellation() {
    ProcessRun child = child();

    assertRefused(Code.RUN_IS_CHILD,
        () -> child.requestPause(Optional.empty(), byAna("k-pause")));
    assertRefused(Code.RUN_IS_CHILD,
        () -> child.requestResumption(Optional.empty(), byAna("k-resume")));
    assertEquals(Lifecycle.CANCELLING, child
        .requestCancellation(Optional.empty(), byAna("k-cancel")).state()
        .lifecycle());
  }

  @Test
  void theMotherWaitsForTheChildInTheActivationOfTheStep() {
    Change<ProcessRun> started = activeRun().project(new ChildStarted(TOKEN_1,
        "sp", "Pagar", CHILD, CALLED), bySystem("evt-1"));

    Activation activation = started.state().activations().get(0);
    assertEquals(Activation.Waiting.CHILD, activation.waiting());
    assertEquals(Optional.of(CHILD), activation.childRun());
    assertEquals(List.of(new RunFact.ChildStarted(
        occurrence("system", "evt-1"), "token-1", "sp", "Pagar",
        "r-1.token-1", "p-pay", 3)), started.facts());
    assertTrue(started.state().project(new ChildStarted(TOKEN_1, "sp",
        "Pagar", CHILD, CALLED), bySystem("evt-1")).isEmpty());
  }

  @Test
  void theChildThatClosesTakesTheWaitOutOfTheMother() {
    Change<ProcessRun> closed = waiting().project(new ChildClosed(TOKEN_1,
        CHILD, Closing.Cause.CANCELLED), bySystem("evt-2"));

    assertEquals(List.of(), closed.state().activations());
    assertEquals(List.of(new RunFact.ChildClosed(occurrence("system",
        "evt-2"), "token-1", "r-1.token-1", "cancelled")), closed.facts());
    assertTrue(closed.state().project(new ChildClosed(TOKEN_1, CHILD,
        Closing.Cause.COMPLETED), bySystem("evt-3")).isEmpty());
  }

  @Test
  void theWaitThatLeavesWithoutTheEndOfTheChildIsWithdrawn() {
    Change<ProcessRun> withdrawn = waiting().project(new StepWithdrawn(
        TOKEN_1, "sp", "Pagar", StepWithdrawn.Reason.INTERRUPTED),
        bySystem("evt-2"));

    assertEquals(List.of(), withdrawn.state().activations());
    assertEquals(List.of(new RunFact.ChildWithdrawn(occurrence("system",
        "evt-2"), "token-1", "r-1.token-1", "interrupted")),
        withdrawn.facts());
  }

  @Test
  void aClosedMotherIgnoresTheChild() {
    ProcessRun closed = waiting().reconcile(new EngineState.Closed(
        Closing.Cause.CANCELLED, Optional.empty(), Optional.empty()),
        bySystem("evt-close")).state();

    assertTrue(closed.project(new ChildStarted(TOKEN_1, "sp", "Pagar", CHILD,
        CALLED), bySystem("evt-1")).isEmpty());
    assertTrue(closed.project(new ChildClosed(TOKEN_1, CHILD,
        Closing.Cause.COMPLETED), bySystem("evt-2")).isEmpty());
    assertEquals(Optional.of(new ParentRun(RUN, TOKEN_1)), child()
        .reconcile(new EngineState.Closed(Closing.Cause.FAILED,
            Optional.empty(), Optional.of("Quebrou")), bySystem("evt-done"))
        .state().parent());
  }

  @Test
  void onlyTheWaitForAChildHasAChildRun() {
    Optional<RunId> child = Optional.of(CHILD);

    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "sp", "Pagar", Activation.Waiting.CHILD,
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty()));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "sp", "Pagar",
            Activation.Waiting.PERSON, Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), child));
  }
}
