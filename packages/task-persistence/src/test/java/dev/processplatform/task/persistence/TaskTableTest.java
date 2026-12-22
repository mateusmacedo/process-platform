package dev.processplatform.task.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskState;

class TaskTableTest {

  @Test
  void readsTheSystemAsTheAuthorOfAPolicy() {
    assertEquals(Actor.system(), TaskTable.actor("system"));
  }

  @Test
  void readsAPersonAsTheAuthorOfADecision() {
    assertEquals(Actor.of(new PersonId("p-ana")), TaskTable.actor("p-ana"));
  }

  @Test
  void refusesAStoredValueOutsideTheEnum() {
    TaskState[] states = TaskState.values();

    assertThrows(IllegalStateException.class,
        () -> TaskTable.stored(states, TaskState::value, "lost"));
  }
}
