package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTyping;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Volta o cartão ao tipo padrão, sem tipo do catálogo e sem os valores dos
 * campos. Comando de política (ADR 0037), como {@link ChangeCardType}; o
 * cartão já sem tipo não grava nada.
 */
public final class ClearCardType {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  public record Command(WorkspaceId workspace, CardId card,
      Optional<Revision> expected, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final Clock clock;

  public ClearCardType(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(cards,
                WriteSubject.ofCard(command.workspace(), command.card())
                    .within(context),
                () -> attempt(command, context), BUSY));
  }

  private Uni<CardView> attempt(Command command, CommandContext context) {
    return CardLookup.requireLive(cards, command.workspace(), command.card())
        .invoke(card -> command.expected().ifPresent(
            expected -> card.revision().requireMatches(expected, "O cartão")))
        .flatMap(card -> BoardLookup
            .require(boards, command.workspace(), card.board())
            .flatMap(board -> clear(card, board, command, context)));
  }

  private Uni<CardView> clear(Card card, Board board, Command command,
      CommandContext context) {
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    Change<Card> change = CardTyping.clearType(card, by);
    if (change.isEmpty()) {
      return Uni.createFrom().item(CardView.of(card, board));
    }
    return WriteAttempts
        .stale(cards.retype(command.workspace(), change, card.type(), context))
        .map(saved -> CardView.of(saved, board));
  }
}
