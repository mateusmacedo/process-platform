package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.RunReleased;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardFact.RunSwapped;

/**
 * A execução principal do cartão: uma por vez, reservada pelo {@code board}
 * junto com o pedido de início ao {@code run} ({@code run.start-requested.v1})
 * e liberada quando ela acaba.
 */
public final class CardRunning {

  private CardRunning() {
  }

  /**
   * O pedido de início: a execução, o vínculo na versão em uso, como ela
   * começa e, quando quem inicia é um evento, a ocorrência dele.
   */
  public record Start(RunId run, BoardBindingVersion binding,
      RunTrigger trigger, Optional<EventOccurrence> occurrence) {

    public Start {
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(binding, "binding");
      Objects.requireNonNull(trigger, "trigger");
      Objects.requireNonNull(occurrence, "occurrence");
    }

    /** O início que uma pessoa ou uma automação pede. */
    public Start(RunId run, BoardBindingVersion binding, RunTrigger trigger) {
      this(run, binding, trigger, Optional.empty());
    }

    /** O início que a ocorrência de um evento pede. */
    public static Start byEvent(RunId run, BoardBindingVersion binding,
        EventOccurrence occurrence) {
      return new Start(run, binding, RunTrigger.EVENT,
          Optional.of(occurrence));
    }

    /**
     * O Início do processo por onde a execução começa: o do evento ou o que
     * o vínculo por coluna guarda; nulo quando o processo só tem um.
     */
    RunStartPoint point() {
      if (occurrence.isPresent()) {
        return occurrence.get().start();
      }
      if (binding.trigger() instanceof BindingTrigger.ByColumn byColumn) {
        return byColumn.start().map(RunStartPoint::plain).orElse(null);
      }
      return null;
    }
  }

  /**
   * Reserva a execução e grava o pedido de início. O cartão com outra
   * execução ativa recusa com {@code card_has_active_run}; a reserva que
   * nasceu do mesmo pedido (o mesmo autor e a mesma chave) não muda nada,
   * para a repetição que chega junto da primeira responder com ela.
   */
  public static Change<Card> reserve(Card card, Start start,
      CommandContext context, Authorship by) {
    card.requireLive();
    if (card.run().isPresent()) {
      if (card.run().get().madeBy(context)) {
        return Change.none(card);
      }
      throw BoardError.cardHasActiveRun(Card.THE_CARD + card.title()
          + " já tem uma execução em curso: espere ela acabar ou cancele-a"
          + " antes de iniciar outra.");
    }
    BoardBindingVersion binding = start.binding();
    RunReservation reservation = new RunReservation(start.run(),
        binding.key(), binding.version(), binding.process(), start.trigger(),
        context.actor().value(), context.idempotencyKey(), by.at());
    RunStartRequested requested = new RunStartRequested(
        by.occurrence(card.id().value()), start.run().value(),
        card.id().value(), card.board().value(), binding.key().value(),
        binding.version(), binding.process().processId(),
        binding.process().number(), binding.terms().milestoneKeys(),
        start.trigger().value(),
        card.assignee().map(PersonId::value).orElse(null),
        start.occurrence().map(EventOccurrence::id).orElse(null),
        start.point());
    return Change.of(card.withRun(Optional.of(reservation)), requested);
  }

  /**
   * Libera a reserva quando a execução que acabou ainda é a do cartão. A
   * mensagem de uma execução antiga, a repetida e a do cartão já livre não
   * mudam nada: a reserva de uma execução nova nunca é liberada pela velha.
   */
  public static Change<Card> release(Card card, RunId run, RunCause cause,
      Authorship by) {
    boolean heldByRun = card.run()
        .map(reservation -> reservation.run().equals(run)).orElse(false);
    if (!heldByRun) {
      return Change.none(card);
    }
    return Change.of(card.withRun(Optional.empty()),
        new RunReleased(by.occurrence(card.id().value()), run.value(),
            cause.value()));
  }

  /**
   * O pedido de troca da migração: a reserva do cartão sai da execução
   * {@code from} e vai para {@code to}, que roda a versão {@code process}.
   */
  public record Swap(CardId card, RunId from, RunId to,
      ProcessVersionRef process, String migrationId) {

    public Swap {
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(from, "from");
      Objects.requireNonNull(to, "to");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(migrationId, "migrationId");
    }
  }

  /** O motivo de recusa que o contrato {@code card.run-swapped.v1} aceita. */
  public enum SwapRefusal {
    RESERVATION_NOT_HELD("reservation_not_held"),
    MILESTONES_UNMAPPED("milestones_unmapped"),
    DELEGATED_STEP("delegated_step"),
    CARD_NOT_FOUND("card_not_found");

    private final String code;

    SwapRefusal(String code) {
      this.code = code;
    }

    public String code() {
      return code;
    }
  }

  /**
   * Passa a reserva para a execução nova, com a versão de destino e a revisão
   * de marcos zerada, e responde {@code swapped}. A reserva precisa estar na
   * execução {@code from}; quem chama confere isso antes.
   */
  public static Change<Card> swap(Card card, Swap swap, Causation cause,
      Authorship by) {
    RunReservation held = card.run().orElseThrow();
    RunReservation moved = new RunReservation(swap.to(), held.binding(),
        held.bindingVersion(), swap.process(), held.trigger(),
        held.requestedBy(), held.requestKey(), held.reservedAt());
    return Change.of(card.withRun(Optional.of(moved)),
        swapped(swap, cause, by));
  }

  /**
   * A resposta {@code swapped}, da troca feita ou da repetição de uma troca
   * que já aconteceu; não leva motivo.
   */
  public static CardFact.RunSwapped swapped(Swap swap, Causation cause,
      Authorship by) {
    return answered(swap, RunSwapped.SWAPPED, null, cause, by);
  }

  /** A resposta {@code refused}, que sempre leva o motivo da recusa. */
  public static CardFact.RunSwapped refusedSwap(Swap swap,
      SwapRefusal refusal, Causation cause, Authorship by) {
    Objects.requireNonNull(refusal, "refusal");
    return answered(swap, RunSwapped.REFUSED, refusal.code(), cause, by);
  }

  /** NOTE: {@code refusalCode} é nulo só na resposta {@code swapped}. */
  private static CardFact.RunSwapped answered(Swap swap, String result,
      String refusalCode, Causation cause, Authorship by) {
    return new RunSwapped(by.occurrence(swap.card().value()).causedBy(cause),
        swap.migrationId(), swap.card().value(), swap.from().value(),
        swap.to().value(), result, refusalCode);
  }
}
