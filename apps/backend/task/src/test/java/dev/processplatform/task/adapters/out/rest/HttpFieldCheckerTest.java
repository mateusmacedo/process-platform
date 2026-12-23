package dev.processplatform.task.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.FieldVerdict;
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
}
