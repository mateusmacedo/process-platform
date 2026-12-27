package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import dev.processplatform.run.core.application.service.FireTimerStart;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import jakarta.inject.Singleton;

/**
 * A atividade que faz ocorrer um Início por tempo, no trace da própria rodada:
 * grava a ocorrência e pede o cartão ao quadro. Quem registra o resultado é o
 * workflow, uma vez, com o que ela devolve.
 *
 * <p>
 * NOTE: {@code Singleton}, e não um bean de escopo normal, para o Temporal ler
 * a interface de atividade na própria classe.
 */
@Singleton
public class TimerStartFirings implements TimerStartActivities {

  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(25);

  private final FireTimerStart fireTimerStart;

  public TimerStartFirings(FireTimerStart fireTimerStart) {
    this.fireTimerStart = fireTimerStart;
  }

  @Override
  public TimerStartOutcome fireStart(TimerStartInput input) {
    return ScheduledRound.traced(TimerStartWorkflow.ROUND,
        () -> outcomeOf(input));
  }

  /** NOTE: sem ocorrência seguinte não há o que disparar. */
  private TimerStartOutcome outcomeOf(TimerStartInput input) {
    return input.next().flatMap(at -> fired(input, at))
        .map(TimerStartOutcome::of)
        .orElseGet(TimerStartOutcome::unsubscribed);
  }

  private Optional<StartFiring> fired(TimerStartInput input, Instant at) {
    return fireTimerStart.execute(new FireTimerStart.Command(
        new WorkspaceId(input.workspaceId()), new BoardId(input.boardId()),
        input.bindingKey(), input.nodeId(), input.clock(),
        input.occurrences(), at)).await().atMost(CALL_TIMEOUT);
  }
}
