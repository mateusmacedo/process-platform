package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AutomationFactTest {

  private static final Occurrence OCCURRENCE = new Occurrence("w-1", "auto-1",
      "p-ana", "2026-12-17T10:00:00Z");

  @Test
  void eachAutomationFactHasItsEventType() {
    assertEquals("automation.created.v1",
        new AutomationFact.AutomationCreated(OCCURRENCE, "b-1", "Regra", true)
            .type());
    assertEquals("automation.changed.v1",
        new AutomationFact.AutomationChanged(OCCURRENCE, "Regra", false)
            .type());
    assertEquals("automation.removed.v1",
        new AutomationFact.AutomationRemoved(OCCURRENCE).type());
  }
}
