package dev.processplatform.task.adapters.out.rest;

import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Confere o valor pelo {@code activity-worker}. O que não for um veredito nem o
 * limite de conferências vira sem resposta.
 *
 * <p>
 * INVARIANT: o log leva o workspace, a tarefa, o campo, o resultado e a
 * duração, e nunca o valor nem a mensagem da falha.
 */
@ApplicationScoped
public class HttpFieldChecker implements FieldChecker {

  private static final Logger LOG = Logger.getLogger(HttpFieldChecker.class);
  private static final int TOO_MANY_REQUESTS = 429;
  private static final String LIMITED = "Muitas conferências em pouco tempo."
      + " Tente de novo em um minuto.";

  private final ActivityWorkerClient worker;

  HttpFieldChecker(@RestClient ActivityWorkerClient worker) {
    this.worker = worker;
  }

  @Override
  public Uni<FieldVerdict> check(Request request) {
    ActivityWorkerClient.Body body = new ActivityWorkerClient.Body(
        request.field().check().connectionId(), request.field().check().path(),
        request.field().value(), request.person().value(),
        request.purpose().value());
    return Uni.createFrom().deferred(() -> {
      long startedAt = System.nanoTime();
      return worker.check(request.workspace().value(), body)
          .map(reply -> verdictOf(reply, request))
          .onFailure(HttpFieldChecker::isLimit)
          .transform(failure -> TaskError.tooManyChecks(LIMITED))
          .onFailure(failure -> !(failure instanceof TaskError))
          .recoverWithItem(failure -> failed(request, failure))
          .invoke(verdict -> logged(request, verdict.value(), startedAt))
          .onFailure()
          .invoke(failure -> logged(request, "rate_limited", startedAt))
          .onCancellation()
          .invoke(() -> logged(request, "timeout", startedAt));
    });
  }

  private static boolean isLimit(Throwable failure) {
    return failure instanceof WebApplicationException refused
        && refused.getResponse().getStatus() == TOO_MANY_REQUESTS;
  }

  private static FieldVerdict verdictOf(ActivityWorkerClient.Reply reply,
      Request request) {
    for (FieldVerdict verdict : FieldVerdict.values()) {
      if (verdict.value().equals(reply.result())) {
        return verdict;
      }
    }
    warn(request, "resposta sem veredito conhecido");
    return FieldVerdict.UNAVAILABLE;
  }

  private static FieldVerdict failed(Request request, Throwable failure) {
    String reason = failure instanceof WebApplicationException refused
        ? "status " + refused.getResponse().getStatus()
        : failure.getClass().getSimpleName();
    warn(request, reason);
    return FieldVerdict.UNAVAILABLE;
  }

  private static void warn(Request request, String reason) {
    LOG.warnf("field_check_failed workspaceId=%s taskId=%s fieldId=%s: %s",
        request.workspace().value(), request.task().value(),
        request.field().fieldId(), reason);
  }

  private static void logged(Request request, String result, long startedAt) {
    LOG.infof("field_check workspaceId=%s taskId=%s fieldId=%s result=%s"
        + " durationMs=%d", request.workspace().value(), request.task().value(),
        request.field().fieldId(), result,
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
  }
}
