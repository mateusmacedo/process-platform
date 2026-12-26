package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingActivation;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Ativa o vínculo da chave no quadro: grava a versão seguinte, ou a primeira,
 * e o mesmo conteúdo da versão em uso não grava nada; o vínculo removido volta
 * na versão seguinte à inativa e conta como {@code 0} no {@code If-Match},
 * como o que não existe. NOTE: o {@code process} confirma a versão publicada
 * uma vez por pedido, antes das tentativas, porque ela não entra na
 * transação; a falha dele termina o pedido sem efeito. As reservas do
 * vínculo por evento são lidas a cada tentativa: quem perde a gravação para
 * outro vínculo lê o dono novo e recusa com o nome dele.
 */
public final class ActivateBinding {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O vínculo recebeu outra ativação ao"
      + " mesmo tempo. Tente ativá-lo de novo.";

  public record Command(WorkspaceId workspace, BoardId board, BindingKey key,
      BindingTerms terms, Optional<Revision> expected,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(terms, "terms");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  /** As portas que a ativação lê para conferir o vínculo. */
  public record Reads(Boards boards, Columns columns, CardTypes cardTypes,
      Bindings bindings, ProcessVersions processes) {

    public Reads {
      Objects.requireNonNull(boards, "boards");
      Objects.requireNonNull(columns, "columns");
      Objects.requireNonNull(cardTypes, "cardTypes");
      Objects.requireNonNull(bindings, "bindings");
      Objects.requireNonNull(processes, "processes");
    }
  }

  private final Grants grants;
  private final Reads reads;
  private final Clock clock;

  public ActivateBinding(Grants grants, Reads reads, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.reads = Objects.requireNonNull(reads, "reads");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<BoardBindingVersion> execute(Command command) {
    Objects.requireNonNull(command, "command");
    WorkspaceId workspace = command.workspace();
    return grants.in(workspace)
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(reads.boards(), workspace, command.board())
            .flatMap(board -> reads.processes().find(workspace,
                command.terms().process()))
            .map(Optional::ofNullable)
            .flatMap(published -> WriteAttempts.retrying(reads.boards(),
                WriteSubject.ofBoard(workspace, command.board())
                    .within(context),
                () -> attempt(command, published, context), BUSY)));
  }

  private Uni<BoardBindingVersion> attempt(Command command,
      Optional<PublishedVersion> published, CommandContext context) {
    WorkspaceId workspace = command.workspace();
    return BoardLookup.require(reads.boards(), workspace, command.board())
        .flatMap(board -> Uni.combine().all()
            .unis(reads.columns().of(workspace, board.id()),
                reads.cardTypes().of(workspace, board.id()),
                reads.bindings().current(workspace, board.id()),
                removedHead(workspace, board, command.key()),
                claimed(command, published))
            .with((columns, types, current, removed,
                claimed) -> new BindingActivation(board,
                    new BoardColumns(columns), idsOf(types),
                    new BoardBindings(current), published, removed, claimed)))
        .flatMap(activation -> save(activation,
            planned(command, activation, context), context));
  }

  /** O que já tem dono do que o vínculo por evento pede no workspace. */
  private Uni<List<EventStartClaim.Held>> claimed(Command command,
      Optional<PublishedVersion> published) {
    List<EventStartClaim> wanted = BindingActivation.claimsOf(command.board(),
        command.key(), command.terms(), published);
    if (wanted.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    WorkspaceId workspace = command.workspace();
    return reads.bindings().owners(workspace, wanted)
        .flatMap(owners -> Multi.createFrom().iterable(owners).onItem()
            .transformToUniAndConcatenate(owner -> named(workspace, owner))
            .collect().asList());
  }

  private Uni<EventStartClaim.Held> named(WorkspaceId workspace,
      EventStartClaim owner) {
    return reads.boards().find(workspace, owner.board())
        .map(board -> new EventStartClaim.Held(owner,
            board == null ? owner.board().value() : board.name()));
  }

  /** A versão inativa da cabeça da chave, quando o vínculo foi removido. */
  private Uni<Optional<BoardBindingVersion>> removedHead(WorkspaceId workspace,
      Board board, BindingKey key) {
    return reads.bindings().head(workspace, board.id(), key)
        .map(head -> Optional.ofNullable(head)
            .filter(version -> !version.active()));
  }

  private Change<BoardBindingVersion> planned(Command command,
      BindingActivation activation, CommandContext context) {
    Revision current = activation.bindings().find(command.key())
        .map(BoardBindingVersion::revision).orElse(Revision.unsaved());
    if (command.expected().isPresent()) {
      current.requireMatches(command.expected().get(), "O vínculo");
    }
    Board board = activation.board();
    Authorship by = new Authorship(board.workspace(), context.actor(),
        clock.instant());
    return activation.activate(command.key(), command.terms(), by);
  }

  private Uni<BoardBindingVersion> save(BindingActivation activation,
      Change<BoardBindingVersion> change, CommandContext context) {
    BoardBindingVersion next = change.state();
    if (change.isEmpty()) {
      return Uni.createFrom().item(next);
    }
    EventStartClaim.Changes claims = EventStartClaim.Changes
        .between(activation.bindings().find(next.key()), next);
    return WriteAttempts.stale(reads.bindings()
        .activate(activation.board().workspace(), change, claims, context));
  }

  private static Set<CardTypeId> idsOf(List<CardType> types) {
    Set<CardTypeId> ids = new HashSet<>();
    for (CardType type : types) {
      ids.add(type.id());
    }
    return ids;
  }
}
