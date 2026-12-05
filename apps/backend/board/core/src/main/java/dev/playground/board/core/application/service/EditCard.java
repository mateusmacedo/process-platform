package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/**
 * Muda o título ou a descrição do cartão, sobre a revisão que quem pede leu; o
 * que vem vazio fica como está, e sem mudança nada é gravado.
 */
public final class EditCard {

  /** NOTE: {@code description} com texto em branco deixa o cartão sem ela. */
  public record Command(WorkspaceId workspace, CardId card, Revision expected,
      Optional<String> title, Optional<String> description,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(description, "description");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final Clock clock;

  public EditCard(Grants grants, Boards boards, Cards cards, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> CardLookup
            .require(cards, command.workspace(), command.card())
            .flatMap(read -> edit(read, command, context)))
        .flatMap(card -> BoardLookup
            .require(boards, command.workspace(), card.board())
            .map(board -> CardView.of(card, board)));
  }

  private Uni<Card> edit(Card read, Command command, CommandContext context) {
    read.revision().requireMatches(command.expected(), "O cartão");
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    Change<Card> change = edited(read, command, by);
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
