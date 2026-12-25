package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.RunCause;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * Encerra no cartão a execução que acabou ({@code run.closed.v1}): libera a
 * reserva só se o {@code runId} ainda for o do cartão ({@link
 * CardRunning#release}). A espera por vaga da execução, aberta ou vencida,
 * acaba junto, sem resposta, e sai da fila da coluna (ADR 0042). Levar o cartão
 * para a coluna de conclusão no fim do processo é um modelo de automação
 * (ADR 0047), e não mais uma regra deste caso de uso.
 */
public final class CloseCardRun {

  static final String POLICY = "run-closed";
  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo.";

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

  private final Cards cards;
  private final CapacityWaits waits;
  private final Clock clock;

  public CloseCardRun(Cards cards, CapacityWaits waits, Clock clock) {
    this.cards = Objects.requireNonNull(cards, "cards");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.delivery()
        .context(POLICY + "#" + command.card().value());
    return WriteAttempts.retrying(cards,
        WriteSubject.ofCard(command.delivery().workspace(), command.card())
            .within(context),
        () -> attempt(command, context), BUSY);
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
        return closed(workspace, card, released, context);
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

  private Uni<Handling> closed(WorkspaceId workspace, Card read,
      Change<Card> released, CommandContext context) {
    return releasedOnly(workspace, released, read.capacityWait(), context,
        "released");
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
}
