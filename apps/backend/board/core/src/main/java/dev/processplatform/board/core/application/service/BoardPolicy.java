package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Aplica ao quadro uma mudança por intenção: confere a permissão, lê o quadro,
 * confere a revisão quando quem pede a mandou e grava sobre a revisão lida,
 * tentando de novo quando outro pedido grava antes ({@link WriteAttempts}).
 * Sem mudança, não grava.
 */
final class BoardPolicy {

  static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O quadro recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  /** A mudança pedida, sobre o quadro lido. */
  @FunctionalInterface
  interface Intention {

    Uni<Change<Board>> apply(Board read, Authorship by);
  }

  private final Grants grants;
  private final Boards boards;
  private final Clock clock;

  BoardPolicy(Grants grants, Boards boards, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<Board> apply(BoardTarget target, Intention intention) {
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(boards, target.subject(context),
                () -> attempt(target, context, intention), BUSY));
  }

  private Uni<Board> attempt(BoardTarget target, CommandContext context,
      Intention intention) {
    Authorship by = new Authorship(target.workspace(), context.actor(),
        clock.instant());
    return BoardLookup.require(boards, target.workspace(), target.board())
        .invoke(read -> requireExpected(read, target))
        .flatMap(read -> intention.apply(read, by)
            .flatMap(change -> save(read, change, context)));
  }

  private static void requireExpected(Board read, BoardTarget target) {
    if (target.expected().isPresent()) {
      read.revision().requireMatches(target.expected().get(), "O quadro");
    }
  }

  private Uni<Board> save(Board read, Change<Board> change,
      CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(read);
    }
    return WriteAttempts.stale(boards.save(read, change, context));
  }
}
