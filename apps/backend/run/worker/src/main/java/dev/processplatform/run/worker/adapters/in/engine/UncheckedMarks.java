package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Os campos que passaram sem a conferência da API (ADR 0054), pela chave do
 * dado, em cada etapa que uma pessoa concluiu; no "para cada" e no Laço, a
 * união das voltas.
 *
 * <p>
 * WHY: a marca fica presa ao próprio dado que a decisão criou, por identidade
 * e não por igualdade: o dado trocado por outra volta, por um incidente ou
 * por uma exceção perde a marca sem regra própria.
 */
final class UncheckedMarks {

  private final Map<RunStepData, List<String>> marks = new IdentityHashMap<>();
  private final Map<String, Set<String>> collected = new HashMap<>();

  /** Traz as marcas da execução que esta substitui na migração. */
  void resumed(ResumeEntry entry) {
    entry.uncheckedFields()
        .forEach((ref, keys) -> mark(entry.data().get(ref), keys));
  }

  /**
   * As marcas pelo endereço da etapa, para o histórico seguinte: a identidade
   * do dado não atravessa o JSON.
   */
  RunContinuation.Unchecked carriedFrom(RunState state) {
    Map<String, List<String>> marked = new LinkedHashMap<>();
    state.data().forEach((ref, data) -> {
      if (marks.containsKey(data)) {
        marked.put(ref, marks.get(data));
      }
    });
    Map<String, List<String>> collecting = new LinkedHashMap<>();
    collected.forEach((ref, keys) -> collecting.put(ref, List.copyOf(keys)));
    return new RunContinuation.Unchecked(marked, collecting);
  }

  /** Repõe as marcas do histórico anterior nos dados que vieram com elas. */
  void restore(RunContinuation.Unchecked carried, RunState state) {
    carried.marked()
        .forEach((ref, keys) -> mark(state.data().get(ref), keys));
    carried.collecting().forEach(
        (ref, keys) -> collected.put(ref, new LinkedHashSet<>(keys)));
  }

  /** Anota a decisão aceita; {@code state} é o estado depois dela. */
  void decided(DecisionInput decision, RunOpenStep step, RunState state) {
    String ref = decision.step();
    boolean collecting = state.collections().containsKey(ref);
    if (DecisionInput.RAISE.equals(decision.action())) {
      if (!collecting) {
        collected.remove(ref);
      }
      return;
    }
    collected.computeIfAbsent(ref, any -> new LinkedHashSet<>())
        .addAll(keysOf(decision.uncheckedFields(), step.fields()));
    if (!collecting) {
      mark(state.data().get(ref), collected.remove(ref));
    }
  }

  /** As chaves marcadas no dado; vazia quando tudo foi conferido. */
  List<String> of(RunStepData data) {
    return marks.getOrDefault(data, List.of());
  }

  private void mark(RunStepData data, Collection<String> keys) {
    if (data != null && !keys.isEmpty()) {
      marks.put(data, List.copyOf(keys));
    }
  }

  private static List<String> keysOf(List<String> ids, List<StepField> fields) {
    return fields.stream().filter(field -> ids.contains(field.id()))
        .map(field -> field.key() == null ? field.id() : field.key()).toList();
  }
}
