package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardCardTypes;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tira o tipo de cartão do catálogo, sobre a revisão que quem pede leu; o tipo
 * que algum cartão usa, inclusive arquivado, não sai.
 */
public final class RemoveCardType {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board, CardTypeId type,
      Revision expected, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final CardTypes cardTypes;
  private final Clock clock;

  public RemoveCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(board -> cardTypes.of(command.workspace(), board.id()))
            .flatMap(found -> remove(found, command, context)));
  }

  private Uni<Void> remove(List<CardType> found, Command command,
      CommandContext context) {
    CardType read = new BoardCardTypes(found).require(command.type());
    read.revision().requireMatches(command.expected(), "O tipo de cartão");
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return cardTypes.delete(command.workspace(), read.remove(by), context);
  }
}
