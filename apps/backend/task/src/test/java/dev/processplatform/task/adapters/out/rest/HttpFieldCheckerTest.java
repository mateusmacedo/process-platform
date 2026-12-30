package dev.processplatform.task.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.processplatform.field.check.client.ActivityWorkerClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.PendingCheck;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class HttpFieldCheckerTest {

  private static final FieldChecker.Request REQUEST = new FieldChecker.Request(
      new WorkspaceId("w-1"), new TaskId("r-1.token-1"),
      new PendingCheck("f-cnpj", "CNPJ",
          new FieldCheck("c-1", "/v1/{valor}", "não", "allow"), "11"),
      new PersonId("p-ana"), FieldChecker.Purpose.DECIDING);

  private final ActivityWorkerClient worker = mock(ActivityWorkerClient.class);
  private final HttpFieldChecker checker = new HttpFieldChecker(worker);

  private void workerAnswers(Uni<ActivityWorkerClient.Reply> reply) {
    when(worker.check(eq("w-1"), any())).thenReturn(reply);
  }

  private FieldVerdict check() {
    return checker.check(REQUEST).await().atMost(Duration.ofSeconds(5));
  }

  @Test
  void sendsTheConnectionAndNeverTheDestination() {
    when(worker.check("w-1", new ActivityWorkerClient.Body("c-1", "/v1/{valor}",
        "11", "p-ana", "deciding"))).thenReturn(
            Uni.createFrom().item(new ActivityWorkerClient.Reply("refused")));

    assertEquals(FieldVerdict.REFUSED, check());
  }

  @Test
  void treatsAnUnknownAnswerAsWithoutAnswer() {
    workerAnswers(
        Uni.createFrom().item(new ActivityWorkerClient.Reply("maybe")));

    assertEquals(FieldVerdict.UNAVAILABLE, check());
  }

  @Test
  void treatsAFailureAsWithoutAnswer() {
    workerAnswers(Uni.createFrom().failure(new WebApplicationException(500)));
    assertEquals(FieldVerdict.UNAVAILABLE, check());

    workerAnswers(Uni.createFrom().failure(new IllegalStateException("x")));
    assertEquals(FieldVerdict.UNAVAILABLE, check());
  }

  @Test
  void keepsTheLimitAsAnError() {
    workerAnswers(Uni.createFrom().failure(new WebApplicationException(429)));

    TaskError error = assertThrows(TaskError.class, this::check);

    assertEquals(TaskError.Code.TOO_MANY_CHECKS, error.code());
  }

  @Test
  void abandonsTheCallThatIsCancelled() {
    workerAnswers(Uni.createFrom().nothing());

    List<FieldVerdict> verdicts = new ArrayList<>();

    checker.check(REQUEST).subscribe().with(verdicts::add).cancel();

    verify(worker).check(eq("w-1"), any());
    assertTrue(verdicts.isEmpty());
  }

  private static final String MARKER = "MARCADOR-SECRETO";

  private static final FieldChecker.Batch BATCH = new FieldChecker.Batch(
      new WorkspaceId("w-1"), new TaskId("r-1.token-1"),
      List.of(cell("g/1/s1", MARKER), cell("g/2/s1", "22")), 3,
      new PersonId("p-ana"));

  private static PendingCheck cell(String address, String value) {
    return new PendingCheck(address, "CNPJ",
        new FieldCheck("c-1", "/v1/{valor}", "não", "allow"), value, true);
  }

  /** As linhas que o adaptador registra enquanto o teste roda. */
  private static final class Lines extends ExtHandler {

    private final List<String> messages = new CopyOnWriteArrayList<>();

    @Override
    protected void doPublish(ExtLogRecord line) {
      messages.add(line.getFormattedMessage());
    }
  }

  private String loggedWhileChecking(List<FieldVerdict> verdicts) {
    Logger logger = Logger.getLogger(HttpFieldChecker.class.getName());
    Lines lines = new Lines();
    logger.addHandler(lines);
    try {
      verdicts.addAll(checker.checkAll(BATCH).await()
          .atMost(Duration.ofSeconds(5)));
    } finally {
      logger.removeHandler(lines);
    }
    return String.join("\n", lines.messages);
  }

  private void workerAnswersTheBatch(
      Uni<ActivityWorkerClient.BatchReply> reply) {
    when(worker.checkBatch(eq("w-1"), any())).thenReturn(reply);
  }

  private static ActivityWorkerClient.BatchReply replies(String... results) {
    return new ActivityWorkerClient.BatchReply(java.util.Arrays.stream(results)
        .map(ActivityWorkerClient.Reply::new).toList());
  }

  @Test
  void sendsTheBatchInOrderAsADecision() {
    when(worker.checkBatch("w-1", new ActivityWorkerClient.BatchBody("p-ana",
        "deciding", List.of(
            new ActivityWorkerClient.Item("c-1", "/v1/{valor}", MARKER),
            new ActivityWorkerClient.Item("c-1", "/v1/{valor}", "22")))))
        .thenReturn(Uni.createFrom().item(replies("accepted", "refused")));
    List<FieldVerdict> verdicts = new ArrayList<>();

    String logged = loggedWhileChecking(verdicts);

    assertEquals(List.of(FieldVerdict.ACCEPTED, FieldVerdict.REFUSED),
        verdicts);
    assertTrue(logged.contains("field_check_batch workspaceId=w-1"
        + " taskId=r-1.token-1 cells=3 distinct=2 result="), logged);
    assertTrue(logged.contains("accepted:1"), logged);
    assertTrue(logged.contains("refused:1"), logged);
    assertFalse(logged.contains(MARKER), logged);
  }

  @Test
  void aBatchThatFailsOrComesShortIsWithoutAnswerWithoutValuesInTheLog() {
    List<Uni<ActivityWorkerClient.BatchReply>> answers = List.of(
        Uni.createFrom().failure(new WebApplicationException(500)),
        Uni.createFrom().failure(new IllegalStateException(MARKER)),
        Uni.createFrom().item(replies("accepted")));
    for (Uni<ActivityWorkerClient.BatchReply> answer : answers) {
      workerAnswersTheBatch(answer);
      List<FieldVerdict> verdicts = new ArrayList<>();

      String logged = loggedWhileChecking(verdicts);

      assertEquals(List.of(FieldVerdict.UNAVAILABLE, FieldVerdict.UNAVAILABLE),
          verdicts);
      assertTrue(logged.contains("field_check_failed workspaceId=w-1"),
          logged);
      assertFalse(logged.contains(MARKER), logged);
    }
  }

  @Test
  void keepsTheLimitOfTheBatchAsAnError() {
    workerAnswersTheBatch(
        Uni.createFrom().failure(new WebApplicationException(429)));

    TaskError error = assertThrows(TaskError.class,
        () -> loggedWhileChecking(new ArrayList<>()));

    assertEquals(TaskError.Code.TOO_MANY_CHECKS, error.code());
  }
}
