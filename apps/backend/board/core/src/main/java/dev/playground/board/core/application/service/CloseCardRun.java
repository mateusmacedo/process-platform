package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.CapacityWait;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardCapacityWaits;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardRunning;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.RunCause;
import dev.playground.board.core.domain.model.RunId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CapacityWaits;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Encerra no cartão a execução que acabou ({@code run.closed.v1}): libera a
 * reserva só se o {@code runId} ainda for o do cartão ({@link
 * CardRunning#release}) e, com a regra {@code processEndMovesCard} ligada e a
 * execução concluída (qualquer desfecho, como o painel), leva o cartão para o
 * fim da coluna de conclusão na mesma transação, como política: com as
 * barreiras, a coluna travada e o limite. A recusa do movimento não segura a
 * reserva, que é liberada sozinha. A espera por vaga da execução, aberta ou
 * vencida, acaba junto, sem resposta, e sai da fila da coluna (ADR 0042).
 */
public final class CloseCardRun {

  static final String POLICY = "run-closed";
  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo.";
  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.CARD_BLOCKED, BoardError.Code.COLUMN_WIP_LIMIT,
      BoardError.Code.COLUMN_LOCKED);

  /** A execução encerrada, o cartão dela e como ela terminou. */
  public record Command(Delivery delivery, RunId run, CardId card,
      RunCause cause) {

    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(cause, "cause");
    }
  }

  private final Boards boards;
  private final Cards cards;
  private final CapacityWaits waits;
  private final CardMoving moving;
  private final Clock clock;

  public CloseCardRun(Boards boards, Columns columns, Cards cards,
      CapacityWaits waits, Clock clock) {
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.delivery()
        .context(POLICY + "#" + command.card().value());
    return WriteAttempts.retrying(() -> attempt(command, context), BUSY);
  }

  private Uni<Handling> attempt(Command command, CommandContext context) {
    WorkspaceId workspace = command.delivery().workspace();
    Authorship by = new Authorship(workspace, Actor.system(),
        clock.instant());
    return cards.find(workspace, command.card()).flatMap(card -> {
      if (card == null) {
        return ignored("card not found");
      }
      if (!CardRunning.release(card, command.run(), command.cause(), by)
          .isEmpty()) {
        Change<Card> released = waitEnded(card, command.run(), by)
            .andThen(ended -> CardRunning.release(ended, command.run(),
                command.cause(), by));
        return boards.find(workspace, card.board())
            .flatMap(board -> closed(workspace, board, card, released,
                command, context));
      }
      return ignored("run does not hold the card");
    });
  }

  /** O cartão sem a espera por vaga da execução encerrada, quando há. */
  private static Change<Card> waitEnded(Card card, RunId run,
      Authorship by) {
    boolean waitsForRun = card.capacityWait()
        .filter(wait -> wait.run().equals(run)).isPresent();
    if (!waitsForRun) {
      return Change.none(card);
    }
    return CardCapacityWaits.end(card, CardCapacityWaits.RUN_CLOSED, by);
  }

  private Uni<Handling> closed(WorkspaceId workspace, Board board, Card read,
      Change<Card> released, Command command, CommandContext context) {
    Optional<ColumnId> done = endColumn(board, released.state(),
        command.cause());
    Optional<CapacityWait> left = read.capacityWait();
    if (done.isEmpty()) {
      return releasedOnly(workspace, released, left, context, "released");
    }
    CardMoving.Request toDone = new CardMoving.Request(workspace, board,
        released.state(), done.get(), Optional.empty());
    CardMoving.Writer writer = left.isEmpty()
        ? cards::move
        : (where, move, moveContext) -> waits.move(where, move, left,
            moveContext);
    return moving
        .move(toDone, context,
            (move, by) -> move
                .andThen(card -> new Change<>(card, released.facts())),
            writer)
        .replaceWith(Handling.applied("released and moved to done"))
        .onFailure(CloseCardRun::isRefusal)
        .recoverWithUni(failure -> releasedOnly(workspace, released, left,
            context, "released; move refused with "
                + ((BoardError) failure).code().value()));
  }

  /**
   * A coluna de conclusão, quando o fim do processo leva o cartão para lá:
   * regra ligada, execução concluída, cartão nas colunas e fora dela.
   */
  private static Optional<ColumnId> endColumn(Board board, Card card,
      RunCause cause) {
    boolean moves = board != null
        && board.rules().isOn(BoardRule.PROCESS_END_MOVES_CARD)
        && cause == RunCause.COMPLETED && !card.isArchived();
    if (!moves) {
      return Optional.empty();
    }
    return board.doneColumn().filter(done -> !card.isIn(done));
  }

  private Uni<Handling> releasedOnly(WorkspaceId workspace,
      Change<Card> released, Optional<CapacityWait> left,
      CommandContext context, String detail) {
    Uni<Card> write = left.isEmpty()
        ? cards.save(workspace, released, context)
        : waits.save(workspace, released, left, Optional.empty(), context);
    return WriteAttempts.stale(write).replaceWith(Handling.applied(detail));
  }

  private static Uni<Handling> ignored(String reason) {
    return Uni.createFrom().item(Handling.ignored(reason));
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof BoardError error
        && REFUSALS.contains(error.code());
  }
}
