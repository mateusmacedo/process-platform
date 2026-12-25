package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Aplica à coluna uma mudança por intenção: confere a permissão, lê o quadro e
 * as colunas dele, confere a revisão da coluna quando quem pede a mandou e
 * grava sobre a revisão lida, tentando de novo quando outro pedido grava antes
 * ({@link WriteAttempts}). Sem mudança, não grava.
 *
 * <p>
 * NOTE: mover cartões muda a revisão da coluna; por isso o comando sem revisão
 * não recusa a mudança de política só porque um cartão entrou ou saiu.
 */
final class ColumnPolicy {

  static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "A coluna recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  /** A coluna lida, com o quadro e todas as colunas dele. */
  record ColumnInBoard(Board board, BoardColumns columns, Column column) {
  }

  /** A mudança pedida, sobre a coluna lida. */
  @FunctionalInterface
  interface Intention {

    Change<Column> apply(ColumnInBoard read, Authorship by);
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Clock clock;

  ColumnPolicy(Grants grants, Boards boards, Columns columns, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<Column> apply(ColumnTarget target, Intention intention) {
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(boards, target.subject(context),
                () -> attempt(target, context, intention), BUSY));
  }

  private Uni<Column> attempt(ColumnTarget target, CommandContext context,
      Intention intention) {
    Authorship by = new Authorship(target.workspace(), context.actor(),
        clock.instant());
    return BoardLookup.require(boards, target.workspace(), target.board())
        .flatMap(board -> columns.of(target.workspace(), board.id())
            .map(found -> read(board, new BoardColumns(found), target)))
        .flatMap(read -> save(target, intention.apply(read, by), context));
  }

  private static ColumnInBoard read(Board board, BoardColumns all,
      ColumnTarget target) {
    Column column = all.require(target.column());
    if (target.expected().isPresent()) {
      column.revision().requireMatches(target.expected().get(), "A coluna");
    }
    return new ColumnInBoard(board, all, column);
  }

  private Uni<Column> save(ColumnTarget target, Change<Column> change,
      CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(change.state());
    }
    return WriteAttempts
        .stale(columns.save(target.workspace(), change, context));
  }
}
