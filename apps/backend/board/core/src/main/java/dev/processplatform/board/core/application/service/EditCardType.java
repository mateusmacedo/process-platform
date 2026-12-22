package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardCardTypes;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Muda o nome ou a cor do tipo de cartão, sobre a revisão que quem pede leu; o
 * que vem vazio fica como está, e sem mudança nada é gravado. Os campos do
 * tipo mudam pelo comando {@link DefineCardTypeFields}.
 */
public final class EditCardType {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board, CardTypeId type,
      Revision expected, Optional<String> name, Optional<Color> color,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(color, "color");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final CardTypes cardTypes;
  private final Clock clock;

  public EditCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardType> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(board -> cardTypes.of(command.workspace(), board.id()))
            .flatMap(found -> edit(found, command, context)));
  }

  private Uni<CardType> edit(List<CardType> found, Command command,
      CommandContext context) {
    BoardCardTypes catalog = new BoardCardTypes(found);
    CardType read = catalog.require(command.type());
    read.revision().requireMatches(command.expected(), "O tipo de cartão");
    if (command.name().isPresent()) {
      catalog.requireNameFree(command.name().get(),
          Optional.of(command.type()));
    }
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    Change<CardType> change = edited(read, command, by);
    if (change.isEmpty()) {
      return Uni.createFrom().item(read);
    }
    return cardTypes.save(command.workspace(), change, context);
  }

  private static Change<CardType> edited(CardType read, Command command,
      Authorship by) {
    Change<CardType> change = Change.none(read);
    if (command.name().isPresent()) {
      change = change.andThen(type -> type.rename(command.name().get(), by));
    }
    if (command.color().isPresent()) {
      change = change.andThen(type -> type.recolor(command.color().get(), by));
    }
    return change;
  }
}
