package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O "para cada" na execução (ADR 0041): na chegada, lê a lista da fonte e
 * abre uma ficha por item, até o teto; cada item concluído abre o seguinte;
 * quando todos terminam, o bloco deixa a lista dos valores de cada campo, na
 * ordem da fonte, e segue pela saída única. Lista vazia ou ausente sai
 * direto.
 */
final class RunCollections {

  private RunCollections() {
  }

  /** A chegada da ficha ao "para cada". */
  static void start(RunFlow flow, RunPlace place) {
    List<Object> items = itemsOf(flow, place);
    if (items.isEmpty()) {
      finish(flow, place, Map.of());
      return;
    }
    flow.keepCollection(place.ref(),
        openNext(flow, place, RunCollection.of(items)));
  }

  /** A ficha do acontecimento é de um item aberto do "para cada". */
  static boolean isItem(RunTarget target) {
    RunCollection collection = target.state().collections()
        .get(target.place().ref());
    return collection != null && collection.repetition() == null
        && collection.indexOf(target.token().id()) != null;
  }

  /**
   * A conclusão de um item: guarda os valores dele, fecha a ficha e abre o
   * seguinte; com o último, deixa o resultado e segue adiante.
   */
  static InterpreterResult completeItem(RunTarget target,
      RunFieldValues.Check check, String note, RunEffect.ResolvedBy by) {
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    RunPlace place = target.place();
    String tokenId = target.token().id();
    flow.removeTokens(token -> token.id().equals(tokenId));
    flow.addEffect(new RunEffect.StepResolved(place.ref(),
        place.step().name(), by, List.of(), check.entries(), note));
    RunCollection collection = flow.collection(place.ref())
        .completed(tokenId, check.data());
    if (collection.finished()) {
      flow.dropCollection(place.ref());
      finish(flow, place, resultOf(place.step(), collection));
    } else {
      flow.keepCollection(place.ref(), openNext(flow, place, collection));
    }
    return RunSettle.conclude(flow);
  }

  private static RunCollection openNext(RunFlow flow, RunPlace place,
      RunCollection collection) {
    RunCollection opening = collection;
    int limit = place.step().maxConcurrency();
    while (opening.hasNext() && opening.openItems().size() < limit) {
      opening = opening.opened(flow.open(place).id());
    }
    return opening;
  }

  private static void finish(RunFlow flow, RunPlace place,
      Map<String, Object> values) {
    flow.keep(place.ref(), RunStepData.of(values, null, null));
    flow.depart(place, place.step().firstExit());
  }

  /** A lista da fonte; sem fonte, ou sem lista calculada, nenhum item. */
  private static List<Object> itemsOf(RunFlow flow, RunPlace place) {
    String source = place.step().source();
    if (source == null) {
      return List.of();
    }
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    RunExpressions.Computed computed = RunExpressions
        .items(flow.expressions(), source, scope);
    List<Object> items = new ArrayList<>();
    if (computed.ok()) {
      items.addAll((List<?>) computed.value());
    }
    return items;
  }

  /**
   * Por campo, a lista dos valores de cada item na ordem da fonte, com
   * {@code null} na posição do item sem valor; o campo que nenhum item
   * preencheu fica ausente.
   */
  private static Map<String, Object> resultOf(RunStep step,
      RunCollection collection) {
    Map<String, Object> result = new LinkedHashMap<>();
    for (StepField field : step.fields()) {
      String key = RunFieldValues.keyOf(field);
      List<Object> column = new ArrayList<>();
      boolean filled = false;
      for (Map<String, Object> item : collection.results()) {
        Object value = item.get(key);
        column.add(value);
        filled = filled || value != null;
      }
      if (filled) {
        result.put(key, Collections.unmodifiableList(column));
      }
    }
    return result;
  }
}
