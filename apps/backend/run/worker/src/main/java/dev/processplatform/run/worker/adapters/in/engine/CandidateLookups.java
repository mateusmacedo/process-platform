package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import dev.processplatform.run.worker.adapters.out.rest.AccessApi;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions;
import io.temporal.failure.ApplicationFailure;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Pergunta ao {@code access} quem são os candidatos de uma etapa e anota, para o
 * alerta, a execução que ficou à espera da resposta.
 */
@ApplicationScoped
class CandidateLookups {

  // WHY: cabe nos 30 s da atividade, com folga para o Temporal registrar o
  // desfecho.
  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(25);

  private final AccessApi access;
  private final AccessWaits waits;

  CandidateLookups(AccessApi access, AccessWaits waits) {
    this.access = access;
    this.waits = waits;
  }

  DirectoryResolutions resolve(DirectoryLookup lookup) {
    try {
      DirectoryResolutions answer = access
          .resolve(lookup.workspaceId(),
              new DirectoryReferences(lookup.references()),
              lookup.correlationId())
          .await().atMost(CALL_TIMEOUT);
      waits.answered(lookup.runId());
      return answer;
    } catch (RuntimeException failure) {
      ApplicationFailure classified = DirectoryFailures.of(failure);
      noteWait(lookup, classified);
      throw classified;
    }
  }

  // WHY: só a execução que o workflow decidiu esperar entra na conta; a de
  // histórico antigo tenta uma vez, desiste e abre a etapa.
  private void noteWait(DirectoryLookup lookup, ApplicationFailure failure) {
    if (DirectoryFailures.ANSWERED.equals(failure.getType())) {
      waits.answered(lookup.runId());
    } else if (lookup.waiting()) {
      waits.unanswered(lookup.runId(), failure.getOriginalMessage());
    }
  }
}
