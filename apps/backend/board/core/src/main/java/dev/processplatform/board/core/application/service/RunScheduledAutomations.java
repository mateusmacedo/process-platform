package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * Dispara as agendas vencidas do quadro (ADR 0047). Para cada agenda vencida:
 * relê a automação (desligada ou removida não dispara), lê até 50 cartões da
 * coluna de origem, avança o próximo disparo (só quem ganha a escrita
 * condicional segue) e roda as ações em cada cartão, como evento sintético.
 *
 * <p>
 * WHY: o cartão excedente a 50 fica de fora deste disparo e aparece no
 * seguinte, quando os primeiros já saíram da coluna ou já têm execução
 * gravada. O resultado diz se a leitura foi truncada.
 */
public final class RunScheduledAutomations {

  /** O teto de cartões por disparo (ADR 0047). */
  public static final int CARDS_PER_RUN = 50;

  /** O que aconteceu com uma agenda vencida nesta varredura. */
  public enum Outcome {
    /** Ganhou o avanço e rodou nos cartões lidos. */
    RAN,
    /** Desligada ou removida entre a leitura e o disparo. */
    DISABLED,
    /** Outra tentativa avançou a agenda antes; esta não fez nada. */
    LOST_RACE,
    /** O quadro sumiu; a agenda fica para a próxima varredura. */
    BOARD_MISSING,
    /** Uma leitura falhou; a agenda não avançou e a próxima varredura tenta. */
    FAILED,
    /** O workspace foi excluído; a agenda não avançou. */
    WORKSPACE_DELETED
  }

  /**
   * O resultado de um cartão: a execução gravada agora, ou vazio quando a
   * execução desse instante já existia, ou a falha que não virou execução.
   */
  public record CardRun(CardId card, Optional<AutomationExecution> execution,
      Optional<String> failure) {
  }

  /**
   * O resultado de um disparo. {@code truncated} indica que a coluna tinha
   * mais cartões que o teto, e {@code cardsRead} conta os que couberam na
   * leitura, até o teto.
   */
  public record ScheduleRun(AutomationId automation, Instant scheduledAt,
      Outcome outcome, int cardsRead,
      boolean truncated, List<CardRun> cards, Optional<String> failure,
      Optional<WorkspaceId> closed,
      Optional<WorkspaceStatusUnanswered> unanswered) {

    public ScheduleRun(AutomationId automation, Instant scheduledAt,
        Outcome outcome, int cardsRead, boolean truncated, List<CardRun> cards,
        Optional<String> failure) {
      this(automation, scheduledAt, outcome, cardsRead, truncated, cards,
          failure, Optional.empty(), Optional.empty());
    }
  }

  /** O resumo da varredura, um resultado por agenda vencida. */
  public record Report(List<ScheduleRun> runs) {
  }

  private final Boards boards;
  private final Cards cards;
  private final Automations automations;
  private final RunAutomations runs;
  private final Clock clock;
  private final DeletedWorkspaces deletedWorkspaces;

  public RunScheduledAutomations(Boards boards, Cards cards,
      Automations automations, RunAutomations runs, Clock clock) {
    this(boards, cards, automations, runs, clock,
        DeletedWorkspaces.none());
  }

  public RunScheduledAutomations(Boards boards, Cards cards,
      Automations automations, RunAutomations runs, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.automations = Objects.requireNonNull(automations, "automations");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Roda as agendas vencidas, até {@code limit} por varredura. */
  public Uni<Report> execute(int limit) {
    Instant now = clock.instant();
    return automations.dueSchedules(now, limit)
        .flatMap(due -> RunAutomations.inOrder(due,
            schedule -> runDue(schedule, now)))
        .map(Report::new);
  }

  private Uni<ScheduleRun> runDue(ScheduledAutomation due, Instant now) {
    return deletedWorkspaces.contains(due.workspace())
        .flatMap(deleted -> deleted.booleanValue()
            ? Uni.createFrom().item(closed(due))
            : runLive(due, now))
        .onFailure().recoverWithItem(failure -> failed(due, failure));
  }

  private Uni<ScheduleRun> runLive(ScheduledAutomation due, Instant now) {
    return automations.find(due.workspace(), due.board(), due.id())
        .flatMap(automation -> {
          Optional<AutomationTrigger.Schedule> schedule = scheduleOf(
              automation);
          if (schedule.isEmpty()) {
            return Uni.createFrom().item(stopped(due, Outcome.DISABLED));
          }
          return boards.find(due.workspace(), due.board())
              .flatMap(board -> {
                if (board == null) {
                  return Uni.createFrom()
                      .item(stopped(due, Outcome.BOARD_MISSING));
                }
                return readCards(due, board, schedule.get())
                    .flatMap(found -> advance(due, now, automation, board,
                        schedule.get(), found));
              });
        });
  }

  private static Optional<AutomationTrigger.Schedule> scheduleOf(
      Automation automation) {
    if (automation == null || !automation.definition().enabled()) {
      return Optional.empty();
    }
    if (automation.definition()
        .trigger() instanceof AutomationTrigger.Schedule schedule) {
      return Optional.of(schedule);
    }
    return Optional.empty();
  }

  private Uni<Cards.Results> readCards(ScheduledAutomation due, Board board,
      AutomationTrigger.Schedule schedule) {
    return cards.list(due.workspace(), new Cards.Listing(board.id(),
        schedule.sourceColumn(),
        CardSearch.of(null, board.codePrefix()), null, CARDS_PER_RUN + 1));
  }

  private Uni<ScheduleRun> advance(ScheduledAutomation due, Instant now,
      Automation automation, Board board, AutomationTrigger.Schedule schedule,
      Cards.Results found) {
    Instant next = schedule.nextFireAfter(due.nextFireAt(), now);
    return automations.advanceSchedule(due, next).flatMap(won -> {
      if (!won.booleanValue()) {
        return Uni.createFrom().item(stopped(due, Outcome.LOST_RACE));
      }
      return runCards(due, automation, board, found.cards())
          .map(cardRuns -> ran(due, found.cards(), cardRuns));
    });
  }

  private Uni<List<CardRun>> runCards(ScheduledAutomation due,
      Automation automation, Board board, List<Card> found) {
    List<Card> batch = found.subList(0, Math.min(found.size(), CARDS_PER_RUN));
    return RunAutomations.inOrder(batch,
        card -> runCard(due, automation, board, card));
  }

  private Uni<CardRun> runCard(ScheduledAutomation due, Automation automation,
      Board board, Card card) {
    return runs.runScheduled(due.workspace(), board, automation, card,
        due.nextFireAt())
        .map(execution -> new CardRun(card.id(), execution, Optional.empty()))
        .onFailure().recoverWithItem(failure -> new CardRun(card.id(),
            Optional.empty(), Optional.of(messageOf(failure))));
  }

  private static ScheduleRun ran(ScheduledAutomation due, List<Card> found,
      List<CardRun> cardRuns) {
    return new ScheduleRun(due.id(), due.nextFireAt(), Outcome.RAN,
        Math.min(found.size(), CARDS_PER_RUN), found.size() > CARDS_PER_RUN,
        cardRuns, Optional.empty());
  }

  private static ScheduleRun stopped(ScheduledAutomation due, Outcome outcome) {
    return new ScheduleRun(due.id(), due.nextFireAt(), outcome, 0, false,
        List.of(), Optional.empty());
  }

  private static ScheduleRun closed(ScheduledAutomation due) {
    return new ScheduleRun(due.id(), due.nextFireAt(),
        Outcome.WORKSPACE_DELETED, 0, false, List.of(), Optional.empty(),
        Optional.of(due.workspace()), Optional.empty());
  }

  private static ScheduleRun failed(ScheduledAutomation due,
      Throwable failure) {
    return new ScheduleRun(due.id(), due.nextFireAt(), Outcome.FAILED, 0,
        false, List.of(), Optional.of(messageOf(failure)), Optional.empty(),
        unansweredBy(failure));
  }

  private static Optional<WorkspaceStatusUnanswered> unansweredBy(
      Throwable failure) {
    return failure instanceof WorkspaceStatusUnanswered unanswered
        ? Optional.of(unanswered)
        : Optional.empty();
  }

  private static String messageOf(Throwable failure) {
    return Optional.ofNullable(failure.getMessage())
        .orElse(failure.getClass().getSimpleName());
  }
}
