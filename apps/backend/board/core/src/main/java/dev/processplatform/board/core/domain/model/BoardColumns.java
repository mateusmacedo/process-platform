package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;

/**
 * As colunas de um quadro, na ordem da tela, e as regras que dependem de mais
 * de uma delas.
 *
 * <p>
 * NOTE: as regras leem as colunas antes da gravação, que confere só a revisão
 * da coluna gravada. Dois pedidos simultâneos (ocultar as duas últimas colunas
 * visíveis, por exemplo) podem passar juntos; a disputa é aceita, porque o
 * resultado se desfaz pela própria tela.
 */
public record BoardColumns(List<Column> ordered) {

  public BoardColumns {
    List<Column> sorted = new ArrayList<>(ordered);
    sorted.sort(Comparator.comparing(Column::position));
    ordered = List.copyOf(sorted);
  }

  public Column require(ColumnId id) {
    return find(id).orElseThrow(
        () -> BoardError.notFound("Coluna não encontrada neste quadro"));
  }

  public Optional<Column> find(ColumnId id) {
    for (Column column : ordered) {
      if (column.id().equals(id)) {
        return Optional.of(column);
      }
    }
    return Optional.empty();
  }

  /** A posição depois da última coluna. */
  public Position end() {
    if (ordered.isEmpty()) {
      return Position.first();
    }
    Position last = ordered.get(ordered.size() - 1).position();
    return fitting(Position.after(last));
  }

  /**
   * A posição para a coluna ficar no índice pedido, contado sem ela, como o
   * painel move colunas; fora da faixa, vai para a ponta mais próxima.
   */
  public Position at(ColumnId moving, int index) {
    List<Column> others = new ArrayList<>();
    for (Column column : ordered) {
      if (!column.id().equals(moving)) {
        others.add(column);
      }
    }
    int target = Math.clamp(index, 0, others.size());
    if (others.isEmpty()) {
      return Position.first();
    }
    if (target == 0) {
      return fitting(Position.before(others.get(0).position()));
    }
    Position previous = others.get(target - 1).position();
    if (target == others.size()) {
      return fitting(Position.after(previous));
    }
    return fitting(
        Position.between(previous, others.get(target).position()));
  }

  /** Recusa ocultar a última coluna visível. */
  public void requireVisibleBesides(ColumnId hiding) {
    for (Column column : ordered) {
      if (!column.id().equals(hiding) && !column.hidden()) {
        return;
      }
    }
    throw BoardError.conflict(
        "O quadro precisa de ao menos uma coluna visível.");
  }

  /** Recusa remover a última coluna do quadro. */
  public void requireAnotherBesides(ColumnId removing) {
    for (Column column : ordered) {
      if (!column.id().equals(removing)) {
        return;
      }
    }
    throw BoardError.conflict("O quadro precisa de ao menos uma coluna.");
  }

  /**
   * Recusa como coluna de conclusão a que não é deste quadro e a que tem
   * limite de cartões, porque a conclusão nunca usa limite.
   */
  public void requireDoneCandidate(ColumnId id) {
    Column column = find(id).orElseThrow(() -> BoardError
        .invalidInput("A coluna de conclusão precisa ser deste quadro"));
    if (column.wip().isPresent()) {
      throw BoardError.conflict("A coluna " + column.name()
          + " tem limite de cartões; tire o limite antes de torná-la a"
          + " coluna de conclusão.");
    }
  }

  // WHY: só esgota depois de centenas de colunas postas no mesmo ponto.
  private static Position fitting(Optional<Position> position) {
    return position.orElseThrow(() -> BoardError.conflict(
        "Não há mais espaço para pôr a coluna neste ponto do quadro."));
  }
}
