package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A ocorrência que espera uma vaga na coluna do vínculo por evento, na ordem
 * da chegada. Ela ainda não tem cartão nem execução: guarda o pedido inteiro,
 * a causa, a correlação e a cadeia da mensagem que a trouxe, para o cartão
 * nascer como nasceria na chegada.
 */
public record OccurrenceWait(EventStartRequest request, ColumnId column,
    Instant since, Causation cause, ChainLink chain) {

  public OccurrenceWait {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(since, "since");
    Objects.requireNonNull(cause, "cause");
    Objects.requireNonNull(chain, "chain");
  }
}
