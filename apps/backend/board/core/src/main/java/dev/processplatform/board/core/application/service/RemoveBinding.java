package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Remove o vínculo da chave do quadro: grava a versão seguinte, inativa, e o
 * vínculo deixa de iniciar o processo e de proteger colunas; o cartão em
 * execução segue a versão fixada na reserva dele. O vínculo por evento solta
 * na mesma gravação o processo e as mensagens que segurava no workspace. O
 * vínculo já removido não muda nada e conta como {@code 0} no
 * {@code If-Match}, como na ativação.
 */
public final class RemoveBinding {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O vínculo recebeu outra mudança ao"
      + " mesmo tempo. Tente removê-lo de novo.";

  public record Command(WorkspaceId workspace, BoardId board, BindingKey key,
      Optional<Revision> expected, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Bindings bindings;
  private final Clock clock;

  public RemoveBinding(Grants grants, Boards boards, Bindings bindings,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<BoardBindingVersion> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(boards,
                WriteSubject.ofBoard(command.workspace(), command.board())
                    .within(context),
                () -> attempt(command, context), BUSY));
  }

  private Uni<BoardBindingVersion> attempt(Command command,
      CommandContext context) {
    WorkspaceId workspace = command.workspace();
    return BoardLookup.require(boards, workspace, command.board())
        .flatMap(board -> bindings.head(workspace, board.id(), command.key())
            .flatMap(head -> save(workspace, head,
                planned(command, board, head, context), context)));
  }

  private Change<BoardBindingVersion> planned(Command command, Board board,
      BoardBindingVersion head, CommandContext context) {
    if (head == null) {
      throw BoardError.notFound("O quadro não tem o vínculo "
          + command.key().value() + ".");
    }
    if (command.expected().isPresent()) {
      inUseRevision(head).requireMatches(command.expected().get(),
          "O vínculo");
    }
    Authorship by = new Authorship(board.workspace(), context.actor(),
        clock.instant());
    return head.removed(by);
  }

  private static Revision inUseRevision(BoardBindingVersion head) {
    if (head.active()) {
      return head.revision();
    }
    return Revision.unsaved();
  }

  private Uni<BoardBindingVersion> save(WorkspaceId workspace,
      BoardBindingVersion head, Change<BoardBindingVersion> change,
      CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(change.state());
    }
    EventStartClaim.Changes claims = EventStartClaim.Changes
        .between(Optional.of(head), change.state());
    return WriteAttempts
        .stale(bindings.remove(workspace, change, claims, context));
  }
}
