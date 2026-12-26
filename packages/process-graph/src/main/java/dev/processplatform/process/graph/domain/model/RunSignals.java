package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;

/**
 * Os acontecimentos que não vêm de uma pessoa, traduzidos nas ações que o
 * motor do navegador deixava para ela: o resultado da atividade conclui; o
 * prazo vencido conclui o temporizador, expira a espera, a tarefa humana e a
 * aprovação, ou aciona a exceção por tempo; a mensagem e o tempo que a espera
 * por evento aguarda seguem pelo evento recebido.
 */
final class RunSignals {

  private static final Map<String, Integer> MINUTES_BY_UNIT = Map.of(
      "minutes", 1, "hours", 60, "days", 1440, "weeks", 10080);

  private RunSignals() {
  }

  static InterpreterResult activityResult(RunTarget target,
      Map<String, Object> values) {
    if (!target.step().isActivity()) {
      return refused(RunRefusal.NOT_AN_ACTIVITY);
    }
    return RunActions.complete(target, values, null,
        RunEffect.ResolvedBy.ACTIVITY);
  }

  /**
   * Sem a exceção escolhida, vale o prazo da própria etapa (o do
   * temporizador, o tempo ou o prazo da espera por evento, ou o de atendimento)
   * ou, sem ele, a exceção por tempo que vence primeiro.
   *
   * <p>
   * WHY: quando o relógio da borda dispara sozinho, cada borda armada vence com
   * o nome dela, e o vencimento sem borda é só o da etapa.
   */
  static InterpreterResult deadline(RunTarget target, String boundaryId) {
    RunStep step = target.step();
    boolean clocked = target.plan().semantics().boundaryTimersFire();
    if (boundaryId != null) {
      return clocked
          ? RunBoundaries.expire(target, boundaryId)
          : raiseByTime(target, step.boundary(boundaryId));
    }
    if (RunStepClocks.leftToPerson(step, target.state(), target.token())) {
      return refused(RunRefusal.STEP_TIMER_NOT_ARMED);
    }
    if (step.kind() == NodeKind.TIMER) {
      return RunActions.complete(target, Map.of(), null,
          RunEffect.ResolvedBy.DEADLINE);
    }
    if (step.flowEvent().timed()) {
      return receive(target, RunEffect.ResolvedBy.DEADLINE);
    }
    if (step.expiresByDeadline()) {
      return RunActions.expire(target);
    }
    RunStep.Boundary first = clocked ? null : firstToExpire(step);
    if (first == null) {
      return refused(RunRefusal.NO_DEADLINE);
    }
    return RunActions.raise(target, first.id(), null);
  }

  /** A resolução direta, sem o nome da mensagem, da espera por evento. */
  static InterpreterResult messageReceived(RunTarget target) {
    RunStep step = target.step();
    if (step.kind() != NodeKind.WAIT_EVENT || step.flowEvent().timed()) {
      return refused(RunRefusal.NO_MESSAGE);
    }
    return receive(target, RunEffect.ResolvedBy.MESSAGE);
  }

  /** O que a espera por evento aguardava aconteceu: a mensagem ou o tempo. */
  private static InterpreterResult receive(RunTarget target,
      RunEffect.ResolvedBy by) {
    return RunActions.choose(target, List.of(Ports.RECEIVED), Map.of(), null,
        by);
  }

  private static InterpreterResult raiseByTime(RunTarget target,
      RunStep.Boundary boundary) {
    if (boundary == null) {
      return refused(RunRefusal.UNKNOWN_EVENT);
    }
    if (!boundary.byTime()) {
      return refused(RunRefusal.NOT_BY_TIME);
    }
    return RunActions.raise(target, boundary.id(), null);
  }

  /** A exceção por tempo de menor prazo; no empate, a primeira do desenho. */
  private static RunStep.Boundary firstToExpire(RunStep step) {
    RunStep.Boundary first = null;
    double shortest = Double.MAX_VALUE;
    for (RunStep.Boundary boundary : step.boundaries()) {
      Duration timeout = boundary.timeout();
      if (timeout == null) {
        continue;
      }
      double minutes = timeout.amount() * MINUTES_BY_UNIT.get(timeout.unit());
      if (minutes < shortest) {
        shortest = minutes;
        first = boundary;
      }
    }
    return first;
  }

  private static InterpreterResult refused(RunRefusal refusal) {
    return new InterpreterResult.Refused(refusal);
  }
}
