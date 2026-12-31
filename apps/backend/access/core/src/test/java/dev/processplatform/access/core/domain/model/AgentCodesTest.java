package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AgentCodesTest {

  @Test
  void readsBackEveryStatusByItsCode() {
    for (AgentStatus status : AgentStatus.values()) {
      assertEquals(status, AgentStatus.fromCode(status.code()));
    }
  }

  @Test
  void refusesAStoredStatusItDoesNotKnow() {
    assertThrows(IllegalStateException.class,
        () -> AgentStatus.fromCode("paused"));
  }
}
