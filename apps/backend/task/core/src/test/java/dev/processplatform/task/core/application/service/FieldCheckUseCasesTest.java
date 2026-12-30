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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.port.out.FieldCheckReceipts;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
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
  private final InMemoryFieldCheckReceipts receipts = new InMemoryFieldCheckReceipts(
      CLOCK);
  private final CheckTaskField typing = new CheckTaskField(grants, people,
      tasks, CLOCK, checks, receipts);
  private final AtomicInteger replays = new AtomicInteger();
  private final AtomicInteger asked = new AtomicInteger();
  private final List<Throwable> unkept = new ArrayList<>();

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
        new TaskTarget(WORKSPACE, TASK), fieldId, value),
        key(UUID.randomUUID().toString(), "hash")));
  }

  private CheckTaskField.Key key(String key, String requestHash) {
    return new CheckTaskField.Key(
        new dev.processplatform.idempotency.IdempotencyKey(key), requestHash,
        replays::incrementAndGet, unkept::add);
  }

  private static CheckTaskField.Command typedCnpj(String value) {
    return new CheckTaskField.Command(new TaskTarget(WORKSPACE, TASK),
        "f-cnpj", value);
  }

  private Uni<CheckTaskField.Verdict> keyed(String key, String requestHash) {
    return typing.execute(typedCnpj("11"), key(key, requestHash));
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
    for (String[] input : new String[][]{{"f-plain", "a"}, {"f-none", "a"},
        {"f-cnpj", " "}, {"f-cnpj", "9".repeat(201)}}) {
      assertFails(TaskError.Code.INVALID_INPUT, typing.execute(
          new CheckTaskField.Command(new TaskTarget(WORKSPACE, TASK), input[0],
              input[1]),
          key("k-invalid-" + input[0] + input[1].length(), "hash")));
    }
    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void refusesWhoCannotCompleteTasks() {
    grants.allow(WORKSPACE, TaskPermission.READ);

    assertFails(TaskError.Code.FORBIDDEN, keyed("k-1", "hash"));
  }

  @Test
  void doesNotCheckTheTypedValueOfAPausedOrClosedTask() {
    HumanTask open = tasks.get(WORKSPACE, TASK);
    CheckTaskField.Command command = new CheckTaskField.Command(
        new TaskTarget(WORKSPACE, TASK), "f-cnpj", "11");

    tasks.put(WORKSPACE, open.block(4, bySystem("evt-paused")).state());
    assertFails(TaskError.Code.RUN_PAUSED,
        typing.execute(command, key("k-paused", "hash")));

    tasks.put(WORKSPACE, open.close(bySystem("evt-closed")).state());
    assertFails(TaskError.Code.TASK_CLOSED,
        typing.execute(command, key("k-closed", "hash")));
    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void answersTheFirstVerdictToARepetitionWithoutAskingAgain() {
    checker.answer("f-cnpj", FieldVerdict.REFUSED);
    CheckTaskField.Verdict first = await(keyed("k-1", "hash"));
    checker.answer("f-cnpj", FieldVerdict.ACCEPTED);

    CheckTaskField.Verdict again = await(keyed("k-1", "hash"));

    assertEquals(first, again);
    assertEquals(1, checker.requests().size());
    assertEquals(1, replays.get());
  }

  @Test
  void refusesTheSameKeyForAnotherRequestWithoutAsking() {
    await(keyed("k-1", "hash"));

    assertFails(TaskError.Code.IDEMPOTENCY_KEY_REUSED, keyed("k-1", "other"));

    assertEquals(1, checker.requests().size());
    assertEquals(0, replays.get());
  }

  @Test
  void asksOnceWhenTwoRequestsWithTheSameKeyArriveTogether() {
    CompletableFuture<FieldVerdict> answer = new CompletableFuture<>();
    FieldChecker held = request -> {
      asked.incrementAndGet();
      return Uni.createFrom().completionStage(answer);
    };
    CheckTaskField slow = new CheckTaskField(grants, people, tasks, CLOCK,
        new FieldChecks(held, Duration.ofSeconds(30)), receipts);
    CompletableFuture<CheckTaskField.Verdict> first = slow
        .execute(typedCnpj("11"), key("k-1", "hash"))
        .subscribeAsCompletionStage();

    assertFails(TaskError.Code.CONFLICT,
        slow.execute(typedCnpj("11"), key("k-1", "hash")));
    answer.complete(FieldVerdict.ACCEPTED);

    assertEquals(FieldVerdict.ACCEPTED, first.join().result());
    assertEquals(1, asked.get());
    assertEquals(0, replays.get());
  }

  @Test
  void asksAgainAfterACheckWithoutAnswer() {
    checker.answer("f-cnpj", FieldVerdict.UNAVAILABLE);
    await(keyed("k-1", "hash"));
    checker.answer("f-cnpj", FieldVerdict.ACCEPTED);

    CheckTaskField.Verdict again = await(keyed("k-1", "hash"));

    assertEquals(FieldVerdict.ACCEPTED, again.result());
    assertEquals(2, checker.requests().size());
    assertEquals(0, replays.get());
  }

  @Test
  void asksAgainAfterTheLimitWasReached() {
    checker.fail("f-cnpj", TaskError.tooManyChecks("limite"));
    assertFails(TaskError.Code.TOO_MANY_CHECKS, keyed("k-1", "hash"));
    checker.answer("f-cnpj", FieldVerdict.ACCEPTED);

    CheckTaskField.Verdict again = await(keyed("k-1", "hash"));

    assertEquals(FieldVerdict.ACCEPTED, again.result());
    assertEquals(2, checker.requests().size());
  }

  @Test
  void asksAgainAfterTheCallFailed() {
    checker.fail("f-cnpj", new IllegalStateException("boom"));
    var broken = keyed("k-1", "hash");
    assertThrows(IllegalStateException.class, () -> await(broken));
    checker.answer("f-cnpj", FieldVerdict.ACCEPTED);

    CheckTaskField.Verdict again = await(keyed("k-1", "hash"));

    assertEquals(FieldVerdict.ACCEPTED, again.result());
    assertEquals(2, checker.requests().size());
  }

  @Test
  void asksAgainAfterTheReservationOfAnUnfinishedCheckExpires() {
    CheckTaskField.Key unfinished = key("k-1", "hash");
    ReceiptScope scope = scopeOfSignedInPerson("k-1");
    await(receipts.reserve(scope, unfinished.requestHash(), CLOCK.instant()
        .minus(FieldCheckReceipts.RESERVATION_LIFETIME)));

    CheckTaskField.Verdict verdict = await(typing.execute(typedCnpj("11"),
        unfinished));

    assertEquals(FieldVerdict.ACCEPTED, verdict.result());
    assertEquals(1, checker.requests().size());
  }

  @Test
  void refusesWhoReadNoReceiptButLostTheReservation() {
    InMemoryFieldCheckReceipts reservedAfterTheRead = new InMemoryFieldCheckReceipts(
        CLOCK) {
      private boolean read;

      @Override
      public Uni<Receipt> find(ReceiptScope scope) {
        if (read) {
          return super.find(scope);
        }
        read = true;
        return super.find(scope)
            .call(() -> reserve(scope, "hash", CLOCK.instant()));
      }
    };
    CheckTaskField late = new CheckTaskField(grants, people, tasks, CLOCK,
        checks, reservedAfterTheRead);

    assertFails(TaskError.Code.CONFLICT,
        late.execute(typedCnpj("11"), key("k-1", "hash")));

    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void refusesWhileTheReservationOfAnUnfinishedCheckIsAlive() {
    await(receipts.reserve(scopeOfSignedInPerson("k-1"), "hash",
        CLOCK.instant()));

    assertFails(TaskError.Code.CONFLICT, keyed("k-1", "hash"));

    assertTrue(checker.requests().isEmpty());
  }

  @Test
  void answersTheRepetitionEvenAfterTheTaskClosed() {
    CheckTaskField.Verdict first = await(keyed("k-1", "hash"));
    tasks.put(WORKSPACE,
        tasks.get(WORKSPACE, TASK).close(bySystem("evt-closed")).state());

    CheckTaskField.Verdict again = await(keyed("k-1", "hash"));

    assertEquals(first, again);
    assertEquals(1, replays.get());
  }

  @Test
  void asksForThePermissionBeforeAnsweringARepetition() {
    await(keyed("k-1", "hash"));
    grants.allow(WORKSPACE, TaskPermission.READ);

    assertFails(TaskError.Code.FORBIDDEN, keyed("k-1", "hash"));

    assertEquals(0, replays.get());
  }

  @Test
  void answersTheVerdictWhenItCannotBeKept() {
    IllegalStateException failure = new IllegalStateException("put");
    receipts.failWrites(failure);

    CheckTaskField.Verdict verdict = await(keyed("k-1", "hash"));

    assertEquals(FieldVerdict.ACCEPTED, verdict.result());
    assertEquals(List.of(failure), unkept);
  }

  @Test
  void answersUnavailableWhenTheReservationCannotBeReleased() {
    checker.answer("f-cnpj", FieldVerdict.UNAVAILABLE);
    IllegalStateException failure = new IllegalStateException("delete");
    receipts.failWrites(failure);

    CheckTaskField.Verdict verdict = await(keyed("k-1", "hash"));

    assertEquals(FieldVerdict.UNAVAILABLE, verdict.result());
    assertEquals(List.of(failure), unkept);
  }

  @Test
  void keepsTheFailureOfTheCallWhenTheReleaseAlsoFails() {
    checker.fail("f-cnpj", TaskError.tooManyChecks("limite"));
    receipts.failWrites(new IllegalStateException("delete"));

    assertFails(TaskError.Code.TOO_MANY_CHECKS, keyed("k-1", "hash"));

    assertEquals(1, unkept.size());
  }

  @Test
  void asksAgainWhenAnotherPersonSendsTheSameKey() {
    await(keyed("k-1", "hash"));
    grants.actAs(new PersonId("p-bia"));

    await(keyed("k-1", "hash"));

    assertEquals(2, checker.requests().size());
    assertEquals(0, replays.get());
  }

  private ReceiptScope scopeOfSignedInPerson(String key) {
    String person = await(grants.in(WORKSPACE)).person().value();
    return new ReceiptScope(WORKSPACE.value() + "/" + person,
        new dev.processplatform.idempotency.IdempotencyKey(key));
  }
}
