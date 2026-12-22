package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Incident;
import io.temporal.api.enums.v1.RetryState;
import io.temporal.api.enums.v1.TimeoutType;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.TimeoutFailure;

/**
 * A falha da atividade do worker Go como incidente (ADR 0044): a origem e o
 * motivo de cada tipo de falha.
 */
class ActivityFailuresTest {

  private static ActivityFailure fromTheWorker(Throwable cause) {
    return new ActivityFailure("falhou", 5, 6, "http.request.v1", "1",
        RetryState.RETRY_STATE_MAXIMUM_ATTEMPTS_REACHED, "worker-go", cause);
  }

  private static ApplicationFailure application(String type,
      Object... details) {
    return ApplicationFailure.newNonRetryableFailure("mensagem do Temporal",
        type, details);
  }

  @Test
  void thePermanentAndTheExhaustedTransientFailuresOpenActivityFailed() {
    ActivityFailure failed = fromTheWorker(application(
        ActivityFailures.FAILED,
        new ActivityFailures.Detail("http_client_error", "Respondeu 404.")));
    ActivityFailure transientOne = fromTheWorker(application(
        ActivityFailures.TRANSIENT,
        new ActivityFailures.Detail("no_slot", "Sem vaga na conexão.")));

    assertEquals(Incident.Cause.ACTIVITY_FAILED,
        ActivityFailures.causeOf(failed));
    assertEquals(new Incident.Detail(Optional.of("http_client_error"),
        "Respondeu 404."), ActivityFailures.detailOf(failed));
    assertEquals(Incident.Cause.ACTIVITY_FAILED,
        ActivityFailures.causeOf(transientOne));
    assertEquals(new Incident.Detail(Optional.of("no_slot"),
        "Sem vaga na conexão."), ActivityFailures.detailOf(transientOne));
  }

  @Test
  void theUncertainEffectOpensUncertainEffectWithTheMessageOnly() {
    ActivityFailure uncertain = fromTheWorker(application(
        ActivityFailures.UNCERTAIN,
        new ActivityFailures.Detail(null, "Enviada sem resposta.")));
    ActivityFailure bare = fromTheWorker(
        application(ActivityFailures.UNCERTAIN));

    assertEquals(Incident.Cause.UNCERTAIN_EFFECT,
        ActivityFailures.causeOf(uncertain));
    assertEquals(new Incident.Detail(Optional.empty(),
        "Enviada sem resposta."), ActivityFailures.detailOf(uncertain));
    assertEquals(new Incident.Detail(Optional.empty(),
        "mensagem do Temporal"), ActivityFailures.detailOf(bare));
  }

  @Test
  void theTimeoutAndAnUnknownFailureAreTreatedAsUncertain() {
    ActivityFailure timeout = fromTheWorker(new TimeoutFailure("prazo", null,
        TimeoutType.TIMEOUT_TYPE_START_TO_CLOSE));
    ActivityFailure panic = fromTheWorker(application("PanicError"));

    assertEquals(Incident.Cause.UNCERTAIN_EFFECT,
        ActivityFailures.causeOf(timeout));
    assertEquals(new Incident.Detail(Optional.of(ActivityFailures.TIMEOUT),
        ActivityFailures.TIMEOUT_MESSAGE), ActivityFailures.detailOf(timeout));
    assertEquals(Incident.Cause.UNCERTAIN_EFFECT,
        ActivityFailures.causeOf(panic));
    assertEquals(new Incident.Detail(Optional.of(ActivityFailures.INTERNAL),
        ActivityFailures.INTERNAL_MESSAGE), ActivityFailures.detailOf(panic));
  }

  @Test
  void theRefusalsBeforeLeavingTheWorkflowCarryTheirOwnCodes() {
    assertEquals(Optional.of(ActivityFailures.UNKNOWN_ACTIVITY),
        ActivityFailures.unknownActivity().code());
    assertEquals(
        new Incident.Detail(Optional.of(ActivityFailures.INVALID_INPUT),
            "A entrada da atividade não pôde ser calculada: path: x; body: y"),
        ActivityFailures.invalidInput(List.of("path: x", "body: y")));
    assertEquals(Optional.of(ActivityFailures.INVALID_OUTPUT),
        ActivityFailures.invalidOutput("Campo obrigatório.").code());
  }
}
