package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FileReference;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.domain.model.ActivityState;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.Decided;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPresentation;
import dev.processplatform.task.core.domain.model.TaskPriority;
import dev.processplatform.task.core.domain.model.TaskState;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class TaskItemTest {

  private static HumanTask readBack(HumanTask task) {
    return TaskItem.toTask(TaskItem.of(WORKSPACE, task, STORED));
  }

  @Test
  void keepsTheTaskInItsOwnPartitionWithTheIndexKeys() {
    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE,
        TaskSamples.openTask(), STORED);

    String listed = "open#2026-12-10T09:30:00.500000000Z#r-1.token-1";
    assertEquals("WS#w-1#TASK#r-1.token-1", item.get("pk").s());
    assertEquals("TASK", item.get("sk").s());
    assertEquals("WS#w-1#TASKS", item.get("gsi1pk").s());
    assertEquals(listed, item.get("gsi1sk").s());
    assertEquals("WS#w-1#BOARD#b-1#TASKS", item.get("gsi2pk").s());
    assertEquals(listed, item.get("gsi2sk").s());
    assertEquals("5", item.get("revision").n());
  }

  @Test
  void keepsTheTaskInThePartitionOfItsAssignee() {
    HumanTask task = TaskSamples.claimedTask(TaskSamples.TASK,
        TaskAssignee.role(new RoleId("role-buyers")), 0);

    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE, task, STORED);

    assertEquals("WS#w-1#ASSIGNEE#ROLE#role-buyers", item.get("gsi4pk").s());
    assertEquals("open#2026-12-10T09:30:00.500000000Z#r-1.token-1",
        item.get("gsi4sk").s());
    assertEquals("ROLE#role-buyers", item.get("assigneeKey").s());
    assertEquals("p-ana", item.get("claimedBy").s());
    assertEquals("2026-12-10T10:00:00Z", item.get("claimedAt").s());
    assertEquals("2026-12-11T09:30:00Z", item.get("dueAt").s());
  }

  @Test
  void keepsEveryCandidateAndIndexesTheFirst() {
    HumanTask task = TaskSamples.claimedTask(TaskSamples.TASK,
        new TaskCandidates(List.of(
            TaskAssignee.role(new RoleId("role-buyers")),
            TaskAssignee.group(
                new GroupRef(GroupKind.POSITION, new GroupId("pos-1"))),
            TaskAssignee.person(new PersonId("p-bruno")))),
        0);

    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE, task, STORED);

    assertEquals("PERSON#p-bruno", item.get("assigneeKey").s());
    assertEquals("WS#w-1#ASSIGNEE#PERSON#p-bruno", item.get("gsi4pk").s());
    assertEquals(
        List.of(AttributeValue.fromS("PERSON#p-bruno"),
            AttributeValue.fromS("POSITION#pos-1"),
            AttributeValue.fromS("ROLE#role-buyers")),
        item.get("candidateKeys").l());
    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void readsAnItemStoredBeforeSeveralCandidatesWithItsOnlyOne() {
    HumanTask task = TaskSamples.claimedTask(TaskSamples.TASK,
        TaskAssignee.role(new RoleId("role-buyers")), 0);

    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE, task, STORED);

    assertFalse(item.containsKey("candidateKeys"));
    assertEquals(
        TaskCandidates.of(TaskAssignee.role(new RoleId("role-buyers"))),
        TaskItem.toTask(item).candidates());
  }

  @Test
  void keepsTheTaskOfNobodyOutOfEveryInboxAndReadsItBackAsSuch() {
    HumanTask task = TaskSamples.claimedTask(TaskSamples.TASK,
        TaskCandidates.nobody(), 0);

    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE, task, STORED);

    assertFalse(item.containsKey("gsi4pk"));
    assertFalse(item.containsKey("gsi4sk"));
    assertFalse(item.containsKey("assigneeKey"));
    assertEquals(List.of(), item.get("candidateKeys").l());
    assertEquals("WS#w-1#TASKS", item.get("gsi1pk").s());
    assertEquals(TaskCandidates.nobody(),
        TaskItem.toTask(item).candidates());
  }

  @Test
  void readsBackTheAssigneeTheClaimAndTheDueDate() {
    HumanTask task = TaskSamples.claimedTask(TaskSamples.TASK,
        TaskAssignee.person(new PersonId("p-bruno")), 0);

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void leavesTheClaimAndTheDueDateOutOfAFreeTaskWithoutThem() {
    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE,
        TaskSamples.openTask(), STORED);

    assertEquals("ANYONE", item.get("assigneeKey").s());
    assertEquals("WS#w-1#ASSIGNEE#ANYONE", item.get("gsi4pk").s());
    assertFalse(item.containsKey("claimedBy"));
    assertFalse(item.containsKey("claimedAt"));
    assertFalse(item.containsKey("dueAt"));
  }

  @Test
  void readsTheSuccessorOfATaskSupersededByTheMigration() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    assertEquals(Optional.empty(), TaskItem.toTask(item).successor());

    item.put("successorId", AttributeValue.fromS("r-2.token-1"));

    assertEquals(Optional.of(new TaskId("r-2.token-1")),
        TaskItem.toTask(item).successor());
  }

  @Test
  void readsAnItemStoredBeforeTheAssigneeAsATaskOfAnyMember() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    item.remove("assigneeKey");
    item.remove("gsi4pk");
    item.remove("gsi4sk");

    HumanTask task = TaskItem.toTask(item);

    assertEquals(TaskCandidates.anyone(), task.candidates());
    assertEquals(Optional.empty(), task.claim());
    assertEquals(Optional.empty(), task.dueAt());
  }

  @Test
  void putsTheTaskInThePartitionOfItsRun() {
    Map<String, AttributeValue> item = TaskItem.inRun(WORKSPACE,
        TaskSamples.openTask());

    assertEquals("WS#w-1#RUN#r-1", item.get("pk").s());
    assertEquals("TASK#r-1.token-1", item.get("sk").s());
    assertEquals("r-1.token-1", item.get("taskId").s());
  }

  @Test
  void readsBackAnOpenTaskWithItsForm() {
    HumanTask task = TaskSamples.openTask();

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void readsBackADecidedTaskWithTheValuesAsTheyWere() {
    HumanTask task = TaskSamples.decidedTask();

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void keepsTheDecimalValueWithoutPassingThroughDouble() {
    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE,
        TaskSamples.decidedTask(), STORED);

    assertTrue(item.get("decided").s().contains("\"f-amount\":18500.50"));
  }

  @Test
  void leavesTheDecisionOutOfAnOpenTask() {
    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE,
        TaskSamples.openTask(), STORED);

    assertFalse(item.containsKey("decided"));
    assertFalse(item.get("runPaused").bool());
    assertEquals("0", item.get("runVersion").n());
  }

  @Test
  void refusesAStoredStateItDoesNotKnow() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    item.put("state", AttributeValue.fromS("lost"));

    assertThrows(IllegalStateException.class, () -> TaskItem.toTask(item));
  }

  @Test
  void readsBackTheRefusalOfTheProcessAndTheMarkOfEachException() {
    HumanTask open = TaskSamples.openTask();
    TaskForm form = new TaskForm(StepKind.WAIT_EVENT, Resolution.COMPLETE,
        List.of(), List.of(new ExceptionOption("e-ask", "Pedir dados", false)),
        List.of(), Map.of());
    HumanTask task = new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), form, TaskState.OPEN, open.runPause(),
        Optional.empty(), open.openedAt(), open.revision(),
        Optional.of("Preencha o campo Valor."));

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void readsBackTheKeyAndTheVisibilityRuleOnlyInTheFormThatHasThem() {
    HumanTask open = TaskSamples.openTask();
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new TaskForm.FormField("f-new", "Novo",
                TaskForm.FieldType.CHECKBOX, false, List.of(),
                Optional.empty(), Optional.of("novo"), Optional.empty()),
            new TaskForm.FormField("f-name", "Nome",
                TaskForm.FieldType.TEXT, true, List.of(), Optional.empty(),
                Optional.of("nome"), Optional.of("formulario.novo"))),
        Map.of());
    HumanTask task = new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), form, TaskState.OPEN, open.runPause(),
        Optional.empty(), open.openedAt(), open.revision(),
        Optional.empty());

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
    String plain = TaskParts.form(open.form());
    assertFalse(plain.contains("visibleWhen"));
    assertFalse(plain.contains("\"key\""));
  }

  @Test
  void readsBackAListFieldWithTheTypeOfItsItemsAndAListValue() {
    HumanTask open = TaskSamples.openTask();
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new TaskForm.FormField("f-items", "Itens",
            TaskForm.FieldType.LIST, true, List.of(),
            Optional.of(TaskForm.ItemType.DATE))),
        Map.of("f-items", List.of("2026-12-20")));
    TaskDecision decision = new TaskDecision(TaskDecision.Action.COMPLETE,
        List.of(), Map.of("f-items", List.of("a", new BigDecimal("2.5"))),
        Optional.empty(), Optional.empty());
    HumanTask task = new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), form, TaskState.DECIDED,
        open.runPause(), Optional.of(new Decided(decision, TaskSamples.ANA,
            Instant.parse("2026-12-10T11:00:00Z"))),
        open.openedAt(), open.revision(), Optional.empty());

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void readsBackAGroupWithItsSubfieldsAndItsRows() {
    HumanTask open = TaskSamples.openTask();
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new TaskForm.FormField("f-partners", "Sócios",
            TaskForm.FieldType.GROUP, true, List.of(), Optional.empty(),
            Optional.empty(), Optional.empty(),
            List.of(
                new TaskForm.FormField("s-name", "Nome",
                    TaskForm.FieldType.TEXT, true, List.of()),
                new TaskForm.FormField("s-role", "Papel",
                    TaskForm.FieldType.CHOICE, false,
                    List.of("Administrador", "Cotista"))))),
        Map.of());
    TaskDecision decision = new TaskDecision(TaskDecision.Action.COMPLETE,
        List.of(),
        Map.of("f-partners",
            List.of(Map.of("s-name", "Ana", "s-role", "Cotista"),
                Map.of("s-name", "Bruno"))),
        Optional.empty(), Optional.empty());
    HumanTask task = new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), form, TaskState.DECIDED,
        open.runPause(), Optional.of(new Decided(decision, TaskSamples.ANA,
            Instant.parse("2026-12-10T11:00:00Z"))),
        open.openedAt(), open.revision(), Optional.empty());

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
    assertFalse(TaskParts.form(form).contains("\"fields\":[]"));
  }

  @Test
  void readsBackTheItemOfTheTaskOfAForEach() {
    HumanTask open = TaskSamples.openTask();
    TaskForm form = new TaskForm(StepKind.FOR_EACH, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(),
        Optional.of(new TaskForm.Item(1, "Gráfica Sul")));
    HumanTask task = new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), form, TaskState.OPEN, open.runPause(),
        Optional.empty(), open.openedAt(), open.revision(), Optional.empty());

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
  }

  @Test
  void readsBackWhatToUndoOfACompensationTaskAndLeavesItOutOfTheOthers() {
    HumanTask open = TaskSamples.openTask();
    TaskForm form = new TaskForm(StepKind.COMPENSATION, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.of("Estornar o pagamento"));
    HumanTask task = new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), form, TaskState.OPEN, open.runPause(),
        Optional.empty(), open.openedAt(), open.revision(), Optional.empty());

    assertEquals(TaskSamples.revised(task, STORED), readBack(task));
    assertFalse(TaskItem.of(WORKSPACE, open, STORED).get("form").s()
        .contains("description"));
  }

  @Test
  void readsBackTheSubjectTheInstructionsAndTheExpectedResult() {
    TaskForm form = presentedAs(new TaskPresentation(
        Optional.of("Compra de Notebook"), Optional.of("Confira o orçamento."),
        Optional.of("Compra decidida")));
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    item.put("form", AttributeValue.fromS(TaskParts.form(form)));

    assertEquals(form, TaskItem.toTask(item).form());
  }

  @Test
  void leavesThePresentationOutOfTheFormThatHasNone() {
    String stored = TaskParts.form(presentedAs(TaskPresentation.NONE));

    assertFalse(stored.contains("subject"));
    assertFalse(stored.contains("instructions"));
    assertFalse(stored.contains("expectedResult"));
  }

  private static TaskForm presentedAs(TaskPresentation presentation) {
    TaskForm form = TaskSamples.approvalForm();
    return new TaskForm(form.kind(), form.resolution(), form.choices(),
        form.exceptions(), form.fields(), form.initialValues(), form.item(),
        form.description(), presentation);
  }

  @Test
  void keepsThePriorityAndReadsItBack() {
    Authorship ana = new Authorship(WORKSPACE, TaskSamples.ANA,
        new IdempotencyKey("k-priority"), TaskSamples.OPENED);
    HumanTask urgent = TaskSamples.openTask()
        .prioritize(new TaskPriority(1), ana).state();

    Map<String, AttributeValue> item = TaskItem.of(WORKSPACE, urgent, STORED);

    assertEquals("1", item.get("priority").n());
    assertEquals(new TaskPriority(1), TaskItem.toTask(item).priority());
    assertEquals(TaskSamples.revised(urgent, STORED), readBack(urgent));
  }

  @Test
  void readsAnItemStoredBeforeThePriorityWithTheDefaultOne() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    assertEquals("5", item.get("priority").n());
    item.remove("priority");

    HumanTask task = TaskItem.toTask(item);

    assertEquals(TaskPriority.DEFAULT, task.priority());
    assertEquals(ActivityState.ACTIVE, task.activityState());
    assertEquals(Optional.empty(), task.actualOwner());
  }

  @Test
  void readsTheOwnerOfAClaimedTaskStoredBeforeThePriority() {
    Map<String, AttributeValue> item = new HashMap<>(TaskItem.of(WORKSPACE,
        TaskSamples.claimedTask(TaskSamples.TASK, TaskAssignee.anyone(), 0),
        STORED));
    item.remove("priority");

    assertEquals(Optional.of(new PersonId("p-ana")),
        TaskItem.toTask(item).actualOwner());
  }

  @Test
  void leavesTheRefusalOutOfATaskWithoutIt() {
    assertFalse(TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED)
        .containsKey("rejection"));
  }

  @Test
  void readsAnExceptionStoredBeforeTheMarkAsInterrupting() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    item.put("form", AttributeValue.fromS("{\"kind\":\"task\","
        + "\"resolution\":\"complete\",\"choices\":[],"
        + "\"exceptions\":[{\"id\":\"e-late\",\"name\":\"Atrasou\"}],"
        + "\"fields\":[]}"));

    assertTrue(TaskItem.toTask(item).form().exceptions().get(0)
        .interrupting());
  }

  @Test
  void readsAFormStoredBeforeTheInitialValuesWithoutThem() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    item.put("form", AttributeValue.fromS("{\"kind\":\"task\","
        + "\"resolution\":\"complete\",\"choices\":[],"
        + "\"exceptions\":[],\"fields\":[]}"));

    assertEquals(Map.of(), TaskItem.toTask(item).form().initialValues());
  }

  @Test
  void refusesAFormStoredOutsideJson() {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskItem.of(WORKSPACE, TaskSamples.openTask(), STORED));
    item.put("form", AttributeValue.fromS("not json"));

    assertThrows(IllegalStateException.class, () -> TaskItem.toTask(item));
  }

  @Test
  void readsBackAFileFieldAndTheReferenceOfItsValue() {
    FormField field = new FormField("f-file", "Contrato", FieldType.FILE,
        true, List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(), Optional.of(new FileRules(List.of("pdf"), 500)));
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(field),
        Map.of());
    Map<String, Object> reference = new FileReference("file-1", "r.t",
        "a.pdf", "application/pdf", 3).toValue();

    assertEquals(form, TaskParts.form(TaskParts.form(form)));
    Decided decided = new Decided(
        new TaskDecision(TaskDecision.Action.COMPLETE, List.of(),
            Map.of("f-file", reference), Optional.empty(), Optional.empty()),
        Actor.system(), Instant.parse("2026-12-10T12:00:00Z"));

    assertEquals(reference, TaskParts.decided(TaskParts.decided(decided))
        .decision().values().get("f-file"));
  }

  @Test
  void readsBackTheCheckOfAFieldAndTheUncheckedOnesOfTheDecision() {
    FormField field = new FormField("f-cnpj", "CNPJ", FieldType.TEXT, true,
        List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(), Optional.empty(), Optional.of(new FieldCheck("c-1",
            "/v1/{valor}", "não", FieldCheck.BLOCK)));
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(field),
        Map.of());
    Decided decided = new Decided(
        new TaskDecision(TaskDecision.Action.COMPLETE, List.of(), Map.of(),
            Optional.empty(), Optional.empty()),
        Actor.system(), Instant.parse("2026-12-10T12:00:00Z"),
        List.of("f-cnpj"));

    assertEquals(form, TaskParts.form(TaskParts.form(form)));
    assertEquals(List.of("f-cnpj"),
        TaskParts.decided(TaskParts.decided(decided)).uncheckedFields());
  }

  @Test
  void readsTheDecisionStoredBeforeTheUncheckedFields() {
    String stored = "{\"action\":\"complete\",\"exits\":[],"
        + "\"values\":{},\"by\":\"system\","
        + "\"at\":\"2026-12-10T12:00:00Z\"}";

    assertEquals(List.of(), TaskParts.decided(stored).uncheckedFields());
  }

  @Test
  void readsBackAGroupWithEveryKindOfSubfieldAndItsCells() {
    FormField names = new FormField("s-names", "Apelidos", FieldType.LIST,
        false, List.of(), Optional.of(TaskForm.ItemType.TEXT));
    FormField note = new FormField("s-note", "Nota", FieldType.LONG_TEXT,
        false, List.of());
    FormField contract = new FormField("s-doc", "Contrato", FieldType.FILE,
        false, List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(), Optional.of(new FileRules(List.of("pdf"), 500)));
    FormField document = new FormField("s-cnpj", "CNPJ", FieldType.TEXT, true,
        List.of(), Optional.empty(), Optional.of("cnpj"),
        Optional.of("linha.cnpj != \"\""), List.of(), Optional.empty(),
        Optional.of(new FieldCheck("c-1", "/v1/{valor}", "não",
            FieldCheck.ALLOW)));
    FormField group = new FormField("f-partners", "Sócios", FieldType.GROUP,
        true, List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(names, note, contract, document));
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(group),
        Map.of());
    Map<String, Object> reference = new FileReference("file-1", "r.t",
        "a.pdf", "application/pdf", 3).toValue();
    List<Object> rows = List.of(Map.of("s-names", List.of("Ana", "Aninha"),
        "s-note", "linha 1\nlinha 2", "s-doc", reference, "s-cnpj", "11"));
    Decided decided = new Decided(
        new TaskDecision(TaskDecision.Action.COMPLETE, List.of(),
            Map.of("f-partners", rows), Optional.empty(), Optional.empty()),
        Actor.system(), Instant.parse("2026-12-10T12:00:00Z"),
        List.of("f-partners/1/s-cnpj"));

    assertEquals(form, TaskParts.form(TaskParts.form(form)));
    Decided read = TaskParts.decided(TaskParts.decided(decided));
    assertEquals(rows, read.decision().values().get("f-partners"));
    assertEquals(List.of("f-partners/1/s-cnpj"), read.uncheckedFields());
  }

  @Test
  void readsAGroupStoredBeforeTheNewKindsOfSubfield() {
    String stored = "{\"kind\":\"task\",\"resolution\":\"complete\","
        + "\"choices\":[],\"exceptions\":[],\"fields\":[{\"id\":\"f-g\","
        + "\"label\":\"Sócios\",\"type\":\"group\",\"required\":true,"
        + "\"options\":[],\"fields\":[{\"id\":\"s-name\","
        + "\"label\":\"Nome\",\"type\":\"text\",\"required\":true,"
        + "\"options\":[]}]}],\"initialValues\":{}}";

    FormField name = new FormField("s-name", "Nome", FieldType.TEXT, true,
        List.of());
    assertEquals(
        List.of(new FormField("f-g", "Sócios", FieldType.GROUP, true,
            List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
            List.of(name))),
        TaskParts.form(stored).fields());
  }

}
