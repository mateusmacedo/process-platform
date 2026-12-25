package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tenta de novo a espera por vaga vencida (ADR 0042), com
 * {@code boards:update}: ela volta ao fim da fila, com prazo novo, e o
 * processo segue quando o cartão entrar. Sem espera vencida, recusa com
 * {@code capacity_wait_not_expired}.
 */
public final class RetryCapacityWait {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  public record Command(CardTarget target) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final CapacityWaits waits;
  private final Duration waitTimeout;
  private final Clock clock;

  public RetryCapacityWait(Grants grants, Boards boards, Cards cards,
      CapacityWaits waits, Duration waitTimeout, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.waitTimeout = Objects.requireNonNull(waitTimeout, "waitTimeout");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    CardTarget target = command.target();
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(cards, target.subject(context),
                () -> attempt(target, context), BUSY));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context) {
    WorkspaceId workspace = target.workspace();
    Authorship by = new Authorship(workspace, context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, workspace, target.card())
        .invoke(read -> CardPolicy.requireExpected(read, target))
        .flatMap(read -> BoardLookup.require(boards, workspace, read.board())
            .flatMap(board -> {
              Change<Card> retried = CardCapacityWaits.retry(read,
                  waitTimeout, by);
              return WriteAttempts
                  .stale(waits.save(workspace, retried, read.capacityWait(),
                      Optional.empty(), context))
                  .map(saved -> CardView.of(saved, board));
            }));
  }
}
