package dev.processplatform.board.adapters.out.persistence;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake do núcleo como bean dos testes do Quarkus, no lugar do adaptador; a
 * gravação de verdade é testada no adaptador.
 *
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem construtor sem
 * argumentos e por isso não aceita o proxy de um bean de escopo normal.
 */
@Mock
@Singleton
public class InMemoryCardTypes
    extends
      dev.processplatform.board.core.application.service.InMemoryCardTypes {

  InMemoryCardTypes(InMemoryReceipts receipts) {
    super(receipts);
  }

  /** O tipo do quadro; o de outro quadro não aparece. */
  public CardType get(WorkspaceId workspace, BoardId board, CardTypeId id) {
    CardType type = get(workspace, id);
    return type != null && type.board().equals(board) ? type : null;
  }
}
