package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardFact.BoardCreated;
import dev.playground.board.core.domain.model.BoardFact.BoardDeleted;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelAdded;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelRecolored;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelRemoved;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelRenamed;
import dev.playground.board.core.domain.model.BoardFact.BoardRenamed;
import dev.playground.board.core.domain.model.BoardFact.BoardRuleDisabled;
import dev.playground.board.core.domain.model.BoardFact.BoardRuleEnabled;
import dev.playground.board.core.domain.model.BoardFact.CodePrefixChanged;
import dev.playground.board.core.domain.model.BoardFact.DoneColumnChosen;
import dev.playground.board.core.domain.model.BoardFact.DoneColumnCleared;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyStored;
import java.util.Objects;
import java.util.Optional;

/**
 * Quadro de um workspace: nome, prefixo do código dos cartões, regras, a
 * coluna de conclusão e o catálogo de etiquetas.
 *
 * <p>
 * NOTE: {@code nextNumber} é o número que o próximo cartão recebe no código
 * ({@code QD-12}), e {@code cardCount} conta todos os cartões, inclusive os
 * arquivados; os dois mudam na mesma gravação que cria o cartão.
 * {@code legacy} são os campos de transição do motor de processos do painel,
 * que o quadro guarda sem ler. Cada mudança devolve o quadro novo e o fato
 * dela; a que não muda nada não tem fato.
 */
public record Board(BoardId id, WorkspaceId workspace, String name,
    CodePrefix codePrefix, BoardRules rules, Optional<ColumnId> doneColumn,
    BoardLabels labels, long nextNumber, long cardCount, Revision revision,
    LegacyFields legacy) {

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
    Objects.requireNonNull(labels, "labels");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(legacy, "legacy");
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

  /**
   * O quadro sem campos de transição: o novo e o que o motor do painel ainda
   * não usou.
   */
  public Board(BoardId id, WorkspaceId workspace, String name,
      CodePrefix codePrefix, BoardRules rules, Optional<ColumnId> doneColumn,
      BoardLabels labels, long nextNumber, long cardCount, Revision revision) {
    this(id, workspace, name, codePrefix, rules, doneColumn, labels,
        nextNumber, cardCount, revision, LegacyFields.none());
  }

  public static Change<Board> create(BoardId id, String name,
      CodePrefix codePrefix, Authorship by) {
    Board created = new Board(id, by.workspace(), name, codePrefix,
        BoardRules.none(), Optional.empty(), BoardLabels.none(), FIRST_NUMBER,
        0,
        Revision.unsaved(), LegacyFields.none());
    return Change.of(created, new BoardCreated(by.occurrence(id.value()),
        created.name(), codePrefix.value()));
  }

  public Change<Board> rename(String newName, Authorship by) {
    Board renamed = new Board(id, workspace, newName, codePrefix, rules,
        doneColumn, labels, nextNumber, cardCount, revision, legacy);
    if (renamed.name().equals(name)) {
      return Change.none(this);
    }
    return Change.of(renamed,
        new BoardRenamed(by.occurrence(id.value()), renamed.name()));
  }

  public Change<Board> changeCodePrefix(CodePrefix newPrefix, Authorship by) {
    if (newPrefix.equals(codePrefix)) {
      return Change.none(this);
    }
    Board changed = new Board(id, workspace, name, newPrefix, rules,
        doneColumn, labels, nextNumber, cardCount, revision, legacy);
    return Change.of(changed,
        new CodePrefixChanged(by.occurrence(id.value()), newPrefix.value()));
  }

  /**
   * Escolhe a coluna de conclusão; que a coluna sirva para isso é regra de
   * {@link BoardColumns#requireDoneCandidate(ColumnId)}.
   */
  public Change<Board> chooseDoneColumn(ColumnId column, Authorship by) {
    if (isDoneColumn(column)) {
      return Change.none(this);
    }
    Board changed = new Board(id, workspace, name, codePrefix, rules,
        Optional.of(column), labels, nextNumber, cardCount, revision, legacy);
    return Change.of(changed,
        new DoneColumnChosen(by.occurrence(id.value()), column.value()));
  }

  public Change<Board> clearDoneColumn(Authorship by) {
    if (doneColumn.isEmpty()) {
      return Change.none(this);
    }
    Board changed = new Board(id, workspace, name, codePrefix, rules,
        Optional.empty(), labels, nextNumber, cardCount, revision, legacy);
    return Change.of(changed,
        new DoneColumnCleared(by.occurrence(id.value())));
  }

  public Change<Board> enableRule(BoardRule rule, Authorship by) {
    if (rules.isOn(rule)) {
      return Change.none(this);
    }
    Board changed = new Board(id, workspace, name, codePrefix,
        rules.with(rule), doneColumn, labels, nextNumber, cardCount, revision,
        legacy);
    return Change.of(changed,
        new BoardRuleEnabled(by.occurrence(id.value()), rule.name()));
  }

  public Change<Board> disableRule(BoardRule rule, Authorship by) {
    if (!rules.isOn(rule)) {
      return Change.none(this);
    }
    Board changed = new Board(id, workspace, name, codePrefix,
        rules.without(rule), doneColumn, labels, nextNumber, cardCount,
        revision, legacy);
    return Change.of(changed,
        new BoardRuleDisabled(by.occurrence(id.value()), rule.name()));
  }

  public Change<Board> addLabel(LabelId labelId, String labelName,
      Color color, Authorship by) {
    Label label = new Label(labelId, labelName, color);
    return Change.of(withLabels(labels.with(label)),
        new BoardLabelAdded(by.occurrence(id.value()), labelId.value(),
            label.name(), color.value()));
  }

  public Change<Board> renameLabel(LabelId labelId, String newName,
      Authorship by) {
    Label current = labels.require(labelId);
    Label renamed = new Label(labelId, newName, current.color());
    if (renamed.name().equals(current.name())) {
      return Change.none(this);
    }
    return Change.of(withLabels(labels.replaced(renamed)),
        new BoardLabelRenamed(by.occurrence(id.value()), labelId.value(),
            renamed.name()));
  }

  public Change<Board> recolorLabel(LabelId labelId, Color color,
      Authorship by) {
    Label current = labels.require(labelId);
    if (current.color() == color) {
      return Change.none(this);
    }
    Label recolored = new Label(labelId, current.name(), color);
    return Change.of(withLabels(labels.replaced(recolored)),
        new BoardLabelRecolored(by.occurrence(id.value()), labelId.value(),
            color.value()));
  }

  /**
   * Tira a etiqueta do catálogo; os cartões que a tinham deixam de mostrá-la
   * (ver {@link Card#labelsIn(BoardLabels)}).
   */
  public Change<Board> removeLabel(LabelId labelId, Authorship by) {
    labels.require(labelId);
    return Change.of(withLabels(labels.without(labelId)),
        new BoardLabelRemoved(by.occurrence(id.value()), labelId.value()));
  }

  /** Exclui o quadro; recusa o que ainda tem cartões, inclusive arquivados. */
  public Change<Board> delete(Authorship by) {
    if (cardCount > 0) {
      throw BoardError.boardHasCards("O quadro " + name + " ainda tem "
          + cardCount
          + " cartões, contando os arquivados, e não pode ser excluído.");
    }
    return Change.of(this, new BoardDeleted(by.occurrence(id.value())));
  }

  public NumberedCard numberNextCard() {
    Board counted = new Board(id, workspace, name, codePrefix, rules,
        doneColumn, labels, Math.addExact(nextNumber, 1),
        Math.addExact(cardCount, 1),
        revision, legacy);
    return new NumberedCard(counted, nextNumber);
  }

  /**
   * O nome como o workspace compara quadros: dois quadros não podem ter a mesma
   * chave, sem contar espaços nas pontas, maiúsculas e acentos.
   */
  public String nameKey() {
    return Text.key(name);
  }

  /**
   * O filho novo como a regra de herança do quadro o deixa: com ela ligada,
   * ele nasce com o responsável e as etiquetas do pai.
   */
  public Card inherited(Card child, Card parent) {
    if (!rules.isOn(BoardRule.CHILD_INHERITS)) {
      return child;
    }
    return child.inheritFrom(parent, labels);
  }

  public boolean isDoneColumn(ColumnId column) {
    return doneColumn.isPresent() && doneColumn.get().equals(column);
  }

  /** Recusa limite de cartões na coluna de conclusão, que nunca usa limite. */
  public void requireLimitAllowed(ColumnId column) {
    if (isDoneColumn(column)) {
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

  /**
   * Guarda o valor de um campo de transição do quadro, sem ler; o mesmo valor
   * fica como está, sem fato.
   */
  public Change<Board> storeLegacy(LegacyValue value, Authorship by) {
    requireBoardField(value.field());
    Optional<String> current = legacy.value(value.field());
    if (current.isPresent() && current.get().equals(value.json())) {
      return Change.none(this);
    }
    return Change.of(withLegacy(legacy.with(value)), new BoardLegacyStored(
        by.occurrence(id.value()), value.field().jsonName()));
  }

  /** Tira o campo de transição do quadro; sem ele, fica como está. */
  public Change<Board> clearLegacy(LegacyField field, Authorship by) {
    requireBoardField(field);
    if (legacy.value(field).isEmpty()) {
      return Change.none(this);
    }
    return Change.of(withLegacy(legacy.without(field)),
        new BoardLegacyCleared(by.occurrence(id.value()), field.jsonName()));
  }

  private Board withLegacy(LegacyFields changed) {
    return new Board(id, workspace, name, codePrefix, rules, doneColumn,
        labels, nextNumber, cardCount, revision, changed);
  }

  private static void requireBoardField(LegacyField field) {
    if (field.owner() != LegacyField.Owner.BOARD) {
      throw new IllegalArgumentException(
          "o campo de transição não é do quadro: " + field.jsonName());
    }
  }

  private Board withLabels(BoardLabels changed) {
    return new Board(id, workspace, name, codePrefix, rules, doneColumn,
        changed, nextNumber, cardCount, revision, legacy);
  }
}
