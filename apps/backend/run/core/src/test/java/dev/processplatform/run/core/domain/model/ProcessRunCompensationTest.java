package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.EngineState.Closed;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CompensationCompleted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CompensationStarted;
import dev.processplatform.run.core.domain.model.TaskForm.Resolution;
import dev.processplatform.run.core.domain.model.TaskForm.StepKind;

/**
 * A compensação no cancelamento (ADR 0043): a tarefa que desfaz uma etapa
 * concluída abre como ativação de pessoa com {@code compensationOf}, vira
 * {@code task.dispatched.v1} com o tipo {@code compensation} e sai quando é
 * concluída; a filha cancelada junto com a mãe passa a estar em cancelamento.
 */
class ProcessRunCompensationTest {

  private static final ActivationId UNDO_1 = new ActivationId(
      "compensation-1");
  private static final TaskAssignee FINANCE = new TaskAssignee(
      TaskAssignee.Kind.ROLE, "financeiro");

  private static TaskForm undoForm() {
    return new TaskForm(StepKind.COMPENSATION, Resolution.COMPLETE, List.of(),
        List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.of("Estornar o pagamento"));
  }

  private static CompensationStarted started() {
    return new CompensationStarted(UNDO_1, "pagar", "Pagar", undoForm(),
        Optional.of(FINANCE));
  }

  private static ProcessRun cancelling() {
    return activeRun()
        .requestCancellation(Optional.of("Desistiu"), byAna("k-cancel"))
        .state();
  }

  @Test
  void opensTheTaskThatUndoesTheConcludedStepInTheSameAddress() {
    Change<ProcessRun> opened = cancelling().project(started(),
        bySystem("r-1/compensating"));

    ProcessRun run = opened.state();
    Activation undoing = run.activation(UNDO_1).orElseThrow();
    assertEquals("pagar", undoing.step());
    assertEquals("Desfazer: Pagar", undoing.stepName());
    assertEquals(Activation.Waiting.PERSON, undoing.waiting());
    assertEquals(Optional.of("pagar"), undoing.compensationOf());
    assertEquals(Lifecycle.CANCELLING, run.lifecycle());
    assertEquals(Intervention.Kind.CANCEL,
        run.pending().orElseThrow().kind());
    assertEquals(List.of(
        new RunFact.CompensationStarted(
            occurrence("system", "r-1/compensating"), "compensation-1",
            "pagar", "Pagar"),
        new RunFact.TaskDispatched(occurrence("system", "r-1/compensating"),
            "r-1.compensation-1", "compensation-1", "c-1", "b-1", "p-buy", 2,
            "pagar", "Desfazer: Pagar", undoForm(), Optional.of(FINANCE),
            Optional.empty())),
        opened.facts());
  }

  @Test
  void theChildCancelledWithTheMotherGoesToCancellationWithoutARequest() {
    ProcessRun paused = activeRun().reconcile(new Paused(),
        bySystem("evt-paused")).state();

    ProcessRun active = activeRun().project(started(), bySystem("c-1"))
        .state();
    ProcessRun fromPause = paused.project(started(), bySystem("c-1"))
        .state();

    assertEquals(Lifecycle.CANCELLING, active.lifecycle());
    assertEquals(Optional.empty(), active.pending());
    assertEquals(Lifecycle.CANCELLING, fromPause.lifecycle());
    assertEquals(Optional.empty(), fromPause.pending());
  }

  @Test
  void theConcludedCompensationLeavesTheRun() {
    ProcessRun undoing = cancelling().project(started(), bySystem("c-1"))
        .state();

    Change<ProcessRun> done = undoing.project(
        new CompensationCompleted(UNDO_1, "pagar"), bySystem("e-undo"));

    assertEquals(List.of(), done.state().activations());
    assertEquals(List.of(new RunFact.CompensationCompleted(
        occurrence("system", "e-undo"), "compensation-1", "pagar")),
        done.facts());
  }

  @Test
  void theRepeatedOrLateCompensationChangesNothing() {
    ProcessRun undoing = cancelling().project(started(), bySystem("c-1"))
        .state();
    ProcessRun person = cancelling().project(new InterpreterEffect.StepOpened(
        TOKEN_1, "t", "T", simpleForm(), Optional.empty(),
        Optional.empty()), bySystem("e-1")).state();
    ProcessRun closed = undoing.reconcile(new Closed(Closing.Cause.CANCELLED,
        Optional.empty(), Optional.empty()), bySystem("e-closed")).state();

    assertTrue(undoing.project(started(), bySystem("c-2")).isEmpty());
    assertTrue(closed.project(started(), bySystem("c-2")).isEmpty());
    assertTrue(cancelling().project(new CompensationCompleted(UNDO_1,
        "pagar"), bySystem("e-undo")).isEmpty());
    assertTrue(person.project(new CompensationCompleted(TOKEN_1, "t"),
        bySystem("e-undo")).isEmpty());
    assertTrue(closed.project(new CompensationCompleted(UNDO_1, "pagar"),
        bySystem("e-undo")).isEmpty());
  }

  @Test
  void onlyTheTaskOfAPersonUndoesAStepAndABlankAddressIsLeftOut() {
    Optional<String> undone = Optional.of("pagar");
    Optional<String> blank = Optional.of(" ");
    ActivationId id = new ActivationId("token-9");
    Optional<String> none = Optional.empty();
    Optional<String> milestone = Optional.of("m");

    assertThrows(IllegalArgumentException.class,
        () -> new Activation(id, "s", "S", Activation.Waiting.MILESTONE,
            milestone, Optional.empty(), Optional.empty(), none,
            Optional.empty(), Optional.empty(), Optional.empty(), undone));
    assertFalse(new Activation(id, "s", "S", Activation.Waiting.PERSON,
        Optional.empty(), Optional.empty(), Optional.empty(), none,
        Optional.empty(), Optional.empty(), Optional.empty(), blank)
        .isCompensation());
  }

  @Test
  void theFormOfTheCompensationCarriesWhatToUndo() {
    TaskForm blank = new TaskForm(StepKind.COMPENSATION, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.of(" "));

    assertEquals(Optional.of("Estornar o pagamento"),
        undoForm().description());
    assertEquals(Optional.empty(), blank.description());
    assertEquals("compensation", StepKind.COMPENSATION.value());
  }
}
