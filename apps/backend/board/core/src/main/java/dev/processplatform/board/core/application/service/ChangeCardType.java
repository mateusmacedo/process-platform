package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CardTyping;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Põe o cartão num tipo do quadro dele, com os valores dos campos conferidos
 * ({@code invalid_card_fields}); os do tipo anterior saem. Comando de política
 * (ADR 0037): o {@code If-Match} é opcional, e a gravação tenta de novo quando
 * outro pedido grava antes ({@link WriteAttempts}).
 */
public final class ChangeCardType {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão ou o tipo receberam outras"
      + " mudanças ao mesmo tempo. Tente de novo.";

  /** NOTE: {@code values} são os valores dos campos, como vieram no pedido. */
  public record Command(WorkspaceId workspace, CardId card, CardTypeId type,
      Map<String, Object> values, Optional<Revision> expected,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
      values = Map.copyOf(values);
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final CardTypes cardTypes;
  private final CardFieldsValidator validator;
  private final Clock clock;

  public ChangeCardType(Grants grants, Boards boards, Cards cards,
      CardTypes cardTypes, CardFieldsValidator validator, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.validator = Objects.requireNonNull(validator, "validator");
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
            .flatMap(board -> retype(card, board, command, context)));
  }

  private Uni<CardView> retype(Card card, Board board, Command command,
      CommandContext context) {
    return cardTypes.find(command.workspace(), board.id(), command.type())
        .onItem().ifNull().failWith(() -> BoardError
            .invalidInput("O tipo precisa ser do quadro do cartão"))
        .flatMap(type -> save(card, type, command, context))
        .map(saved -> CardView.of(saved, board));
  }

  private Uni<Card> save(Card card, CardType type, Command command,
      CommandContext context) {
    CardFieldValues values = CardFieldsCheck.require(validator, type.fields(),
        command.values());
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    Change<Card> change = CardTyping.retype(card, type.id(), values, by);
    if (change.isEmpty()) {
      return Uni.createFrom().item(card);
    }
    return WriteAttempts.stale(
        cards.retype(command.workspace(), change, card.type(), context));
  }
}
