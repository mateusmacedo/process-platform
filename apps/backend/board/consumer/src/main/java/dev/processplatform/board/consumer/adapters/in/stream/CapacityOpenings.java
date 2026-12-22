package dev.processplatform.board.consumer.adapters.in.stream;

import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * Os fatos que abrem vaga numa coluna e a admissão que cada um pede (ADR
 * 0042): a coluna de onde o cartão saiu ({@code card.moved.v1}, quando muda
 * de coluna), a do cartão arquivado, inclusive o descendente, a que teve o
 * limite trocado ou retirado (com o quadro no corpo) e a da espera que voltou
 * à fila. O fato sem o campo de que a admissão precisa fica de fora.
 *
 * <p>
 * NOTE: o envelope já chega com os ids preenchidos ({@link OutboxFacts}), e
 * os ids do núcleo só recusam o texto em branco.
 */
final class CapacityOpenings {

  private static final Logger LOG = Logger.getLogger(CapacityOpenings.class);

  private CapacityOpenings() {
  }

  /**
   * A admissão do fato lido pelo {@link OutboxFacts}: o arquivamento e a
   * espera de volta à fila trazem a coluna em {@code columnId}.
   */
  static Optional<AdmitCapacityWaits.Command> commandOf(OutboxFact fact) {
    if (OutboxFacts.MOVED.equals(fact.type())) {
      return fact.changesColumn()
          ? openedByCard(fact, "fromColumnId")
          : Optional.empty();
    }
    boolean limitChanged = OutboxFacts.LIMIT_SET.equals(fact.type())
        || OutboxFacts.LIMIT_REMOVED.equals(fact.type());
    if (limitChanged) {
      return openedInBoard(fact);
    }
    return openedByCard(fact, "columnId");
  }

  private static Optional<AdmitCapacityWaits.Command> openedByCard(
      OutboxFact fact, String columnField) {
    return fact.text(columnField)
        .map(column -> AdmitCapacityWaits.Command.openedBy(
            new WorkspaceId(fact.workspaceId()),
            new CardId(fact.aggregateId()), new ColumnId(column)));
  }

  private static Optional<AdmitCapacityWaits.Command> openedInBoard(
      OutboxFact fact) {
    Optional<String> board = fact.text("boardId");
    if (board.isEmpty()) {
      LOG.warnf("Column fact without the board; the reconciler covers it"
          + " eventId=%s type=%s columnId=%s", fact.eventId(), fact.type(),
          fact.aggregateId());
      return Optional.empty();
    }
    return Optional.of(AdmitCapacityWaits.Command.inBoard(
        new WorkspaceId(fact.workspaceId()), new BoardId(board.get()),
        new ColumnId(fact.aggregateId())));
  }
}
