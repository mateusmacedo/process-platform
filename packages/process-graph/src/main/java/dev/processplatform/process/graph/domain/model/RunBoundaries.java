package dev.processplatform.process.graph.domain.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * As bordas que a pessoa ou o relógio aciona, na semântica em que interromper
 * tira a atividade inteira: a ficha, o que está dentro dela, todos os itens do
 * "para cada" e a execução filha que a etapa espera. Sem interromper, a
 * atividade fica e um caminho a mais se abre.
 */
final class RunBoundaries {

  private RunBoundaries() {
  }

  /**
   * A pessoa registra a borda de erro ou de escalação, com ou sem definição
   * ({@link RunStep.Boundary#raisedByPerson}).
   */
  static InterpreterResult raise(RunTarget target, String boundaryId,
      String note) {
    RunStep.Boundary boundary = target.step().boundary(boundaryId);
    RunRefusal refusal = refusalOf(target, boundary);
    if (refusal != null) {
      return refused(refusal);
    }
    if (boundary.hasClock()) {
      return refused(RunRefusal.CLOCK_ONLY);
    }
    if (!boundary.raisedByPerson()) {
      return refused(RunRefusal.OCCURRENCE_ONLY);
    }
    RunFlow flow = open(target);
    if (boundary.interrupting()) {
      interrupt(flow, target.token());
    }
    String reason = RunActions.cleanText(note);
    flow.addEffect(new RunEffect.ExceptionRaised(target.place().ref(),
        target.step().name(), boundary.id(), boundary.name(),
        boundary.interrupting(), reason, RunEffect.ResolvedBy.PERSON));
    keepDeclared(flow, target.place(), boundary, reason);
    return leave(flow, target, boundary);
  }

  /**
   * A carga da borda que a pessoa registrou: o código e o nome da declaração e,
   * como mensagem, a justificativa, nos campos que a estrutura declara.
   *
   * <p>
   * NOTE: com mais de uma definição, vale a primeira, porque a pessoa escolhe a
   * borda, e não a definição.
   */
  private static void keepDeclared(RunFlow flow, RunPlace at,
      RunStep.Boundary boundary, String reason) {
    List<RunStep.Catch> captures = boundary.captures();
    if (captures.isEmpty()) {
      return;
    }
    RunStep.Catch declared = captures.get(0);
    Map<String, Object> values = new HashMap<>();
    values.put("code", declared.code());
    values.put("name", declared.name());
    values.put("message", reason);
    RunPayloads.keep(flow, at, boundary, declared, values,
        boundary.catches().isEmpty()
            ? RunEscalations.NOT_CAPTURED
            : RunErrors.NOT_CAPTURED);
  }

  /**
   * O relógio da borda venceu. O que a ativação não tem armado, porque já
   * venceu ou porque o tempo não foi calculado, é recusado. O do ciclo que
   * continua arma a ocorrência seguinte no fechamento do passo, depois do
   * disparo.
   */
  static InterpreterResult expire(RunTarget target, String boundaryId) {
    RunStep.Boundary boundary = target.step().boundary(boundaryId);
    RunRefusal refusal = refusalOf(target, boundary);
    if (refusal != null) {
      return refused(refusal);
    }
    if (!boundary.hasClock()) {
      return refused(RunRefusal.NOT_BY_TIME);
    }
    RunFlow flow = open(target);
    Optional<RunBoundaryTimer> armed = flow.clocks().armed(target.token(),
        boundaryId);
    if (armed.isEmpty()) {
      return refused(RunRefusal.TIMER_NOT_ARMED);
    }
    RunBoundaryTimer expired = armed.get();
    flow.clocks().expire(expired, boundary);
    flow.addEffect(
        triggered(flow, target, boundary, expired.timer().occurrence()));
    return leave(flow, target, boundary);
  }

  private static RunRefusal refusalOf(RunTarget target,
      RunStep.Boundary boundary) {
    RunToken.State state = target.token().state();
    boolean idle = state == RunToken.State.WAITING
        || state == RunToken.State.FAILED;
    if (idle) {
      return RunRefusal.NOT_ACTIONABLE;
    }
    return boundary == null ? RunRefusal.UNKNOWN_EVENT : null;
  }

  /** O disparo, depois de tirar a atividade quando a borda interrompe. */
  private static RunEffect triggered(RunFlow flow, RunTarget target,
      RunStep.Boundary boundary, Integer occurrence) {
    RunToken token = target.token();
    List<String> cancelled = List.of();
    int items = 0;
    if (boundary.interrupting()) {
      RunCollection collection = flow.collection(token.ref());
      items = collection == null ? 0 : collection.unfinished();
      cancelled = RunMessageEvents.activitiesWithin(flow, token.ref());
      interrupt(flow, token);
      cancelled
          .removeAll(RunMessageEvents.activitiesWithin(flow, token.ref()));
    }
    return new RunEffect.BoundaryTriggered(token.ref(), token.id(),
        target.step().name(), boundary.id(), boundary.name(),
        EventDefinition.Type.TIMER, boundary.interrupting(), cancelled, items,
        occurrence);
  }

  /**
   * WHY: fora do "para cada", só sai a ativação que a borda atende: a mesma
   * etapa pode estar ativa por outra ficha, que tem as bordas dela.
   */
  private static void interrupt(RunFlow flow, RunToken token) {
    if (flow.collection(token.ref()) != null) {
      flow.interrupt(token.ref());
      return;
    }
    flow.removeTokens(item -> item.id().equals(token.id())
        || RunRefs.isWithin(item.ref(), token.ref()));
    RunRepetitions.endWithin(flow, token.ref(), RepetitionEnding.INTERRUPTED);
    flow.dropCollectionsWithin(token.ref());
  }

  private static InterpreterResult leave(RunFlow flow, RunTarget target,
      RunStep.Boundary boundary) {
    flow.depart(target.place(), boundary);
    return RunSettle.conclude(flow);
  }

  private static RunFlow open(RunTarget target) {
    return RunFlow.open(target.plan(), target.state(), target.expressions());
  }

  private static InterpreterResult refused(RunRefusal refusal) {
    return new InterpreterResult.Refused(refusal);
  }
}
