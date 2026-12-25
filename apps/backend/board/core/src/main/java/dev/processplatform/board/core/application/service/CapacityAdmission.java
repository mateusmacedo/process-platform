package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/**
 * A admissão das esperas por vaga de uma coluna (ADR 0042): enquanto a coluna
 * tem vaga pelo limite rígido, a espera mais antiga da fila entra, uma por
 * transação, com a condição da revisão da coluna; na disputa pela última
 * vaga, só uma entra. A entrada move o cartão, tira a espera da fila e grava a
 * resposta {@code applied} a cada pedido da espera, junto. O cartão que já
 * está na coluna da espera a encerra do mesmo jeito, sem mover e sem vaga.
 *
 * <p>
 * NOTE: a espera que não pode mais entrar sai da fila com a resposta
 * {@code refused} e o código da regra: a coluna removida, o cartão arquivado,
 * a coluna travada e o cartão barrado na coluna de conclusão; a da execução
 * que já não segura o cartão sai sem resposta, e o item da fila que o cartão
 * não tem mais sai sozinho. A espera é a do cartão, e não a do item da fila,
 * que pode ter menos pedidos. Cada passagem para na coluna cheia, na fila
 * vazia ou depois de {@link #MOST_PER_PASS} esperas.
 */
final class CapacityAdmission {

  static final int MOST_PER_PASS = 10;
  private static final String BUSY = "A coluna ou o cartão receberam outras"
      + " mudanças ao mesmo tempo.";
  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.COLUMN_LOCKED, BoardError.Code.CARD_BLOCKED);

  /** O que a admissão fez com a espera mais antiga da fila. */
  enum Step {
    ADMITTED,
    SETTLED,
    DROPPED,
    FULL,
    EMPTY;

    boolean continues() {
      return this == ADMITTED || this == SETTLED || this == DROPPED;
    }
  }

  /** O que uma passagem pelas filas fez, somado. */
  record Tally(int admitted, int settled, int dropped, int failed) {

    static Tally none() {
      return new Tally(0, 0, 0, 0);
    }

    static Tally failure() {
      return new Tally(0, 0, 0, 1);
    }

    Tally with(Step step) {
      return switch (step) {
        case ADMITTED -> new Tally(admitted + 1, settled, dropped, failed);
        case SETTLED -> new Tally(admitted, settled + 1, dropped, failed);
        case DROPPED -> new Tally(admitted, settled, dropped + 1, failed);
        case FULL, EMPTY -> this;
      };
    }

    Tally plus(Tally other) {
      return new Tally(admitted + other.admitted, settled + other.settled,
          dropped + other.dropped, failed + other.failed);
    }

    boolean isEmpty() {
      return admitted + settled + dropped + failed == 0;
    }
  }

  /** Como a espera encerrada responde ao {@code run}. */
  @FunctionalInterface
  private interface Ending {

    Change<Card> apply(Card card, Authorship by);
  }

  /**
   * A espera mais antiga da fila, a mesma espera como o cartão a tem, o
   * cartão e o quadro e as colunas lidos.
   */
  private record Reading(WorkspaceId workspace, Board board,
      BoardColumns columns, CapacityWait capacityWait, Card card) {
  }

  private final Columns columns;
  private final Cards cards;
  private final CapacityWaits waits;
  private final CardMoving moving;
  private final Clock clock;

  CapacityAdmission(Columns columns, Cards cards, CapacityWaits waits,
      Clock clock) {
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.moving = new CardMoving(columns, cards, clock);
  }

  Uni<Tally> admit(WorkspaceId workspace, Board board, ColumnId column) {
    return next(workspace, board, column, Tally.none(), MOST_PER_PASS);
  }

  private Uni<Tally> next(WorkspaceId workspace, Board board,
      ColumnId column, Tally tally, int remaining) {
    if (remaining == 0) {
      return Uni.createFrom().item(tally);
    }
    return WriteAttempts
        .retrying(cards, WriteSubject.ofBoard(workspace, board.id()),
            () -> oldestOf(workspace, board, column), BUSY)
        .flatMap(step -> {
          if (!step.continues()) {
            return Uni.createFrom().item(tally);
          }
          return next(workspace, board, column, tally.with(step),
              remaining - 1);
        });
  }

  private Uni<Step> oldestOf(WorkspaceId workspace, Board board,
      ColumnId column) {
    return waits.oldest(workspace, board.id(), column).flatMap(oldest -> {
      if (oldest == null) {
        return Uni.createFrom().item(Step.EMPTY);
      }
      return columns.of(workspace, board.id()).map(BoardColumns::new)
          .flatMap(found -> cards.find(workspace, oldest.card())
              .flatMap(card -> entered(workspace, board, found, oldest,
                  card)));
    });
  }

  private Uni<Step> entered(WorkspaceId workspace, Board board,
      BoardColumns found, CapacityWait queued, Card card) {
    Optional<CapacityWait> current = card == null
        ? Optional.empty()
        : card.capacityWait().filter(queued::isSameEntry);
    if (current.isEmpty()) {
      return waits.drop(workspace, board.id(), queued)
          .replaceWith(Step.DROPPED);
    }
    return entered(new Reading(workspace, board, found, current.get(), card));
  }

  private Uni<Step> entered(Reading reading) {
    Card card = reading.card();
    CapacityWait wait = reading.capacityWait();
    Optional<Column> target = reading.columns().find(wait.column());
    if (target.isEmpty()) {
      return refused(reading, CardMilestones.COLUMN_REMOVED);
    }
    if (!CardMilestones.heldBy(card, wait.run())) {
      return ended(reading,
          (settled, by) -> CardCapacityWaits.end(settled,
              CardCapacityWaits.RUN_CLOSED, by))
          .replaceWith(Step.SETTLED);
    }
    if (card.isArchived()) {
      return refused(reading, CardMilestones.CARD_ARCHIVED);
    }
    if (card.isIn(wait.column())) {
      return ended(reading, CardCapacityWaits::admit)
          .replaceWith(Step.ADMITTED);
    }
    if (!target.get().hasRoomUnderStrictLimit()) {
      return Uni.createFrom().item(Step.FULL);
    }
    return moved(reading);
  }

  /**
   * Encerra, como admitida, a espera do cartão que já está na coluna dela,
   * esteja ela na frente da fila ou não, aberta ou vencida; a da execução que
   * já não segura o cartão fica para a admissão.
   */
  Uni<Tally> arrived(WorkspaceId workspace, Card card) {
    Optional<CapacityWait> settles = card.capacityWait()
        .filter(wait -> card.isIn(wait.column()))
        .filter(wait -> CardMilestones.heldBy(card, wait.run()));
    if (settles.isEmpty() || card.isArchived()) {
      return Uni.createFrom().item(Tally.none());
    }
    return settled(workspace, card, settles.get(),
        CardCapacityWaits::admit).replaceWith(
            Tally.none()
                .with(Step.ADMITTED));
  }

  private Uni<Step> moved(Reading reading) {
    CapacityWait wait = reading.capacityWait();
    CardMoving.Request toColumn = new CardMoving.Request(reading.workspace(),
        reading.board(), reading.card(), wait.column(), Optional.empty(),
        WipAdmission.WITHIN_LIMIT);
    CommandContext context = WaitContexts.of(WaitContexts.ADMISSION, wait);
    return moving
        .move(toColumn, context,
            (move, by) -> move
                .andThen(card -> CardCapacityWaits.admit(card, by)),
            (workspace, move, written) -> waits.move(workspace, move,
                Optional.of(wait), written))
        .replaceWith(Step.ADMITTED)
        .onFailure(CapacityAdmission::isWipLimit).recoverWithItem(Step.FULL)
        .onFailure(CapacityAdmission::isRefusal)
        .recoverWithUni(failure -> refused(reading,
            ((BoardError) failure).code().value()));
  }

  private Uni<Step> refused(Reading reading, String reason) {
    return ended(reading,
        (settled, by) -> CardCapacityWaits.refused(settled, reason, by))
        .replaceWith(Step.SETTLED);
  }

  private Uni<Card> ended(Reading reading, Ending ending) {
    return settled(reading.workspace(), reading.card(), reading.capacityWait(),
        ending);
  }

  private Uni<Card> settled(WorkspaceId workspace, Card card,
      CapacityWait wait, Ending ending) {
    Authorship by = new Authorship(workspace, Actor.system(),
        clock.instant());
    CommandContext context = WaitContexts.of(WaitContexts.ADMISSION, wait);
    return WriteAttempts.stale(waits.save(workspace, ending.apply(card, by),
        Optional.of(wait), Optional.empty(), context));
  }

  private static boolean isWipLimit(Throwable failure) {
    return failure instanceof BoardError error
        && error.code() == BoardError.Code.COLUMN_WIP_LIMIT;
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof BoardError error
        && REFUSALS.contains(error.code());
  }
}
