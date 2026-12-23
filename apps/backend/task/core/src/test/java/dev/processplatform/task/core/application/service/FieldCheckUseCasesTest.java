package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.port.out.FieldChecker.Purpose;
import io.smallrye.mutiny.Uni;

class FieldCheckUseCasesTest {

  private static final String REFUSED_CNPJ = "CNPJ não encontrado";
  private static final String REFUSED_CODE = "Código inexistente";

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final FakeFieldChecker checker = new FakeFieldChecker();
  private final FieldChecks checks = new FieldChecks(checker,
      Duration.ofMillis(200));
  private final DecideTask decide = new DecideTask(grants, people, tasks,
      new DecisionFiles(new FakeTaskFiles(), new FakeTaskFileContents()),
      CLOCK, EXPRESSIONS,
      checks);
  private final CheckTaskField typing = new CheckTaskField(grants, people,
      tasks, CLOCK, checks);

  @BeforeEach
  void storeTheTaskAndAllowTheDecision() {
    tasks.put(WORKSPACE, openTask(form()));
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
  }

  private static TaskForm form() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(
            checked("f-cnpj", "CNPJ", REFUSED_CNPJ, FieldCheck.ALLOW, null),
            checked("f-code", "Código", REFUSED_CODE, FieldCheck.BLOCK, null),
            checked("f-extra", "Extra", "Extra recusado", FieldCheck.ALLOW,
                "formulario.cnpj == \"mostra\""),
            new FormField("f-plain", "Livre", FieldType.TEXT, false,
                List.of())),
        Map.of());
  }

  private static FormField checked(String id, String label, String refusal,
      String whenUnavailable, String visibleWhen) {
    return new FormField(id, label, FieldType.TEXT, false, List.of(),
        Optional.empty(), Optional.of(id.substring(2)),
        Optional.ofNullable(visibleWhen), List.of(), Optional.empty(),
        Optional.of(new FieldCheck("c-1", "/v1/{valor}", refusal,
            whenUnavailable)));
  }

  private static DecideTask.Command command(Map<String, Object> values) {
    TaskDecision decision = complete(values);
    return new DecideTask.Command(new TaskTarget(WORKSPACE, TASK), decision,
        new CommandRequest(new IdempotencyKey("k-1"), "hash-1", "corr-1"));
  }

  private static Map<String, Object> filled() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("f-cnpj", "11");
    values.put("f-code", "22");
    values.put("f-plain", "livre");
    return values;
  }

  private Uni<HumanTask> decideFilled() {
    return decide.execute(command(filled()));
  }

  private CheckTaskField.Verdict typed(String fieldId, String value) {
    return await(typing.execute(new CheckTaskField.Command(
        new TaskTarget(WORKSPACE, TASK), fieldId, value)));
  }

  private List<String> askedFields() {
    return checker.requests().stream().map(request -> request.field().fieldId())
        .toList();
  }

  @Test
  void checksOnlyTheFilledVisibleCheckedFieldsAndDecides() {
    HumanTask task = await(decideFilled());

    assertEquals(TaskState.DECIDED, task.state());
    assertEquals(List.of("f-cnpj", "f-code"), askedFields());
    assertEquals(Purpose.DECIDING, checker.requests().get(0).purpose());
    assertEquals(List.of(), task.decided().orElseThrow().uncheckedFields());
  }

  @Test
  void refusesEveryRefusedFieldInTheFormOrderWithoutSaving() {
    checker.answer("f-code", FieldVerdict.REFUSED).answer("f-cnpj",
        FieldVerdict.REFUSED);

    TaskError error = assertFails(TaskError.Code.FIELD_CHECK_REFUSED,
        decideFilled());

    assertEquals(REFUSED_CNPJ, error.getMessage());
    assertEquals(
        List.of(new TaskError.Field("f-cnpj", REFUSED_CNPJ),
            new TaskError.Field("f-code", REFUSED_CODE)),
        error.fields());
    assertEquals(0, tasks.writes());
  }

  @Test
  void passesAnAllowFieldWithoutAnswerAndMarksIt() {
    checker.answer("f-cnpj", FieldVerdict.UNAVAILABLE);

    HumanTask task = await(decideFilled());

    assertEquals(List.of("f-cnpj"),
        task.decided().orElseThrow().uncheckedFields());
    TaskDecided fact = (TaskDecided) tasks.facts().get(0);
    assertEquals(List.of("f-cnpj"), fact.uncheckedFields());
  }

  @Test
  void stopsAtABlockingFieldWithoutAnswer() {
    checker.answer("f-code", FieldVerdict.UNAVAILABLE);

    TaskError error = assertFails(TaskError.Code.FIELD_CHECK_UNAVAILABLE,
        decideFilled());

    assertEquals("f-code", error.fields().get(0).name());
    assertEquals(0, tasks.writes());
  }

  @Test
  void treatsTheApiSlowerThanTheDeadlineAsWithoutAnswer() {
    checker.stall("f-cnpj");

    HumanTask task = await(decideFilled());

    assertEquals(List.of("f-cnpj"),
        task.decided().orElseThrow().uncheckedFields());
  }

  @Test
  void neverTurnsTheLimitIntoWithoutAnswer() {
    checker.fail("f-cnpj", TaskError.tooManyChecks("limite"));

    assertFails(TaskError.Code.TOO_MANY_CHECKS, decideFilled());

    assertEquals(0, tasks.writes());
  }

  @Test
  void doesNotAskAgainWhenTheSaveIsRetried() {
    HumanTask stored = tasks.get(WORKSPACE, TASK);
    tasks.interfere(() -> tasks.put(WORKSPACE, nextRevision(stored)));

    await(decideFilled());

    assertEquals(List.of("f-cnpj", "f-code"), askedFields());
  }

  @Test
  void skipsTheHiddenAndTheEmptyFields() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("f-cnpj", "  ");
    values.put("f-extra", "escondido");
    values.put("f-code", null);

    await(decide.execute(command(values)));

    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void refusesAValueThatIsTooLongOrNotText() {
    assertFails(TaskError.Code.INVALID_INPUT,
        decide.execute(command(Map.of("f-cnpj", "9".repeat(201)))));
    assertFails(TaskError.Code.INVALID_INPUT,
        decide.execute(command(Map.of("f-cnpj", 5))));

    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void answersTheTypedValueWithTheDesignedMessageOnlyWhenRefused() {
    checker.answer("f-cnpj", FieldVerdict.REFUSED);

    CheckTaskField.Verdict refused = typed("f-cnpj", "11");
    CheckTaskField.Verdict accepted = typed("f-code", "22");

    assertEquals(Optional.of(REFUSED_CNPJ), refused.message());
    assertEquals(FieldVerdict.ACCEPTED, accepted.result());
    assertEquals(Optional.empty(), accepted.message());
    assertEquals(Purpose.TYPING, checker.requests().get(0).purpose());
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesTheTypedValueOfAFieldWithoutCheck() {
    for (String[] asked : new String[][]{{"f-plain", "a"}, {"f-none", "a"},
        {"f-cnpj", " "}, {"f-cnpj", "9".repeat(201)}}) {
      assertFails(TaskError.Code.INVALID_INPUT, typing.execute(
          new CheckTaskField.Command(new TaskTarget(WORKSPACE, TASK), asked[0],
              asked[1])));
    }
    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void refusesWhoCannotCompleteTasks() {
    grants.allow(WORKSPACE, TaskPermission.READ);

    assertFails(TaskError.Code.FORBIDDEN, typing.execute(
        new CheckTaskField.Command(new TaskTarget(WORKSPACE, TASK), "f-cnpj",
            "11")));
  }

  @Test
  void doesNotCheckTheTypedValueOfAPausedOrClosedTask() {
    HumanTask open = tasks.get(WORKSPACE, TASK);
    CheckTaskField.Command command = new CheckTaskField.Command(
        new TaskTarget(WORKSPACE, TASK), "f-cnpj", "11");

    tasks.put(WORKSPACE, open.block(4, bySystem("evt-paused")).state());
    assertFails(TaskError.Code.RUN_PAUSED, typing.execute(command));

    tasks.put(WORKSPACE, open.close(bySystem("evt-closed")).state());
    assertFails(TaskError.Code.TASK_CLOSED, typing.execute(command));
    assertTrue(checker.requests().isEmpty());
  }
}
