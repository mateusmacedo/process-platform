package dev.processplatform.board.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;

/**
 * A guarda das colunas protegidas pelos vínculos do quadro, para o cartão que
 * uma pessoa leva a outra coluna ou cria numa coluna. Durante a execução vale
 * a versão do vínculo fixada na reserva (as colunas protegidas e a política
 * {@code blocked}); fora dela, as versões em uso dos vínculos que valem para o
 * tipo do cartão, como o painel. Reordenar na mesma coluna, o movimento de
 * política, a restauração e o cartão que executa etapa delegada ficam livres.
 */
public record ColumnGuard(Optional<BoardBindingVersion> pinned,
    BoardBindings current) {

  public static final String DECIDE_TASK = "decide_task";
  public static final String CANCEL_RUN = "cancel_run";
  public static final String START_RUN = "start_run";
  private static final List<String> DURING_RUN = List.of(DECIDE_TASK,
      CANCEL_RUN);
  private static final List<String> OUTSIDE_RUN = List.of(START_RUN);

  public ColumnGuard {
    Objects.requireNonNull(pinned, "pinned");
    Objects.requireNonNull(current, "current");
  }

  public static ColumnGuard none() {
    return new ColumnGuard(Optional.empty(), BoardBindings.none());
  }

  public static ColumnGuard duringRun(Optional<BoardBindingVersion> pinned) {
    return new ColumnGuard(pinned, BoardBindings.none());
  }

  public static ColumnGuard outsideRun(BoardBindings current) {
    return new ColumnGuard(Optional.empty(), current);
  }

  /**
   * Recusa com {@code card_guarded_column} o movimento planejado que leva o
   * cartão lido para uma coluna que a guarda não deixa a pessoa usar.
   */
  public void requireEntry(Card read, CardMove move) {
    Card moved = move.card().state();
    if (move.isEmpty() || moved.isIn(read.column())
        || read.delegation().isPresent()) {
      return;
    }
    Optional<Column> target = columnOf(move, moved.column());
    if (pinned.isPresent()) {
      requireDuringRun(read, pinned.get(), target);
      return;
    }
    target.ifPresent(column -> requireOutsideRun(read, column));
  }

  /** Recusa o cartão que uma pessoa cria direto numa coluna protegida. */
  public void requireBirth(Card born, Column column) {
    requireOutsideRun(born, column);
  }

  /**
   * Recusa a cópia que nasce numa coluna protegida: cada cópia da árvore, na
   * coluna do original, pelos vínculos do tipo dela, como na criação.
   */
  public void requireCopies(CardTreeCopy copy) {
    for (Change<Card> each : copy.copies()) {
      Card born = each.state();
      Optional<Column> column = columnIn(copy.columns(), born.column());
      column.ifPresent(found -> requireOutsideRun(born, found));
    }
  }

  private static void requireDuringRun(Card card, BoardBindingVersion binding,
      Optional<Column> target) {
    BindingTerms terms = binding.terms();
    if (terms.manualChanges() == ManualColumnChanges.BLOCKED) {
      throw BoardError.cardGuardedColumn(Card.THE_CARD + card.title()
          + " está em execução, e o vínculo " + binding.key().value()
          + " não deixa mudá-lo de coluna à mão: decida a etapa do processo"
          + " ou cancele a execução.", DURING_RUN);
    }
    if (target.isPresent() && terms.guards(target.get().id())) {
      throw guarded(card, target.get(), binding, DURING_RUN);
    }
  }

  private void requireOutsideRun(Card card, Column column) {
    for (BoardBindingVersion binding : current.current()) {
      boolean ofType = binding.trigger().cardType().accepts(card.type());
      if (ofType && binding.terms().guards(column.id())) {
        throw guarded(card, column, binding, OUTSIDE_RUN);
      }
    }
  }

  private static BoardError guarded(Card card, Column column,
      BoardBindingVersion binding, List<String> actions) {
    return BoardError.cardGuardedColumn("A coluna " + column.name()
        + " é protegida: o cartão " + card.title()
        + " só entra nela levado pelo processo do vínculo "
        + binding.key().value() + ".", actions);
  }

  private static Optional<Column> columnOf(CardMove move, ColumnId id) {
    return columnIn(move.columns(), id);
  }

  private static Optional<Column> columnIn(List<Column> columns, ColumnId id) {
    for (Column column : columns) {
      if (column.id().equals(id)) {
        return Optional.of(column);
      }
    }
    return Optional.empty();
  }
}
