package dev.processplatform.board.core.domain.port.out;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o histórico do cartão, que a transação de cada comando grava a partir
 * dos fatos de cartão (ADR 0037); esta porta só o lê. {@code list} emite os
 * registros do mais recente ao mais antigo, os do mesmo instante pelo
 * {@code eventId}, do maior ao menor, até {@code limit} por página, com
 * leitura forte; o cursor da página seguinte é {@code null} na última, e um
 * cursor que ela não emitiu é entrada inválida.
 */
public interface CardActivities {

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(CardId card, String cursor, int limit) {

    public Listing {
      Objects.requireNonNull(card, "card");
    }
  }

  record Results(List<CardActivity> entries, String nextCursor) {

    public Results {
      entries = List.copyOf(entries);
    }
  }
}
