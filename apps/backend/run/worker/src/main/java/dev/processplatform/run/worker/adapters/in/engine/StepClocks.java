package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.TimerCycle;
import io.temporal.workflow.Workflow;

/**
 * Os relógios das etapas do fluxo que esperam o tempo: diz quando cada um
 * vence, registra o que já tinha vencido ao armar e guarda o instante em que
 * armou, para a medida do atraso. Os das bordas são do {@link BoundaryClocks}.
 *
 * <p>
 * WHY: as linhas saem pelo logger do workflow, que cala no replay; elas levam a
 * etapa e o instante, e nunca a expressão do tempo nem o valor dela.
 */
final class StepClocks {

  private static final String CYCLE_OVER = "a última ocorrência já passou";

  private final Logger log;
  private final Map<String, Instant> armed = new HashMap<>();
  private String operation;

  StepClocks(Logger log) {
    this.log = log;
  }

  void identify(RunInput input) {
    operation = input.correlationId();
  }

  /**
   * Quando a etapa vence: pelo tempo da definição de evento dela, contado da
   * chegada, ou, no temporizador sem uma, pela duração ou pela data dele. Sem
   * nenhum dos dois, {@code null}. O marcador só é consultado com a definição.
   */
  static Instant dueAt(RunOpenStep step, BooleanSupplier timersOn) {
    RunTimer timer = step.times().timer();
    return timer != null && timersOn.getAsBoolean()
        ? timer.dueAt(now())
        : EffectViews.timerDueAt(now(), step.times());
  }

  /** O relógio da etapa passou a correr até o instante dado. */
  void arm(RunOpenStep step, Instant dueAt) {
    Instant now = now();
    armed.put(step.token(), now);
    if (isOver(step.times().timer(), now)) {
      noteOver(step);
    } else if (dueAt.isBefore(now)) {
      noteLate(step, dueAt);
    }
  }

  /** O ciclo que já tinha acabado quando a etapa chegou. */
  private static boolean isOver(RunTimer timer, Instant now) {
    if (timer == null || timer.timeCycle() == null) {
      return false;
    }
    Instant start = timer.startedAt() == null ? now : timer.startedAt();
    return TimerCycle.of(timer.timeCycle()).next(start, 0).isEmpty();
  }

  private void noteOver(RunOpenStep step) {
    String run = run();
    log.info("Ciclo da etapa sem ocorrência futura; ela segue agora run={}"
        + " etapa={} ativação={} motivo={} operação={}", run, step.step(),
        step.token(), CYCLE_OVER, operation);
  }

  private void noteLate(RunOpenStep step, Instant dueAt) {
    String run = run();
    log.info("Tempo da etapa já passado ao armar; ela segue agora run={}"
        + " etapa={} ativação={} previsto={} operação={}", run, step.step(),
        step.token(), dueAt, operation);
  }

  /**
   * Avisa da etapa cujo tempo o passo não calculou, que abre para uma pessoa; o
   * da borda tem a linha do {@link BoundaryClocks}.
   *
   * <p>
   * NOTE: a frase do problema pode citar a expressão e os valores, e por isso
   * não vai para a linha.
   */
  void warnNotEvaluated(RunEffect.NodeProblem problem, RunLevel plan) {
    if (!BoundaryClocks.NOT_EVALUATED.equals(problem.code())
        || BoundaryClocks.notEvaluated(problem, plan).isPresent()) {
      return;
    }
    String run = run();
    log.warn("Tempo da etapa não calculado; ela abre para uma pessoa run={}"
        + " etapa={} operação={}", run, problem.step(), operation);
  }

  /**
   * O disparo do relógio da ativação, com os três instantes. NOTE: sem o
   * instante em que armou, que o histórico anterior não levava, o atraso conta
   * do vencimento.
   */
  EffectView.FiringView fired(String token, Instant dueAt) {
    Instant armedAt = armed.getOrDefault(token, dueAt);
    return new EffectView.FiringView(dueAt.toString(), armedAt.toString(),
        now().toString());
  }

  /** A etapa saiu, e o relógio dela não corre mais. */
  void disarm(String token) {
    armed.remove(token);
  }

  /**
   * Quando o relógio da ativação armou, para o histórico seguinte;
   * {@code null} na que não espera o tempo.
   */
  Instant armedAt(String token) {
    return armed.get(token);
  }

  /** Repõe os relógios que vieram do histórico anterior. */
  void restore(List<RunContinuation.Waiting> waiting) {
    for (RunContinuation.Waiting sent : waiting) {
      if (sent.armedAt() != null) {
        armed.put(sent.token(), sent.armedAt());
      }
    }
  }

  private static Instant now() {
    return Instant.ofEpochMilli(Workflow.currentTimeMillis());
  }

  private static String run() {
    return Workflow.getInfo().getWorkflowId();
  }
}
