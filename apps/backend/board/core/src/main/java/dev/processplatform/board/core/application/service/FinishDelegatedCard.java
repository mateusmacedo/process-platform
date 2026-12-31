package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.TaskAction;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/**
 * Reage à decisão de uma tarefa delegada ({@code task.decided.v1}): o filho
 * perde o elo com a etapa e, ao concluir ou escolher, vai junto para a
 * conclusão, como política; sem movimento (exceção acionada, recusa, já na
 * conclusão), grava só o elo desfeito. A exceção não interruptiva deixa a
 * etapa aberta, e o filho segue com o elo.
 */
public final class FinishDelegatedCard {

  static final String POLICY = "delegated-step-decided";
  private static final String BUSY = "O cartão filho ou as colunas receberam"
      + " outras mudanças ao mesmo tempo.";
  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.CARD_BLOCKED, BoardError.Code.COLUMN_WIP_LIMIT,
      BoardError.Code.COLUMN_LOCKED);

  /**
   * A tarefa decidida, o que a pessoa fez nela e, na exceção acionada, se ela
   * encerra a etapa.
   */
  public record Command(Delivery delivery, TaskId task, TaskAction action,
      boolean interrupting) {

    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(action, "action");
    }

    public Command(Delivery delivery, TaskId task, TaskAction action) {
      this(delivery, task, action, true);
    }

    boolean keepsTheStepOpen() {
      return action == TaskAction.RAISE && !interrupting;
    }
  }

  private final Boards boards;
  private final Cards cards;
  private final Clock clock;
  private final CardMoving moving;

  public FinishDelegatedCard(Boards boards, Columns columns, Cards cards,
      Clock clock) {
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    if (command.keepsTheStepOpen()) {
      return ignored("non-interrupting exception keeps the step open");
    }
    CommandContext context = command.delivery()
        .context(POLICY + "#" + command.task().value());
    return WriteAttempts.retrying(cards,
        WriteSubject.ofTask(command.delivery().workspace(), command.task())
            .within(context),
        () -> attempt(command, context), BUSY);
  }

  private Uni<Handling> attempt(Command command, CommandContext context) {
    WorkspaceId workspace = command.delivery().workspace();
    return cards.delegatedTo(workspace, command.task()).flatMap(holder -> {
      if (holder == null) {
        return ignored("task was not delegated");
      }
      return cards.find(workspace, holder).flatMap(child -> {
        if (!CardDelegating.awaitsDecision(child, command.task())) {
          return ignored("child no longer executes the task");
        }
        Authorship by = new Authorship(workspace, Actor.system(),
            clock.instant());
        Change<Card> released = CardDelegating.release(child, command.task(),
            command.action(), by);
        return boards.find(workspace, child.board())
            .flatMap(board -> finished(new Decided(workspace, board,
                released, command.action()), context));
      });
    });
  }

  private Uni<Handling> finished(Decided decided, CommandContext context) {
    Optional<ColumnId> done = decided.doneColumn();
    if (done.isEmpty()) {
      return releasedOnly(decided, context, "link released");
    }
    Change<Card> released = decided.released();
    CardMoving.Request toDone = new CardMoving.Request(decided.workspace(),
        decided.board(), released.state(), done.get(), Optional.empty());
    return moving
        .move(toDone, context,
            (move, by) -> move
                .andThen(card -> new Change<>(card, released.facts())))
        .replaceWith(Handling.applied("moved to done and link released"))
        .onFailure(FinishDelegatedCard::isRefusal)
        .recoverWithUni(failure -> releasedOnly(decided, context,
            "link released; move refused with "
                + ((BoardError) failure).code().value()));
  }

  private Uni<Handling> releasedOnly(Decided decided, CommandContext context,
      String detail) {
    return WriteAttempts
        .stale(cards.save(decided.workspace(), decided.released(), context))
        .replaceWith(Handling.applied(detail));
  }

  private static Uni<Handling> ignored(String reason) {
    return Uni.createFrom().item(Handling.ignored(reason));
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof BoardError error
        && REFUSALS.contains(error.code());
  }

  /** O filho já sem o elo, o quadro dele e a ação da decisão. */
  private record Decided(WorkspaceId workspace, Board board,
      Change<Card> released, TaskAction action) {

    /**
     * A coluna de conclusão para onde a decisão leva o filho: só quando a
     * ação termina o trabalho, o quadro existe e o filho está fora dela.
     */
    Optional<ColumnId> doneColumn() {
      if (!action.finishesWork() || board == null) {
        return Optional.empty();
      }
      Card child = released.state();
      return board.doneColumn().filter(column -> !child.isIn(column));
    }
  }
}
