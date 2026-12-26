package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.approvalForm;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.TaskCandidate.Kind;

/** Os candidatos da etapa aberta até o pedido de abertura da tarefa. */
class TaskCandidatesTest {

  private static TaskDispatched dispatched(StepOpened opened) {
    return (TaskDispatched) activeRun().project(opened, bySystem("evt-1"))
        .facts().get(0);
  }

  private static StepOpened openedTo(Optional<TaskCandidates> candidates) {
    return new StepOpened(TOKEN_1, "n-approve", "Aprovar compra",
        approvalForm(), Optional.empty(), Optional.empty(), candidates);
  }

  @Test
  void theDispatchedTaskCarriesTheCandidatesOfTheStep() {
    Optional<TaskCandidates> shared = Optional.of(new TaskCandidates(
        List.of(new TaskCandidate(Kind.PERSON, "p-ana"),
            new TaskCandidate(Kind.UNIT, "u-1"))));

    assertEquals(shared, dispatched(openedTo(shared)).candidates());
  }

  @Test
  void theTaskOfNobodyIsNotTheOneWithoutCandidates() {
    Optional<TaskCandidates> nobody = Optional
        .of(new TaskCandidates(List.of()));
    StepOpened withoutThem = new StepOpened(TOKEN_1, "n-approve",
        "Aprovar compra", approvalForm(), Optional.empty(),
        Optional.empty());

    assertEquals(nobody, dispatched(openedTo(nobody)).candidates());
    assertEquals(Optional.empty(), dispatched(withoutThem).candidates());
  }

  @Test
  void theCandidateNamesItsKindAsTheMessageAndRefusesABlankId() {
    assertEquals(List.of("person", "role", "group", "position", "unit"),
        Arrays.stream(Kind.values()).map(Kind::value).toList());
    assertThrows(IllegalArgumentException.class,
        () -> new TaskCandidate(Kind.GROUP, " "));
    assertThrows(NullPointerException.class,
        () -> new TaskCandidate(null, "g-1"));
  }
}
