package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.StartPoint;

/** O Início e as entradas da chamada na entrada do workflow. */
class StartInputTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static RunInput throughTheHistory(RunInput input)
      throws JsonProcessingException {
    return JSON.readValue(JSON.writeValueAsString(input), RunInput.class);
  }

  private static RunInput input() {
    return WorkflowRig.input("r-1", List.of());
  }

  @Test
  void theStartNobodyChoseHasNoForm() {
    assertNull(StartInput.of(StartPoint.unchosen()));
  }

  @Test
  void theChosenStartAndTheOneOfAnEventComeBackAsTheyWent()
      throws JsonProcessingException {
    for (StartPoint point : List.of(new StartPoint.Plain("avulso"),
        new StartPoint.Triggered("diario", "def-diario", Map.of()),
        new StartPoint.Triggered("pedido", "def-pedido",
            Map.of("numero", 7.0)))) {
      RunInput sent = input().startingAt(StartInput.of(point));

      assertEquals(point, throughTheHistory(sent).start().point());
    }
  }

  @Test
  void theInputWithoutThemIsWrittenAsBefore() throws JsonProcessingException {
    String written = JSON.writeValueAsString(input());

    assertFalse(written.contains("\"start\""));
    assertFalse(written.contains("\"inputs\""));
    assertNull(throughTheHistory(input()).start());
    assertNull(throughTheHistory(input()).inputs());
  }

  @Test
  void theCallGivesTheChildItsInputsOrNone() throws JsonProcessingException {
    RunStepData step = new RunStepData(Map.of(), null, null,
        Map.of("pedido", 7.0));

    assertEquals(Map.of("pedido", 7.0),
        throughTheHistory(input().calledWith(step)).inputs());
    assertEquals(Map.of(), input().calledWith(null).inputs());
  }
}
