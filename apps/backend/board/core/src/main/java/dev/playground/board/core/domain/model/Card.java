package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.CardRetitled;
import java.util.Objects;
import java.util.Optional;

/**
 * Cartão de um quadro, numa coluna e numa posição dela.
 *
 * <p>
 * NOTE: {@code number} é o número do código ({@code QD-12}), dado pelo quadro
 * na criação e nunca reaproveitado. Cada mudança devolve o cartão novo e o fato
 * dela; a que não muda nada não tem fato.
 */
public record Card(CardId id, BoardId board, ColumnId column, long number,
    Position position, String title, String description,
    Optional<CardTypeId> type, Optional<PersonId> assignee,
    Optional<CardId> parent, Revision revision) {

  public static final int TITLE_MAX_LENGTH = 200;
  public static final int DESCRIPTION_MAX_LENGTH = 10_000;

  public Card {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(position, "position");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(assignee, "assignee");
    Objects.requireNonNull(parent, "parent");
    Objects.requireNonNull(revision, "revision");
    title = Text.required(title, "O título do cartão é obrigatório");
    description = Text.optional(description);
    if (title.length() > TITLE_MAX_LENGTH) {
      throw BoardError.invalidInput("O título do cartão tem no máximo "
          + TITLE_MAX_LENGTH + " caracteres");
    }
    if (description.length() > DESCRIPTION_MAX_LENGTH) {
      throw BoardError.invalidInput("A descrição do cartão tem no máximo "
          + DESCRIPTION_MAX_LENGTH + " caracteres");
    }
    if (number < 1) {
      throw new IllegalArgumentException(
          "o número do cartão precisa ser positivo: " + number);
    }
    if (parent.isPresent() && parent.get().equals(id)) {
      throw BoardError.invalidInput("Um cartão não pode ser pai de si mesmo");
    }
  }

  public static Change<Card> create(CardId id, BoardId board,
      ColumnId column, long number, Position position, String title,
      String description, Authorship by) {
    Card created = new Card(id, board, column, number, position, title,
        description, Optional.empty(), Optional.empty(), Optional.empty(),
        Revision.unsaved());
    return Change.of(created, new CardCreated(by.occurrence(id.value()),
        board.value(), column.value(), number, created.title()));
  }

  public Change<Card> retitle(String newTitle, Authorship by) {
    Card retitled = new Card(id, board, column, number, position, newTitle,
        description, type, assignee, parent, revision);
    if (retitled.title().equals(title)) {
      return Change.none(this);
    }
    return Change.of(retitled,
        new CardRetitled(by.occurrence(id.value()), retitled.title()));
  }

  /** Troca a descrição; texto em branco deixa o cartão sem ela. */
  public Change<Card> changeDescription(String newDescription, Authorship by) {
    Card described = new Card(id, board, column, number, position, title,
        newDescription, type, assignee, parent, revision);
    if (described.description().equals(description)) {
      return Change.none(this);
    }
    return Change.of(described,
        new CardDescriptionChanged(by.occurrence(id.value())));
  }

  /**
   * Leva o cartão à coluna e à posição de destino; a mesma coluna é só uma
   * troca de lugar, e o mesmo lugar não muda nada.
   */
  public Change<Card> moveTo(ColumnId targetColumn, Position targetPosition,
      Authorship by) {
    if (column.equals(targetColumn) && position.equals(targetPosition)) {
      return Change.none(this);
    }
    Card moved = new Card(id, board, targetColumn, number, targetPosition,
        title, description, type, assignee, parent, revision);
    return Change.of(moved, new CardMoved(by.occurrence(id.value()),
        column.value(), targetColumn.value(), targetPosition.value()));
  }

  /**
   * O cartão noutra posição da mesma coluna, sem fato: ele muda de lugar só
   * para abrir espaço a um cartão que entra ao lado.
   */
  public Card shiftedTo(Position newPosition) {
    return new Card(id, board, column, number, newPosition, title, description,
        type, assignee, parent, revision);
  }

  public boolean isIn(ColumnId candidate) {
    return column.equals(candidate);
  }

  /** O código do cartão, como {@code QD-12}. */
  public String code(CodePrefix prefix) {
    return prefix.value() + "-" + number;
  }
}
