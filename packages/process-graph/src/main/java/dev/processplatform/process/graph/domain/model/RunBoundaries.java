package dev.processplatform.process.graph.domain.model;

import java.util.List;

/**
 * As bordas que a pessoa ou o relógio aciona, na semântica em que interromper
 * tira a atividade inteira: a ficha, o que está dentro dela, todos os itens do
 * "para cada" e a execução filha que a etapa espera. Sem interromper, a
 * atividade fica e um caminho a mais se abre.
 */
final class RunBoundaries {

  private RunBoundaries() {
  }

  /** A pessoa aciona a borda que não tem gatilho próprio. */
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
    if (boundary.thrownOnly()) {
      return refused(RunRefusal.THROWN_ONLY);
    }
    RunFlow flow = open(target);
    if (boundary.interrupting()) {
      interrupt(flow, target.token());
    }
    flow.addEffect(new RunEffect.ExceptionRaised(target.place().ref(),
        target.step().name(), boundary.id(), boundary.name(),
        boundary.interrupting(), RunActions.cleanText(note)));
    return leave(flow, target, boundary);
  }

  /**
   * O relógio da borda venceu. O que a ativação não tem armado, porque já
   * venceu ou porque o tempo não foi calculado, é recusado.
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
    if (!flow.clocks().isArmed(target.token(), boundaryId)) {
      return refused(RunRefusal.TIMER_NOT_ARMED);
    }
    flow.clocks().expire(target.token(), boundaryId);
    flow.addEffect(triggered(flow, target, boundary));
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
      RunStep.Boundary boundary) {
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
        EventDefinition.Type.TIMER, boundary.interrupting(), cancelled, items);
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
