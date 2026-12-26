package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ProcessStartTest {

  private static ProcessStart only(Node start) {
    return ProcessStart.of(alternatives(start)).getFirst();
  }

  @Test
  void listsTheStartsInTheOrderOfTheDrawing() {
    List<ProcessStart> starts = ProcessStart.of(alternatives(
        byMessage("sm", "pedido"), plain("s"), bySignal("ss", "parada")));

    assertEquals(List.of("sm", "s", "ss"),
        starts.stream().map(ProcessStart::node).toList());
  }

  @Test
  void thePlainStartHasNoTrigger() {
    ProcessStart start = only(plain("s"));

    assertTrue(start.isPlain());
    assertNull(start.trigger());
    assertNull(start.definition());
    assertNull(start.eventName());
    assertNull(start.timer());
  }

  @Test
  void theStartByMessageCarriesTheNameOfTheMessage() {
    ProcessStart start = only(byMessage("sm", "pedido"));

    assertFalse(start.isPlain());
    assertEquals(EventDefinition.Type.MESSAGE, start.trigger());
    assertEquals("def-sm", start.definition());
    assertEquals(MessageGraphs.ORDER, start.eventName());
  }

  @Test
  void theStartBySignalCarriesTheNameOfTheSignal() {
    ProcessStart start = only(bySignal("ss", "parada"));

    assertEquals(EventDefinition.Type.SIGNAL, start.trigger());
    assertEquals(SignalGraphs.STOP, start.eventName());
  }

  @Test
  void theStartByTimeCarriesItsDefinition() {
    ProcessStart start = only(byCycle("st", "R/P1D"));

    assertEquals(EventDefinition.Type.TIMER, start.trigger());
    assertNull(start.eventName());
    assertEquals("R/P1D", start.timer().timeCycle());
  }

  @Test
  void theDraftWithoutTheMessageHasNoEventName() {
    assertNull(only(byMessage("sm", null)).eventName());
  }

  @Test
  void theDefinitionMayComeFromTheDeclarations() {
    EventDefinition daily = EventDefinition.TimerDefinition.every("diario",
        "R/P1D");
    Graph process = alternatives(
        plain("s").with(NodeField.EVENT_DEFINITION_REFS, List.of("diario")));
    Declarations own = process.declarations();
    Graph declared = process.withDeclarations(new Declarations(
        own.itemDefinitions(), own.errors(), List.of(daily),
        own.escalations(), own.signals(), own.messages()));

    ProcessStart start = ProcessStart.of(declared).getFirst();

    assertEquals("diario", start.definition());
    assertEquals(daily, start.timer());
  }

  @Test
  void theStartsOfASubprocessAreNotStartsOfTheProcess() {
    Graph process = TestGraphs.around(
        RunGraphs.subprocess("sp", alternatives(plain("inner"))));

    assertFalse(ProcessStart.of(process).stream()
        .anyMatch(start -> start.node().equals("inner")));
  }

  @Test
  void theStartAlwaysHasItsNodeAndItsName() {
    assertThrows(NullPointerException.class,
        () -> new ProcessStart(null, "s", null, null, null, null));
    assertThrows(NullPointerException.class,
        () -> new ProcessStart("s", null, null, null, null, null));
  }
}
