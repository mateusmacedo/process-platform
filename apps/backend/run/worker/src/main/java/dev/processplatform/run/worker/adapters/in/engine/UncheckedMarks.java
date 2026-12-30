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
 * Os campos que passaram sem a conferência da API (ADR 0054), em cada etapa que
 * uma pessoa concluiu, na decisão da tarefa ou no {@code confirm} do
 * incidente; no "para cada" e na tarefa que se repete, a união das voltas. O
 * campo do topo é marcado pela chave do dado, e a célula, por
 * {@code <chaveDoGrupo>/<linha>/<subcampo>}.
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
    if (DecisionInput.RAISE.equals(decision.action())) {
      abandoned(ref, state);
      return;
    }
    concluded(ref, keysOf(decision.uncheckedFields(), step.fields()), state);
  }

  /**
   * Anota a resolução aceita de um incidente; {@code state} é o estado depois
   * dela. O {@code skip} da última volta também conclui a etapa, com o dado das
   * voltas anteriores; o erro capturado encerra a etapa sem dado.
   */
  void resolved(ResolutionInput resolution, RunOpenStep step, RunState state) {
    if (ResolutionInput.FAIL.equals(resolution.kind())) {
      abandoned(step.step(), state);
      return;
    }
    List<String> passed = ResolutionInput.CONFIRM.equals(resolution.kind())
        ? resolution.uncheckedFields()
        : List.of();
    concluded(step.step(), keysOf(passed, step.fields()), state);
  }

  private void abandoned(String ref, RunState state) {
    if (!state.collections().containsKey(ref)) {
      collected.remove(ref);
    }
  }

  private void concluded(String ref, List<String> keys, RunState state) {
    collected.computeIfAbsent(ref, any -> new LinkedHashSet<>()).addAll(keys);
    if (!state.collections().containsKey(ref)) {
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

  private static List<String> keysOf(List<String> addresses,
      List<StepField> fields) {
    return fields.stream()
        .flatMap(field -> addresses.stream()
            .filter(address -> addresses(field, address))
            .map(address -> keyOf(field)
                + address.substring(field.id().length())))
        .toList();
  }

  /** O endereço do campo, ou o de uma célula dele. */
  private static boolean addresses(StepField field, String address) {
    return address.equals(field.id())
        || address.startsWith(field.id() + "/");
  }

  private static String keyOf(StepField field) {
    return field.key() == null ? field.id() : field.key();
  }
}
