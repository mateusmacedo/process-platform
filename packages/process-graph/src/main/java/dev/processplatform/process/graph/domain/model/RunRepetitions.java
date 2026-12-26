package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * A tarefa humana e a aprovação que se repetem (ADR 0041): calcula a origem na
 * chegada, abre as instâncias, guarda a resposta de cada uma na posição dela,
 * confere a condição de conclusão a cada resposta e segue uma vez pelo
 * conjunto.
 *
 * <p>
 * NOTE: a instância terminada (vencida, pulada ou retirada) deixa a posição
 * vazia e não faz a condição ser conferida, porque não respondeu.
 */
final class RunRepetitions {

  private RunRepetitions() {
  }

  /** A chegada da ficha à etapa que se repete. */
  static void start(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    StepRepetition form = step.repetition();
    RunExpressions.Computed instances = RunInstances.of(flow, place, form);
    if (!instances.ok()) {
      RunToken token = flow.rest(place, RunToken.State.FAILED);
      flow.addEffect(new RunEffect.RepetitionStopped(place.ref(), step.name(),
          token.id(), form == null ? null : form.origin(),
          instances.problem()));
      return;
    }
    RunCollection collection = RunCollection
        .of(List.copyOf((List<?>) instances.value()), form);
    flow.addEffect(new RunEffect.RepetitionStarted(place.ref(), step.name(),
        form.mode(), collection.items().size()));
    advance(flow, place, collection);
  }

  /** Uma pessoa manda repetir a etapa parada: a origem é calculada de novo. */
  static InterpreterResult startOver(RunTarget target) {
    RunFlow flow = without(target);
    start(flow, target.place());
    return RunSettle.conclude(flow);
  }

  /** A ficha do acontecimento é de uma instância aberta. */
  static boolean isInstance(RunTarget target) {
    RunCollection collection = target.state().collections()
        .get(target.place().ref());
    return collection != null && collection.repetition() != null
        && collection.indexOf(target.token().id()) != null;
  }

  /**
   * A resposta de uma instância, com o parecer da aprovação em
   * {@code verdict} ou {@code null} na tarefa: entra nas listas e nas
   * contagens, e só então a condição de conclusão é conferida.
   */
  static InterpreterResult answer(RunTarget target, RunStep.Exit verdict,
      RunFieldValues.Check check, String note, RunEffect.ResolvedBy by) {
    RunFlow flow = without(target);
    RunPlace place = target.place();
    String tokenId = target.token().id();
    flow.addEffect(new RunEffect.StepResolved(place.ref(),
        place.step().name(), by, takenBy(verdict), check.entries(), note));
    Map<String, Object> answer = new LinkedHashMap<>(check.data());
    if (verdict != null) {
      answer.put(DataKeys.EXIT, verdict.name());
    }
    if (note != null) {
      answer.put(DataKeys.NOTE, note);
    }
    RunCollection before = flow.collection(place.ref());
    int index = before.indexOf(tokenId);
    concludeOrAdvance(flow, place, before.completed(tokenId, answer), index);
    return RunSettle.conclude(flow);
  }

  /** A instância que sai sem resposta: vencida pelo prazo ou pulada. */
  static InterpreterResult terminate(RunTarget target, String note,
      RunEffect.ResolvedBy by) {
    RunFlow flow = without(target);
    RunPlace place = target.place();
    flow.addEffect(new RunEffect.StepResolved(place.ref(),
        place.step().name(), by, List.of(), List.of(), note));
    advance(flow, place,
        flow.collection(place.ref()).terminated(target.token().id()));
    return RunSettle.conclude(flow);
  }

  /** A instância volta a abrir na mesma posição, com uma ficha nova. */
  static InterpreterResult reopen(RunTarget target) {
    RunFlow flow = without(target);
    String ref = target.place().ref();
    RunToken token = flow.open(target.place());
    flow.keepCollection(ref, flow.collection(ref)
        .reopened(target.token().id(), token.id()));
    return RunSettle.conclude(flow);
  }

  /**
   * A exceção que interrompe, acionada numa instância, vale para o conjunto:
   * todas saem, e a ficha segue uma vez pela borda.
   */
  static InterpreterResult interrupt(RunTarget target,
      RunStep.Boundary boundary, RunEffect raised) {
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    flow.addEffect(raised);
    flow.interrupt(target.place().ref());
    flow.depart(target.place(), boundary);
    return RunSettle.conclude(flow);
  }

  /**
   * Conta o fim das repetições do escopo, inclusive a da própria etapa, antes
   * de quem o encerra descartá-las; sem escopo, todas.
   */
  static void endWithin(RunFlow flow, String scope, RepetitionEnding ending) {
    flow.collections().forEach((ref, collection) -> {
      boolean gone = scope == null || ref.equals(scope)
          || RunRefs.isWithin(ref, scope);
      if (gone && collection.repetition() != null) {
        flow.addEffect(endOf(RunPlace.locate(flow.plan(), ref), collection,
            ending));
      }
    });
  }

  private static RunFlow without(RunTarget target) {
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    String gone = target.token().id();
    flow.removeTokens(token -> token.id().equals(gone));
    return flow;
  }

  private static List<RunEffect.ExitTaken> takenBy(RunStep.Exit verdict) {
    return verdict == null
        ? List.of()
        : List.of(new RunEffect.ExitTaken(verdict.id(), verdict.name(), null));
  }

  private static void concludeOrAdvance(RunFlow flow, RunPlace place,
      RunCollection answered, int index) {
    String condition = answered.repetition().form().completionCondition();
    if (condition == null) {
      advance(flow, place, answered);
      return;
    }
    RunExpressions.Computed computed = RunExpressions.rule(
        flow.expressions(), condition,
        conditionScope(flow, place, answered, index));
    if (computed.ok() && Boolean.TRUE.equals(computed.value())) {
      finish(flow, place, answered, RepetitionEnding.COMPLETION_CONDITION);
      return;
    }
    advance(flow, place, computed.ok()
        ? answered
        : tellingTheProblem(flow, place, answered, computed.problem()));
  }

  /** WHY: a mesma condição falha a cada resposta; uma linha basta. */
  private static RunCollection tellingTheProblem(RunFlow flow, RunPlace place,
      RunCollection collection, String problem) {
    RunRepetition repetition = collection.repetition();
    if (repetition.problemTold()) {
      return collection;
    }
    flow.addEffect(new RunEffect.RepetitionProblem(place.ref(),
        place.step().name(), repetition.form().completionCondition(),
        problem));
    return collection.with(repetition.withTheProblemTold());
  }

  /**
   * O que a condição de conclusão enxerga: o mesmo que a etapa e, só aqui, as
   * respostas já dadas a ela própria, nas listas que ela vai entregar.
   */
  private static Scope conditionScope(RunFlow flow, RunPlace place,
      RunCollection answered, int index) {
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    Map<String, Map<String, Object>> steps = new LinkedHashMap<>(
        scope.steps());
    steps.put(place.step().dataKey(),
        resultOf(place.step(), answered).offered());
    return new Scope(steps, scope.input())
        .withRepetition(InstanceScope.valuesOf(answered, index));
  }

  /** Abre as que cabem ou, sem nenhuma a esperar, conclui a etapa. */
  private static void advance(RunFlow flow, RunPlace place,
      RunCollection collection) {
    if (collection.finished()) {
      finish(flow, place, collection, RepetitionEnding.ALL_INSTANCES);
      return;
    }
    RunCollection opening = collection;
    int limit = collection.repetition().form().concurrency();
    while (opening.hasNext() && opening.openItems().size() < limit) {
      opening = opening.opened(flow.open(place).id());
    }
    flow.keepCollection(place.ref(), opening);
  }

  private static void finish(RunFlow flow, RunPlace place,
      RunCollection collection, RepetitionEnding ending) {
    flow.dropCollection(place.ref());
    flow.removeTokens(
        token -> collection.openItems().containsKey(token.id()));
    flow.addEffect(endOf(place, collection, ending));
    flow.keep(place.ref(), resultOf(place.step(), collection));
    flow.depart(place, place.step().firstExit());
  }

  private static RunEffect endOf(RunPlace place, RunCollection collection,
      RepetitionEnding ending) {
    RunRepetition repetition = collection.repetition();
    List<String> withdrawn = List.copyOf(collection.openItems().keySet());
    return new RunEffect.RepetitionEnded(place.ref(), place.step().name(),
        repetition.form().mode(), collection.nextIndex(),
        collection.completed(), repetition.terminated() + withdrawn.size(),
        ending, withdrawn);
  }

  /**
   * As respostas em listas, com uma posição por instância prevista: cada campo,
   * o parecer da aprovação e a observação.
   */
  private static RunStepData resultOf(RunStep step,
      RunCollection collection) {
    Map<String, Object> result = new LinkedHashMap<>();
    for (StepField field : step.fields()) {
      String key = RunFieldValues.keyOf(field);
      result.put(key, columnOf(collection, key));
    }
    if (step.resolution() == RunStep.Resolution.CHOOSE) {
      result.put(DataKeys.EXIT, columnOf(collection, DataKeys.EXIT));
    }
    result.put(DataKeys.NOTE, columnOf(collection, DataKeys.NOTE));
    return RunStepData.of(result, null, null);
  }

  private static List<Object> columnOf(RunCollection collection, String key) {
    List<Object> column = new ArrayList<>();
    for (Map<String, Object> answer : collection.results()) {
      column.add(answer == null ? null : answer.get(key));
    }
    return Collections.unmodifiableList(column);
  }
}
