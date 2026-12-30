package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.ANA;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.CheckOverride;
import dev.processplatform.run.core.domain.model.IncidentResolution;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.port.out.Incidents;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * Os incidentes na tabela do serviço: a parte JSON do item da execução, o
 * item de cada incidente gravado com a execução e a lista dos abertos pelo
 * índice {@code gsi4}.
 */
class IncidentItemsTest {

  private static final Instant OPENED = Instant
      .parse("2026-12-10T11:30:00.25Z");
  private static final IncidentId TASK = new IncidentId("incident-1");
  private static final IncidentId MILESTONE = new IncidentId("incident-2");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRuns runs = dynamo.runs();
  private final DynamoIncidents incidents = new DynamoIncidents(
      dynamo.client, CONFIG);

  private static TaskForm form() {
    return new TaskForm(TaskForm.StepKind.APPROVAL, TaskForm.Resolution.CHOOSE,
        List.of(new TaskForm.Option("approved", "Aprovado"),
            new TaskForm.Option("rejected", "Rejeitado")),
        List.of(new TaskForm.ExceptionOption("x", "Desistir", true)),
        List.of(new TaskForm.FormField("nota", "Nota",
            TaskForm.FieldType.TEXT, true, List.of()),
            new TaskForm.FormField("itens", "Itens", TaskForm.FieldType.LIST,
                false, List.of(), Optional.of(TaskForm.ItemType.NUMBER)),
            new TaskForm.FormField("nivel", "Nível",
                TaskForm.FieldType.CHOICE, false, List.of("A", "B"))),
        Map.of("nota", "inicial"), Optional.of(new TaskForm.Item(0, "x")),
        Optional.of("Conferir o contrato"));
  }

  /** O formulário em que um campo só aparece pela regra. */
  private static TaskForm conditionalForm() {
    return new TaskForm(TaskForm.StepKind.TASK, TaskForm.Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new TaskForm.FormField("f-1", "Novo", TaskForm.FieldType.CHECKBOX,
                false, List.of(), Optional.empty(), Optional.of("novo"),
                Optional.empty()),
            new TaskForm.FormField("f-2", "Nome", TaskForm.FieldType.TEXT,
                true, List.of(), Optional.empty(), Optional.of("nome"),
                Optional.of("formulario.novo"))),
        Map.of());
  }

  /** O formulário com o grupo dos sócios. */
  private static TaskForm groupForm() {
    return new TaskForm(TaskForm.StepKind.TASK, TaskForm.Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new TaskForm.FormField("socios", "Sócios",
            TaskForm.FieldType.GROUP, true, List.of(), Optional.empty(),
            Optional.empty(), Optional.empty(),
            List.of(
                new TaskForm.FormField("nome", "Nome",
                    TaskForm.FieldType.TEXT, true, List.of()),
                new TaskForm.FormField("papel", "Papel",
                    TaskForm.FieldType.CHOICE, false,
                    List.of("Administrador", "Cotista"))))),
        Map.of());
  }

  private static Incident openTask() {
    return openTask(form());
  }

  private static Incident openTask(TaskForm form) {
    return new Incident(TASK, new ActivationId("token-1"), "approve",
        "Aprovar", Incident.Cause.TASK_EXPIRED, Incident.State.OPEN, OPENED,
        Optional.empty(), Optional.of(form), Optional.empty());
  }

  private static Incident closedTask() {
    return new Incident(TASK, new ActivationId("token-1"), "approve",
        "Aprovar", Incident.Cause.TASK_EXPIRED, Incident.State.CLOSED, OPENED,
        Optional.empty(), Optional.of(form()), Optional.empty());
  }

  private static Incident resolvedMilestone() {
    IncidentResolution resolution = new IncidentResolution(
        ResolutionKind.REASSIGN, Optional.empty(), Map.of("n", 2.5),
        Optional.of(new TaskAssignee(TaskAssignee.Kind.ROLE, "r-1")),
        Optional.of("trocar"), ANA, new IdempotencyKey("k-1"),
        Instant.parse("2026-12-10T11:40:00Z"));
    return new Incident(MILESTONE, new ActivationId("milestone-1"),
        "deliver", "Entregar", Incident.Cause.CAPACITY_EXPIRED,
        Incident.State.RESOLVED, OPENED, Optional.of("delivered"),
        Optional.empty(), Optional.of(resolution));
  }

  private static Incident confirmedWithoutTheChecks() {
    IncidentResolution resolution = new IncidentResolution(
        ResolutionKind.CONFIRM, Optional.empty(), Map.of("cnpj", "1"),
        Optional.empty(), Optional.empty(), ANA, new IdempotencyKey("k-2"),
        Instant.parse("2026-12-10T11:41:00Z"), List.of("socios/1/doc"),
        Optional.of(new CheckOverride("Conferido por telefone",
            List.of("cnpj"))));
    return new Incident(MILESTONE, new ActivationId("milestone-1"),
        "deliver", "Entregar", Incident.Cause.CAPACITY_EXPIRED,
        Incident.State.RESOLVED, OPENED, Optional.of("delivered"),
        Optional.empty(), Optional.of(resolution));
  }

  @Test
  void keepsWhatTheResolutionPassedWithoutTheCheck() {
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        confirmedWithoutTheChecks());

    assertEquals(List.of(confirmedWithoutTheChecks()),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)).incidents());
  }

  @Test
  void leavesTheCheckOutOfAResolutionWithoutIt() {
    String plain = RunItem.of(WORKSPACE, withIncidents(Lifecycle.ACTIVE,
        Optional.empty(), resolvedMilestone()), STORED).toString();

    assertFalse(plain.contains("notChecked"), plain);
    assertFalse(plain.contains("override"), plain);
  }

  private static ProcessRun withIncidents(Lifecycle lifecycle,
      Optional<Closing> closing, Incident... stored) {
    ProcessRun base = RunSamples.activeRun();
    return new ProcessRun(base.id(), base.workspace(), base.card(),
        base.board(), base.process(), base.processName(), base.binding(),
        base.milestones(), base.trigger(), base.cardAssignee(),
        base.startedBy(), base.startedAt(), lifecycle, List.of(),
        List.of(stored), Optional.empty(), Optional.empty(), closing,
        base.revision());
  }

  @Test
  void keepsTheIncidentsInTheRunItemAndLeavesThemOutWithoutAny() {
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        openTask(), resolvedMilestone());

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, run, STORED);

    assertEquals(List.of(openTask(), resolvedMilestone()),
        RunItem.toRun(item).incidents());
    assertFalse(RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED)
        .containsKey("incidents"));
    assertEquals(List.of(), RunItem.toRun(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED)).incidents());
  }

  @Test
  void keepsTheOfferToRegisterTheUncertainEffectAsFailure() {
    Incident uncertain = new Incident(TASK, new ActivationId("token-1"),
        "reg", "Registrar", Incident.Cause.UNCERTAIN_EFFECT,
        Incident.State.OPEN, OPENED, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(new Incident.Detail(
            Optional.of("no_response"), "Sem resposta.")),
        true);
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        uncertain);

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, run, STORED);

    assertEquals(List.of(uncertain), RunItem.toRun(item).incidents());
  }

  @ParameterizedTest
  @EnumSource(value = Incident.Cause.class, names = {"TIMER_NOT_EVALUATED",
      "HISTORY_LIMIT"})
  void keepsTheIncidentOfTheClockOfABoundary(Incident.Cause cause) {
    Incident stopped = new Incident(TASK,
        new ActivationId("boundary-incident-1"), "approve", "Aprovar", cause,
        Incident.State.OPEN, OPENED, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(new Incident.Detail(Optional.empty(),
            "A repetição parou.")),
        false);
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        stopped);

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, run, STORED);

    assertEquals(List.of(stopped), RunItem.toRun(item).incidents());
  }

  @Test
  void writesTheItemOfEachIncidentTheFactsCiteWithTheRun() {
    dynamo.acceptsWrites();
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        openTask(), resolvedMilestone());
    RunFact opened = new RunFact.IncidentOpened(
        RunSamples.occurrence("system", "evt-1"), "incident-1", "token-1",
        "approve", "Aprovar", "task-expired", Optional.empty());

    await(runs.save(WORKSPACE, Change.of(run, opened),
        RunSamples.context(Actor.system(), "evt-1")));

    Put incident = dynamo.puts().get(1);
    Map<String, AttributeValue> item = incident.item();
    assertNull(incident.conditionExpression());
    assertEquals("WS#w-1#RUN#r-1", item.get("pk").s());
    assertEquals("INCIDENT#incident-1", item.get("sk").s());
    assertEquals("WS#w-1#INCIDENTS#open", item.get("gsi4pk").s());
    assertEquals("2026-12-10T11:30:00.250000000Z#r-1#incident-1",
        item.get("gsi4sk").s());
    assertEquals("open", item.get("state").s());
    assertEquals("Compras", item.get("processName").s());
    assertEquals("hash-evt-1", dynamo.puts().get(2).item()
        .get("requestHash").s());
  }

  @Test
  void keepsTheKeyAndTheVisibilityRuleOnlyInTheFormThatHasThem() {
    Incident conditional = openTask(conditionalForm());
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        conditional);

    assertEquals(List.of(conditional),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)).incidents());
    String plain = RunItem.of(WORKSPACE, withIncidents(Lifecycle.ACTIVE,
        Optional.empty(), openTask()), STORED).toString();
    assertFalse(plain.contains("visibleWhen"));
    assertFalse(plain.contains("\"key\""));
  }

  @Test
  void keepsTheSubfieldsOnlyInTheGroup() {
    Incident grouped = openTask(groupForm());
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        grouped);

    assertEquals(List.of(grouped),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)).incidents());
    String plain = RunItem.of(WORKSPACE, withIncidents(Lifecycle.ACTIVE,
        Optional.empty(), openTask(conditionalForm())), STORED).toString();
    assertEquals(1, plain.split("\"fields\"", -1).length - 1);
  }

  @Test
  void theResolvedIncidentLeavesTheIndexAndTheEndWritesEveryIncident() {
    dynamo.acceptsWrites();
    ProcessRun closed = withIncidents(Lifecycle.CLOSED,
        Optional.of(new Closing(Closing.Cause.CANCELLED, Optional.empty(),
            Optional.empty(), OPENED)),
        closedTask(), resolvedMilestone());
    RunFact end = new RunFact.RunClosed(
        RunSamples.occurrence("system", "evt-end"), "c-1", "b-1",
        "cancelled", Optional.empty(), Optional.empty());

    await(runs.save(WORKSPACE, Change.of(closed, end),
        RunSamples.context(Actor.system(), "evt-end")));

    List<Put> puts = dynamo.puts();
    assertEquals("INCIDENT#incident-1", puts.get(1).item().get("sk").s());
    assertEquals("INCIDENT#incident-2", puts.get(2).item().get("sk").s());
    assertFalse(puts.get(1).item().containsKey("gsi4pk"));
    assertFalse(puts.get(2).item().containsKey("gsi4sk"));
    assertEquals("resolved", puts.get(2).item().get("state").s());
  }

  @Test
  void aChangeThatCitesNoIncidentWritesOnlyTheRun() {
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        openTask());
    RunFact paused = new RunFact.RunPaused(
        RunSamples.occurrence("system", "evt-p"));

    assertEquals(List.of(), IncidentItems.writes("t", WORKSPACE, run,
        List.of(paused)));
  }

  @Test
  void listsTheOpenIncidentsOfTheWorkspaceFromTheSparseIndex() {
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        openTask());
    Map<String, AttributeValue> item = IncidentItems.of(WORKSPACE, run,
        openTask());
    Map<String, AttributeValue> lastKey = Map.of("pk", item.get("pk"), "sk",
        item.get("sk"), "gsi4pk", item.get("gsi4pk"), "gsi4sk",
        item.get("gsi4sk"));
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse
            .builder().items(List.of(item)).lastEvaluatedKey(lastKey)
            .build()));

    Incidents.Page page = await(incidents.listOpen(WORKSPACE, null, 20));

    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(sent.capture());
    QueryRequest query = sent.getValue();
    assertEquals("gsi4", query.indexName());
    assertEquals("gsi4pk = :partition", query.keyConditionExpression());
    assertEquals("WS#w-1#INCIDENTS#open",
        query.expressionAttributeValues().get(":partition").s());
    assertEquals(20, query.limit());
    assertEquals(List.of(new ListedIncident(run.id(), run.card(), run.board(),
        run.process(), Optional.of("Compras"), openTask())),
        page.incidents());
    assertNotNull(page.nextCursor());
  }

  @Test
  void theLastPageHasNoCursor() {
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            QueryResponse.builder().items(List.of()).build()));

    Incidents.Page page = await(incidents.listOpen(WORKSPACE, null, 20));

    assertEquals(List.of(), page.incidents());
    assertNull(page.nextCursor());
  }

  @Test
  void keepsWhatAFileFieldAccepts() {
    Incident asking = openTask(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(new TaskForm.FormField("contrato", "Contrato",
            TaskForm.FieldType.FILE, true, List.of(), Optional.empty(),
            Optional.empty(), Optional.empty(), List.of(),
            Optional.of(new FileRules(List.of("pdf"), 1000)))),
        Map.of()));
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        asking);

    assertEquals(List.of(asking),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)).incidents());
    assertFalse(RunItem.of(WORKSPACE, withIncidents(Lifecycle.ACTIVE,
        Optional.empty(), openTask(groupForm())), STORED).toString()
        .contains("\"file\""));
  }

  @Test
  void keepsEveryKindOfSubfieldOfAGroup() {
    TaskForm.FormField names = new TaskForm.FormField("apelidos", "Apelidos",
        TaskForm.FieldType.LIST, false, List.of(),
        Optional.of(TaskForm.ItemType.TEXT));
    TaskForm.FormField note = new TaskForm.FormField("nota", "Nota",
        TaskForm.FieldType.LONG_TEXT, false, List.of());
    TaskForm.FormField contract = new TaskForm.FormField("contrato",
        "Contrato", TaskForm.FieldType.FILE, false, List.of(),
        Optional.empty(), Optional.empty(), Optional.empty(), List.of(),
        Optional.of(new FileRules(List.of("pdf"), 1000)));
    TaskForm.FormField document = new TaskForm.FormField("cnpj", "CNPJ",
        TaskForm.FieldType.TEXT, true, List.of(), Optional.empty(),
        Optional.of("cnpj"), Optional.of("linha.nota != \"\""), List.of(),
        Optional.empty(), Optional.of(new FieldCheck("c-1", "/v1/{valor}",
            "não", FieldCheck.ALLOW)));
    Incident asking = openTask(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(new TaskForm.FormField("socios", "Sócios",
            TaskForm.FieldType.GROUP, true, List.of(), Optional.empty(),
            Optional.empty(), Optional.empty(),
            List.of(names, note, contract, document))),
        Map.of()));
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        asking);

    assertEquals(List.of(asking),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)).incidents());
  }

  @Test
  void keepsTheCheckOfAField() {
    Incident asking = openTask(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(new TaskForm.FormField("cnpj", "CNPJ", TaskForm.FieldType.TEXT,
            true, List.of(), Optional.empty(), Optional.empty(),
            Optional.empty(), List.of(), Optional.empty(),
            Optional.of(new FieldCheck("c-1", "/v1/{valor}", "não",
                FieldCheck.BLOCK)))),
        Map.of()));
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        asking);

    assertEquals(List.of(asking),
        RunItem.toRun(RunItem.of(WORKSPACE, run, STORED)).incidents());
  }

}
