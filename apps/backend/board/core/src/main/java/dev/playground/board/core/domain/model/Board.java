package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.util.Objects;
import java.util.Optional;

/**
 * Quadro de um workspace: nome, prefixo do código dos cartões, regras e a
 * coluna de conclusão.
 *
 * <p>
 * NOTE: {@code nextNumber} é o número que o próximo cartão recebe no código
 * ({@code QD-12}), e {@code cardCount} conta todos os cartões, inclusive os
 * arquivados; os dois mudam na mesma gravação que cria o cartão.
 */
public record Board(BoardId id, WorkspaceId workspace, String name,
    CodePrefix codePrefix, BoardRules rules, Optional<ColumnId> doneColumn,
    long nextNumber, long cardCount, Revision revision) {

  public static final int NAME_MAX_LENGTH = 80;
  private static final long FIRST_NUMBER = 1;

  /** O quadro com o número reservado para o cartão novo. */
  public record NumberedCard(Board board, long number) {
  }

  public Board {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(codePrefix, "codePrefix");
    Objects.requireNonNull(rules, "rules");
    Objects.requireNonNull(doneColumn, "doneColumn");
    Objects.requireNonNull(revision, "revision");
    name = Text.required(name, "O nome do quadro é obrigatório");
    if (name.length() > NAME_MAX_LENGTH) {
      throw BoardError.invalidInput("O nome do quadro tem no máximo "
          + NAME_MAX_LENGTH + " caracteres");
    }
    if (nextNumber < FIRST_NUMBER) {
      throw new IllegalArgumentException(
          "o próximo número de cartão precisa ser positivo: " + nextNumber);
    }
    if (cardCount < 0) {
      throw new IllegalArgumentException(
          "a contagem de cartões não pode ser negativa: " + cardCount);
    }
  }

  public static Board create(BoardId id, WorkspaceId workspace, String name,
      CodePrefix codePrefix) {
    return new Board(id, workspace, name, codePrefix, BoardRules.none(),
        Optional.empty(), FIRST_NUMBER, 0, Revision.unsaved());
  }

  public Board renamed(String newName) {
    return new Board(id, workspace, newName, codePrefix, rules, doneColumn,
        nextNumber, cardCount, revision);
  }

  public Board withCodePrefix(CodePrefix newPrefix) {
    return new Board(id, workspace, name, newPrefix, rules, doneColumn,
        nextNumber, cardCount, revision);
  }

  public Board withRules(BoardRules newRules) {
    return new Board(id, workspace, name, codePrefix, newRules, doneColumn,
        nextNumber, cardCount, revision);
  }

  public Board withDoneColumn(Optional<ColumnId> newDoneColumn) {
    return new Board(id, workspace, name, codePrefix, rules, newDoneColumn,
        nextNumber, cardCount, revision);
  }

  public NumberedCard numberNextCard() {
    Board counted = new Board(id, workspace, name, codePrefix, rules,
        doneColumn, Math.addExact(nextNumber, 1), Math.addExact(cardCount, 1),
        revision);
    return new NumberedCard(counted, nextNumber);
  }

  /**
   * O nome como o workspace compara quadros: dois quadros não podem ter a mesma
   * chave, sem contar espaços nas pontas, maiúsculas e acentos.
   */
  public String nameKey() {
    return Text.key(name);
  }

  public boolean isDoneColumn(ColumnId column) {
    return doneColumn.isPresent() && doneColumn.get().equals(column);
  }

  /** Recusa limite de cartões na coluna de conclusão, que nunca usa limite. */
  public void requireLimitAllowed(ColumnId column, Optional<WipLimit> wip) {
    if (wip.isPresent() && isDoneColumn(column)) {
      throw BoardError.conflict(
          "A coluna de conclusão não usa limite de cartões.");
    }
  }

  /** Recusa remover a coluna de conclusão; outra precisa ser escolhida antes. */
  public void requireNotDone(ColumnId column) {
    if (isDoneColumn(column)) {
      throw BoardError.conflict("Esta é a coluna de conclusão do quadro:"
          + " escolha outra antes de removê-la.");
    }
  }

  /** Recusa excluir o quadro que ainda tem cartões, inclusive arquivados. */
  public void requireRemovable() {
    if (cardCount > 0) {
      throw BoardError.boardHasCards("O quadro " + name + " ainda tem "
          + cardCount
          + " cartões, contando os arquivados, e não pode ser excluído.");
    }
  }
}
