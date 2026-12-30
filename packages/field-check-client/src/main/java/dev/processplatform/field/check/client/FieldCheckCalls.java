package dev.processplatform.field.check.client;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.jboss.logging.Logger;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.process.graph.domain.model.PendingQuestion;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

/**
 * Pergunta ao {@code activity-worker} e traduz a resposta. O que não for um
 * veredito nem o limite de conferências vira sem resposta; o limite sai como
 * {@link FieldCheckLimited}.
 *
 * <p>
 * INVARIANT: o log leva os ids, o resultado e a duração, e nunca o valor, a
 * pessoa nem a mensagem da falha.
 *
 * <p>
 * NOTE: as linhas saem no logger de quem chama, e {@code subjectKey} é o nome
 * do id dele nelas, como {@code taskId} ou {@code runId}.
 */
public final class FieldCheckCalls {

  private static final int TOO_MANY_REQUESTS = 429;
  private static final String DECIDING = "deciding";

  private final ActivityWorkerClient worker;
  private final Logger log;
  private final String subjectKey;

  public FieldCheckCalls(ActivityWorkerClient worker, Logger log,
      String subjectKey) {
    this.worker = Objects.requireNonNull(worker, "worker");
    this.log = Objects.requireNonNull(log, "log");
    this.subjectKey = Objects.requireNonNull(subjectKey, "subjectKey");
  }

  /** O workspace, a tarefa ou execução conferida e a pessoa. */
  public record Caller(String workspaceId, String subjectId, String personId) {
  }

  /** O veredito de um valor só, do campo {@code fieldId}. */
  public Uni<FieldVerdict> one(Caller caller, String fieldId,
      PendingQuestion question, String purpose) {
    ActivityWorkerClient.Body body = new ActivityWorkerClient.Body(
        question.check().connectionId(), question.check().path(),
        question.value(), caller.personId(), purpose);
    return Uni.createFrom().deferred(() -> {
      long startedAt = System.nanoTime();
      return worker.check(caller.workspaceId(), body)
          .map(reply -> verdictOf(reply, caller, fieldId))
          .onFailure(FieldCheckCalls::isLimit)
          .transform(failure -> new FieldCheckLimited())
          .onFailure(failure -> !(failure instanceof FieldCheckLimited))
          .recoverWithItem(failure -> failed(caller, fieldId, failure))
          .invoke(verdict -> logged(caller, fieldId, verdict.value(),
              startedAt))
          .onFailure()
          .invoke(failure -> logged(caller, fieldId, "rate_limited",
              startedAt))
          .onCancellation()
          .invoke(() -> logged(caller, fieldId, "timeout", startedAt));
    });
  }

  /**
   * Os vereditos de uma decisão, na ordem das perguntas; {@code cells} é
   * quantos campos e células esperam por eles.
   */
  public Uni<List<FieldVerdict>> batch(Caller caller,
      List<? extends PendingQuestion> questions, int cells) {
    ActivityWorkerClient.BatchBody body = new ActivityWorkerClient.BatchBody(
        caller.personId(), DECIDING,
        questions.stream()
            .map(question -> new ActivityWorkerClient.Item(
                question.check().connectionId(), question.check().path(),
                question.value()))
            .toList());
    int distinct = questions.size();
    return Uni.createFrom().deferred(() -> {
      long startedAt = System.nanoTime();
      return worker.checkBatch(caller.workspaceId(), body)
          .map(reply -> verdictsOf(reply, caller, distinct))
          .onFailure(FieldCheckCalls::isLimit)
          .transform(failure -> new FieldCheckLimited())
          .onFailure(failure -> !(failure instanceof FieldCheckLimited))
          .recoverWithItem(
              failure -> batchFailed(caller, distinct, reasonOf(failure)))
          .invoke(verdicts -> loggedBatch(caller, cells, distinct,
              summaryOf(verdicts), startedAt))
          .onFailure()
          .invoke(failure -> loggedBatch(caller, cells, distinct,
              "rate_limited", startedAt))
          .onCancellation()
          .invoke(() -> loggedBatch(caller, cells, distinct, "timeout",
              startedAt));
    });
  }

  private FieldVerdict verdictOf(ActivityWorkerClient.Reply reply,
      Caller caller, String fieldId) {
    return known(reply.result()).orElseGet(() -> {
      warn(caller, fieldId, "resposta sem veredito conhecido");
      return FieldVerdict.UNAVAILABLE;
    });
  }

  private List<FieldVerdict> verdictsOf(ActivityWorkerClient.BatchReply reply,
      Caller caller, int distinct) {
    if (reply.results() == null || reply.results().size() != distinct) {
      return batchFailed(caller, distinct,
          "resposta sem um veredito por valor");
    }
    return reply.results().stream()
        .map(result -> known(result.result())
            .orElse(FieldVerdict.UNAVAILABLE))
        .toList();
  }

  private static Optional<FieldVerdict> known(String result) {
    return Arrays.stream(FieldVerdict.values())
        .filter(verdict -> verdict.value().equals(result))
        .findFirst();
  }

  private FieldVerdict failed(Caller caller, String fieldId,
      Throwable failure) {
    warn(caller, fieldId, reasonOf(failure));
    return FieldVerdict.UNAVAILABLE;
  }

  private List<FieldVerdict> batchFailed(Caller caller, int distinct,
      String reason) {
    log.warnf("field_check_failed workspaceId=%s %s=%s: %s",
        caller.workspaceId(), subjectKey, caller.subjectId(), reason);
    return Collections.nCopies(distinct, FieldVerdict.UNAVAILABLE);
  }

  private void warn(Caller caller, String fieldId, String reason) {
    log.warnf("field_check_failed workspaceId=%s %s=%s fieldId=%s: %s",
        caller.workspaceId(), subjectKey, caller.subjectId(), fieldId, reason);
  }

  private void logged(Caller caller, String fieldId, String result,
      long startedAt) {
    log.infof("field_check workspaceId=%s %s=%s fieldId=%s result=%s"
        + " durationMs=%d", caller.workspaceId(), subjectKey,
        caller.subjectId(), fieldId, result, millisSince(startedAt));
  }

  private void loggedBatch(Caller caller, int cells, int distinct,
      String result, long startedAt) {
    log.infof("field_check_batch workspaceId=%s %s=%s cells=%d distinct=%d"
        + " result=%s durationMs=%d", caller.workspaceId(), subjectKey,
        caller.subjectId(), cells, distinct, result, millisSince(startedAt));
  }

  private static long millisSince(long startedAt) {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
  }

  private static String summaryOf(List<FieldVerdict> verdicts) {
    return Arrays.stream(FieldVerdict.values())
        .map(verdict -> verdict.value() + ":"
            + Collections.frequency(verdicts, verdict))
        .collect(Collectors.joining(","));
  }

  private static String reasonOf(Throwable failure) {
    return failure instanceof WebApplicationException refused
        ? "status " + refused.getResponse().getStatus()
        : failure.getClass().getSimpleName();
  }

  private static boolean isLimit(Throwable failure) {
    return failure instanceof WebApplicationException refused
        && refused.getResponse().getStatus() == TOO_MANY_REQUESTS;
  }
}
