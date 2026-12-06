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
import java.util.List;
import java.util.Objects;

/**
 * Aplica ao cartão uma mudança por intenção: confere a permissão, lê o cartão
 * e o quadro dele, confere a revisão que quem pede mandou e grava sobre a
 * revisão lida, de novo quando outro pedido grava antes
 * ({@link WriteAttempts}). Sem mudança, não grava; a troca do pai grava junto
 * os pais recontados.
 */
final class CardPolicy {

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  /** A mudança pedida, sobre o cartão lido e o quadro dele. */
  @FunctionalInterface
  interface Intention {

    Change<Card> apply(Card read, Board board, Authorship by);
  }

  /** A mudança pedida, que precisa ler outros cartões antes de sair. */
  @FunctionalInterface
  interface Plan {

    Uni<Change<Card>> apply(Card read, Board board, Authorship by);
  }

  /** A mudança do pai do cartão, com os pais que ela recontou. */
  record Nesting(Change<Card> card, List<Card> parents) {

    Nesting {
      Objects.requireNonNull(card, "card");
      parents = List.copyOf(parents);
    }

    static Nesting none(Card card) {
      return new Nesting(Change.none(card), List.of());
    }
  }

  /** A troca do pai pedida, que lê os pais antes de sair. */
  @FunctionalInterface
  interface NestingPlan {

    Uni<Nesting> apply(Card read, Board board, Authorship by);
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
    return planned(target, (read, board, by) -> Uni.createFrom()
        .item(() -> intention.apply(read, board, by)));
  }

  Uni<CardView> planned(CardTarget target, Plan plan) {
    return nested(target, (read, board, by) -> plan.apply(read, board, by)
        .map(change -> new Nesting(change, List.of())));
  }

  Uni<CardView> nested(CardTarget target, NestingPlan plan) {
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(() -> attempt(target, context, plan), BUSY));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context,
      NestingPlan plan) {
    Authorship by = new Authorship(target.workspace(), context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, target.workspace(), target.card())
        .invoke(read -> requireExpected(read, target))
        .flatMap(read -> BoardLookup
            .require(boards, target.workspace(), read.board())
            .flatMap(board -> plan.apply(read, board, by)
                .flatMap(nesting -> save(target, read, board, nesting,
                    context))));
  }

  static void requireExpected(Card read, CardTarget target) {
    if (target.expected().isPresent()) {
      read.revision().requireMatches(target.expected().get(), "O cartão");
    }
  }

  private Uni<CardView> save(CardTarget target, Card read, Board board,
      Nesting nesting, CommandContext context) {
    Change<Card> change = nesting.card();
    if (change.isEmpty()) {
      return Uni.createFrom().item(CardView.of(read, board));
    }
    Uni<Card> write = nesting.parents().isEmpty()
        ? cards.save(target.workspace(), change, context)
        : cards.reparent(target.workspace(), change, read.parent(),
            nesting.parents(), context);
    return WriteAttempts.stale(write).map(saved -> CardView.of(saved, board));
  }
}
