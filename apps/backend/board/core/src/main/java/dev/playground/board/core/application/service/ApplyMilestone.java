package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardBindingVersion;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMilestones;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.RunId;
import dev.playground.board.core.domain.model.RunReservation;
import dev.playground.board.core.domain.model.WipAdmission;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Bindings;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Aplica o marco que a execução do cartão alcançou ({@code
 * card.milestone-requested.v1}): leva o cartão, com {@code actor}
 * {@code system}, para o fim da coluna que a versão do vínculo fixada na
 * reserva liga ao marco, e grava o {@code card.milestone-applied.v1} na mesma
 * transação, aplicado ou recusado com o código da regra ({@link
 * CardMilestones}). O movimento não reativa o gatilho, porque é de política,
 * e entra acima do limite da coluna, como o painel; a coluna travada e as
 * barreiras da coluna de conclusão recusam. O cartão já na coluna do marco
 * responde aplicado, sem movimento.
 *
 * <p>
 * NOTE: sem resposta, só com o motivo no resultado, ficam o cartão que não
 * existe, a execução que não segura mais o cartão (a reserva só sai com o
 * encerramento dela, então ninguém espera a resposta) e o marco que a versão
 * fixada não conhece, que não tem coluna para o {@code columnId} da resposta.
 */
public final class ApplyMilestone {

  static final String POLICY = "milestone-requested";
  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo.";
  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.COLUMN_LOCKED, BoardError.Code.CARD_BLOCKED);

  /** O marco que a execução pediu para o cartão. */
  public record Command(Delivery delivery, RunId run, CardId card,
      String milestone) {

    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(milestone, "milestone");
    }
  }

  /** O cartão, o quadro e a coluna que a versão fixada liga ao marco. */
  private record Reading(WorkspaceId workspace, Card card, Board board,
      CardMilestones.Target target) {
  }

  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Bindings bindings;
  private final CardMoving moving;
  private final Clock clock;

  public ApplyMilestone(Boards boards, Columns columns, Cards cards,
      Bindings bindings, Clock clock) {
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.delivery().context(POLICY + "#"
        + command.card().value() + "#" + command.milestone());
    return WriteAttempts.retrying(() -> attempt(command, context), BUSY);
  }

  private Uni<Handling> attempt(Command command, CommandContext context) {
    WorkspaceId workspace = command.delivery().workspace();
    return cards.find(workspace, command.card()).flatMap(card -> {
      if (card == null) {
        return ignored("card not found");
      }
      if (!CardMilestones.heldBy(card, command.run())) {
        return ignored("run does not hold the card");
      }
      return boards.find(workspace, card.board()).flatMap(board -> {
        if (board == null) {
          return ignored("board not found");
        }
        return targetOf(workspace, card, command)
            .flatMap(target -> target
                .map(found -> applied(
                    new Reading(workspace, card, board, found), context))
                .orElseGet(() -> ignored("milestone not in the binding")));
      });
    });
  }

  private Uni<Optional<CardMilestones.Target>> targetOf(
      WorkspaceId workspace, Card card, Command command) {
    RunReservation reservation = card.run().orElseThrow();
    return bindings
        .version(workspace, card.board(), reservation.binding(),
            reservation.bindingVersion())
        .map(pinned -> columnOf(pinned, command.milestone())
            .map(column -> new CardMilestones.Target(command.run(),
                command.milestone(), column)));
  }

  private static Optional<ColumnId> columnOf(BoardBindingVersion pinned,
      String milestone) {
    if (pinned == null) {
      return Optional.empty();
    }
    return pinned.terms().columnOf(milestone);
  }

  private Uni<Handling> applied(Reading reading, CommandContext context) {
    Authorship by = new Authorship(reading.workspace(), Actor.system(),
        clock.instant());
    Card card = reading.card();
    CardMilestones.Target target = reading.target();
    if (card.isArchived()) {
      return refused(reading, CardMilestones.CARD_ARCHIVED, context, by);
    }
    return columns.of(reading.workspace(), reading.board().id())
        .map(BoardColumns::new).flatMap(found -> {
          if (found.find(target.column()).isEmpty()) {
            return refused(reading, CardMilestones.COLUMN_REMOVED, context,
                by);
          }
          if (card.isIn(target.column())) {
            return save(reading.workspace(),
                CardMilestones.applied(card, target, by), context)
                .replaceWith(Handling.applied("already in the column"));
          }
          return moved(reading, context);
        });
  }

  private Uni<Handling> moved(Reading reading, CommandContext context) {
    CardMilestones.Target target = reading.target();
    CardMoving.Request toMilestone = new CardMoving.Request(
        reading.workspace(), reading.board(), reading.card(), target.column(),
        Optional.empty(), WipAdmission.BEYOND_LIMIT);
    return moving
        .move(toMilestone, context,
            (move, by) -> move.andThen(
                card -> CardMilestones.applied(card, target, by)))
        .replaceWith(Handling.applied("moved"))
        .onFailure(ApplyMilestone::isRefusal)
        .recoverWithUni(failure -> refused(reading,
            ((BoardError) failure).code().value(), context,
            new Authorship(reading.workspace(), Actor.system(),
                clock.instant())));
  }

  private Uni<Handling> refused(Reading reading, String reason,
      CommandContext context, Authorship by) {
    return save(reading.workspace(),
        CardMilestones.refused(reading.card(), reading.target(), reason, by),
        context).replaceWith(Handling.refused(reason));
  }

  private Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context) {
    return WriteAttempts.stale(cards.save(workspace, change, context));
  }

  private static Uni<Handling> ignored(String reason) {
    return Uni.createFrom().item(Handling.ignored(reason));
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof BoardError error
        && REFUSALS.contains(error.code());
  }
}
