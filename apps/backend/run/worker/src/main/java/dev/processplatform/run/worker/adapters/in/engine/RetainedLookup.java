package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion;

/**
 * As esperas que a projeção acabou de gravar, para a atividade procurar a
 * mensagem que chegou antes delas (ADR 0057).
 */
public record RetainedLookup(String workspaceId, String runId,
    String correlationId, List<RetainedWait> waits)
    implements
      CorrelatedInput {

  public RetainedLookup {
    waits = List.copyOf(waits);
  }

  /**
   * Uma espera: a ativação, a mensagem, o que ela exige das chaves de
   * correlação, o prazo que o processo declara para a mensagem, que falta
   * ({@code null}) sem um, e se ela segue esperando depois de receber.
   */
  public record RetainedWait(String activation, String messageName,
      List<RunKeyCriterion> keys,
      @JsonInclude(JsonInclude.Include.NON_NULL) String retention,
      boolean keepsWaiting) {

    public RetainedWait {
      keys = List.copyOf(keys);
    }
  }
}
