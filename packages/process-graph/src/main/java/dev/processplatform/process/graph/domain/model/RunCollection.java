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
 */
public record RunCollection(List<Object> items, int nextIndex,
    Map<String, Integer> openItems, List<Map<String, Object>> results,
    int done) {

  public RunCollection {
    items = List.copyOf(items);
    openItems = Collections.unmodifiableMap(new LinkedHashMap<>(openItems));
    results = Collections.unmodifiableList(new ArrayList<>(results));
    Objects.checkIndex(nextIndex, items.size() + 1);
  }

  /** A coleção antes do primeiro item aberto. */
  static RunCollection of(List<Object> items) {
    return new RunCollection(items, 0, Map.of(),
        Collections.nCopies(items.size(), null), 0);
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
    return new RunCollection(items, nextIndex + 1, open, results, done);
  }

  /** O item da ficha, concluído com os valores dele. */
  RunCollection completed(String tokenId, Map<String, Object> values) {
    Map<String, Integer> open = new LinkedHashMap<>(openItems);
    int index = open.remove(tokenId);
    List<Map<String, Object>> filled = new ArrayList<>(results);
    filled.set(index, Collections.unmodifiableMap(new LinkedHashMap<>(values)));
    return new RunCollection(items, nextIndex, open, filled, done + 1);
  }
}
