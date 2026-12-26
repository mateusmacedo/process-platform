package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.RunBoundaryTimer;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.Incident;
import io.temporal.workflow.Workflow;

/**
 * Os relógios das bordas por tempo da execução e as bordas armadas que ela
 * projeta. O vencimento é calculado uma vez, quando o relógio arma, e não muda
 * quando a atividade reabre em outra ficha, na pausa nem na reatribuição (ADR
 * 0043); o relógio que saiu do estado do interpretador sai daqui no mesmo
 * passo. A repetição que não se calcula e a que para no limite do histórico
 * abrem um incidente, e a atividade segue.
 *
 * <p>
 * WHY: o instante previsto e o do disparo ficam guardados até a projeção,
 * porque os efeitos de um passo podem esperar o portão da pausa ou a resposta
 * de um marco.
 *
 * <p>
 * WHY: as linhas saem pelo logger do workflow, que cala no replay; elas levam
 * a etapa, a borda e os instantes, e nunca a expressão do tempo nem o valor
 * dela.
 */
final class BoundaryClocks {

  private static final String NOT_EVALUATED = "timer-not-evaluated";
  private static final Set<String> LATE = Set.of(
      RunRefusal.UNKNOWN_TOKEN.code(), RunRefusal.TIMER_NOT_ARMED.code());

  private final Logger log;
  private final Map<Key, Clock> armed = new LinkedHashMap<>();
  private final List<Fired> fired = new ArrayList<>();
  private List<EffectView.ArmedBoundaryView> projected = List.of();
  private boolean cyclesHeld;
  private String operation;

  /** A borda de uma ativação. */
  private record Key(String token, String exception) {

    static Key of(RunBoundaryTimer timer) {
      return new Key(timer.token(), timer.exception());
    }
  }

  /**
   * Um relógio: a etapa, quando vence, quando foi armado e, na borda de ciclo,
   * a ocorrência dele. Só a que não interrompe se repete ({@code repeats}).
   */
  private record Clock(String step, Instant dueAt, Instant armedAt,
      Optional<BoundaryCycle> cycle, boolean repeats) {

    /** Já tinha vencido quando armou. */
    boolean isLate() {
      return dueAt.isBefore(armedAt);
    }
  }

  /** O relógio que venceu e o instante em que a borda disparou. */
  private record Fired(Key key, Clock clock, Instant at) {
  }

  /** O relógio que vence primeiro, como o interpretador o conhece. */
  private record Nearest(RunBoundaryTimer timer, Instant dueAt) {
  }

  BoundaryClocks(Logger log) {
    this.log = log;
  }

  void identify(RunInput input) {
    operation = input.correlationId();
  }

  /**
   * Acompanha o passo aceito: arma, leva para a ficha nova, registra o disparo
   * e desarma o que saiu. O marcador só é consultado quando há o que armar.
   *
   * <p>
   * WHY: devolve o estado do passo com o começo da contagem dos relógios, que é
   * o mesmo instante em que eles armaram aqui: sem ele, cada ocorrência de um
   * ciclo contaria do disparo da anterior e acumularia o atraso.
   */
  RunState follow(InterpreterResult.Accepted step, RunLevel plan,
      BooleanSupplier timersOn) {
    Instant now = now();
    for (RunEffect effect : step.effects()) {
      if (effect instanceof RunEffect.BoundaryTimerArmed one
          && timersOn.getAsBoolean()) {
        arm(one, plan, now);
      } else if (effect instanceof RunEffect.BoundaryTimerCarried one) {
        carry(one);
      } else if (effect instanceof RunEffect.BoundaryTriggered one) {
        fire(one, now);
      } else if (effect instanceof RunEffect.NodeProblem problem) {
        warnNotEvaluated(problem, plan);
      }
    }
    disarmGone(step.state(), now);
    return step.state().clocksStartedAt(now);
  }

  private void arm(RunEffect.BoundaryTimerArmed one, RunLevel plan,
      Instant now) {
    Key key = new Key(one.token(), one.exception());
    boolean repeats = plan.stepAt(one.step()).stream()
        .flatMap(step -> step.boundaries().stream())
        .anyMatch(boundary -> boundary.id().equals(one.exception())
            && isCycle(boundary) && !boundary.interrupting());
    Clock clock = new Clock(one.step(), one.timer().dueAt(now), now,
        BoundaryCycle.of(one.timer(), now), repeats);
    if (clock.isLate() && !firedLate(key)) {
      noteLate(key, clock);
    }
    armed.put(key, clock);
  }

  /**
   * Se o último disparo da borda já foi de um relógio vencido ao armar.
   *
   * <p>
   * WHY: o worker que ficou parado volta com várias ocorrências do ciclo
   * vencidas, e cada uma arma e dispara em seguida; a primeira já disse quantas
   * são.
   */
  private boolean firedLate(Key key) {
    boolean late = false;
    for (Fired firing : fired) {
      if (firing.key().equals(key)) {
        late = firing.clock().isLate();
      }
    }
    return late;
  }

  private void noteLate(Key key, Clock clock) {
    String run = run();
    if (clock.cycle().isEmpty()) {
      log.info("Tempo da borda já passado ao armar; ela dispara agora run={}"
          + " etapa={} ativação={} borda={} previsto={} operação={}", run,
          clock.step(), key.token(), key.exception(), clock.dueAt(), operation);
      return;
    }
    BoundaryCycle cycle = clock.cycle().orElseThrow();
    int overdue = cycle.overdue(clock.armedAt());
    log.info("Ocorrências da borda vencidas ao armar; elas disparam agora, em"
        + " ordem run={} etapa={} ativação={} borda={} ocorrência={}"
        + " vencidas={} previsto={} operação={}", run, clock.step(),
        key.token(), key.exception(), cycle.occurrence(), overdue,
        clock.dueAt(), operation);
  }

  private void carry(RunEffect.BoundaryTimerCarried one) {
    Clock clock = armed
        .remove(new Key(one.previousToken(), one.exception()));
    if (clock != null) {
      armed.put(new Key(one.token(), one.exception()), clock);
    }
  }

  private void fire(RunEffect.BoundaryTriggered one, Instant now) {
    Key key = new Key(one.token(), one.exception());
    Clock clock = armed.remove(key);
    if (clock != null) {
      fired.add(new Fired(key, clock, now));
    }
  }

  /**
   * Tira os relógios que o interpretador não tem mais; o que já tinha vencido
   * perdeu a vez para o passo que tirou a atividade.
   */
  private void disarmGone(RunState state, Instant now) {
    Set<Key> held = new HashSet<>();
    for (RunBoundaryTimer timer : state.boundaryTimers()) {
      held.add(Key.of(timer));
    }
    for (Map.Entry<Key, Clock> entry : List.copyOf(armed.entrySet())) {
      Key key = entry.getKey();
      if (!held.contains(key)) {
        Clock clock = armed.remove(key);
        if (!clock.dueAt().isAfter(now)) {
          tooLate(clock.step(), key.token(), key.exception());
        }
      }
    }
  }

  private void tooLate(String step, String token, String exception) {
    String run = run();
    log.info("Tempo da borda venceu depois de a atividade sair; nada muda"
        + " run={} etapa={} ativação={} borda={} operação={}", run, step, token,
        exception, operation);
  }

  private static boolean isCycle(RunStep.Boundary boundary) {
    return boundary.clock() != null && boundary.clock().timeCycle() != null;
  }

  /**
   * A borda cujo tempo o passo não calculou; vazia nos outros problemas.
   *
   * <p>
   * NOTE: a frase do problema leva o motivo, que pode citar a expressão e os
   * valores; por isso só a borda dela, achada pelo nome, sai daqui.
   */
  private static Optional<RunStep.Boundary> notEvaluated(
      RunEffect.NodeProblem problem, RunLevel plan) {
    if (!NOT_EVALUATED.equals(problem.code())) {
      return Optional.empty();
    }
    return plan.stepAt(problem.step()).stream()
        .flatMap(step -> step.boundaries().stream())
        .filter(boundary -> problem.message()
            .contains("\"" + boundary.name() + "\""))
        .findFirst();
  }

  /**
   * Avisa da data ou da duração que não se calculou; a repetição para num
   * incidente ({@link #stopped}), que tem a linha dele.
   */
  private void warnNotEvaluated(RunEffect.NodeProblem problem, RunLevel plan) {
    notEvaluated(problem, plan).filter(boundary -> !isCycle(boundary))
        .ifPresent(boundary -> {
          String run = run();
          log.warn("Tempo da borda não calculado; ela não arma e a atividade"
              + " segue run={} etapa={} borda={} operação={}", run,
              problem.step(), boundary.id(), operation);
        });
  }

  /**
   * A repetição que não se calculou vira um incidente na atividade dela, que
   * segue aberta; nos outros problemas, nada. {@code open} são as etapas
   * abertas na hora de projetar, em que a atividade já pode ter saído.
   */
  List<EffectView> stopped(RunEffect.NodeProblem problem, RunLevel plan,
      List<RunOpenStep> open, Incidents incidents) {
    Optional<RunStep.Boundary> repeating = notEvaluated(problem, plan)
        .filter(BoundaryClocks::isCycle);
    if (repeating.isEmpty()) {
      return List.of();
    }
    RunStep.Boundary boundary = repeating.get();
    String run = run();
    Optional<RunOpenStep> activity = activityAt(problem.step(), open);
    if (activity.isEmpty()) {
      log.info("Repetição da borda não calculada numa atividade que já saiu;"
          + " nada muda run={} etapa={} borda={} operação={}", run,
          problem.step(), boundary.id(), operation);
      return List.of();
    }
    EffectView.IncidentOpened incident = incidents.openOnClock(
        Incident.Cause.TIMER_NOT_EVALUATED, activity.get(),
        "A repetição do tempo da borda \"" + boundary.name()
            + "\" não pôde ser calculada: confira no processo se ela está em"
            + " ISO 8601, acontece ao menos uma vez e tem intervalo de pelo"
            + " menos 1 minuto. A atividade segue sem essa borda.");
    Incidents.about(incident.incident(), incident.activation(),
        () -> log.warn("Repetição da borda não calculada; ela para num"
            + " incidente e a atividade segue run={} etapa={} ativação={}"
            + " borda={} origem={} operação={}", run, incident.step(),
            incident.activation(), boundary.id(), incident.cause(),
            operation));
    return List.of(incident);
  }

  private static Optional<RunOpenStep> activityAt(String step,
      List<RunOpenStep> open) {
    return open.stream().filter(one -> one.step().equals(step)).findFirst();
  }

  /**
   * Para as repetições das bordas, porque o histórico está perto do limite e
   * algo impede o recomeço dele, e abre um incidente na atividade da que
   * venceria primeiro; com um já aberto, ou sem repetição armada, nada. O prazo
   * da etapa e a borda que interrompe seguem valendo.
   */
  List<EffectView> holdCycles(String obstacle, RunState state,
      List<RunOpenStep> open, Incidents incidents) {
    cyclesHeld = true;
    Optional<Nearest> next = nearestIn(state, Clock::repeats);
    Optional<RunOpenStep> activity = next
        .flatMap(found -> activityAt(found.timer().step(), open));
    if (incidents.onHistoryLimit() != null || activity.isEmpty()) {
      return List.of();
    }
    EffectView.IncidentOpened incident = incidents.openOnClock(
        Incident.Cause.HISTORY_LIMIT, activity.get(),
        "O histórico da execução no motor está perto do limite e não pode"
            + " recomeçar agora: " + obstacle + ". Até lá, as bordas que se"
            + " repetem ficam paradas; os prazos e as bordas que interrompem"
            + " seguem valendo. A repetição volta sozinha quando o histórico"
            + " recomeçar, e tentar de novo confere isso na hora.");
    String run = run();
    long events = Workflow.getInfo().getHistoryLength();
    String exception = next.orElseThrow().timer().exception();
    Incidents.about(incident.incident(), incident.activation(),
        () -> log.warn("Histórico perto do limite; as bordas que se repetem"
            + " param num incidente run={} etapa={} ativação={} borda={}"
            + " origem={} impedimento={} eventos={} operação={}", run,
            incident.step(), incident.activation(), exception,
            incident.cause(), obstacle, events, operation));
    return List.of(incident);
  }

  /**
   * Se uma borda vence antes do prazo da etapa, que falta ({@code null}) quando
   * nenhuma tem prazo.
   *
   * <p>
   * INVARIANT: no mesmo instante, a borda vence antes do prazo, que tiraria a
   * atividade e o relógio dela; entre bordas, vale a ordem do estado do
   * interpretador, que o replay repete.
   */
  boolean expireBefore(RunState state, Instant stepDue) {
    Instant due = nearestDue(state);
    return due != null && (stepDue == null || !due.isAfter(stepDue));
  }

  /** Quando vence a borda mais próxima, ou {@code null} sem nenhuma armada. */
  Instant nearestDue(RunState state) {
    return nearestIn(state).map(Nearest::dueAt).orElse(null);
  }

  /** O vencimento da borda mais próxima, para o interpretador. */
  RunEvent.DeadlineReached expiry(RunState state) {
    RunBoundaryTimer timer = nearestIn(state).orElseThrow().timer();
    return new RunEvent.DeadlineReached(timer.step(), timer.token(),
        timer.exception());
  }

  private Optional<Nearest> nearestIn(RunState state) {
    return nearestIn(state, this::running);
  }

  private boolean running(Clock clock) {
    return !cyclesHeld || !clock.repeats();
  }

  private Optional<Nearest> nearestIn(RunState state,
      Predicate<Clock> running) {
    Nearest nearest = null;
    for (RunBoundaryTimer timer : state.boundaryTimers()) {
      Clock clock = armed.get(Key.of(timer));
      if (clock != null && running.test(clock) && (nearest == null
          || clock.dueAt().isBefore(nearest.dueAt()))) {
        nearest = new Nearest(timer, clock.dueAt());
      }
    }
    return Optional.ofNullable(nearest);
  }

  /**
   * O interpretador recusou o vencimento: o relógio sai, para o laço não tentar
   * de novo sem fim. A atividade que já saiu é o esperado de uma corrida; o
   * resto avisa.
   */
  void refuse(RunEvent.DeadlineReached expiry, RunRefusal refusal) {
    armed.remove(new Key(expiry.token(), expiry.exception()));
    if (LATE.contains(refusal.code())) {
      tooLate(expiry.step(), expiry.token(), expiry.exception());
      return;
    }
    String run = run();
    log.warn("Tempo da borda recusado pelo interpretador; ela não dispara"
        + " run={} etapa={} ativação={} borda={} gatilho={} motivo={}"
        + " operação={}", run, expiry.step(), expiry.token(),
        expiry.exception(), EventDefinition.Type.TIMER.value(), refusal.code(),
        operation);
  }

  /** O disparo da borda por tempo, com os instantes guardados no passo dele. */
  List<EffectView> reported(RunEffect.BoundaryTriggered one) {
    Key key = new Key(one.token(), one.exception());
    for (Fired firing : fired) {
      if (firing.key().equals(key)) {
        fired.remove(firing);
        return List.of(viewOf(one, firing));
      }
    }
    return List.of();
  }

  private static EffectView viewOf(RunEffect.BoundaryTriggered one,
      Fired firing) {
    return new EffectView.BoundaryTriggered(one.step(),
        EffectViews.nameOr(one.name(), one.step()), one.exception(),
        one.exceptionName(), one.trigger().value(), one.interrupting(),
        firing.clock().dueAt().toString(), firing.clock().armedAt().toString(),
        firing.at().toString(), one.cancelledItems(), one.occurrence());
  }

  /**
   * Junta aos efeitos as bordas armadas no estado, quando elas mudaram desde a
   * última projeção; o marcador só é consultado nesse caso.
   */
  List<EffectView> withArmed(List<EffectView> effects, RunLevel plan,
      RunState state, BooleanSupplier boundariesOn) {
    List<EffectView.ArmedBoundaryView> listening = armedIn(plan, state);
    if (listening.equals(projected) || !boundariesOn.getAsBoolean()) {
      return effects;
    }
    projected = listening;
    List<EffectView> views = new ArrayList<>(effects);
    views.add(new EffectView.BoundariesArmed(listening));
    return views;
  }

  /**
   * NOTE: o "para cada" é uma atividade só, e as bordas dele escutam pela ficha
   * do item aberto mais antigo, a mesma que o interpretador dá ao relógio.
   */
  private List<EffectView.ArmedBoundaryView> armedIn(RunLevel plan,
      RunState state) {
    List<EffectView.ArmedBoundaryView> listening = new ArrayList<>();
    Set<String> collected = new HashSet<>();
    for (RunToken token : state.tokens()) {
      boolean listens = isActive(token)
          && (!state.collections().containsKey(token.ref())
              || collected.add(token.ref()));
      if (listens) {
        plan.stepAt(token.ref())
            .ifPresent(step -> listening.addAll(armedOn(step, token)));
      }
    }
    return listening;
  }

  private static boolean isActive(RunToken token) {
    return token.state() == RunToken.State.PENDING
        || token.state() == RunToken.State.SCOPE;
  }

  /** As bordas da atividade; a de tempo só enquanto o relógio dela corre. */
  private List<EffectView.ArmedBoundaryView> armedOn(RunStep step,
      RunToken token) {
    String activation = token.state() == RunToken.State.SCOPE
        ? null
        : token.id();
    List<EffectView.ArmedBoundaryView> views = new ArrayList<>();
    for (RunStep.Boundary boundary : step.boundaries()) {
      Clock clock = armed.get(new Key(token.id(), boundary.id()));
      if (clock != null || !boundary.hasClock()) {
        views.add(new EffectView.ArmedBoundaryView(token.ref(), activation,
            boundary.id(), boundary.name(), triggerOf(boundary),
            boundary.interrupting(),
            clock == null ? null : clock.dueAt().toString(),
            clock == null ? null : cycleOf(clock)));
      }
    }
    return views;
  }

  /**
   * Os relógios armados, na ordem, para o histórico seguinte: o vencimento vai
   * como instante, e a contagem não recomeça.
   */
  List<RunContinuation.ArmedClock> carried() {
    List<RunContinuation.ArmedClock> carried = new ArrayList<>();
    armed.forEach((key, clock) -> carried.add(new RunContinuation.ArmedClock(
        key.token(), key.exception(), clock.step(), clock.dueAt(),
        clock.armedAt(), cycleOf(clock), clock.repeats())));
    return carried;
  }

  /**
   * Repõe os relógios que vieram do histórico anterior. NOTE: as bordas armadas
   * contam como projetadas, porque a projeção delas já saiu lá.
   */
  void restore(List<RunContinuation.ArmedClock> carried, RunLevel plan,
      RunState state) {
    for (RunContinuation.ArmedClock clock : carried) {
      armed.put(new Key(clock.token(), clock.exception()),
          new Clock(clock.step(), clock.dueAt(), clock.armedAt(),
              Optional.ofNullable(clock.cycle()).map(BoundaryCycleView::cycle),
              clock.repeats()));
    }
    projected = armedIn(plan, state);
  }

  private static BoundaryCycleView cycleOf(Clock clock) {
    return clock.cycle().map(BoundaryCycleView::of).orElse(null);
  }

  private static String triggerOf(RunStep.Boundary boundary) {
    if (boundary.hasClock()) {
      return EventDefinition.Type.TIMER.value();
    }
    if (!boundary.messageCatches().isEmpty()) {
      return EventDefinition.Type.MESSAGE.value();
    }
    if (!boundary.signalCatches().isEmpty()) {
      return EventDefinition.Type.SIGNAL.value();
    }
    if (!boundary.escalationCatches().isEmpty()) {
      return EventDefinition.Type.ESCALATION.value();
    }
    return EventDefinition.Type.ERROR.value();
  }

  private static Instant now() {
    return Instant.ofEpochMilli(Workflow.currentTimeMillis());
  }

  private static String run() {
    return Workflow.getInfo().getWorkflowId();
  }
}
