package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * O lançamento e a captura do erro do BPMN (ADR 0043, semântica 4): a busca
 * sobe do escopo mais interno para o de fora, o erro específico vale antes do
 * genérico, e sem captura a ficha fica falha até uma pessoa confirmar.
 */
final class RunErrors {

  static final String NOT_CAPTURED = "Dados do erro não capturados.";

  private static final String UNHANDLED_LABEL = "Erro sem captura";
  private static final String NOT_EVALUATED = "Dados do erro não calculados.";

  private RunErrors() {
  }

  /**
   * O fim de erro: termina as fichas do subprocesso em que está e lança cada
   * erro, na ordem das definições; o primeiro que tem captura é o que segue.
   */
  static void throwAtEnd(RunFlow flow, RunPlace end) {
    List<RunError> errors = new ArrayList<>();
    for (RunStep.Thrown thrown : end.step().thrown()) {
      RunError error = new RunError(thrown.errorCode(), thrown.errorName(),
          RunPayloads.thrown(flow, end, thrown.payload(), thrown.mappings(),
              NOT_EVALUATED));
      announce(flow, end, error, RunEffect.ErrorOrigin.EVENT);
      errors.add(error);
    }
    terminateWithin(flow, end.scope());
    RunPlace owner = RunHandlers.ownerOf(flow.plan(), end);
    for (RunError error : errors) {
      RunHandlers.Handler handler = find(flow.plan(), owner, error.code());
      if (handler != null) {
        capture(flow, handler, error);
        return;
      }
    }
    unhandled(flow, end, errors.get(0), RunEffect.ErrorOrigin.EVENT);
  }

  /**
   * A falha definitiva da atividade: com captura, interrompe a atividade e
   * segue pela borda; sem ela, a execução filha cuja cadeia de chamada captura
   * o código termina e o faz subir; nos outros casos, o estado não muda, e
   * quem executa abre o incidente.
   */
  static InterpreterResult activityFailed(RunTarget target, String code,
      Map<String, Object> values) {
    RunStep step = target.step();
    boolean pending = target.token().state() == RunToken.State.PENDING;
    if (!pending || !target.plan().semantics().runsErrorEvents()) {
      return refused(RunRefusal.NOT_ACTIONABLE);
    }
    if (!step.isActivity()) {
      return refused(RunRefusal.NOT_AN_ACTIVITY);
    }
    RunPlace place = target.place();
    RunError error = new RunError(code, code, values);
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    announce(flow, place, error, RunEffect.ErrorOrigin.ACTIVITY);
    if (isHandled(flow, place, error)) {
      handle(flow, place, error);
    } else {
      flow.addEffect(new RunEffect.ErrorUnresolved(place.ref(), step.name(),
          target.token().id(), error.code(), error.name(),
          RunEffect.ErrorOrigin.ACTIVITY));
    }
    return RunSettle.conclude(flow);
  }

  /**
   * A falha do script, que segue as regras da falha da atividade: devolve
   * {@code false}, sem mudar nada, quando ninguém a trata, e quem executa abre
   * o incidente.
   */
  static boolean scriptFailed(RunFlow flow, RunPlace place, RunError error) {
    if (!isHandled(flow, place, error)) {
      return false;
    }
    announce(flow, place, error, RunEffect.ErrorOrigin.ACTIVITY);
    handle(flow, place, error);
    return true;
  }

  private static boolean isHandled(RunFlow flow, RunPlace place,
      RunError error) {
    return find(flow.plan(), place, error.code()) != null
        || risesToCaller(flow.plan(), error);
  }

  private static boolean risesToCaller(RunLevel plan, RunError error) {
    return plan.called() && plan.caughtByCaller().catches(error.code());
  }

  /** Segue pela borda que captura ou, na filha, sobe para quem a chamou. */
  private static void handle(RunFlow flow, RunPlace place, RunError error) {
    RunHandlers.Handler handler = find(flow.plan(), place, error.code());
    if (handler == null) {
      propagate(flow, error);
    } else {
      capture(flow, handler, error);
    }
  }

  /**
   * A execução filha terminou com um erro sem captura, que sobe pela etapa que
   * a chamou; {@code flow} já não tem a ficha da etapa.
   */
  static void childFailed(RunFlow flow, RunPlace call, RunError error) {
    announce(flow, call, error, RunEffect.ErrorOrigin.CHILD);
    RunHandlers.Handler handler = find(flow.plan(), call, error.code());
    if (handler != null) {
      capture(flow, handler, error);
    } else {
      unhandled(flow, call, error, RunEffect.ErrorOrigin.CHILD);
    }
  }

  /**
   * Uma pessoa confirma o erro sem captura: o caminho termina ali, e cada
   * subprocesso que o erro atravessou e ficou sem ficha se encerra sem seguir
   * pela saída dele.
   */
  static InterpreterResult confirm(RunTarget target, String note) {
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    String failed = target.token().id();
    flow.removeTokens(token -> token.id().equals(failed));
    RunPlace place = target.place();
    flow.addEffect(new RunEffect.StepResolved(place.ref(), place.step().name(),
        RunEffect.ResolvedBy.PERSON, List.of(), List.of(), note));
    closeEmptyScopes(flow, place.scope());
    RunStep.Outcome declared = place.step().outcome();
    RunStep.Outcome outcome = declared == null
        ? new RunStep.Outcome(RunStep.Outcome.OTHER, UNHANDLED_LABEL)
        : declared;
    flow.endPath(place, outcome);
    if (flow.tokens().isEmpty()) {
      flow.finishWith(outcome);
    }
    return RunSettle.conclude(flow);
  }

  private static void closeEmptyScopes(RunFlow flow, String innermost) {
    String scope = innermost;
    while (scope != null && isEmpty(flow, scope)) {
      String closed = scope;
      flow.removeTokens(token -> token.ref().equals(closed)
          && token.state() == RunToken.State.SCOPE);
      scope = RunRefs.scopeOf(closed);
    }
  }

  private static boolean isEmpty(RunFlow flow, String scope) {
    return flow.tokens().stream()
        .noneMatch(token -> RunRefs.isWithin(token.ref(), scope));
  }

  private static void announce(RunFlow flow, RunPlace place, RunError error,
      RunEffect.ErrorOrigin origin) {
    flow.addEffect(new RunEffect.ErrorThrown(place.ref(), place.step().name(),
        error.code(), error.name(), origin));
  }

  private static RunHandlers.Handler find(RunLevel plan, RunPlace from,
      String code) {
    return RunHandlers.find(plan, from, code, RunStep.Boundary::catches);
  }

  /** Interrompe a etapa da borda, guarda a carga e segue por ela. */
  private static void capture(RunFlow flow, RunHandlers.Handler handler,
      RunError error) {
    RunPlace at = handler.place();
    flow.interrupt(at.ref());
    flow.addEffect(new RunEffect.ErrorCaught(at.ref(), at.step().name(),
        handler.boundary().id(), handler.boundary().name(), error.code()));
    RunPayloads.keep(flow, at, handler.boundary(), handler.caught(),
        error.values(), NOT_CAPTURED);
    flow.depart(at, handler.boundary());
  }

  /** Encerra o que está dentro do escopo; sem escopo, tudo. */
  private static void terminateWithin(RunFlow flow, String scope) {
    flow.removeTokens(token -> scope == null
        || RunRefs.isWithin(token.ref(), scope));
    flow.dropArrivalsWithin(scope);
    RunRepetitions.endWithin(flow, scope, RepetitionEnding.PATH_ENDED);
    flow.dropCollectionsWithin(scope);
  }

  private static void unhandled(RunFlow flow, RunPlace place, RunError error,
      RunEffect.ErrorOrigin origin) {
    if (flow.plan().called()) {
      propagate(flow, error);
      return;
    }
    RunToken token = flow.rest(place, RunToken.State.FAILED);
    flow.addEffect(new RunEffect.ErrorUnresolved(place.ref(),
        place.step().name(), token.id(), error.code(), error.name(), origin));
  }

  /** Na execução filha, o erro sem captura encerra tudo e sobe. */
  private static void propagate(RunFlow flow, RunError error) {
    terminateWithin(flow, null);
    flow.addEffect(new RunEffect.ErrorPropagated(error.code(), error.name(),
        error.values()));
    flow.finishWith(
        new RunStep.Outcome(RunStep.Outcome.OTHER, error.name()));
  }

  private static InterpreterResult refused(RunRefusal refusal) {
    return new InterpreterResult.Refused(refusal);
  }
}
