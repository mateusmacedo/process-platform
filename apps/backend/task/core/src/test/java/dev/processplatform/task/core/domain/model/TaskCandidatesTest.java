package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;

class TaskCandidatesTest {

  private static List<TaskAssignee> groups(int amount) {
    List<TaskAssignee> groups = new ArrayList<>();
    for (int index = 0; index < amount; index++) {
      groups.add(TaskAssignee.group(
          new GroupRef(GroupKind.GROUP, new GroupId("g-" + index))));
    }
    return groups;
  }

  @Test
  void keepsEachCandidateOnceInTheOrderOfTheKey() {
    TaskCandidates candidates = new TaskCandidates(
        List.of(TaskAssignee.role(BUYERS), TaskAssignee.person(BRUNO),
            TaskAssignee.role(BUYERS), TaskAssignee.group(LEGAL)));

    assertEquals(
        List.of("GROUP#g-legal", "PERSON#p-bruno", "ROLE#role-buyers"),
        candidates.keys());
  }

  @Test
  void theKeysReadBackTheSameCandidates() {
    TaskCandidates candidates = new TaskCandidates(
        List.of(TaskAssignee.group(LEGAL), TaskAssignee.person(ANA)));

    assertEquals(candidates, TaskCandidates.ofKeys(candidates.keys()));
    assertEquals(TaskCandidates.anyone(),
        TaskCandidates.ofKeys(List.of("ANYONE")));
  }

  @Test
  void refusesMoreThanTheLimit() {
    List<TaskAssignee> tooMany = groups(TaskCandidates.MAX + 1);

    assertRefused(Code.INVALID_INPUT, () -> new TaskCandidates(tooMany));
    assertEquals(TaskCandidates.MAX,
        new TaskCandidates(groups(TaskCandidates.MAX)).assignees().size());
  }

  @Test
  void nobodyIsNotAnyMember() {
    TaskCandidates nobody = TaskCandidates.nobody();
    Caller ana = new Caller(ANA, Set.of(BUYERS), Set.of(LEGAL), true);

    assertTrue(nobody.isEmpty());
    assertFalse(nobody.admit(ana));
    assertTrue(TaskCandidates.anyone().admit(ana));
    assertFalse(TaskCandidates.anyone().isEmpty());
    assertNotEquals(TaskCandidates.anyone(), nobody);
  }

  @Test
  void nobodyReadsBackFromNoKey() {
    TaskCandidates nobody = TaskCandidates.nobody();

    assertEquals(List.of(), nobody.keys());
    assertEquals(nobody, TaskCandidates.ofKeys(nobody.keys()));
    assertEquals(List.of(), nobody.people());
    assertFalse(nobody.dependOnMembership());
  }

  @Test
  void anyMemberComesAlone() {
    List<TaskAssignee> mixed = List.of(TaskAssignee.anyone(),
        TaskAssignee.person(ANA));

    assertRefused(Code.INVALID_INPUT, () -> new TaskCandidates(mixed));
    assertEquals(TaskCandidates.anyone(), new TaskCandidates(
        List.of(TaskAssignee.anyone(), TaskAssignee.anyone())));
  }

  @Test
  void onlyRolesAndGroupsDependOnTheMembership() {
    assertFalse(TaskCandidates.anyone().dependOnMembership());
    assertFalse(
        TaskCandidates.of(TaskAssignee.person(ANA)).dependOnMembership());
    assertTrue(
        TaskCandidates.of(TaskAssignee.role(BUYERS)).dependOnMembership());
    assertTrue(new TaskCandidates(
        List.of(TaskAssignee.person(ANA), TaskAssignee.group(LEGAL)))
        .dependOnMembership());
  }

  @Test
  void namesThePeopleIndicatedDirectly() {
    TaskCandidates candidates = new TaskCandidates(
        List.of(TaskAssignee.person(BRUNO), TaskAssignee.group(LEGAL),
            TaskAssignee.person(ANA)));

    assertEquals(List.of(ANA, BRUNO), candidates.people());
    assertEquals(List.of(), TaskCandidates.anyone().people());
  }
}
