package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o caminho comum de arquivar e restaurar o cartão com os descendentes
 * ({@link ArchiveCard} e {@link RestoreCard}): a permissão, a autoria, o
 * cartão lido, o quadro, as colunas e o pai, e a gravação do deslocamento da
 * árvore, com as voltas de {@link WriteAttempts}. Cada caso de uso dá o cartão
 * que aceita deslocar e o deslocamento que a árvore faz.
 */
final class CardTreeShifts {

  /** O cartão que o caso de uso aceita deslocar, conferido contra o pedido. */
  @FunctionalInterface
  interface Reading {

    Uni<Card> of(Cards cards, CardTarget target);
  }

  /** O deslocamento da árvore do cartão lido, com o que está em volta dele. */
  @FunctionalInterface
  interface Shifting {

    Uni<CardTreeShift> of(Cards cards, Card read, CardSurroundings around,
        Authorship by);
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Clock clock;

  CardTreeShifts(Grants grants, Boards boards, Columns columns, Cards cards,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<CardView> execute(CardTarget target, BoardPermission required,
      String busy, Reading reading, Shifting shifting) {
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(required))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts.retrying(cards,
            target.subject(context),
            () -> attempt(target, context, reading, shifting), busy));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context,
      Reading reading, Shifting shifting) {
    WorkspaceId workspace = target.workspace();
    Authorship by = new Authorship(workspace, context.actor(),
        clock.instant());
    return reading.of(cards, target)
        .flatMap(read -> CardSurroundings
            .of(boards, columns, cards, workspace, read)
            .flatMap(around -> shifting.of(cards, read, around, by)
                .flatMap(shift -> WriteAttempts
                    .stale(cards.shift(workspace, shift, context)))
                .map(saved -> CardView.of(saved, around.board()))));
  }
}
