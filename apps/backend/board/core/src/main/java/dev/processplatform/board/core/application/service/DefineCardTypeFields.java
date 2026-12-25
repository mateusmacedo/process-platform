package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardCardTypes;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Define os campos do tipo de cartão, o recorte de JSON Schema do ADR 0035.
 * Comando de política (ADR 0037): confere a revisão quando quem pede a mandou
 * e grava sobre a revisão lida, tentando de novo quando outro pedido grava
 * antes ({@link WriteAttempts}). Os mesmos campos não gravam nada.
 */
public final class DefineCardTypeFields {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O tipo de cartão recebeu outras"
      + " mudanças ao mesmo tempo. Tente de novo.";

  /**
   * NOTE: {@code expected} é a revisão do tipo que quem pede leu, quando a
   * mandou.
   */
  public record Command(WorkspaceId workspace, BoardId board, CardTypeId type,
      Optional<Revision> expected, CardFields fields, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(fields, "fields");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final CardTypes cardTypes;
  private final Clock clock;

  public DefineCardTypeFields(Grants grants, Boards boards,
      CardTypes cardTypes, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardType> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(boards,
                WriteSubject.ofBoard(command.workspace(), command.board())
                    .within(context),
                () -> attempt(command, context), BUSY));
  }

  private Uni<CardType> attempt(Command command, CommandContext context) {
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return BoardLookup.require(boards, command.workspace(), command.board())
        .flatMap(board -> cardTypes.of(command.workspace(), board.id()))
        .map(found -> read(new BoardCardTypes(found), command))
        .flatMap(read -> save(command,
            read.defineFields(command.fields(), by), context));
  }

  private static CardType read(BoardCardTypes catalog, Command command) {
    CardType type = catalog.require(command.type());
    if (command.expected().isPresent()) {
      type.revision().requireMatches(command.expected().get(),
          "O tipo de cartão");
    }
    return type;
  }

  private Uni<CardType> save(Command command, Change<CardType> change,
      CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(change.state());
    }
    return WriteAttempts
        .stale(cardTypes.save(command.workspace(), change, context));
  }
}
