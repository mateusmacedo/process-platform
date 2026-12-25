package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

/**
 * O que a atividade grava na projeção da execução, numa só transação com as
 * mensagens que os efeitos geram (ADR 0040): os efeitos de um trecho de passo,
 * com o {@code eventId} da mensagem que levou a execução até ele como causa, e
 * o estado de cada etapa depois do passo.
 *
 * <p>
 * NOTE: {@code steps} falta ({@code null}) na projeção pedida por um workflow
 * anterior ao estado das etapas, e então a execução guarda o que já tinha.
 */
public record Projection(String workspaceId, String runId,
    List<EffectView> effects, String cause, String correlationId,
    StepStatesView steps)
    implements
      CorrelatedInput {

  public Projection {
    effects = List.copyOf(effects);
  }
}
