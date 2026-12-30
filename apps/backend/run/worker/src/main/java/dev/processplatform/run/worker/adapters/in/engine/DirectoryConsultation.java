package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import org.slf4j.Logger;

import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.workflow.Workflow;

/**
 * A consulta do workflow ao diretório do {@code access}. A recusa esgota as
 * tentativas e a etapa abre sem os candidatos; sem resposta do {@code access},
 * a execução espera por ele, porque a tarefa aberta nessa hora poderia não ter
 * ninguém para responder. A espera deixa uma linha e uma medida no começo e uma
 * linha no fim; no meio, o {@link AccessWaits} repete a linha.
 *
 * <p>
 * WHY: quem repete durante a espera é o motor, com a política da atividade,
 * que não cresce o histórico como um laço de temporizadores cresceria.
 */
final class DirectoryConsultation {

  private static final String ACCESS_WAIT = "access-wait";
  private static final int WAITS_FOR_ACCESS = 1;
  private static final int MAX_ATTEMPTS = 5;

  private final Logger log = Workflow.getLogger(DirectoryConsultation.class);
  private final WorkflowMeasures measures = new WorkflowMeasures();
  private final RunActivities bounded;
  private final RunActivities patient;

  DirectoryConsultation(ActivityOptions base) {
    this.bounded = stub(base,
        RetryOptions.newBuilder(base.getRetryOptions())
            .setMaximumAttempts(MAX_ATTEMPTS)
            .setDoNotRetry(DirectoryFailures.UNAVAILABLE));
    this.patient = stub(base,
        RetryOptions.newBuilder(base.getRetryOptions())
            .setDoNotRetry(DirectoryFailures.ANSWERED));
  }

  /**
   * As respostas do diretório, na ordem das referências; vazia quando as
   * tentativas de uma recusa se esgotaram.
   */
  List<Resolution> resolve(DirectoryLookup lookup) {
    try {
      return bounded.resolveCandidates(lookup).resolutions();
    } catch (ActivityFailure failure) {
      return DirectoryFailures.unavailability(failure)
          .filter(reason -> waitsForAccess())
          .map(reason -> awaited(lookup, reason))
          .orElseGet(() -> givenUp(failure));
    }
  }

  /**
   * WHY: a execução que já abriu a etapa depois dessa falha, num worker
   * anterior, repete o mesmo caminho no replay.
   */
  private static boolean waitsForAccess() {
    return Workflow.getVersion(ACCESS_WAIT, Workflow.DEFAULT_VERSION,
        WAITS_FOR_ACCESS) >= WAITS_FOR_ACCESS;
  }

  private List<Resolution> awaited(DirectoryLookup lookup, String reason) {
    long since = Workflow.currentTimeMillis();
    log.warn("Access unavailable service=run-worker reason={} action=waiting",
        reason);
    measures.accessUnavailable(reason);
    List<Resolution> answers = onceAccessReturns(lookup.whileWaiting());
    log.info("Access answered again service=run-worker waitedMs={}",
        Workflow.currentTimeMillis() - since);
    return answers;
  }

  /**
   * WHY: a recusa que chega durante a espera volta para as tentativas contadas,
   * e a queda no meio delas volta a esperar.
   */
  private List<Resolution> onceAccessReturns(DirectoryLookup lookup) {
    while (true) {
      try {
        return patient.resolveCandidates(lookup).resolutions();
      } catch (ActivityFailure answered) {
        rethrowCancellation(answered);
      }
      try {
        return bounded.resolveCandidates(lookup).resolutions();
      } catch (ActivityFailure failure) {
        if (DirectoryFailures.unavailability(failure).isEmpty()) {
          return givenUp(failure);
        }
      }
    }
  }

  private static List<Resolution> givenUp(ActivityFailure failure) {
    rethrowCancellation(failure);
    return List.of();
  }

  private static void rethrowCancellation(ActivityFailure failure) {
    if (failure.getCause() instanceof CanceledFailure) {
      throw failure;
    }
  }

  private static RunActivities stub(ActivityOptions base,
      RetryOptions.Builder retries) {
    return Workflow.newActivityStub(RunActivities.class,
        ActivityOptions.newBuilder(base).setRetryOptions(retries.build())
            .build());
  }
}
