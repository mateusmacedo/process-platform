package dev.processplatform.field.check.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.process.graph.domain.model.PendingQuestion;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class FieldCheckCallsTest {

  private static final String LOGGER = "test.field-checks";
  private static final String SECRET_VALUE = "VALOR-SECRETO";
  private static final String SECRET_PERSON = "PESSOA-SECRETA";
  private static final String SECRET_MESSAGE = "MENSAGEM-SECRETA";

  private static final FieldCheckCalls.Caller CALLER = new FieldCheckCalls.Caller(
      "w-1", "r-9", SECRET_PERSON);

  private record Question(String address, FieldCheck check, String value)
      implements
        PendingQuestion {
  }

  private static final class FakeWorker implements ActivityWorkerClient {

    private final List<Body> bodies = new ArrayList<>();
    private final List<BatchBody> batches = new ArrayList<>();
    private final List<String> workspaces = new ArrayList<>();
    private Supplier<Uni<Reply>> reply = () -> Uni.createFrom()
        .item(new Reply("accepted"));
    private Supplier<Uni<BatchReply>> batchReply = () -> Uni.createFrom()
        .nothing();

    @Override
    public Uni<Reply> check(String workspaceId, Body body) {
      workspaces.add(workspaceId);
      bodies.add(body);
      return reply.get();
    }

    @Override
    public Uni<BatchReply> checkBatch(String workspaceId, BatchBody body) {
      workspaces.add(workspaceId);
      batches.add(body);
      return batchReply.get();
    }
  }

  private static final class Lines extends ExtHandler {

    private final List<String> messages = new CopyOnWriteArrayList<>();

    @Override
    protected void doPublish(ExtLogRecord line) {
      messages.add(line.getFormattedMessage());
    }

    String text() {
      return String.join("\n", messages);
    }
  }

  private final FakeWorker worker = new FakeWorker();
  private final Lines lines = new Lines();
  private final org.jboss.logmanager.Logger handled = org.jboss.logmanager.Logger
      .getLogger(LOGGER);
  private final FieldCheckCalls calls = new FieldCheckCalls(worker,
      org.jboss.logging.Logger.getLogger(LOGGER), "runId");

  @BeforeEach
  void capture() {
    handled.setLevel(org.jboss.logmanager.Level.INFO);
    handled.addHandler(lines);
  }

  @AfterEach
  void release() {
    handled.removeHandler(lines);
  }

  private static Question question(String address, String value) {
    return new Question(address,
        new FieldCheck("c-1", "/v1/{valor}", "recusado", FieldCheck.ALLOW),
        value);
  }

  private static List<Question> twoQuestions() {
    return List.of(question("f-a", SECRET_VALUE), question("f-b", "22"));
  }

  private FieldVerdict one() {
    return calls
        .one(CALLER, "f-cnpj", question("f-cnpj", SECRET_VALUE), "typing")
        .await().atMost(Duration.ofSeconds(5));
  }

  private List<FieldVerdict> batch() {
    return calls.batch(CALLER, twoQuestions(), 3).await()
        .atMost(Duration.ofSeconds(5));
  }

  private void answers(String result) {
    worker.reply = () -> Uni.createFrom()
        .item(new ActivityWorkerClient.Reply(result));
  }

  private void fails(Throwable failure) {
    worker.reply = () -> Uni.createFrom().failure(failure);
    worker.batchReply = () -> Uni.createFrom().failure(failure);
  }

  private void answersTheBatch(String... results) {
    List<ActivityWorkerClient.Reply> replies = new ArrayList<>();
    for (String result : results) {
      replies.add(new ActivityWorkerClient.Reply(result));
    }
    worker.batchReply = () -> Uni.createFrom()
        .item(new ActivityWorkerClient.BatchReply(replies));
  }

  private void assertNothingSensitiveIsLogged() {
    assertFalse(lines.text().contains(SECRET_VALUE), lines.text());
    assertFalse(lines.text().contains(SECRET_PERSON), lines.text());
    assertFalse(lines.text().contains(SECRET_MESSAGE), lines.text());
  }

  @Test
  void sendsOneValueWithTheConnectionThePathThePersonAndThePurpose() {
    answers("refused");

    assertEquals(FieldVerdict.REFUSED, one());
    assertEquals(List.of("w-1"), worker.workspaces);
    assertEquals(List.of(new ActivityWorkerClient.Body("c-1", "/v1/{valor}",
        SECRET_VALUE, SECRET_PERSON, "typing")), worker.bodies);
    assertTrue(lines.text().contains(
        "field_check workspaceId=w-1 runId=r-9 fieldId=f-cnpj result=refused"
            + " durationMs="),
        lines.text());
    assertNothingSensitiveIsLogged();
  }

  @Test
  void treatsAnAnswerWithoutAKnownVerdictAsUnavailable() {
    answers("maybe");

    assertEquals(FieldVerdict.UNAVAILABLE, one());
    assertTrue(lines.text().contains(
        "field_check_failed workspaceId=w-1 runId=r-9 fieldId=f-cnpj: resposta"
            + " sem veredito conhecido"),
        lines.text());
  }

  @Test
  void treatsARefusalOfTheWorkerAsUnavailableAndLogsOnlyTheStatus() {
    fails(new WebApplicationException(SECRET_MESSAGE, 500));

    assertEquals(FieldVerdict.UNAVAILABLE, one());
    assertTrue(lines.text().contains("fieldId=f-cnpj: status 500"),
        lines.text());
    assertTrue(lines.text().contains("result=unavailable"), lines.text());
    assertNothingSensitiveIsLogged();
  }

  @Test
  void treatsAnyOtherFailureAsUnavailableAndLogsOnlyItsKind() {
    fails(new IllegalStateException(SECRET_MESSAGE));

    assertEquals(FieldVerdict.UNAVAILABLE, one());
    assertTrue(lines.text().contains("fieldId=f-cnpj: IllegalStateException"),
        lines.text());
    assertNothingSensitiveIsLogged();
  }

  @Test
  void raisesTheLimitOfASingleValueAndLogsIt() {
    fails(new WebApplicationException(429));

    FieldCheckLimited limited = assertThrows(FieldCheckLimited.class,
        this::one);

    assertEquals(
        "Muitas conferências em pouco tempo. Tente de novo em um minuto.",
        limited.getMessage());
    assertTrue(lines.text().contains("result=rate_limited"), lines.text());
    assertFalse(lines.text().contains("field_check_failed"), lines.text());
  }

  @Test
  void logsTheSingleCheckThatIsGivenUp() {
    worker.reply = () -> Uni.createFrom().nothing();
    List<FieldVerdict> verdicts = new ArrayList<>();

    calls.one(CALLER, "f-cnpj", question("f-cnpj", "11"), "typing")
        .subscribe().with(verdicts::add).cancel();

    assertTrue(verdicts.isEmpty());
    assertTrue(lines.text().contains("fieldId=f-cnpj result=timeout"),
        lines.text());
  }

  @Test
  void asksNothingBeforeSomeoneSubscribes() {
    calls.one(CALLER, "f-cnpj", question("f-cnpj", "11"), "typing");
    calls.batch(CALLER, twoQuestions(), 2);

    assertTrue(worker.bodies.isEmpty());
    assertTrue(worker.batches.isEmpty());
  }

  @Test
  void sendsTheBatchInOrderAsADecisionAndCountsTheCells() {
    answersTheBatch("accepted", "refused");

    assertEquals(List.of(FieldVerdict.ACCEPTED, FieldVerdict.REFUSED), batch());
    assertEquals(List.of(new ActivityWorkerClient.BatchBody(SECRET_PERSON,
        "deciding",
        List.of(
            new ActivityWorkerClient.Item("c-1", "/v1/{valor}", SECRET_VALUE),
            new ActivityWorkerClient.Item("c-1", "/v1/{valor}", "22")))),
        worker.batches);
    assertTrue(lines.text().contains(
        "field_check_batch workspaceId=w-1 runId=r-9 cells=3 distinct=2"
            + " result=accepted:1,refused:1,unavailable:0 durationMs="),
        lines.text());
    assertNothingSensitiveIsLogged();
  }

  @Test
  void treatsAnUnknownItemOfTheBatchAsUnavailable() {
    answersTheBatch("accepted", "maybe");

    assertEquals(List.of(FieldVerdict.ACCEPTED, FieldVerdict.UNAVAILABLE),
        batch());
  }

  @Test
  void treatsABatchWithoutOneVerdictPerValueAsUnanswered() {
    answersTheBatch("accepted");

    assertEquals(
        List.of(FieldVerdict.UNAVAILABLE, FieldVerdict.UNAVAILABLE), batch());
    assertTrue(lines.text().contains(
        "field_check_failed workspaceId=w-1 runId=r-9: resposta sem um"
            + " veredito por valor"),
        lines.text());
  }

  @Test
  void treatsABatchWithoutResultsAsUnanswered() {
    worker.batchReply = () -> Uni.createFrom()
        .item(new ActivityWorkerClient.BatchReply(null));

    assertEquals(
        List.of(FieldVerdict.UNAVAILABLE, FieldVerdict.UNAVAILABLE), batch());
  }

  @Test
  void treatsAFailedBatchAsUnansweredAndLogsOnlyTheStatus() {
    fails(new WebApplicationException(SECRET_MESSAGE, 503));

    assertEquals(
        List.of(FieldVerdict.UNAVAILABLE, FieldVerdict.UNAVAILABLE), batch());
    assertTrue(lines.text().contains(
        "field_check_failed workspaceId=w-1 runId=r-9: status 503"),
        lines.text());
    assertTrue(lines.text().contains("unavailable:2"), lines.text());
    assertNothingSensitiveIsLogged();
  }

  @Test
  void raisesTheLimitOfABatchAndLogsIt() {
    fails(new WebApplicationException(429));

    assertThrows(FieldCheckLimited.class, this::batch);
    assertTrue(lines.text().contains("distinct=2 result=rate_limited"),
        lines.text());
    assertFalse(lines.text().contains("field_check_failed"), lines.text());
  }

  @Test
  void logsTheBatchThatIsGivenUp() {
    List<List<FieldVerdict>> verdicts = new ArrayList<>();

    calls.batch(CALLER, twoQuestions(), 3).subscribe().with(verdicts::add)
        .cancel();

    assertTrue(verdicts.isEmpty());
    assertTrue(lines.text().contains("cells=3 distinct=2 result=timeout"),
        lines.text());
  }
}
