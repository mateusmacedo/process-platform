package dev.playground.run.worker.adapters.in.engine;

import java.util.List;

/**
 * A entrada do workflow interpretador (ADR 0029 e ADR 0040): a execução, a
 * versão do grafo que ela segue, as chaves dos marcos que o vínculo liga a uma
 * coluna, o pedido de início, cujo {@code eventId} é a causa das
 * primeiras mensagens e cuja correlação acompanha todas, e o responsável do
 * cartão no pedido.
 *
 * <p>
 * NOTE: {@code cardAssignee} é o id interno da pessoa, e falta
 * ({@code null}) no cartão sem responsável e no histórico de um workflow
 * anterior a ele. {@code depth} é quantas execuções mães a execução tem (a
 * filha de uma raiz tem 1, ADR 0043), e falta na raiz e no histórico anterior
 * a ele.
 */
public record RunInput(String workspaceId, String runId, String processId,
    int processVersion, List<String> milestones, String cause,
    String correlationId, String cardAssignee, Integer depth) {

  public RunInput {
    milestones = List.copyOf(milestones);
  }

  /** Quantas execuções mães a execução tem; a raiz não tem nenhuma. */
  public int levels() {
    return depth == null ? 0 : depth;
  }
}
