package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.port.out.Cards;

/**
 * O cartão que nasce de uma ocorrência: no fim da coluna do vínculo por
 * evento, no tipo padrão, já com a execução reservada e o pedido de início no
 * ponto do evento, com os dados que ele trouxe.
 *
 * <p>
 * WHY: a proteção de coluna por outro vínculo não se aplica, porque ela barra
 * a pessoa que põe um cartão fora de uma execução, e este nasce dentro de uma.
 */
final class OccurrenceBirth {

  /** O quadro, as colunas e a versão do vínculo lidos para o cartão nascer. */
  record Reading(Board board, BoardColumns columns,
      BoardBindingVersion binding) {

    Reading {
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(columns, "columns");
      Objects.requireNonNull(binding, "binding");
    }

    /** A coluna em que o cartão nasce; vazia quando ela saiu do quadro. */
    Optional<Column> column() {
      return columns.find(binding.trigger().column());
    }

    /** Por que essa coluna não recebe o cartão; vazio quando ela recebe. */
    Optional<OccurrenceRefusal> refusal() {
      Optional<Column> column = column();
      if (column.isEmpty()) {
        return Optional.of(OccurrenceRefusal.COLUMN_REMOVED);
      }
      return column.filter(Column::locked)
          .map(locked -> OccurrenceRefusal.COLUMN_LOCKED);
    }
  }

  private OccurrenceBirth() {
  }

  static Cards.NewCard of(Reading reading, EventStartRequest request,
      CardId id, WipAdmission admission, CommandContext context,
      Authorship by) {
    Cards.NewCard born = CardBirth.of(reading.board(), reading.columns(),
        new CardBirth.Request(id, reading.binding().trigger().column(),
            request.title(), "", Optional.empty(), admission),
        by);
    CardRunning.Start start = CardRunning.Start.byEvent(request.run(),
        reading.binding(), request.occurrence());
    Change<Card> running = born.card()
        .andThen(card -> CardRunning.reserve(card, start, context, by));
    return new Cards.NewCard(born.board(), born.column(), running);
  }
}
