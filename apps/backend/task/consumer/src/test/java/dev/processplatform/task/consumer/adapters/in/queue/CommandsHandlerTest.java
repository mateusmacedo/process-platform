package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.batch;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.completionRequested;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.dispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.ofRun;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.plainDispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.rejected;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.remaining;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.withdrawn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.amazonaws.services.lambda.runtime.Context;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.application.service.ApplyDecisionRejection;
import dev.processplatform.task.core.application.service.BlockRunTasks;
import dev.processplatform.task.core.application.service.CloseRunTasks;
import dev.processplatform.task.core.application.service.CompleteDelegatedTask;
import dev.processplatform.task.core.application.service.InMemoryTasks;
import dev.processplatform.task.core.application.service.OpenTask;
import dev.processplatform.task.core.application.service.ReleaseRunTasks;
import dev.processplatform.task.core.application.service.SupersedeMigratedTasks;
import dev.processplatform.task.core.application.service.WithdrawTask;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;

class CommandsHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final ExpressionEngine EXPRESSIONS = new CelExpressionEngine();
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final TaskId TASK = new TaskId(InboxEvents.TASK);

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final CommandsHandler handler = new CommandsHandler(JSON,
      new InboxMessages(new OpenTask(tasks, CLOCK),
          new BlockRunTasks(tasks, CLOCK), new ReleaseRunTasks(tasks, CLOCK),
          new ApplyDecisionRejection(tasks, CLOCK),
          new RunEndings(new CloseRunTasks(tasks, CLOCK),
              new SupersedeMigratedTasks(tasks, CLOCK)),
          new CompleteDelegatedTask(tasks, CLOCK, EXPRESSIONS),
          new WithdrawTask(tasks, CLOCK)));

  private List<String> failedIn(byte[] batch, Context context)
      throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(batch), output, context);
    List<String> failed = new ArrayList<>();
    for (JsonNode failure : JSON.readTree(output.toByteArray())
        .path("batchItemFailures")) {
      failed.add(failure.path("itemIdentifier").asText());
    }
    return failed;
  }

  private List<String> failedIn(byte[] batch) throws IOException {
    return failedIn(batch, null);
  }

  private static String dispatch(String eventId, String token) {
    return event("task.dispatched.v1", eventId, 3, dispatched(token))
        .toString();
  }

  private static String ofTheRun(String type, String eventId, long version,
      ObjectNode body) {
    return event(type, eventId, version, body).toString();
  }

  private TaskState stateOf(TaskId task) {
    return tasks.get(WORKSPACE, task).state();
  }

  private void decideAsAna() {
    HumanTask open = tasks.get(WORKSPACE, TASK);
    Authorship by = new Authorship(WORKSPACE, Actor.of(new PersonId("p-ana")),
        new IdempotencyKey("k-decide"), NOW);
    tasks.put(WORKSPACE, open.decide(new TaskDecision(
        TaskDecision.Action.CHOOSE, List.of("x-ok"), Map.of("f-note", "ok"),
        Optional.empty(), Optional.empty()), by, EXPRESSIONS).state());
  }

  @Test
  void opensTheTaskOnlyOnceWhenTheSameMessageComesTwice() throws IOException {
    String message = dispatch("evt-1", "token-1");

    assertEquals(List.of(), failedIn(batch(message, message)));
    assertEquals(List.of(), failedIn(batch(message)));

    assertEquals(TaskState.OPEN, stateOf(TASK));
    assertEquals(1, tasks.writes());
  }

  @Test
  void opensTheTaskWithTheFormAndTheCauseOfTheMessage() throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    HumanTask opened = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskForm.StepKind.APPROVAL, opened.form().kind());
    assertEquals("x-no", opened.form().choices().get(1).id());
    assertEquals("e-late", opened.form().exceptions().get(0).id());
    assertEquals(List.of("Compra", "Serviço"),
        opened.form().fields().get(1).options());
    assertEquals("c-1", opened.card().value());
    assertEquals(2, opened.process().version());
    CommandContext context = tasks.contexts().get(0);
    assertEquals(Actor.system(), context.actor());
    assertEquals("evt-1", context.key().value());
    assertEquals("corr-1", context.correlationId());
    assertEquals(64, context.requestHash().length());
  }

  @Test
  void blocksAndReleasesTheTasksOfTheRun() throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    failedIn(batch(ofTheRun("run.paused.v1", "evt-2", 7, ofRun())));
    TaskState paused = stateOf(TASK);
    failedIn(batch(ofTheRun("run.resumed.v1", "evt-3", 8, ofRun())));

    assertEquals(TaskState.BLOCKED, paused);
    assertEquals(TaskState.OPEN, stateOf(TASK));
  }

  @Test
  void keepsTheTaskOpenWhenThePauseArrivesAfterALaterResume()
      throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    failedIn(batch(ofTheRun("run.resumed.v1", "evt-3", 8, ofRun()),
        ofTheRun("run.paused.v1", "evt-2", 7, ofRun())));

    assertEquals(TaskState.OPEN, stateOf(TASK));
  }

  @Test
  void returnsTheTaskToDecisionWhenTheWorkflowRefusesItForThePause()
      throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));
    decideAsAna();

    failedIn(batch(ofTheRun("run.decision-rejected.v1", "evt-4", 9,
        rejected("run_paused"))));

    assertEquals(TaskState.OPEN, stateOf(TASK));
  }

  @Test
  void returnsTheTaskToThePersonWithTheTextOfAnInvalidDecision()
      throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));
    decideAsAna();

    failedIn(batch(ofTheRun("run.decision-rejected.v1", "evt-4", 9,
        rejected("invalid_decision").put("message", "Preencha a Nota."))));

    HumanTask reopened = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskState.OPEN, reopened.state());
    assertEquals(Optional.of("Preencha a Nota."), reopened.rejection());
  }

  @Test
  void supersedesTheTaskWhoseStepClosedWithoutTheDecision()
      throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    assertEquals(List.of(), failedIn(batch(ofTheRun("task.withdrawn.v1",
        "evt-5", 9, withdrawn("token-1", "interrupted")))));

    assertEquals(TaskState.SUPERSEDED, stateOf(TASK));
  }

  @Test
  void supersedesTheTaskOfALevelThatATerminationEnded() throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    assertEquals(List.of(), failedIn(batch(ofTheRun("task.withdrawn.v1",
        "evt-5", 9, withdrawn("token-1", "terminated")))));

    assertEquals(TaskState.SUPERSEDED, stateOf(TASK));
  }

  @Test
  void leavesTheTaskExpiredWhenItsDueDateClosedTheStep() throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    assertEquals(List.of(), failedIn(batch(ofTheRun("task.withdrawn.v1",
        "evt-5", 9, withdrawn("token-1", "expired")))));

    assertEquals(TaskState.EXPIRED, stateOf(TASK));
  }

  @Test
  void opensTheTaskOfThePersonWithTheDueDateOfTheMessage()
      throws IOException {
    ObjectNode body = dispatched("token-1");
    body.putObject("assignee").put("kind", "person").put("id", "p-bruno");
    body.put("dueAt", "2026-12-11T09:30:00Z");

    assertEquals(List.of(), failedIn(batch(ofTheRun("task.dispatched.v1",
        "evt-1", 3, body))));

    HumanTask opened = tasks.get(WORKSPACE, TASK);
    assertEquals(
        TaskCandidates.of(TaskAssignee.person(new PersonId("p-bruno"))),
        opened.candidates());
    assertEquals(Optional.of(Instant.parse("2026-12-11T09:30:00Z")),
        opened.dueAt());
  }

  @Test
  void opensTheTaskOfARoleOfTheWorkspace() throws IOException {
    ObjectNode body = dispatched("token-1");
    body.putObject("assignee").put("kind", "role").put("id", "role-buyers");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    assertEquals(
        TaskCandidates.of(TaskAssignee.role(new RoleId("role-buyers"))),
        tasks.get(WORKSPACE, TASK).candidates());
  }

  @Test
  void opensATaskOfAnyMemberWithoutDueDateWhenTheMessageHasNeither()
      throws IOException {
    ObjectNode body = dispatched("token-1");
    body.putNull("assignee");
    body.putNull("dueAt");

    failedIn(batch(dispatch("evt-1", "token-2"),
        ofTheRun("task.dispatched.v1", "evt-2", 3, body)));

    HumanTask opened = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskCandidates.anyone(), opened.candidates());
    assertEquals(Optional.empty(), opened.dueAt());
    assertEquals(TaskCandidates.anyone(),
        tasks.get(WORKSPACE, new TaskId("r-1.token-2")).candidates());
  }

  @Test
  void returnsADispatchWithAnUnknownAssigneeOrDueDate() throws IOException {
    ObjectNode group = dispatched("token-1");
    group.putObject("assignee").put("kind", "group").put("id", "g-1");
    ObjectNode noDate = dispatched("token-2");
    noDate.put("dueAt", "amanhã");

    assertEquals(List.of("m-1", "m-2"), failedIn(batch(
        ofTheRun("task.dispatched.v1", "evt-1", 3, group),
        ofTheRun("task.dispatched.v1", "evt-2", 3, noDate))));
    assertNull(tasks.get(WORKSPACE, TASK));
  }

  @Test
  void returnsTheWithdrawalOfATaskThatHasNotArrivedYet() throws IOException {
    assertEquals(List.of("m-1"), failedIn(batch(ofTheRun("task.withdrawn.v1",
        "evt-5", 9, withdrawn("token-1", "path_ended")))));
  }

  @Test
  void opensTheTaskOfAStepThatAPersonResolvesUntilItRunsForReal()
      throws IOException {
    ObjectNode automated = plainDispatched("token-1")
        .put("nodeKind", "automated-task");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, automated)));

    assertEquals(TaskForm.StepKind.AUTOMATED_TASK,
        tasks.get(WORKSPACE, TASK).form().kind());
  }

  @Test
  void opensTheAdHocTaskAndSupersedesItWhenItIsCancelled()
      throws IOException {
    ObjectNode adHoc = plainDispatched("ad-hoc-1").put("nodeKind", "ad-hoc")
        .put("stepName", "Enviar o comprovante")
        .put("dueAt", "2026-12-11T09:30:00Z");
    TaskId task = new TaskId("r-1.ad-hoc-1");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, adHoc)));
    HumanTask opened = tasks.get(WORKSPACE, task);
    List<String> failed = failedIn(batch(ofTheRun("task.withdrawn.v1",
        "evt-2", 4, withdrawn("ad-hoc-1", "cancelled"))));

    assertEquals(TaskForm.StepKind.AD_HOC, opened.form().kind());
    assertEquals(TaskState.OPEN, opened.state());
    assertEquals(List.of(), failed);
    assertEquals(TaskState.SUPERSEDED, stateOf(task));
  }

  @Test
  void opensTheCompensationTaskWithWhatToUndo() throws IOException {
    ObjectNode compensation = plainDispatched("compensation-1")
        .put("nodeKind", "compensation")
        .put("stepName", "Desfazer: Aprovar compra")
        .put("description", "Avisar o fornecedor");
    ObjectNode withNull = plainDispatched("token-1");
    withNull.putNull("description");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, compensation),
        ofTheRun("task.dispatched.v1", "evt-2", 4, withNull)));

    TaskForm form = tasks.get(WORKSPACE, new TaskId("r-1.compensation-1"))
        .form();
    assertEquals(TaskForm.StepKind.COMPENSATION, form.kind());
    assertEquals(Optional.of("Avisar o fornecedor"), form.description());
    assertEquals(Optional.empty(),
        tasks.get(WORKSPACE, TASK).form().description());
  }

  @Test
  void readsWhetherEachExceptionEndsTheStep() throws IOException {
    ObjectNode body = dispatched("token-1");
    body.putArray("exceptions").addObject().put("id", "e-ask")
        .put("name", "Pedir dados").put("interrupting", false);

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    assertFalse(tasks.get(WORKSPACE, TASK).form().exceptions().get(0)
        .interrupting());
  }

  @Test
  void readsTheValuesTheFieldsStartWith() throws IOException {
    ObjectNode body = dispatched("token-1");
    body.putObject("initialValues").put("f-note", "Sem pendências")
        .put("f-kind", "Compra");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    assertEquals(Map.of("f-note", "Sem pendências", "f-kind", "Compra"),
        tasks.get(WORKSPACE, TASK).form().initialValues());
  }

  @Test
  void readsTheKeyAndTheVisibilityRuleOfTheFieldsThatHaveThem()
      throws IOException {
    ObjectNode body = dispatched("token-1");
    ((ArrayNode) body.get("fields")).addObject().put("id", "f-tax")
        .put("label", "CNPJ").put("type", "text").put("required", true)
        .put("key", "cnpj").put("visibleWhen", "formulario.tipo == \"PJ\"");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    List<TaskForm.FormField> fields = tasks.get(WORKSPACE, TASK).form()
        .fields();
    assertEquals(Optional.of("cnpj"), fields.get(2).key());
    assertEquals(Optional.of("formulario.tipo == \"PJ\""),
        fields.get(2).visibleWhen());
    assertEquals(Optional.empty(), fields.get(0).key());
    assertEquals(Optional.empty(), fields.get(0).visibleWhen());
  }

  @Test
  void readsTheSubfieldsOfAGroup() throws IOException {
    ObjectNode body = dispatched("token-1");
    ArrayNode subfields = ((ArrayNode) body.get("fields")).addObject()
        .put("id", "f-partners").put("label", "Sócios").put("type", "group")
        .put("required", true).putArray("fields");
    subfields.addObject().put("id", "s-name").put("label", "Nome")
        .put("type", "text").put("required", true).put("key", "nome");
    subfields.addObject().put("id", "s-role").put("label", "")
        .put("type", "choice").put("required", false).putArray("options")
        .add("Administrador").add("Cotista");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    List<TaskForm.FormField> fields = tasks.get(WORKSPACE, TASK).form()
        .fields();
    assertEquals(List.of(), fields.get(0).fields());
    assertEquals(
        List.of(
            new TaskForm.FormField("s-name", "Nome", TaskForm.FieldType.TEXT,
                true, List.of(), Optional.empty(), Optional.of("nome"),
                Optional.empty()),
            new TaskForm.FormField("s-role", "", TaskForm.FieldType.CHOICE,
                false, List.of("Administrador", "Cotista"))),
        fields.get(2).fields());
  }

  @Test
  void readsWhatAFileFieldAcceptsAndRefusesOneWithoutIt()
      throws IOException {
    ObjectNode body = dispatched("token-1");
    ObjectNode file = ((ArrayNode) body.get("fields")).addObject()
        .put("id", "f-file").put("label", "Contrato").put("type", "file")
        .put("required", true).putObject("file").put("maxBytes", 1000);
    file.putArray("types").add("pdf");
    ObjectNode broken = dispatched("token-2");
    ((ArrayNode) broken.get("fields")).addObject().put("id", "f-file")
        .put("label", "Contrato").put("type", "file").put("required", true);

    assertEquals(List.of("m-2"), failedIn(batch(
        ofTheRun("task.dispatched.v1", "evt-1", 3, body),
        ofTheRun("task.dispatched.v1", "evt-2", 3, broken))));

    assertEquals(Optional.of(new FileRules(List.of("pdf"), 1000)),
        tasks.get(WORKSPACE, TASK).form().fields().get(2).file());
  }

  @Test
  void readsTheCheckOfATextField() throws IOException {
    ObjectNode body = dispatched("token-1");
    ((ArrayNode) body.get("fields")).addObject().put("id", "f-cnpj")
        .put("label", "CNPJ").put("type", "text").put("required", true)
        .putObject("check").put("connectionId", "c-1")
        .put("path", "/v1/{valor}").put("message", "não");

    assertEquals(List.of(), failedIn(
        batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body))));

    assertEquals(
        Optional.of(new FieldCheck("c-1", "/v1/{valor}", "não", "allow")),
        tasks.get(WORKSPACE, TASK).form().fields().get(2).check());
  }

  @Test
  void refusesACheckWithoutItsMessage() throws IOException {
    ObjectNode body = dispatched("token-1");
    ((ArrayNode) body.get("fields")).addObject().put("id", "f-cnpj")
        .put("label", "CNPJ").put("type", "text").put("required", true)
        .putObject("check").put("connectionId", "c-1")
        .put("path", "/v1/{valor}");

    assertEquals(List.of("m-1"), failedIn(
        batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body))));
  }

  @Test
  void readsTheListFieldWithTheTypeOfItsItemsAndItsInitialTexts()
      throws IOException {
    ObjectNode body = dispatched("token-1");
    ((ArrayNode) body.get("fields")).addObject().put("id", "f-items")
        .put("label", "Itens").put("type", "list").put("required", true)
        .put("itemType", "number");
    body.putObject("initialValues").putArray("f-items").add("1500")
        .add("2.5");

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    TaskForm form = tasks.get(WORKSPACE, TASK).form();
    assertEquals(Optional.of(TaskForm.ItemType.NUMBER),
        form.fields().get(2).itemType());
    assertEquals(Optional.empty(), form.fields().get(0).itemType());
    assertEquals(Map.of("f-items", List.of("1500", "2.5")),
        form.initialValues());
  }

  @Test
  void readsTheItemOfTheTaskOfAForEach() throws IOException {
    ObjectNode body = dispatched("token-1");
    body.putObject("item").put("index", 1).put("value", "Gráfica Sul");
    ObjectNode numbered = dispatched("token-2");
    numbered.putObject("item").put("index", 0).put("value", 2.5);

    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3, body)));

    assertEquals(Optional.of(new TaskForm.Item(1, "Gráfica Sul")),
        tasks.get(WORKSPACE, TASK).form().item());
    assertEquals(Optional.empty(), dispatchedItemOf(dispatched("token-3")));
    assertEquals(2.5, ((Number) dispatchedItemOf(numbered).orElseThrow()
        .value()).doubleValue());
  }

  private Optional<TaskForm.Item> dispatchedItemOf(ObjectNode body)
      throws IOException {
    String taskId = body.get("taskId").asText();
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-" + taskId, 3,
        body)));
    return tasks.get(WORKSPACE, new TaskId(taskId)).form().item();
  }

  @Test
  void opensTheFormEmptyWhenTheMessageHasNoInitialValues()
      throws IOException {
    failedIn(batch(ofTheRun("task.dispatched.v1", "evt-1", 3,
        dispatched("token-1"))));

    assertEquals(Map.of(), tasks.get(WORKSPACE, TASK).form().initialValues());
  }

  @Test
  void supersedesTheDecisionTheWorkflowRefusesForTheClosedRun()
      throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));
    decideAsAna();

    failedIn(batch(ofTheRun("run.decision-rejected.v1", "evt-4", 9,
        rejected("run_closed"))));

    assertEquals(TaskState.SUPERSEDED, stateOf(TASK));
  }

  @Test
  void supersedesTheOpenTaskWhenTheRunMigratesToANewVersion()
      throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));
    ObjectNode migration = ofRun().put("migratedTo", "r-2")
        .put("activationId", "token-1");

    assertEquals(List.of(), failedIn(batch(
        ofTheRun("run.migrated.v1", "evt-6", 15, migration))));

    HumanTask superseded = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskState.SUPERSEDED, superseded.state());
    assertEquals(Optional.of(new TaskId("r-2.token-1")),
        superseded.successor());
  }

  @Test
  void closesTheOpenTasksWhenTheRunCloses() throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1"), dispatch("evt-2", "token-2")));

    assertEquals(List.of(), failedIn(batch(
        ofTheRun("run.closed.v1", "evt-5", 14, ofRun()))));

    assertEquals(TaskState.CLOSED, stateOf(TASK));
    assertEquals(TaskState.CLOSED, stateOf(new TaskId("r-1.token-2")));
  }

  private static String plainDispatch(String eventId) {
    return event("task.dispatched.v1", eventId, 3,
        plainDispatched("token-1")).toString();
  }

  @Test
  void completesTheStepWhoseRequiredFieldIsHidden() throws IOException {
    ObjectNode body = dispatched("token-1");
    body.put("resolution", "complete").putArray("choices");
    ArrayNode fields = body.putArray("fields");
    fields.addObject().put("id", "f-new").put("label", "Novo")
        .put("type", "checkbox").put("required", false).put("key", "novo");
    fields.addObject().put("id", "f-name").put("label", "Nome")
        .put("type", "text").put("required", true).put("key", "nome")
        .put("visibleWhen", "formulario.novo");
    body.remove("initialValues");

    assertEquals(List.of(), failedIn(batch(
        ofTheRun("task.dispatched.v1", "evt-1", 3, body),
        completionRequested("evt-2", InboxEvents.RUN).toString())));

    assertEquals(TaskState.DECIDED, stateOf(TASK));
  }

  @Test
  void completesTheStepInTheNameOfThePersonWhoTookTheChildToDone()
      throws IOException {
    failedIn(batch(plainDispatch("evt-1")));

    String request = completionRequested("evt-2", InboxEvents.RUN).toString();
    assertEquals(List.of(), failedIn(batch(request, request)));

    HumanTask decided = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskState.DECIDED, decided.state());
    assertEquals(Actor.of(new PersonId("p-ana")),
        decided.decided().orElseThrow().by());
    assertEquals(Optional.of("Concluída pelo cartão filho Revisar."),
        decided.decided().orElseThrow().decision().note());
    assertEquals(2, tasks.writes());
  }

  @Test
  void leavesTheTaskOfAClosedRunAsItIs() throws IOException {
    failedIn(batch(plainDispatch("evt-1"),
        ofTheRun("run.closed.v1", "evt-2", 9, ofRun())));

    assertEquals(List.of(), failedIn(batch(
        completionRequested("evt-3", InboxEvents.RUN).toString())));
    assertEquals(TaskState.CLOSED, stateOf(TASK));
  }

  @Test
  void returnsTheCompletionOfAStepThatAsksForAChoice() throws IOException {
    failedIn(batch(dispatch("evt-1", "token-1")));

    assertEquals(List.of("m-1"), failedIn(batch(
        completionRequested("evt-2", InboxEvents.RUN).toString())));
    assertEquals(TaskState.OPEN, stateOf(TASK));
  }

  @Test
  void returnsOnlyTheMessagesThatFailed() throws IOException {
    ObjectNode withoutStepName = dispatched("token-2");
    withoutStepName.remove("stepName");
    ObjectNode withoutVersion = event("run.paused.v1", "evt-6", 1, ofRun());
    ((ObjectNode) withoutVersion.path("detail")).put("aggregateVersion", "1");

    List<String> failed = failedIn(batch(dispatch("evt-1", "token-1"),
        "{not json",
        ofTheRun("card.moved.v1", "evt-3", 1, ofRun()),
        ofTheRun("task.dispatched.v1", "evt-4", 1, withoutStepName),
        ofTheRun("run.decision-rejected.v1", "evt-5", 1,
            rejected("run_lost")),
        withoutVersion.toString()));

    assertEquals(List.of("m-2", "m-3", "m-4", "m-5", "m-6"), failed);
    assertEquals(TaskState.OPEN, stateOf(TASK));
  }

  @Test
  void returnsTheMessagesItHasNoTimeLeftFor() throws IOException {
    List<String> failed = failedIn(
        batch(dispatch("evt-1", "token-1"), dispatch("evt-2", "token-2")),
        remaining(1_000));

    assertEquals(List.of("m-1", "m-2"), failed);
    assertEquals(0, tasks.writes());
  }

  @Test
  void handlesTheBatchWhileTheFunctionHasTime() throws IOException {
    assertEquals(List.of(), failedIn(batch(dispatch("evt-1", "token-1")),
        remaining(60_000)));

    assertEquals(TaskState.OPEN, stateOf(TASK));
  }

  @Test
  void answersAnEmptyBatchWithNoFailures() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    handler.handleRequest(new ByteArrayInputStream("{\"Records\":[]}"
        .getBytes(StandardCharsets.UTF_8)), output, null);

    assertEquals("{\"batchItemFailures\":[]}", output.toString(
        StandardCharsets.UTF_8));
    assertNull(tasks.get(WORKSPACE, TASK));
  }
}
