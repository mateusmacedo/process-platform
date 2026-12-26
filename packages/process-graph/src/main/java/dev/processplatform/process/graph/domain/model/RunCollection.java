package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Os itens de um "para cada" em curso (ADR 0041): a lista lida da fonte, o
 * próximo item a abrir, as fichas abertas com o índice do item de cada uma e
 * os valores de cada item concluído.
 *
 * <p>
 * NOTE: {@code results} tem uma posição por item, {@code null} enquanto o
 * item não termina; {@code done} conta os itens concluídos. O índice é a
 * posição do item na lista da fonte, a partir de zero.
 *
 * <p>
 * NOTE: a tarefa humana e a aprovação que se repetem guardam aqui as
 * instâncias delas, com {@code repetition}, que é {@code null} no "para cada".
 * Nelas, {@code done} conta também as terminadas sem resposta.
 */
public record RunCollection(List<Object> items, int nextIndex,
    Map<String, Integer> openItems, List<Map<String, Object>> results,
    int done, RunRepetition repetition) {

  public RunCollection {
    items = List.copyOf(items);
    openItems = Collections.unmodifiableMap(new LinkedHashMap<>(openItems));
    results = Collections.unmodifiableList(new ArrayList<>(results));
    Objects.checkIndex(nextIndex, items.size() + 1);
  }

  /** A coleção antes do primeiro item aberto. */
  static RunCollection of(List<Object> items) {
    return of(items, null);
  }

  /** As instâncias da etapa que se repete, antes da primeira aberta. */
  static RunCollection of(List<Object> items, StepRepetition form) {
    return new RunCollection(items, 0, Map.of(),
        Collections.nCopies(items.size(), null), 0,
        form == null ? null : RunRepetition.of(form));
  }

  boolean hasNext() {
    return nextIndex < items.size();
  }

  boolean finished() {
    return done == items.size();
  }

  /** Quantos itens não terminaram, abertos ou ainda por abrir. */
  int unfinished() {
    return items.size() - done;
  }

  /** O índice do item da ficha, ou {@code null} quando ela não é de item. */
  Integer indexOf(String tokenId) {
    return openItems.get(tokenId);
  }

  /** O próximo item, aberto na ficha. */
  RunCollection opened(String tokenId) {
    Map<String, Integer> open = new LinkedHashMap<>(openItems);
    open.put(tokenId, nextIndex);
    return new RunCollection(items, nextIndex + 1, open, results, done,
        repetition);
  }

  /** O item da ficha, concluído com os valores dele. */
  RunCollection completed(String tokenId, Map<String, Object> values) {
    Map<String, Integer> open = new LinkedHashMap<>(openItems);
    int index = open.remove(tokenId);
    List<Map<String, Object>> filled = new ArrayList<>(results);
    filled.set(index, Collections.unmodifiableMap(new LinkedHashMap<>(values)));
    return new RunCollection(items, nextIndex, open, filled, done + 1,
        repetition);
  }

  /** A instância da ficha, que terminou sem resposta. */
  RunCollection terminated(String tokenId) {
    Map<String, Integer> open = new LinkedHashMap<>(openItems);
    open.remove(tokenId);
    return new RunCollection(items, nextIndex, open, results, done + 1,
        repetition.withOneMoreTerminated());
  }

  /** A mesma instância, agora aberta em outra ficha. */
  RunCollection reopened(String tokenId, String newTokenId) {
    Map<String, Integer> open = new LinkedHashMap<>();
    openItems.forEach((held, index) -> open
        .put(held.equals(tokenId) ? newTokenId : held, index));
    return new RunCollection(items, nextIndex, open, results, done,
        repetition);
  }

  RunCollection with(RunRepetition changed) {
    return new RunCollection(items, nextIndex, openItems, results, done,
        changed);
  }

  /** Quantos responderam, sem os que terminaram sem resposta. */
  int completed() {
    return repetition == null ? done : done - repetition.terminated();
  }

  /** Cada posição é de um candidato da tarefa. */
  boolean isPerCandidate() {
    return repetition != null
        && repetition.form().origin() == StepRepetition.Origin.CANDIDATES;
  }

  /** Cada posição tem um item da lista, e não só o número dela. */
  boolean hasItems() {
    return repetition == null
        || repetition.form().origin() == StepRepetition.Origin.LIST;
  }
}
