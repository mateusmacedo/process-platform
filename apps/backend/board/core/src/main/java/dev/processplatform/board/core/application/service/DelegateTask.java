package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Delega a etapa de uma tarefa aberta do processo do cartão a um cartão filho
 * novo, que a executa: o filho nasce no fim da coluna do dono, com o nome da
 * etapa, ligado à tarefa ({@link CardDelegating}). Com o modelo de automação
 * {@code childInherits} ligado no quadro, o filho recebe depois o responsável
 * e as etiquetas do dono, pelo próprio evento de criação. Pede
 * {@code boards:update}, porque cria um cartão, e {@code tasks:complete},
 * porque entrega a decisão a outro cartão. A tarefa é consultada no
 * {@code task} uma vez por pedido, com a credencial de quem pede; a coluna
 * travada recusa com {@code column_locked}, como na criação.
 *
 * <p>
 * NOTE: duas delegações da mesma tarefa ao mesmo tempo disputam o índice da
 * tarefa na transação da criação; a que perde lê de novo e recebe
 * {@code task_delegated} ({@link WriteAttempts}).
 */
public final class DelegateTask {

  public static final Set<BoardPermission> REQUIRED = Collections
      .unmodifiableSet(EnumSet.of(BoardPermission.UPDATE,
          BoardPermission.COMPLETE_TASKS));

  private static final String BUSY = "O cartão, o quadro ou a coluna"
      + " receberam outras mudanças ao mesmo tempo. Tente delegar de novo.";
  private static final String NOT_FOUND = "Tarefa não encontrada neste"
      + " cartão";

  /** A tarefa do processo do cartão dono que vai para um cartão filho. */
  public record Command(WorkspaceId workspace, CardId owner, TaskId task,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(owner, "owner");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Tasks tasks;
  private final Supplier<CardId> ids;
  private final Clock clock;

  public DelegateTask(Grants grants, Boards boards, Columns columns,
      Cards cards, Tasks tasks, Supplier<CardId> ids, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CardId child = ids.get();
    return grants.in(command.workspace())
        .invoke(granted -> REQUIRED.forEach(granted::require))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> taskOf(command)
            .flatMap(task -> WriteAttempts.retrying(cards,
                WriteSubject.ofCard(command.workspace(), command.owner())
                    .within(context),
                () -> attempt(command, task, child, context), BUSY)));
  }

  private Uni<ProcessTask> taskOf(Command command) {
    return tasks.find(command.workspace(), command.task()).onItem().ifNull()
        .failWith(() -> BoardError.notFound(NOT_FOUND));
  }

  private Uni<CardView> attempt(Command command, ProcessTask task,
      CardId child, CommandContext context) {
    WorkspaceId workspace = command.workspace();
    Authorship by = new Authorship(workspace, context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, workspace, command.owner())
        .invoke(owner -> CardDelegating.requireDelegable(task, owner))
        .flatMap(owner -> claimOf(workspace, task.id())
            .flatMap(claim -> BoardLookup
                .require(boards, workspace, owner.board())
                .flatMap(board -> columns.of(workspace, board.id())
                    .map(found -> born(new Birth(board,
                        new BoardColumns(found), owner, task, child, claim),
                        by)))))
        .flatMap(creation -> WriteAttempts
            .stale(cards.create(creation, context))
            .map(card -> CardView.of(card, creation.board())));
  }

  /**
   * O índice da tarefa: livre quando ela nunca foi delegada ou quando o
   * filho do índice já não a executa; ocupado, {@code task_delegated}.
   */
  private Uni<Cards.DelegationClaim> claimOf(WorkspaceId workspace,
      TaskId task) {
    return cards.delegatedTo(workspace, task).flatMap(holder -> {
      if (holder == null) {
        return Uni.createFrom()
            .item(new Cards.DelegationClaim(task, Optional.empty()));
      }
      return cards.find(workspace, holder).map(read -> {
        CardDelegating.requireFree(task, read);
        return new Cards.DelegationClaim(task, Optional.of(holder));
      });
    });
  }

  private static Cards.NewCard born(Birth birth, Authorship by) {
    Card owner = birth.owner();
    Cards.NewCard created = CardBirth.of(birth.board(), birth.columns(),
        new CardBirth.Request(birth.child(), owner.column(),
            CardDelegating.titleOf(birth.task()), "",
            Optional.of(Change.none(owner))),
        by);
    Change<Card> delegated = CardDelegating.delegate(created.card(),
        birth.task(), by);
    return new Cards.NewCard(created.board(), created.column(), delegated,
        created.parent(), Optional.of(birth.claim()));
  }

  /** O que a criação do filho precisa, lido numa tentativa. */
  private record Birth(Board board, BoardColumns columns, Card owner,
      ProcessTask task, CardId child, Cards.DelegationClaim claim) {
  }
}
