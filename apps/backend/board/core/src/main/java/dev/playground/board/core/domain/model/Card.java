package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.util.Objects;
import java.util.Optional;

/**
 * Cartão de um quadro, numa coluna e numa posição dela.
 *
 * <p>
 * NOTE: {@code number} é o número do código ({@code QD-12}), dado pelo quadro
 * na criação e nunca reaproveitado.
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

  public static Card create(CardId id, BoardId board, ColumnId column,
      long number, Position position, String title) {
    return new Card(id, board, column, number, position, title, "",
        Optional.empty(), Optional.empty(), Optional.empty(),
        Revision.unsaved());
  }

  public Card retitled(String newTitle) {
    return new Card(id, board, column, number, position, newTitle, description,
        type, assignee, parent, revision);
  }

  public Card withDescription(String newDescription) {
    return new Card(id, board, column, number, position, title, newDescription,
        type, assignee, parent, revision);
  }

  public Card withType(Optional<CardTypeId> newType) {
    return new Card(id, board, column, number, position, title, description,
        newType, assignee, parent, revision);
  }

  public Card withAssignee(Optional<PersonId> newAssignee) {
    return new Card(id, board, column, number, position, title, description,
        type, newAssignee, parent, revision);
  }

  public Card withParent(Optional<CardId> newParent) {
    return new Card(id, board, column, number, position, title, description,
        type, assignee, newParent, revision);
  }

  /** O cartão na coluna e na posição de destino; a mesma coluna é só uma troca de lugar. */
  public Card moveTo(ColumnId targetColumn, Position targetPosition) {
    return new Card(id, board, targetColumn, number, targetPosition, title,
        description, type, assignee, parent, revision);
  }

  public boolean isIn(ColumnId candidate) {
    return column.equals(candidate);
  }

  /** O código do cartão, como {@code QD-12}. */
  public String code(CodePrefix prefix) {
    return prefix.value() + "-" + number;
  }
}
