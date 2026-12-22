package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardCardTypes;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Acrescenta o tipo de cartão ao catálogo do quadro, com os campos dele. */
public final class AddCardType {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board, String name,
      Color color, CardFields fields, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(color, "color");
      Objects.requireNonNull(fields, "fields");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final CardTypes cardTypes;
  private final Supplier<CardTypeId> ids;
  private final Clock clock;

  public AddCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Supplier<CardTypeId> ids, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardType> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(board -> cardTypes.of(command.workspace(), board.id()))
            .flatMap(found -> add(found, command, context)));
  }

  private Uni<CardType> add(List<CardType> found, Command command,
      CommandContext context) {
    new BoardCardTypes(found).requireNameFree(command.name(),
        Optional.empty());
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return cardTypes.create(command.workspace(),
        CardType.create(ids.get(), command.board(), command.name(),
            command.color(), command.fields(), by),
        context);
  }
}
