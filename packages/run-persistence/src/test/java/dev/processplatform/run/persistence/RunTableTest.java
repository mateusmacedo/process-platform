package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceId;

class RunTableTest {

  @Test
  void readsTheSystemAsTheAuthorOfAPolicy() {
    assertEquals(Actor.system(), RunTable.actor("system"));
  }

  @Test
  void readsAPersonAsTheAuthorOfARequest() {
    assertEquals(Actor.of(new PersonId("p-ana")), RunTable.actor("p-ana"));
  }

  @Test
  void refusesAStoredValueOutsideTheEnum() {
    Lifecycle[] lifecycles = Lifecycle.values();

    assertThrows(IllegalStateException.class,
        () -> RunTable.stored(lifecycles, Lifecycle::value, "sleeping"));
  }

  @Test
  void theStartsOfTheWorkspaceHaveTheirOwnPartitions() {
    WorkspaceId workspace = new WorkspaceId("w-1");

    assertEquals("WS#w-1#STARTS", RunTable.startBindings(workspace));
    assertEquals("WS#w-1#STARTS#BOARD#b-1",
        RunTable.lastStarts(workspace, new BoardId("b-1")));
    assertEquals("WS#w-1#OCCURRENCE#evt-1",
        RunTable.startOccurrences(workspace, "evt-1"));
    assertEquals("WS#w-1#CORRELATION#p-buy",
        RunTable.startKeys(workspace, "p-buy"));
  }
}
