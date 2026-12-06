package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/**
 * Aplica ao cartão uma mudança por intenção: confere a permissão, lê o cartão
 * e o quadro dele, confere a revisão do cartão quando quem pede a mandou e
 * grava sobre a revisão lida, tentando de novo quando outro pedido grava antes
 * ({@link WriteAttempts}). Sem mudança, não grava.
 */
final class CardPolicy {

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  /** A mudança pedida, sobre o cartão lido e o quadro dele. */
  @FunctionalInterface
  interface Intention {

    Change<Card> apply(Card read, Board board, Authorship by);
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final Clock clock;

  CardPolicy(Grants grants, Boards boards, Cards cards, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<CardView> apply(CardTarget target, Intention intention) {
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(() -> attempt(target, context, intention), BUSY));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context,
      Intention intention) {
    Authorship by = new Authorship(target.workspace(), context.actor(),
        clock.instant());
    return CardLookup.require(cards, target.workspace(), target.card())
        .invoke(read -> requireExpected(read, target))
        .flatMap(read -> BoardLookup
            .require(boards, target.workspace(), read.board())
            .flatMap(board -> save(target, read, board,
                intention.apply(read, board, by), context)));
  }

  private static void requireExpected(Card read, CardTarget target) {
    if (target.expected().isPresent()) {
      read.revision().requireMatches(target.expected().get(), "O cartão");
    }
  }

  private Uni<CardView> save(CardTarget target, Card read, Board board,
      Change<Card> change, CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(CardView.of(read, board));
    }
    return WriteAttempts
        .stale(cards.save(target.workspace(), change, context))
        .map(saved -> CardView.of(saved, board));
  }
}
