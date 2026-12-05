package dev.playground.board.core.domain.port.out;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardSearch;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

/**
 * NOTE: {@code find} emite {@code null} quando o cartão não existe no
 * workspace; {@code save} emite o cartão com a revisão nova e falha com o erro
 * de domínio {@code precondition_failed} quando a revisão lida já não é a
 * gravada. {@code create} grava junto, ou não grava nada, o cartão novo, o
 * quadro com o número seguinte e mais um cartão na contagem, e a coluna como o
 * cartão a deixou; falha com {@code precondition_failed} quando o quadro já
 * deu o número do cartão a outro ou a coluna mudou desde a leitura. {@code list}
 * emite os cartões da coluna em ordem de posição, com desempate pelo id, até
 * {@code limit} por página, só os que a busca aceita; pode emitir menos que
 * {@code limit} com um cursor, quando para de ler antes de completar a página.
 * O cursor da página seguinte é {@code null} na última, e um cursor que ela não
 * emitiu é entrada inválida.
 */
public interface Cards {

  Uni<Card> find(WorkspaceId workspace, CardId id);

  Uni<Card> create(NewCard creation);

  Uni<Card> save(WorkspaceId workspace, Card card);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /**
   * NOTE: {@code board} já tem o número seguinte, e {@code column}, a ocupação e
   * o fim com o cartão; o número do cartão é o que o quadro gravado precisa ter.
   */
  record NewCard(Board board, Column column, Card card) {
    public NewCard {
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(card, "card");
    }
  }

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(BoardId board, ColumnId column, CardSearch search,
      String cursor, int limit) {
    public Listing {
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(search, "search");
    }
  }

  record Results(List<Card> cards, String nextCursor) {
    public Results {
      cards = List.copyOf(cards);
    }
  }
}
