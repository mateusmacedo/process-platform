package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.caller;
import static dev.processplatform.task.core.TaskSamples.callerIn;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;

/**
 * Os candidatos com que a tarefa abre: a união dos que o desenho diz, ou
 * ninguém, quando eles não dão em pessoa nenhuma.
 */
class HumanTaskCandidatesTest {

  private static final TaskCandidates SHARED = new TaskCandidates(
      List.of(TaskAssignee.person(BRUNO), TaskAssignee.role(BUYERS),
          TaskAssignee.group(LEGAL)));
  private static final Caller ASSIGNER = new Caller(ANA, Set.of(BUYERS),
      Set.of(LEGAL), true);

  private static Change<HumanTask> opened(TaskCandidates candidates) {
    return HumanTask.open(dispatch(candidates), bySystem("evt-dispatch"));
  }

  private static int countIn(Change<HumanTask> opening) {
    return ((TaskOpened) opening.facts().get(0)).candidateCount();
  }

  @Test
  void anyOfTheCandidatesOfTheDispatchAnswersForTheTask() {
    HumanTask task = opened(SHARED).state();

    assertEquals(SHARED, task.candidates());
    assertTrue(task.isEligible(caller(BRUNO)));
    assertTrue(task.isEligible(caller(ANA, BUYERS)));
    assertTrue(task.isEligible(callerIn(ANA, LEGAL)));
    assertFalse(task.isVisibleTo(caller(ANA)));
  }

  @Test
  void whoClaimsFirstKeepsTheTask() {
    HumanTask task = opened(SHARED).state();
    Caller bruno = caller(BRUNO);
    Authorship late = bySystem("k-late");

    HumanTask claimed = task.claim(caller(ANA, BUYERS), byAna("k-claim"))
        .state();

    assertEquals(Optional.of(ANA), claimed.actualOwner());
    assertRefused(Code.TASK_ALREADY_CLAIMED,
        () -> claimed.claim(bruno, late));
  }

  @Test
  void onlyWhoAssignsTheTasksSeesTheOneOfNobody() {
    HumanTask task = opened(TaskCandidates.nobody()).state();

    assertEquals(TaskState.OPEN, task.state());
    assertFalse(task.isVisibleTo(caller(ANA, BUYERS)));
    assertTrue(task.isVisibleTo(ASSIGNER));
  }

  @Test
  void nobodyClaimsNorDecidesTheTaskOfNobodyNotEvenWhoAssignsIt() {
    HumanTask task = opened(TaskCandidates.nobody()).state();
    TaskDecision approval = choose("x-ok");
    Authorship by = byAna("k-1");

    assertFalse(task.isEligible(ASSIGNER));
    assertRefused(Code.NOT_ELIGIBLE, () -> task.claim(ASSIGNER, by));
    assertRefused(Code.NOT_ASSIGNEE,
        () -> task.decide(approval, ASSIGNER, by, EXPRESSIONS));
  }

  @Test
  void theOpenedFactCountsTheCandidates() {
    assertEquals(3, countIn(opened(SHARED)));
    assertEquals(1, countIn(opened(TaskCandidates.anyone())));
    assertEquals(0, countIn(opened(TaskCandidates.nobody())));
  }

  @Test
  void indicatingSomeoneGivesTheTaskOfNobodyToThem() {
    HumanTask task = opened(TaskCandidates.nobody()).state();
    TaskCandidates bruno = TaskCandidates.of(TaskAssignee.person(BRUNO));

    HumanTask assigned = task.reassign(bruno, byAna("k-assign")).state();

    assertEquals(bruno, assigned.candidates());
    assertTrue(assigned.isEligible(caller(BRUNO)));
  }

  @Test
  void theIndicationSaysAtLeastOneCandidate() {
    HumanTask task = opened(SHARED).state();
    TaskCandidates nobody = TaskCandidates.nobody();
    Authorship by = byAna("k-assign");

    assertRefused(Code.INVALID_INPUT, () -> task.reassign(nobody, by));
  }

  @Test
  void theTaskOfTheNewVersionInheritsThatNobodyAnswersForIt() {
    HumanTask predecessor = opened(TaskCandidates.nobody()).state();
    HumanTask next = opened(TaskCandidates.anyone()).state();

    HumanTask inherited = next.inherit(predecessor, bySystem("evt-migrated"))
        .state();

    assertEquals(TaskCandidates.nobody(), inherited.candidates());
  }
}
