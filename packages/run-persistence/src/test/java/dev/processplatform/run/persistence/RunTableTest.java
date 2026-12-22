package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;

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
}
