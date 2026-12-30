package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.run.core.domain.model.BoundaryFiring;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.CheckOverride;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.CancellationRequested;
import dev.processplatform.run.core.domain.model.RunFact.DecisionRejected;
import dev.processplatform.run.core.domain.model.RunFact.IncidentResolutionRequested;
import dev.processplatform.run.core.domain.model.RunFact.MilestoneRequested;
import dev.processplatform.run.core.domain.model.RunFact.MilestoneSettled;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.model.RunFact.ResumeRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;
import dev.processplatform.run.core.domain.model.RunFact.RunPaused;
import dev.processplatform.run.core.domain.model.RunFact.RunResumed;
import dev.processplatform.run.core.domain.model.RunFact.RunStarted;
import dev.processplatform.run.core.domain.model.RunFact.StepDecided;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.RunFact.TaskWithdrawn;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.run.core.domain.model.TaskForm.FieldType;
import dev.processplatform.run.core.domain.model.TaskForm.FormField;
import dev.processplatform.run.core.domain.model.TaskForm.ItemType;
import dev.processplatform.run.core.domain.model.TaskForm.Option;
import dev.processplatform.run.core.domain.model.TaskForm.Resolution;
import dev.processplatform.run.core.domain.model.TaskForm.StepKind;

class EventBodiesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Occurrence BY_SYSTEM = RunSamples
      .occurrence("system", "evt-1");

  private static void assertBody(String expected, RunFact fact)
      throws JsonProcessingException {
    JsonNode wanted = JSON.readTree(expected.replace('\'', '"'));
    assertEquals(wanted, JSON.readTree(EventBodies.of(fact)));
    assertEquals(EventBodies.of(fact), TaskBriefingBodies.forTimeline(fact));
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
  void writesTheSubfieldsOnlyInTheGroup() throws JsonProcessingException {
    List<FormField> subfields = List.of(
        new FormField("nome", "Nome", FieldType.TEXT, true, List.of()),
        new FormField("papel", "Papel", FieldType.CHOICE, false,
            List.of("Administrador", "Cotista")));
    TaskForm form = new TaskForm(StepKind.HUMAN_TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new FormField("f-partners", "Sócios", FieldType.GROUP, true,
                List.of(), Optional.empty(), Optional.empty(),
                Optional.empty(), subfields),
            new FormField("f-note", "Nota", FieldType.TEXT, false,
                List.of())),
        Map.of());

    JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(BY_SYSTEM,
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "partners",
        "Informar os sócios", form, Optional.empty(), Optional.empty())));

    assertEquals(JSON.readTree("[{\"id\":\"f-partners\","
        + "\"label\":\"Sócios\",\"type\":\"group\",\"required\":true,"
        + "\"fields\":[{\"id\":\"nome\",\"label\":\"Nome\","
        + "\"type\":\"text\",\"required\":true},"
        + "{\"id\":\"papel\",\"label\":\"Papel\",\"type\":\"choice\","
        + "\"required\":false,"
        + "\"options\":[\"Administrador\",\"Cotista\"]}]},"
        + "{\"id\":\"f-note\",\"label\":\"Nota\",\"type\":\"text\","
        + "\"required\":false}]"),
        body.get("fields"));
  }

  @Test
  void writesTheKeyAndTheVisibilityRuleOfTheFieldsThatHaveThem()
      throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new FormField("f-new", "Novo", FieldType.CHECKBOX, false,
                List.of(), Optional.empty(), Optional.of("novo"),
                Optional.empty()),
            new FormField("f-name", "Nome", FieldType.TEXT, true, List.of(),
                Optional.empty(), Optional.of("nome"),
                Optional.of("formulario.novo"))),
        Map.of("f-name", "Papelaria"));

    JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(BY_SYSTEM,
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "register",
        "Cadastrar", form, Optional.empty(), Optional.empty())));

    assertEquals(JSON.readTree("[{\"id\":\"f-new\",\"label\":\"Novo\","
        + "\"type\":\"checkbox\",\"required\":false,\"key\":\"novo\"},"
        + "{\"id\":\"f-name\",\"label\":\"Nome\",\"type\":\"text\","
        + "\"required\":true,\"key\":\"nome\","
        + "\"visibleWhen\":\"formulario.novo\"}]"),
        body.get("fields"));
    assertEquals("Papelaria", body.at("/initialValues/f-name").asText());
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
  void writesTheCompensationTaskWithWhatToUndoAndTheFactsOfTheCompensation()
      throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.COMPENSATION, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.of("Estornar o pagamento"));

    JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(
        BY_SYSTEM, "r-1.compensation-1", "compensation-1", "c-1", "b-1",
        "p-buy", 2, "pay", "Desfazer: Pagar", form, Optional.empty(),
        Optional.empty())));

    assertEquals("compensation", body.get("nodeKind").asText());
    assertEquals("Estornar o pagamento", body.get("description").asText());
    assertFalse(JSON.readTree(EventBodies.of(new TaskDispatched(BY_SYSTEM,
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "pay", "Pagar",
        new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(), List.of(),
            List.of(), Map.of()),
        Optional.empty(), Optional.empty()))).has("description"));
    assertBody("{'runId':'r-1','activationId':'compensation-1',"
        + "'compensationOf':'pay','stepName':'Pagar'}",
        new RunFact.CompensationStarted(BY_SYSTEM, "compensation-1", "pay",
            "Pagar"));
    assertBody("{'runId':'r-1','activationId':'compensation-1',"
        + "'compensationOf':'pay'}",
        new RunFact.CompensationCompleted(BY_SYSTEM, "compensation-1",
            "pay"));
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

  @Test
  void writesTheTimerWithTheInstantItElapses() throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2','step':'n-wait',"
        + "'stepName':'Esperar','dueAt':'2026-12-11T12:00:00Z'}",
        new RunFact.TimerStarted(BY_SYSTEM, "token-2", "n-wait", "Esperar",
            Instant.parse("2026-12-11T12:00:00Z")));
  }

  @Test
  void writesTheWithdrawnTimerWithTheReason() throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'reason':'path_ended'}",
        new RunFact.TimerWithdrawn(BY_SYSTEM, "token-2", "path_ended"));
  }

  @Test
  void writesTheSignalWaitWithTheEventAndTheDueDateWhenItHasThem()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2','step':'n-wait',"
        + "'stepName':'Esperar','eventName':'pago',"
        + "'dueAt':'2026-12-11T12:00:00Z'}",
        new RunFact.SignalWaitStarted(BY_SYSTEM, "token-2", "n-wait",
            "Esperar", Optional.of("pago"),
            Optional.of(Instant.parse("2026-12-11T12:00:00Z"))));
    assertBody("{'runId':'r-1','activationId':'token-2','step':'n-wait',"
        + "'stepName':'Esperar'}",
        new RunFact.SignalWaitStarted(BY_SYSTEM, "token-2", "n-wait",
            "Esperar", Optional.empty(), Optional.empty()));
  }

  @Test
  void writesTheWithdrawnSignalWaitWithTheReason()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'reason':'interrupted'}",
        new RunFact.SignalWaitWithdrawn(BY_SYSTEM, "token-2", "interrupted"));
  }

  @Test
  void sendsTheSignalToTheWorkerWithItsId() throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2','eventName':'pago',"
        + "'signalId':'k-signal'}",
        new RunFact.SignalRequested(BY_SYSTEM, "token-2", "pago",
            "k-signal"));
  }

  @Test
  void writesTheRejectedSignalWithTheReason()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2','eventName':'pago',"
        + "'signalId':'k-signal','reason':'activation_not_waiting'}",
        new RunFact.SignalRejected(BY_SYSTEM, "token-2", "pago", "k-signal",
            "activation_not_waiting"));
  }

  @Test
  void sendsTheAdHocTaskToTheWorkerWithWhatItHas()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','requestId':'k-1','name':'Ligar',"
        + "'instructions':'Confirmar o prazo.',"
        + "'dueAt':'2026-12-28T21:00:00Z',"
        + "'candidates':[{'kind':'group','id':'g-1'}]}",
        new RunFact.AdHocActivityRequested(BY_SYSTEM, "k-1", "Ligar",
            Optional.of("Confirmar o prazo."),
            Optional.of(Instant.parse("2026-12-28T21:00:00Z")),
            new TaskCandidates(List.of(
                new TaskCandidate(TaskCandidate.Kind.GROUP, "g-1")))));
    assertBody("{'runId':'r-1','requestId':'k-1','name':'Ligar',"
        + "'candidates':[]}",
        new RunFact.AdHocActivityRequested(BY_SYSTEM, "k-1", "Ligar",
            Optional.empty(), Optional.empty(),
            new TaskCandidates(List.of())));
  }

  @Test
  void writesTheCancellationOfTheAdHocTaskAndTheRefusals()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','requestId':'k-1',"
        + "'activationId':'ad-hoc-1'}",
        new RunFact.AdHocActivityCancelRequested(BY_SYSTEM, "ad-hoc-1",
            "k-1"));
    assertBody("{'runId':'r-1','requestId':'k-1','name':'Ligar',"
        + "'reason':'run_paused'}",
        new RunFact.AdHocActivityRejected(BY_SYSTEM, "k-1",
            Optional.of("Ligar"), Optional.empty(), "run_paused"));
    assertBody("{'runId':'r-1','requestId':'k-1',"
        + "'activationId':'ad-hoc-1','reason':'activation_not_waiting'}",
        new RunFact.AdHocActivityRejected(BY_SYSTEM, "k-1", Optional.empty(),
            Optional.of("ad-hoc-1"), "activation_not_waiting"));
  }

  @Test
  void writesTheFactsOfAnActivityAndTheDetailOfItsIncident()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-1','step':'reg',"
        + "'stepName':'Registrar','activityType':'http.request.v1',"
        + "'activityTitle':'Requisição HTTP','connectionName':'ERP',"
        + "'effectKey':'w-1/r-1/token-1/1'}",
        new RunFact.ActivityStarted(BY_SYSTEM, "token-1", "reg", "Registrar",
            "http.request.v1", "Requisição HTTP", "ERP",
            "w-1/r-1/token-1/1"));
    assertBody("{'runId':'r-1','activationId':'token-1','step':'reg',"
        + "'stepName':'Registrar','activityTitle':'Requisição HTTP',"
        + "'summary':'HTTP 201'}",
        new RunFact.ActivityCompleted(BY_SYSTEM, "token-1", "reg",
            "Registrar", "Requisição HTTP", "HTTP 201"));
    assertBody("{'runId':'r-1','activationId':'token-1',"
        + "'reason':'path_ended'}",
        new RunFact.ActivityWithdrawn(BY_SYSTEM, "token-1", "path_ended"));
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','step':'reg','stepName':'Registrar',"
        + "'cause':'activity-failed','detail':{'code':'secret_missing',"
        + "'message':'Sem segredo.'}}",
        new RunFact.IncidentOpened(BY_SYSTEM, "incident-1", "token-1", "reg",
            "Registrar", "activity-failed", Optional.empty(),
            Optional.of(new Incident.Detail(Optional.of("secret_missing"),
                "Sem segredo."))));
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','step':'reg','stepName':'Registrar',"
        + "'cause':'uncertain-effect','detail':{'message':'Sem resposta.'}}",
        new RunFact.IncidentOpened(BY_SYSTEM, "incident-1", "token-1", "reg",
            "Registrar", "uncertain-effect", Optional.empty(),
            Optional.of(new Incident.Detail(Optional.empty(),
                "Sem resposta."))));
  }

  @Test
  void writesTheFactsOfTheProcessEscalations()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'x','stepName':'Avisar',"
        + "'escalationCode':'LATE','escalationName':'Atraso',"
        + "'origin':'event'}",
        new RunFact.EscalationThrown(BY_SYSTEM, "x", "Avisar",
            Optional.of("LATE"), "Atraso", "event"));
    assertBody("{'runId':'r-1','step':'sub','stepName':'Separar',"
        + "'exception':'atraso','exceptionName':'Atraso',"
        + "'interrupting':true,'anyCode':false,'escalationCode':'LATE'}",
        new RunFact.EscalationCaught(BY_SYSTEM, "sub", "Separar", "atraso",
            "Atraso", Optional.of("LATE"), true, false));
    assertBody("{'runId':'r-1','step':'sp','stepName':'Pagar',"
        + "'escalationName':'Atraso','origin':'child'}",
        new RunFact.EscalationUnresolved(BY_SYSTEM, "sp", "Pagar",
            Optional.empty(), "Atraso", "child"));
    assertBody("{'runId':'r-1','escalationCode':'LATE',"
        + "'escalationName':'Atraso'}",
        new RunFact.EscalationPropagated(BY_SYSTEM, Optional.of("LATE"),
            "Atraso"));
  }

  @Test
  void writesTheFactsOfTheProcessSignals() throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'x','stepName':'Avisar',"
        + "'signalName':'parada','values':{'motivo':'chuva'}}",
        new RunFact.SignalThrown(BY_SYSTEM, "x", "Avisar", "parada",
            Map.of("motivo", "chuva")));
    assertBody("{'runId':'r-1','step':'sub','stepName':'Separar',"
        + "'exception':'borda','exceptionName':'Parada',"
        + "'signalName':'parada','interrupting':false}",
        new RunFact.SignalCaught(BY_SYSTEM, "sub", "Separar", "borda",
            "Parada", "parada", false));
  }

  @Test
  void writesTheMessagesThatLeaveWithTheirValues()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'x','stepName':'Avisar',"
        + "'messageName':'pagamento','values':{'valor':10}}",
        new RunFact.MessageSent(BY_SYSTEM, "x", "Avisar", "pagamento",
            Map.of("valor", 10)));
    assertBody("{'runId':'r-1','step':'x','stepName':'Avisar',"
        + "'messageName':'pagamento','retention':'PT24H','values':{}}",
        new RunFact.MessageSent(BY_SYSTEM, "x", "Avisar", "pagamento",
            Map.of(), Optional.of("PT24H")));
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'messageName':'pagamento','messageId':'k-message',"
        + "'values':{'valor':10}}",
        new RunFact.MessageRequested(BY_SYSTEM, "token-2", "pagamento",
            "k-message", Map.of("valor", 10)));
  }

  @Test
  void writesTheWaitForAMessageAndHowItEnded()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-2','step':'n-wait',"
        + "'stepName':'Esperar','messageNames':['pagamento','estorno'],"
        + "'dueAt':'2026-12-11T12:00:00Z'}",
        new RunFact.MessageWaitStarted(BY_SYSTEM, "token-2", "n-wait",
            "Esperar", List.of("pagamento", "estorno"),
            Optional.of(Instant.parse("2026-12-11T12:00:00Z"))));
    assertBody("{'runId':'r-1','activationId':'token-2','step':'n-wait',"
        + "'stepName':'Esperar','messageNames':['pagamento']}",
        new RunFact.MessageWaitStarted(BY_SYSTEM, "token-2", "n-wait",
            "Esperar", List.of("pagamento"), Optional.empty()));
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'reason':'interrupted'}",
        new RunFact.MessageWaitWithdrawn(BY_SYSTEM, "token-2",
            "interrupted"));
    assertBody("{'runId':'r-1','activationId':'token-2',"
        + "'messageName':'pagamento','messageId':'k-message',"
        + "'reason':'activation_not_waiting'}",
        new RunFact.MessageRejected(BY_SYSTEM, "token-2", "pagamento",
            "k-message", "activation_not_waiting"));
  }

  @Test
  void writesTheCaughtMessageAndTheActivityItCancelled()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'pay','stepName':'Cobrar',"
        + "'exception':'borda','exceptionName':'Cancelado',"
        + "'messageName':'cancelamento','interrupting':true}",
        new RunFact.MessageCaught(BY_SYSTEM, "pay", "Cobrar", "borda",
            "Cancelado", "cancelamento", true));
    assertBody("{'runId':'r-1','activationId':'token-1','step':'pay',"
        + "'stepName':'Cobrar','activityTitle':'Requisição HTTP',"
        + "'messageName':'cancelamento','exception':'borda',"
        + "'exceptionName':'Cancelado','trigger':'message'}",
        new RunFact.ActivityCancelled(BY_SYSTEM, "token-1", "pay", "Cobrar",
            "Requisição HTTP", Optional.of("cancelamento"),
            Optional.of(new BoundaryRef("borda", "Cancelado", "message"))));
  }

  @Test
  void writesTheActivityCancelledBeforeTheBoundaryWasKnown()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-1','step':'pay',"
        + "'stepName':'Cobrar','activityTitle':'Requisição HTTP'}",
        new RunFact.ActivityCancelled(BY_SYSTEM, "token-1", "pay", "Cobrar",
            "Requisição HTTP", Optional.empty(), Optional.empty()));
  }

  @Test
  void writesTheBoundaryThatFiredByTimeWithTheInstantsOfTheClock()
      throws JsonProcessingException {
    Instant dueAt = Instant.parse("2026-12-24T12:00:00Z");
    BoundaryFiring firing = new BoundaryFiring(dueAt,
        dueAt.minusSeconds(3600), dueAt.plusMillis(120));

    assertBody("{'runId':'r-1','step':'pay','stepName':'Cobrar',"
        + "'exception':'prazo','exceptionName':'Prazo esgotado',"
        + "'trigger':'timer','interrupting':true,"
        + "'dueAt':'2026-12-24T12:00:00Z',"
        + "'firedAt':'2026-12-24T12:00:00.120Z','cancelledItems':2}",
        new RunFact.BoundaryTriggered(BY_SYSTEM, "pay", "Cobrar",
            new BoundaryRef("prazo", "Prazo esgotado", "timer"), true, firing,
            2));
  }

  @Test
  void writesTheNumberOfTheOccurrenceOfACycle()
      throws JsonProcessingException {
    Instant dueAt = Instant.parse("2026-12-24T12:00:00Z");
    BoundaryFiring second = new BoundaryFiring(dueAt, dueAt.minusSeconds(3600),
        dueAt, Optional.of(2));

    assertBody("{'runId':'r-1','step':'pay','stepName':'Cobrar',"
        + "'exception':'aviso','exceptionName':'Aviso','trigger':'timer',"
        + "'interrupting':false,'dueAt':'2026-12-24T12:00:00Z',"
        + "'firedAt':'2026-12-24T12:00:00Z','cancelledItems':0,"
        + "'occurrence':2}",
        new RunFact.BoundaryTriggered(BY_SYSTEM, "pay", "Cobrar",
            new BoundaryRef("aviso", "Aviso", "timer"), false, second, 0));
  }

  @Test
  void writesTheFactsOfTheProcessErrors() throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'fim','stepName':'Fim',"
        + "'errorCode':'NO_STOCK','errorName':'Sem estoque',"
        + "'origin':'event'}",
        new RunFact.ErrorThrown(BY_SYSTEM, "fim", "Fim",
            Optional.of("NO_STOCK"), "Sem estoque", "event"));
    assertBody("{'runId':'r-1','step':'fim','stepName':'Fim',"
        + "'errorName':'Falha','origin':'child'}",
        new RunFact.ErrorThrown(BY_SYSTEM, "fim", "Fim", Optional.empty(),
            "Falha", "child"));
    assertBody("{'runId':'r-1','step':'sub','stepName':'Separar',"
        + "'exception':'sem-estoque','exceptionName':'Sem estoque',"
        + "'anyCode':true,'errorCode':'NO_STOCK'}",
        new RunFact.ErrorCaught(BY_SYSTEM, "sub", "Separar", "sem-estoque",
            "Sem estoque", Optional.of("NO_STOCK"), true));
    assertBody("{'runId':'r-1','errorCode':'NO_STOCK',"
        + "'errorName':'Sem estoque'}",
        new RunFact.ErrorPropagated(BY_SYSTEM, Optional.of("NO_STOCK"),
            "Sem estoque"));
    assertBody("{'runId':'r-1','errorName':'Falha'}",
        new RunFact.ErrorPropagated(BY_SYSTEM, Optional.empty(), "Falha"));
  }

  @Test
  void writesTheFactsOfAnIncident() throws JsonProcessingException {
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'milestone-1','step':'deliver',"
        + "'stepName':'Entregar','cause':'capacity-expired',"
        + "'milestone':'delivered'}",
        new RunFact.IncidentOpened(BY_SYSTEM, "incident-1", "milestone-1",
            "deliver", "Entregar", "capacity-expired",
            Optional.of("delivered")));
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','step':'approve','stepName':'Aprovar',"
        + "'cause':'task-expired'}",
        new RunFact.IncidentOpened(BY_SYSTEM, "incident-1", "token-1",
            "approve", "Aprovar", "task-expired", Optional.empty()));
    assertBody("{'runId':'r-1','incidentId':'incident-1','reason':"
        + "'invalid_resolution','message':'Preencha a nota.'}",
        new RunFact.IncidentResolutionRejected(BY_SYSTEM, "incident-1",
            "invalid_resolution", Optional.of("Preencha a nota.")));
    assertBody("{'runId':'r-1','incidentId':'incident-1','reason':"
        + "'run_paused'}",
        new RunFact.IncidentResolutionRejected(BY_SYSTEM, "incident-1",
            "run_paused", Optional.empty()));
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','kind':'skip'}",
        new RunFact.IncidentResolved(BY_SYSTEM, "incident-1", "token-1",
            "skip"));
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','reason':'interrupted'}",
        new RunFact.IncidentWithdrawn(BY_SYSTEM, "incident-1", "token-1",
            "interrupted"));
  }

  @Test
  void writesTheResolutionRequestWithTheValuesAsTheyCame()
      throws JsonProcessingException {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("nota", "ok");
    values.put("valor", 12.5);
    values.put("aceito", true);
    values.put("vazio", null);
    values.put("itens", List.of("a", 2.0));
    values.put("socios", List.of(Map.of("cota", 60.5)));

    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','kind':'confirm','exit':'approved',"
        + "'values':{'nota':'ok','valor':12.5,'aceito':true,'vazio':null,"
        + "'itens':['a',2.0],'socios':[{'cota':60.5}]},'note':'revisto'}",
        new RunFact.IncidentResolutionRequested(BY_SYSTEM, "incident-1",
            "token-1", "confirm", Optional.of("approved"), values,
            Optional.empty(), Optional.of("revisto")));
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','kind':'reassign','values':{},"
        + "'assignee':{'kind':'person','id':'p-1'}}",
        new RunFact.IncidentResolutionRequested(BY_SYSTEM, "incident-1",
            "token-1", "reassign", Optional.empty(), Map.of(),
            Optional.of(new TaskAssignee(TaskAssignee.Kind.PERSON, "p-1")),
            Optional.empty()));
  }

  @Test
  void writesWhatAFileFieldAccepts() throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new FormField("f-contract", "Contrato", FieldType.FILE, true,
            List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
            List.of(),
            Optional.of(new FileRules(List.of("pdf", "image"), 2000)))),
        Map.of());

    JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(BY_SYSTEM,
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "contract",
        "Anexar o contrato", form, Optional.empty(), Optional.empty())));

    assertEquals(JSON.readTree("[{\"id\":\"f-contract\","
        + "\"label\":\"Contrato\",\"type\":\"file\",\"required\":true,"
        + "\"file\":{\"types\":[\"pdf\",\"image\"],\"maxBytes\":2000}}]"),
        body.get("fields"));
  }

  @Test
  void writesTheCheckOfAField() throws JsonProcessingException {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new FormField("f-cnpj", "CNPJ", FieldType.TEXT, true,
            List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
            List.of(), Optional.empty(), Optional.of(
                new FieldCheck("c-1", "/v1/{valor}", "não", "allow")))),
        Map.of());

    JsonNode body = JSON.readTree(EventBodies.of(new TaskDispatched(BY_SYSTEM,
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "register",
        "Cadastrar", form, Optional.empty(), Optional.empty())));

    assertEquals(JSON.readTree("{\"connectionId\":\"c-1\","
        + "\"path\":\"/v1/{valor}\",\"message\":\"não\","
        + "\"whenUnavailable\":\"allow\"}"),
        body.get("fields").get(0).get("check"));
  }

  @Test
  void writesWhatPassedWithoutTheCheckInTheRequestedResolution()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','incidentId':'incident-1',"
        + "'activationId':'token-1','kind':'confirm','values':{},"
        + "'notChecked':['socios/1/doc'],'override':{"
        + "'justification':'Conferido por telefone','fields':['cnpj']}}",
        new IncidentResolutionRequested(BY_SYSTEM, "incident-1", "token-1",
            "confirm", Optional.empty(), Map.of(), Optional.empty(),
            Optional.empty(), List.of("socios/1/doc"),
            Optional.of(new CheckOverride("Conferido por telefone",
                List.of("cnpj")))));
  }

}
