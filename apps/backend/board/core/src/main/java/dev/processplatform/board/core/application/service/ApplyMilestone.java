package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/**
 * Aplica o marco que a execução do cartão alcançou ({@code
 * card.milestone-requested.v1}): leva o cartão, com {@code actor}
 * {@code system}, para o fim da coluna que a versão do vínculo fixada na
 * reserva liga ao marco, e grava o {@code card.milestone-applied.v1} na mesma
 * transação, aplicado ou recusado com o código da regra ({@link
 * CardMilestones}). O movimento não reativa o gatilho, porque é de política;
 * a coluna travada e as barreiras da coluna de conclusão recusam. O cartão já
 * na coluna do marco responde aplicado, sem movimento.
 *
 * <p>
 * Na coluna cheia pelo limite rígido, o vínculo decide (ADR 0042): o que passa
 * do limite entra acima dele, como o painel, e o que espera a vaga põe o
 * cartão na fila da coluna, sem resposta, que sai quando ele entrar
 * ({@link AdmitCapacityWaits}). A fila não vazia também faz esperar, para a
 * mais antiga entrar primeiro, e a espera é gravada na condição de a coluna
 * lida não ter mudado.
 *
 * <p>
 * NOTE: sem resposta, só com o motivo no resultado, ficam o cartão que não
 * existe, a execução que não segura mais o cartão (a reserva só sai com o
 * encerramento dela, então ninguém espera a resposta), o marco que a versão
 * fixada não conhece, que não tem coluna para o {@code columnId} da resposta,
 * e o pedido que o cartão já espera. Com uma espera aberta, o pedido da mesma
 * coluna entra nela e responde com ela; com a espera vencida da mesma
 * execução, o pedido a recoloca no fim da fila, com prazo novo, e entra nela;
 * o de outra coluna a substitui, e cada
 * pedido dela responde recusado com {@code milestone_superseded} (ou
 * aplicado, quando o cartão já está na coluna dela), antes do pedido novo.
 * O pedido de revisão da execução ({@code aggregateVersion}) mais velha que a
 * do último pedido que o cartão respondeu chegou fora de ordem: responde
 * recusado com {@code milestone_superseded}, sem movimento; a revisão mais
 * nova, mesmo com lacuna, aplica.
 */
public final class ApplyMilestone {

  static final String POLICY = "milestone-requested";
  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo.";
  private static final String FILLED = "A coluna do marco encheu durante o"
      + " movimento.";
  private static final String ALREADY_IN = "already in the column";
  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.COLUMN_LOCKED, BoardError.Code.CARD_BLOCKED);

  /**
   * O marco que a execução pediu para o cartão, com a revisão da execução que
   * o pediu ({@code aggregateVersion} da mensagem; zero quando desconhecida).
   */
  public record Command(Delivery delivery, RunId run, CardId card,
      String milestone, long runVersion) {

    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(milestone, "milestone");
      if (runVersion < 0) {
        throw new IllegalArgumentException(
            "a revisão da execução não pode ser negativa: " + runVersion);
      }
    }

    /** O pedido sem a revisão da execução, que nunca chega fora de ordem. */
    public Command(Delivery delivery, RunId run, CardId card,
        String milestone) {
      this(delivery, run, card, milestone, 0);
    }
  }

  /** A coluna que a versão fixada liga ao marco e se ela espera a vaga. */
  private record Pinned(CardMilestones.Target target, boolean waits) {
  }

  /** O pedido, o cartão, o quadro e o que a versão fixada diz do marco. */
  private record Reading(Command command, Card card, Board board,
      Pinned pinned) {

    WorkspaceId workspace() {
      return command.delivery().workspace();
    }

    CardMilestones.Target target() {
      return pinned.target();
    }

    CardMilestones.Request request() {
      return new CardMilestones.Request(command.milestone(),
          command.delivery().eventId(), command.delivery().correlationId());
    }

    Causation cause() {
      return request().cause();
    }
  }

  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Bindings bindings;
  private final CapacityWaits waits;
  private final Duration waitTimeout;
  private final CardMoving moving;
  private final Clock clock;

  public ApplyMilestone(Boards boards, Columns columns, Cards cards,
      Bindings bindings, CapacityWaits waits, Duration waitTimeout,
      Clock clock) {
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.waitTimeout = Objects.requireNonNull(waitTimeout, "waitTimeout");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.delivery().context(POLICY + "#"
        + command.card().value() + "#" + command.milestone());
    return WriteAttempts.retrying(cards,
        WriteSubject.ofCard(command.delivery().workspace(), command.card())
            .within(context),
        () -> attempt(command, context), BUSY);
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
      if (waitsFor(card, command)) {
        return ignored("already waiting for a slot");
      }
      return boards.find(workspace, card.board()).flatMap(board -> {
        if (board == null) {
          return ignored("board not found");
        }
        return pinnedOf(workspace, card, command)
            .flatMap(pinned -> pinned
                .map(found -> applied(
                    new Reading(command, card, board, found), context))
                .orElseGet(() -> ignored("milestone not in the binding")));
      });
    });
  }

  private static boolean waitsFor(Card card, Command command) {
    return card.capacityWait()
        .filter(wait -> wait.answers(command.delivery().eventId()))
        .isPresent();
  }

  private Uni<Optional<Pinned>> pinnedOf(WorkspaceId workspace, Card card,
      Command command) {
    RunReservation reservation = card.run().orElseThrow();
    return bindings
        .version(workspace, card.board(), reservation.binding(),
            reservation.bindingVersion())
        .map(pinned -> Optional.ofNullable(pinned)
            .flatMap(version -> pinnedTo(version, command)));
  }

  private static Optional<Pinned> pinnedTo(BoardBindingVersion version,
      Command command) {
    return version.terms().columnOf(command.milestone())
        .map(column -> new Pinned(new CardMilestones.Target(command.run(),
            command.milestone(), column),
            version.terms().waitsAtCapacity()));
  }

  private Uni<Handling> applied(Reading reading, CommandContext context) {
    Authorship by = authorship(reading);
    Card card = reading.card();
    CardMilestones.Target target = reading.target();
    if (CardMilestones.answeredAfter(card, reading.command().runVersion())) {
      return superseded(reading, context, by);
    }
    if (card.isArchived()) {
      return refused(reading, CardMilestones.CARD_ARCHIVED, context, by);
    }
    if (waitsInTheSameColumn(reading)) {
      return joined(reading, context, by);
    }
    return columns.of(reading.workspace(), reading.board().id())
        .map(BoardColumns::new).flatMap(found -> {
          Optional<Column> column = found.find(target.column());
          if (column.isEmpty()) {
            return refused(reading, CardMilestones.COLUMN_REMOVED, context,
                by);
          }
          if (card.isIn(target.column())) {
            Change<Card> answered = openWaitEnded(card, card, by)
                .andThen(settled -> CardMilestones.applied(settled, target,
                    reading.cause(), by));
            return save(reading, answered, Optional.empty(), context)
                .replaceWith(Handling.applied(ALREADY_IN));
          }
          if (queues(reading, column.get(), found)) {
            return enteredOrQueued(reading, column.get(), context, by);
          }
          return moved(reading, reading.pinned().waits()
              ? WipAdmission.WITHIN_LIMIT
              : WipAdmission.BEYOND_LIMIT, context);
        });
  }

  private static boolean waitsInTheSameColumn(Reading reading) {
    ColumnId target = reading.target().column();
    return reading.card().capacityWait()
        .filter(wait -> wait.column().equals(target)).isPresent();
  }

  /**
   * O pedido para a coluna da espera aberta entra nela e responde com ela; o
   * cartão que já está na coluna encerra a espera, e todos respondem
   * aplicados, o novo por último.
   */
  private Uni<Handling> joined(Reading reading, CommandContext context,
      Authorship by) {
    Card card = reading.card();
    CardMilestones.Target target = reading.target();
    if (card.isIn(target.column())) {
      Change<Card> answered = CardCapacityWaits.admit(card, by)
          .andThen(settled -> CardMilestones.applied(settled, target,
              reading.cause(), by));
      return save(reading, answered, Optional.empty(), context)
          .replaceWith(Handling.applied(ALREADY_IN));
    }
    if (expiredWaitOfTheRun(reading)) {
      return requeued(reading, context, by);
    }
    Change<Card> waiting = CardCapacityWaits.join(card, reading.request(),
        by);
    return save(reading, waiting, Optional.empty(), context)
        .replaceWith(Handling.applied("joined the wait for a slot"));
  }

  private static boolean expiredWaitOfTheRun(Reading reading) {
    RunId run = reading.command().run();
    return reading.card().capacityWait()
        .filter(wait -> wait.isExpiredOf(run)).isPresent();
  }

  /**
   * O pedido da execução da espera vencida a recoloca no fim da fila, com
   * prazo novo, e entra nela: é o {@code retry} do incidente (ADR 0043).
   */
  private Uni<Handling> requeued(Reading reading, CommandContext context,
      Authorship by) {
    Change<Card> requeued = CardCapacityWaits.requeueWith(reading.card(),
        reading.request(), waitTimeout, by);
    return save(reading, requeued, Optional.empty(), context)
        .replaceWith(Handling.applied("requeued the expired wait for a slot"));
  }

  /**
   * Diz se o marco pode ter de esperar: o vínculo espera a vaga, a coluna do
   * marco tem limite rígido e nenhuma das duas colunas está travada (a
   * travada recusa antes, no movimento).
   */
  private static boolean queues(Reading reading, Column target,
      BoardColumns found) {
    Column source = found.require(reading.card().column());
    return reading.pinned().waits() && target.hasStrictLimit()
        && !target.locked() && !source.locked();
  }

  private Uni<Handling> enteredOrQueued(Reading reading, Column target,
      CommandContext context, Authorship by) {
    return waits.oldest(reading.workspace(), reading.board().id(), target.id())
        .flatMap(oldest -> {
          if (oldest != null || !target.hasRoomUnderStrictLimit()) {
            return queued(reading, target, context, by);
          }
          return moved(reading, WipAdmission.WITHIN_LIMIT, context);
        });
  }

  private Uni<Handling> queued(Reading reading, Column target,
      CommandContext context, Authorship by) {
    Card card = reading.card();
    Change<Card> waiting = openWaitEnded(card, card, by)
        .andThen(settled -> CardCapacityWaits.start(settled, reading.target(),
            reading.command().delivery().eventId(),
            reading.command().delivery().correlationId(), waitTimeout, by));
    return save(reading, waiting, Optional.of(target), context)
        .replaceWith(Handling.applied("waiting for a slot in the column"));
  }

  private Uni<Handling> moved(Reading reading, WipAdmission admission,
      CommandContext context) {
    CardMilestones.Target target = reading.target();
    CardMoving.Request toMilestone = new CardMoving.Request(
        reading.workspace(), reading.board(), reading.card(), target.column(),
        Optional.empty(), admission);
    Optional<CapacityWait> left = reading.card().capacityWait();
    CardMoving.Writer writer = left.isEmpty()
        ? cards::move
        : (workspace, move, written) -> waits.move(workspace, move, left,
            written);
    Uni<Handling> entered = moving
        .move(toMilestone, context,
            (move, by) -> move
                .andThen(card -> openWaitEnded(reading.card(), card, by)
                    .andThen(settled -> CardMilestones.applied(settled,
                        target, reading.cause(), by))
                    .andThen(answered -> CardMilestones.noted(answered,
                        reading.command().runVersion()))),
            writer)
        .replaceWith(Handling.applied("moved"));
    return WriteAttempts
        .stale(entered.onFailure(ApplyMilestone::isWipLimit)
            .transform(full -> BoardError.preconditionFailed(FILLED)))
        .onFailure(ApplyMilestone::isRefusal)
        .recoverWithUni(failure -> refused(reading,
            ((BoardError) failure).code().value(), context,
            authorship(reading)));
  }

  /**
   * WHY: o pedido mais velho que a resposta que o cartão já deu chegou fora de
   * ordem; ele responde superado, sem mover o cartão nem mexer na espera do
   * pedido mais novo, para a execução não ficar parada no marco dele.
   */
  private Uni<Handling> superseded(Reading reading, CommandContext context,
      Authorship by) {
    Change<Card> answered = CardMilestones.refused(reading.card(),
        reading.target(), CardMilestones.SUPERSEDED, reading.cause(), by);
    return save(reading, answered, Optional.empty(), context)
        .replaceWith(Handling.refused(CardMilestones.SUPERSEDED));
  }

  private Uni<Handling> refused(Reading reading, String reason,
      CommandContext context, Authorship by) {
    Card card = reading.card();
    Change<Card> answered = openWaitEnded(card, card, by)
        .andThen(settled -> CardMilestones.refused(settled, reading.target(),
            reason, reading.cause(), by));
    return save(reading, answered, Optional.empty(), context)
        .replaceWith(Handling.refused(reason));
  }

  /**
   * A espera aberta de outra coluna acaba antes do pedido novo, decidida pelo
   * cartão lido ({@code read}) e aplicada ao atual: aplicada, quando o cartão
   * já estava na coluna dela, ou substituída; sem espera, nada muda.
   */
  private static Change<Card> openWaitEnded(Card read, Card current,
      Authorship by) {
    Optional<CapacityWait> open = read.capacityWait();
    if (open.isEmpty()) {
      return Change.none(current);
    }
    if (read.isIn(open.get().column())) {
      return CardCapacityWaits.admit(current, by);
    }
    return CardCapacityWaits.supersede(current, by);
  }

  /**
   * Grava o cartão; com a espera lida ou com a nova, pela porta das filas,
   * que mexe na fila da coluna na mesma transação.
   */
  private Uni<Card> save(Reading reading, Change<Card> change,
      Optional<Column> guard, CommandContext context) {
    Change<Card> noted = change.andThen(card -> CardMilestones.noted(card,
        reading.command().runVersion()));
    Optional<CapacityWait> left = reading.card().capacityWait();
    boolean queued = left.isPresent()
        || noted.state().capacityWait().isPresent();
    Uni<Card> write = queued
        ? waits.save(reading.workspace(), noted, left, guard, context)
        : cards.save(reading.workspace(), noted, context);
    return WriteAttempts.stale(write);
  }

  private Authorship authorship(Reading reading) {
    return new Authorship(reading.workspace(), Actor.system(),
        clock.instant());
  }

  private static Uni<Handling> ignored(String reason) {
    return Uni.createFrom().item(Handling.ignored(reason));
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
