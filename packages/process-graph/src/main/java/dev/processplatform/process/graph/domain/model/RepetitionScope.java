package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O que a expressão de uma atividade que repete lê da repetição, na raiz
 * {@link ExpressionEngine#REPETITION_ROOT} (ADR 0041): o item desta vez, o
 * número dele, a partir de 1, e as contagens da atividade inteira.
 *
 * <p>
 * NOTE: as contagens são as do momento em que a expressão é calculada: os
 * itens abertos no mesmo passo já se contam uns aos outros nas ativas.
 */
public record RepetitionScope(Object item, int number, int total, int active,
    int completed) {

  public static final String ITEM = "item";
  public static final String NUMBER = "numero";
  public static final String TOTAL = "total";
  public static final String ACTIVE = "ativas";
  public static final String COMPLETED = "concluidas";

  /**
   * Os dados que a raiz oferece, na ordem em que se mostram a quem desenha,
   * para conferir o que a expressão cita.
   */
  public static final Set<String> ATTRIBUTES = Collections
      .unmodifiableSet(new LinkedHashSet<>(
          List.of(ITEM, NUMBER, TOTAL, ACTIVE, COMPLETED)));

  public RepetitionScope {
    Objects.requireNonNull(item, "item");
  }

  /**
   * O escopo com os dados da repetição da ficha, ou ele mesmo quando a ficha
   * não é de um item da coleção.
   */
  static Scope within(Scope scope, RunCollection collection, String tokenId) {
    Integer index = collection == null ? null : collection.indexOf(tokenId);
    if (index == null) {
      return scope;
    }
    if (collection.repetition() != null) {
      return scope.withRepetition(InstanceScope.valuesOf(collection, index));
    }
    return scope.withRepetition(new RepetitionScope(
        collection.items().get(index), index + 1, collection.items().size(),
        collection.openItems().size(), collection.done()).values());
  }

  /** Os valores pelo nome de cada um, com os números como a expressão os lê. */
  Map<String, Object> values() {
    return Map.of(ITEM, item, NUMBER, (double) number, TOTAL, (double) total,
        ACTIVE, (double) active, COMPLETED, (double) completed);
  }
}
