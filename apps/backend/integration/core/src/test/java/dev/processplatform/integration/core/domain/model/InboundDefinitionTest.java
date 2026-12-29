package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

class InboundDefinitionTest {

  @Test
  void aCardDefinitionKeepsItsBoardAndLane() {
    InboundDefinition definition = InboundDefinition.of(" Financeiro ",
        InboundKind.CREATE_CARD, " board-1 ", "lane-1", true);

    assertEquals("Financeiro", definition.name());
    assertEquals("board-1", definition.target().boardId());
    assertEquals("lane-1", definition.target().columnId());
  }

  @Test
  void aSignalDefinitionHasNoTarget() {
    InboundDefinition definition = InboundDefinition.of("Pipeline",
        InboundKind.SIGNAL_RUN, null, null, false);

    assertNull(definition.target().boardId());
    assertNull(definition.target().columnId());
    assertEquals(false, definition.enabled());
  }

  @Test
  void aSignalDefinitionWithATargetIsRefused() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("Pipeline", InboundKind.SIGNAL_RUN,
            "board-1", null, true));

    assertEquals(IntegrationError.Code.INBOUND_INTEGRATION_INVALID,
        error.code());
    assertEquals("target", error.fields().get(0).name());
  }

  @Test
  void aSignalDefinitionWithOnlyALaneIsRefused() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("Pipeline", InboundKind.SIGNAL_RUN, null,
            "lane-1", true));

    assertEquals("target", error.fields().get(0).name());
  }

  @Test
  void aCardDefinitionNeedsBoardAndLane() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("Financeiro", InboundKind.CREATE_CARD,
            " ", null, true));

    assertEquals(2, error.fields().size());
    assertEquals("boardId", error.fields().get(0).name());
    assertEquals("columnId", error.fields().get(1).name());
  }

  @Test
  void aMissingKindAndFlagAreRefusedTogether() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("Financeiro", null, null, null, null));

    assertEquals(2, error.fields().size());
    assertEquals("kind", error.fields().get(0).name());
    assertEquals("enabled", error.fields().get(1).name());
  }

  @Test
  void aBlankOrLongOrControlNameIsRefused() {
    IntegrationError blank = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of(null, InboundKind.SIGNAL_RUN, null, null,
            true));
    String longName = "x".repeat(81);
    IntegrationError tooLong = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of(longName, InboundKind.SIGNAL_RUN, null, null,
            true));
    IntegrationError control = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("ab\ncd", InboundKind.SIGNAL_RUN, null,
            null, true));

    assertEquals("name", blank.fields().get(0).name());
    assertEquals("name", tooLong.fields().get(0).name());
    assertEquals("name", control.fields().get(0).name());
  }

  @Test
  void changingNameAndFlagKeepsKindAndTarget() {
    InboundDefinition definition = InboundDefinition.of("Financeiro",
        InboundKind.CREATE_CARD, "board-1", "lane-1", true);

    InboundDefinition changed = definition.withNameAndEnabled("Novo", false);

    assertEquals("Novo", changed.name());
    assertEquals(false, changed.enabled());
    assertEquals(InboundKind.CREATE_CARD, changed.kind());
    assertEquals("board-1", changed.target().boardId());
  }
}
