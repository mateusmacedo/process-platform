package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.BindingSamples;

class ProcessStartTest {

  @Test
  void readsTheKindByTheNameOfTheContract() {
    assertEquals(Optional.of(ProcessStart.Kind.SIGNAL),
        ProcessStart.Kind.of("signal"));
    assertEquals(Optional.empty(), ProcessStart.Kind.of("conditional"));
  }

  @Test
  void hasTheDefinitionOnlyWhenAnEventStartsIt() {
    Optional<String> none = Optional.empty();
    Optional<String> definition = Optional.of("def-1");

    assertTrue(ProcessStart.plain("n", "Pedido").isPlain());
    assertThrows(IllegalArgumentException.class, () -> new ProcessStart("n",
        "Pedido", ProcessStart.Kind.TIMER, none, none));
    assertThrows(IllegalArgumentException.class, () -> new ProcessStart("n",
        "Pedido", ProcessStart.Kind.NONE, definition, none));
  }

  @Test
  void givesTheMessageNameOnlyOfAMessageStart() {
    assertEquals(Optional.of("pedido"),
        BindingSamples.message("n", "pedido").messageName());
    assertEquals(Optional.empty(),
        BindingSamples.signal("n", "pedido").messageName());
  }

  @Test
  void neverShowsWhatTheEventBrought() {
    Map<String, Object> values = new HashMap<>();
    values.put("cliente", "Maria-segredo");
    values.put("vazio", null);

    RunStartPoint start = RunStartPoint.byEvent("n",
        ProcessStart.Kind.MESSAGE, "def-1", values);
    values.clear();

    assertEquals(2, start.values().size());
    assertTrue(start.toString().contains("values=2"));
    assertFalse(start.toString().contains("Maria-segredo"));
    assertNull(start.withoutValues().values());
    assertTrue(start.withoutValues().toString().contains("values=0"));
  }

  @Test
  void refusesAnOccurrenceWithoutAnId() {
    RunStartPoint start = RunStartPoint.plain("n");

    assertThrows(BoardError.class, () -> new EventOccurrence(" ", start));
  }
}
