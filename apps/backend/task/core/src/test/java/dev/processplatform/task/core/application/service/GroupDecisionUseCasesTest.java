package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.GroupSize;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.FileContent;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;

class GroupDecisionUseCasesTest {

  private static final String GROUP = "g-members";
  private static final String MARKER = "MARCADOR-SECRETO";
  private static final String REFUSED = "CNPJ não encontrado";
  private static final String PATH = "/v1/{valor}";
  private static final int BIGGEST_NOTE = 2033;
  private static final int LEFT_OVER = 49;

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final FakeTaskFiles files = new FakeTaskFiles();
  private final FakeTaskFileContents contents = new FakeTaskFileContents();
  private final RecordingChecker checker = new RecordingChecker();
  private final FieldChecks checks = new FieldChecks(checker,
      Duration.ofMillis(200));
  private final DecideTask decide = new DecideTask(grants, people, tasks,
      new DecisionFiles(files, contents), CLOCK, EXPRESSIONS, checks);
  private final SendTaskFile send = new SendTaskFile(grants, people, tasks,
      files, contents, CLOCK);
  private final CheckTaskField typing = new CheckTaskField(grants, people,
      tasks, CLOCK, checks, new InMemoryFieldCheckReceipts(CLOCK));

  /** O conferidor que também guarda os lotes pedidos. */
  private static final class RecordingChecker extends FakeFieldChecker {

    private final List<Batch> batches = new ArrayList<>();

    @Override
    public Uni<List<FieldVerdict>> checkAll(Batch batch) {
      batches.add(batch);
      return super.checkAll(batch);
    }
  }

  private static FormField checked(String id, String label,
      String whenUnavailable, String visibleWhen, boolean required) {
    return new FormField(id, label, FieldType.TEXT, required, List.of(),
        Optional.empty(), Optional.of(id.substring(2)),
        Optional.ofNullable(visibleWhen), List.of(), Optional.empty(),
        Optional.of(new FieldCheck("c-1", PATH, REFUSED, whenUnavailable)));
  }

  private static FormField plain(String id, String label, FieldType type) {
    return new FormField(id, label, type, false, List.of(), Optional.empty(),
        Optional.of(id.substring(2)), Optional.empty());
  }

  private static FormField group(FormField... subfields) {
    return new FormField(GROUP, "Sócios", FieldType.GROUP, false, List.of(),
        Optional.empty(), Optional.of("socios"), Optional.empty(),
        List.of(subfields));
  }

  private static TaskForm form(FormField... fields) {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(fields), Map.of());
  }

  private static TaskForm members() {
    return form(checked("f-top", "Matriz", FieldCheck.ALLOW, null, false),
        group(plain("s-role", "Papel", FieldType.TEXT),
            checked("s-cnpj", "CNPJ", FieldCheck.BLOCK,
                "linha.role == \"PJ\"", true),
            checked("s-code", "Código", FieldCheck.ALLOW, null, false),
            new FormField("s-doc", "Contrato", FieldType.FILE, false,
                List.of(), Optional.empty(), Optional.of("doc"),
                Optional.empty(), List.of(),
                Optional.of(new FileRules(List.of("pdf"), 1_000)))));
  }

  @BeforeEach
  void storeTheTaskAndAllowTheWork() {
    tasks.put(WORKSPACE, openTask(members()));
    grants.allow(WORKSPACE, TaskPermission.COMPLETE, TaskPermission.READ);
  }

  private static Map<String, Object> row(Object... pairs) {
    Map<String, Object> cells = new LinkedHashMap<>();
    for (int at = 0; at < pairs.length; at += 2) {
      cells.put((String) pairs[at], pairs[at + 1]);
    }
    return cells;
  }

  private static Map<String, Object> rows(Object... rows) {
    return Map.of(GROUP, List.of(rows));
  }

  private Uni<HumanTask> deciding(Map<String, Object> values) {
    return decide.execute(new DecideTask.Command(
        new TaskTarget(WORKSPACE, TASK), complete(values), new CommandRequest(
            new IdempotencyKey("k-1"), "hash-1", "corr-1")));
  }

  private static Object decidedRows(HumanTask task) {
    return task.decided().orElseThrow().decision().values().get(GROUP);
  }

  private List<String> asked() {
    return checker.requests().stream()
        .map(request -> request.field().fieldId()).toList();
  }

  private static List<String> names(TaskError error) {
    return error.fields().stream().map(TaskError.Field::name).toList();
  }

  @Test
  void aHiddenSubfieldIsNotDemandedCheckedNorWritten() {
    HumanTask task = await(deciding(rows(
        row("s-role", "PF", "s-cnpj", "11"))));

    assertEquals(List.of(row("s-role", "PF")), decidedRows(task));
    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void everyProblemOfTheRowsComesWithItsAddress() {
    TaskError error = assertFails(Code.INVALID_INPUT, deciding(rows(
        row("s-role", "PJ"),
        row("s-role", "PJ", "s-cnpj", "9".repeat(201)))));

    assertEquals(List.of(GROUP + "/1/s-cnpj", GROUP + "/2/s-cnpj"),
        names(error));
    assertEquals("Preencha o campo Sócios, linha 1: CNPJ.",
        error.getMessage());
    assertEquals(0, tasks.writes());
  }

  @Test
  void aRefusedCellIsNamedByItsAddressAndNeverByItsValue() {
    checker.answer(GROUP + "/2/s-code", FieldVerdict.REFUSED);

    TaskError error = assertFails(Code.FIELD_CHECK_REFUSED, deciding(rows(
        row("s-role", "PF", "s-code", "ok"),
        row("s-role", "PF", "s-code", MARKER))));

    assertEquals(List.of(new TaskError.Field(GROUP + "/2/s-code", REFUSED)),
        error.fields());
    assertFalse(error.getMessage().contains(MARKER));
    assertEquals(0, tasks.writes());
  }

  @Test
  void asksOneBatchWithEachDistinctValueOnceAlongWithTheTopFields() {
    Map<String, Object> values = new LinkedHashMap<>(rows(
        row("s-role", "PF", "s-code", "same"),
        row("s-role", "PF", "s-code", "same")));
    values.put("f-top", "top");

    await(deciding(values));

    assertEquals(1, checker.batches.size());
    assertEquals(List.of("f-top", GROUP + "/1/s-code"), asked());
    assertEquals(3, checker.batches.get(0).cells());
  }

  @Test
  void aRefusedValueRefusesEveryCellThatRepeatsIt() {
    checker.answer(GROUP + "/1/s-code", FieldVerdict.REFUSED);

    TaskError error = assertFails(Code.FIELD_CHECK_REFUSED, deciding(rows(
        row("s-role", "PF", "s-code", "same"),
        row("s-role", "PF", "s-code", "same"))));

    assertEquals(List.of(GROUP + "/1/s-code", GROUP + "/2/s-code"),
        names(error));
  }

  private static List<Object> distinctRows(int count) {
    List<Object> rows = new ArrayList<>();
    for (int at = 0; at < count; at++) {
      rows.add(row("s-role", "PF", "s-code", "v-" + at));
    }
    return rows;
  }

  @Test
  void acceptsFiftyDistinctValuesAndRefusesFiftyOne() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(GROUP, distinctRows(FieldChecks.MAX_DISTINCT_VALUES));
    values.put("f-top", "one-more");

    TaskError error = assertFails(Code.TOO_MANY_CHECKED_VALUES,
        deciding(values));

    assertTrue(error.getMessage().contains("51"), error.getMessage());
    assertTrue(checker.batches.isEmpty());
    assertEquals(0, tasks.writes());
    values.remove("f-top");
    await(deciding(values));
    assertEquals(50, asked().size());
  }

  @Test
  void theLimitOfRateOfACellNeverBecomesWithoutAnswer() {
    checker.fail(GROUP + "/1/s-code", TaskError.tooManyChecks("limite"));

    assertFails(Code.TOO_MANY_CHECKS,
        deciding(rows(row("s-role", "PF", "s-code", "a"))));

    assertEquals(0, tasks.writes());
  }

  @Test
  void aBlockingCellWithoutAnswerStopsTheDecision() {
    checker.answer(GROUP + "/1/s-cnpj", FieldVerdict.UNAVAILABLE);

    TaskError error = assertFails(Code.FIELD_CHECK_UNAVAILABLE,
        deciding(rows(row("s-role", "PJ", "s-cnpj", "11"))));

    assertEquals(List.of(GROUP + "/1/s-cnpj"), names(error));
    assertEquals(0, tasks.writes());
  }

  @Test
  void allowingCellsWithoutAnswerAreMarkedByAddress() {
    checker.answer(GROUP + "/1/s-code", FieldVerdict.UNAVAILABLE);

    HumanTask task = await(deciding(rows(
        row("s-role", "PF", "s-code", "same"),
        row("s-role", "PF", "s-code", "same"))));

    assertEquals(List.of(GROUP + "/1/s-code", GROUP + "/2/s-code"),
        task.decided().orElseThrow().uncheckedFields());
  }

  @Test
  void theBatchSlowerThanTheDeadlineCountsAsWithoutAnswer() {
    checker.stall(GROUP + "/1/s-code");

    HumanTask task = await(deciding(rows(
        row("s-role", "PF", "s-code", "a"),
        row("s-role", "PF", "s-code", "b"))));

    assertEquals(List.of(GROUP + "/1/s-code", GROUP + "/2/s-code"),
        task.decided().orElseThrow().uncheckedFields());
    assertEquals(Duration.ofSeconds(8), FieldChecks.DEADLINE);
  }

  @Test
  void withoutACellTheFieldsAreAskedOneByOneAsBefore() {
    await(deciding(Map.of("f-top", "top")));

    assertEquals(List.of("f-top"), asked());
    assertTrue(checker.batches.isEmpty());
  }

  @Test
  void theTypedValueOfACellIsCheckedByItsSubfield() {
    await(typing.execute(
        new CheckTaskField.Command(new TaskTarget(WORKSPACE, TASK), "s-code",
            "a", Optional.of(GROUP)),
        new CheckTaskField.Key(
            new dev.processplatform.idempotency.IdempotencyKey(
                UUID.randomUUID().toString()),
            "hash", () -> {
            }, failure -> {
            })));

    assertEquals(List.of(GROUP + "/s-code"), asked());
  }

  private SendTaskFile.Command sending(String field, Optional<String> group) {
    return new SendTaskFile.Command(new TaskTarget(WORKSPACE, TASK), field,
        "a.pdf", new FileContent(new byte[]{1, 2, 3}), new CommandRequest(
            new IdempotencyKey("f-" + field), "hash-" + field, "corr-1"),
        group);
  }

  @Test
  void theFileOfACellIsReferencedAndKeptAfterTheDecision() {
    TaskFile file = await(send.execute(sending("s-doc", Optional.of(GROUP))));

    HumanTask task = await(deciding(rows(
        row("s-role", "PF", "s-doc", file.id()))));

    assertEquals(List.of(row("s-role", "PF", "s-doc",
        file.reference().toValue())), decidedRows(task));
    assertEquals(List.of(file.reference()), DecisionFiles.referenced(task));
    assertEquals(Boolean.TRUE, contents.isKept(file.id()));
  }

  @Test
  void refusesInACellTheFileThatThisTaskDidNotReceive() {
    TaskError error = assertFails(Code.INVALID_INPUT, deciding(rows(
        row("s-role", "PF", "s-doc", "file-of-another-task"))));

    assertEquals(List.of(GROUP + "/1/s-doc"), names(error));
    assertEquals(0, tasks.writes());
  }

  @Test
  void aSubfieldTakesAFileOnlyThroughItsGroup() {
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("s-doc", Optional.empty())));
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("s-doc", Optional.of("g-other"))));
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("s-code", Optional.of(GROUP))));
  }

  private static Map<String, Object> notes(int extra) {
    List<Object> rows = new ArrayList<>();
    for (int at = 0; at < 50; at++) {
      int length = BIGGEST_NOTE + (at == 0 ? extra : 0);
      rows.add(row("s-note", "n".repeat(length)));
    }
    return Map.of(GROUP, rows);
  }

  private void storeTheTaskWithNotes() {
    tasks.put(WORKSPACE, openTask(form(
        group(plain("s-note", "Nota", FieldType.LONG_TEXT)))));
  }

  @Test
  void writesTheLargestGroupOfFiftyRows() {
    storeTheTaskWithNotes();

    HumanTask task = await(deciding(notes(LEFT_OVER)));

    assertEquals(notes(LEFT_OVER).get(GROUP), decidedRows(task));
    assertEquals(1, tasks.writes());
    assertFalse(GroupSize.exceeds(decidedRows(task)));
    assertTrue(GroupSize.exceeds(notes(LEFT_OVER + 1).get(GROUP)));
  }

  @Test
  void refusesAGroupOneByteAboveTheLimitWithoutItsContent() {
    storeTheTaskWithNotes();

    TaskError error = assertFails(Code.INVALID_INPUT,
        deciding(notes(LEFT_OVER + 1)));

    assertEquals("O grupo Sócios tem dados demais.", error.getMessage());
    assertEquals(List.of(GROUP), names(error));
    assertEquals(0, tasks.writes());
  }
}
