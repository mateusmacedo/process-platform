package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldChanges;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTyping;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Muda o título, a descrição ou os valores dos campos do tipo do cartão, sobre
 * a revisão que quem pede leu; o que vem vazio fica como está, e sem mudança
 * nada é gravado. Os valores pedidos são conferidos contra os campos do tipo
 * ({@code invalid_card_fields}), e os de campos que o tipo não tem mais saem.
 */
public final class EditCard {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  /**
   * NOTE: {@code description} com texto em branco deixa o cartão sem ela; em
   * {@code fields}, o campo pedido sem valor fica sem ele.
   */
  public record Command(WorkspaceId workspace, CardId card, Revision expected,
      Optional<String> title, Optional<String> description,
      Optional<CardFieldChanges> fields, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(description, "description");
      Objects.requireNonNull(fields, "fields");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final CardTypes cardTypes;
  private final CardFieldsValidator validator;
  private final Clock clock;

  public EditCard(Grants grants, Boards boards, Cards cards,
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
        .flatMap(context -> CardLookup
            .requireLive(cards, command.workspace(), command.card())
            .flatMap(read -> edit(read, command, context)))
        .flatMap(card -> BoardLookup
            .require(boards, command.workspace(), card.board())
            .map(board -> CardView.of(card, board)));
  }

  private Uni<Card> edit(Card read, Command command, CommandContext context) {
    read.revision().requireMatches(command.expected(), "O cartão");
    return valuesOf(read, command)
        .flatMap(values -> save(read, command, values, context));
  }

  private Uni<Optional<CardFieldValues>> valuesOf(Card read,
      Command command) {
    if (command.fields().isEmpty()) {
      return Uni.createFrom().item(Optional.empty());
    }
    CardFieldChanges changes = command.fields().get();
    return fieldsOf(read, command.workspace())
        .map(fields -> Optional.of(CardFieldsCheck.require(validator, fields,
            changes.applyTo(read.fields().restrictedTo(fields)))));
  }

  /** Os campos do tipo do cartão; o cartão sem tipo não tem campos. */
  private Uni<CardFields> fieldsOf(Card read, WorkspaceId workspace) {
    if (read.type().isEmpty()) {
      return Uni.createFrom().item(CardFields.none());
    }
    return cardTypes.find(workspace, read.board(), read.type().get())
        .map(type -> type == null ? CardFields.none() : type.fields());
  }

  private Uni<Card> save(Card read, Command command,
      Optional<CardFieldValues> values, CommandContext context) {
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    Change<Card> change = edited(read, command, by);
    if (values.isPresent()) {
      change = change.andThen(card -> CardTyping.fill(card, values.get(), by));
    }
    if (change.isEmpty()) {
      return Uni.createFrom().item(read);
    }
    return cards.save(command.workspace(), change, context);
  }

  private static Change<Card> edited(Card read, Command command,
      Authorship by) {
    Change<Card> change = Change.none(read);
    if (command.title().isPresent()) {
      change = change.andThen(card -> card.retitle(command.title().get(), by));
    }
    if (command.description().isPresent()) {
      change = change.andThen(
          card -> card.changeDescription(command.description().get(), by));
    }
    return change;
  }
}
