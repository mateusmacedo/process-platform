package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.CardRunning.SwapRefusal;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.RunSwapAnswers;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Troca a reserva do cartão da execução antiga para a nova, a pedido da
 * migração, e responde sempre com {@code card.run-swapped.v1}, {@code swapped}
 * ou {@code refused} com o motivo. Os marcos da versão de destino são
 * conferidos
 * contra o vínculo fixado na reserva.
 */
public final class SwapCardRun {

  static final String POLICY = "run-swap";
  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo.";
  private static final String SWAPPED = "swapped";
  private static final long FIRST_REVISION = 1;

  /**
   * A causa, a autoria e o contexto de escrita da tentativa, que acompanham
   * cada resposta e cada gravação.
   */
  private record Stamp(Causation cause, Authorship by,
      CommandContext context) {
  }

  /**
   * O pedido de troca e os marcos que a versão de destino exige; a entrega
   * traz a causa e a correlação da resposta.
   */
  public record Command(Delivery delivery, CardRunning.Swap swap,
      List<String> milestoneKeys) {

    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(swap, "swap");
      milestoneKeys = List.copyOf(milestoneKeys);
    }
  }

  private final Cards cards;
  private final Bindings bindings;
  private final RunSwapAnswers answers;
  private final Clock clock;

  public SwapCardRun(Cards cards, Bindings bindings, RunSwapAnswers answers,
      Clock clock) {
    this.cards = Objects.requireNonNull(cards, "cards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.answers = Objects.requireNonNull(answers, "answers");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.delivery()
        .context(POLICY + "#" + command.swap().card().value());
    return WriteAttempts.retrying(cards,
        WriteSubject.ofCard(command.delivery().workspace(),
            command.swap().card()).within(context),
        () -> attempt(command, context), BUSY);
  }

  private Uni<Handling> attempt(Command command, CommandContext context) {
    Delivery delivery = command.delivery();
    CardRunning.Swap swap = command.swap();
    Authorship by = new Authorship(delivery.workspace(), Actor.system(),
        clock.instant());
    Causation cause = new Causation(delivery.eventId().value(),
        delivery.correlationId());
    Stamp stamp = new Stamp(cause, by, context);
    return cards.find(delivery.workspace(), swap.card()).flatMap(card -> {
      if (card == null) {
        return refused(delivery.workspace(), swap, SwapRefusal.CARD_NOT_FOUND,
            new Revision(FIRST_REVISION), Optional.empty(), stamp);
      }
      if (heldBy(card, swap.to())) {
        return repeated(delivery.workspace(), card, swap, stamp);
      }
      if (!heldBy(card, swap.from()) || waitsForRun(card, swap)) {
        return refused(delivery.workspace(), swap,
            SwapRefusal.RESERVATION_NOT_HELD, card.revision(),
            Optional.of(card.board()), stamp);
      }
      return delegatesTo(delivery.workspace(), card, swap).flatMap(
          delegated -> Boolean.TRUE.equals(delegated)
              ? refused(delivery.workspace(), swap,
                  SwapRefusal.DELEGATED_STEP, card.revision(),
                  Optional.of(card.board()), stamp)
              : swapWhenMapped(delivery.workspace(), card, command, stamp));
    });
  }

  private Uni<Handling> swapWhenMapped(WorkspaceId workspace, Card card,
      Command command, Stamp stamp) {
    RunReservation held = card.run().orElseThrow();
    return bindings
        .version(workspace, card.board(), held.binding(),
            held.bindingVersion())
        .flatMap(version -> {
          if (!mapped(version, command.milestoneKeys())) {
            return refused(workspace, command.swap(),
                SwapRefusal.MILESTONES_UNMAPPED, card.revision(),
                Optional.of(card.board()), stamp);
          }
          Uni<Card> write = cards.save(workspace,
              CardRunning.swap(card, command.swap(), stamp.cause(),
                  stamp.by()),
              stamp.context());
          return WriteAttempts.stale(write)
              .replaceWith(Handling.applied(SWAPPED));
        });
  }

  private Uni<Handling> repeated(WorkspaceId workspace, Card card,
      CardRunning.Swap swap, Stamp stamp) {
    return answers
        .answer(workspace,
            CardRunning.swapped(swap, stamp.cause(), stamp.by()),
            card.revision(), Optional.of(card.board()), stamp.context())
        .replaceWith(Handling.applied("already in the new run"));
  }

  private Uni<Handling> refused(WorkspaceId workspace, CardRunning.Swap swap,
      SwapRefusal refusal, Revision revision, Optional<BoardId> board,
      Stamp stamp) {
    return answers
        .answer(workspace,
            CardRunning.refusedSwap(swap, refusal, stamp.cause(), stamp.by()),
            revision, board, stamp.context())
        .replaceWith(Handling.refused(refusal.code()));
  }

  private static boolean heldBy(Card card, RunId run) {
    return card.run().map(reservation -> reservation.run().equals(run))
        .orElse(false);
  }

  private static boolean waitsForRun(Card card, CardRunning.Swap swap) {
    return card.capacityWait()
        .filter(wait -> wait.run().equals(swap.from())).isPresent();
  }

  private Uni<Boolean> delegatesTo(WorkspaceId workspace, Card card,
      CardRunning.Swap swap) {
    return cards.children(workspace, card.id())
        .onItem().transformToMulti(children -> Multi.createFrom()
            .iterable(children))
        .onItem().transformToUniAndConcatenate(child -> cards
            .find(workspace, child).map(Optional::ofNullable))
        .collect().asList()
        .map(children -> children.stream()
            .flatMap(Optional::stream)
            .anyMatch(child -> child.delegation()
                .filter(delegation -> delegation.owner().equals(card.id())
                    && delegation.run().equals(swap.from()))
                .isPresent()));
  }

  private static boolean mapped(BoardBindingVersion version,
      List<String> milestoneKeys) {
    return version != null && milestoneKeys.stream()
        .allMatch(key -> version.terms().columnOf(key).isPresent());
  }
}
