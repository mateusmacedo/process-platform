package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.OfferedStep;

class DataContextTest {

  @Test
  void findsAStepByItsKeyInTheContext() {
    OfferedStep step = new OfferedStep("n", "pedido", "Pedido", List.of());
    DataContext context = new DataContext(List.of(step), null, null);

    assertEquals(step, context.step("pedido").get());
    assertTrue(context.step("outro").isEmpty());
  }
}
