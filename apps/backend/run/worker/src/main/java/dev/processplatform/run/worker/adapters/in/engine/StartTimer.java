package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.TimerEnd;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.InitialVersioningBehavior;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.ContinueAsNewOptions;
import io.temporal.workflow.Workflow;

/**
 * O agendamento de um Início por tempo: espera o instante de cada ocorrência,
 * dispara e recomeça o histórico para a seguinte. Acaba com a data ocorrida, o
 * ciclo esgotado ou o vínculo trocado, removido ou sem workspace.
 *
 * <p>
 * WHY: um histórico por ocorrência, para o ciclo sem fim não chegar ao limite do
 * Temporal e para a ocorrência seguinte ir à versão corrente do worker; preso à
 * primeira ({@code PINNED}, ADR 0029), ela não poderia sair do ar.
 *
 * <p>
 * INVARIANT: os sinais só entram na fila, e quem os aplica é o método principal,
 * entre um passo e outro. Nada aqui lê relógio nem faz I/O fora da atividade.
 */
public class StartTimer implements TimerStartWorkflow {

  /** WHY: sem teto de tentativas, a ocorrência espera o serviço voltar. */
  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
      .setStartToCloseTimeout(Duration.ofSeconds(30))
      .setRetryOptions(RetryOptions.newBuilder()
          .setMaximumInterval(Duration.ofMinutes(1)).build())
      .build();

  private static final ContinueAsNewOptions NEXT = ContinueAsNewOptions
      .newBuilder()
      .setInitialVersioningBehavior(InitialVersioningBehavior.AUTO_UPGRADE)
      .build();

  private final TimerStartActivities activities = Workflow
      .newActivityStub(TimerStartActivities.class, ACTIVITY);
  private final TimerStartReport report = new TimerStartReport();
  private final Deque<Runnable> requests = new ArrayDeque<>();
  private TimerStartInput timer;
  private TimerStartClosing closing;

  @Override
  public void rearm(TimerStartInput input) {
    requests.add(() -> replace(input));
  }

  @Override
  public void close(TimerStartClosing request) {
    requests.add(() -> end(request));
  }

  @Override
  public void schedule(TimerStartInput input) {
    timer = input;
    settle();
    while (closing == null) {
      timer.next().ifPresentOrElse(this::awaitAndFire,
          () -> end(TimerEnd.EXHAUSTED));
      settle();
    }
    report.ended(timer, closing.reason());
  }

  /** Aplica, na ordem, os pedidos que chegaram. */
  private void settle() {
    while (!requests.isEmpty()) {
      requests.remove().run();
    }
  }

  private void replace(TimerStartInput newer) {
    if (newer.bindingVersion() <= timer.bindingVersion()) {
      return;
    }
    timer = timer.replacedBy(newer);
    if (closing != null && closing.bindingVersion() < newer.bindingVersion()) {
      closing = null;
    }
  }

  private void end(TimerStartClosing request) {
    if (request.bindingVersion() >= timer.bindingVersion()) {
      closing = request;
    }
  }

  private void end(TimerEnd reason) {
    end(new TimerStartClosing(timer.bindingVersion(), reason.value()));
  }

  private void awaitAndFire(Instant at) {
    tellOverdue();
    if (reached(at)) {
      fire(at);
    }
  }

  /**
   * WHY: a ocorrência única que atrasou tem o atraso na linha dela; o aviso é
   * das que se acumularam, uma vez por acúmulo, e não a cada disparo dele.
   */
  private void tellOverdue() {
    if (timer.occurrences() < timer.told()) {
      return;
    }
    StartClock.Overdue overdue = timer.clock().overdueAt(now(),
        timer.occurrences());
    if (overdue.count() > 1) {
      report.overdue(timer, overdue);
      timer = timer.toldUntil(timer.occurrences() + overdue.count());
    }
  }

  /** Espera o instante; falso quando um pedido chegou antes dele. */
  private boolean reached(Instant at) {
    Duration left = Duration.between(now(), at);
    return !left.isPositive()
        || !Workflow.await(left, () -> !requests.isEmpty());
  }

  private void fire(Instant at) {
    TimerStartInput fired = timer;
    Duration delay = Duration.between(fired.lateFrom(at), now());
    TimerStartOutcome outcome = activities.fireStart(fired.firingAt(at));
    if (outcome.lacksSubscription()) {
      settle();
      endUnlessReplaced(fired);
      return;
    }
    report.occurred(fired, at, outcome, delay);
    timer = fired.fired();
    settle();
    renew();
  }

  /** O vínculo não tem mais o Início, e nenhuma versão nova o armou de novo. */
  private void endUnlessReplaced(TimerStartInput fired) {
    if (closing == null && timer.bindingVersion() == fired.bindingVersion()) {
      end(TimerEnd.REPLACED);
    }
  }

  private void renew() {
    if (closing == null && timer.next().isPresent()) {
      Workflow.continueAsNew(NEXT, timer);
    }
  }

  private static Instant now() {
    return Instant.ofEpochMilli(Workflow.currentTimeMillis());
  }
}
