package dev.playground.run.worker.adapters.in.engine;

import java.util.List;

/**
 * A entrada do workflow interpretador (ADR 0029 e ADR 0040): a execução, a
 * versão do grafo que ela segue, as chaves dos marcos que o vínculo liga a uma
 * coluna e o pedido de início, cujo {@code eventId} é a causa das
 * primeiras mensagens e cuja correlação acompanha todas.
 */
public record RunInput(String workspaceId, String runId, String processId,
    int processVersion, List<String> milestones, String cause,
    String correlationId) {

  public RunInput {
    milestones = List.copyOf(milestones);
  }
}
