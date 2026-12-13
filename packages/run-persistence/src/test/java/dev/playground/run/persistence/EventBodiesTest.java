package dev.playground.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.run.core.domain.model.Occurrence;
import dev.playground.run.core.domain.model.Outcome;
import dev.playground.run.core.domain.model.RunFact;
import dev.playground.run.core.domain.model.RunFact.CancellationRequested;
import dev.playground.run.core.domain.model.RunFact.DecisionRejected;
import dev.playground.run.core.domain.model.RunFact.MilestoneRequested;
import dev.playground.run.core.domain.model.RunFact.MilestoneSettled;
import dev.playground.run.core.domain.model.RunFact.PauseRequested;
import dev.playground.run.core.domain.model.RunFact.ResumeRequested;
import dev.playground.run.core.domain.model.RunFact.RunClosed;
import dev.playground.run.core.domain.model.RunFact.RunPaused;
import dev.playground.run.core.domain.model.RunFact.RunResumed;
import dev.playground.run.core.domain.model.RunFact.RunStarted;
import dev.playground.run.core.domain.model.RunFact.StepDecided;
import dev.playground.run.core.domain.model.RunFact.TaskDispatched;
import dev.playground.run.core.domain.model.RunFact.TaskWithdrawn;
import dev.playground.run.core.domain.model.TaskAssignee;
import dev.playground.run.core.domain.model.TaskForm;
import dev.playground.run.core.domain.model.TaskForm.FieldType;
import dev.playground.run.core.domain.model.TaskForm.FormField;
import dev.playground.run.core.domain.model.TaskForm.ItemType;
import dev.playground.run.core.domain.model.TaskForm.ExceptionOption;
import dev.playground.run.core.domain.model.TaskForm.Option;
import dev.playground.run.core.domain.model.TaskForm.Resolution;
import dev.playground.run.core.domain.model.TaskForm.StepKind;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EventBodiesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Occurrence BY_SYSTEM = RunSamples
      .occurrence("system", "evt-1");

  private static void assertBody(String expected, RunFact fact)
      throws JsonProcessingException {
    JsonNode wanted = JSON.readTree(expected.replace('\'', '"'));
    assertEquals(wanted, JSON.readTree(EventBodies.of(fact)));
  }

  @Test
  void writesTheStartWithTheProcessAndTheBinding()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','cardId':'c-1','boardId':'b-1',"
        + "'processId':'p-buy','processVersion':2,'bindingKey':'k-buy',"
        + "'bindingVersion':3,'trigger':'column'}",
        new RunStarted(BY_SYSTEM, "c-1", "b-1", "p-buy", 2, "k-buy", 3,
            "column"));
  }

  private static Map<String, Object> initials() {
    Map<String, Object> initials = new LinkedHashMap<>();
    initials.put("f-note", "Sem pendências");
    initials.put("f-ok", true);
    return initials;
  }

  @Test
  void flattensTheStepFormIntoTheDispatchedTask()
      throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.APPROVAL, Resolution.CHOOSE,
        List.of(new Option("x-ok", "Aprovar"), new Option("x-no", "Recusar")),
        List.of(new ExceptionOption("e-late", "Atrasou", false)),
        List.of(
            new FormField("f-note", "Nota", FieldType.TEXT, true, List.of()),
            new FormField("f-kind", "", FieldType.CHOICE, false,
                List.of("Serviço", "Produto")),
            new FormField("f-ok", "Confere", FieldType.CHECKBOX, false,
                List.of())),
        initials());

    assertBody("{'runId':'r-1','taskId':'r-1.token-1',"
        + "'activationId':'token-1','cardId':'c-1','boardId':'b-1',"
        + "'processId':'p-buy','processVersion':2,'step':'approve',"
        + "'stepName':'Aprovar','nodeKind':'approval','resolution':'choose',"
        + "'choices':[{'id':'x-ok','name':'Aprovar'},"
        + "{'id':'x-no','name':'Recusar'}],"
        + "'exceptions':[{'id':'e-late','name':'Atrasou',"
        + "'interrupting':false}],"
        + "'fields':[{'id':'f-note','label':'Nota','type':'text',"
        + "'required':true},{'id':'f-kind','label':'','type':'choice',"
        + "'required':false,'options':['Serviço','Produto']},"
        + "{'id':'f-ok','label':'Confere','type':'checkbox',"
        + "'required':false}],"
        + "'initialValues':{'f-note':'Sem pendências','f-ok':true}}",
        new TaskDispatched(BY_SYSTEM, "r-1.token-1", "token-1", "c-1", "b-1",
            "p-buy", 2, "approve", "Aprovar", form, Optional.empty(),
            Optional.empty()));
  }

  @Test
  void writesTheListFieldWithTheTypeOfItsItemsAndItsInitialTexts()
      throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new FormField("f-items", "Itens", FieldType.LIST, true,
            List.of(), Optional.of(ItemType.NUMBER))),
        Map.of("f-items", List.of("1500", "2.5")));

    JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(BY_SYSTEM,
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "count",
        "Contar", form, Optional.empty(), Optional.empty())));

    assertEquals(JSON.readTree("{\"id\":\"f-items\",\"label\":\"Itens\","
        + "\"type\":\"list\",\"required\":true,\"itemType\":\"number\"}"),
        body.at("/fields/0"));
    assertEquals(JSON.readTree("{\"f-items\":[\"1500\",\"2.5\"]}"),
        body.get("initialValues"));
  }

  @Test
  void writesTheItemOfTheTaskOfAForEach() throws JsonProcessingException {
    for (Object value : List.of("Gráfica Sul", 2.5)) {
      TaskForm form = new TaskForm(StepKind.FOR_EACH, Resolution.COMPLETE,
          List.of(), List.of(), List.of(), Map.of(),
          Optional.of(new TaskForm.Item(1, value)));

      JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(
          BY_SYSTEM, "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2,
          "quote", "Cotar", form, Optional.empty(), Optional.empty())));

      assertEquals("for-each", body.get("nodeKind").asText());
      assertEquals(1, body.at("/item/index").asInt());
      assertEquals(JSON.valueToTree(value), body.at("/item/value"));
    }
  }

  @Test
  void writesTheAssigneeAndTheDueDateOfTheDispatchedTaskWhenItHasThem()
      throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.HUMAN_TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of());
    TaskDispatched forRole = new TaskDispatched(BY_SYSTEM, "r-1.token-1",
        "token-1", "c-1", "b-1", "p-buy", 2, "check", "Conferir", form,
        Optional.of(new TaskAssignee(TaskAssignee.Kind.ROLE, "role-buyers")),
        Optional.of(Instant.parse("2026-12-10T20:00:00Z")));
    TaskDispatched forPerson = new TaskDispatched(BY_SYSTEM, "r-1.token-2",
        "token-2", "c-1", "b-1", "p-buy", 2, "check", "Conferir", form,
        Optional.of(new TaskAssignee(TaskAssignee.Kind.PERSON, "p-bia")),
        Optional.empty());

    JsonNode role = JSON.readTree(EventBodies.of(forRole));
    JsonNode person = JSON.readTree(EventBodies.of(forPerson));

    assertEquals(JSON.readTree("{\"kind\":\"role\",\"id\":\"role-buyers\"}"),
        role.get("assignee"));
    assertEquals("2026-12-10T20:00:00Z", role.get("dueAt").textValue());
    assertEquals(JSON.readTree("{\"kind\":\"person\",\"id\":\"p-bia\"}"),
        person.get("assignee"));
    assertFalse(person.has("dueAt"));
  }

  @Test
  void writesTheDecisionOfAStepWithItsActivation()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-1','step':'approve',"
        + "'stepName':'Aprovar','exits':['x-ok']}",
        new StepDecided(BY_SYSTEM, Optional.of("token-1"), "approve",
            "Aprovar", List.of("x-ok")));
  }

  @Test
  void writesTheDecisionOfARuleWithoutActivation()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'route','stepName':'Rotear',"
        + "'exits':[]}",
        new StepDecided(BY_SYSTEM, Optional.empty(), "route", "Rotear",
            List.of()));
  }

  @Test
  void asksTheBoardForTheMilestoneWithoutTheActivation()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','cardId':'c-1','boardId':'b-1',"
        + "'milestone':'delivered'}",
        new MilestoneRequested(BY_SYSTEM, "token-2", "c-1", "b-1",
            "delivered"));
  }

  @Test
  void writesTheSettledMilestoneWithItsActivation()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'milestone':'delivered','result':'applied','columnId':'col-1'}",
        new MilestoneSettled(BY_SYSTEM, "token-2", "delivered", "applied",
            "col-1", Optional.empty()));
  }

  @Test
  void writesTheReasonOfARefusedMilestone() throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'milestone':'delivered','result':'refused','columnId':'col-1',"
        + "'reason':'column_removed'}",
        new MilestoneSettled(BY_SYSTEM, "token-2", "delivered", "refused",
            "col-1", Optional.of("column_removed")));
  }

  @Test
  void sendsTheReasonOfACancellationToTheWorker()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','reason':'Pedido duplicado'}",
        new CancellationRequested(BY_SYSTEM, Optional.of("Pedido duplicado")));
  }

  @Test
  void leavesOutTheReasonOfAPauseWithoutOne() throws JsonProcessingException {
    assertBody("{'runId':'r-1'}",
        new PauseRequested(BY_SYSTEM, Optional.empty()));
  }

  @Test
  void sendsTheReasonOfAResumption() throws JsonProcessingException {
    assertBody("{'runId':'r-1','reason':'Fornecedor respondeu'}",
        new ResumeRequested(BY_SYSTEM, Optional.of("Fornecedor respondeu")));
  }

  @Test
  void writesOnlyTheRunWhenItPauses() throws JsonProcessingException {
    assertBody("{'runId':'r-1'}", new RunPaused(BY_SYSTEM));
  }

  @Test
  void writesOnlyTheRunWhenItResumes() throws JsonProcessingException {
    assertBody("{'runId':'r-1'}", new RunResumed(BY_SYSTEM));
  }

  @Test
  void writesTheOutcomeOfACompletedRun() throws JsonProcessingException {
    assertBody("{'runId':'r-1','cardId':'c-1','boardId':'b-1',"
        + "'cause':'completed','outcome':{'kind':'other',"
        + "'label':'Devolvido'}}",
        new RunClosed(BY_SYSTEM, "c-1", "b-1", "completed",
            Optional.of(new Outcome(Outcome.Kind.OTHER, "Devolvido")),
            Optional.empty()));
  }

  @Test
  void writesTheReasonOfACancelledRun() throws JsonProcessingException {
    assertBody("{'runId':'r-1','cardId':'c-1','boardId':'b-1',"
        + "'cause':'cancelled','reason':'Contrato substituído'}",
        new RunClosed(BY_SYSTEM, "c-1", "b-1", "cancelled", Optional.empty(),
            Optional.of("Contrato substituído")));
  }

  @Test
  void writesTheRejectedDecisionWithTheTask() throws JsonProcessingException {
    assertBody("{'runId':'r-1','taskId':'r-1.token-1',"
        + "'reason':'run_paused'}",
        new DecisionRejected(BY_SYSTEM, "r-1.token-1", "run_paused",
            Optional.empty()));
  }

  @Test
  void writesTheMessageOfADecisionThatDoesNotFitTheStep()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','taskId':'r-1.token-1',"
        + "'reason':'invalid_decision','message':'Preencha o campo Valor.'}",
        new DecisionRejected(BY_SYSTEM, "r-1.token-1", "invalid_decision",
            Optional.of("Preencha o campo Valor.")));
  }

  @Test
  void writesTheWithdrawnTaskWithTheReason() throws JsonProcessingException {
    assertBody("{'runId':'r-1','taskId':'r-1.token-1',"
        + "'activationId':'token-1','reason':'interrupted'}",
        new TaskWithdrawn(BY_SYSTEM, "r-1.token-1", "token-1", "interrupted"));
  }
}
