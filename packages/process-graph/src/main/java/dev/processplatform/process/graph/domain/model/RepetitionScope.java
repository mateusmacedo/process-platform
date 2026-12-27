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
 *
 * <p>
 * INVARIANT: {@code created} é o {@code numberOfInstances} do BPMN, a soma das
 * ativas com as que já acabaram. O {@code total} conta também os itens que
 * ainda não abriram, em sequência ou com limite.
 */
public record RepetitionScope(Object item, int number, int total, int created,
    int active, int completed) {

  public static final String ITEM_ATTRIBUTE = "item";
  public static final String NUMBER_ATTRIBUTE = "numero";
  public static final String TOTAL_ATTRIBUTE = "total";
  public static final String CREATED_ATTRIBUTE = "criadas";
  public static final String ACTIVE_ATTRIBUTE = "ativas";
  public static final String COMPLETED_ATTRIBUTE = "concluidas";

  /**
   * Os dados que a raiz oferece, na ordem em que se mostram a quem desenha,
   * para conferir o que a expressão cita.
   */
  public static final Set<String> ATTRIBUTES = Collections
      .unmodifiableSet(new LinkedHashSet<>(
          List.of(ITEM_ATTRIBUTE, NUMBER_ATTRIBUTE, TOTAL_ATTRIBUTE,
              CREATED_ATTRIBUTE, ACTIVE_ATTRIBUTE, COMPLETED_ATTRIBUTE)));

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
        collection.nextIndex(), collection.openItems().size(),
        collection.done()).values());
  }

  /** Os valores pelo nome de cada um, com os números como a expressão os lê. */
  Map<String, Object> values() {
    return Map.of(ITEM_ATTRIBUTE, item, NUMBER_ATTRIBUTE, (double) number,
        TOTAL_ATTRIBUTE, (double) total, CREATED_ATTRIBUTE, (double) created,
        ACTIVE_ATTRIBUTE, (double) active, COMPLETED_ATTRIBUTE,
        (double) completed);
  }
}
