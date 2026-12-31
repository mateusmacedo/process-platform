package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.WorkspaceId;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Aplica ao cartão uma mudança por intenção: confere a permissão, lê o cartão
 * e o quadro, confere a revisão mandada e grava sobre a lida, de novo quando
 * outro pedido grava antes ({@link WriteAttempts}). Sem mudança, não grava; a
 * troca do pai grava junto os pais recontados, e a relação, as duas pontas.
 */
final class CardPolicy {

  static final BoardPermission REQUIRED = BoardPermission.UPDATE;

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
  record Nesting(Change<Card> card, List<Card> parents, List<Card> path) {

    Nesting {
      Objects.requireNonNull(card, "card");
      parents = List.copyOf(parents);
      path = List.copyOf(path);
    }

    Nesting(Change<Card> card, List<Card> parents) {
      this(card, parents, List.of());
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

  /** A relação pedida, que lê a outra ponta antes de sair. */
  @FunctionalInterface
  interface RelationPlan {

    Uni<RelationChange> apply(Card read, Board board, Authorship by);
  }

  /** O que o comando faz com o cartão lido, até a gravação. */
  @FunctionalInterface
  private interface Step {

    Uni<CardView> apply(Card read, Board board, Authorship by,
        CommandContext context);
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

  /**
   * WHY: as ações de automação rodam como {@code system} e só usam os caminhos
   * {@code systemApply} e {@code systemPlanned}, que não leem a permissão; sem
   * as concessões, {@link #run} recusa a chamada, em vez de deixar passar.
   */
  static CardPolicy forSystem(Boards boards, Cards cards, Clock clock) {
    return new CardPolicy(boards, cards, clock);
  }

  private CardPolicy(Boards boards, Cards cards, Clock clock) {
    this.grants = null;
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

  /**
   * A mudança de uma automação: roda como {@code system}, sem conferir a
   * permissão de uma pessoa, porque o gatilho já foi salvo por quem tem
   * {@code boards:update}, e segue as mesmas gravação e tentativas do pedido de
   * uma pessoa.
   */
  Uni<CardView> systemPlanned(CardTarget target, Plan plan) {
    CommandContext context = target.request().by(Actor.system());
    return WriteAttempts.retrying(cards, target.subject(context),
        () -> attempt(target, context,
            (read, board, by, ctx) -> plan.apply(read, board, by)
                .map(change -> new Nesting(change, List.of()))
                .flatMap(nesting -> save(target, read, board, nesting, ctx))),
        BUSY);
  }

  Uni<CardView> systemApply(CardTarget target, Intention intention) {
    return systemPlanned(target, (read, board, by) -> Uni.createFrom()
        .item(() -> intention.apply(read, board, by)));
  }

  Uni<CardView> nested(CardTarget target, NestingPlan plan) {
    return run(target, (read, board, by, context) -> plan
        .apply(read, board, by)
        .flatMap(nesting -> save(target, read, board, nesting, context)));
  }

  Uni<CardView> related(CardTarget target, RelationPlan plan) {
    return run(target, (read, board, by, context) -> plan
        .apply(read, board, by)
        .flatMap(relation -> link(target, read, board, relation, context)));
  }

  private Uni<CardView> run(CardTarget target, Step step) {
    Objects.requireNonNull(grants,
        "grants: só o caminho de pessoa lê a permissão");
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(cards, target.subject(context),
                () -> attempt(target, context, step), BUSY));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context,
      Step step) {
    Authorship by = new Authorship(target.workspace(), context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, target.workspace(), target.card())
        .invoke(read -> requireExpected(read, target))
        .flatMap(read -> BoardLookup
            .require(boards, target.workspace(), read.board())
            .flatMap(board -> step.apply(read, board, by, context)));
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
    return WriteAttempts.stale(written(target, read, nesting, context))
        .map(saved -> CardView.of(saved, board));
  }

  private Uni<Card> written(CardTarget target, Card read, Nesting nesting,
      CommandContext context) {
    WorkspaceId workspace = target.workspace();
    Change<Card> change = nesting.card();
    if (!nesting.parents().isEmpty()) {
      return cards.reparent(workspace, change, read.parent(),
          nesting.parents(), nesting.path(), context);
    }
    return nesting.path().isEmpty()
        ? cards.save(workspace, change, context)
        : cards.block(workspace, change, nesting.path(), context);
  }

  private Uni<CardView> link(CardTarget target, Card read, Board board,
      RelationChange relation, CommandContext context) {
    if (relation.isEmpty()) {
      return Uni.createFrom().item(CardView.of(read, board));
    }
    return WriteAttempts
        .stale(cards.relate(target.workspace(), relation, context))
        .map(saved -> CardView.of(saved, board));
  }
}
