package dev.processplatform.process.graph.domain.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * O andamento de uma etapa que repete (ADR 0041): no Laço, as passagens já
 * contadas ({@code done}) e o máximo delas ({@code total}); no "para cada",
 * os itens concluídos e o total de itens.
 */
public record RunProgress(int done, int total) {

  /**
   * Pelo endereço, o andamento de cada etapa com contagem em curso; o Laço
   * zerado, e o que já saiu do plano, ficam de fora.
   */
  public static Map<String, RunProgress> of(RunLevel plan, RunState state) {
    Map<String, RunProgress> progress = new LinkedHashMap<>();
    for (Map.Entry<String, Integer> passes : state.passes().entrySet()) {
      RunPlace place = RunPlace.locate(plan, passes.getKey());
      if (place != null) {
        progress.put(passes.getKey(),
            new RunProgress(passes.getValue(), place.step().maxPasses()));
      }
    }
    for (Map.Entry<String, RunCollection> items : state.collections()
        .entrySet()) {
      RunCollection collection = items.getValue();
      progress.put(items.getKey(),
          new RunProgress(collection.done(), collection.items().size()));
    }
    return progress;
  }
}
