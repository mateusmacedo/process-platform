package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class AutomationDefinitionTest {

  @Test
  void aMissingNameIsReadAsEmpty() {
    Automation.Definition definition = new Automation.Definition(null, true,
        new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
        List.of());

    assertEquals("", definition.name());
  }
}
