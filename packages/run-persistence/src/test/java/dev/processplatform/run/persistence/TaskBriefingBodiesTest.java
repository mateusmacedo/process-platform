package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunSamples.RUN;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.TaskData;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TaskForm.Resolution;
import dev.processplatform.run.core.domain.model.TaskForm.StepKind;

/** O que a pessoa lê na tarefa, no corpo do {@code task.dispatched.v1}. */
class TaskBriefingBodiesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String PROCESS_DATA = "processData";

  private static TaskDispatched dispatched(TaskBriefing briefing) {
    TaskForm form = new TaskForm(StepKind.HUMAN_TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.empty(), briefing);
    return new TaskDispatched(RunSamples.occurrence("system", "evt-1"),
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "check",
        "Conferir", form, Optional.empty(), Optional.empty());
  }

  private static TaskBriefing withData(TaskData data, int omittedFields) {
    return new TaskBriefing(Optional.of("Pedido 42"), Optional.of(1),
        Optional.of("Confira o orçamento."), Optional.of("Compra decidida"),
        data, omittedFields);
  }

  private static TaskData orderData() {
    TaskData.Field amount = new TaskData.Field("f-amount", "Valor", "number",
        null, List.of(), 1500.5);
    TaskData.Field dates = new TaskData.Field("f-dates", "Datas", "list",
        "date", List.of(), List.of("2026-12-20"));
    TaskData.Field costs = new TaskData.Field("f-costs", "Custos", "group",
        null, List.of(new TaskData.Subfield("s-area", "Área", "text")),
        List.of(Map.of("s-area", "TI")));
    return new TaskData(
        List.of(new TaskData.Step("order", "Pedir", List.of(dates, costs))),
        List.of(amount));
  }

  private static JsonNode bodyOf(TaskBriefing briefing)
      throws JsonProcessingException {
    return JSON.readTree(EventBodies.of(dispatched(briefing)));
  }

  @Test
  void writesThePresentationInFieldsOfItsOwn()
      throws JsonProcessingException {
    JsonNode body = bodyOf(withData(TaskData.NONE, 0));

    assertEquals("Pedido 42", body.get("subject").asText());
    assertEquals(1, body.get("priority").asInt());
    assertEquals("Confira o orçamento.", body.get("instructions").asText());
    assertEquals("Compra decidida", body.get("expectedResult").asText());
    assertFalse(body.has("description"));
    assertFalse(body.has(PROCESS_DATA));
  }

  @Test
  void writesEachFieldWithItsLabelTypeAndValue()
      throws JsonProcessingException {
    String expected = "{'inputs':[{'id':'f-amount','label':'Valor',"
        + "'type':'number','value':1500.5}],"
        + "'steps':[{'step':'order','name':'Pedir','fields':["
        + "{'id':'f-dates','label':'Datas','type':'list',"
        + "'itemType':'date','value':['2026-12-20']},"
        + "{'id':'f-costs','label':'Custos','type':'group',"
        + "'fields':[{'id':'s-area','label':'Área','type':'text'}],"
        + "'value':[{'s-area':'TI'}]}]}]}";

    assertEquals(JSON.readTree(expected.replace('\'', '"')),
        bodyOf(withData(orderData(), 0)).get(PROCESS_DATA));
  }

  @Test
  void tellsHowManyFieldsWereCutEvenWhenNoneWasLeft()
      throws JsonProcessingException {
    assertEquals(
        JSON.readTree("{\"inputs\":[],\"steps\":[],\"omittedFields\":3}"),
        bodyOf(withData(TaskData.NONE, 3)).get(PROCESS_DATA));
  }

  @Test
  void theTaskOfAnEarlierSemanticsLeavesAsBeforeTheBriefing() {
    assertEquals("{\"runId\":\"r-1\",\"taskId\":\"r-1.token-1\","
        + "\"activationId\":\"token-1\",\"cardId\":\"c-1\","
        + "\"boardId\":\"b-1\",\"processId\":\"p-buy\","
        + "\"processVersion\":2,\"step\":\"check\","
        + "\"stepName\":\"Conferir\",\"nodeKind\":\"human-task\","
        + "\"resolution\":\"complete\",\"choices\":[],"
        + "\"exceptions\":[],\"fields\":[],\"initialValues\":{}}",
        EventBodies.of(dispatched(TaskBriefing.NONE)));
  }

  /** O corpo que a linha do tempo da execução grava. */
  private static String keptInTheTimeline(TaskDispatched fact) {
    return TimelineItem.of(WORKSPACE, RUN, fact, "evt-2", STORED, 0,
        RunSamples.context(RunSamples.ANA, "k-1")).get("body").s();
  }

  @Test
  void theTimelineKeepsTheDispatchWithoutWhatOnlyTheTaskShows()
      throws JsonProcessingException {
    TaskDispatched fact = dispatched(withData(orderData(), 0));
    ObjectNode sent = JSON.readValue(EventBodies.of(fact), ObjectNode.class);
    JsonNode kept = JSON.readTree(keptInTheTimeline(fact));

    assertTrue(sent.has(PROCESS_DATA));
    assertEquals("Pedido 42", kept.get("subject").asText());
    sent.remove(List.of("instructions", "expectedResult", PROCESS_DATA));
    assertEquals(sent, kept);
  }

  @Test
  void theTimelineKeepsTheVeryBodyOfTheTaskWithoutABriefing() {
    TaskDispatched fact = dispatched(TaskBriefing.NONE);

    assertEquals(EventBodies.of(fact), keptInTheTimeline(fact));
  }
}
